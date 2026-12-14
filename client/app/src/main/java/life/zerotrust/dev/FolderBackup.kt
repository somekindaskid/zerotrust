package life.zerotrust.dev

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Bounded, in-memory ZIP of one explicitly selected SAF tree. Never retains URI permissions. */
object FolderBackup {
    const val MAX_ENTRIES = 100
    private const val MAX_DEPTH = 12
    private val columns = arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_FLAGS)
    data class Item(val uri: Uri, val path: String, val directory: Boolean)
    fun safeName(name: String): String {
        require(name.isNotBlank() && name != "." && name != ".." && name.length <= 160)
        require(name.none { it == '/' || it == '\\' || it in ":*?\"<>|" || it.code < 32 || it.code == 127 })
        require(!name.endsWith('.') && !name.endsWith(' '))
        val base = name.substringBefore('.').uppercase(java.util.Locale.ROOT)
        require(base !in setOf("CON","PRN","AUX","NUL") && !base.matches(Regex("(COM|LPT)[1-9]")))
        return name
    }
    fun inventory(resolver: ContentResolver, tree: Uri): List<Item> {
        require(DocumentsContract.isTreeUri(tree))
        val items = mutableListOf<Item>()
        val visited = mutableSetOf(DocumentsContract.getTreeDocumentId(tree))
        val paths = mutableSetOf<String>()
        fun visit(parent: String, prefix: String, depth: Int) {
            require(depth <= MAX_DEPTH)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent)
            requireNotNull(resolver.query(children,columns,null,null,null)).use { cursor ->
                while(cursor.moveToNext()) {
                    require(items.size < MAX_ENTRIES)
                    val id = requireNotNull(cursor.getString(0))
                    require(visited.add(id)) { "Repeated document" }
                    val name = safeName(requireNotNull(cursor.getString(1)))
                    val path = if(prefix.isEmpty()) name else "$prefix/$name"
                    require(path.toByteArray(Charsets.UTF_8).size <= 2048)
                    require(paths.add(path.lowercase(java.util.Locale.ROOT))) { "Duplicate folder path" }
                    val directory = cursor.getString(2) == Document.MIME_TYPE_DIR
                    require(cursor.getInt(3) and Document.FLAG_VIRTUAL_DOCUMENT == 0)
                    items.add(Item(DocumentsContract.buildDocumentUriUsingTree(tree,id),path,directory))
                    if(directory) visit(id,path,depth+1)
                }
            }
        }
        visit(DocumentsContract.getTreeDocumentId(tree),"",0)
        return items.toList()
    }
    fun zip(items: List<Item>, open: (Uri)->InputStream): ByteArray {
        require(items.size <= MAX_ENTRIES)
        val bytes = ByteArrayOutputStream()
        val bounded = object: OutputStream() {
            override fun write(b: Int) {
                require(bytes.size() < Vault.MAX_FILE) { "Archive exceeds limit" }
                bytes.write(b)
            }
            override fun write(b: ByteArray, off: Int, len: Int) {
                require(len <= Vault.MAX_FILE - bytes.size()) { "Archive exceeds limit" }
                bytes.write(b,off,len)
            }
        }
        var total = 0
        val buffer = ByteArray(8192)
        try {
            ZipOutputStream(bounded).use { zip ->
                for(item in items) {
                    check(!Thread.currentThread().isInterrupted)
                    zip.putNextEntry(ZipEntry(item.path + if(item.directory) "/" else "").apply { time = 315532800000L })
                    if(!item.directory) open(item.uri).use { input ->
                        while(true) {
                            check(!Thread.currentThread().isInterrupted)
                            val n = input.read(buffer)
                            if(n < 0) break
                            if(n == 0) continue
                            require(n <= Vault.MAX_FILE-total) { "Folder exceeds 8 MiB" }
                            total += n
                            zip.write(buffer,0,n)
                        }
                    }
                    zip.closeEntry()
                }
            }
            return bytes.toByteArray()
        } finally { buffer.fill(0); bytes.reset() }
    }
}
