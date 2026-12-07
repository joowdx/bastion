package com.bastion.kiosk.provision

import java.io.ByteArrayOutputStream

/**
 * Reads a shell command's output without depending on the stream's close (006 contracts/adb-commands.md
 * "End marker").
 *
 * libadb 3.1.1 `AdbStream.read()` hangs when adbd closes a stream while output is still queued:
 * the close is only marked pending, and once the queue drains the next read waits for a
 * notification that never comes. The command therefore ends with a fixed `echo @@END`, and
 * [readUntilEnd] stops at that line without reading again. It was the "Quieting apps…: reading
 * apps" stall in v0.8.0: the appops batch's last output and the close arrived together.
 */
internal object ShellOutput {
    const val END = "@@END"

    /** [shell] has already passed `checkedShell`; the suffix is fixed. */
    fun command(shell: String): String = "$shell; echo $END"

    /**
     * Calls [read] until the [END] line arrives and returns the output before it. [read] fills
     * the buffer and returns the byte count, or -1 at end of stream; it is never called again
     * once [END] is seen. A stream that ends without [END] returns what arrived, so a batch's
     * missing markers fail its later commands.
     */
    fun readUntilEnd(read: (ByteArray) -> Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            endAt(out.toByteArray())?.let { return String(out.toByteArray(), 0, it, Charsets.UTF_8) }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private val mark = END.toByteArray(Charsets.US_ASCII)
    private const val LF = '\n'.code.toByte()
    private const val CR = '\r'.code.toByte()

    /** The output's length if [b] ends with a whole [END] line (`\n` or `\r\n`), else null. */
    private fun endAt(b: ByteArray): Int? {
        var end = b.size
        if (end == 0 || b[end - 1] != LF) return null
        end--
        if (end > 0 && b[end - 1] == CR) end--
        val start = end - mark.size
        if (start < 0 || mark.indices.any { b[start + it] != mark[it] }) return null
        return if (start == 0 || b[start - 1] == LF) start else null
    }
}
