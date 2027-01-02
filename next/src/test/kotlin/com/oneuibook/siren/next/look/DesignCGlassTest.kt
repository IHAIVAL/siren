package com.oneuibook.siren.next.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2.5.1 design C (user's spec 12-11): the tab pill, the music bar and home's cards share one frosted material,
 * [frosted], the bottom bar's glass as it was (22dp blur, saturation x1.5, the bars' tint, the light theme's hairline),
 * and none of them sets a blur, saturation, tint or rim of its own. Read from the sources, as the material is drawn.
 */
class DesignCGlassTest {
    private fun src(path: String) = com.oneuibook.siren.next.Sources.file(path).readText()

    @Test fun theSharedMaterialIsTheBarsGlassAtTheLeastBlur() {
        val glass = src("look/Glass.kt")
        assertTrue(glass.contains("const val MIN_BLUR = 22f"))
        assertTrue(glass.contains("const val SATURATION = 1.5f"))
        assertTrue(glass.contains("): Modifier = glass(back, shape, Glass.barTint(dark), dark, Glass.MIN_BLUR, alpha, moving, wash, shadow = shadow, part = part)"))
    }

    @Test fun barsAndHomeCardsUseItAndNothingOfTheirOwn() {
        // (2.8.0, on purpose: home's recently played tiles leave the shared material for a lighter neutral plate of their
        // own, user 12-12 "최근 재생 너무 눈에 안띈다 / 유리판은 좋은데 거기도 커버빛은 별로야"; that one glass, and only it, is
        // allowed in Home.kt, at the shared least blur)
        // (the bottom bar's: the music bar and the pill; the search field's own pill beside the standing bar and by the tablet's
        // rail. The tablet's library column and the row along its foot stand on the ground, in the glass's colours, CardsGround; the one glass there is the
        // foldable's column while it is open over a page, ColumnFold.floats)
        val uses = mapOf("ui/BottomBar.kt" to 2, "ui/SearchPen.kt" to 1, "ui/LibrarySide.kt" to 1, "ui/PlayBar.kt" to 0, "browse/Home.kt" to 0, "browse/Parts.kt" to 1)
        for ((path, n) in uses) {
            val s = src(path)
            assertEquals(path, n, Regex("""\.frosted\(""").findAll(s).count())
            val own = Regex("""\.glass\(""").findAll(s).count()
            if (path == "browse/Home.kt") {
                assertEquals("home's one glass: the recent tiles' plate", 1, own)
                assertTrue(s.contains(".glass(back, shape, RecentTiles.plate(look.dark), look.dark, com.oneuibook.siren.next.look.Glass.MIN_BLUR,"))
            } else assertFalse("$path draws a glass of its own", own > 0)
            assertFalse("$path sets a blur of its own", Regex("""blurDp\s*=|BLUR_DP""").containsMatchIn(s))
        }
        val bar = src("ui/BottomBar.kt")
        assertFalse("the music bar's own rim", bar.contains("MINI_RIM"))
        assertFalse("the cover band over the music bar", bar.contains("MINI_WASH_A"))
    }

    @Test fun homeCardsAreGlassOnlyOnHome() {
        val host = src("browse/BrowseHost.kt")
        assertTrue(host.contains("LocalCardGlass provides (tab == Tab.HOME && route == null)"))
        val uses = com.oneuibook.siren.next.Sources.all()
            .filter { Regex("""LocalCardGlass provides""").containsMatchIn(it.readText()) }.map { it.name }.toList()
        // (and the small home at the left of its settings, which is home itself: once, in [HomePreview])
        assertEquals(listOf("BrowseHost.kt", "HomeRows.kt"), uses.sorted())
        val board = com.oneuibook.siren.next.Sources.all().single { it.name == "HomeRows.kt" }.readText()
        assertEquals(1, Regex("""LocalCardGlass provides""").findAll(board).count())
        assertTrue(board.substringAfter("internal fun HomePreview(").contains("LocalCardGlass provides true"))
    }
}
