package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.AudioManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.playback.PlayerVolume
import com.oneuibook.siren.next.spotify.deviceOf
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** 3.6.4 (user 12-20 "플레이어에 음량바 넣을수 있는 옵션"): the volume bar draws the level and sets the phone's or the Connect device's volume. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class VolumeBarTest {
    private val ground = 0xFF202838.toInt()
    private val state = PlayerState(
        track = Track(TrackId("spotify:abc"), "Shooting Star", "Some Artist", durationMs = 214_000),
        palette = Palette(0xFF101010.toInt(), listOf(0xFFE04050.toInt()), corners = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt(), 0xFF8040A0.toInt(), 0xFFE0A030.toInt())),
        playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
        output = OutputDevice.THIS_PHONE,
    )
    private val accent = Color(0xFF20E040)

    private fun shot(level: Float): Triple<Bitmap, Float, PlateauRows.Rows> {
        val w = 395f
        val form = PlateauRows.Form(h = PlateauRows.FULL_H + Classic.VOL_ROW, volume = true)
        val rows = PlateauRows.of(w, 0f, form)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val actions = object : PlateauActions {
            override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
            override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
            override fun output() {}
            override fun volume() = level
        }
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color(ground))) {
                Plateau(state, LBox(8f, 8f, 8f + w, 8f + rows.height), 0f, form, OutputLabel("Buds", Glyph.EARBUDS), actions,
                    true, face = false, accent = accent)
            }
        }
        ShadowLooper.idleMainLooper()
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(((w + 16) * d).toInt(), ((rows.height + 16) * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        return Triple(bmp, d, rows)
    }

    private fun green(c: Int) = (c shr 8 and 255) > 150 && (c shr 16 and 255) < 120

    @Test fun theBarShowsTheLevel() {
        val (bmp, d, rows) = shot(0.5f)
        val v = PlateauRows.widen(rows, 395f, 1f)[Part.VOLUME].box
        val l = v.l + VOLUME_LINE_IN; val r = v.r - VOLUME_LINE_IN
        val y = ((v.cy + 8f) * d).toInt()
        fun at(k: Float) = bmp.getPixel(((l + (r - l) * k + 8f) * d).toInt(), y)
        assertTrue("played part in the accent", green(at(0.25f)))
        assertTrue("the rest not", !green(at(0.75f)))
        val (none, _, _) = shot(-1f)
        assertTrue("no level: no accent", !green(none.getPixel(((l + (r - l) * 0.25f + 8f) * d).toInt(), y)))
    }

    @Test fun thePhonesVolumeAndTheConnectDevices() {
        val c = RuntimeEnvironment.getApplication()
        val am = c.getSystemService(AudioManager::class.java)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        PlayerVolume.set(c, OutputDevice.THIS_PHONE, 0.5f, true) { _, _ -> error("not remote") }
        assertEquals(Math.round(0.5f * max), am.getStreamVolume(AudioManager.STREAM_MUSIC))
        assertEquals(Math.round(0.5f * max) / max.toFloat(), PlayerVolume.level(c, OutputDevice.THIS_PHONE, -1), 0.001f)
        val tv = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT, "TV")
        var sent = -1
        PlayerVolume.set(c, tv, 0.3f, true) { p, done -> assertTrue(done); sent = p }
        assertEquals(30, sent)
        assertEquals(0.42f, PlayerVolume.level(c, tv, 42), 0.001f)
        assertEquals(-1f, PlayerVolume.level(c, tv, -1), 0f)
        val siren = OutputDevice("s", "Siren", OutputDevice.Kind.SIREN)
        assertEquals("one that does not say how loud it is", -1f, PlayerVolume.level(c, siren, 50), 0f)
        assertEquals(0.55f, PlayerVolume.level(c, siren, 50, told = 55), 0.001f)
        PlayerVolume.set(c, siren, 0.2f, true, setTold = { sent = it }) { _, _ -> error("not Spotify's") }
        assertEquals(20, sent)
        assertEquals("the phone's own stays", Math.round(0.5f * max), am.getStreamVolume(AudioManager.STREAM_MUSIC))
        // (Spotify's device object: volume_percent, or null where it takes none)
        assertEquals(64, deviceOf(JSONObject("""{"id":"a","name":"TV","type":"TV","volume_percent":64}"""))!!.volume)
        assertEquals(-1, deviceOf(JSONObject("""{"id":"a","name":"TV","type":"TV","volume_percent":null}"""))!!.volume)
        assertEquals("one that takes none from afar says so", -1, deviceOf(JSONObject("""{"id":"a","name":"Phone","type":"Smartphone","volume_percent":64,"supports_volume":false}"""))!!.volume)
        assertEquals(64, deviceOf(JSONObject("""{"id":"a","name":"TV","type":"TV","volume_percent":64,"supports_volume":true}"""))!!.volume)
    }
}
