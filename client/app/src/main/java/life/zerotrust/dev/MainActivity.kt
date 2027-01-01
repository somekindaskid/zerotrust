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
    private var recoveryResume:(()->Unit)?=null
    private var recoveryPrompt:android.app.Dialog?=null
    private var screenshotReview:android.app.Dialog?=null
    private var onlineGeneration=0L
    private var previewFile:java.io.File?=null
    private var previewAuthentication:( (ByteArray)->Unit )?=null
    private val categoryStore by lazy{CategoryStore(this)}
    private var categories=CategoryIndex()
    private var catalogueVersion:String?=null
    private var selectedCategory:String?=null
    private var onlineEntries:List<OnlineEntry> = emptyList()
    private lateinit var categoryChips:com.google.android.material.chip.ChipGroup
    private lateinit var onlineSummary:TextView
    private var buildingPage = "connect"
    private val recoveryStore by lazy { RecoveryKeyStore(this) }
    private var authentication:android.os.CancellationSignal?=null
    private var authenticating=false
    private val appLock=AppLockState()
    private var foreground=false
    private var appAuthentication:android.os.CancellationSignal?=null
    private var credentialTicket:Long?=null
    private var credentialRequest=0
    private var authGeneration=0L
    private lateinit var rootHost:FrameLayout
    private lateinit var lockScreen:LinearLayout
    private lateinit var lockMessage:TextView
    private val deferred=java.util.ArrayDeque<Pair<()->Unit,()->Unit>>()
    private val dialogs=mutableListOf<android.app.Dialog>()
    private var biometricCleanup:(()->Unit)?=null
    private val preferences by lazy { ClientPreferences({appearance.getString(it,null)},{k,v->appearance.edit().putString(k,v).apply()}) }
    private val appearance by lazy { getSharedPreferences("appearance",MODE_PRIVATE) }
    private var motionEnabled=true
    private var themeAnimation:ValueAnimator?=null
    private val controls = mutableListOf<View>()
    private val ink = Color.rgb(240,237,244)
    private val muted = Color.rgb(196,190,204)
    private var panel = Color.rgb(34,33,38)
    private var background = Color.rgb(18,18,21)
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
    private lateinit var status: TransientStatusView
    private lateinit var selection: TextView
    private var selected: List<Uri> = emptyList()
    private var selectedFolder: Uri? = null
    private var selectedFolderId:String?=null
    private val pairing by lazy { PairingStore(this) }
    private var pending: Vault.Opened? = null
    private var pendingFile:java.io.File?=null
    private var busy = false
    private var revoked=false
    private lateinit var revokedScreen:LinearLayout
    private val pairingMonitor=android.os.Handler(android.os.Looper.getMainLooper())
    private val monitor=object:Runnable {
        override fun run(){
            if(foreground&&!appLock.locked&&!revoked&&!busy&&!authenticating&&pairing.exists()) {
                worker.execute {
                    try{pairing.load()?.let{BackupTransport(it.endpoint,it.device,it.token).request("GET")}}
                    catch(e:BackupTransport.HttpFailure){if(e.rejectedPairing)runOnUiThread{whenUnlocked({showRevoked()})}}
                    catch(_:Exception){}
                }
            }
            if(!isDestroyed)pairingMonitor.postDelayed(this,15000)
        }
    }
    private data class Connection(val device: String, val token: String, val endpoint: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cacheDir.listFiles()?.filter {it.name.startsWith("verified-restore-") && it.name.endsWith(".tmp") }?.forEach {it.delete()}
        cacheDir.listFiles()?.filter{it.name.startsWith("private-preview-") }?.forEach{it.delete()}
        val palette=preferences.palette
        lavender=ThemePalette.accents[palette];panel=ThemePalette.surfaces[palette];background=ThemePalette.backgrounds[palette]
        motionEnabled=appearance.getBoolean("motion",true)
        applyScreenPrivacy()
        window.statusBarColor = background
        window.navigationBarColor = background
        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(this@MainActivity.background)
        }
        rootHost=FrameLayout(this)
        rootHost.addView(layout,FrameLayout.LayoutParams(-1,-1))
        layout.visibility=View.INVISIBLE
        setContentView(rootHost)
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
        status = TransientStatusView(this).apply {
            textSize=13f;setTextColor(ink);setPadding(dp(18),dp(14),dp(18),dp(14))
            background=rounded(panel,18);elevation=dp(8).toFloat();tag="card"
            allowed={this@MainActivity.foreground&&!appLock.locked&&!revoked}
            motion={motionEnabled}
        }
        progress=LinearProgressIndicator(this).apply { isIndeterminate=true; setIndicatorColor(lavender); trackColor=panel; visibility=View.GONE }
        layout.addView(progress,LinearLayout.LayoutParams(-1,dp(4)))
        pageHost=SwipePageHost(this).apply{
            allowed={canManageOnline()&&currentPage in PageMotion.tabs&&dialogs.none{it.isShowing}}
            navigate={dx,dy->PageMotion.swipe(currentPage,dx,dy,dp(64).toFloat())?.let{goTab(PageMotion.tabs.indexOf(it)+1)}}
        }
        val contentHost=FrameLayout(this)
        contentHost.addView(pageHost,FrameLayout.LayoutParams(-1,-1))
        contentHost.addView(status,FrameLayout.LayoutParams(-1,-2,Gravity.TOP).apply{setMargins(dp(16),dp(8),dp(16),0)})
        layout.addView(contentHost,LinearLayout.LayoutParams(-1,0,1f))
        navigation=BottomNavigationView(this).apply {
            setBackgroundColor(this@MainActivity.background)
            itemIconTintList=ColorStateList.valueOf(lavender)
            menu.add(0,1,0,"Home").setIcon(R.drawable.ic_home)
            menu.add(0,2,1,"Backups").setIcon(R.drawable.ic_backups)
            menu.add(0,3,2,"Restore").setIcon(R.drawable.ic_restore)
            menu.add(0,4,3,"Settings").setIcon(R.drawable.ic_settings)
            setOnItemSelectedListener { item ->
                if(appLock.locked || busy || authenticating || pending!=null || pendingFile!=null) false else { showPage(listOf("home","backup","restore","settings")[item.itemId-1]); true }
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
        button("Unlock saved recovery key") { unlockRecovery() }
        button("Save key securely on this device") { saveRecovery() }
        button("Lock recovery key now") { lockRecovery() }
        button("Remove saved recovery key") {
            removeRecoveryCopy()
        }
        button("Generate a new recovery key") {
            dialog().setTitle("Create a new key?")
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
            appearance.edit().putBoolean("setupComplete",true).apply()
            showPage(if(flow.connected) "complete" else "home")
        }
        buildingPage="backup"
        newSection("Backups", "Create a verified encrypted backup from files you select.")
        actionRow("Online explorer","Browse decrypted names · authenticate each file",R.drawable.ic_backups) { showPage("history"); withRecovery { loadHistory() } }
        selection = label("No file selected")
        actionRow("Files","Choose up to 20 files",R.drawable.ic_backups) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, 10)
        }
        actionRow("Folder","Choose a folder for an encrypted ZIP",R.drawable.ic_backups) {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },12)
        }
        button("Create encrypted backup") {
            if(selectedFolder!=null) withRecovery { reviewFolder() } else withRecovery { backup() }
        }
        buildingPage="restore"
        newSection("Restore", "Choose an encrypted object. It is authenticated before you select a save destination.")
        button("List encrypted objects") { listObjects() }
        objectId = field("Object ID to restore or delete")
        button("Restore selected backup") { withRecovery { restore() } }
        actionRow("Delete selected backup","Permanent deletion · requires confirmation",R.drawable.ic_settings) { deleteObject() }
        actionRow("Discard incomplete upload","Reclaim space for an unfinished file ID",R.drawable.ic_settings) {
            dialog().setTitle("Discard this session's incomplete upload?")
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
        buildLockScreen()
        buildRevokedScreen()
        applyColours(lavender,panel,background)
    }

    private fun dialog():MaterialAlertDialogBuilder=object:MaterialAlertDialogBuilder(this,when(preferences.palette){1->R.style.Overlay_ZeroTrust_Ocean;2->R.style.Overlay_ZeroTrust_Grove;else->R.style.Overlay_ZeroTrust_Lavender}) {
        override fun create():androidx.appcompat.app.AlertDialog {
            return super.create().also { created -> dialogs.add(created);created.setOnDismissListener{dialogs.remove(created)} }
        }
    }
    private fun applyScreenPrivacy() {
        if(preferences.hideScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    private fun buildLockScreen() {
        lockScreen=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(32),dp(40),dp(32),dp(40));setBackgroundColor(this@MainActivity.background) }
        lockScreen.addView(ImageView(this).apply {setImageResource(R.drawable.ic_shield);contentDescription="App locked"},LinearLayout.LayoutParams(dp(80),dp(80)))
        lockScreen.addView(TextView(this).apply {text="zerotrust is locked";textSize=26f;setTextColor(ink);gravity=Gravity.CENTER})
        lockMessage=TextView(this).apply {text="Unlock with your Android device lock. Recovery-key decryption is separate.";setTextColor(muted);gravity=Gravity.CENTER;setPadding(0,dp(20),0,dp(20));accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE}
        lockScreen.addView(lockMessage)
        lockScreen.addView(MaterialButton(this).apply {text="Unlock app";setOnClickListener{authenticateApp()};backgroundTintList=ColorStateList.valueOf(lavender)})
        rootHost.addView(lockScreen,FrameLayout.LayoutParams(-1,-1))
    }
    private fun lockInterface() {
        if(::status.isInitialized)status.clearBanner()
        onlineGeneration++
        onlineEntries=emptyList();categories=CategoryIndex();selectedCategory=null
        if(::categoryChips.isInitialized)categoryChips.removeAllViews()
        if(::history.isInitialized)history.removeAllViews()
        previewFile?.delete();previewFile=null;previewAuthentication=null
        appLock.lock();authGeneration++
        appAuthentication?.cancel();appAuthentication=null
        authentication?.cancel();authentication=null;authenticating=false
        biometricCleanup?.invoke();biometricCleanup=null
        if(::key.isInitialized) {key.setText("");flow.recoveryReady=false}
        dialogs.toList().forEach{it.dismiss()};dialogs.clear()
        layout.visibility=View.INVISIBLE
        recoveryResume=null;recoveryPrompt=null
        if(::lockScreen.isInitialized) {lockScreen.visibility=View.VISIBLE;lockMessage.text="App locked. Unlock to continue. Existing transfers may finish while locked."}
    }
    private fun authenticateApp() {
        if(!foreground || !appLock.locked || appAuthentication!=null || credentialTicket!=null)return
        val secure=getSystemService(android.app.KeyguardManager::class.java).isDeviceSecure
        if(!secure){lockMessage.text="Set a secure Android PIN, password or pattern in system Settings, then retry. zerotrust stays locked.";return}
        val ticket=appLock.generation
        if(Build.VERSION.SDK_INT>=30) {
            val signal=android.os.CancellationSignal();appAuthentication=signal
            try {android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Unlock zerotrust")
                .setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG or android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build().authenticate(signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                    override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){if(ticket==appLock.generation){appAuthentication=null;unlockInterface(ticket)}}
                    override fun onAuthenticationError(code:Int,message:CharSequence){if(ticket==appLock.generation){appAuthentication=null;lockMessage.text="Authentication cancelled or unavailable. Tap Unlock app to retry."}}
                })}catch(e:Exception){appAuthentication=null;lockMessage.text="Android authentication unavailable. Check your secure screen lock and retry."}
        }else {
            val intent=getSystemService(android.app.KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Unlock zerotrust","Confirm your Android device lock")
            if(intent!=null){credentialTicket=ticket;credentialRequest=1000+(ticket%20000).toInt();startActivityForResult(intent,credentialRequest)}
        }
    }
    private fun unlockInterface(ticket:Long) {
        if(!foreground || isDestroyed || !appLock.unlock(ticket))return
        lockScreen.visibility=View.GONE;layout.visibility=View.VISIBLE
        if(revoked){showRevoked();return}
        while(!deferred.isEmpty()&&!appLock.locked){val item=deferred.removeFirst();item.first()}
        if(!busy&&!revoked)reviewScreenshot()
    }
    private fun buildRevokedScreen(){
        revokedScreen=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(32),dp(32),dp(32),dp(32));setBackgroundColor(this@MainActivity.background);visibility=View.GONE}
        revokedScreen.addView(TextView(this).apply{text="✕";textSize=88f;setTextColor(Color.rgb(255,100,110));gravity=Gravity.CENTER;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO})
        revokedScreen.addView(TextView(this).apply{text="This device has been revoked";textSize=26f;setTextColor(ink);gravity=Gravity.CENTER;setPadding(0,dp(20),0,dp(28))})
        revokedScreen.addView(MaterialButton(this).apply{text="Close app";setOnClickListener{finishAndRemoveTask()};backgroundTintList=ColorStateList.valueOf(lavender)})
        rootHost.addView(revokedScreen,FrameLayout.LayoutParams(-1,-1))
    }
    private fun showRevoked(){
        if(isDestroyed||isFinishing)return
        revoked=true
        status.clearBanner()
        onlineEntries=emptyList();categories=CategoryIndex();selectedCategory=null
        if(::history.isInitialized)history.removeAllViews()
        if(::categoryChips.isInitialized)categoryChips.removeAllViews()
        onlineGeneration++;previewAuthentication=null;previewFile?.delete();previewFile=null
        key.setText("");flow.reset()
        authentication?.cancel();biometricCleanup?.invoke();biometricCleanup=null
        dialogs.toList().forEach{it.dismiss()}
        pending?.data?.fill(0);pending=null;pendingFile?.delete();pendingFile=null
        while(!deferred.isEmpty())deferred.removeFirst().second()
        layout.visibility=View.INVISIBLE;lockScreen.visibility=View.GONE;revokedScreen.visibility=View.VISIBLE;revokedScreen.bringToFront()
        revokedScreen.announceForAccessibility("This device has been revoked. Close app.")
    }
    private fun whenUnlocked(action:()->Unit,discard:()->Unit={}) {
        if(isDestroyed||isFinishing){discard();return}
        if(appLock.locked||!foreground)deferred.add(action to discard) else action()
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
    private fun sectionHeading(text:String){label(text.uppercase(java.util.Locale.ROOT)).apply{textSize=11f;letterSpacing=.12f;setTextColor(lavender);setPadding(dp(4),dp(26),dp(4),dp(8))}}
    private fun actionRow(title:String,subtitle:String,icon:Int,action:()->Unit){
        val row=com.google.android.material.card.MaterialCardView(this).apply{
            radius=dp(22).toFloat();setCardBackgroundColor(panel);strokeWidth=0
            isClickable=true;isFocusable=true;contentDescription="$title. $subtitle"
            layoutParams=LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(8);bottomMargin=dp(3)}
            tag="actionRow"
            setOnClickListener{if(!appLock.locked&&!revoked&&!busy&&!authenticating&&pending==null&&pendingFile==null)try{action()}catch(e:Exception){status.text=errorText(e)}}
        }
        val content=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(18),dp(18),dp(16),dp(18));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
        content.addView(ImageView(this).apply{setImageResource(icon);imageTintList=ColorStateList.valueOf(lavender)},LinearLayout.LayoutParams(dp(26),dp(26)))
        val text=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),0,dp(12),0)}
        text.addView(TextView(this).apply{this.text=title;textSize=16f;setTextColor(ink);typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)})
        text.addView(TextView(this).apply{this.text=subtitle;textSize=12f;setTextColor(muted);setPadding(0,dp(4),0,0)})
        content.addView(text,LinearLayout.LayoutParams(0,-2,1f))
        content.addView(TextView(this).apply{this.text="›";textSize=26f;setTextColor(muted)})
        row.addView(content);controls.add(row);section.addView(row)
        addPressMotion(row)
    }
    private fun addPressMotion(view:View){
        view.setOnTouchListener{target,event->
            if(motionEnabled&&ValueAnimator.areAnimatorsEnabled()){
                val scale=if(event.actionMasked==android.view.MotionEvent.ACTION_DOWN).98f else 1f
                if(event.actionMasked in setOf(android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL))
                    target.animate().scaleX(scale).scaleY(scale).setDuration(if(scale<1)90 else 160).setInterpolator(android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start()
            }
            false
        }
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
        newSection("zerotrust","YOUR PRIVATE BACKUP SPACE")
        section.addView(ImageView(this).apply{setImageResource(R.drawable.ic_shield);contentDescription="Your encrypted backup space"},LinearLayout.LayoutParams(-1,dp(88)).apply{topMargin=dp(12);bottomMargin=dp(12)})
        homeServer=card("Server",connectionSummary)
        homeBackup=card("Last backup",lastBackup)
        button("Back up files") { goTab(2) }
        actionRow("Restore a backup","Verify and save a copy to your device",R.drawable.ic_restore) { goTab(3) }
        actionRow("Online explorer","Your device's encrypted backups",R.drawable.ic_backups) {showPage("history");withRecovery{loadHistory()}}
        buildingPage="history"
        newSection("Your files","PRIVATE ONLINE LIBRARY")
        val tools=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        val create=MaterialButton(this).apply{text="＋  Create";cornerRadius=dp(24);setOnClickListener{
            if(!appLock.locked&&!busy&&!revoked){val menu=android.widget.PopupMenu(this@MainActivity,this);menu.menu.add("Folder");menu.menu.add("Text file");menu.setOnMenuItemClickListener{item->withRecovery{if(item.title=="Folder")createCategory()else createOnlineText()};true};menu.show()}
        }}
        val refresh=MaterialButton(this,null,com.google.android.material.R.attr.borderlessButtonStyle).apply{text="Refresh";setOnClickListener{if(!appLock.locked&&!busy)withRecovery{loadHistory()}}}
        val viewMode=MaterialButton(this,null,com.google.android.material.R.attr.borderlessButtonStyle).apply{
            text=if(appearance.getBoolean("onlineGrid",false))"List" else "Grid"
            contentDescription="Switch online explorer between list and grid"
            setOnClickListener{if(!appLock.locked&&!busy&&!revoked){val grid=!appearance.getBoolean("onlineGrid",false);appearance.edit().putBoolean("onlineGrid",grid).apply();text=if(grid)"List" else "Grid";renderOnlineLibrary()}}
        }
        controls.add(create);controls.add(refresh);controls.add(viewMode);tools.addView(create,LinearLayout.LayoutParams(0,-2,1f));tools.addView(refresh);tools.addView(viewMode);section.addView(tools)
        categoryChips=com.google.android.material.chip.ChipGroup(this).apply{isSingleSelection=true;isSelectionRequired=true}
        section.addView(categoryChips)
        onlineSummary=label("Unlock to browse your files").apply{textSize=12f;setTextColor(muted)}
        history=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        section.addView(history)
        buildingPage="settings"
        newSection("Settings","Connection, credentials and security")
        sectionHeading("Connection & security")
        actionRow("Server & pairing","Manage the saved server and device credentials",R.drawable.ic_settings) { showPage("connect") }
        actionRow("Recovery key","Unlock, lock or manage your original key",R.drawable.ic_shield) { withRecovery { showRecoveryActions() } }
        com.google.android.material.materialswitch.MaterialSwitch(this).apply {
            text="Hide screen";isChecked=preferences.hideScreen
            setOnCheckedChangeListener{_,checked->preferences.hideScreen=checked;applyScreenPrivacy()}
            controls.add(this);section.addView(this)
        }
        sectionHeading("Make it yours")
        com.google.android.material.materialswitch.MaterialSwitch(this).apply{
            text="Floating screenshot shutter";isChecked=getSharedPreferences("screenshot-tool",MODE_PRIVATE).getBoolean("enabled",false)
            setOnCheckedChangeListener{_,enabled->
                if(enabled){
                    dialog().setTitle("Enable screenshot shutter?")
                        .setMessage("A zerotrust icon appears at the bottom right over other apps. Only tapping it captures the current screen. You must enable zerotrust's Accessibility service in Android settings. Captures wait privately for Save encrypted or Discard; nothing uploads automatically. Protected screens remain blocked. Android 11+ required. Long-press the icon to turn it off.")
                        .setNegativeButton("Cancel"){_,_->isChecked=false}
                        .setPositiveButton("Open Android settings"){_,_->
                            if(Build.VERSION.SDK_INT>=30){getSharedPreferences("screenshot-tool",MODE_PRIVATE).edit().putBoolean("enabled",true).apply();startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))}
                            else{isChecked=false;status.text="Accessibility screenshots require Android 11+."}
                        }.show()
                }else getSharedPreferences("screenshot-tool",MODE_PRIVATE).edit().putBoolean("enabled",false).apply()
            }
            controls.add(this);section.addView(this)
        }
        actionRow("Review pending screenshot","Save encrypted or discard · no automatic uploads",R.drawable.ic_shield){reviewScreenshot()}
        actionRow("Screenshot icon layout","Resize or move the floating shutter",R.drawable.ic_settings){configureShutter()}
        actionRow("Colour palette","Lavender, Ocean or Grove",R.drawable.ic_settings) { chooseTheme() }
        CheckBox(this).apply {
            text="Animated transitions and theme changes"; isChecked=motionEnabled; setTextColor(ink)
            setOnCheckedChangeListener { _,checked -> motionEnabled=checked; appearance.edit().putBoolean("motion",checked).apply(); if(!checked) themeAnimation?.end() }
            controls.add(this); section.addView(this)
        }
        sectionHeading("Support")
        actionRow("Help & privacy","Recovery, permissions and development limits",R.drawable.ic_shield) { showPage("help") }
        actionRow("Forget this server","Removes local pairing · does not revoke server access",R.drawable.ic_settings) { forgetPairing() }
        buildingPage="help"
        newSection("Help","Privacy, recovery and development limits")
        button("←   Settings") {goTab(4)}
        card("Two independent locks","Unlock app accepts Android device credentials or strong biometrics. Decrypting a saved recovery key requires a separate strong-biometric Cipher operation; the app PIN fallback cannot decrypt it.")
        card("Original recovery copy","Keep your original private key. Uninstall, biometric enrollment changes, Keystore loss and device loss can invalidate the saved copy. Explicitly remove the local copy and re-enter the SAME original key.")
        card("Hide screen","On by default: blocks normal screenshots/recording and protects recent-app previews. Turning off allows Android capture and may expose recent views. App authentication stays active either way.")
        card("While locked","Leaving the app hides content and clears the key field. Already-started transfers may finish with temporary key bytes, cleared when the job finishes. Results and pickers wait until app unlock. Locking does not cancel transfers.")
        card("File selection","Android's system picker chooses local files/folders for backup. Your files is the online explorer. New online text files upload only after Create & upload confirmation.")
        card("Limits","Files use 4 MiB chunks and server quota. Folder ZIPs retain 8 MiB / 100-entry limits. No scheduling, incremental snapshots or phone-restart resume. Development prototype, not audited or production ready.")
    }
    private fun showPage(name:String,animate:Boolean=true) {
        if(!pages.containsKey(name)) return
        val previousPage=currentPage
        val direction=PageMotion.direction(previousPage,name)
        val moving=animate&&direction!=0&&motionEnabled&&ValueAnimator.areAnimatorsEnabled()
        if(currentPage=="history"&&name!="history"){
            onlineGeneration++;onlineEntries=emptyList();categories=CategoryIndex();selectedCategory=null
            if(::history.isInitialized)history.removeAllViews()
            if(::categoryChips.isInitialized)categoryChips.removeAllViews()
            if(::onlineSummary.isInitialized)onlineSummary.text="Unlock to browse your files"
        }
        currentPage=name
        for(i in 0 until pageHost.childCount) {
            val view=pageHost.getChildAt(i)
            view.animate().cancel();view.animate().setListener(null)
            view.visibility=if(view.tag==name || (moving&&view.tag==previousPage)) View.VISIBLE else View.GONE
            view.alpha=1f; view.translationY=0f;view.translationX=0f
            if(moving&&view.tag==previousPage){
                view.animate().alpha(0f).translationX(-direction*dp(48).toFloat()).setDuration(220).setInterpolator(android.view.animation.PathInterpolator(.2f,0f,0f,1f)).withEndAction{if(currentPage!=view.tag){view.visibility=View.GONE;view.translationX=0f;view.alpha=1f}}.start()
            }
            pages[view.tag]?.let { content ->
                for(j in 0 until content.childCount) { content.getChildAt(j).apply { animate().cancel(); alpha=1f; translationY=0f;scaleX=1f;scaleY=1f } }
            }
            if(view.tag==name && moving) {
                view.alpha=0f;view.translationX=direction*dp(64).toFloat()
                view.animate().alpha(1f).translationX(0f).setDuration(260).setInterpolator(android.view.animation.PathInterpolator(.2f,0f,0f,1f)).start()
            }
        }
        navigation.visibility=if(name in setOf("welcome","connect","recovery","complete")) View.GONE else View.VISIBLE
        if(::homeServer.isInitialized) { homeServer.text="Server\n$connectionSummary"; homeBackup.text="Last backup\n$lastBackup" }
        pageHost.announceForAccessibility(name.replaceFirstChar { it.uppercase() })
    }
    private fun goTab(id:Int) { if(navigation.selectedItemId==id)showPage(listOf("home","backup","restore","settings")[id-1]) else navigation.selectedItemId=id }
    private fun card(title:String,description:String)=label("$title\n$description").apply {
        tag="card"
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
            requestRecovery()
            throw MissingRecoveryKey()
        }
    }
    private fun withRecovery(action:()->Unit){
        val valid=runCatching{Vault.key(key.text.toString().trim()).also{it.fill(0)}}.isSuccess
        val complete=appearance.getBoolean("setupComplete",false)||(pairing.exists()&&recoveryStore.exists())
        when(RecoveryEntry.route(valid,recoveryStore.exists(),complete)){
            RecoveryEntry.Route.READY->action()
            RecoveryEntry.Route.UNLOCK_DIALOG->requestRecovery(action)
            RecoveryEntry.Route.SETUP->{recoveryResume=null;showPage("recovery");status.text="Enter the original recovery key to continue."}
        }
    }
    private fun requestRecovery(action:(()->Unit)?=null){
        if(recoveryPrompt?.isShowing==true)return
        val complete=appearance.getBoolean("setupComplete",false)||(pairing.exists()&&recoveryStore.exists())
        if(!recoveryStore.exists()||!complete){showPage("recovery");return}
        recoveryResume=action
        recoveryPrompt=dialog().setTitle("Unlock your recovery key")
            .setMessage("Your key is saved securely, but it is locked in memory. Use your fingerprint to keep backing up with the same key.")
            .setPositiveButton("Use fingerprint"){_,_->unlockRecovery()}
            .setNeutralButton("Set new key"){_,_->
                recoveryResume=null
                dialog().setTitle("A new key cannot restore earlier backups")
                    .setMessage("Your current saved key will not be overwritten. For existing backups, use fingerprint or enter the original key. Open key setup only if you intend to use a different key for future backups.")
                    .setNegativeButton("Keep existing key",null)
                    .setPositiveButton("Open key setup"){_,_->showPage("recovery")}.show()
            }
            .setNegativeButton("Cancel"){_,_->recoveryResume=null}.show()
    }
    private fun showRecoveryActions(){
        dialog().setTitle("Recovery key").setItems(arrayOf("Lock key now","Save protected copy","Enter original / set up another key","Remove unavailable local copy")){_,which->
            when(which){0->lockRecovery();1->saveRecovery();2->showPage("recovery");3->removeRecoveryCopy()}
        }.show()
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
        dialog().setTitle("Protect the same key on this device?")
            .setMessage("Each save/unlock requires a strong biometric, separate from the app lock. Keep your original private copy: uninstall, biometric enrollment changes or device loss can invalidate this local copy.")
            .setNegativeButton("Cancel",null).setPositiveButton("Authenticate and save") { _,_ ->
                try {
                    val secret=recoveryKey()
                    val binding=recoveryBinding()
                    val cipher=try{recoveryStore.prepareSave()}catch(e:Exception){secret.fill(0);throw e}
                    biometricOperation(cipher,{secret.fill(0)}) { authorized ->
                        recoveryStore.finishSave(authorized,secret,binding);status.text="Same recovery key saved with per-operation biometric protection."
                    }
                }catch(e:Exception){status.text="Biometric key storage unavailable. Keep manual entry and your original recovery copy."}
            }.show()
    }
    private fun unlockRecovery() {
        try {
            val binding=recoveryBinding()
            val (cipher,sealed)=recoveryStore.prepareLoad()
            biometricOperation(cipher,{sealed.fill(0)}) { authorized ->
                val bytes=recoveryStore.finishLoad(authorized,sealed,binding)
                val preview=previewAuthentication
                if(preview!=null){previewAuthentication=null;preview(bytes);return@biometricOperation}
                try{require(bytes.size==32);key.setText(java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));flow.recoveryReady=true;appearance.edit().putBoolean("setupComplete",true).apply();status.text="Recovery key unlocked until you leave the app."}finally{bytes.fill(0)}
                val resume=recoveryResume;recoveryResume=null;resume?.invoke()
            }
        }catch(e:Exception){previewAuthentication=null;status.text="Local copy unavailable or invalidated. Remove it explicitly, then enter your separately saved ORIGINAL recovery key."}
    }
    private fun lockRecovery() { key.setText(""); flow.recoveryReady=false; status.text="Recovery key locked." }
    private fun removeRecoveryCopy() {
        if(appLock.locked)return
        dialog().setTitle("Remove unavailable local copy?")
            .setMessage("App authentication permits removal, not decryption. Keep your original recovery key. Backups remain encrypted and unchanged; re-enter that SAME key after removal.")
            .setNegativeButton("Cancel",null).setPositiveButton("Remove local copy"){_,_->if(!appLock.locked){recoveryStore.forget();lockRecovery();status.text="Local copy removed. Enter the original recovery key to regain access."}}.show()
    }
    private fun biometricOperation(cipher:javax.crypto.Cipher,cleanup:()->Unit,action:(javax.crypto.Cipher)->Unit) {
        if(Build.VERSION.SDK_INT<28 || appLock.locked){cleanup();status.text="Biometric recovery storage needs Android 9+. Use manual original-key entry.";return}
        val ticket=++authGeneration;authenticating=true;biometricCleanup=cleanup
        val signal=android.os.CancellationSignal();authentication=signal
        val builder=android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("Authenticate recovery-key operation")
            .setSubtitle("Strong biometric only · app PIN unlock is separate")
            .setNegativeButton("Cancel",mainExecutor){_,_->signal.cancel()}
        if(Build.VERSION.SDK_INT>=30)builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
        try {
            builder.build().authenticate(android.hardware.biometrics.BiometricPrompt.CryptoObject(cipher),signal,mainExecutor,object:android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:android.hardware.biometrics.BiometricPrompt.AuthenticationResult){
                    if(ticket!=authGeneration)return
                    authenticating=false;authentication=null
                    try{if(foreground&&!appLock.locked&&result.cryptoObject?.cipher===cipher)action(cipher)}catch(e:Exception){status.text="Biometric key operation failed. Use the original private recovery copy; nothing was reset."}
                    finally{biometricCleanup?.invoke();biometricCleanup=null}
                }
                override fun onAuthenticationError(code:Int,message:CharSequence){if(ticket==authGeneration){authenticating=false;authentication=null;previewAuthentication=null;biometricCleanup?.invoke();biometricCleanup=null;status.text="Biometric cancelled or unavailable. Stored copy unchanged."}}
            })
        }catch(e:Exception){authenticating=false;authentication=null;biometricCleanup?.invoke();biometricCleanup=null;throw e}
    }
    private fun chooseTheme() {
        dialog().setTitle("Colour theme")
            .setItems(ThemePalette.names) { _,which ->
                preferences.palette=which
                themeAnimation?.cancel()
                val oldAccent=lavender;val oldSurface=panel;val oldBackground=background
                if(motionEnabled && ValueAnimator.areAnimatorsEnabled()) {
                    val evaluator=android.animation.ArgbEvaluator()
                    themeAnimation=ValueAnimator.ofFloat(0f,1f).apply { duration=360;interpolator=android.view.animation.PathInterpolator(.2f,0f,0f,1f);addUpdateListener {
                        val t=it.animatedValue as Float
                        applyColours(evaluator.evaluate(t,oldAccent,ThemePalette.accents[which]) as Int,evaluator.evaluate(t,oldSurface,ThemePalette.surfaces[which]) as Int,evaluator.evaluate(t,oldBackground,ThemePalette.backgrounds[which]) as Int)
                    };start() }
                } else applyColours(ThemePalette.accents[which],ThemePalette.surfaces[which],ThemePalette.backgrounds[which])
            }.show()
    }
    private fun applyColours(accent:Int,surface:Int,bg:Int) {
        lavender=accent;panel=surface;background=bg
        progress.setIndicatorColor(accent);progress.trackColor=surface
        navigation.itemIconTintList=ColorStateList.valueOf(accent);navigation.itemTextColor=ColorStateList.valueOf(accent);navigation.setBackgroundColor(bg)
        layout.setBackgroundColor(bg);if(::lockScreen.isInitialized)lockScreen.setBackgroundColor(bg)
        fun tint(view:View){
            when(view){
                is com.google.android.material.card.MaterialCardView->view.setCardBackgroundColor(surface)
                is MaterialButton->view.backgroundTintList=ColorStateList.valueOf(if(view.tag=="secondary")surface else accent)
                is TextInputLayout->{view.boxStrokeColor=accent;view.defaultHintTextColor=ColorStateList.valueOf(accent);view.setEndIconTintList(ColorStateList.valueOf(accent))}
                is ImageView->view.imageTintList=ColorStateList.valueOf(accent)
                is CheckBox->view.buttonTintList=ColorStateList.valueOf(accent)
                is com.google.android.material.materialswitch.MaterialSwitch->{view.thumbTintList=ColorStateList.valueOf(accent);view.trackTintList=ColorStateList.valueOf(surface)}
            }
            if(view.tag=="card")view.background=rounded(surface,20)
            if(view is ViewGroup)for(i in 0 until view.childCount)tint(view.getChildAt(i))
        }
        tint(rootHost)
    }
    private data class OnlineEntry(val id:String,val name:String,val size:Long)
    private fun loadHistory() {
        val c=connection();val k=recoveryKey();val generation=++onlineGeneration
        task({
            try{
                val transport=BackupTransport(c.endpoint,c.device,c.token)
                val remote=RemoteFolders.load(transport,k)
                val local=if(remote.version==null)categoryStore.load("${c.endpoint}\n${c.device}")else null
                val index=if(local!=null&&local.categories.isNotEmpty())local else remote.index
                val version=if(remote.version==null&&index.categories.isNotEmpty())RemoteFolders.save(transport,k,index,null)else remote.version
                val entries=objectList(c).take(100).map{id->
                    try{
                        if(id.startsWith("file:")){
                            val file=id.removePrefix("file:");val m=ChunkedFile.manifest(k,file,transport.request("GET",file,filePart="manifest"));OnlineEntry(id,m.name,m.size)
                        }else{
                            // Legacy format encrypts name and contents together: authenticate whole bounded object, discard bytes.
                            val opened=Vault.open(k,id,request(c,"GET",id))
                            try{OnlineEntry(id,opened.name,opened.data.size.toLong())}finally{opened.data.fill(0)}
                        }
                    }catch(e:BackupTransport.HttpFailure){throw e}
                    catch(_:Exception){OnlineEntry(id,"Unavailable with this recovery key",-1)}
                }
                Triple(entries,index,version)
            }finally{k.fill(0)}
        }, { (entries,index,version) ->
            if(generation!=onlineGeneration)return@task
            onlineEntries=entries;categories=index;catalogueVersion=version
            renderOnlineLibrary()
            status.text="${entries.size} backups shown · first 100 · encrypted folders saved on server"
        })
    }
    private fun renderOnlineLibrary(){
            categoryChips.removeAllViews()
            val names=listOf("All files","Uncategorized")+categories.categories
            names.forEach{name->
                val chip=com.google.android.material.chip.Chip(this).apply{text=if(name=="Uncategorized")"Unfiled" else name;isCheckable=true;isChecked=(selectedCategory?:"All files")==name;setOnClickListener{if(!busy){selectedCategory=if(name=="All files")null else name;renderOnlineLibrary()}}}
                categoryChips.addView(chip)
            }
            controls.removeAll { control -> var parent=control.parent; var found=false; while(parent is ViewGroup) { if(parent===history) { found=true; break }; parent=parent.parent }; found }
            history.removeAllViews()
            val previous=section; section=history
            val entries=onlineEntries.filter{entry->selectedCategory==null || if(selectedCategory=="Uncategorized")categories.assignments[entry.id]==null else categories.assignments[entry.id]==selectedCategory}
            onlineSummary.text="${selectedCategory?:"All files"} · ${entries.size} files"
            if(entries.isEmpty()) card("A place for your files","Create a text file here, or upload from the Backups tab. Folder names and membership are encrypted on your server.")
            if(appearance.getBoolean("onlineGrid",false)){
                val grid=GridLayout(this).apply{columnCount=2;useDefaultMargins=true;layoutParams=LinearLayout.LayoutParams(-1,-2)}
                entries.forEach{entry->
                    val tile=com.google.android.material.card.MaterialCardView(this).apply{
                        radius=dp(22).toFloat();setCardBackgroundColor(panel);strokeWidth=0;isClickable=true;isFocusable=true
                        contentDescription="${entry.name}. ${if(entry.size>=0)formatBytes(entry.size) else "Unavailable"}. File actions"
                        layoutParams=GridLayout.LayoutParams().apply{width=0;columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);setMargins(dp(4),dp(4),dp(4),dp(4))}
                        setOnClickListener{if(canManageOnline())showOnlineActions(entry)}
                    }
                    val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(18),dp(20),dp(18),dp(18));importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS}
                    body.addView(ImageView(this).apply{setImageResource(if(entry.name.endsWith(".zip",true))R.drawable.ic_backups else R.drawable.ic_restore);imageTintList=ColorStateList.valueOf(lavender)},LinearLayout.LayoutParams(dp(34),dp(34)))
                    body.addView(TextView(this).apply{text=entry.name;textSize=16f;setTextColor(ink);maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END;setPadding(0,dp(16),0,dp(6))})
                    body.addView(TextView(this).apply{text=if(entry.size>=0)formatBytes(entry.size)else "Unavailable";textSize=12f;setTextColor(muted)})
                    tile.addView(body);addPressMotion(tile);controls.add(tile);grid.addView(tile)
                }
                history.addView(grid)
            }else entries.forEach{entry->actionRow(entry.name,if(entry.size>=0) "${formatBytes(entry.size)}  ·  ${categories.assignments[entry.id]?:"Unfiled"}" else "Recovery key unavailable for this file",if(entry.name.endsWith(".zip",true))R.drawable.ic_backups else R.drawable.ic_restore){showOnlineActions(entry)}}
            if(selectedCategory!=null&&selectedCategory!="Uncategorized")actionRow("Remove folder","Files stay backed up and become unfiled",R.drawable.ic_settings){
                dialog().setTitle("Remove this folder?").setMessage("Only the encrypted folder organization is removed. No backed-up file is deleted.").setNegativeButton("Cancel",null).setPositiveButton("Remove"){_,_->
                    try{val name=selectedCategory!!;updateCategories({it.remove(name)}){selectedCategory=null}}
                    catch(e:Exception){status.text="Category could not be removed from local storage."}
                }.show()
            }
            section=previous
    }
    private fun canManageOnline()=!appLock.locked&&!revoked&&!busy&&!authenticating&&pending==null&&pendingFile==null
    private fun showOnlineActions(entry:OnlineEntry){
        dialog().setTitle(entry.name).setItems(arrayOf("Open securely","Restore a copy","Move to folder","Delete permanently")){_,which->
            if(!canManageOnline())return@setItems
            when(which){0->authenticatePreview(entry);1->{objectId.setText(entry.id);goTab(3)};2->withRecovery{assignCategory(entry)};3->deleteOnlineEntry(entry)}
        }.show()
    }
    private fun deleteOnlineEntry(entry:OnlineEntry){
        dialog().setTitle("Permanently delete this file?")
            .setMessage("${entry.name}\n\nDeletes this backup and its encrypted chunks from the server. No trash or undo. Other files and the phone's original are not removed.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete permanently"){_,_->
                if(!canManageOnline())return@setPositiveButton
                val c=connection();val generation=onlineGeneration
                task({
                    val transport=BackupTransport(c.endpoint,c.device,c.token)
                    if(entry.id.startsWith("file:"))transport.request("DELETE",entry.id.removePrefix("file:"),filePart="delete")
                    else transport.request("DELETE",entry.id)
                    Unit
                },{
                    if(generation!=onlineGeneration)return@task
                    onlineEntries=onlineEntries.filterNot{it.id==entry.id}
                    if(objectId.text.toString().trim()==entry.id)objectId.setText("")
                    previewFile?.delete();previewFile=null
                    renderOnlineLibrary()
                    status.text="Backup permanently deleted from server."
                    // Catalogue cleanup is a separate transaction: never claim it undid a deletion.
                    if(categories.assignments.containsKey(entry.id))withRecovery{
                        updateCategories({it.assign(entry.id,null)}){status.text="File deleted and encrypted folder assignment removed."}
                    }
                })
            }.show()
    }
    private fun formatBytes(size:Long)=when{size>=1048576->"%.1f MiB".format(size/1048576.0);size>=1024->"%.1f KiB".format(size/1024.0);else->"$size bytes"}
    private fun configureShutter(){
        val prefs=getSharedPreferences("screenshot-tool",MODE_PRIVATE)
        val body=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(24),dp(8),dp(24),dp(8))}
        val preview=FrameLayout(this).apply{background=rounded(panel,20)}
        val icon=ImageView(this).apply{setImageResource(R.mipmap.ic_launcher);contentDescription="Shutter layout preview"}
        preview.addView(icon,FrameLayout.LayoutParams(dp(40),dp(40)))
        body.addView(preview,LinearLayout.LayoutParams(-1,dp(180)))
        fun redraw(){preview.post{
            val size=dp(ShutterPosition.size(prefs.getInt("size",56)))/2
            icon.layoutParams=FrameLayout.LayoutParams(size,size).apply{leftMargin=ShutterPosition.pixel(prefs.getFloat("x",.95f),preview.width,size);topMargin=ShutterPosition.pixel(prefs.getFloat("y",.9f),preview.height,size)}
        }}
        fun slider(title:String,key:String,minimum:Float,maximum:Float,value:Float){
            val label=TextView(this).apply{text=title;setTextColor(ink);setPadding(0,dp(12),0,0)};body.addView(label)
            val control=com.google.android.material.slider.Slider(this).apply{
                valueFrom=minimum;valueTo=maximum;stepSize=1f;this.value=value.coerceIn(minimum,maximum);contentDescription=title
                addOnChangeListener{_,selected,user->if(user){if(key=="size")prefs.edit().putInt(key,selected.toInt()).apply()else prefs.edit().putFloat(key,selected/100f).apply();redraw()}}
            };body.addView(control)
        }
        slider("Icon size (48–96 dp)","size",48f,96f,prefs.getInt("size",56).toFloat())
        slider("Horizontal position · left to right","x",0f,100f,prefs.getFloat("x",.95f)*100)
        slider("Vertical position · top to bottom","y",0f,100f,prefs.getFloat("y",.9f)*100)
        redraw()
        dialog().setTitle("Screenshot icon layout").setMessage("Changes apply live and are saved. You can also drag the floating icon; dragging never takes a screenshot. Long-press without dragging turns it off.").setView(body)
            .setPositiveButton("Done",null).setNeutralButton("Reset"){_,_->prefs.edit().putInt("size",56).putFloat("x",.95f).putFloat("y",.90f).apply();configureShutter()}.show()
    }
    private fun reviewScreenshot(){
        if(appLock.locked||revoked||busy||isDestroyed||screenshotReview?.isShowing==true)return
        val file=ScreenshotInbox.pending(this)?:return
        val options=android.graphics.BitmapFactory.Options().apply{inSampleSize=4}
        val bitmap=android.graphics.BitmapFactory.decodeFile(file.path,options)
        val image=ImageView(this).apply{setImageBitmap(bitmap);adjustViewBounds=true;contentDescription="Your pending screenshot";maxHeight=dp(380)}
        val shown=dialog().setTitle("Save this screenshot?")
            .setMessage("Captured only from your shutter tap. Save encrypts it and uploads to your device's Screenshots folder. Discard removes this temporary capture.")
            .setView(image).setNegativeButton("Discard"){_,_->ScreenshotInbox.discard(this);status.text="Screenshot discarded."}
            .setPositiveButton("Save encrypted"){_,_->
                screenshotReview=null
                try{withRecovery{uploadScreenshot(file)}}catch(e:Exception){status.text=errorText(e)}
            }.create()
        screenshotReview=shown
        shown.setOnDismissListener{dialogs.remove(shown);screenshotReview=null;image.setImageDrawable(null);bitmap?.recycle()}
        shown.show()
    }
    private fun uploadScreenshot(file:java.io.File){
        if(!file.exists()){status.text="Pending screenshot expired or was discarded.";return}
        val c=connection();val k=recoveryKey()
        val name="Screenshot-"+java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(java.util.Date(file.lastModified()))+".png"
        task({
            try{
                val transport=BackupTransport(c.endpoint,c.device,c.token)
                val loaded=RemoteFolders.load(transport,k)
                val id=file.inputStream().use{input->ChunkedFile.upload(k,name,input,{path,blob->transport.putPart(path.substringBefore('/'),path.substringAfter('/'),blob)},{id,blob->transport.putPart(id,"manifest",blob)},{})}
                // Upload confirmed; preserve its ID even if folder publication conflicts.
                var organized=true
                try{
                    if("Screenshots" !in loaded.index.categories)loaded.index.add("Screenshots")
                    loaded.index.assign("file:$id","Screenshots")
                    RemoteFolders.save(transport,k,loaded.index,loaded.version)
                }catch(_:Exception){organized=false}
                ScreenshotInbox.discard(this)
                "file:$id" to organized
            }finally{k.fill(0)}
        },{(id,organized)->objectId.setText(id);status.text=if(organized)"Screenshot encrypted, verified and saved in Screenshots."else "Screenshot encrypted and verified; folder update failed. Find it in All files. Temporary capture removed."})
    }
    private fun updateCategories(change:(CategoryIndex)->Unit,after:()->Unit={}){
        val next=CategoryIndex.decode(categories.encode());change(next)
        val c=connection();val k=recoveryKey();val expected=catalogueVersion;val generation=onlineGeneration
        task({try{RemoteFolders.save(BackupTransport(c.endpoint,c.device,c.token),k,next,expected)}finally{k.fill(0)}},{version->
            if(generation==onlineGeneration){categories=next;catalogueVersion=version;after();renderOnlineLibrary();status.text="Encrypted folder changes saved and verified on server."}
        })
    }
    private fun createCategory(){
        val input=EditText(this).apply{hint="e.g. Documents";isSingleLine=true;isSaveEnabled=false;filters=arrayOf(android.text.InputFilter.LengthFilter(40))}
        dialog().setTitle("New encrypted folder").setMessage("The folder and file membership stay on your server, encrypted with your original recovery key. Windows cannot read the names.").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Create"){_,_->
            try{val name=input.text.toString().trim();updateCategories({it.add(name)}){selectedCategory=name}}catch(e:Exception){status.text="Choose a unique folder name (1–40 characters). Folder was not confirmed saved."}
        }.show()
    }
    private fun assignCategory(entry:OnlineEntry){
        val labels=listOf("Uncategorized")+categories.categories
        dialog().setTitle("Move to encrypted folder").setItems(labels.toTypedArray()){_,which->try{updateCategories({it.assign(entry.id,if(which==0)null else labels[which])})}catch(e:Exception){status.text="Folder assignment could not be saved."}}.show()
    }
    private fun createOnlineText(){
        val box=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(20),dp(8),dp(20),0)}
        val filename=EditText(this).apply{hint="Filename, e.g. notes.txt";isSingleLine=true;isSaveEnabled=false}
        val content=EditText(this).apply{hint="Write your text";minLines=5;maxLines=12;isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO;filters=arrayOf(android.text.InputFilter.LengthFilter(65536))}
        box.addView(filename);box.addView(content)
        dialog().setTitle("New encrypted text file").setMessage("Create uploads this text as a NEW encrypted backup. Existing files are never overwritten. Up to 64 KiB UTF-8.").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Create & upload"){_,_->
            try{
                val name=LocalTextRules.filename(filename.text.toString().trim());require(name.endsWith(".txt",true)||name.endsWith(".md",true)){"Use .txt or .md"}
                require(onlineEntries.none{it.name.equals(name,true)}){"Choose another filename"}
                val bytes=LocalTextRules.encode(content.text.toString());val k=try{recoveryKey()}catch(e:Exception){bytes.fill(0);throw e}
                val c=try{connection()}catch(e:Exception){bytes.fill(0);k.fill(0);throw e}
                val category=selectedCategory?.takeIf{it!="Uncategorized"};val generation=onlineGeneration
                task({try{
                    val transport=BackupTransport(c.endpoint,c.device,c.token)
                    "file:"+ChunkedFile.upload(k,name,java.io.ByteArrayInputStream(bytes),{path,blob->transport.putPart(path.substringBefore('/'),path.substringAfter('/'),blob)},{id,blob->transport.putPart(id,"manifest",blob)},{})
                }finally{bytes.fill(0);k.fill(0)}},{id->
                    if(generation==onlineGeneration){
                        if(category!=null){try{updateCategories({it.assign(id,category)})}catch(e:Exception){status.text="File uploaded, but encrypted folder assignment was not saved."}}
                        else {status.text="Encrypted text file uploaded and verified.";withRecovery{loadHistory()}}
                    }
                    objectId.setText(id)
                })
            }catch(e:Exception){status.text="Use a unique .txt/.md filename and text up to 64 KiB. ${errorText(e)}"}
        }.show()
    }
    private fun authenticatePreview(entry:OnlineEntry){
        if(recoveryStore.exists()){
            previewAuthentication={bytes->openPreview(entry,bytes)}
            unlockRecovery()
        }else{
            val input=EditText(this).apply{hint="Original recovery key";inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD;isSaveEnabled=false;importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO}
            dialog().setTitle("Unlock this file").setMessage("Enter your original recovery key for this file. It will not be reused from the explorer session.").setView(input)
                .setNegativeButton("Cancel",null).setPositiveButton("Open"){_,_->
                    try{val bytes=Vault.key(input.text.toString().trim());input.setText("");openPreview(entry,bytes)}catch(e:Exception){status.text="Invalid recovery key; file remains closed."}
                }.show()
        }
    }
    private fun openPreview(entry:OnlineEntry,k:ByteArray){
        val c=try{connection()}catch(e:Exception){k.fill(0);throw e};val generation=onlineGeneration
        task({
            val temp=java.io.File.createTempFile("private-preview-",".tmp",cacheDir)
            try{
                require(entry.size in 0..(2L*1024*1024*1024)){"Preview limited to 2 GiB; use Restore"}
                val transport=BackupTransport(c.endpoint,c.device,c.token)
                if(entry.id.startsWith("file:")){
                    val id=entry.id.removePrefix("file:");val m=ChunkedFile.manifest(k,id,transport.request("GET",id,filePart="manifest"));require(m.size==entry.size)
                    temp.outputStream().use{out->ChunkedFile.restore(k,m,{part->transport.request("GET",id,filePart=part)},out)}
                }else{
                    val opened=Vault.open(k,entry.id,request(c,"GET",entry.id));try{temp.writeBytes(opened.data)}finally{opened.data.fill(0)}
                }
                temp
            }catch(e:Exception){temp.delete();throw e}finally{k.fill(0)}
        },{temp->
            if(generation!=onlineGeneration){temp.delete();return@task}
            previewFile=temp
            try{
                lateinit var shown:android.app.Dialog
                shown=PrivatePreview.show(this,entry.name,temp){dialogs.remove(shown);previewFile=null}
                dialogs.add(shown)
            }catch(e:Exception){temp.delete();previewFile=null;status.text="Preview unavailable for this format/size. Use Restore; the backup is unchanged."}
        },{it.delete()})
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
            layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(10) }
            setPadding(dp(20),dp(14),dp(20),dp(14))
            controls.add(this)
            setOnClickListener {
                if (appLock.locked || busy || authenticating || pending != null || pendingFile!=null) status.text = "Finish the current action first"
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
        dialog().setTitle("Remember this server pairing?")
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
        dialog().setTitle("Forget local pairing?")
            .setMessage("Removes saved pairing and its on-device recovery-key copy. Keep your separate recovery key first. Server access is not revoked and encrypted backups are not deleted.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Forget") { _,_ ->
                task({ categoryStore.forget();recoveryStore.forget(); pairing.forget() }, {
                    endpoint.setText(ServerEndpoint.LOCAL); device.setText(""); token.setText(""); key.setText("")
                    flow.reset(); connectionSummary="Not paired"; showPage("connect")
                    status.text = "Local pairing forgotten. Revoke the old token on your server if necessary."
                })
            }.show()
    }
    private fun reviewPairingCode(text: String) {
        check(!pairing.exists() && !busy && pending == null)
        val scanned = PairingCode.parse(text)
        dialog().setTitle("Pair this device?")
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
            dialog().setTitle("Back up selected folder?")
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
                whenUnlocked({
                busy = false
                controls.forEach { it.isEnabled = true }
                progress.visibility=View.GONE; navigation.isEnabled=true
                refreshPairingControls()
                result.onSuccess(done).onFailure { status.text = errorText(it) }
                },{result.getOrNull()?.let(discard)})
            }
        }
    }
    private fun errorText(e: Throwable): String {
        if(e is BackupTransport.HttpFailure && e.rejectedPairing && pairing.exists())showRevoked()
        return when(e) {
        is SelectedFolderExplorer.ReadOnly -> "This folder provider is read-only. Choose a writable folder in the system picker."
        is SelectedFolderExplorer.Duplicate -> "A file with that name already exists. Choose a different name; nothing was overwritten."
        is SelectedFolderExplorer.WriteFailure -> if(e.partialMayRemain) "Write failed. A partial NEW document may remain in the selected folder; inspect it locally." else "Write failed. The newly created document was removed."
        is SecurityException -> "Folder access denied or revoked. Select the folder again and grant the access you want."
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
    }
    private fun displayName(uri: Uri): String {
        return contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
            if(it.moveToFirst()) it.getString(0) else null
        } ?: "backup-file"
    }
    private data class BackupResult(val ids: List<String>, val failed: Int,val failure:String?)
    private fun backup() {
        val uris = selected.toList()
        if(uris.isEmpty()) { status.text="Choose files first, then create the backup."; return }
        require(uris.size <= 20)
        val c = connection()
        val k = recoveryKey()
        task({
            val ids = mutableListOf<String>()
            var failed = 0
            var failure:String?=null
            try {
                for (uri in uris) {
                    val number=ids.size+failed+1
                    runOnUiThread { if(!isDestroyed&&!appLock.locked) status.text="Encrypting / uploading file $number of ${uris.size} · read-back verification required" }
                    if (Thread.currentThread().isInterrupted) throw InterruptedException()
                    var stage="reading selected file"
                    try {
                        val name = displayName(uri)
                        val transport=BackupTransport(c.endpoint,c.device,c.token)
                        var activeFile:String?=null
                        try {
                            val id=requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                                ChunkedFile.upload(k,name,input,{ path,blob ->
                                    stage="uploading/verifying encrypted chunk"
                                    val file=path.substringBefore('/');activeFile=file
                                    transport.putPart(file,path.substringAfter('/'),blob)
                                },{ file,manifest ->
                                    stage="committing/verifying encrypted file"
                                    activeFile=file
                                    transport.putPart(file,"manifest",manifest)
                                    val saved=transport.request("GET",file,filePart="manifest")
                                    try {require(saved.contentEquals(manifest))}finally{saved.fill(0)}
                                },{ bytes -> runOnUiThread { if(!isDestroyed&&!appLock.locked) status.text="File $number of ${uris.size} · ${bytes/1048576} MiB encrypted and sent" } })
                            }
                            ids.add("file:$id")
                        }catch(e:Exception) {
                            activeFile?.let { file -> runOnUiThread { whenUnlocked({objectId.setText("file:$file")}) } }
                            throw e
                        }
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt(); throw e
                    } catch (e: Exception) {
                        if(e is BackupTransport.HttpFailure && e.rejectedPairing)throw e
                        failed++
                        val detail=when(e){
                            is BackupTransport.HttpFailure -> when(e.code){
                                404->"HTTP 404: update the Windows server to the chunk-upload version. Connection testing alone does not check this API."
                                403->"HTTP 403: access denied by server or Cloudflare. Check security/WAF rules for authenticated PUT/GET requests."
                                507->"HTTP 507: configured storage quota is full (including unfinished uploads)."
                                else->"HTTP ${e.code}: ${errorText(e)}"
                            }
                            else->errorText(e)
                        }
                        failure="Failed while $stage. $detail"
                        // Diagnostics deliberately exclude paths, endpoint, names, credentials and exception messages.
                        android.util.Log.w("ZerotrustBackup","stage="+stage+" category="+e.javaClass.simpleName+(if(e is BackupTransport.HttpFailure) " http="+e.code else ""))
                    }
                }
                BackupResult(ids,failed,failure)
            } finally { k.fill(0) }
        }, { result ->
            result.ids.lastOrNull()?.let { objectId.setText(it) }
            status.text = "${result.ids.size} of ${uris.size} backups confirmed. ${result.failed} unconfirmed. " + (result.failure ?: "Encrypted upload and read-back verified.")
            if(result.ids.isNotEmpty()) lastBackup="${result.ids.size} files verified · this session"
        })
    }
    private fun listObjects() {
        val c = connection()
        task({ objectList(c) }, { ids ->
            status.text = ids.size.toString() + " encrypted objects"
            if(ids.isNotEmpty()) dialog().setTitle("Choose object")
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
        dialog().setTitle("Permanently delete encrypted object?")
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
        if(requestCode==credentialRequest && credentialTicket!=null){
            val ticket=credentialTicket!!;credentialTicket=null
            if(resultCode==RESULT_OK) android.os.Handler(mainLooper).post{unlockInterface(ticket)}
            else lockMessage.text="App authentication cancelled. Tap Unlock app to retry."
            return
        }
        whenUnlocked({handleActivityResult(requestCode,resultCode,data)},{
            if(requestCode==11){pending?.data?.fill(0);pending=null}
            if(requestCode==15){pendingFile?.delete();pendingFile=null}
        })
    }
    private fun handleActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        if(requestCode==15) {
            val temp=pendingFile ?: return;pendingFile=null
            val uri=data?.data
            if(resultCode!=RESULT_OK || uri==null) {temp.delete();status.text="Restore cancelled";return}
            task({try {requireNotNull(contentResolver.openOutputStream(uri,"w")).use{out->temp.inputStream().use{it.copyTo(out)}}}finally{temp.delete()}},{status.text="Verified large file restored to selected destination"})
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
        if(revoked){finishAndRemoveTask();return}
        if(appLock.locked){super.onBackPressed();return}
        if(busy || pending!=null || pendingFile!=null) { status.text="Wait for the current operation or finish the save picker."; return }
        when(currentPage) {
            "welcome","home" -> super.onBackPressed()
            "connect" -> showPage(if(pairing.exists()) "settings" else "welcome")
            "recovery" -> showPage("connect")
            "complete" -> showPage("recovery")
            "history" -> goTab(2)
            else -> goTab(1)
        }
    }
    override fun onDestroy() {
        if(::status.isInitialized)status.clearBanner()
        previewFile?.delete();previewFile=null;previewAuthentication=null
        pairingMonitor.removeCallbacksAndMessages(null)
        appLock.lock();authGeneration++;appAuthentication?.cancel()
        biometricCleanup?.invoke();biometricCleanup=null
        while(!deferred.isEmpty())deferred.removeFirst().second()
        dialogs.toList().forEach{it.dismiss()}
        authentication?.cancel();themeAnimation?.cancel()
        pending?.data?.fill(0); pending = null
        pendingFile?.delete();pendingFile=null
        selected = emptyList(); selectedFolder = null
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun onPause() {
        foreground=false
        pairingMonitor.removeCallbacks(monitor)
        if(::revokedScreen.isInitialized)revokedScreen.visibility=View.GONE
        // The credential-confirmation Activity is part of app auth, not an unlocked exception.
        if(credentialTicket==null)lockInterface() else {layout.visibility=View.INVISIBLE;lockScreen.visibility=View.VISIBLE;key.setText("")}
        themeAnimation?.end()
        super.onPause()
    }
    override fun onResume() {
        super.onResume();foreground=true;applyScreenPrivacy()
        pairingMonitor.removeCallbacks(monitor);pairingMonitor.post(monitor)
        // Explicit retry avoids prompt loops after cancel or returning from pickers.
        if(::lockScreen.isInitialized && appLock.locked){layout.visibility=View.INVISIBLE;lockScreen.visibility=View.VISIBLE}
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent)
        if(intent.getBooleanExtra("reviewScreenshot",false))whenUnlocked({reviewScreenshot()})
    }
}
