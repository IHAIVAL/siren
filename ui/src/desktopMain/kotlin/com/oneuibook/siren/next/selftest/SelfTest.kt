package com.oneuibook.siren.next.selftest

/** What the player hands the phone's self test (next/…/selftest/SelfTest.kt): held, not used, on the PC. */
object SelfTest {
    const val running = false
    @Volatile var playerNow: (() -> String)? = null
    @Volatile var drive: Drive? = null
    @Suppress("UNUSED_PARAMETER")
    fun playerText(win: com.oneuibook.siren.next.layout.WindowSpec, lay: com.oneuibook.siren.next.layout.PlayerLayout, p: com.oneuibook.siren.next.state.Progress): String = "$win\n$lay\n$p"
}
