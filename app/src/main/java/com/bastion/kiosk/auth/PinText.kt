package com.bastion.kiosk.auth

/** What the PIN screen and the PIN dialogs say about wrong entries. Pure. */
object PinText {
    fun wrong(triesLeft: Int): String =
        "Wrong PIN. " + if (triesLeft == 1) "1 try left." else "$triesLeft tries left."

    /** "Try again in 45 s", "3 min" or "3 min 20 s"; the last part second still counts as one. */
    fun wait(untilMillis: Long, nowMillis: Long): String {
        val left = ((untilMillis - nowMillis + 999) / 1000).coerceAtLeast(1)
        val min = left / 60
        val sec = left % 60
        return "Try again in " + listOfNotNull(
            "$min min".takeIf { min > 0 },
            "$sec s".takeIf { sec > 0 },
        ).joinToString(" ")
    }
}
