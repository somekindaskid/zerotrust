package life.zerotrust.dev

/** App access never implies permission to decrypt a recovery key. */
class AppLockState {
    var locked=true; private set
    var generation=0L; private set
    fun lock() { locked=true; generation++ }
    fun unlock(ticket:Long):Boolean {
        if(ticket!=generation) return false
        locked=false; return true
    }
}
