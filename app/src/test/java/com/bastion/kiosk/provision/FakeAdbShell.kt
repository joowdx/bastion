package com.bastion.kiosk.provision

/** Scripted [AdbShell] for JVM tests. */
class FakeAdbShell : AdbShell {
    val outputs = mutableMapOf<AllowedCommand, String>()
    var pairError: Throwable? = null
    var connectError: Throwable? = null
    var runError: Throwable? = null
    val runErrors = mutableMapOf<AllowedCommand, Throwable>()
    val calls = mutableListOf<String>()
    var closed = false
        private set

    override suspend fun pair(port: Int, code: String) {
        check(!closed) { "closed" }
        calls += "pair:$port:$code"
        pairError?.let { throw it }
    }

    override suspend fun connect(port: Int) {
        check(!closed) { "closed" }
        calls += "connect:$port"
        connectError?.let { throw it }
    }

    override suspend fun run(command: AllowedCommand): String {
        check(!closed) { "closed" }
        calls += command.name
        runError?.let { throw it }
        runErrors[command]?.let { throw it }
        return outputs[command] ?: ""
    }

    override fun close() {
        closed = true
    }

    fun ran(command: AllowedCommand) = command.name in calls
}
