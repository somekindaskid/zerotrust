package life.zerotrust.dev

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/** Experimental large-file container: existing authenticated Vault objects plus encrypted manifest. */
object ChunkedFile {
    const val CHUNK=4*1024*1024
    const val MAX_PARTS=9999
    data class Part(val id:String,val size:Int)
    data class Manifest(val name:String,val size:Long,val parts:List<Part>)
    fun upload(key:ByteArray,name:String,input:InputStream,put:(String,ByteArray)->Unit,commit:(String,ByteArray)->Unit,progress:(Long)->Unit):String {
        val file=Vault.newId();val parts=mutableListOf<Part>();var total=0L
        val buffer=ByteArray(CHUNK)
        try {
            while(true) {
                var used=0
                while(used<buffer.size) {
                    check(!Thread.currentThread().isInterrupted)
                    val n=input.read(buffer,used,buffer.size-used)
                    if(n<0)break
                    if(n==0)continue
                    used+=n
                }
                if(used==0)break
                require(parts.size<MAX_PARTS) { "Too many chunks" }
                val id=Vault.newId();val plain=buffer.copyOf(used)
                val sealed=try {Vault.seal(key,id,"chunk",plain)}finally{plain.fill(0)}
                try {put("$file/$id",sealed)}finally{sealed.fill(0)}
                parts.add(Part(id,used));total+=used;progress(total)
            }
            val out=ByteArrayOutputStream()
            DataOutputStream(out).use { data ->
                data.writeInt(1);data.writeUTF(name.take(160));data.writeLong(total);data.writeInt(parts.size)
                parts.forEach {data.writeUTF(it.id);data.writeInt(it.size)}
            }
            val plain=out.toByteArray()
            val sealed=try {Vault.seal(key,file,"file-manifest",plain)}finally{plain.fill(0)}
            // Distinct outer marker lets restore distinguish committed file containers.
            "ZTF1".toByteArray(Charsets.US_ASCII).copyInto(sealed,0)
            try {commit(file,sealed)}finally{sealed.fill(0)}
            return file
        } finally {buffer.fill(0)}
    }
    fun manifest(key:ByteArray,id:String,blob:ByteArray):Manifest {
        require(blob.size<=1024*1024 && blob.copyOfRange(0,4).toString(Charsets.US_ASCII)=="ZTF1")
        val legacy=blob.copyOf();"ZT01".toByteArray(Charsets.US_ASCII).copyInto(legacy,0)
        val opened=try {Vault.open(key,id,legacy)}finally{legacy.fill(0)}
        try {
            DataInputStream(ByteArrayInputStream(opened.data)).use { data ->
                require(data.readInt()==1)
                val name=data.readUTF();require(name.length in 1..160)
                val size=data.readLong();val count=data.readInt();require(count in 0..MAX_PARTS)
                val parts=(0 until count).map {
                    val part=data.readUTF();val length=data.readInt()
                    require(part.matches(Regex("[a-f0-9]{32}")) && length in 1..CHUNK)
                    Part(part,length)
                }
                require(data.read()==-1 && parts.map{it.id}.distinct().size==parts.size && parts.sumOf{it.size.toLong()}==size)
                val safe=name.replace(Regex("[\\\\/\\p{Cntrl}]"),"_").let {if(it.isBlank()||it=="."||it=="..") "restored-file" else it}
                return Manifest(safe,size,parts)
            }
        }finally{opened.data.fill(0)}
    }
    fun restore(key:ByteArray,manifest:Manifest,get:(String)->ByteArray,output:OutputStream) {
        for(part in manifest.parts) {
            check(!Thread.currentThread().isInterrupted)
            val blob=get(part.id)
            val opened=try {Vault.open(key,part.id,blob)}finally{blob.fill(0)}
            try {require(opened.data.size==part.size && opened.name=="chunk");output.write(opened.data)}finally{opened.data.fill(0)}
        }
    }
}
