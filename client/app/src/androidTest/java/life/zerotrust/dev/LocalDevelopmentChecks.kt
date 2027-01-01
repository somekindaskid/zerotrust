package life.zerotrust.dev

import android.app.Activity
import android.app.Instrumentation
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.TextView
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
            checkEndpoint()
            checkQr()
            checkScannerInitialization()
            checkPairing()
            checkFolder()
            checkAdaptiveLayout()
            checkGuidedScreens()
            checkRecoveryPolicy()
            report.putString("stream","\nPASS: endpoint validation, credential persistence, explicit forget, archive contents, unsafe names, size bounds and adaptive layout\n")
            finish(Activity.RESULT_OK,report)
        } catch (_: Throwable) {
            report.putString("stream","\nFAIL: development check failed; use a disposable unpaired debug install\n")
            finish(Activity.RESULT_CANCELED,report)
        }
    }
    private fun checkEndpoint() {
        check(ServerEndpoint.normalize("http://127.0.0.1:8787/")==ServerEndpoint.LOCAL)
        check(ServerEndpoint.normalize("https://BACKUP.example.com:443/")=="https://backup.example.com")
        check(ServerEndpoint.normalize("https://192.168.1.5:8787")=="https://192.168.1.5:8787")
        for (bad in listOf("http://192.168.1.5:8787","http://127.0.0.1:9000","https://user@backup.example.com","https://backup.example.com/path","https://backup.example.com?key=x","https://backup.example.com#x","https://backup.example.com:99999","ftp://backup.example.com","backup.example.com")) {
            check(runCatching { ServerEndpoint.normalize(bad) }.isFailure)
        }
    }
    private fun checkRecoveryPolicy() {
        check(ScreenshotInbox.expired(1,1+ScreenshotInbox.MAX_AGE+1))
        check(!ScreenshotInbox.expired(100,101))
        check(ScreenshotInbox.expired(200,100))
        val saved=RecoveryKeyStore(targetContext)
        if(!saved.exists()) check(runCatching { saved.prepareLoad() }.isFailure)
        check(ThemePalette.index(-1)==0 && ThemePalette.index(999)==0)
        check(ThemePalette.names.size==ThemePalette.accents.size)
    }
    private fun checkGuidedScreens() {
        val flow=SetupFlow()
        check(!flow.canFinish()); flow.connected=true; check(!flow.canFinish())
        flow.recoveryReady=true; check(flow.canFinish()); flow.reset(); check(!flow.canFinish())
        val activity=startActivitySync(android.content.Intent(targetContext,MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        var failure:Throwable?=null
        runOnMainSync {
            try {
                fun find(view:View,text:String):android.widget.Button? {
                    if(view is android.widget.Button && view.text.toString()==text) return view
                    if(view is android.view.ViewGroup) for(i in 0 until view.childCount) find(view.getChildAt(i),text)?.let { return it }
                    return null
                }
                val root=activity.window.decorView
                val unlock=requireNotNull(find(root,"Unlock app"))
                check(unlock is com.google.android.material.button.MaterialButton && unlock.isShown)
                val start=requireNotNull(find(root,"Get started   →"))
                check(!start.isShown) // Launch never exposes the main interface before app authentication.
            } catch(e:Throwable) { failure=e }
            finally { activity.finish() }
        }
        failure?.let { throw it }
    }
    private fun checkQr() {
        val text = "zerotrust-pair-v1\nhttps://backup.example.com\n0123456789abcdef0123456789abcdef\n${Vault.newKey()}"
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(text,com.google.zxing.BarcodeFormat.QR_CODE,500,500)
        val pixels = IntArray(matrix.width*matrix.height) { if(matrix[it%matrix.width,it/matrix.width]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
        val source = com.google.zxing.RGBLuminanceSource(matrix.width,matrix.height,pixels)
        val decoded = com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))).text
        check(PairingCode.parse(decoded).endpoint=="https://backup.example.com")
        check(decoded==text)
    }
    private fun checkScannerInitialization() {
        // Decoder-only tests cannot detect missing Android permission helpers.
        Class.forName("androidx.core.content.ContextCompat")
        Class.forName("androidx.core.app.ActivityCompat")
        var failure: Throwable? = null
        runOnMainSync {
            try {
                val context = android.view.ContextThemeWrapper(targetContext,android.R.style.Theme_Material_NoActionBar)
                val view = com.journeyapps.barcodescanner.DecoratedBarcodeView(context)
                check(view.barcodeView != null)
                // Permission check is the first runtime AndroidX path in scanner onResume.
                val granted = androidx.core.content.ContextCompat.checkSelfPermission(targetContext,android.Manifest.permission.CAMERA)
                check(granted == android.content.pm.PackageManager.PERMISSION_GRANTED || granted == android.content.pm.PackageManager.PERMISSION_DENIED)
            } catch (e: Throwable) { failure = e }
        }
        failure?.let { throw it }
    }
    private fun checkPairing() {
        val first = PairingStore(targetContext)
        check(!first.exists()) { "Do not run against saved credentials" }
        val sample = PairingStore.Credentials("0123456789abcdef0123456789abcdef",Vault.newKey(),"https://backup.example.com:8787")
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
    private fun checkAdaptiveLayout() {
        check(WindowLayout.columns(719)==1)
        check(WindowLayout.columns(720)==2)
        check(WindowLayout.mode(1199)=="Tablet")
        check(WindowLayout.mode(1200)=="Desktop")
        var failure: Throwable? = null
        runOnMainSync {
            try {
                val grid = AdaptivePanels(targetContext)
                val first = TextView(targetContext).apply { text="First" }
                val second = TextView(targetContext).apply { text="Second" }
                grid.addView(first); grid.addView(second)
                fun resize(dp: Int) {
                    val px = (dp*targetContext.resources.displayMetrics.density+.5f).toInt()
                    grid.measure(View.MeasureSpec.makeMeasureSpec(px,View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
                    grid.layout(0,0,grid.measuredWidth,grid.measuredHeight)
                }
                resize(360)
                check(second.top >= first.bottom)
                resize(900)
                check(second.top==first.top && (first.right<=second.left || second.right<=first.left))
                resize(1400)
                check(second.top==first.top)
                resize(360)
                check(grid.getChildAt(0)===first && grid.getChildAt(1)===second)
                check(second.top>=first.bottom && first.text=="First")
            } catch (e: Throwable) { failure=e }
        }
        failure?.let { throw it }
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
