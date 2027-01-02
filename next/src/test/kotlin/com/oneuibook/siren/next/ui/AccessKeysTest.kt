package com.oneuibook.siren.next.ui

import android.view.KeyEvent
import android.view.View
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.AppKeys
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Keys
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The app with a keyboard at it and no finger on it (the user's spec of 2027-01-02, 33.2). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-xhdpi")
class AccessKeysTest : AccessRig() {
    private fun key(code: Int, meta: Int = 0) {
        val decor = act.window.decorView
        // (a key takes the window out of its touch mode: Robolectric has no one to do it)
        val root = View::class.java.getMethod("getViewRootImpl").invoke(decor)!!
        root.javaClass.getDeclaredMethod("ensureTouchModeLocally", Boolean::class.javaPrimitiveType).apply { isAccessible = true }.invoke(root, false)
        fun send(a: Int) = AppKeys.take(act, KeyEvent(0, android.os.SystemClock.uptimeMillis(), a, code, 0, meta, 7, 0, 0, android.view.InputDevice.SOURCE_KEYBOARD)) { act.dispatchKeyEvent(it) }
        // (what the window does with a key nobody took, which Robolectric's does not: the focus goes on, or to the first there is)
        if (!send(KeyEvent.ACTION_DOWN)) way(code, meta)?.let { to ->
            val now = decor.findFocus()
            if (now == null) decor.restoreDefaultFocus() else now.focusSearch(to)?.let { if (it !== now) it.requestFocus(to) }
        }
        send(KeyEvent.ACTION_UP)
        settle(250)
    }
    private fun way(code: Int, meta: Int): Int? = when (code) {
        KeyEvent.KEYCODE_TAB -> if (meta and KeyEvent.META_SHIFT_ON != 0) View.FOCUS_BACKWARD else View.FOCUS_FORWARD
        KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN; KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
        KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT; KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
        else -> null
    }
    private fun at(): String = merged().filter { it.config.getOrNull(SemanticsProperties.Focused) == true }.joinToString(" + ") { n ->
        n.boundsInRoot.let { b -> "${words(n).take(24)}<${tags(n)}>@${(b.left / dd).toInt()},${(b.top / dd).toInt()} ${(b.width / dd).toInt()}x${(b.height / dd).toInt()}" } }.ifEmpty { "nothing" }
    private fun tab(back: Boolean = false) = key(KeyEvent.KEYCODE_TAB, if (back) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0)
    /** Each thing Tab goes to, until it is at the first again. */
    private fun round(most: Int = 90): List<String> { val out = ArrayList<String>(); for (i in 1..most) { tab(); val x = at(); if (x in out) break; out += x }; return out }
    private fun until(code: Int, most: Int = 40, there: (String) -> Boolean) { for (i in 1..most) { if (there(at())) return; key(code) }; fail("never there, at ${at()}") }
    private fun item(json: String) = Items.item(org.json.JSONObject(json))!!
    /** What of the thing with the focus is on the screen, dp: none of it is under the screen's foot or nowhere. */
    private fun seen() = merged().first { it.config.getOrNull(SemanticsProperties.Focused) == true }.boundsInRoot.let { b -> b.width > 2 && b.height > 2 && b.bottom <= (h + 1) * dd && b.top >= -1 }
    /** The ring's ink on the screen, in how many of its points. */
    private fun red(): Int { val b = shot(); var n = 0; for (y in 0 until b.height step 2) for (x in 0 until b.width step 2) b.getPixel(x, y).let { if (android.graphics.Color.red(it) > 200 && android.graphics.Color.green(it) < 70 && android.graphics.Color.blue(it) < 90) n++ }; return n }

    @After fun noKeyboard() { Keys.here = false; Keys.at = false }

    private fun phone() { boot(411f, 891f); device("phone", 891f, 411f); at(0f) }
    private fun tablet() { boot(1400f, 876f); device("tablet", 1400f, 876f); at(0f) }

    /** Tab: first what is on the page, from its head down, then the bars; nothing that is not shown, and round again. */
    @Test fun tabGoesDownThePage() {
        phone()
        assertFalse("nothing of it before a key", Keys.here)
        app.browse.open(Route.Settings("sound")); settle(1300)
        tab(); settle(600)
        assertTrue(at(), "뒤로" in at())
        val all = ArrayList<String>()
        for (i in 1..60) { tab(); assertTrue("not seen: ${at()}", seen()); all += at(); if ("뒤로" in at()) break }
        assertTrue("round: $all", "뒤로" in all.last())
        assertTrue("the page's own first: $all", all.indexOfFirst { "bar_part" in it } > 2)
        assertTrue("the shut player: $all", all.none { "player_more" in it || "lyrics_preview" in it })
        tab(back = true); assertTrue(at(), "bar_part" in at())
    }

    @Test fun onATabletTheShutPlayerIsPassedOver() {
        tablet()
        tab(); settle(600)
        assertTrue("starts on the page: ${at()}", "home_search" in at())
        tab(); assertTrue("along its head: ${at()}", "page_avatar" in at())
        app.browse.open(Route.Settings("sound")); settle(1300)
        val all = round()
        assertTrue("$all", all.any { "play_bar" in it } && all.any { "library_column" in it })
        assertTrue("the shut player: $all", all.none { "player_more" in it || "lyrics_preview" in it })
    }

    /** The arrows along a row of cards and down the page, clear of its head and the bars; and back from a page to the card. */
    @Test fun arrowsAndEnterAndEsc() {
        phone()
        val m = app.browse
        tab(); settle(600)
        assertTrue(at(), "home_search" in at())
        tab(); assertTrue(at(), "page_avatar" in at())
        key(KeyEvent.KEYCODE_DPAD_DOWN); assertTrue("down into the page: ${at()}", "bar_part" !in at() && "page_avatar" !in at())
        key(KeyEvent.KEYCODE_DPAD_UP); key(KeyEvent.KEYCODE_DPAD_UP); assertTrue("and up to its head: ${at()}", "page_avatar" in at())
        until(KeyEvent.KEYCODE_DPAD_DOWN) { "I've IVE" in it && "156x" in it }
        val first = at()
        key(KeyEvent.KEYCODE_DPAD_RIGHT); assertTrue("along: ${at()}", "THE BOOK" in at())
        key(KeyEvent.KEYCODE_DPAD_LEFT); assertEquals(first, at())
        key(KeyEvent.KEYCODE_DPAD_LEFT); assertEquals("the row's start", first, at())
        key(KeyEvent.KEYCODE_DPAD_RIGHT); settle(400)
        val card = at()
        key(KeyEvent.KEYCODE_ENTER); settle(1400)
        assertEquals("the card opened", 1, m.stack().size)
        assertTrue("at the page's head: ${at()}", "뒤로" in at())
        tab(); tab(); tab()
        key(KeyEvent.KEYCODE_ESCAPE); settle(1400)
        assertEquals("Esc is back", 0, m.stack().size)
        assertEquals("where it was", card, at())
        key(KeyEvent.KEYCODE_ESCAPE); settle(600)
        assertFalse("and never out of the app", act.isFinishing)
        for (i in 1..8) { key(KeyEvent.KEYCODE_DPAD_DOWN); settle(500); assertTrue("under the bars: ${at()}", seen()) }
    }

    /** Esc out of a button that lies within a row: the page closes at once, not only the button's focus. */
    @Test fun escFromWithinARow() {
        tablet()
        tab(); app.browse.open(Route.Artist(item(ARTIST))); settle(1300)
        until(KeyEvent.KEYCODE_TAB) { "더보기" in it && "artist_top_card" in it }
        key(KeyEvent.KEYCODE_ESCAPE); settle(1300)
        assertEquals(0, app.browse.stack().size)
    }

    /** A menu and the account take the focus as they open, and Esc shuts them; then it is where it was. */
    @Test fun menusTakeIt() {
        phone()
        val m = app.browse
        tab(); settle(600); until(KeyEvent.KEYCODE_TAB) { "드라이브" in it }
        val was = at()
        m.menu.open(item(ALBUM)); settle(1300)
        assertTrue(at(), at().startsWith("재생"))
        val inIt = round()
        assertTrue("only the menu's: $inIt", inIt.none { "bar_part" in it || "recent" in it })
        key(KeyEvent.KEYCODE_ESCAPE); settle(1000)
        assertTrue("the menu is shut", merged().none { words(it).startsWith("재생목록에 추가") })
        tab(); assertEquals(was, at())
        m.accountOpen = true; settle(1000)
        assertTrue(at(), "account_card" in at())
        val inCard = round()
        assertTrue("Tab stays in the card: $inCard", inCard.size > 1 && inCard.none { "bar_part" in it || "recent" in it })
        key(KeyEvent.KEYCODE_ESCAPE); settle(1000)
        assertFalse(m.accountOpen)
    }

    /** Esc takes the typed words first, then leaves the search; an arrow goes to what was found. */
    @Test fun theSearchField() {
        phone()
        val m = app.browse
        tab(); m.select(Tab.SEARCH); settle(1200)
        assertTrue(at(), "search_field" in at())
        m.search.type("ive"); settle(300)
        key(KeyEvent.KEYCODE_ENTER); settle(600)
        assertEquals("Enter searches", "ive", m.search.committed)
        key(KeyEvent.KEYCODE_DPAD_UP); settle(600)
        assertFalse("to the page: ${at()}", "search_field" in at())
        m.select(Tab.HOME); settle(600); m.select(Tab.SEARCH); settle(1200)
        // (a search already sent does not take the field by itself: user 2027-01-02, SearchLeavesTest)
        until(KeyEvent.KEYCODE_TAB, 80) { "search_field" in it }
        m.search.type("iv"); settle(300)
        key(KeyEvent.KEYCODE_ESCAPE); settle(300)
        assertEquals("", m.search.text); assertEquals(Tab.SEARCH, m.tab)
        for (i in 1..3) if (m.tab == Tab.SEARCH) { key(KeyEvent.KEYCODE_ESCAPE); settle(600) }
        assertTrue("left", m.tab != Tab.SEARCH)
    }

    /** A switch by Enter and Space, the tabs by Enter, the song's place by the arrows; the player by Enter and Esc. */
    @Test fun whatIsDrawnIsPressedToo() {
        phone()
        val m = app.browse
        tab(); settle(600)
        m.open(Route.Settings("lyrics")); settle(1300)
        until(KeyEvent.KEYCODE_TAB) { "온라인 싱크 가사" in it }
        fun on() = merged().first { words(it) == "온라인 싱크 가사" && it.config.getOrNull(SemanticsProperties.ToggleableState) != null }.config[SemanticsProperties.ToggleableState]
        val was = on()
        key(KeyEvent.KEYCODE_ENTER); settle(500); assertTrue(was != on())
        key(KeyEvent.KEYCODE_SPACE); settle(500); assertEquals(was, on())
        key(KeyEvent.KEYCODE_ESCAPE); settle(1200)
        until(KeyEvent.KEYCODE_TAB, 80) { "플레이<bar_part>" in it } // (the words are cut short)
        key(KeyEvent.KEYCODE_ENTER); settle(1500)
        assertEquals("the player is open", 1f, motion.open.value)
        val all = round()
        assertTrue("the player's only: $all", all.none { "bar_part" in it || "recent" in it } && all.any { "일시정지" in it } && all.any { "재생 위치" in it })
        key(KeyEvent.KEYCODE_ESCAPE); settle(1500)
        assertEquals("Esc shuts it", 0f, motion.open.value)
        // (the title and the artist too: Enter goes to their pages, and the player makes room)
        until(KeyEvent.KEYCODE_TAB, 80) { "플레이<bar_part>" in it }
        key(KeyEvent.KEYCODE_ENTER); settle(1500)
        until(KeyEvent.KEYCODE_TAB) { it.startsWith("IVE<") }
        key(KeyEvent.KEYCODE_ENTER); settle(1500)
        assertEquals("to the artist's page", 1, m.stack().size); assertEquals(0f, motion.open.value)
    }

    /** Every card of every row on home, one Tab a card: no key is thrown away as a row goes on, and no card is passed over. */
    @Test fun noKeyIsLostInTheRows() {
        phone()
        tab(); settle(600)
        val all = ArrayList<String>()
        for (i in 1..70) { tab(); settle(400); all += at().substringBefore('@'); if ("bar_part" in all.last()) break }
        assertTrue("to the bars: $all", "bar_part" in all.last())
        assertTrue("stood still: $all", all.zipWithNext().none { (a, b) -> a == b })
        val row = all.indexOfFirst { it.startsWith("Supernova Love, IVE") && "bar_part" !in it && "track_col" !in it }
        assertEquals("$all", listOf("Supernova Love", "밤양갱", "アイドル", "Shooting Star", "Hype Boy", "Magnetic"), all.subList(row, row + 6).map { it.substringBefore(',') })
    }

    /** Enter on a song's row plays it. A keyboard put on or taken off does not start the screen again. */
    @Test fun enterPlaysARow() {
        phone()
        tab(); settle(600); until(KeyEvent.KEYCODE_TAB) { "track_col" in it && "더보기" !in it }
        f.sent.clear()
        key(KeyEvent.KEYCODE_ENTER); settle(900)
        assertTrue("${f.sent}", f.sent.any { it.startsWith("PUT /me/player/play") })
        val own = app.packageManager.getActivityInfo(android.content.ComponentName(app, com.oneuibook.siren.next.MainActivity::class.java), 0).configChanges
        for (c in listOf(android.content.pm.ActivityInfo.CONFIG_KEYBOARD, android.content.pm.ActivityInfo.CONFIG_KEYBOARD_HIDDEN, android.content.pm.ActivityInfo.CONFIG_NAVIGATION)) assertTrue("$c of $own", own and c != 0)
    }

    /** What a finger opens by staying on a song: the menu key, and Shift+F10. */
    @Test fun theMenuKey() {
        phone()
        tab(); settle(600); until(KeyEvent.KEYCODE_TAB) { "track_col" in it && "더보기" !in it }
        val was = at()
        for ((code, meta) in listOf(KeyEvent.KEYCODE_MENU to 0, KeyEvent.KEYCODE_F10 to (KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON))) {
            key(code, meta); settle(1300)
            assertTrue("$code: ${at()}", "재생목록에 추가" in round().joinToString())
            key(KeyEvent.KEYCODE_ESCAPE); settle(1000)
            tab(); assertEquals(was.substringBefore("@"), at().substringBefore("@"))
        }
    }

    /** The ring is drawn at a key, and a phone without one has none of this. */
    @Test fun theRing() {
        phone()
        app.browse.open(Route.Settings("sound")); settle(1300)
        val none = red()
        tab(); settle(600); until(KeyEvent.KEYCODE_TAB) { "bar_part" !in it && "뒤로" !in it }
        settle(600)
        shoot("keys_ring")
        assertTrue("$none -> ${red()}", red() > none + 100)
    }
}
