package life.zerotrust.dev
fun main(){
    check(RecoveryEntry.route(true,true,true)==RecoveryEntry.Route.READY)
    check(RecoveryEntry.route(false,true,true)==RecoveryEntry.Route.UNLOCK_DIALOG)
    check(RecoveryEntry.route(false,true,false)==RecoveryEntry.Route.SETUP)
    check(RecoveryEntry.route(false,false,true)==RecoveryEntry.Route.SETUP)
    check(RecoveryEntry.route(true,false,false)==RecoveryEntry.Route.READY)
    println("PASS: saved locked key uses unlock dialog; new/missing key uses setup; in-memory key proceeds")
}
