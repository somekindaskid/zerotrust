package life.zerotrust.dev

fun main() {
    val flow=SetupFlow()
    check(!flow.canFinish())
    flow.connected=true
    check(!flow.canFinish())
    flow.recoveryReady=true
    check(flow.canFinish())
    flow.connected=false
    check(!flow.canFinish())
    flow.reset()
    check(!flow.connected && !flow.recoveryReady)
    println("PASS: setup requires current-session connection and recovery readiness")
}
