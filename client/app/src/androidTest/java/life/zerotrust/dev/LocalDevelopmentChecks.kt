package life.zerotrust.dev

import android.app.Activity
import android.app.Instrumentation
import android.net.Uri
import android.os.Bundle
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

/** Run only on a disposable debug install with synthetic data. */
class LocalDevelopmentChecks : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }
    override fun onStart() {
        val report = Bundle()
        try {
            checkPairing()
            checkFolder()
            report.putString("stream","\nPASS: local credential persistence, explicit forget, archive contents, unsafe names and size bounds\n")
            finish(Activity.RESULT_OK,report)
        } catch (_: Throwable) {
            report.putString("stream","\nFAIL: development check failed; use a disposable unpaired debug install\n")
            finish(Activity.RESULT_CANCELED,report)
        }
    }
    private fun checkPairing() {
        val first = PairingStore(targetContext)
        check(!first.exists()) { "Do not run against saved credentials" }
        val sample = PairingStore.Credentials("0123456789abcdef0123456789abcdef",Vault.newKey())
        try {
            check(first.load()==null)
            first.save(sample)
            val reopened = PairingStore(targetContext)
            check(reopened.load()==sample)
            check(runCatching { reopened.save(sample) }.isFailure)
            reopened.forget()
            check(PairingStore(targetContext).load()==null)
        } finally { first.forget() }
    }
    private fun checkFolder() {
        val uri = Uri.parse("content://test.invalid/fixture")
        val items = listOf(FolderBackup.Item(uri,"nested",true),FolderBackup.Item(uri,"nested/sample.txt",false))
        val data = "synthetic contents".toByteArray()
        val archive = FolderBackup.zip(items) { ByteArrayInputStream(data) }
        ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
            check(zip.nextEntry.name=="nested/")
            zip.closeEntry()
            check(zip.nextEntry.name=="nested/sample.txt")
            check(zip.readBytes().contentEquals(data))
            zip.closeEntry()
            check(zip.nextEntry==null)
        }
        for (name in listOf("..","../bad","bad/name","bad\\name","NUL.txt","bad:stream","bad.")) {
            check(runCatching { FolderBackup.safeName(name) }.isFailure)
        }
        check(FolderBackup.safeName("notes.txt")=="notes.txt")
        check(runCatching { FolderBackup.zip(listOf(FolderBackup.Item(uri,"large",false))) {
            object: InputStream() {
                var left=Vault.MAX_FILE+1
                override fun read():Int = if(left-- > 0) 0 else -1
                override fun read(b:ByteArray,off:Int,len:Int):Int {
                    if(left<=0)return -1
                    val n=minOf(left,len); b.fill(0,off,off+n);left-=n;return n
                }
            }
        } }.isFailure)
    }
}
