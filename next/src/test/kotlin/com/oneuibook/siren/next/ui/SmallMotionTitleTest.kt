package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The plateau's title and artist through a change of song (docs/SMALL_MOTION_PLAN.md 5). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionTitleTest : SmallMotionRig() {
    private fun song(i: Int, title: String, artist: String) = Track(TrackId("spotify:m$i"), title, artist, "Album $i", 200_000, artUrl = "https://example.invalid/m$i.png")
    private val songs = listOf(song(0, "밤편지", "아이유"), song(1, "Blinding Lights", "The Weeknd"), song(2, "사건의 지평선", "윤하"),
        song(3, "A Title Far Too Long For One Row Of The Plateau On This Cover Screen", "Someone"))

    /** Song [i] plays, the others after it. */
    private fun change(i: Int) {
        val to = songs[i]
        app.store.update {
            it.withTrack(to, app.art.ready.value[to.id]?.palette ?: it.palette, List(3) { k -> songs[(i + 1 + k) % songs.size] })
                .copy(playback = com.oneuibook.siren.next.state.Playback(playing = false, positionMs = 0, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = to.durationMs))
        }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
    }

    /** ⏭ pressed on song [i]; the songs ahead told again right before it (the app's own reading of the queue finds none here). */
    private fun skip(i: Int) {
        app.store.update { it.copy(upNext = List(3) { k -> songs[(i + 1 + k) % songs.size] }) }
        press(textAt(str(R.string.a11y_next))!!)
    }

    /** One frame: which song's name stands there, how far (dp, + = down) from its row, and how much of the row's ink is seen. */
    private class Seen(val title: String, val off: Float, val ink: Float, val artist: String, val artistOff: Float)
    private var rowT = 0f; private var rowA = 0f
    private lateinit var row: LBox
    private fun line(names: List<String>): Pair<String, Float>? = nodes().lastOrNull { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text in names } == true && n.boundsInRoot.let { (it.top + it.bottom) / 2f / dd } in row.t..row.b
    }?.let { n -> n.config[SemanticsProperties.Text].first().text to (n.positionInRoot.y + n.size.height / 2f) / dd }
    private fun seen(): Seen {
        val t = line(songs.map { it.title }); val a = line(songs.map { it.artist })
        // (letters are where one pixel is far from the next; what is behind them is smooth)
        var hi = 0; var before = 0; var y0 = -1f
        look(LBox(row.l + 12f, rowT - 14f, row.l + 80f, rowT + 14f)).each { _, y, c -> if (y == y0) hi = maxOf(hi, apart(c, before)); before = c; y0 = y }
        return Seen(t?.first ?: "", (t?.second ?: rowT) - rowT, hi.toFloat(), a?.first ?: "", (a?.second ?: rowA) - rowA)
    }
    /** Song [i] at rest with its art and the next ones' made. */
    private fun rest(i: Int) {
        change(i); songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        settle(3000)
    }

    /**
     * What is right in any change of [from] for [to]: the old name goes up and the new one comes from below, both lines by
     * the same way, nothing jumps, and there is hardly a frame with no name at all.
     */
    private fun right(what: String, all: List<Seen>, from: Track, to: Track, full: Float) {
        val say = all.map { "${it.title.take(4)} %.1f %.0f".format(it.off, it.ink) }
        assertTrue("$what: $say", all.zipWithNext().count { (a, b) -> a.title != b.title } == 1 && all.first().title == from.title && all.last().title == to.title)
        assertTrue("$what, the artist with it: ${all.map { it.artist }}", all.all { it.artist == (if (it.title == from.title) from else to).artist })
        // (the old name's last frame is the one where it is gone and put below, not seen)
        val i = all.indexOfFirst { it.off > 2f }
        assertTrue("$what, both lines by the same way: $say", all.all { abs(it.off - it.artistOff) < 0.3f })
        assertTrue("$what, up and out: $say", all.take(i).zipWithNext().all { (a, b) -> b.off <= a.off + 0.02f } && all.take(i).last().off < -3f)
        assertTrue("$what, in from below: $say", all[i].off in 2.4f..4.05f && all.drop(i).zipWithNext().all { (a, b) -> b.off <= a.off + 0.02f } && all.last().off < 0.02f)
        val dark = all.count { it.ink < full * 0.08f }
        assertTrue("$what, $dark frames with no name: $say", dark <= 2)
    }

    @Test fun theTitle() {
        start()
        // (the blotches are a shader, which this canvas has not)
        com.oneuibook.siren.next.settings.Looks.setArtChange(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), false, ArtChange.Style.FADE)
        at(1f); settle(600)
        rowT = 0f
        row = lay().plateau
        rest(0)
        // where the two lines stand at rest (the same on every song)
        rowT = line(songs.map { it.title })!!.second; rowA = line(songs.map { it.artist })!!.second
        val full = seen().ink
        assertTrue("the title is seen: $full", full > 150f)
        val face = lay().cover.let { LBox(it.l + 20f, it.t + 20f, it.r - 20f, it.b - 40f) }

        // ⏭: the title starts with the cover's slide, before the song answers, and is there as the cover lands
        val still = look(face)
        skip(0)
        val all = ArrayList<Seen>(); var slides = -1; var moves = -1
        repeat(45) { n ->
            frame(); all += seen()
            if (slides < 0 && look(face).off(still) > 1f) slides = n
            if (moves < 0 && all.last().off != 0f) moves = n
        }
        assertEquals("the song has not answered", songs[0].id, app.store.value.track?.id)
        assertTrue("the cover moves on frame $slides, the title on $moves", slides >= 0 && moves in slides - 1..slides + 1)
        right("next", all, songs[0], songs[1], full)
        val there = all.indexOfFirst { it.title == songs[1].title && it.off < 0.4f }
        assertTrue("in its place on frame $there", there <= 27)
        // the song answers: nothing more happens to its name
        change(1)
        repeat(60) { frame(); val s = seen(); assertTrue("frame $it after the answer: ${s.title} ${s.off}", s.title == songs[1].title && s.off == 0f && s.ink > full * 0.8f) }
        settle(2500)

        // the next one by itself: with the change
        change(2)
        val auto = ArrayList<Seen>(); repeat(60) { frame(); auto += seen() }
        right("by itself", auto, songs[1], songs[2], full)
        settle(2500)

        // a song that is not the one it was waiting for: its own name at the end
        skip(2); frame(20)
        change(0); repeat(60) { frame() }
        assertEquals("the song that came", songs[0].title to 0f, seen().let { it.title to it.off })
        settle(2500)

        // two changes in quick succession: on out the way it was going, never back through its place
        change(1); frame(24)
        val mid = seen()
        assertTrue("coming in: ${mid.title} ${mid.off}", mid.title == songs[1].title && mid.off > 0.02f)
        change(2)
        val twice = ArrayList<Seen>(); repeat(60) { frame(); twice += seen() }
        val turn = twice.indexOfFirst { it.title == songs[2].title }
        assertTrue("${twice.map { it.off }}", turn > 0 && twice.take(turn).zipWithNext().all { (a, b) -> b.off >= a.off - 0.02f } && twice.last().off == 0f)
        settle(2500)

        // a title that flows comes in at its start
        change(3)
        val long = ArrayList<Seen>(); repeat(60) { frame(); long += seen() }
        right("a long one", long, songs[2], songs[3], full)
        settle(2500)

        // the cover swiped away by a finger: the name stands until it is let go, then goes with the slide
        app.store.update { it.copy(upNext = songs.take(3)) }
        down(face.r - 40f to (face.t + face.b) / 2f)
        move(-180f, 0f, 14) { val s = seen(); assertTrue("under the finger: ${s.title} ${s.off}", s.title == songs[3].title && s.off == 0f) }
        up()
        val swiped = ArrayList<Seen>(); repeat(45) { frame(); swiped += seen() }
        assertEquals("the song has not answered", songs[3].id, app.store.value.track?.id)
        right("a swipe", swiped, songs[3], songs[0], full)
        assertTrue("it starts as it is let go: ${swiped.map { it.off }}", swiped.indexOfFirst { it.off != 0f } in 0..2)
    }
}
