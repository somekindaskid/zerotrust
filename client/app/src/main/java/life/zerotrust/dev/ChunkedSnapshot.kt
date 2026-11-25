package life.zerotrust.dev

import java.io.*
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Development-only streaming ZIP over the existing authenticated object format. */
object ChunkedSnapshot {
    const val CHUNK_BYTES = 4 * 1024 * 1024
    const val MAX_CHUNKS = 2048
    const val MAX_FILES = 256
    const val MAX_BYTES = 8L * 1024 * 1024 * 1024
    const val MANIFEST_NAME = "stream-manifest-v1"
    const val CHUNK_NAME = "stream-chunk-v1"
    private val idPattern = Regex("[a-f0-9]{32}")

    data class Source(val name: String, val open: () -> InputStream)
    data class Part(val id: String, val bytes: Int)
    data class Manifest(val name: String, val parts: List<Part>) {
        val bytes: Long get() = parts.sumOf { it.bytes.toLong() }
        init {
            require(name.matches(Regex("snapshot-[0-9A-Za-z.\\-]+\\.zip")) && name.length <= 100)
            require(parts.size in 1..MAX_CHUNKS && parts.map { it.id }.distinct().size == parts.size)
            require(parts.all { idPattern.matches(it.id) && it.bytes in 1..CHUNK_BYTES })
            require(parts.dropLast(1).all { it.bytes == CHUNK_BYTES } && bytes <= MAX_BYTES)
        }
    }

    fun encode(m: Manifest): ByteArray {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).use { d ->
            d.writeInt(1); d.writeUTF(m.name); d.writeInt(m.parts.size)
            for (p in m.parts) { d.writeUTF(p.id); d.writeInt(p.bytes) }
        }
        return out.toByteArray()
    }

    fun decode(data: ByteArray): Manifest {
        require(data.size <= 128 * 1024)
        return DataInputStream(ByteArrayInputStream(data)).use { d ->
            require(d.readInt() == 1)
            val name = d.readUTF(); val count = d.readInt()
            require(count in 1..MAX_CHUNKS)
            val parts = List(count) { Part(d.readUTF(),d.readInt()) }
            require(d.read() == -1)
            Manifest(name,parts)
        }
    }

    private class Sink(private val send: (ByteArray) -> Part) : OutputStream() {
        private val buffer = ByteArray(CHUNK_BYTES)
        private var used = 0
        private var failed = false
        val parts = mutableListOf<Part>()
        override fun write(b: Int) { check(!failed); buffer[used++] = b.toByte(); if(used == buffer.size) emit() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            check(!failed)
            require(off >= 0 && len >= 0 && off <= b.size - len)
            var start = off; var remaining = len
            while(remaining > 0) {
                val n = minOf(remaining,buffer.size-used)
                b.copyInto(buffer,used,start,start+n); used += n; start += n; remaining -= n
                if(used == buffer.size) emit()
            }
        }
        private fun emit() {
            check(!failed)
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            require(parts.size < MAX_CHUNKS) { "Snapshot chunk limit" }
            val bytes = buffer.copyOf(used)
            try {
                val part = send(bytes)
                require(part.bytes == bytes.size)
                parts.add(part)
            } catch(e: Exception) { failed = true; throw e } finally { bytes.fill(0); buffer.fill(0); used = 0 }
        }
        fun finish() { if(used > 0) emit() }
        fun clear() { buffer.fill(0); used = 0 }
    }

    /** PUT receives one immutable ciphertext at a time. Manifest is published last. */
    fun backup(key: ByteArray, sources: List<Source>, put: (String,ByteArray)->Unit,
               progress: (Int,Long)->Unit = { _,_ -> }, now: Instant = Instant.now(), reuse: (Int,ByteArray)->Part? = { _,_ -> null }): String {
        require(sources.size in 1..MAX_FILES)
        var sent = 0L; var count = 0
        val sink = Sink { bytes ->
            val reused = reuse(count,bytes)
            val part = if(reused != null) {
                require(reused.bytes == bytes.size)
                reused
            } else {
                val id = Vault.newId()
                val blob = Vault.sealChunk(key,id,CHUNK_NAME,bytes)
                try { put(id,blob) } finally { blob.fill(0) }
                Part(id,bytes.size)
            }
            sent += bytes.size; count++
            progress(count,sent)
            part
        }
        val buf = ByteArray(64 * 1024)
        val metadata = StringBuilder("Original names: UTF-8/base64url.\n")
        var sourceBytes = 0L
        try {
            ZipOutputStream(sink).use { zip ->
                sources.forEachIndexed { index, source ->
                    val rawName = source.name.toByteArray(Charsets.UTF_8)
                    require(rawName.size in 1..4096)
                    val safe = source.name.map { ch ->
                        if(Character.isISOControl(ch) || ch in "\\/:*?\"<>|") '_' else ch
                    }.joinToString("").trim().trimEnd('.').take(100).ifBlank { "file" }
                    val name = "files/" + (index+1).toString().padStart(4,'0') + "_" + safe
                    zip.putNextEntry(ZipEntry(name).apply { time = 946684800000L })
                    source.open().use { input ->
                        while(true) {
                            if(Thread.currentThread().isInterrupted) throw InterruptedException()
                            val n = input.read(buf)
                            if(n < 0) break
                            require(n > 0)
                            sourceBytes += n
                            require(sourceBytes <= MAX_BYTES) { "Source byte limit" }
                            zip.write(buf,0,n)
                        }
                    }
                    zip.closeEntry()
                    metadata.append(name).append('\t')
                        .append(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(rawName)).append('\n')
                }
                zip.putNextEntry(ZipEntry("snapshot-info.txt").apply { time = 946684800000L })
                zip.write(metadata.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            sink.finish()
            val manifest = Manifest("snapshot-"+now.toString().replace(':','-')+".zip",sink.parts.toList())
            val id = Vault.newId()
            val bytes = encode(manifest)
            try {
                val sealed = Vault.sealManifest(key,id,MANIFEST_NAME,bytes)
                try { put(id,sealed) } finally { sealed.fill(0) }
            } finally { bytes.fill(0) }
            return id
        } finally { buf.fill(0); sink.clear() }
    }

    fun restore(key: ByteArray, m: Manifest, get: (String)->ByteArray, output: OutputStream,
                progress: (Int,Long)->Unit = { _,_ -> }) {
        var total = 0L
        m.parts.forEachIndexed { index, part ->
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            val blob = get(part.id)
            val opened = try {
                require(Vault.kind(blob) == "ZT03")
                Vault.open(key,part.id,blob)
            } finally { blob.fill(0) }
            try {
                require(opened.name == CHUNK_NAME && opened.data.size == part.bytes)
                output.write(opened.data)
                total += opened.data.size
                progress(index+1,total)
            } finally { opened.data.fill(0) }
        }
        require(total == m.bytes)
    }
}
