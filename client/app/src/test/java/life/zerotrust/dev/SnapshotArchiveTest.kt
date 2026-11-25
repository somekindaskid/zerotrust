package life.zerotrust.dev

import java.io.ByteArrayInputStream
import java.time.Instant
import java.util.zip.ZipInputStream
import org.junit.Test
import org.junit.Assert.*

class SnapshotArchiveTest {
    @Test fun encryptedArchiveRoundTrip() {
        val entries = listOf(SnapshotArchive.Entry("../notes.txt","one".toByteArray()),
            SnapshotArchive.Entry("notes.txt","two".toByteArray()),
            SnapshotArchive.Entry("notes.txt",byteArrayOf()))
        val archive = SnapshotArchive.create(entries,Instant.parse("2026-01-01T00:00:00Z"))
        val key = Vault.key(Vault.newKey())
        val id = Vault.newId()
        val sealed = Vault.sealSnapshot(key,id,archive.name,archive.data)
        assertEquals("ZT02",sealed.copyOfRange(0,4).toString(Charsets.US_ASCII))
        val opened = Vault.open(key,id,sealed)
        assertEquals(archive.name,opened.name)
        val decoded = linkedMapOf<String,ByteArray>()
        ZipInputStream(ByteArrayInputStream(opened.data)).use { zip ->
            while (true) {
                val next = zip.nextEntry ?: break
                decoded[next.name] = zip.readBytes()
                zip.closeEntry()
            }
        }
        assertEquals(4,decoded.size)
        assertFalse(decoded.keys.any { it.split('/').contains("..") })
        assertArrayEquals(entries[0].data,decoded.values.elementAt(0))
        assertArrayEquals(entries[1].data,decoded.values.elementAt(1))
        assertTrue(decoded.containsKey("snapshot-info.txt"))
        val modified = sealed.copyOf()
        modified[3] = '1'.code.toByte()
        assertTrue(runCatching { Vault.open(key,id,modified) }.isFailure)
        assertTrue(runCatching { Vault.open(Vault.key(Vault.newKey()),id,sealed) }.isFailure)
    }

    @Test fun bounds() {
        assertTrue(runCatching { SnapshotArchive.create(emptyList()) }.isFailure)
        assertTrue(runCatching {
            SnapshotArchive.create(List(SnapshotArchive.MAX_FILES+1) { SnapshotArchive.Entry("x",byteArrayOf()) })
        }.isFailure)
        assertTrue(runCatching {
            SnapshotArchive.create(listOf(SnapshotArchive.Entry("x",ByteArray(SnapshotArchive.MAX_TOTAL+1))))
        }.isFailure)
    }
}
