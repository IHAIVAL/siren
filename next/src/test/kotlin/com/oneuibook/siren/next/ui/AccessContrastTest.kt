package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.oneuibook.siren.next.browse.Look
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * How far the letters stand from what they lie on (the user's spec of 2027-01-02, 33.1), written to build/outputs/access: 4.5 is
 * what small letters want. Those under it are listed for the user to pick; here they only may not get fainter than they are.
 */
@RunWith(RobolectricTestRunner::class)
class AccessContrastTest {
    private fun contrast(fg: Color, bg: Color): Double {
        val a = fg.compositeOver(bg).luminance(); val b = bg.luminance()
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    @Test fun lettersAreReadable() {
        val out = ArrayList<String>()
        fun say(what: String, fg: Color, bgs: List<Color>, least: Double) {
            val worst = bgs.minOf { contrast(fg, it) }
            out += what + "\t" + "%.2f".format(worst)
            assertTrue("$what: $worst", worst >= least)
        }
        for (dark in listOf(false, true)) {
            val l = Look(dark); val on = listOf(l.bg, l.card); val n = if (dark) "dark" else "light"
            say("$n, text", l.text, on, 15.0)
            say("$n, grey description", l.text2, on, if (dark) 6.0 else 3.9)
            say("$n, faint (a field's hint, what cannot be pressed)", l.text3, on, if (dark) 3.2 else 1.7)
        }
        // (the plateau's grounds as QualityContrastTest's, and the dark one's brightest; its letters' strengths as Plateau.kt gives them)
        val light = listOf(0xFFF6D9D7, 0xFFE9E4F2, 0xFFF2F2F2).map { Color(it) }; val dark = listOf(Color(0xFF3C3C40), Color(0xFF1C1C1E))
        for ((n, ink, on) in listOf(Triple("light plateau", Color(0xFF1C1C1E), light), Triple("dark plateau", Color.White, dark))) {
            say("$n, title", ink, on, 10.0)
            say("$n, artist 70 %", ink.copy(alpha = 0.7f), on, 4.5)
            say("$n, quality 85 %", ink.copy(alpha = 0.85f), on, 4.5)
            say("$n, times 60 %", ink.copy(alpha = 0.6f), on, 4.0)
            say("$n, shuffle and repeat when off 38 %", ink.copy(alpha = 0.38f), on, 2.2)
        }
        File("build/outputs/access").apply { mkdirs() }.resolve("contrast.tsv").writeText(out.joinToString("\n"))
    }
}
