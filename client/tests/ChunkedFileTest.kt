package life.zerotrust.dev

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

fun main(args:Array<String>) {
    val key=Vault.key(Vault.newKey())
    if(args.isNotEmpty()) {
        val transport=BackupTransport(ServerEndpoint.LOCAL,requireNotNull(System.getenv("ZT_TEST_DEVICE")),requireNotNull(System.getenv("ZT_TEST_TOKEN")))
        val bytes=ByteArray(12*1024*1024+53){(it*17).toByte()}
        val id=ChunkedFile.upload(key,"large-synthetic.bin",ByteArrayInputStream(bytes),{path,blob->transport.putPart(path.substringBefore('/'),path.substringAfter('/'),blob)},{file,blob->transport.putPart(file,"manifest",blob)},{})
        val manifest=ChunkedFile.manifest(key,id,transport.request("GET",id,filePart="manifest"))
        val out=ByteArrayOutputStream();ChunkedFile.restore(key,manifest,{transport.request("GET",id,filePart=it)},out)
        check(out.toByteArray().contentEquals(bytes))
        transport.request("DELETE",id,filePart="delete")
        key.fill(0);println("PASS: 12MiB real Kotlin/Node chunked encrypted upload, read-back, restore and delete")
        return
    }
    for(size in listOf(0,1,ChunkedFile.CHUNK,9*1024*1024+71)) {
        val source=ByteArray(size){(it*31).toByte()}
        val stored=mutableMapOf<String,ByteArray>();var manifest:ByteArray?=null
        val id=ChunkedFile.upload(key,"synthetic.bin",ByteArrayInputStream(source),{path,blob->stored[path.substringAfter('/')]=blob.copyOf()},{_,blob->manifest=blob.copyOf()},{})
        val parsed=ChunkedFile.manifest(key,id,manifest!!)
        check(parsed.size==size.toLong())
        val out=ByteArrayOutputStream()
        ChunkedFile.restore(key,parsed,{stored.getValue(it).copyOf()},out)
        check(out.toByteArray().contentEquals(source))
        if(parsed.parts.isNotEmpty()) {
            check(runCatching {ChunkedFile.restore(key,parsed,{stored.getValue(it).copyOf().apply{this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte()}},ByteArrayOutputStream())}.isFailure)
        }
        check(runCatching {ChunkedFile.manifest(Vault.key(Vault.newKey()),id,manifest!!)}.isFailure)
    }
    key.fill(0)
    println("PASS: empty/boundary/9MiB chunked round trip, wrong key and corrupted chunk rejection")
}
