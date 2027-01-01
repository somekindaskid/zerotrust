package life.zerotrust.dev
fun main(){
 check(PageMotion.direction("home","settings")==1)
 check(PageMotion.direction("settings","home")==-1)
 check(PageMotion.direction("home","home")==0)
 check(PageMotion.direction("connect","recovery")==1)
 check(PageMotion.direction("recovery","connect")==-1)
 check(PageMotion.swipe("home",-100f,4f,64f)=="backup")
 check(PageMotion.swipe("backup",100f,4f,64f)=="home")
 check(PageMotion.swipe("home",100f,4f,64f)==null)
 check(PageMotion.swipe("settings",-100f,4f,64f)==null)
 check(PageMotion.swipe("home",-30f,4f,64f)==null)
 check(PageMotion.swipe("home",-100f,90f,64f)==null)
 check(PageMotion.swipe("history",-100f,4f,64f)==null)
 println("PASS: directional tabs/setup, swipe bounds, diagonal/short rejection and subpage exclusion")
}
