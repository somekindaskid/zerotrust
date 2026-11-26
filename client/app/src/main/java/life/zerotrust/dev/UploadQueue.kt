package life.zerotrust.dev

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** One explicit, app-private, ciphertext-only pending snapshot. No saved access token. */
class UploadQueue(private val root: File) {
    private val pattern = Regex("[a-f0-9]{32}")
    private val job = File(root,"pending")
    private val ready = File(job,"ready")
    private val checkpoint = File(job,"checkpoint")

    private fun <T> locked(action: () -> T): T {
        check(root.isDirectory || root.mkdirs())
        RandomAccessFile(File(root,"queue.lock"),"rw").use { lockFile ->
            val lock = checkNotNull(lockFile.channel.tryLock()) { "Queue is busy" }
            try { return action() } finally { lock.release() }
        }
    }

    private fun atomic(file: File, bytes: ByteArray) {
        val temporary = File(file.parentFile,file.name+".tmp")
        FileOutputStream(temporary).use { it.write(bytes); it.fd.sync() }
        Files.move(temporary.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
    }
    private fun blob(id: String): File {
        require(pattern.matches(id))
        return File(job,id)
    }
    private fun read(file: File, max: Int): ByteArray {
        require(file.isFile && file.length() in 1..max.toLong())
        return file.inputStream().use { input ->
            val result = ByteArray(file.length().toInt())
            var off=0
            while(off<result.size) {
                val n=input.read(result,off,result.size-off)
                require(n>0); off+=n
            }
            require(input.read()==-1)
            result
        }
    }
    fun exists(): Boolean = job.exists()

    fun prepare(device: String, key: ByteArray, sources: List<ChunkedSnapshot.Source>,
                baseline: ChunkedSnapshot.Manifest? = null, fetch: ((String)->ByteArray)? = null,
                endpoint: String = Endpoint.LOCAL, progress: (Int,Long)->Unit = { _,_ -> }) = locked {
        require(pattern.matches(device))
        check(!job.exists()) { "Resume or discard the existing queued snapshot first" }
        check(job.mkdir())
        try {
            require((baseline == null) == (fetch == null))
            val id = ChunkedSnapshot.backup(key,sources,{ id, data ->
                check(root.usableSpace > data.size.toLong()+64L*1024*1024) { "Insufficient local storage" }
                check(!blob(id).exists())
                atomic(blob(id),data)
            },progress,reuse={ index, plain ->
                val prior=baseline?.parts?.getOrNull(index)
                if(prior == null || prior.bytes != plain.size) null
                else {
                    val data=requireNotNull(fetch)(prior.id)
                    try {
                        require(Vault.kind(data)=="ZT03")
                        val opened=Vault.open(key,prior.id,data)
                        try {
                            require(opened.name==ChunkedSnapshot.CHUNK_NAME && opened.data.size==prior.bytes)
                            if(!opened.data.contentEquals(plain)) null
                            else {
                                check(root.usableSpace > data.size.toLong()+64L*1024*1024)
                                check(!blob(prior.id).exists())
                                atomic(blob(prior.id),data)
                                atomic(File(job,"reuse-"+prior.id),byteArrayOf(1))
                                prior
                            }
                        } finally { opened.data.fill(0) }
                    } finally { data.fill(0) }
                }
            })
            // The encrypted queue binding prevents accidental upload under a different device.
            val binding = Vault.seal(key,id,"queued-device-v1",(device+"\n"+Endpoint.normalize(endpoint,true)).toByteArray(Charsets.US_ASCII))
            try { atomic(File(job,"binding"),binding) } finally { binding.fill(0) }
            atomic(checkpoint,"0".toByteArray(Charsets.US_ASCII))
            atomic(ready,id.toByteArray(Charsets.US_ASCII))
            id
        } catch(e: Exception) {
            // No network calls occur during preparation.
            job.deleteRecursively()
            throw e
        }
    }

    fun resume(device: String,key: ByteArray, put: (String,ByteArray)->Unit,
               progress: (Int,Long)->Unit = { _,_ -> }, paused: ()->Boolean = { false }, alreadyPresent: (String,ByteArray)->Boolean = { _,_ -> false }, endpoint: String = Endpoint.LOCAL, totals: (Int,Long)->Unit = { _,_ -> }): String = locked {
        require(pattern.matches(device))
        val id=read(ready,32).toString(Charsets.US_ASCII)
        require(pattern.matches(id))
        val binding=Vault.open(key,id,read(File(job,"binding"),8192))
        try {
            val origin=Endpoint.normalize(endpoint,true)
            val expected=(device+"\n"+origin).toByteArray(Charsets.US_ASCII)
            val legacy=origin==Endpoint.LOCAL && binding.data.contentEquals(device.toByteArray(Charsets.US_ASCII))
            require(binding.name=="queued-device-v1" && (binding.data.contentEquals(expected)||legacy)) { "Queue belongs to another device or endpoint" }
        } finally { binding.data.fill(0) }
        val manifestBlob=read(blob(id),Vault.MAX_FILE+8192)
        try {
            require(Vault.kind(manifestBlob)=="ZT04")
            val opened=Vault.open(key,id,manifestBlob)
            val manifest=try {
                require(opened.name==ChunkedSnapshot.MANIFEST_NAME)
                ChunkedSnapshot.decode(opened.data)
            } finally { opened.data.fill(0) }
            val next=read(checkpoint,16).toString(Charsets.US_ASCII).toInt()
            require(next in 0..manifest.parts.size)
            // An acknowledgement is not proof the server still holds the object.
            // Reconcile every previously acknowledged chunk before publishing a manifest.
            totals(manifest.parts.size,manifest.bytes)
            var sent=0L
            progress(0,sent)
            for(i in manifest.parts.indices) {
                if(paused() || Thread.currentThread().isInterrupted) throw InterruptedException("Upload paused")
                val part=manifest.parts[i]
                val data=read(blob(part.id),Vault.MAX_FILE+8192)
                try {
                    require(Vault.kind(data)=="ZT03")
                    val validated=Vault.open(key,part.id,data)
                    try {
                        require(validated.name==ChunkedSnapshot.CHUNK_NAME && validated.data.size==part.bytes)
                    } finally { validated.data.fill(0) }
                    val shouldCheck = i < next || File(job,"reuse-"+part.id).isFile
                    if(!shouldCheck || !alreadyPresent(part.id,data)) put(part.id,data)
                } finally { data.fill(0) }
                // If the process dies before the checkpoint, resend identical ciphertext.
                if(i>=next) atomic(checkpoint,(i+1).toString().toByteArray(Charsets.US_ASCII))
                sent+=part.bytes; progress(i+1,sent)
            }
            if(paused() || Thread.currentThread().isInterrupted) throw InterruptedException("Upload paused")
            put(id,manifestBlob)
            // Publication succeeded. Failed local cleanup can be retried idempotently.
            check(job.deleteRecursively()) { "Snapshot uploaded; local queue cleanup failed" }
            id
        } finally { manifestBlob.fill(0) }
    }

    fun discard() = locked { check(!job.exists() || job.deleteRecursively()) }
}
