package life.zerotrust.dev

object PageMotion {
    val tabs=listOf("home","backup","restore","settings")
    private val depth=mapOf("welcome" to 0,"connect" to 1,"recovery" to 2,"complete" to 3,"history" to 4,"help" to 4)
    fun direction(from:String,to:String):Int {
        if(from==to)return 0
        val a=tabs.indexOf(from);val b=tabs.indexOf(to)
        return if(a>=0&&b>=0) if(b>a)1 else -1 else if((depth[to]?:0)>(depth[from]?:0))1 else -1
    }
    fun swipe(page:String,dx:Float,dy:Float,threshold:Float):String? {
        val index=tabs.indexOf(page)
        if(index<0||kotlin.math.abs(dx)<threshold||kotlin.math.abs(dx)<kotlin.math.abs(dy)*1.8f)return null
        return tabs.getOrNull(index+if(dx<0)1 else -1)
    }
}
