package life.zerotrust.dev

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView

/** Intercept only clear horizontal navigation gestures, never editors or horizontal controls. */
class SwipePageHost(context:Context):FrameLayout(context){
    var allowed:()->Boolean={false}
    var navigate:(Float,Float)->Unit={_,_->}
    private var x=0f;private var y=0f;private var eligible=false;private var intercepted=false
    private val distance=64*resources.displayMetrics.density
    private fun excluded(view:View,px:Float,py:Float):Boolean {
        if(view.visibility!=View.VISIBLE)return false
        if(view is EditText||view is HorizontalScrollView||view is android.widget.SeekBar)return true
        if(view is ViewGroup)for(i in view.childCount-1 downTo 0){val child=view.getChildAt(i);val cx=px+view.scrollX-child.left;val cy=py+view.scrollY-child.top;if(cx>=0&&cy>=0&&cx<child.width&&cy<child.height&&excluded(child,cx,cy))return true}
        return false
    }
    override fun onInterceptTouchEvent(event:MotionEvent):Boolean {
        when(event.actionMasked){
            MotionEvent.ACTION_DOWN->{x=event.x;y=event.y;intercepted=false;eligible=allowed()&&!excluded(this,event.x,event.y)}
            MotionEvent.ACTION_MOVE->if(eligible&&event.pointerCount==1&&allowed()&&kotlin.math.abs(event.x-x)>distance&&kotlin.math.abs(event.x-x)>kotlin.math.abs(event.y-y)*1.8f){intercepted=true;return true}
            MotionEvent.ACTION_POINTER_DOWN,MotionEvent.ACTION_CANCEL->eligible=false
        }
        return false
    }
    override fun onTouchEvent(event:MotionEvent):Boolean {
        if(!intercepted)return super.onTouchEvent(event)
        if(event.actionMasked==MotionEvent.ACTION_UP){if(allowed())navigate(event.x-x,event.y-y);intercepted=false}
        return true
    }
}
