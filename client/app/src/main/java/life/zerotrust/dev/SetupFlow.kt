package life.zerotrust.dev

/** Navigation gates are separate from transport success; restoring preferences is not a connection test. */
class SetupFlow {
    var connected = false
    var recoveryReady = false
    fun canFinish() = connected && recoveryReady
    fun reset() { connected = false; recoveryReady = false }
}
