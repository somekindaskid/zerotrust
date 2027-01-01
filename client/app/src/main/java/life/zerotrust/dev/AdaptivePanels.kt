package life.zerotrust.dev

import android.content.Context
import android.view.View
import android.view.ViewGroup
import kotlin.math.max

/** Window-width based layout, independent of device type and orientation. */
object WindowLayout {
    fun columns(widthDp: Int): Int = if(widthDp >= 720) 2 else 1
    fun mode(widthDp: Int): String = when {
        widthDp >= 1200 -> "Desktop"
        widthDp >= 720 -> "Tablet"
        else -> "Compact"
    }
}

/** Keeps the original child views alive when a window changes size. */
class AdaptivePanels(context: Context) : ViewGroup(context) {
    private fun dp(n: Int) = (n * resources.displayMetrics.density + .5f).toInt()
    private var columnCount = 1
    private var gap = 0
    private var contentWidth = 0
    private var rowHeights = IntArray(0)
    private var leftWidth = 0
    private var rightWidth = 0

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val available = (width - paddingLeft - paddingRight).coerceAtLeast(0)
        val density = resources.displayMetrics.density
        columnCount = WindowLayout.columns((available / density).toInt())
        contentWidth = minOf(available,dp(1280))
        gap = dp(14)
        val usable = (contentWidth - gap * (columnCount-1)).coerceAtLeast(0)
        leftWidth = if(columnCount==2) usable/2 else usable
        rightWidth = if(columnCount==2) usable-leftWidth else leftWidth
        rowHeights = IntArray((childCount+columnCount-1)/columnCount)
        for(i in 0 until childCount) {
            val child = getChildAt(i)
            if(child.visibility == View.GONE) continue
            val cellWidth = if(i%columnCount==0) leftWidth else rightWidth
            child.measure(MeasureSpec.makeMeasureSpec(cellWidth,MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED))
            val row = i/columnCount
            rowHeights[row] = max(rowHeights[row],child.measuredHeight)
        }
        val height = paddingTop+paddingBottom+rowHeights.sum()+gap*(rowHeights.size-1).coerceAtLeast(0)
        setMeasuredDimension(resolveSize(width,widthMeasureSpec),resolveSize(height,heightMeasureSpec))
    }

    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        val start = paddingLeft + ((width-paddingLeft-paddingRight-contentWidth)/2).coerceAtLeast(0)
        val rtl = layoutDirection == View.LAYOUT_DIRECTION_RTL
        var top = paddingTop
        for(i in 0 until childCount) {
            val child = getChildAt(i)
            val col = i%columnCount
            val cellWidth = if(col==0) leftWidth else rightWidth
            val offset = if(col==0) 0 else leftWidth+gap
            val x = if(rtl) start+contentWidth-offset-cellWidth else start+offset
            if(child.visibility != View.GONE) child.layout(x,top,x+cellWidth,top+child.measuredHeight)
            if(col==columnCount-1) top += rowHeights[i/columnCount]+gap
        }
    }
    override fun generateDefaultLayoutParams() = LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT)
}
