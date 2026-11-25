package life.zerotrust.dev

import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.time.Instant
import java.util.Random
import org.junit.Test
import org.junit.Assert.*

class IncrementalQueueTest {
    @Test fun unchangedChunksAreReusedOnlyAfterAuthentication() {
        val root=Files.createTempDirectory("zt-incremental").toFile()
        try {
            val key=Vault.key(Vault.newKey()); val device=Vault.newId()
            val bytes=ByteArray(9*1024*1024).also { Random(5).nextBytes(it) }
            val source=ChunkedSnapshot.Source("sample.bin") { ByteArrayInputStream(bytes) }
            val stored=linkedMapOf<String,ByteArray>()
            val base=ChunkedSnapshot.backup(key,listOf(source),{ id,blob -> stored[id]=blob.copyOf() },
                now=Instant.parse("2026-01-01T00:00:00Z"))
            val manifest=ChunkedSnapshot.decode(Vault.open(key,base,stored.getValue(base)).data)
            val q=UploadQueue(root)
            q.prepare(device,key,listOf(source),manifest,{ id -> stored.getValue(id).copyOf() })
            val uploaded=mutableListOf<String>()
            val next=q.resume(device,key,{ id,blob -> uploaded.add(id); stored[id]=blob.copyOf() },
                alreadyPresent={ id,blob -> stored[id]?.contentEquals(blob)==true })
            assertEquals(listOf(next),uploaded)
            val updated=ChunkedSnapshot.decode(Vault.open(key,next,stored.getValue(next)).data)
            assertEquals(manifest.parts,updated.parts)
            assertNotEquals(base,next)
            val damaged=stored.getValue(manifest.parts.first().id).copyOf()
            damaged[damaged.lastIndex]=(damaged.last().toInt() xor 1).toByte()
            assertTrue(runCatching {
                q.prepare(device,key,listOf(source),manifest,{ id ->
                    if(id==manifest.parts.first().id) damaged.copyOf() else stored.getValue(id).copyOf()
                })
            }.isFailure)
        } finally { root.deleteRecursively() }
    }
}
