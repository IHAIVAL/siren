package com.oneuibook.siren.next.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 2.0.1 (b69 screenshot, pink light plateau over a Canvas): the rainbow quality line is readable on a light plateau. */
@RunWith(RobolectricTestRunner::class)
class QualityContrastTest {
    private fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * ch(c shr 16 and 255) + 0.7152 * ch(c shr 8 and 255) + 0.0722 * ch(c and 255)
    }
    private fun over(fg: Int, bg: Int): Int {
        val a = (fg ushr 24) / 255f
        fun ch(s: Int) = (((fg shr s and 255) * a + (bg shr s and 255) * (1 - a)).toInt() and 255) shl s
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
    private fun contrast(fg: Int, bg: Int): Double {
        val a = lum(over(fg, bg)); val b = lum(bg)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    @Test fun rainbowReadableOnTheLightPlateau() {
        val ink = 0xD91C1C1E.toInt()   // the light plateau's letters, 85 %
        for (bg in intArrayOf(0xFFF6D9D7.toInt(), 0xFFE9E4F2.toInt(), 0xFFF2F2F2.toInt())) {
            val worst = QualityLook.rainbow(ink, 1f).minOf { contrast(it.value.shr(32).toInt(), bg) }
            assertTrue("bg ${Integer.toHexString(bg)}: worst hue contrast $worst", worst >= 3.0)
        }
    }
}
