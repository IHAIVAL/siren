package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.look.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * docs/CIDER_MOTION_PLAN.md §7 step 3 (frame record of 3.13.0: the poured cover page blurred 13 times in 45 s on the main
 * thread, the stage up to 15.8 ms): one blur for a cover at a place, made while nothing moves. The real player, every
 * frame of its movements drawn, the blurs counted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PouredAheadTest : PlayerRig() {
    private val said = StringBuilder()

    /** Blurs made while [what] ran, each of its frames drawn. */
    private fun blurs(what: String, frames: Int = 70, run: () -> Unit): Int {
        val before = Stage.pouredMade.get(); val here = Stage.pouredHere.get()
        run()
        repeat(frames) { step(); draw() }
        settle(60)
        assertEquals("$what: blurred by a drawing", here, Stage.pouredHere.get())
        return (Stage.pouredMade.get() - before).also {
            said.append(what).append(": ").append(it).append('\n')
            File("build/outputs").mkdirs()
            File("build/outputs/poured_$name.txt").writeText(said.toString())
        }
    }
    private var name = ""
    private var pattern = false
    /** With [pattern]: four fields, so that the blurred page is another picture than the album background. */
    override fun cover(): android.graphics.Bitmap = if (!pattern) super.cover() else android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 64) for (x in 0 until 64) setPixel(x, y, if (x < 32) (if (y < 32) 0xFFF0E6D2.toInt() else 0xFF143CA0.toInt()) else if (y < 32) 0xFFC85028.toInt() else 0xFF145A32.toInt())
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theCoverScreen() {
        name = "cover"
        open(44, 391f, 960f, 2.5f)
        val ways = listOf(
            blurs("lyrics open") { motion.toggleLyrics() }, blurs("lyrics close") { motion.toggleLyrics() },
            blurs("lyrics open 2") { motion.toggleLyrics() },
            blurs("queue up") { motion.toggleSheet() }, blurs("queue down") { motion.toggleSheet() },
            blurs("player down") { motion.run(motion.open, 0f) }, blurs("player up") { motion.run(motion.open, 1f) },
            blurs("lyrics close 2") { motion.toggleLyrics() })
        assertEquals("nothing is blurred while it moves\n$said", 0, ways.sum())
    }

    @Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-320dpi")
    @Test fun theSplitAndTheWholeWindow() {
        name = "split"
        open(44, 933f, 704f, 2f)
        val ways = listOf(
            blurs("lyrics open") { motion.toggleLyrics() },
            blurs("to the whole window") { motion.run(motion.expand, 1f) }, blurs("back to the split") { motion.run(motion.expand, 0f) },
            blurs("lyrics close") { motion.toggleLyrics() })
        assertEquals("nothing is blurred while it moves\n$said", 0, ways.sum())
    }

    /** Another song while the lyrics are open, its page not made ahead (a quick skip), and the split's ways with no page at all: none is blurred by a drawing. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun noDrawingBlursWhereNoneIsReady() = unready(391f, 960f, 2.5f, split = false)

    @Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-320dpi")
    @Test fun noDrawingBlursWhereNoneIsReadySplit() = unready(933f, 704f, 2f, split = true)

    private fun unready(w: Float, h: Float, density: Float, split: Boolean) {
        name = if (split) "unready_split" else "unready"
        pattern = true
        open(44, w, h, density)
        // (the other styles' masks need a GPU)
        com.oneuibook.siren.next.settings.Looks.setArtChange(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), false, ArtChange.Style.FADE)
        com.oneuibook.siren.next.settings.Looks.setArtChange(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), true, ArtChange.Style.FADE)
        val wrong = ArrayList<String>()
        fun way(what: String, run: () -> Unit) {
            rest()
            com.oneuibook.siren.next.look.Poured.clear(); Stage.pouredHere.set(0)
            val softs = com.oneuibook.siren.next.look.Softs; softs.clear(); softs.reset()
            val bare0 = Stage.pouredBare.get(); var bare = bare0; val late = Stage.pouredLate.get(); val without = ArrayList<String>()
            run()
            repeat(70) { f ->
                step(); Thread.sleep(4); draw()
                if (Stage.pouredBare.get() != bare) without += "$f(${Stage.pouredBare.get() - bare})"
                bare = Stage.pouredBare.get()
            }
            settle(60)
            val wasBare = Stage.pouredBare.get() - bare0
            println("PouredAheadTest $name $what: ${Stage.pouredHere.get()} blurred while drawing, ${Stage.pouredLate.get() - late} late, frames with none there $without")
            // (a few ms on the worker: one or two drawings at the start of the way, where the page is all but unseen)
            if (wasBare > 4) wrong += "$what: $wasBare drawings with no page at all"
            if (softs.here != 0) wrong += "$what: ${softs.here} of the cover's other blurs on the main thread"
            if (Stage.pouredHere.get() != 0) wrong += "$what: ${Stage.pouredHere.get()}"
        }
        way("lyrics open") { motion.toggleLyrics() }
        if (split) { way("to the whole window") { motion.run(motion.expand, 1f) }; way("to the split") { motion.run(motion.expand, 0f) } }
        else { way("queue up") { motion.toggleSheet() }; way("queue down") { motion.toggleSheet() } }
        way("player down") { motion.run(motion.open, 0f) }
        way("player up") { motion.run(motion.open, 1f) }
        way("the next song") { another(45) }
        way("lyrics close") { motion.toggleLyrics() }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Another song with a picture of its own. */
    private fun another(n: Int) {
        app.store.update { s -> s.copy(track = s.track!!.copy(id = com.oneuibook.siren.next.state.TrackId("spotify:keep$n"), title = "곡 $n", artUrl = "https://example.invalid/k$n.png")) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
    }
}
