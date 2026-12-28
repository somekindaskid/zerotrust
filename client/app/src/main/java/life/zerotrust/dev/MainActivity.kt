package life.zerotrust.dev

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.Build
import android.view.WindowInsets
import android.view.View
import android.view.ViewGroup
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputType
import android.view.WindowManager
import android.widget.*
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.Executors
import org.json.JSONObject
import com.google.zxing.integration.android.IntentIntegrator

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var layout: LinearLayout
    private lateinit var section: LinearLayout
    private lateinit var panels: AdaptivePanels
    private lateinit var windowMode: TextView
    private val controls = mutableListOf<View>()
    private val ink = Color.rgb(232,234,237)
    private val muted = Color.rgb(170,176,184)
    private val panel = Color.rgb(27,29,32)
    private val background = Color.rgb(16,17,19)
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private fun rounded(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private lateinit var endpoint: EditText
    private lateinit var device: EditText
    private lateinit var token: EditText
    private lateinit var key: EditText
    private lateinit var objectId: EditText
    private lateinit var status: TextView
    private lateinit var selection: TextView
    private var selected: List<Uri> = emptyList()
    private var selectedFolder: Uri? = null
    private val pairing by lazy { PairingStore(this) }
    private var pending: Vault.Opened? = null
    private var busy = false
    private data class Connection(val device: String, val token: String, val endpoint: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = background
        window.navigationBarColor = background
        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20),dp(20),dp(20),dp(28))
            setBackgroundColor(this@MainActivity.background)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(this@MainActivity.background); addView(layout) }
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            scroll.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                insets
            }
            scroll.requestApplyInsets()
        }
        section = layout
        label("zerotrust").apply { textSize = 34f; typeface = Typeface.DEFAULT_BOLD }
        windowMode = label("LOCAL DEVELOPMENT  /  Compact").apply { textSize = 12f; setTextColor(muted) }
        label("Synthetic files only. Local tunnel or verified HTTPS test endpoint.").setTextColor(muted)
        status = label("Ready · enter server address and credentials").apply {
            background = rounded(panel); setPadding(dp(14),dp(14),dp(14),dp(14))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        panels = AdaptivePanels(this)
        layout.addView(panels, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin=dp(14) })
        panels.addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            val widthDp = ((right-left)/resources.displayMetrics.density).toInt()
            val text = "LOCAL DEVELOPMENT  /  " + WindowLayout.mode(widthDp)
            if(windowMode.text.toString()!=text) windowMode.text=text
        }
        newSection("01  Connection", "Enter a complete server URL, including port. HTTP is limited to the local development tunnel.")
        endpoint = field("Server URL (HTTPS or local tunnel)").apply { setText(ServerEndpoint.LOCAL) }
        device = field("Device ID")
        token = field("Access token",true)
        button("Scan pairing QR code") {
            check(!pairing.exists()) { "Forget the saved pairing first" }
            IntentIntegrator(this).apply {
                setCaptureActivity(PairingScanActivity::class.java)
                setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                setPrompt("Scan the private pairing QR from your Windows zerotrust GUI")
                setBeepEnabled(false)
                setBarcodeImageEnabled(false)
                setOrientationLocked(false)
                setTimeout(120000)
            }.initiateScan()
        }
        button("Test connection") { testConnection() }
        button("Verify and remember pairing") { rememberPairing() }
        button("Forget pairing") { forgetPairing() }
        newSection("02  Recovery", "Your recovery key stays on this phone during the session.")
        key = field("Recovery key (never sent to server)",true)
        button("Generate a new recovery key") {
            AlertDialog.Builder(this).setTitle("Create a new key?")
                .setMessage("A different key cannot open earlier backups. Save this new key privately before creating a test backup.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Generate") { _,_ -> key.setText(Vault.newKey()) }.show()
        }
        CheckBox(this).apply {
            text = "Show recovery key on this screen"
            setOnCheckedChangeListener { _, checked ->
                key.inputType = InputType.TYPE_CLASS_TEXT or if (checked) InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            setTextColor(ink); buttonTintList = ColorStateList.valueOf(ink); controls.add(this); section.addView(this)
        }
        newSection("03  Backup", "Select only files you own and want to back up.")
        selection = label("No file selected")
        button("Choose files (up to 20)") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 10)
        }
        button("Encrypt and back up selected files") { backup() }
        button("Choose folder") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },12)
        }
        button("Review and back up chosen folder") { reviewFolder() }
        newSection("04  Restore & manage", "Choose an encrypted object and verify it on this device.")
        button("List encrypted objects") { listObjects() }
        objectId = field("Object ID to restore or delete")
        button("Restore selected object") { restore() }
        button("Delete selected object") { deleteObject() }
        section = layout
        label("Development only · No automatic collection").setTextColor(muted)
        try {
            pairing.load()?.let { saved ->
                endpoint.setText(saved.endpoint); device.setText(saved.device); token.setText(saved.token)
                status.text = "Saved pairing loaded. Enter your recovery key to back up or restore."
            }
        } catch (_: Exception) { status.text = "Saved pairing unavailable. Forget it and explicitly enrol again." }
        refreshPairingControls()
    }

    private fun newSection(title: String, description: String) {
        section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(panel)
            setPadding(dp(16),dp(12),dp(16),dp(16))
        }
        panels.addView(section, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        label(title).apply { textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        label(description).apply { textSize = 13f; setTextColor(muted) }
    }
    private fun label(text: String) = TextView(this).apply {
        this.text = text; textSize = 15f; setTextColor(ink)
        setPadding(0,dp(7),0,dp(7)); section.addView(this)
    }
    private fun field(hintText: String, secret: Boolean = false) = EditText(this).apply {
        hint = hintText; setSingleLine(true); setSaveEnabled(false)
        setTextColor(ink); setHintTextColor(muted); textSize = 15f
        backgroundTintList = ColorStateList.valueOf(muted); minHeight = dp(52)
        inputType = InputType.TYPE_CLASS_TEXT or if(secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        controls.add(this); section.addView(this)
    }
    private fun button(title: String, action: () -> Unit) {
        section.addView(Button(this).apply {
            text = title; isAllCaps = false; minHeight = dp(48); isFocusable = true
            textSize = 14f; setTextColor(Color.rgb(20,22,24))
            backgroundTintList = ColorStateList.valueOf(ink)
            controls.add(this)
            setOnClickListener {
                if (busy || pending != null) status.text = "Finish the current action first"
                else try { action() } catch (e: Exception) { status.text = errorText(e) }
            }
        })
    }
    private fun connection(): Connection {
        val d = device.text.toString().trim(); val t = token.text.toString().trim()
        require(d.matches(Regex("[a-f0-9]{32}")) && t.matches(Regex("[A-Za-z0-9_-]{43}")))
        val address = ServerEndpoint.normalize(endpoint.text.toString())
        pairing.load()?.let { require(it.device == d && it.token == t && it.endpoint == address) { "Forget the old pairing first" } }
        return Connection(d,t,address)
    }
    private fun refreshPairingControls() {
        val editable = !busy && !pairing.exists()
        endpoint.isEnabled = editable; device.isEnabled = editable; token.isEnabled = editable
    }
    private fun testConnection() {
        val c = connection()
        task({ objectList(c); Unit }, { status.text = if(c.endpoint == ServerEndpoint.LOCAL) "Local tunnel and credentials verified." else "HTTPS server and credentials verified." })
    }
    private fun rememberPairing() {
        require(!pairing.exists())
        val c = connection()
        AlertDialog.Builder(this).setTitle("Remember this server pairing?")
            .setMessage("Verify credentials at " + c.endpoint + " and save them bound to this address with Android Keystore. HTTPS uses Android certificate and hostname checks. The local tunnel does not establish a remote server identity. The recovery key is not saved.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Verify and save") { _,_ ->
                task({
                    objectList(c)
                    pairing.save(PairingStore.Credentials(c.device,c.token,c.endpoint))
                }, { status.text = "Credentials verified and saved for this endpoint. Recovery key remains session-only." })
            }.show()
    }
    private fun forgetPairing() {
        AlertDialog.Builder(this).setTitle("Forget local pairing?")
            .setMessage("Removes saved credentials from this app only. Server access is not revoked and encrypted backups are not deleted.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Forget") { _,_ ->
                task({ pairing.forget() }, {
                    endpoint.setText(ServerEndpoint.LOCAL); device.setText(""); token.setText(""); key.setText("")
                    status.text = "Local pairing forgotten. Revoke the old token on your server if necessary."
                })
            }.show()
    }
    private fun reviewPairingCode(text: String) {
        check(!pairing.exists() && !busy && pending == null)
        val scanned = PairingCode.parse(text)
        AlertDialog.Builder(this).setTitle("Pair this device?")
            .setMessage("Server: ${scanned.endpoint}\nDevice: ${scanned.device}\n\nConfirm this matches your Windows GUI. The app will verify server access and save credentials with Android Keystore. This QR grants reusable access until revoked; it is not your recovery key.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Verify and pair") { _,_ ->
                if (pairing.exists() || busy || pending != null) return@setPositiveButton
                val c = Connection(scanned.device,scanned.token,scanned.endpoint)
                task({
                    objectList(c)
                    pairing.save(PairingStore.Credentials(c.device,c.token,c.endpoint))
                }, {
                    endpoint.setText(c.endpoint); device.setText(c.device); token.setText(c.token)
                    status.text = "QR pairing verified and saved. Recovery key remains separate."
                })
            }.show()
    }
    private fun reviewFolder() {
        val tree = requireNotNull(selectedFolder)
        task({ FolderBackup.inventory(contentResolver,tree) }, { items ->
            val files = items.count { !it.directory }
            AlertDialog.Builder(this).setTitle("Back up selected folder?")
                .setMessage("$files files and ${items.size-files} subfolders were found in the folder you selected. The app will read only these items and upload one encrypted ZIP (8 MiB maximum). No automatic extraction or future access.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Encrypt and upload") { _,_ ->
                    try { backupFolder(items) } catch (_: Exception) {
                        status.text = "Enter valid credentials and recovery key before backing up."
                    }
                }.show()
        })
    }
    private fun backupFolder(items: List<FolderBackup.Item>) {
        val c = connection()
        val k = Vault.key(key.text.toString().trim())
        task({
            try {
                val data = FolderBackup.zip(items) { uri -> requireNotNull(contentResolver.openInputStream(uri)) }
                try {
                    val id = Vault.newId()
                    val payload = Vault.seal(k,id,"folder-backup.zip",data)
                    try { upload(c,id,payload); id } finally { payload.fill(0) }
                } finally { data.fill(0) }
            } finally { k.fill(0) }
        }, { id ->
            objectId.setText(id)
            status.text = "Encrypted folder archive confirmed. Restore the object as a ZIP."
        })
    }
    private fun selectedId(): String = objectId.text.toString().trim().also { require(it.matches(Regex("[a-f0-9]{32}"))) }
    private fun readBounded(stream: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
        while(true) {
            val n = stream.read(buf); if(n < 0) break
            require(out.size() + n <= max) { "File exceeds prototype limit" }; out.write(buf,0,n)
        }
        return out.toByteArray()
    }
    private fun request(c: Connection, method: String, id: String? = null, payload: ByteArray? = null): ByteArray {
        return BackupTransport(c.endpoint,c.device,c.token).request(method,id,payload)
    }
    // Retry only transport failures; preserve the exact object ID and ciphertext.
    // HTTP rejection (including a conflicting object) is not retried.
    private fun upload(c: Connection, id: String, payload: ByteArray) {
        BackupTransport(c.endpoint,c.device,c.token).upload(id,payload)
    }
    private fun <T> task(job: () -> T, done: (T) -> Unit, discard: (T) -> Unit = {}) {
        busy = true; controls.forEach { it.isEnabled = false }; status.text = "Working…"
        worker.execute {
            val result = runCatching(job)
            runOnUiThread {
                busy = false
                controls.forEach { it.isEnabled = true }
                refreshPairingControls()
                if(isDestroyed || isFinishing) { result.getOrNull()?.let(discard); return@runOnUiThread }
                result.onSuccess(done).onFailure { status.text = errorText(it) }
            }
        }
    }
    private fun errorText(e: Throwable): String = when(e) {
        is PairingCode.InvalidCode -> "Not a valid zerotrust pairing QR. Nothing was saved."
        is BackupTransport.InvalidResponse -> "Server response or stored backup failed verification. Backup is unconfirmed; check the object list."
        is BackupTransport.HttpFailure -> when(e.code) {
            401,403 -> "Server rejected the credentials. Check device ID and token or ask the operator."
            404 -> "Endpoint or encrypted object not found. Check the server URL and object ID."
            409 -> "Server reported an object conflict."
            507 -> "Server storage quota is full."
            in 300..399 -> "Server redirect refused. Enter the final verified HTTPS endpoint."
            else -> "Server returned HTTP " + e.code + "."
        }
        is javax.net.ssl.SSLException -> "HTTPS verification failed. Check certificate trust, hostname and server clock."
        is java.net.UnknownHostException -> "Server hostname could not be resolved."
        is java.net.ConnectException -> "Connection refused or unavailable. Check server, port and local tunnel."
        is java.net.SocketTimeoutException -> "Server timed out. Check connectivity."
        is java.net.URISyntaxException -> "Enter a valid server URL, such as https://backup.example.com:8787."
        is java.io.IOException -> "Connection or file access failed. Check the server and selected file."
        is IllegalArgumentException -> "Check server URL (HTTPS or local tunnel), credentials, recovery key and file limits."
        else -> "Operation failed. Check pairing, recovery key and file access."
    }
    private fun displayName(uri: Uri): String {
        return contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) it.getString(0) else null
        } ?: "backup-file"
    }
    private data class BackupResult(val ids: List<String>, val failed: Int)
    private fun backup() {
        val uris = selected.toList(); require(uris.isNotEmpty() && uris.size <= 20)
        val c = connection()
        val k = Vault.key(key.text.toString().trim())
        task({
            val ids = mutableListOf<String>()
            var failed = 0
            try {
                for (uri in uris) {
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    try {
                        val id = Vault.newId()
                        val name = displayName(uri)
                        val bytes = requireNotNull(contentResolver.openInputStream(uri)).use { readBounded(it,Vault.MAX_FILE) }
                        try {
                            val payload = Vault.seal(k,id,name,bytes)
                            try { upload(c,id,payload); ids.add(id) } finally { payload.fill(0) }
                        } finally { bytes.fill(0) }
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt(); throw e
                    } catch (_: Exception) { failed++ }
                }
                BackupResult(ids,failed)
            } finally { k.fill(0) }
        }, { result ->
            result.ids.lastOrNull()?.let { objectId.setText(it) }
            status.text = "${result.ids.size} of ${uris.size} encrypted backups confirmed. ${result.failed} unconfirmed; list objects before retrying."
        })
    }
    private fun listObjects() {
        val c = connection()
        task({ objectList(c) }, { ids ->
            status.text = ids.size.toString() + " encrypted objects"
            if(ids.isNotEmpty()) AlertDialog.Builder(this).setTitle("Choose object")
                .setItems(ids.toTypedArray()) { _, which -> objectId.setText(ids[which]) }.show()
        })
    }
    private fun objectList(c: Connection): List<String> {
        val arr = JSONObject(request(c,"GET").toString(Charsets.UTF_8)).getJSONArray("objects")
        require(arr.length() <= 10000)
        val ids = (0 until arr.length()).map { arr.getString(it) }
        require(ids.all { it.matches(Regex("[a-f0-9]{32}")) } && ids.distinct().size == ids.size)
        return ids
    }
    private fun restore() {
        val id = selectedId(); val c = connection(); val k = Vault.key(key.text.toString().trim())
        task({
            try { Vault.open(k,id,request(c,"GET",id)) } finally { k.fill(0) }
        }, { opened ->
            pending = opened; status.text = "Verified. Choose where to save the restored file."
            try {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE); type = "application/octet-stream"; putExtra(Intent.EXTRA_TITLE,opened.name)
                }, 11)
            } catch (_: Exception) { opened.data.fill(0); pending=null; status.text = "No save destination available." }
        }, { it.data.fill(0) })
    }
    private fun deleteObject() {
        val id = selectedId(); val c = connection()
        AlertDialog.Builder(this).setTitle("Permanently delete encrypted object?")
            .setMessage("This prototype has no trash or undo. A deleted object cannot be restored from this server.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Delete") { _,_ -> task({request(c,"DELETE",id); Unit},{status.text="Object deleted"}) }.show()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        val scan = IntentIntegrator.parseActivityResult(requestCode,resultCode,data)
        if (scan != null) {
            val contents = scan.contents
            if (contents == null) status.text = "Pairing scan cancelled or camera permission unavailable."
            else try { reviewPairingCode(contents) } catch (e: Exception) { status.text = errorText(e) }
            return
        }
        if(requestCode == 10 && resultCode == RESULT_OK) {
            selectedFolder = null
            val clip = data?.clipData
            val count = clip?.itemCount ?: if (data?.data != null) 1 else 0
            selected = when {
                count > 20 -> emptyList()
                clip != null -> (0 until count).map { clip.getItemAt(it).uri }.filterNotNull().distinct()
                else -> listOfNotNull(data?.data)
            }
            selection.text = when {
                count > 20 -> "Select no more than 20 files. Nothing was queued."
                selected.isEmpty() -> "No file selected"
                else -> "${selected.size} files selected (not yet uploaded)"
            }
        }
        if(requestCode == 12 && resultCode == RESULT_OK) {
            selectedFolder = data?.data
            selected = emptyList()
            selection.text = if (selectedFolder == null) "No folder selected" else "Folder selected · review before upload"
        }
        if(requestCode == 11) {
            val opened = pending ?: return; pending = null
            val uri = data?.data
            if(resultCode != RESULT_OK || uri == null) {
                opened.data.fill(0); status.text = "Restore cancelled"; return
            }
            task({
                try { requireNotNull(contentResolver.openOutputStream(uri,"w")).use { it.write(opened.data) } }
                finally { opened.data.fill(0) }
            }, { status.text = "Restored to selected destination" })
        }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::panels.isInitialized) panels.requestLayout()
    }
    override fun onDestroy() {
        pending?.data?.fill(0); pending = null
        selected = emptyList(); selectedFolder = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
