package com.bastion.kiosk.appcontrol

/** Pure parsers for [AppCommand] and `ps` output (contracts/adb-commands.md, research R5). */
object Parsers {
    private val packageLine = Regex("""^\s*RUN_ANY_IN_BACKGROUND:\s*([a-z]+)""")
    private val uidLine = Regex("""^\s*Uid mode:\s*RUN_ANY_IN_BACKGROUND:\s*([a-z]+)""")

    /**
     * The package's `RUN_ANY_IN_BACKGROUND` mode, or null when the output is an error or an
     * unknown mode (a per-app failure). `No operations.` means default. A uid-level `ignore`
     * counts as already restricted, so the app is never recorded or released.
     */
    fun backgroundMode(output: String): AppOpMode? {
        var pkgMode: String? = null
        var uidMode: String? = null
        var noOps = false
        for (line in output.lineSequence()) {
            val uid = uidLine.find(line)
            if (uid != null) { uidMode = uid.groupValues[1]; continue }
            val pkg = packageLine.find(line)
            if (pkg != null) { pkgMode = pkg.groupValues[1]; continue }
            if (line.trim() == "No operations.") noOps = true
        }
        if (uidMode == "ignore") return AppOpMode.IGNORE
        return when {
            pkgMode != null -> when (pkgMode) {
                "ignore" -> AppOpMode.IGNORE
                "allow" -> AppOpMode.ALLOW
                "default" -> AppOpMode.DEFAULT
                else -> null
            }
            noOps -> AppOpMode.DEFAULT
            else -> null
        }
    }

    /** `cmd appops set` and `am force-stop` print nothing on success. */
    fun setSucceeded(output: String): Boolean = output.isBlank()

    /**
     * Packages with a running process in `ps -A -o NAME` output: each name loses its `:suffix`,
     * and only names in [installed] count (kernel threads, daemons and the header drop out).
     */
    fun runningPackages(output: String, installed: Set<String>): Set<String> =
        output.lineSequence()
            .map { it.trim().substringBefore(':') }
            .filter { it in installed }
            .toSet()
}
