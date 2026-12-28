package com.oneuibook.siren.next.desktop

import android.os.SystemClock
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.app.settingsRestored
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.screens.settings.Setting
import com.oneuibook.siren.next.desktop.screens.settings.playerRows
import com.oneuibook.siren.next.desktop.shell.CardFace
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_CARD_PLAYER
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.settings.Ground
import com.oneuibook.siren.next.settings.LookKeys
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.ArtChange
import com.oneuibook.siren.next.ui.ArtChange.Style
import com.oneuibook.siren.next.ui.ArtChangeDemo
import java.awt.EventQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import org.jetbrains.skia.Bitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's looks of the player on the PC: the seek bar's wave, the quality's rainbow, the covers' changes. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcPlayerLookTest : PcWindowRig() {
    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun str(id: Int) = app.getString(id)

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { check(System.nanoTime() < end) { what }; shot("player_wait", 0.1f) }
    }

    /** A song of each album, one after the other, so that every one has a cover of its own. */
    private fun play() {
        songs()
        val l = app.library.songs.filter { it.trackNo == 1 || it.title.endsWith("1") || it.title.endsWith("6") }.distinctBy { it.album }
        assertEquals(3, l.size)
        ui { app.play.playLocal(l, 0, "mix", "mix") }
        until("no song") { app.store.value.track?.title == l[0].title }
        covered()
    }
    /** A song at its middle, going or not: one that nobody here plays, as there is no sound for it to go on by. */
    private fun runs(on: Boolean) = ui {
        val song = Track(TrackId.of(Source.SPOTIFY, "wave"), "노래", "가수", "앨범", 200_000)
        app.store.update { it.copy(track = song, playback = it.playback.copy(playing = on, positionMs = 100_000, reportedAtMs = SystemClock.elapsedRealtime())) }
    }
    private fun ids() = app.store.value.let { listOfNotNull(it.track?.id) + it.upNext.take(1).map { n -> n.id } }
    private fun covered() { until("no covers") { ids().all { it in app.art.ready.value } } }

    private fun near(a: Int, b: Int, by: Int = 6) = (0..16 step 8).all { c -> abs((a shr c and 255) - (b shr c and 255)) <= by }
    private fun Bitmap.at(r: Rect, x: Float, y: Float) = getColor((r.left + r.width * x).toInt(), (r.top + r.height * y).toInt())

    /** How many points over the played line are not as the line before it is quiet: [quiet] is the same place without a wave. */
    private fun risen(now: Bitmap, quiet: Bitmap, seek: Rect): Int {
        var n = 0
        for (x in (seek.left + 4).toInt() until (seek.left + seek.width * 0.45f).toInt()) for (y in (seek.center.y - 9).toInt()..(seek.center.y - 4).toInt()) if (!near(now.getColor(x, y), quiet.getColor(x, y), 4)) n++
        return n
    }

    @Test fun `the wave is on the played part while the song plays, in the bar and on the card, and gone with its switch or a pause`() {
        runs(true)
        // (nothing else changes over the line then)
        ui { Looks.set(app.prefs, Looks.RAINBOW, false); Ground.set(app.prefs, Ground.NONE) }
        for (whole in listOf(false, true)) {
            ui { app.shell.whole(whole) }
            val tag = if (whole) "card" else "bar"
            shot("player_wave_$tag", 1f)
            ui { Looks.set(app.prefs, Looks.WAVE, false) }
            runs(true)
            val off = shot("player_wave_${tag}_off", 0.4f)
            val seek = find(words = str(R.string.pc_seek))
            assertTrue(find(if (whole) TAG_CARD_PLAYER else TAG_BAR).contains(seek.center))
            ui { Looks.set(app.prefs, Looks.WAVE, true) }
            runs(true)
            assertTrue(tag, risen(shot("player_wave_$tag", 0.6f), off, seek) > 100)
            runs(false)
            assertEquals("$tag: flat when it stands", 0, risen(shot("player_wave_${tag}_paused", 0.6f), off, seek))
        }
    }

    @Test fun `the card over the whole window is of dark glass at first, and the three looks change that alone and here alone`() {
        assertEquals(CardFace.GLASS, CardFace.now)
        assertFalse("the first look is written down", app.prefs.contains(CardFace.PREF))
        assertFalse("it goes to the phone", CardFace.PREF in LookKeys.ALL)
        // (what a phone sends for its own card)
        ui { app.prefs.edit().putBoolean(Looks.PLATEAU_FACE, false).apply(); app.settingsRestored() }
        assertEquals("the phone's look came over", CardFace.GLASS, CardFace.now)
        play()
        ui { app.shell.whole(true); Looks.set(app.prefs, Looks.WAVE, false); Looks.set(app.prefs, Looks.RAINBOW, false) }
        shot("player_face", 1.5f)
        val card = find(TAG_CARD_PLAYER)
        val row = playerRows(app).flatMap { it.all.toList() }.filterIsInstance<Setting.Choice>().single { it.name == R.string.pick_player_t }
        val pictures = CardFace.entries.associateWith { f ->
            ui { row.pick(f.key) }
            assertEquals(f.key, row.now()); assertEquals(f.key, app.prefs.getString(CardFace.PREF, null))
            shot("player_face_${f.key}", 0.6f).also { assertEquals("$f moves the card", card, find(TAG_CARD_PLAYER)) }
        }
        // (in its lower left corner, where nothing stands: the glass and its glow; and in all of them white is read there)
        val seen = pictures.mapValues { (_, b) -> b.at(card, 0.015f, 0.7f) }
        assertEquals("$seen", 3, seen.values.distinct().size)
        for ((f, c) in seen) assertTrue("$f is light: ${Integer.toHexString(c)}", (0..16 step 8).sumOf { c shr it and 255 } / 3 < 150)
        // (over the card nothing changes but the words' own shade)
        for ((f, b) in pictures) assertTrue("$f", near(b.getColor(300, 200), pictures.getValue(CardFace.GLASS).getColor(300, 200)))
        ui { CardFace.load(app.prefs) }
        assertEquals("it is not kept", CardFace.GLOW, CardFace.now)
        ui { CardFace.set(app.prefs, CardFace.GLASS) }
    }

    @Test fun `the card says the song's figures at every size of the window, and not its codec alone`() {
        play()
        ui { app.shell.whole(true) }
        until("no quality") { Quality.of(app.store.value) != null }
        val figures = Quality.of(app.store.value)!!.steps().dropLast(1)
        assertTrue("$figures", figures.isNotEmpty() && figures.all { "bit/" in it && "kHz" in it })
        // (the user's window, a large one at 100 and at 125 %, and one over a whole large screen)
        for ((w, h) in listOf(1280 to 720, 1500 to 950, 1200 to 760, 2560 to 1440)) {
            ui { scene.close(); scene = window(w, h) }
            shot("player_figures_$w", 1f)
            val card = find(TAG_CARD_PLAYER)
            val said = figures.flatMap { findAll(words = it) }.filter { card.contains(it.center) }
            assertEquals("$w x $h", 1, said.size)
            // (beside the artist, over the time and left of ♡)
            val seek = findAll(words = str(R.string.pc_seek)).first { card.contains(it.center) }
            val more = findAll(words = str(R.string.pc_more)).first { card.contains(it.center) }
            assertTrue("$w x $h: ${said[0]} $seek $more", said[0].left >= card.left && said[0].bottom <= seek.top + 1f && said[0].right <= more.left)
        }
    }

    @Test fun `nobody sees the window, and the wave rests`() {
        runs(true)
        shot("player_seen", 0.5f)
        app.clipRest.unseen = { "minimized" }
        Thread.sleep(1100)
        shot("player_unseen", 1f)
        val beat = app.beat.ms
        shot("player_unseen", 0.5f)
        assertEquals("the clock stands", beat, app.beat.ms)
        app.clipRest.unseen = { null }
        Thread.sleep(600)
        until("it does not go on") { app.beat.ms != beat }
    }

    /** Points in [r] of a clear colour. */
    private fun coloured(b: Bitmap, r: Rect) = (r.left.toInt() until r.right.toInt()).sumOf { x -> (r.top.toInt() until r.bottom.toInt()).count { y -> b.getColor(x, y).let { c -> maxOf(c shr 16 and 255, c shr 8 and 255, c and 255) - minOf(c shr 16 and 255, c shr 8 and 255, c and 255) > 24 } } }

    @Test fun `the quality's letters are coloured, and plain without the switch`() {
        play()
        ui { Ground.set(app.prefs, Ground.NONE); app.browse.app.setTheme("light") }
        until("no quality") { shot("player_wait", 0.1f); parts(TAG_BAR).any { "kHz" in it.first } }
        val tag = parts(TAG_BAR).first { "kHz" in it.first }.second
        val on = coloured(shot("player_rainbow", 0.6f), tag)
        ui { Looks.set(app.prefs, Looks.RAINBOW, false) }
        val off = coloured(shot("player_rainbow_off", 0.4f), tag)
        assertTrue("$on coloured, $off without", on > 40 && off == 0)
    }

    /** What changes: the cover in the panel, or the whole window with its ground. */
    private fun cover(whole: Boolean): Rect = if (whole) Rect(0f, 0f, 1280f, 720f) else find(TAG_PANEL).let { p -> findAll(words = str(R.string.pc_whole)).first { p.contains(it.center) && it.width > 100f } }

    /** ⏭ of the player's own; until the next song is there. */
    private fun skip(button: Boolean = true) {
        val was = app.store.value.track!!.id
        if (button) press(words = str(R.string.pc_next)) else ui { app.play.next() }
        val end = System.nanoTime() + 20_000_000_000
        // (one picture at a time: the change begins with the first that knows of the song)
        while (app.store.value.track!!.id == was) { check(System.nanoTime() < end); shot("player_wait", 0.034f) }
    }

    @Test fun `in the middle of a change both covers are there, and at its end the new one alone`() {
        play()
        ui { Looks.setArtChange(app.prefs, true, Style.WIPE); app.shell.open(PanelTab.NOW) }
        for (whole in listOf(false, true)) {
            ui { app.shell.whole(whole) }
            covered()
            val before = shot("player_change_before", 1.2f)
            val c = cover(whole)
            skip()
            val mid = shot("player_change_mid_$whole", 0.33f)
            val after = shot("player_change_after", 1.2f)
            assertFalse("the covers are alike", near(before.at(c, 0.02f, 0.4f), after.at(c, 0.02f, 0.4f), 30))
            // (the new one comes in from the right)
            assertTrue("the old one at the left", near(mid.at(c, 0.02f, 0.4f), before.at(c, 0.02f, 0.4f)))
            assertTrue("the new one at the right", near(mid.at(c, 0.98f, 0.4f), after.at(c, 0.98f, 0.4f)))
            ui { app.play.previous() }
            shot("player_change_back", 1.5f)
        }
    }

    @Test fun `a song whose cover comes later than its name changes in the picked way too`() {
        play()
        ui { Looks.setArtChange(app.prefs, false, Style.WIPE); app.shell.whole(true) }
        val before = shot("player_late_before", 1.2f)
        val c = cover(true)
        val l = app.library.songs.filter { it.trackNo == 1 || it.title.endsWith("1") || it.title.endsWith("6") }.distinctBy { it.album }
        // (a cover still on its way from the first asking would come in spite of the wait below: a slow machine)
        until("the covers are still being made") { app.store.value.let { listOfNotNull(it.track) + it.upNext }.all { app.art.ready.value[it.id]?.whole == true } }
        val come = CountDownLatch(1)
        val read = app.art.local!!
        app.art.local = { come.await(20, TimeUnit.SECONDS); read(it) }
        app.art.keepOnly(app.store.value.track!!.id)
        ui { app.play.playLocal(l, 2, "mix", "mix") }
        until("no song") { app.store.value.track?.title == l[2].title }
        shot("player_late_name", 0.2f)
        assertFalse(app.store.value.track!!.id in app.art.ready.value)
        come.countDown()
        val at = System.nanoTime() + 20_000_000_000
        while (app.store.value.track!!.id !in app.art.ready.value) { check(System.nanoTime() < at); shot("player_wait", 0.034f) }
        val mid = shot("player_late_mid", 0.33f)
        val after = shot("player_late_after", 1.2f)
        assertTrue("the old one at the left", near(mid.at(c, 0.02f, 0.4f), before.at(c, 0.02f, 0.4f)))
        assertTrue("the new one at the right", near(mid.at(c, 0.98f, 0.4f), after.at(c, 0.98f, 0.4f)))
        assertFalse("the covers are alike", near(before.at(c, 0.02f, 0.4f), after.at(c, 0.02f, 0.4f), 30))
    }

    @Test fun `each way of changing is its own picture half way, and none is at once`() {
        play()
        ui { app.shell.whole(true) }
        val c = cover(true)
        val seen = HashMap<Style, List<Int>>()
        for (style in ArtChange.BUTTON - Style.RANDOM) {
            ui { Looks.setArtChange(app.prefs, true, style); Looks.setArtChange(app.prefs, false, Style.NONE) }
            covered()
            shot("player_way_before", 0.3f)
            skip()
            // (the push has gone nearly all its way at half its time)
            val s = if (style == Style.SLIDE) Style.PUSH.ms / 5000f else style.ms / 2000f
            val mid = shot("player_way_${style.key}", maxOf(0.067f, s))
            val after = shot("player_way_after", 1.6f)
            val points = listOf(0.02f, 0.3f, 0.6f, 0.98f).flatMap { x -> listOf(0.1f, 0.4f, 0.65f).map { y -> x to y } }
            val still = points.count { (x, y) -> near(mid.at(c, x, y), after.at(c, x, y)) }
            if (style == Style.NONE) assertEquals("at once", points.size, still) else assertTrue("${style.key}: $still of ${points.size} are the new cover's already", still < points.size)
            seen[style] = points.map { (x, y) -> mid.at(c, x, y) }
            ui { app.play.previous() }
            until("not back") { app.store.value.track!!.title == firstTitle }
            shot("player_way_back", 0.5f)
        }
        assertEquals("no two alike", seen.size, seen.values.toSet().size)
    }
    private val firstTitle by lazy { app.store.value.track!!.title }

    @Test fun `the song's own end takes the other setting, a second song of the change's asks the same, and random never itself`() {
        play()
        val change = com.oneuibook.siren.next.desktop.design.SongChange(app)
        val (a, b) = app.store.value.let { it.track!!.id to it.upNext[0].id }
        ui {
            Looks.setArtChange(app.prefs, false, Style.IRIS); Looks.setArtChange(app.prefs, true, Style.SLIDE)
            assertEquals(Style.IRIS, change.to(a)!!.style)
            change.pressed(1)
            assertEquals(Style.PUSH to 1, change.to(b)!!.let { it.style to it.dir })
            assertEquals("whoever asks second is told the same", Style.PUSH, change.to(b)!!.style)
            assertEquals("back to the one before", Style.IRIS to -1, change.to(a)!!.let { it.style to it.dir })
            Looks.setArtChange(app.prefs, false, Style.RANDOM)
            for (s in ArtChange.POOL - Style.ZOOM) Looks.setArtChangePool(app.prefs, s, false)
            assertEquals(Style.ZOOM, change.to(b)!!.style)
            Looks.setArtChange(app.prefs, false, Style.NONE)
            assertNull(change.to(a))
        }
    }

    @Test fun `the settings pick them, show them once, and have random's own while it is picked`() {
        ui { app.browse.open(Route.Settings("appearance")) }
        shot("player_set", 0.8f)
        fun reach(there: () -> Rect?): Rect {
            repeat(60) {
                // (and at rest there: the page still goes on for a moment after the wheel, away from under the press)
                val at = there()?.takeIf { it.top > 90f && it.bottom < 600f }
                if (at != null) { shot("player_wait", 0.1f); if (there() == at) return at else return@repeat }
                mouse(androidx.compose.ui.input.pointer.PointerEventType.Move, 800f, 400f); mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, 800f, 400f, wheel = 1f)
                shot("player_wait", 0.1f)
            }
            throw AssertionError("not on the page")
        }
        for ((name, key) in listOf(R.string.seek_wave to Looks.WAVE, R.string.badge_rainbow to Looks.RAINBOW)) {
            reach { findAll(TAG_SWITCH, str(name)).firstOrNull() }.center.let { click(it.x, it.y) }
            assertFalse(app.prefs.getBoolean(key, true))
        }
        assertFalse(Looks.wave || Looks.rainbow)
        reach { findAll(words = str(R.string.art_change_blotch)).firstOrNull() }.center.let { click(it.x, it.y) }
        shot("player_set_menu", 0.5f)
        press(words = str(R.string.art_change_random))
        assertEquals(Style.RANDOM, Looks.artChangeAuto)
        val demo = find(ArtChangeDemo.TAG)
        val going = shot("player_set_demo", 0.25f)
        assertFalse("the demo plays", near(going.at(demo, 0.1f, 0.1f), shot("player_set_demo_end", 2f).at(find(ArtChangeDemo.TAG), 0.1f, 0.1f), 3) && near(going.at(demo, 0.9f, 0.9f), shot("player_set_demo_end", 0.1f).at(find(ArtChangeDemo.TAG), 0.9f, 0.9f), 3))
        reach { findAll(TAG_SWITCH, str(R.string.art_change_zoom)).firstOrNull() }.center.let { click(it.x, it.y) }
        assertEquals(ArtChange.POOL.toSet() - Style.ZOOM, Looks.artChangePool)
        shot("player_set_pool", 0.4f)
    }
}
