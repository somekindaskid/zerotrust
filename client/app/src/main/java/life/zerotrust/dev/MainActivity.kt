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
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.progressindicator.LinearProgressIndicator
import android.animation.ValueAnimator
import android.view.Gravity

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var layout: LinearLayout
    private lateinit var section: LinearLayout
    private lateinit var pageHost: FrameLayout
    private lateinit var navigation: BottomNavigationView
    private lateinit var progress: LinearProgressIndicator
    private lateinit var homeServer: TextView
    private lateinit var homeBackup: TextView
    private lateinit var history: LinearLayout
    private val pages = linkedMapOf<String,LinearLayout>()
    private val flow = SetupFlow()
    private var currentPage = "welcome"
    private var connectionSummary = "Not checked this session"
    private var lastBackup = "No confirmed backup this session"
    private var recoveryAcknowledged = false
    private var buildingPage = "connect"
    private val recoveryStore by lazy { RecoveryKeyStore(this) }
    private var authentication:android.os.CancellationSignal?=null
    private var authenticating=false
    private var pendingKeyAction:(()->Unit)?=null
    private val appearance by lazy { getSharedPreferences("appearance",MODE_PRIVATE) }
    private var motionEnabled=true
    private var themeAnimation:ValueAnimator?=null
    private var explorerTree:Uri?=null
    private val explorerTrail=mutableListOf<Pair<String,String>>()
    private lateinit var explorerRows:LinearLayout
    private lateinit var explorerPath:TextView
    private val controls = mutableListOf<View>()
    private val ink = Color.rgb(240,237,244)
    private val muted = Color.rgb(196,190,204)
    private val panel = Color.rgb(34,33,38)
    private val background = Color.rgb(18,18,21)
    private var lavender = Color.rgb(198,184,244)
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
    private var selectedFolderId:String?=null
    private val pairing by lazy { PairingStore(this) }
    private var pending: Vault.Opened? = null
    private var pendingFile:java.io.File?=null
    private var busy = false
    private data class Connection(val device: String, val token: String, val endpoint: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cacheDir.listFiles()?.filter {it.name.startsWith("verified-restore-") && it.name.endsWith(".tmp") }?.forEach {it.delete()}
        lavender=ThemePalette.accents[ThemePalette.index(appearance.getInt("palette",0))]
        motionEnabled=appearance.getBoolean("motion",true)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.statusBarColor = background
        window.navigationBarColor = background
        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
        }
        setContentView(layout)
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            layout.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom)
                insets
            }
            layout.requestApplyInsets()
        }
        section = layout
        status = label("Private backups · Development preview").apply {
            textSize=12f; setPadding(dp(24),dp(10),dp(24),dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        progress=LinearProgressIndicator(this).apply { isIndeterminate=true; setIndicatorColor(lavender); trackColor=panel; visibility=View.GONE }
        layout.addView(progress,LinearLayout.LayoutParams(-1,dp(4)))
        pageHost=FrameLayout(this)
        layout.addView(pageHost,LinearLayout.LayoutParams(-1,0,1f))
        navigation=BottomNavigationView(this).apply {
            setBackgroundColor(this@MainActivity.background)
            itemIconTintList=ColorStateList.valueOf(lavender)
            menu.add(0,1,0,"Home").setIcon(R.drawable.ic_home)
            menu.add(0,2,1,"Backups").setIcon(R.drawable.ic_backups)
            menu.add(0,3,2,"Restore").setIcon(R.drawable.ic_restore)
            menu.add(0,4,3,"Settings").setIcon(R.drawable.ic_settings)
            setOnItemSelectedListener { item ->
                if(busy || authenticating || pending!=null || pendingFile!=null) false else { showPage(listOf("home","backup","restore","settings")[item.itemId-1]); true }
            }
        }
        layout.addView(navigation)
        newSection("Connect to your server", "STEP 1 OF 3\nScan your Windows pairing QR, or enter credentials below.")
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
        button("Continue to recovery key   →") {
            if(!flow.connected) { status.text="Test the connection first"; return@button }
            showPage("recovery")
        }
        button("Forget pairing") { forgetPairing() }
        buildingPage="recovery"
        newSection("Set a recovery key", "STEP 2 OF 3\nThis key is required to decrypt and restore your backups.")
        card("Use an existing key","For earlier backups, enter the same key. A new key cannot open them.")
        key = field("Recovery key (never sent to server)",true)
        button("Unlock saved recovery key") { authenticateKeyAction { unlockRecovery() } }
        button("Save key securely on this device") { saveRecovery() }
        button("Lock recovery key now") { lockRecovery() }
        button("Remove saved recovery key") {
            MaterialAlertDialogBuilder(this).setTitle("Remove the on-device copy?")
                .setMessage("This does not delete backups. You will need your separately saved recovery key to restore them.")
                .setNegativeButton("Cancel",null).setPositiveButton("Remove") { _,_ -> recoveryStore.forget(); lockRecovery(); status.text="On-device recovery copy removed." }.show()
        }
        button("Generate a new recovery key") {
            MaterialAlertDialogBuilder(this).setTitle("Create a new key?")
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
        card("Important","Keep a separate private copy. Optional device storage cannot survive app reset, phone loss or Keystore invalidation. The server cannot reset your key.")
        CheckBox(this).apply {
            text="I have saved a separate recovery copy privately."
            setTextColor(ink); buttonTintList=ColorStateList.valueOf(lavender)
            setOnCheckedChangeListener { _,checked -> recoveryAcknowledged=checked }
            controls.add(this); section.addView(this)
        }
        button("Continue   →") {
            val bytes=recoveryKey(); bytes.fill(0)
            if(!recoveryAcknowledged) { status.text="Confirm you have saved your recovery key privately"; return@button }
            flow.recoveryReady=true
            showPage(if(flow.connected) "complete" else "home")
        }
        buildingPage="backup"
        newSection("Backups", "Create a verified encrypted backup from files you select.")
        button("View encrypted objects / history") { showPage("history"); loadHistory() }
        card("What to back up?","Files: streamed in encrypted 4 MiB chunks, subject to server quota. Folder archives retain the 100-entry / 8 MiB preview limit.")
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
        button("Browse a selected folder") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) },13)
        }
        card("Manual backups","Incremental snapshots, scheduling and restart-resume are not available in this preview.")
        buildingPage="restore"
        newSection("Restore", "Choose an encrypted object. It is authenticated before you select a save destination.")
        button("List encrypted objects") { listObjects() }
        objectId = field("Object ID to restore or delete")
        button("Restore selected object") { restore() }
        button("Delete selected object") { deleteObject() }
        button("Discard incomplete large uploads") {
            MaterialAlertDialogBuilder(this).setTitle("Discard this session's incomplete upload?")
                .setMessage("Failed large uploads reserve server space. Enter its file ID below and confirm deletion. Do not delete an upload active on another client.")
                .setNegativeButton("Cancel",null).setPositiveButton("Discard") { _,_ ->
                    val id=objectId.text.toString().removePrefix("file:").trim()
                    if(id.matches(Regex("[a-f0-9]{32}"))) task({val c=connection();BackupTransport(c.endpoint,c.device,c.token).request("DELETE",id,filePart="delete")},{status.text="File/upload removed."})
                }.show()
        }
        buildAdditionalPages()
        try {
            pairing.load()?.let { saved ->
                endpoint.setText(saved.endpoint); device.setText(saved.device); token.setText(saved.token)
                status.text = "Saved pairing loaded. Enter your recovery key to back up or restore."
            }
        } catch (_: Exception) { status.text = "Saved pairing unavailable. Forget it and explicitly enrol again." }
        refreshPairingControls()
        for(input in listOf(endpoint,device,token)) input.addTextChangedListener(watchChange { flow.connected=false; connectionSummary="Connection details changed · test again" })
        key.addTextChangedListener(watchChange { flow.recoveryReady=false })
        showPage(if(pairing.exists()) "home" else "welcome",false)
    }

    private fun newSection(title: String, description: String) {
        section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24),dp(16),dp(24),dp(32))
        }
        pages[buildingPage]=section
        val wrapper=FrameLayout(this).apply { addView(section,FrameLayout.LayoutParams(-1,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL)) }
        val scroll=ScrollView(this).apply { isFillViewport=true; addView(wrapper); visibility=View.GONE; tag=buildingPage }
        pageHost.addView(scroll,FrameLayout.LayoutParams(-1,-1))
        if(buildingPage in setOf("connect","recovery","complete","history")) {
            button("←   Back") { onBackPressed() }
        }
        wrapper.addOnLayoutChangeListener { _,left,_,right,_,_,_,_,_ ->
            val target=minOf(right-left,dp(680))
            if(sectionFor(wrapper).layoutParams.width!=target) sectionFor(wrapper).layoutParams=FrameLayout.LayoutParams(target,-2,Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        }
        label(title).apply { textSize = 28f; typeface = Typeface.create("sans-serif-medium",Typeface.NORMAL) }
        label(description).apply { textSize = 13f; setTextColor(muted) }
    }
    private fun label(text: String) = TextView(this).apply {
        this.text = text; textSize = 15f; setTextColor(ink)
        setPadding(0,dp(7),0,dp(7)); section.addView(this)
    }
    private fun watchChange(action:()->Unit)=object:android.text.TextWatcher {
        override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int) {}
        override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int) { action() }
        override fun afterTextChanged(s:android.text.Editable?) {}
    }
    private fun buildAdditionalPages() {
        buildingPage="welcome"
        newSection("zerotrust","Private, encrypted backups\nfor your Android device.")
        section.addView(ImageView(this).apply { setImageResource(R.drawable.ic_shield); contentDescription="Private backup shield" },LinearLayout.LayoutParams(-1,dp(100)).apply { topMargin=dp(12); bottomMargin=dp(12) })
        card("Encrypted on your device","Only your recovery key can decrypt your backup contents.")
        card("Self-hosted","Your server, your storage. You control access.")
        card("GrapheneOS ready","No Google Play Services. No automatic collection.")
        label("Development preview · Use synthetic files only.").setTextColor(muted)
        button("Get started   →") { showPage("connect") }
        buildingPage="complete"
        newSection("Setup complete","STEP 3 OF 3\nYour device is ready for its first test backup.")
        label("✓").apply { textSize=72f; gravity=Gravity.CENTER; setTextColor(lavender) }
        card("Server verified","Connection and device credentials checked this session.")
        card("Recovery key configured","Keep your separately saved key private.")
        button("Create first backup   →") {
            if(flow.canFinish()) goTab(2) else { status.text="Verify connection and recovery key first"; showPage("connect") }
        }
        buildingPage="home"
        newSection("zerotrust","Your private backup space")
        homeServer=card("Server",connectionSummary)
        card("Device",if(pairing.exists()) "Pairing saved on this device" else "Configure pairing in Settings")
        homeBackup=card("Last backup",lastBackup)
        button("Back up files") { goTab(2) }
        button("Restore backup") { goTab(3) }
        button("Enter / manage recovery key") { showPage("recovery") }
        buildingPage="history"
        newSection("Encrypted objects","Live server listing. Names stay encrypted; these are object IDs, not snapshot history.")
        button("Refresh") { loadHistory() }
        history=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        section.addView(history)
        buildingPage="settings"
        newSection("Settings","Connection, credentials and security")
        button("Server and device pairing   →") { showPage("connect") }
        button("Recovery key   →") { showPage("recovery") }
        button("Appearance and animated themes   →") { chooseTheme() }
        CheckBox(this).apply {
            text="Animated transitions and theme changes"; isChecked=motionEnabled; setTextColor(ink)
            setOnCheckedChangeListener { _,checked -> motionEnabled=checked; appearance.edit().putBoolean("motion",checked).apply(); if(!checked) themeAnimation?.end() }
            controls.add(this); section.addView(this)
        }
        card("Backup schedule","Off · Automatic jobs are not implemented.")
        card("Storage","Default server quota: 128 MiB per device. Live usage is available in your Windows dashboard.")
        card("Security","AES-256-GCM on-device encryption. Keystore-protected pairing. No content keys on the server.")
        card("About","zerotrust 0.1.0-dev · Development prototype. Independent security review and production recovery design remain pending.")
        button("Forget saved pairing") { forgetPairing() }
        buildingPage="explorer"
        newSection("File explorer","Only the folder you explicitly select is visible. Tap a file to select it for backup; no files are opened or uploaded automatically.")
        explorerPath=label("Selected folder")
        button("↑   Parent folder") { if(explorerTrail.size>1) { explorerTrail.removeAt(explorerTrail.lastIndex); refreshExplorer() } }
        button("Select current folder for backup") {
            val tree=requireNotNull(explorerTree)
            selectedFolder=tree
            selectedFolderId=explorerTrail.last().first
            selected=emptyList()
            selection.text="Selected folder: ${explorerTrail.last().second} · review before upload"
            goTab(2)
        }
        explorerRows=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        section.addView(explorerRows)
    }
    private fun showPage(name:String,animate:Boolean=true) {
        if(!pages.containsKey(name)) return
        currentPage=name
        for(i in 0 until pageHost.childCount) {
            val view=pageHost.getChildAt(i)
            view.animate().cancel(); view.visibility=if(view.tag==name) View.VISIBLE else View.GONE
            view.alpha=1f; view.translationY=0f
            pages[view.tag]?.let { content ->
                for(j in 0 until content.childCount) { content.getChildAt(j).apply { animate().cancel(); alpha=1f; translationY=0f } }
            }
            if(view.tag==name && animate && motionEnabled && ValueAnimator.areAnimatorsEnabled()) {
                view.alpha=0f; view.translationY=dp(24).toFloat()
                view.animate().alpha(1f).translationY(0f).setDuration(350).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                val content=pages[name]!!
                for(j in 0 until minOf(content.childCount,12)) {
                    val child=content.getChildAt(j)
                    child.animate().cancel(); child.alpha=0f; child.translationY=dp(10).toFloat()
                    child.animate().alpha(1f).translationY(0f).setStartDelay(j*22L).setDuration(260).start()
                }
            }
        }
        navigation.visibility=if(name in setOf("welcome","connect","recovery","complete")) View.GONE else View.VISIBLE
        if(::homeServer.isInitialized) { homeServer.text="Server\n$connectionSummary"; homeBackup.text="Last backup\n$lastBackup" }
        pageHost.announceForAccessibility(name.replaceFirstChar { it.uppercase() })
    }
    private fun goTab(id:Int) { navigation.selectedItemId=id; showPage(listOf("home","backup","restore","settings")[id-1]) }
    private fun card(title:String,description:String)=label("$title\n$description").apply {
        text=android.text.SpannableString("$title\n$description").apply {
            setSpan(android.text.style.StyleSpan(Typeface.BOLD),0,title.length,0)
            setSpan(android.text.style.ForegroundColorSpan(muted),title.length+1,length,0)
            setSpan(android.text.style.RelativeSizeSpan(.88f),title.length+1,length,0)
        }
        background=rounded(panel,20); setPadding(dp(18),dp(18),dp(18),dp(18))
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(8); bottomMargin=dp(6) }
        setLineSpacing(dp(5).toFloat(),1f)
    }
    private fun recoveryKey():ByteArray {
        return try { Vault.key(key.text.toString().trim()) } catch (_:IllegalArgumentException) {
            showPage("recovery")
            throw MissingRecoveryKey()
        }
    }
    private class MissingRecoveryKey:IllegalStateException()
    private fun recoveryBinding():String {
        val saved=checkNotNull(pairing.load()) { "Save and verify server pairing first" }
        return "zerotrust-recovery-v1\n${saved.endpoint}\n${saved.device}"
    }
    private fun saveRecovery() {
        if(recoveryStore.exists()) { status.text="A key is already stored. Remove it explicitly before replacing it."; return }
        if(!recoveryAcknowledged) { status.text="Confirm you have kept a separate private recovery copy first."; return }
        recoveryBinding()
        val bytes=recoveryKey(); bytes.fill(0)
        MaterialAlertDialogBuilder(this).setTitle("Protect a copy on this device?")
            .setMessage("Android Keystore will require device authentication to save/unlock this copy. Keep a separate recovery key: app reset, lock changes or phone loss can make this copy unavailable.")
            .setNegativeButton("Cancel",null).setPositiveButton("Authenticate and save") { _,_ ->
                authenticateKeyAction {
                    val secret=recoveryKey()
                    try { recoveryStore.save(secret,recoveryBinding()); status.text="Recovery copy protected by Android Keystore. Keep your separate copy." }
                    finally { secret.fill(0) }
                }
            }.show()
    }
    private fun unlockRecovery() {
        val bytes=recoveryStore.load(recoveryBinding())
        try { key.setText(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)); status.text="Recovery key unlocked for this foreground session." }
        finally { bytes.fill(0) }
    }
    private fun lockRecovery() { key.setText(""); flow.recoveryReady=false; status.text="Recovery key locked." }
    private fun authenticateKeyAction(action:()->Unit) {
        if(!recoveryStore.supported()) { status.text="Set a secure Android PIN/password first. Manual recovery-key entry remains available."; return }
        recoveryBinding()
        authenticating=true; pendingKeyAction=action
        if(Build.VERSION.SDK_INT>=30) {
            authentication=android.os.CancellationSignal()
            android.hardware.biometrics.BiometricPrompt.Builder(this)
                .setTitle("Unlock zerotrust recovery key")
                .setSubtitle("Authenticate with your device lock or strong biometric")
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build().authenticate(authentication!!,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult) { finishKeyAuthentication(true) }
                    override fun onAuthenticationError(code:Int,message:CharSequence) { finishKeyAuthentication(false) }
                })
        } else {
            val intent=getSystemService(android.app.KeyguardManager::class.java).createConfirmDeviceCredentialIntent("zerotrust recovery key","Confirm your device lock to protect or unlock your recovery copy")
            if(intent==null) finishKeyAuthentication(false) else startActivityForResult(intent,14)
        }
    }
    private fun finishKeyAuthentication(success:Boolean) {
        authenticating=false; authentication=null
        val action=pendingKeyAction; pendingKeyAction=null
        if(!success || isDestroyed || isFinishing) { status.text="Device authentication cancelled. Stored key unchanged."; return }
        try { action?.invoke() } catch (_:Exception) { status.text="Protected key unavailable. Retry authentication, or use your separate recovery key. Nothing was silently reset." }
    }
    private fun refreshExplorer() {
        val tree=requireNotNull(explorerTree); val parent=explorerTrail.last().first
        task({ SelectedFolderExplorer.list(contentResolver,tree,parent) }, { entries ->
            controls.removeAll { control -> var p=control.parent; var found=false; while(p is ViewGroup) { if(p===explorerRows) { found=true; break }; p=p.parent }; found }
            explorerRows.removeAllViews(); explorerPath.text=explorerTrail.joinToString(" / ") { it.second }
            val previous=section; section=explorerRows
            if(entries.isEmpty()) card("Empty folder","There are no readable items in this selected folder.")
            entries.forEach { entry -> button((if(entry.directory) "▣  " else "▤  ")+entry.name+(if(entry.directory) "   →" else "\n"+(entry.size?.let { "$it bytes" } ?: "Size unknown"))) {
                if(entry.directory) {
                    check(explorerTrail.size<32 && explorerTrail.none { it.first==entry.id })
                    explorerTrail.add(entry.id to entry.name); refreshExplorer()
                } else {
                    selected=listOf(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,entry.id)); selectedFolder=null
                    selection.text="1 file selected: ${entry.name} · not uploaded"; goTab(2)
                }
            } }
            section=previous; status.text="${entries.size} entries · selected folder only"
        })
    }
    private fun chooseTheme() {
        MaterialAlertDialogBuilder(this).setTitle("Animated accent theme")
            .setItems(ThemePalette.names) { _,which ->
                appearance.edit().putInt("palette",which).apply()
                themeAnimation?.cancel()
                val target=ThemePalette.accents[which]
                if(motionEnabled && ValueAnimator.areAnimatorsEnabled()) {
                    themeAnimation=ValueAnimator.ofArgb(lavender,target).apply { duration=650; addUpdateListener { applyAccent(it.animatedValue as Int) }; start() }
                } else applyAccent(target)
            }.show()
    }
    private fun applyAccent(color:Int) {
        lavender=color; progress.setIndicatorColor(color); navigation.itemIconTintList=ColorStateList.valueOf(color)
        for(control in controls) if(control is MaterialButton && control.tag=="primary") control.backgroundTintList=ColorStateList.valueOf(color)
    }
    private fun loadHistory() {
        val c=connection()
        task({ objectList(c) }, { ids ->
            controls.removeAll { control -> var parent=control.parent; var found=false; while(parent is ViewGroup) { if(parent===history) { found=true; break }; parent=parent.parent }; found }
            history.removeAllViews()
            val previous=section; section=history
            if(ids.isEmpty()) card("No backups yet","Create your first encrypted backup in the Backups tab.")
            ids.take(100).forEach { id -> button("Object ${id.take(12)}…   →") { objectId.setText(id); goTab(3) } }
            if(ids.size>100) card("Showing first 100 objects","Use List encrypted objects in Restore to select from the complete list.")
            section=previous
            status.text="${ids.size} encrypted objects on server"
        })
    }
    private fun sectionFor(wrapper:FrameLayout)=wrapper.getChildAt(0)
    private fun field(hintText: String, secret: Boolean = false):EditText {
        val container=TextInputLayout(this).apply {
            hint=hintText; boxBackgroundMode=TextInputLayout.BOX_BACKGROUND_OUTLINE
            setBoxCornerRadii(dp(16).toFloat(),dp(16).toFloat(),dp(16).toFloat(),dp(16).toFloat())
            if(secret) endIconMode=TextInputLayout.END_ICON_PASSWORD_TOGGLE
            layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(16); bottomMargin=dp(8) }
        }
        val input=TextInputEditText(container.context).apply {
        setSingleLine(true); setSaveEnabled(false)
        setTextColor(ink); setHintTextColor(muted); textSize = 15f
        minHeight = dp(56)
        inputType = InputType.TYPE_CLASS_TEXT or if(secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        controls.add(this)
        }
        container.addView(input); section.addView(container); return input
    }
    private fun button(title: String, action: () -> Unit) {
        section.addView(MaterialButton(this).apply {
            text = title; isAllCaps = false; minHeight = dp(48); isFocusable = true
            textSize = 14f; setTextColor(Color.rgb(36,27,57)); cornerRadius=dp(24)
            val secondary=title.startsWith("←") || listOf("Forget","Choose","View","Refresh","List","Server","Recovery key","Enter /","Restore backup","Generate").any { title.startsWith(it) }
            backgroundTintList = ColorStateList.valueOf(if(secondary) panel else lavender)
            if(secondary) setTextColor(ink)
            tag=if(secondary) "secondary" else "primary"
            layoutParams=LinearLayout.LayoutParams(-1,dp(58)).apply { topMargin=dp(10) }
            controls.add(this)
            setOnClickListener {
                if (busy || authenticating || pending != null || pendingFile!=null) status.text = "Finish the current action first"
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
        val start=android.os.SystemClock.elapsedRealtime()
        task({ objectList(c); Unit }, {
            flow.connected=true
            connectionSummary="Verified · ${android.os.SystemClock.elapsedRealtime()-start} ms (API round trip)"
            status.text="Connection verified. Remember pairing, then continue to recovery."
        })
    }
    private fun rememberPairing() {
        require(!pairing.exists())
        val c = connection()
        MaterialAlertDialogBuilder(this).setTitle("Remember this server pairing?")
            .setMessage("Verify credentials at " + c.endpoint + " and save them bound to this address with Android Keystore. HTTPS uses Android certificate and hostname checks. The local tunnel does not establish a remote server identity. The recovery key is not saved.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Verify and save") { _,_ ->
                task({
                    objectList(c)
                    pairing.save(PairingStore.Credentials(c.device,c.token,c.endpoint))
                }, { flow.connected=true; connectionSummary="Verified · pairing saved"; status.text="Pairing saved. Continue to recovery key."; showPage("recovery") })
            }.show()
    }
    private fun forgetPairing() {
        MaterialAlertDialogBuilder(this).setTitle("Forget local pairing?")
            .setMessage("Removes saved pairing and its on-device recovery-key copy. Keep your separate recovery key first. Server access is not revoked and encrypted backups are not deleted.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Forget") { _,_ ->
                task({ recoveryStore.forget(); pairing.forget() }, {
                    endpoint.setText(ServerEndpoint.LOCAL); device.setText(""); token.setText(""); key.setText("")
                    flow.reset(); connectionSummary="Not paired"; showPage("connect")
                    status.text = "Local pairing forgotten. Revoke the old token on your server if necessary."
                })
            }.show()
    }
    private fun reviewPairingCode(text: String) {
        check(!pairing.exists() && !busy && pending == null)
        val scanned = PairingCode.parse(text)
        MaterialAlertDialogBuilder(this).setTitle("Pair this device?")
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
                    flow.connected=true; connectionSummary="Verified · QR pairing saved"; showPage("recovery")
                    status.text = "QR pairing verified and saved. Recovery key remains separate."
                })
            }.show()
    }
    private fun reviewFolder() {
        val tree = requireNotNull(selectedFolder)
        val parent=selectedFolderId ?: android.provider.DocumentsContract.getTreeDocumentId(tree)
        task({ FolderBackup.inventory(contentResolver,tree,parent) }, { items ->
            val files = items.count { !it.directory }
            MaterialAlertDialogBuilder(this).setTitle("Back up selected folder?")
                .setMessage("$files files and ${items.size-files} subfolders were found in the folder you selected. The app will read only these items and upload one encrypted ZIP (8 MiB maximum). No automatic extraction or future access.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Encrypt and upload") { _,_ ->
                    try { backupFolder(items) } catch (e: Exception) {
                        status.text = errorText(e)
                    }
                }.show()
        })
    }
    private fun backupFolder(items: List<FolderBackup.Item>) {
        val c = connection()
        val k = recoveryKey()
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
            lastBackup="Folder archive verified · this session"
        })
    }
    private fun selectedId(): String = objectId.text.toString().trim().also { require(it.removePrefix("file:").matches(Regex("[a-f0-9]{32}"))) }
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
        progress.visibility=View.VISIBLE; navigation.isEnabled=false
        worker.execute {
            val result = runCatching(job)
            runOnUiThread {
                busy = false
                controls.forEach { it.isEnabled = true }
                progress.visibility=View.GONE; navigation.isEnabled=true
                refreshPairingControls()
                if(isDestroyed || isFinishing) { result.getOrNull()?.let(discard); return@runOnUiThread }
                result.onSuccess(done).onFailure { status.text = errorText(it) }
            }
        }
    }
    private fun errorText(e: Throwable): String = when(e) {
        is MissingRecoveryKey -> "Enter your existing recovery key, or generate and privately save a key for your first backup."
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
        val uris = selected.toList()
        if(uris.isEmpty()) { status.text="Choose files first, then create the backup."; return }
        require(uris.size <= 20)
        val c = connection()
        val k = recoveryKey()
        task({
            val ids = mutableListOf<String>()
            var failed = 0
            try {
                for (uri in uris) {
                    val number=ids.size+failed+1
                    runOnUiThread { if(!isDestroyed) status.text="Encrypting / uploading file $number of ${uris.size} · read-back verification required" }
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    try {
                        val name = displayName(uri)
                        val transport=BackupTransport(c.endpoint,c.device,c.token)
                        var activeFile:String?=null
                        try {
                            val id=requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                                ChunkedFile.upload(k,name,input,{ path,blob ->
                                    val file=path.substringBefore('/');activeFile=file
                                    transport.putPart(file,path.substringAfter('/'),blob)
                                },{ file,manifest ->
                                    activeFile=file
                                    transport.putPart(file,"manifest",manifest)
                                    val saved=transport.request("GET",file,filePart="manifest")
                                    try {require(saved.contentEquals(manifest))}finally{saved.fill(0)}
                                },{ bytes -> runOnUiThread { if(!isDestroyed) status.text="File $number of ${uris.size} · ${bytes/1048576} MiB encrypted and sent" } })
                            }
                            ids.add("file:$id")
                        }catch(e:Exception) {
                            activeFile?.let { file -> runOnUiThread { if(!isDestroyed) objectId.setText("file:$file") } }
                            throw e
                        }
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt(); throw e
                    } catch (_: Exception) { failed++ }
                }
                BackupResult(ids,failed)
            } finally { k.fill(0) }
        }, { result ->
            result.ids.lastOrNull()?.let { objectId.setText(it) }
            status.text = "${result.ids.size} of ${uris.size} encrypted backups confirmed. ${result.failed} unconfirmed; list objects before retrying."
            if(result.ids.isNotEmpty()) lastBackup="${result.ids.size} files verified · this session"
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
        val response=JSONObject(request(c,"GET").toString(Charsets.UTF_8))
        val arr = response.getJSONArray("objects")
        require(arr.length() <= 10000)
        val ids = (0 until arr.length()).map { arr.getString(it) }
        require(ids.all { it.matches(Regex("[a-f0-9]{32}")) } && ids.distinct().size == ids.size)
        val files=response.optJSONArray("files")
        val fileIds=if(files==null) emptyList() else (0 until files.length()).map {files.getString(it)}
        require(fileIds.size<=10000 && fileIds.all{it.matches(Regex("[a-f0-9]{32}"))} && fileIds.distinct().size==fileIds.size)
        return ids+fileIds.map{"file:$it"}
    }
    private fun restore() {
        val id = selectedId(); val c = connection(); val k = recoveryKey()
        if(id.startsWith("file:")) {
            restoreChunked(c,k,id.removePrefix("file:"));return
        }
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
        MaterialAlertDialogBuilder(this).setTitle("Permanently delete encrypted object?")
            .setMessage("This prototype has no trash or undo. A deleted object cannot be restored from this server.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Delete") { _,_ -> task({
                if(id.startsWith("file:")) BackupTransport(c.endpoint,c.device,c.token).request("DELETE",id.removePrefix("file:"),filePart="delete") else request(c,"DELETE",id)
                Unit
            },{status.text="Object deleted"}) }.show()
    }
    private fun restoreChunked(c:Connection,k:ByteArray,id:String) {
        task({
            try {
            val transport=BackupTransport(c.endpoint,c.device,c.token)
            val manifest=ChunkedFile.manifest(k,id,transport.request("GET",id,filePart="manifest"))
            val temp=java.io.File.createTempFile("verified-restore-",".tmp",cacheDir)
            try {
                temp.outputStream().use { output -> ChunkedFile.restore(k,manifest,{part->transport.request("GET",id,filePart=part)},output) }
                manifest.name to temp
            }catch(e:Exception){temp.delete();throw e}
            }finally{k.fill(0)}
        },{ (name,temp) ->
            pendingFile=temp
            try {startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {addCategory(Intent.CATEGORY_OPENABLE);type="application/octet-stream";putExtra(Intent.EXTRA_TITLE,name)},15)}
            catch(e:Exception){temp.delete();pendingFile=null;status.text=errorText(e)}
        },{it.second.delete()})
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==15) {
            val temp=pendingFile ?: return;pendingFile=null
            val uri=data?.data
            if(resultCode!=RESULT_OK || uri==null) {temp.delete();status.text="Restore cancelled";return}
            task({try {requireNotNull(contentResolver.openOutputStream(uri,"w")).use{out->temp.inputStream().use{it.copyTo(out)}}}finally{temp.delete()}},{status.text="Verified large file restored to selected destination"})
            return
        }
        if(requestCode==14) { finishKeyAuthentication(resultCode==RESULT_OK); return }
        if(requestCode==13 && resultCode==RESULT_OK) {
            explorerTree=data?.data
            explorerTree?.let { tree ->
                explorerTrail.clear(); explorerTrail.add(android.provider.DocumentsContract.getTreeDocumentId(tree) to "Selected folder")
                showPage("explorer"); refreshExplorer()
            }
            return
        }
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
            selectedFolderId=null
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
        if (::pageHost.isInitialized) pageHost.requestLayout()
    }
    @Deprecated("Legacy Activity navigation")
    override fun onBackPressed() {
        if(busy || pending!=null || pendingFile!=null) { status.text="Wait for the current operation or finish the save picker."; return }
        when(currentPage) {
            "welcome","home" -> super.onBackPressed()
            "connect" -> showPage(if(pairing.exists()) "settings" else "welcome")
            "recovery" -> showPage("connect")
            "complete" -> showPage("recovery")
            "history" -> goTab(2)
            "explorer" -> if(explorerTrail.size>1) { explorerTrail.removeAt(explorerTrail.lastIndex); refreshExplorer() } else goTab(2)
            else -> goTab(1)
        }
    }
    override fun onDestroy() {
        authentication?.cancel(); pendingKeyAction=null; themeAnimation?.cancel()
        pending?.data?.fill(0); pending = null
        pendingFile?.delete();pendingFile=null
        selected = emptyList(); selectedFolder = null
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun onStop() {
        super.onStop()
        if(!authenticating && ::key.isInitialized) { key.setText(""); flow.recoveryReady=false }
        themeAnimation?.end()
    }
}
