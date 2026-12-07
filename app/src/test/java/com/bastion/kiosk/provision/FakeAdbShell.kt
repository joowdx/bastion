package com.bastion.kiosk.provision

import com.bastion.kiosk.appcontrol.AppBatch
import com.bastion.kiosk.appcontrol.AppCommand

/** Scripted [AdbShell] for JVM tests. Outputs and errors are keyed by [ShellCommand]. */
class FakeAdbShell : AdbShell {
    val outputs = mutableMapOf<ShellCommand, String>()
    var pairError: Throwable? = null
    var connectError: Throwable? = null
    var runError: Throwable? = null
    val runErrors = mutableMapOf<ShellCommand, Throwable>()
    /** Raw output for a whole batch; when null, each command's output is joined with its marker. */
    var batchOutput: ((AppBatch) -> String)? = null
    /** Thrown by the n-th (0-based) batch, to simulate a dropped stream. */
    val batchErrors = mutableMapOf<Int, Throwable>()
    /** Called before each run or batch, e.g. to advance a fake clock. */
    var onCommand: suspend (ShellCommand) -> Unit = {}
    val batches = mutableListOf<AppBatch>()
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

    override suspend fun run(command: ShellCommand): String {
        check(!closed) { "closed" }
        command.checkedShell()
        calls += name(command)
        onCommand(command)
        runError?.let { throw it }
        runErrors[command]?.let { throw it }
        return outputs[command] ?: ""
    }

    override suspend fun runBatch(batch: AppBatch): List<Result<String>> {
        check(!closed) { "closed" }
        batch.commands.forEach { it.checkedShell() }
        val index = batches.size
        batches += batch
        batch.commands.forEach { calls += name(it); onCommand(it) }
        runError?.let { throw it }
        batchErrors[index]?.let { throw it }
        batchOutput?.let { return batch.split(it(batch)) }
        return batch.commands.map { c ->
            runErrors[c]?.let { Result.failure(it) } ?: Result.success(outputs[c] ?: "")
        }
    }

    override fun close() {
        closed = true
    }

    fun ran(command: AllowedCommand) = command.name in calls

    private fun name(c: ShellCommand) = if (c is AllowedCommand) c.name else (c as AppCommand).shell
}
