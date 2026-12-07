package com.bastion.kiosk.exit

/** Records what a real [ExitNotifier] would show, plus the call order. */
class FakeExitNotifier(var usable: Boolean = true) : ExitNotifier {
    val calls = mutableListOf<String>()
    var exitShown = false
    var warningAt: Long? = null

    override fun showExit() { calls += "showExit"; exitShown = true }
    override fun hideExit() { calls += "hideExit"; exitShown = false }
    override fun showWarning(startAt: Long) { calls += "showWarning"; warningAt = startAt }
    override fun hideWarning() { calls += "hideWarning"; warningAt = null }
    override fun usable() = usable
}
