package life.zerotrust.dev
fun main(){
 check(ShutterPosition.size(1)==48);check(ShutterPosition.size(200)==96)
 check(ShutterPosition.pixel(0f,100,50)==0);check(ShutterPosition.pixel(1f,100,50)==50)
 check(ShutterPosition.pixel(2f,100,50)==50);check(ShutterPosition.pixel(.5f,20,50)==0)
 check(ShutterPosition.fraction(Float.NaN)==1f)
 println("PASS: shutter size bounds, normalized position clamping and small-display bounds")
}
