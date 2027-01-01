package life.zerotrust.dev

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** Only immediate children of an explicitly granted SAF tree; never scans device storage. */
object SelectedFolderExplorer {
    class WriteFailure(val partialMayRemain:Boolean):java.io.IOException()
    class ReadOnly:IllegalStateException()
    class Duplicate:IllegalArgumentException()
    fun createText(resolver:ContentResolver,tree:Uri,parent:String,name:String,bytes:ByteArray) {
        LocalTextRules.filename(name);require(bytes.size<=65536)
        val parentUri=DocumentsContract.buildDocumentUriUsingTree(tree,parent)
        resolver.query(parentUri,arrayOf(Document.COLUMN_FLAGS),null,null,null)?.use{cursor->
            if(!cursor.moveToFirst() || cursor.getInt(0) and Document.FLAG_DIR_SUPPORTS_CREATE==0)throw ReadOnly()
        } ?: throw SecurityException("Folder access unavailable")
        val children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent)
        requireNotNull(resolver.query(children,arrayOf(Document.COLUMN_DISPLAY_NAME),null,null,null)).use{cursor->
            var count=0
            while(cursor.moveToNext()){require(++count<=500);if(cursor.getString(0).equals(name,ignoreCase=true))throw Duplicate()}
        }
        val created=requireNotNull(DocumentsContract.createDocument(resolver,parentUri,"text/plain",name)) {"Provider is read-only or access was revoked"}
        try {requireNotNull(resolver.openOutputStream(created,"wt")).use{it.write(bytes)}}
        catch(e:Exception){val removed=runCatching{DocumentsContract.deleteDocument(resolver,created)}.getOrDefault(false);throw WriteFailure(!removed)}
    }
    data class Entry(val id:String,val name:String,val directory:Boolean,val size:Long?)
    fun list(resolver:ContentResolver,tree:Uri,parent:String):List<Entry> {
        require(DocumentsContract.isTreeUri(tree))
        val uri=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent)
        val columns=arrayOf(Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_FLAGS)
        val rows=mutableListOf<Entry>()
        var scanned=0
        requireNotNull(resolver.query(uri,columns,null,null,null)).use { cursor ->
            while(cursor.moveToNext()) {
                require(++scanned<=500) { "Folder has more than 500 entries" }
                val flags=cursor.getInt(4)
                if(flags and Document.FLAG_VIRTUAL_DOCUMENT!=0) continue
                val id=requireNotNull(cursor.getString(0)); val name=requireNotNull(cursor.getString(1))
                require(id.length<=4096 && name.length<=1024)
                rows.add(Entry(id,name,cursor.getString(2)==Document.MIME_TYPE_DIR,if(cursor.isNull(3)) null else cursor.getLong(3)))
            }
        }
        require(rows.map { it.id }.distinct().size==rows.size)
        return rows.sortedWith(compareByDescending<Entry> { it.directory }.thenBy { it.name.lowercase(java.util.Locale.ROOT) })
    }
}
