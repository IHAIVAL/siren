package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The raised block's quality, which stands after the artist's name, through a change of song (docs/SMALL_MOTION_PLAN.md 5). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionQualityTest : SmallMotionRig() {
    private fun song(i: Int, title: String, artist: String) = Track(TrackId("spotify:m$i"), title, artist, "Album $i", 200_000, artUrl = "https://example.invalid/m$i.png")
    private val songs = listOf(song(0, "밤편지", "아이유"), song(1, "Blinding Lights", "The Weeknd"))

    private fun change(i: Int) {
        val to = songs[i]
        app.store.update {
            it.withTrack(to, app.art.ready.value[to.id]?.palette ?: it.palette, listOf(songs[1 - i]))
                .copy(playback = com.oneuibook.siren.next.state.Playback(playing = false, positionMs = 0, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = to.durationMs))
        }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
    }

    /** With the queue up the quality stands right after the artist's name: a longer or shorter name does not make it jump. */
    @Test fun theQualityAfterTheName() {
        start()
        com.oneuibook.siren.next.settings.Looks.setArtChange(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), false, ArtChange.Style.FADE)
        at(1f); settle(600)
        change(0); songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        settle(3000)
        motion.openQueue(); settle(1500)
        val name = nodes().last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == songs[0].artist } == true && n.boundsInRoot.top / dd < lay().strip.t }
        val y = (name.positionInRoot.y + name.size.height / 2f) / dd
        /** Where the quality starts, and its letters' ink there. */
        fun quality(): Pair<Float, Float> {
            val q = nodes().last { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { app.store.value.output.name in it } == true && abs((n.positionInRoot.y + n.size.height / 2f) / dd - y) < 6f }
            val l = q.positionInRoot.x / dd
            var hi = 0; var before = 0; var y0 = -1f
            look(LBox(l, y - 8f, l + 60f, y + 8f)).each { _, py, c -> if (py == y0) hi = maxOf(hi, apart(c, before)); before = c; y0 = py }
            return l to hi.toFloat()
        }
        val full = quality().second
        change(1)
        val all = ArrayList<Pair<Float, Float>>(); repeat(60) { frame(); all += quality() }
        val say = all.map { "%.0f:%.0f".format(it.first, it.second) }
        val jump = all.zipWithNext().withIndex().filter { (_, p) -> abs(p.first.first - p.second.first) > 1f }
        assertTrue("it has its new place: $say", jump.size == 1 && all.last().second > full * 0.6f)
        assertTrue("$full, seen where it jumps: $say", jump.all { (_, p) -> p.first.second < full * 0.3f && p.second.second < full * 0.3f })
    }
}
