package life.zerotrust.dev

object ShutterPosition {
    fun size(dp:Int)=dp.coerceIn(48,96)
    fun fraction(value:Float)=if(value.isFinite())value.coerceIn(0f,1f)else 1f
    fun pixel(fraction:Float,extent:Int,size:Int)=(fraction(fraction)*(extent-size).coerceAtLeast(0)).toInt()
}
