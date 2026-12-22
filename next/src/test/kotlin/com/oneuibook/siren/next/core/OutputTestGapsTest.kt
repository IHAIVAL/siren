package com.oneuibook.siren.next.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OutputTestGapsTest {
    @Test fun startAndLongStandstillsAreCountedAndTheOutputsOwnStepsAreNot() {
        val g = OutputTest.Gaps(1000)
        assertEquals("no sound yet, gaps none", g.line())
        g.at(0, 1040, { "speaker" })
        g.at(500, 1080, { "speaker" })
        g.at(500, 1110, { "speaker" })
        g.at(2000, 1120, { "speaker" })
        g.at(2000, 1500, { "speaker" })
        g.at(2400, 1520, { "bluetooth" })
        assertEquals("start 80 ms, gaps 400 ms (bluetooth)", g.line())
    }
}
