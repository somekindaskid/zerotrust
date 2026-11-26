package life.zerotrust.dev

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Bounded manual snapshot format; the entire archive is encrypted before upload. */
object SnapshotArchive {
    const val MAX_FILES = 32
    const val MAX_TOTAL = 7 * 1024 * 1024
    data class Entry(val name: String, val data: ByteArray)
    data class Archive(val name: String, val data: ByteArray)

    fun create(entries: List<Entry>, created: Instant = Instant.now()): Archive {
        require(entries.size in 1..MAX_FILES)
        require(entries.sumOf { it.data.size.toLong() } <= MAX_TOTAL)
        val out = ByteArrayOutputStream()
        val manifest = StringBuilder("zerotrust snapshot v1\nCreated UTC: ").append(created)
            .append("\nOriginal names are UTF-8/base64url encoded.\narchive path\toriginal name\tbytes\n")
        ZipOutputStream(out).use { zip ->
            entries.forEachIndexed { index, entry ->
                val nameBytes = entry.name.toByteArray(Charsets.UTF_8)
                require(nameBytes.size in 1..4096)
                val safe = entry.name.map { ch ->
                    if (Character.isISOControl(ch) || ch in "\\/:*?\"<>|") '_' else ch
                }.joinToString("").trim().trimEnd('.').take(100).ifBlank { "file" }
                val path = "files/" + (index + 1).toString().padStart(3, '0') + "_" + safe
                zip.putNextEntry(ZipEntry(path).apply { time = created.toEpochMilli() })
                zip.write(entry.data)
                zip.closeEntry()
                manifest.append(path).append('\t')
                    .append(Base64.getUrlEncoder().withoutPadding().encodeToString(nameBytes))
                    .append('\t').append(entry.data.size).append('\n')
            }
            zip.putNextEntry(ZipEntry("snapshot-info.txt").apply { time = created.toEpochMilli() })
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        val bytes = out.toByteArray()
        require(bytes.size <= Vault.MAX_FILE) { "Snapshot archive exceeds encrypted object limit" }
        return Archive("snapshot-" + created.toString().replace(':','-') + ".zip",bytes)
    }
}
