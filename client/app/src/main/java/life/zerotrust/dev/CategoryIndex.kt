package life.zerotrust.dev

import java.io.*

class CategoryIndex {
    val categories=linkedSetOf<String>()
    val assignments=linkedMapOf<String,String>()
    fun add(name:String){
        require(name==name.trim()&&name.length in 1..40&&name.none{it.code<32||it=='/'||it=='\\'})
        require(categories.size<30&&categories.none{it.equals(name,true)}&&name !in setOf("All files","Uncategorized"))
        categories.add(name)
    }
    fun assign(id:String,category:String?){
        require(id.removePrefix("file:").matches(Regex("[a-f0-9]{32}")))
        if(category==null)assignments.remove(id)else{require(category in categories);require(assignments.size<10000||id in assignments);assignments[id]=category}
    }
    fun remove(name:String){categories.remove(name);assignments.entries.removeAll{it.value==name}}
    fun encode():ByteArray=ByteArrayOutputStream().let{out->DataOutputStream(out).use{data->data.writeInt(1);data.writeInt(categories.size);categories.forEach{data.writeUTF(it)};data.writeInt(assignments.size);assignments.forEach{(id,category)->data.writeUTF(id);data.writeUTF(category)}};out.toByteArray()}
    companion object {
        fun decode(bytes:ByteArray):CategoryIndex {
            require(bytes.size<=1024*1024)
            return CategoryIndex().apply{DataInputStream(ByteArrayInputStream(bytes)).use{data->
                require(data.readInt()==1);val count=data.readInt();require(count in 0..30);repeat(count){add(data.readUTF())}
                val items=data.readInt();require(items in 0..10000);repeat(items){val id=data.readUTF();require(id !in assignments);assign(id,data.readUTF())};require(data.read()==-1)
            }}
        }
    }
}
