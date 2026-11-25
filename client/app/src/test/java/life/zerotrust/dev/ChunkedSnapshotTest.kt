package life.zerotrust.dev

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.ZipInputStream
import org.junit.Test
import org.junit.Assert.*

class ChunkedSnapshotTest {
    @Test fun largeSnapshotRoundTripAndTamperRejection() {
        val original = ByteArray(9 * 1024 * 1024).also { Random(7).nextBytes(it) }
        val key = Vault.key(Vault.newKey())
        val objects = linkedMapOf<String,ByteArray>()
        val id = ChunkedSnapshot.backup(key,listOf(
            ChunkedSnapshot.Source("../file.bin") { ByteArrayInputStream(original) }
        ), { objectId, blob -> objects[objectId] = blob.copyOf() })
        assertEquals(id,objects.keys.last())
        assertEquals("ZT04",Vault.kind(objects.getValue(id)))
        val opened = Vault.open(key,id,objects.getValue(id))
        assertEquals(ChunkedSnapshot.MANIFEST_NAME,opened.name)
        val m = ChunkedSnapshot.decode(opened.data)
        assertTrue(m.parts.size >= 3)
        assertEquals(m.parts.size+1,objects.size)
        assertTrue(m.parts.all { it.bytes <= ChunkedSnapshot.CHUNK_BYTES })
        val restored = ByteArrayOutputStream()
        ChunkedSnapshot.restore(key,m,{ objects.getValue(it).copyOf() },restored)
        ZipInputStream(ByteArrayInputStream(restored.toByteArray())).use { zip ->
            assertTrue(zip.nextEntry.name.startsWith("files/"))
            assertArrayEquals(original,zip.readBytes())
            assertEquals("snapshot-info.txt",zip.nextEntry.name)
        }
        val bad = m.parts.last().id
        assertTrue(runCatching {
            ChunkedSnapshot.restore(key,m,{ part ->
                objects.getValue(part).copyOf().apply {
                    if(part==bad) this[lastIndex]=(this[lastIndex].toInt() xor 1).toByte()
                }
            },ByteArrayOutputStream())
        }.isFailure)
        assertTrue(runCatching {
            ChunkedSnapshot.restore(key,m,{ part ->
                if(part==bad) error("missing chunk") else objects.getValue(part).copyOf()
            },ByteArrayOutputStream())
        }.isFailure)
        assertTrue(runCatching { Vault.open(Vault.key(Vault.newKey()),id,objects.getValue(id)) }.isFailure)
        assertTrue(runCatching { ChunkedSnapshot.decode(opened.data + byteArrayOf(0)) }.isFailure)
        assertTrue(runCatching { ChunkedSnapshot.Manifest(m.name,listOf(m.parts[0],m.parts[0])) }.isFailure)
    }
    @Test fun failedUploadDoesNotPublishManifest() {
        val source = ByteArray(9 * 1024 * 1024).also { Random(8).nextBytes(it) }
        val types = mutableListOf<String>()
        assertTrue(runCatching {
            ChunkedSnapshot.backup(Vault.key(Vault.newKey()),listOf(
                ChunkedSnapshot.Source("test.bin") { ByteArrayInputStream(source) }
            ), { _,blob ->
                types.add(Vault.kind(blob))
                error("simulated transport failure")
            })
        }.isFailure)
        assertFalse(types.contains("ZT04"))
    }
}
