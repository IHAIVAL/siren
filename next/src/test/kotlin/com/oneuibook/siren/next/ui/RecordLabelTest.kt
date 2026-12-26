package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.oneuibook.siren.next.art.Art
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.look.MusicBackgroundEffect
import com.oneuibook.siren.next.look.RecordDisc
import com.oneuibook.siren.next.look.Stage
import com.oneuibook.siren.next.settings.Looks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.hypot

/** The label that turns in a layer of its own ([RecordLabel]) lies where the stage has the record, at rest and on every way. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecordLabelTest {
    private val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("record_label", Context.MODE_PRIVATE)
    @Before fun atOnce() { Frames.pace(); Stage.inline = true; MusicBackgroundEffect.inline = true; RecordDisc.inline = true; Looks.setCoverLook(prefs, CoverLook.LP) }
    @After fun back() { Stage.inline = false; MusicBackgroundEffect.inline = false; RecordDisc.inline = false; Looks.setCoverLook(prefs, CoverLook.FULL) }

    /** Rings of two colours: a pixel off its place shows on both sides of each. */
    private val cover = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888).apply {
        for (y in 0 until 320) for (x in 0 until 320) setPixel(x, y, if ((hypot(x - 159.5f, y - 159.5f) / 40f).toInt() % 2 == 0) Color.rgb(250, 220, 90) else Color.rgb(40, 60, 190))
    }

    private class Case(val name: String, val at: LBox, val now: StageNow)

    @Config(sdk = [35], qualifiers = "ko-w400dp-h800dp-xhdpi")
    @Test fun itLiesWhereTheRecordIs() {
        val art = Art(cover, CoverPalette.pick(CoverPalette.corners(cover)))
        val cases = listOf(
            Case("the phone at rest", LBox(0f, 0f, 400f, 430f), StageNow(inset = 30f, look = 1f)),
            Case("held, a little up", LBox(0f, 0f, 400f, 430f), StageNow(inset = 30f, look = 1f, lift = 6f)),
            Case("on its way from the bar", LBox(12.3f, 341.7f, 251.9f, 581.2f), StageNow(inset = 30f, look = 0.7f)),
            Case("to the lyrics", LBox(7.5f, 21.25f, 160.4f, 176.1f), StageNow(inset = 30f, look = 0.5f, mirror = 0.5f)),
            Case("beside the pages, a low place", LBox(40f, 0f, 380f, 210.5f), StageNow(look = 1f)),
            Case("fading out for a clip", LBox(0f, 0f, 400f, 430f), StageNow(inset = 30f, look = 1f, coverK = 0.4f)),
        )
        var case by mutableStateOf(cases[0]); var apart by mutableStateOf(true)
        val ctl = Robolectric.buildActivity(ComponentActivity::class.java).setup(); val act = ctl.get()
        act.setContent {
            val turns = remember { Turntable() }
            Box(Modifier.fillMaxSize()) { CoverStage(art, { case.at }, { case.now }, turns = if (apart) turns else null) }
        }
        // (as the screen draws it, with a layer's strength and place in one: into a plain picture Compose cuts a faint layer to where it is not)
        val hand = HandlerThread("copy").apply { start() }
        fun shot(): Bitmap {
            Frames.run(200)
            val out = Bitmap.createBitmap(800, 1600, Bitmap.Config.ARGB_8888)
            var came = -1
            PixelCopy.request(act.window, out, { came = it }, Handler(hand.looper))
            Frames.run(64); shadowOf(hand.looper).idle()
            assertEquals("copied", PixelCopy.SUCCESS, came)
            return out
        }
        val wrong = ArrayList<String>()
        for (c in cases) {
            case = c
            apart = true; val layer = shot(); apart = false; val one = shot()
            var off = 0; var most = 0; var label = 0
            // (what is light, the outermost of it: the label's edges)
            val ends = Array(2) { intArrayOf(9999, 9999, -1, -1) }
            for (y in 0 until 1600) for (x in 0 until 800) {
                val a = layer.getPixel(x, y); val b = one.getPixel(x, y)
                for ((i, p) in listOf(a, b).withIndex()) if (Color.red(p) > 110 && Color.blue(p) < Color.red(p) - 40) ends[i].let { e ->
                    e[0] = minOf(e[0], x); e[1] = minOf(e[1], y); e[2] = maxOf(e[2], x); e[3] = maxOf(e[3], y) }
                val d = maxOf(abs(Color.red(a) - Color.red(b)), abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b)))
                if (d > 40) off++
                most = maxOf(most, d)
                if (Color.red(b) > 120 && Color.blue(b) < Color.red(b) - 60) label++
            }
            val line = "${c.name}: $off points off, at most $most, $label of the label's, ${ends[0].toList()} for ${ends[1].toList()}"
            println("RecordLabelTest $line")
            // (its rings are some thousand points of edge, read from the cover's next size: a pixel's step would show at every one)
            if (label < 1000 || off > label / 40 || ends[0].zip(ends[1]).any { (x, y) -> abs(x - y) > 1 }) wrong += line
        }
        hand.quit(); ctl.pause().stop().destroy()
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
