package life.zerotrust.dev

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageButton
import android.widget.Toast

/** Explicit shutter only. Never subscribes to window content or captures in an event callback. */
class ScreenshotService:AccessibilityService(),SharedPreferences.OnSharedPreferenceChangeListener {
    private val handler=Handler(Looper.getMainLooper())
    private var shutter:ImageButton?=null
    private var capturing=false
    private var connected=false
    private var params:WindowManager.LayoutParams?=null
    private val prefs by lazy{getSharedPreferences("screenshot-tool",MODE_PRIVATE)}
    private val manager by lazy{getSystemService(WindowManager::class.java)}
    override fun onServiceConnected(){
        connected=true;prefs.registerOnSharedPreferenceChangeListener(this);updateOverlay()
    }
    override fun onSharedPreferenceChanged(p:SharedPreferences?,key:String?){if(key in setOf("enabled","size","x","y"))handler.post{updateOverlay()}}
    private fun updateOverlay(){
        if(!connected||Build.VERSION.SDK_INT<30||!prefs.getBoolean("enabled",false)){removeOverlay();return}
        if(capturing)return
        val size=(ShutterPosition.size(prefs.getInt("size",56))*resources.displayMetrics.density).toInt()
        val bounds=manager.currentWindowMetrics.bounds
        val next=WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT).apply{
            gravity=Gravity.TOP or Gravity.LEFT
            x=ShutterPosition.pixel(prefs.getFloat("x",.95f),bounds.width(),size)
            y=ShutterPosition.pixel(prefs.getFloat("y",.90f),bounds.height(),size)
        }
        shutter?.let{params=next;runCatching{manager.updateViewLayout(it,next)};return}
        val button=ImageButton(this).apply{
            setImageResource(R.mipmap.ic_launcher);contentDescription="zerotrust: take screenshot and review"
            background=android.graphics.drawable.GradientDrawable().apply{shape=android.graphics.drawable.GradientDrawable.OVAL;setColor(0xffc6b8f4.toInt())}
            setPadding(6,6,6,6);elevation=10*resources.displayMetrics.density
            setOnClickListener{capture()}
            setOnLongClickListener{prefs.edit().putBoolean("enabled",false).apply();Toast.makeText(this@ScreenshotService,"Screenshot tool turned off",Toast.LENGTH_SHORT).show();true}
        }
        var startX=0f;var startY=0f;var originX=0;var originY=0;var dragging=false
        val slop=android.view.ViewConfiguration.get(this).scaledTouchSlop
        button.setOnTouchListener{view,event->
            when(event.actionMasked){
                android.view.MotionEvent.ACTION_DOWN->{startX=event.rawX;startY=event.rawY;originX=params?.x?:next.x;originY=params?.y?:next.y;dragging=false;false}
                android.view.MotionEvent.ACTION_MOVE->{
                    if(event.pointerCount!=1)return@setOnTouchListener false
                    val dx=event.rawX-startX;val dy=event.rawY-startY
                    if(kotlin.math.abs(dx)>slop||kotlin.math.abs(dy)>slop)dragging=true
                    if(dragging){
                        view.cancelLongPress();view.isPressed=false
                        val current=params?:next;val limits=manager.currentWindowMetrics.bounds
                        current.x=(originX+dx.toInt()).coerceIn(0,(limits.width()-current.width).coerceAtLeast(0))
                        current.y=(originY+dy.toInt()).coerceIn(0,(limits.height()-current.height).coerceAtLeast(0))
                        runCatching{manager.updateViewLayout(view,current)};true
                    }else false
                }
                android.view.MotionEvent.ACTION_UP,android.view.MotionEvent.ACTION_CANCEL->{
                    if(dragging){
                        val current=params?:next;val limits=manager.currentWindowMetrics.bounds
                        prefs.edit().putFloat("x",current.x.toFloat()/(limits.width()-current.width).coerceAtLeast(1)).putFloat("y",current.y.toFloat()/(limits.height()-current.height).coerceAtLeast(1)).apply()
                        dragging=false;true
                    }else false
                }
                else->false
            }
        }
        try{manager.addView(button,next);shutter=button;params=next}catch(_:Exception){Toast.makeText(this,"Unable to display screenshot tool",Toast.LENGTH_LONG).show()}
    }
    private fun removeOverlay(){shutter?.let{runCatching{manager.removeView(it)}};shutter=null;params=null}
    override fun onConfigurationChanged(newConfig:android.content.res.Configuration){super.onConfigurationChanged(newConfig);updateOverlay()}
    private fun capture(){
        if(Build.VERSION.SDK_INT<30||capturing)return
        if(ScreenshotInbox.pending(this)!=null){review();return}
        capturing=true;removeOverlay()
        handler.postDelayed({
            if(!connected||!prefs.getBoolean("enabled",false)){capturing=false;updateOverlay();return@postDelayed}
            takeScreenshot(Display.DEFAULT_DISPLAY,mainExecutor,object:TakeScreenshotCallback{
                override fun onSuccess(result:ScreenshotResult){
                    val buffer=result.hardwareBuffer
                    var software:Bitmap?=null;var hardware:Bitmap?=null
                    try{
                        if(!connected||!prefs.getBoolean("enabled",false))return
                        require(buffer.width.toLong()*buffer.height<=24000000){"Screenshot too large"}
                        hardware=Bitmap.wrapHardwareBuffer(buffer,result.colorSpace)
                        software=requireNotNull(hardware).copy(Bitmap.Config.ARGB_8888,false)
                        val file=ScreenshotInbox.file(this@ScreenshotService)
                        try{file.outputStream().use{out->check(software!!.compress(Bitmap.CompressFormat.PNG,100,out))}}
                        catch(e:Exception){file.delete();throw e}
                        review()
                    }catch(_:Exception){Toast.makeText(this@ScreenshotService,"Screenshot could not be saved for review",Toast.LENGTH_LONG).show()}
                    finally{software?.recycle();hardware?.recycle();buffer.close();capturing=false;updateOverlay()}
                }
                override fun onFailure(code:Int){
                    capturing=false;updateOverlay()
                    Toast.makeText(this@ScreenshotService,if(code==ERROR_TAKE_SCREENSHOT_SECURE_WINDOW)"This app protects its screen. Capture was refused." else "Android refused capture. Retry from an allowed screen.",Toast.LENGTH_LONG).show()
                }
            })
        },180)
    }
    private fun review(){
        try{startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("reviewScreenshot",true))}
        catch(_:Exception){Toast.makeText(this,"Open zerotrust to review your screenshot",Toast.LENGTH_LONG).show()}
    }
    override fun onAccessibilityEvent(event:AccessibilityEvent?){} // No automatic observation or capture.
    override fun onInterrupt(){prefs.edit().putBoolean("enabled",false).apply();removeOverlay()}
    override fun onDestroy(){connected=false;handler.removeCallbacksAndMessages(null);prefs.unregisterOnSharedPreferenceChangeListener(this);removeOverlay();super.onDestroy()}
}
