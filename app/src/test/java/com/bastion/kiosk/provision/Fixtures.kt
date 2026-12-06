package com.bastion.kiosk.provision

/** Synthetic device outputs under src/test/resources/provision (no real account names). */
object Fixtures {
    fun read(name: String): String =
        requireNotNull(Fixtures::class.java.getResource("/provision/$name")) { "missing fixture $name" }.readText()

    /** Made-up names that appear in fixtures and must never leak into results. */
    val names = listOf("pat.example@gmail.com", "work.pat@gmail.com", "+15550100", "pat.example@samsung.test", "Samsung Cloud")
}
