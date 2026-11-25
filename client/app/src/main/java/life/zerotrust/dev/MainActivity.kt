package life.zerotrust.dev

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.provider.OpenableColumns
import android.provider.DocumentsContract
import android.text.InputType
import android.view.WindowManager
import android.widget.*
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import org.json.JSONObject

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var rootLayout: LinearLayout
    private lateinit var pages: FrameLayout
    private lateinit var tabs: LinearLayout
    private lateinit var serverLabel: TextView
    private lateinit var reminderLabel: TextView
    private var reminderDays = 1
    private var endpoint = Endpoint.LOCAL
    private fun allowLocal() = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun page(title: String) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18),dp(12),dp(18),dp(22))
        }
        val scroll = ScrollView(this).apply { addView(panel); visibility = if(pages.childCount==0) android.view.View.VISIBLE else android.view.View.GONE }
        pages.addView(scroll,FrameLayout.LayoutParams(-1,-1))
        tabs.addView(Button(this).apply {
            text=title; textSize=12f; setAllCaps(false)
            setOnClickListener {
                for(i in 0 until pages.childCount) pages.getChildAt(i).visibility=android.view.View.GONE
                scroll.visibility=android.view.View.VISIBLE
            }
        },LinearLayout.LayoutParams(0,-2,1f))
        rootLayout=panel
    }
    private lateinit var device: EditText
    private lateinit var token: EditText
    private lateinit var key: EditText
    private lateinit var objectId: EditText
    private lateinit var status: TextView
    private lateinit var selection: TextView
    private var selected: List<Uri> = emptyList()
    private var selectedFolder: Uri? = null
    private data class SourceFile(val uri: Uri, val path: String)
    private var pending: Vault.Opened? = null
    private data class PendingStream(val manifest: ChunkedSnapshot.Manifest, val connection: Connection, val key: ByteArray)
    private data class RestorePlan(val opened: Vault.Opened?, val stream: PendingStream?)
    private var pendingStream: PendingStream? = null
    private var busy = false
    @Volatile private var pauseRequested = false
    private var uploading = false
    private fun queue() = UploadQueue(java.io.File(noBackupFilesDir,"upload-queue"))
    private data class Connection(val device: String, val token: String, val endpoint: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val shell=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(15,17,20)) }
        setContentView(shell)
        shell.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft,insets.systemWindowInsetTop,insets.systemWindowInsetRight,insets.systemWindowInsetBottom)
            insets
        }
        shell.requestApplyInsets()
        shell.addView(TextView(this).apply {
            text="zerotrust"; textSize=28f; setTextColor(Color.WHITE); setPadding(dp(18),dp(12),dp(18),dp(4))
        })
        status=TextView(this).apply {
            text=if(queue().exists()) "Pending encrypted queue found. Resume or discard it." else "Development build • synthetic data only"
            setTextColor(Color.rgb(190,205,214)); setPadding(dp(18),dp(4),dp(18),dp(10))
        }
        shell.addView(status)
        tabs=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        shell.addView(tabs)
        pages=FrameLayout(this)
        shell.addView(pages,LinearLayout.LayoutParams(-1,0,1f))
        page("Connect")
        label("Server and recovery credentials").textSize=22f
        serverLabel=label("Server: $endpoint")
        button("Confirm server endpoint") { chooseEndpoint() }
        label("Use a trusted HTTPS server, or the local USB-only debug endpoint. Never ignore certificate errors.")
        device = field("Device ID")
        token = field("Access token",true)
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
            rootLayout.addView(this)
        }
        button("Save credentials on this phone") {
            val values = LocalSettings.Values(device.text.toString().trim(),token.text.toString().trim(),key.text.toString().trim(),Endpoint.normalize(endpoint,allowLocal()))
            AlertDialog.Builder(this).setTitle("Save locally?")
                .setMessage("Only save on your own trusted test device. The app protects these values using Android Keystore. Keep an independent copy of the recovery key; uninstalling or resetting the phone can destroy the local copy.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save") { _,_ ->
                    task({ LocalSettings(this).save(values) }, { status.text = "Credentials saved locally" })
                }.show()
        }
        button("Load saved credentials") {
            task({ LocalSettings(this).load() }, { values ->
                endpoint=values.endpoint; serverLabel.text="Server: $endpoint"
                device.setText(values.device); token.setText(values.token); key.setText(values.recovery)
                status.text = "Local credentials loaded"
            })
        }
        button("Clear local credentials") {
            AlertDialog.Builder(this).setTitle("Clear this phone's saved credentials?")
                .setMessage("This does not delete backups. Make sure you have kept your recovery key and access details separately.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Clear") { _,_ ->
                    task({ LocalSettings(this).clear() }, {
                        device.text.clear(); token.text.clear(); key.text.clear()
                        status.text = "Local credentials cleared"
                    })
                }.show()
        }
        button("Verify server and device access") {
            val c=connection()
            task({ request(c,"GET"); Unit },{ status.text="Server and device access verified" })
        }
        page("Backup")
        label("Backup workspace").textSize=22f
        selection = label("No file selected")
        button("Choose files") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 10)
        }
        button("Choose a folder") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 12)
        }
        button("Clear selection") {
            selected = emptyList(); selectedFolder = null; selection.text = "No files selected"
        }
        button("Encrypt selected file") { backup() }
        button("Prepare and upload encrypted snapshot") { snapshot() }
        button("Incremental snapshot using selected history ID") { snapshot(incremental=true) }
        button("Resume queued snapshot") { resumeQueued() }
        rootLayout.addView(Button(this).apply {
            text = "Pause upload"
            setOnClickListener {
                if(uploading) { pauseRequested = true; status.text = "Pausing after current request…" }
                else status.text = "No active snapshot upload"
            }
        })
        button("Discard local queued snapshot") {
            AlertDialog.Builder(this).setTitle("Discard queued snapshot?")
                .setMessage("This deletes the pending encrypted copy on this phone. Already uploaded encrypted chunks remain on the server. Completed server backups are not deleted.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Discard") { _,_ -> task({ queue().discard() }, { status.text = "Local queue discarded" }) }.show()
        }
        page("Restore")
        label("Encrypted snapshot history").textSize=22f
        button("Browse snapshot history") { listObjects(snapshots=true) }
        button("List encrypted objects") { listObjects() }
        objectId = field("Object ID to restore or delete")
        button("Restore selected object") { restore() }
        button("Move selected object to trash") { deleteObject() }
        button("List trash") { listObjects(true) }
        button("Recover selected object from trash") { recoverObject() }
        page("Settings")
        label("Backup reminders").textSize=22f
        reminderLabel=label(if(BackupReminder.enabled(this)) "Reminders enabled" else "Reminders off")
        label("Reminders only. Android never reads files or sends backups on a reminder.")
        button("Daily reminder") { requestReminder(1) }
        button("Weekly reminder") { requestReminder(7) }
        button("Turn reminders off") {
            BackupReminder.disable(this); reminderLabel.text="Reminders off"
        }
        label("Security and recovery").textSize=22f
        label("Keep your recovery key separately. A development build is not approved for sensitive files.")
        label("Check a locally selected APK for matching package identity, signer and a higher version. This does not install it.")
        button("Check local APK update") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type="application/vnd.android.package-archive"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 23)
        }
        label("In-app installation and trusted online update checks remain disabled.")
    }

    private fun requestReminder(days: Int) {
        AlertDialog.Builder(this).setTitle("Enable backup reminders?")
            .setMessage("Only a notification will be scheduled. You must open zerotrust and choose or resume a backup yourself.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Enable") { _,_ ->
                reminderDays=days
                if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),21)
                else enableReminder()
            }.show()
    }
    private fun enableReminder() {
        val ok=BackupReminder.enable(this,reminderDays)
        reminderLabel.text=if(ok) "Reminder enabled • every $reminderDays day(s)" else "Could not schedule reminder"
    }
    override fun onRequestPermissionsResult(requestCode: Int,permissions: Array<out String>,grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode,permissions,grantResults)
        if(requestCode==21 && grantResults.firstOrNull()==PackageManager.PERMISSION_GRANTED) enableReminder()
    }
    private fun chooseEndpoint() {
        val input=EditText(this).apply { setSingleLine(true); setText(endpoint); inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI }
        AlertDialog.Builder(this).setTitle("Confirm your own server")
            .setMessage("Use the exact HTTPS origin provided by your trusted server operator. Changing it clears entered credentials. No certificate exceptions are allowed.")
            .setView(input).setNegativeButton("Cancel",null)
            .setPositiveButton("Confirm") { _,_ ->
                try {
                    val next=Endpoint.normalize(input.text.toString(),allowLocal())
                    if(next!=endpoint) {
                        endpoint=next; device.text.clear(); token.text.clear(); key.text.clear(); objectId.text.clear()
                    }
                    serverLabel.text="Server: $endpoint"
                    status.text="Server origin selected. Enter its credentials and verify access."
                } catch(_: Exception) { status.text="Invalid endpoint. Use a verified HTTPS origin." }
            }.show()
    }
    private fun label(text: String) = TextView(this).apply { this.text = text; setPadding(0,dp(8),0,dp(8)); rootLayout.addView(this) }
    private fun field(hintText: String, secret: Boolean = false) = EditText(this).apply {
        hint = hintText; setSingleLine(true); setSaveEnabled(false)
        inputType = InputType.TYPE_CLASS_TEXT or if(secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO
        rootLayout.addView(this)
    }
    private fun button(title: String, action: () -> Unit) {
        rootLayout.addView(Button(this).apply {
            text = title; setAllCaps(false); setOnClickListener {
                if (busy || pending != null || pendingStream != null) status.text = "Finish the current action first"
                else try { action() } catch (_: Exception) { status.text = "Check the required inputs and try again." }
            }
        })
    }
    private fun connection(): Connection {
        val d = device.text.toString().trim(); val t = token.text.toString().trim()
        require(d.matches(Regex("[a-f0-9]{32}")) && t.matches(Regex("[A-Za-z0-9_-]{43}")))
        return Connection(d,t,Endpoint.normalize(endpoint,allowLocal()))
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
    private fun request(c: Connection, method: String, id: String? = null, payload: ByteArray? = null, trash: Boolean = false, snapshots: Boolean = false): ByteArray {
        val suffix = if(id == null) "" else "/" + id
        val conn = URL(c.endpoint + "/v1/devices/" + c.device + (if (snapshots) "/snapshots" else if (trash) "/trash" else "/objects") + suffix).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method; conn.instanceFollowRedirects = false
            conn.connectTimeout = 10000; conn.readTimeout = 30000
            conn.setRequestProperty("Authorization", "Bearer " + c.token)
            if(payload != null) {
                conn.doOutput = true; conn.setRequestProperty("Content-Type","application/octet-stream")
                conn.setFixedLengthStreamingMode(payload.size); conn.outputStream.use { it.write(payload) }
            }
            val code = conn.responseCode
            if(code in 500..599 && code != 507) throw IOException("Temporary server error")
            require(code in 200..299) { "Request rejected" }
            return conn.inputStream.use { readBounded(it,Vault.MAX_FILE+8192) }
        } finally { conn.disconnect() }
    }
    private fun <T> retry(action: () -> T): T {
        var failure: IOException? = null
        repeat(3) { attempt ->
            if(Thread.currentThread().isInterrupted) throw InterruptedException()
            try { return action() } catch(e: IOException) {
                failure = e
                if(attempt < 2) Thread.sleep(1000L * (attempt+1))
            }
        }
        throw requireNotNull(failure)
    }
    private fun progress(prefix: String, chunks: Int, bytes: Long) {
        runOnUiThread {
            if(!isDestroyed && !isFinishing) status.text = "$prefix: $chunks chunks, ${bytes / (1024*1024)} MiB"
        }
    }
    private fun <T> task(job: () -> T, done: (T) -> Unit, discard: (T) -> Unit = {}) {
        busy = true; status.text = "Working…"
        worker.execute {
            val result = runCatching(job)
            runOnUiThread {
                busy = false; uploading = false
                if(isDestroyed || isFinishing) { result.getOrNull()?.let(discard); return@runOnUiThread }
                result.onSuccess(done).onFailure { status.text = "Operation paused or failed. Resume an existing queued snapshot or check connection, credentials, key and quota. If restoring, check for an incomplete destination file." }
            }
        }
    }
    private fun displayName(uri: Uri): String {
        return contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) it.getString(0) else null
        } ?: "backup-file"
    }
    private fun backup() {
        require(selectedFolder == null && selected.size == 1) { "Select one file or use snapshot" }
        val uri = selected.single(); val c = connection()
        val k = Vault.key(key.text.toString().trim())
        task({
            try {
                val id = Vault.newId()
                val name = displayName(uri)
                val bytes = requireNotNull(contentResolver.openInputStream(uri)).use { readBounded(it,Vault.MAX_FILE) }
                try { request(c,"PUT",id,Vault.seal(k,id,name,bytes)); id } finally { bytes.fill(0) }
            } finally { k.fill(0) }
        }, { id -> objectId.setText(id); status.text = "Encrypted backup saved. Object: " + id })
    }
    private fun folderFiles(tree: Uri): List<SourceFile> {
        require(tree.scheme == "content" && DocumentsContract.isTreeUri(tree))
        val results = mutableListOf<SourceFile>()
        val visited = hashSetOf<String>()
        val root = DocumentsContract.getTreeDocumentId(tree)
        var nodes = 0
        fun visit(parent: String, prefix: String, depth: Int) {
            require(depth <= 8 && visited.add(parent)) { "Folder depth or cycle limit exceeded" }
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent)
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE)
            requireNotNull(contentResolver.query(children,columns,null,null,null)).use { cursor ->
                while (cursor.moveToNext()) {
                    require(++nodes <= 1024) { "Folder entry limit exceeded" }
                    val id = cursor.getString(0); val name = cursor.getString(1) ?: "file"
                    require(name.isNotBlank() && name.toByteArray(Charsets.UTF_8).size <= 4096)
                    val relative = if(prefix.isEmpty()) name else "$prefix/$name"
                    require(relative.toByteArray(Charsets.UTF_8).size <= 4096)
                    if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        visit(id,relative,depth+1)
                    } else {
                        require(results.size < ChunkedSnapshot.MAX_FILES) { "Folder file limit exceeded" }
                        results.add(SourceFile(DocumentsContract.buildDocumentUriUsingTree(tree,id),relative))
                    }
                }
            }
        }
        visit(root,"",0)
        require(results.isNotEmpty()) { "No files in selected folder" }
        return results
    }

    private fun snapshot(confirmedFolder: Boolean = false, incremental: Boolean = false) {
        val tree = selectedFolder
        val uris = selected.toList()
        require(tree != null || uris.size in 1..ChunkedSnapshot.MAX_FILES)
        if (tree != null && !confirmedFolder) {
            AlertDialog.Builder(this).setTitle("Back up this selected folder?")
                .setMessage("Only the folder you selected will be read, including its subfolders. Limits: 256 files, up to 8 GiB of source data and 8 levels of folders, subject to available server quota. This is a one-time backup, not a background task.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Create snapshot") { _,_ ->
                    try { snapshot(true,incremental) } catch (_: Exception) { status.text = "Check the credentials and folder selection." }
                }.show()
            return
        }
        require(!queue().exists()) { "Resume or discard the pending snapshot first" }
        val baseId = if(incremental) selectedId() else null
        val c = connection(); val k = Vault.key(key.text.toString().trim())
        pauseRequested = false; uploading = true
        task({
            try {
                val sources = if(tree == null) uris.map { SourceFile(it,displayName(it)) } else folderFiles(tree)
                val input = sources.sortedBy { it.path }.map { source ->
                    ChunkedSnapshot.Source(source.path) { requireNotNull(contentResolver.openInputStream(source.uri)) }
                }
                val q = queue()
                val baseline = baseId?.let { id ->
                    val blob = retry { request(c,"GET",id) }
                    try {
                        require(Vault.kind(blob) == "ZT04")
                        val opened = Vault.open(k,id,blob)
                        try {
                            require(opened.name == ChunkedSnapshot.MANIFEST_NAME)
                            ChunkedSnapshot.decode(opened.data)
                        } finally { opened.data.fill(0) }
                    } finally { blob.fill(0) }
                }
                val fetch: ((String)->ByteArray)? = if(baseline == null) null else { id -> retry { request(c,"GET",id) } }
                q.prepare(c.device,k,input,baseline,fetch,c.endpoint) { chunks, bytes -> progress("Preparing encrypted queue",chunks,bytes) }
                q.resume(c.device,k,{ id, blob -> retry { request(c,"PUT",id,blob); Unit } },
                    { chunks, bytes -> progress("Uploading",chunks,bytes) }, { pauseRequested }, { id, bytes -> remoteMatches(c,id,bytes) },c.endpoint)
            } finally { k.fill(0) }
        }, { id -> objectId.setText(id); status.text = "Encrypted streaming snapshot saved. Choose restore to save its ZIP archive." })
    }

    private fun remoteMatches(c: Connection,id: String,expected: ByteArray): Boolean {
        val actual = try { retry { request(c,"GET",id) } } catch(e: InterruptedException) { throw e } catch(_: Exception) { return false }
        try { return actual.contentEquals(expected) } finally { actual.fill(0) }
    }

    private fun resumeQueued() {
        require(queue().exists())
        val c = connection(); val k = Vault.key(key.text.toString().trim())
        pauseRequested = false; uploading = true
        task({
            try {
                queue().resume(c.device,k,{ id, blob -> retry { request(c,"PUT",id,blob); Unit } },
                    { chunks, bytes -> progress("Resuming",chunks,bytes) },{ pauseRequested },{ id, bytes -> remoteMatches(c,id,bytes) },c.endpoint)
            } finally { k.fill(0) }
        }, { id -> objectId.setText(id); status.text = "Queued snapshot uploaded" })
    }

    private fun listObjects(trash: Boolean = false, snapshots: Boolean = false) {
        val c = connection()
        task({
            val arr = JSONObject(request(c,"GET",trash=trash,snapshots=snapshots).toString(Charsets.UTF_8)).getJSONArray("objects")
            require(arr.length() <= 10000)
            (0 until arr.length()).map { arr.getString(it) }.filter { it.matches(Regex("[a-f0-9]{32}")) }
        }, { ids ->
            status.text = ids.size.toString() + if (snapshots) " encrypted snapshots" else if (trash) " objects in trash" else " encrypted objects"
            if(ids.isNotEmpty()) AlertDialog.Builder(this).setTitle(if (snapshots) "Choose snapshot to restore" else if (trash) "Choose deleted object" else "Choose object")
                .setItems(ids.toTypedArray()) { _, which -> objectId.setText(ids[which]) }.show()
        })
    }
    private fun restore() {
        val id = selectedId(); val c = connection(); val k = Vault.key(key.text.toString().trim())
        task({
            var keep = false
            try {
                val blob = retry { request(c,"GET",id) }
                val type = Vault.kind(blob)
                require(type != "ZT03") { "Select the snapshot manifest, not a chunk" }
                val opened = try { Vault.open(k,id,blob) } finally { blob.fill(0) }
                if(type == "ZT04") {
                    val manifest = try {
                        require(opened.name == ChunkedSnapshot.MANIFEST_NAME)
                        ChunkedSnapshot.decode(opened.data)
                    } finally { opened.data.fill(0) }
                    keep = true
                    RestorePlan(null,PendingStream(manifest,c,k))
                } else RestorePlan(opened,null)
            } finally { if(!keep) k.fill(0) }
        }, { plan ->
            pending = plan.opened; pendingStream = plan.stream
            val name = plan.opened?.name ?: requireNotNull(plan.stream).manifest.name
            status.text = if(plan.stream != null) "Manifest verified. Each chunk will be authenticated during restore; a failed write may leave an incomplete file." else "Verified. Choose where to save the restored file."
            try {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = if(name.endsWith(".zip",ignoreCase=true)) "application/zip" else "application/octet-stream"
                    putExtra(Intent.EXTRA_TITLE,name)
                }, 11)
            } catch (_: Exception) { clearPending(); status.text = "No save destination available." }
        }, { plan -> plan.opened?.data?.fill(0); plan.stream?.key?.fill(0) })
    }
    private fun clearPending() {
        pending?.data?.fill(0); pending = null
        pendingStream?.key?.fill(0); pendingStream = null
    }
    private fun deleteObject() {
        val id = selectedId(); val c = connection()
        AlertDialog.Builder(this).setTitle("Move encrypted object to trash?")
            .setMessage("The encrypted object remains on the server and counts toward the quota. Recover it from trash if needed.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Move to trash") { _,_ -> task({request(c,"DELETE",id); Unit},{status.text="Object moved to trash"}) }.show()
    }
    private fun recoverObject() {
        val id = selectedId(); val c = connection()
        AlertDialog.Builder(this).setTitle("Recover this encrypted object?")
            .setMessage("The object will become available for normal restoration again.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Recover") { _,_ -> task({request(c,"POST",id,trash=true); Unit},{status.text="Object recovered"}) }.show()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode == 10) {
            selectedFolder = null
            val clip = data?.clipData
            selected = if (resultCode != RESULT_OK) emptyList()
                else if (clip != null && clip.itemCount <= ChunkedSnapshot.MAX_FILES)
                    (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }.distinct()
                else if (clip != null) emptyList()
                else listOfNotNull(data?.data)
            selection.text = if (selected.isEmpty()) "No files selected (limit 256)"
                else selected.size.toString() + " file(s) selected; not yet uploaded"
        }
        if(requestCode == 12) {
            selected = emptyList()
            selectedFolder = if(resultCode == RESULT_OK) data?.data?.takeIf { DocumentsContract.isTreeUri(it) } else null
            selection.text = if(selectedFolder == null) "No folder selected" else "Folder selected; not yet read or uploaded"
        }
        if(requestCode == 23 && resultCode == RESULT_OK) {
            val uri=data?.data ?: return
            task({
                UpdateCheck.check(this,uri)
            }, { version -> status.text="APK metadata matches this app and is newer: $version. Installation not performed." })
        }
        if(requestCode == 11) {
            val opened = pending; val stream = pendingStream
            pending = null; pendingStream = null
            if(opened == null && stream == null) return
            val uri = data?.data
            if(resultCode != RESULT_OK || uri == null) {
                opened?.data?.fill(0); stream?.key?.fill(0); status.text = "Restore cancelled"; return
            }
            task({
                try {
                    requireNotNull(contentResolver.openOutputStream(uri,"w")).use { out ->
                        if(stream != null) ChunkedSnapshot.restore(stream.key,stream.manifest,{ id ->
                            retry { request(stream.connection,"GET",id) }
                        },out,{ chunks, bytes -> progress("Restoring",chunks,bytes) })
                        else out.write(requireNotNull(opened).data)
                    }
                } catch(e: Exception) {
                    // The destination was explicitly created by the user. Avoid leaving an incomplete restore when supported.
                    runCatching { DocumentsContract.deleteDocument(contentResolver,uri) }
                    throw IOException("Restore incomplete; check destination for partial file",e)
                } finally { opened?.data?.fill(0); stream?.key?.fill(0) }
            }, { status.text = "Restored to selected destination" })
        }
    }
    override fun onDestroy() {
        clearPending()
        worker.shutdownNow()
        super.onDestroy()
    }
}
