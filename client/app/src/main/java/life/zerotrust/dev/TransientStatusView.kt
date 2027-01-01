package life.zerotrust.dev

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.appcompat.widget.AppCompatTextView
import android.animation.ValueAnimator

/** Local top banner; latest message wins, no queued stale messages after authentication. */
class TransientStatusView(context:Context):AppCompatTextView(context){
    var allowed:()->Boolean={false}
    var motion:()->Boolean={true}
    private val timer=Handler(Looper.getMainLooper())
    private val dismiss=Runnable{clearBanner()}
    private var clearing=false
    init{
        visibility=View.GONE
        accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        addTextChangedListener(object:TextWatcher{
            override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
            override fun afterTextChanged(s:Editable?){}
            override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){
                if(clearing)return
                timer.removeCallbacks(dismiss)
                if(s.isNullOrBlank()||!allowed()){clearBanner();return}
                animate().cancel();alpha=1f;translationY=0f;visibility=View.VISIBLE
                if(motion()&&ValueAnimator.areAnimatorsEnabled()){
                    alpha=0f;translationY=-8*resources.displayMetrics.density
                    animate().alpha(1f).translationY(0f).setDuration(150).start()
                }
                timer.postDelayed(dismiss,3000)
            }
        })
    }
    fun clearBanner(){
        timer.removeCallbacks(dismiss);animate().cancel();visibility=View.GONE;alpha=1f;translationY=0f
        clearing=true;text="";clearing=false
    }
    override fun onDetachedFromWindow(){clearBanner();super.onDetachedFromWindow()}
}
