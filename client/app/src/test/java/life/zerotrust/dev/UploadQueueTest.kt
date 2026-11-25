package life.zerotrust.dev

import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Random
import org.junit.Test
import org.junit.Assert.*

class UploadQueueTest {
    @Test fun restartResumeAndDeviceBinding() {
        val root=Files.createTempDirectory("zt-queue").toFile()
        try {
            val device=Vault.newId()
            val key=Vault.key(Vault.newKey())
            val original=ByteArray(9*1024*1024).also { Random(19).nextBytes(it) }
            val source=ChunkedSnapshot.Source("synthetic.bin") { ByteArrayInputStream(original) }
            val id=UploadQueue(root).prepare(device,key,listOf(source))
            val stored=linkedMapOf<String,ByteArray>()
            var attempts=0
            assertTrue(runCatching {
                UploadQueue(root).resume(device,key,{ oid,blob ->
                    attempts++
                    if(attempts==2) error("simulated connection loss")
                    stored[oid]=blob.copyOf()
                })
            }.isFailure)
            assertEquals(1,stored.size)
            assertTrue(UploadQueue(root).exists())
            var unexpectedUploads=0
            assertTrue(runCatching {
                UploadQueue(root).resume(Vault.newId(),key,{ _,_ -> unexpectedUploads++ })
            }.isFailure)
            assertTrue(runCatching {
                UploadQueue(root).resume(device,Vault.key(Vault.newKey()),{ _,_ -> unexpectedUploads++ })
            }.isFailure)
            assertTrue(runCatching {
                UploadQueue(root).resume(device,key,{ _,_ -> unexpectedUploads++ },paused={true})
            }.isFailure)
            assertEquals(0,unexpectedUploads)
            val first=stored.keys.single()
            val completed=UploadQueue(root).resume(device,key,{ oid,blob ->
                assertNotEquals(first,oid)
                stored[oid]=blob.copyOf()
            })
            assertEquals(id,completed)
            assertEquals(id,stored.keys.last())
            assertFalse(UploadQueue(root).exists())
            val opened=Vault.open(key,id,stored.getValue(id))
            val manifest=ChunkedSnapshot.decode(opened.data)
            assertTrue(manifest.parts.size>=3)
            assertEquals(manifest.parts.size+1,stored.size)
        } finally { root.deleteRecursively() }
    }
    @Test fun discardIsExplicitAndIncompleteQueueCannotResume() {
        val root=Files.createTempDirectory("zt-queue").toFile()
        try {
            File(root,"pending").mkdir()
            val queue=UploadQueue(root)
            assertTrue(queue.exists())
            assertTrue(runCatching {
                queue.resume(Vault.newId(),Vault.key(Vault.newKey()),{ _,_ -> error("unexpected upload") })
            }.isFailure)
            queue.discard()
            assertFalse(queue.exists())
        } finally { root.deleteRecursively() }
    }
}
