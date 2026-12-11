package com.oneuibook.siren.next.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2.5.1 design C (user's spec 12-11): the tab pill, the music bar and home's cards share one frosted material,
 * [frosted], the bottom bar's glass as it was (22dp blur, saturation x1.5, the bars' tint, the light theme's hairline),
 * and none of them sets a blur, saturation, tint or rim of its own. Read from the sources, as the material is drawn.
 */
class DesignCGlassTest {
    private val main = File("src/main/kotlin/com/oneuibook/siren/next")
    private fun src(path: String) = File(main, path).readText()

    @Test fun theSharedMaterialIsTheBarsGlassAtTheLeastBlur() {
        val glass = src("look/Glass.kt")
        assertTrue(glass.contains("const val MIN_BLUR = 22f"))
        assertTrue(glass.contains("const val SATURATION = 1.5f"))
        assertTrue(glass.contains("): Modifier = glass(back, shape, Glass.barTint(dark), dark, Glass.MIN_BLUR, alpha, moving, wash, shadow = shadow)"))
    }

    @Test fun barsAndHomeCardsUseItAndNothingOfTheirOwn() {
        val uses = mapOf("ui/BottomBar.kt" to 2, "browse/Home.kt" to 1, "browse/Parts.kt" to 1)
        for ((path, n) in uses) {
            val s = src(path)
            assertEquals(path, n, Regex("""\.frosted\(""").findAll(s).count())
            assertFalse("$path draws a glass of its own", s.contains(".glass("))
            assertFalse("$path sets a blur of its own", Regex("""blurDp\s*=|BLUR_DP""").containsMatchIn(s))
        }
        val bar = src("ui/BottomBar.kt")
        assertFalse("the music bar's own rim", bar.contains("MINI_RIM"))
        assertFalse("the cover band over the music bar", bar.contains("MINI_WASH_A"))
    }

    @Test fun homeCardsAreGlassOnlyOnHome() {
        val host = src("browse/BrowseHost.kt")
        assertTrue(host.contains("LocalCardGlass provides (tab == Tab.HOME && route == null)"))
        val uses = main.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filter { Regex("""LocalCardGlass provides""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        assertEquals(listOf("BrowseHost.kt"), uses)
    }
}
