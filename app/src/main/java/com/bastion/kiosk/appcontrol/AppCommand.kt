package com.bastion.kiosk.appcontrol

import com.bastion.kiosk.provision.ShellCommand
import java.io.IOException

/**
 * A package name checked before it can be put into any command (contracts/adb-commands.md).
 * Shell metacharacters, spaces, quotes and `..` can't pass the pattern.
 */
@JvmInline
value class PackageName(val value: String) {
    init {
        require(value.length <= MAX_LENGTH && PATTERN.matches(value)) { "Not a package name" }
    }

    override fun toString() = value

    companion object {
        const val MAX_LENGTH = 255
        private val PATTERN = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")

        /** The name, or null when it isn't a valid package name. */
        fun orNull(value: String): PackageName? = runCatching { PackageName(value) }.getOrNull()
    }
}

/** The only `RUN_ANY_IN_BACKGROUND` modes Bastion reads or writes (research R5). */
enum class AppOpMode(val shell: String) { IGNORE("ignore"), ALLOW("allow"), DEFAULT("default") }

/** Per-app commands (contracts/adb-commands.md "Per-app commands"). Nothing else renders them. */
sealed class AppCommand : ShellCommand {
    abstract val pkg: PackageName

    data class GetBackgroundMode(override val pkg: PackageName) : AppCommand() {
        override val shell get() = "cmd appops get $pkg $OP"
    }

    data class SetBackgroundMode(override val pkg: PackageName, val mode: AppOpMode) : AppCommand() {
        override val shell get() = "cmd appops set $pkg $OP ${mode.shell}"
    }

    data class ForceStop(override val pkg: PackageName) : AppCommand() {
        override val shell get() = "am force-stop $pkg"
    }

    private companion object {
        const val OP = "RUN_ANY_IN_BACKGROUND"
    }
}

/** The output had no `@@B<n>` marker for this command; it is retried on the next run (FR-017). */
class MissingMarker(index: Int) : IOException("No output marker for command $index")

/**
 * 1–25 [AppCommand]s sent as one shell stream (research R6). Each command is followed by its own
 * `echo @@B<n>` marker so the output splits per command.
 */
class AppBatch(val commands: List<AppCommand>) {
    init {
        require(commands.size in 1..MAX) { "A batch holds 1 to $MAX commands" }
    }

    fun render(): String = commands.mapIndexed { i, c -> "${c.shell}; echo $MARKER${i + 1}" }.joinToString("; ")

    /**
     * One result per command: the text before its marker. Markers count only as whole lines and
     * in order, so a missing one fails that command and every later one.
     */
    fun split(output: String): List<Result<String>> {
        val results = ArrayList<Result<String>>(commands.size)
        val current = StringBuilder()
        for (line in output.lineSequence()) {
            val clean = line.removeSuffix("\r")
            if (results.size < commands.size && clean.trim() == "$MARKER${results.size + 1}") {
                results += Result.success(current.toString().removeSuffix("\n"))
                current.setLength(0)
            } else {
                current.append(clean).append('\n')
            }
        }
        while (results.size < commands.size) results += Result.failure(MissingMarker(results.size + 1))
        return results
    }

    companion object {
        const val MAX = 25
        private const val MARKER = "@@B"

        /** [commands] in batches of at most [MAX]; empty for no commands. */
        fun chunked(commands: List<AppCommand>): List<AppBatch> = commands.chunked(MAX).map(::AppBatch)
    }
}
