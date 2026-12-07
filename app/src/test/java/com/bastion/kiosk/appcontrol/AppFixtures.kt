package com.bastion.kiosk.appcontrol

/** Synthetic device outputs under src/test/resources/appcontrol. */
object AppFixtures {
    fun read(name: String): String =
        requireNotNull(AppFixtures::class.java.getResource("/appcontrol/$name")) { "missing fixture $name" }.readText()
}
