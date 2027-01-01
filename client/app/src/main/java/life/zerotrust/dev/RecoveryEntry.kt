package life.zerotrust.dev

object RecoveryEntry {
    enum class Route { READY, UNLOCK_DIALOG, SETUP }
    fun route(validInMemory:Boolean,savedCopy:Boolean,setupComplete:Boolean)=when {
        validInMemory->Route.READY
        savedCopy&&setupComplete->Route.UNLOCK_DIALOG
        else->Route.SETUP
    }
}
