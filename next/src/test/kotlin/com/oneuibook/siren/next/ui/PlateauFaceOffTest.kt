package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Palette
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Now-playing bar §3 (user's cards 12-20 02:40 KST "가: 판만 끔" and 02:55 KST "바의 판도 같이 끔"): one switch takes the
 * plateau's and the 재생 중 strip's surface away; their rows stay drawn where they were, over what is behind them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlateauFaceOffTest {
    private val ground = 0xFF202838.toInt()
    private val state = PlayerState(
        track = Track(TrackId("spotify:abc"), "Shooting Star", "Some Artist", durationMs = 214_000),
        palette = Palette(0xFF101010.toInt(), listOf(0xFFE04050.toInt()), corners = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt(), 0xFF8040A0.toInt(), 0xFFE0A030.toInt())),
        playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000),
        output = OutputDevice.THIS_PHONE,
    )
    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
        override fun output() {}
    }
    private val w = 395f
    private val stripH = 72f

    @After fun back() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("face_test", android.content.Context.MODE_PRIVATE)
        Looks.set(p, Looks.PLATEAU_FACE, Looks.PLATEAU_FACE_DEFAULT)
        Looks.set(p, Looks.RAINBOW, Looks.RAINBOW_DEFAULT)
    }

    private fun shot(face: Boolean, dark: Boolean = true, accent: Color = Color(0xFFE92D44), st: PlayerState = state, glow: Boolean = true): Pair<Bitmap, Float> {
        val h = PlateauRows.FULL_H
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.fillMaxSize().background(Color(ground))) {
                Plateau(st, LBox(8f, 8f, 8f + w, 8f + h), 0f, PlateauRows.Form(), OutputLabel("Galaxy Buds3 Pro", Glyph.EARBUDS), none,
                    null, dark, face = face, accent = accent, glow = glow)
                NowStrip(LBox(8f, 8f + h + 12f, 8f + w, 8f + h + 12f + stripH), alpha = 1f, wide = 0f, sheet = 0f, art = null,
                    from = "Playing from", name = "Mix", output = OutputLabel("Buds", Glyph.EARBUDS), dark = dark, onTap = {}, onOutput = {},
                    face = face)
            }
        }
        ShadowLooper.idleMainLooper()
        val d = act.resources.displayMetrics.density
        val bmp = Bitmap.createBitmap(((w + 16) * d).toInt(), ((h + 12f + stripH + 16) * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(bmp))
        return bmp to d
    }

    /**
     * 3.6.3 (user 12-20 "플래토 안에 앨범커버 글로우를 토글로 만들자"): the face's cover lights have their own switch, on at
     * first; off, the face is one plain colour (the top left, red light, and the top right, blue, alike), still a card.
     */
    @Test fun theGlowHasItsOwnSwitch() {
        fun px(b: Pair<Bitmap, Float>, x: Float, y: Float) = b.first.getPixel(((x + 8f) * b.second).toInt(), ((y + 8f) * b.second).toInt())
        fun diff(a: Int, c: Int) = maxOf(kotlin.math.abs((a shr 16 and 255) - (c shr 16 and 255)), kotlin.math.abs((a shr 8 and 255) - (c shr 8 and 255)),
            kotlin.math.abs((a and 255) - (c and 255)))
        for (dark in listOf(true, false)) {
            val lit = shot(face = true, dark = dark)
            val plain = shot(face = true, dark = dark, glow = false)
            val l = 20f; val r = w - 90f; val y = 5f
            assertTrue("dark=$dark: the lights differ across the face", diff(px(lit, l, y), px(lit, r, y)) > 12)
            assertTrue("dark=$dark: plain without them", diff(px(plain, l, y), px(plain, r, y)) <= 2)
            // (the light card over the dark ground; the dark one is near its colour)
            if (!dark) assertTrue("still a card over the ground", diff(px(plain, l, y), ground) > 12)
        }
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("face_test", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Looks.load(prefs)
        assertTrue(Looks.plateauGlow)
        Looks.set(prefs, Looks.PLATEAU_GLOW, false)
        Looks.load(prefs)
        assertFalse(Looks.plateauGlow)
        prefs.edit().clear().commit()
        Looks.load(prefs)
    }

    /** The first and last rows (dp, the card's) with white ink in [l]–[r] × [t]–[b] (the card's dp). */
    private fun inkRows(b: Pair<Bitmap, Float>, l: Float, r: Float, t: Float, bt: Float): Pair<Float, Float>? {
        val (bmp, d) = b
        var first = -1; var last = -1
        for (y in ((t + 8f) * d).toInt() until ((bt + 8f) * d).toInt()) {
            if (y !in 0 until bmp.height) continue
            var ink = false
            for (x in ((l + 8f) * d).toInt() until ((r + 8f) * d).toInt()) {
                if (x !in 0 until bmp.width) continue
                val c = bmp.getPixel(x, y)
                if ((c shr 16 and 255) > 230 && (c shr 8 and 255) > 230 && (c and 255) > 230) { ink = true; break }
            }
            if (ink) { if (first < 0) first = y; last = y }
        }
        return if (first < 0) null else (first / d - 8f) to ((last + 1) / d - 8f)
    }

    /**
     * 3.6.0 (user 12-20 "제목줄이랑 위아래도 안맞지 않나?" and "플래토 끄면 좌우폭 더 넓게 써도 되지 않나"): with the face off
     * the rows reach 8dp inside the card (16dp from the pane's edge), ＋'s ink still ending on the bar's right end; ＋ stands
     * on the middle of the title's capitals (within 1dp), a title with Japanese in it too.
     */
    @Test fun offTheRowsReachWiderAndPlusStandsOnTheTitlesLetters() {
        val rows = PlateauRows.widen(PlateauRows.of(w, 0f), w, 1f)
        assertEquals(PlateauRows.BARE_SIDE, rows[Part.BAR].box.l, 0.01f)
        assertEquals(w - PlateauRows.BARE_SIDE, rows[Part.BAR].box.r, 0.01f)
        for (title in listOf("HOOTING STAR", "HELLO 夜に駆ける")) {
            val b = shot(face = false, st = state.copy(track = state.track!!.copy(title = title)))
            val t = rows[Part.TITLE].box
            val p = rows[Part.ACTIONS].box
            // (the first capital, H: no stroke above or under the capitals' line)
            val cap = inkRows(b, t.l, t.l + 10f, t.t - 4f, t.b + 4f)
            val plus = inkRows(b, p.l, p.r, p.t - 6f, p.b + 6f)
            assertTrue("$title: ink found ($cap, $plus)", cap != null && plus != null)
            val capMid = (cap!!.first + cap.second) / 2f
            val plusMid = (plus!!.first + plus.second) / 2f
            assertEquals("$title: ＋ on the letters' middle (H $cap, ＋ $plus)", capMid, plusMid, 1f)
            // (the text starts at the wider line)
            val left = inkRows(b, 0f, PlateauRows.BARE_SIDE + 3f, t.t, t.b)
            assertTrue("$title: the title starts at the wider line", left != null)
        }
    }

    /** The colour at ([x], [y]) dp in the window. */
    private fun at(b: Pair<Bitmap, Float>, x: Float, y: Float) = b.first.getPixel((x * b.second).toInt(), (y * b.second).toInt())

    private fun bright(b: Pair<Bitmap, Float>, part: LBox): Int {
        var n = 0
        val (bmp, d) = b
        for (y in ((part.t + 8f) * d).toInt() until ((part.b + 8f) * d).toInt()) for (x in ((part.l + 8f) * d).toInt() until ((part.r + 8f) * d).toInt()) {
            if (x !in 0 until bmp.width || y !in 0 until bmp.height) continue
            val c = bmp.getPixel(x, y)
            if ((c shr 16 and 255) > 220 && (c shr 8 and 255) > 220 && (c and 255) > 220) n++
        }
        return n
    }

    @Test fun offTheSurfacesAreGoneAndTheRowsStay() {
        val on = shot(face = true)
        val off = shot(face = false)
        // (an empty spot of the card, left of the title's rows, and of the strip, under its top edge left of the grabber)
        // (3.6.0: off, the rows reach 8dp in, so the empty spot is 2dp in; it was 6)
        val cardSpot = 8f + 2f to 8f + 60f
        val stripSpot = 8f + w * 0.3f to 8f + PlateauRows.FULL_H + 12f + 3f
        assertNotEquals("the card's surface is drawn with the switch on", ground, at(on, cardSpot.first, cardSpot.second))
        assertNotEquals("the strip's glass too", ground, at(on, stripSpot.first, stripSpot.second))
        assertEquals("off: what is behind the card shows", ground, at(off, cardSpot.first, cardSpot.second))
        assertEquals("off: what is behind the strip shows", ground, at(off, stripSpot.first, stripSpot.second))
        val rows = PlateauRows.of(w, 0f)
        assertTrue("the title is still drawn", bright(off, rows[Part.TITLE].box) > 40)
        assertTrue("the play button is still drawn", bright(off, rows[Part.PLAY].box) > 40)
    }

    @Test fun offTheLightThemesInkIsWhite() {
        val off = shot(face = false, dark = false)
        assertTrue("the title in white over the mirror, not the light card's dark ink", bright(off, PlateauRows.of(w, 0f)[Part.TITLE].box) > 40)
    }

    /**
     * 3.6.0 item 1 (user 12-20 "재생바 색도 포인트 색 쫓아가게"): the bar's played part is the accent it is given, with the
     * face on and off; and the player's accent for each key of Settings > 화면 > 강조 색상, "album" on the dark ground
     * (white letters) when the face is off, even in the light theme.
     */
    @Test fun theBarsPlayedPartIsTheAccent() {
        val bar = PlateauRows.of(w, 0f)[Part.BAR].box
        val x = 8f + bar.l + bar.w * 0.12f
        val y = 8f + bar.cy
        for (face in listOf(true, false)) for (c in listOf(0xFF387AFF.toInt(), 0xFF28B457.toInt())) {
            val px = at(shot(face, accent = Color(c)), x, y)
            for (sh in listOf(16, 8, 0)) assertEquals("face=$face ${Integer.toHexString(c)} channel $sh", (c shr sh and 255).toFloat(), (px shr sh and 255).toFloat(), 6f)
        }
        val app = RuntimeEnvironment.getApplication()
        val prefs = com.oneuibook.siren.next.settings.AppPrefs(app.getSharedPreferences("accent_test", android.content.Context.MODE_PRIVATE))
        val keys = com.oneuibook.siren.next.settings.AppPrefs.KEYS
        for ((i, k) in keys.withIndex()) {
            val fixed = com.oneuibook.siren.next.settings.AppPrefs.COLORS[i]
            if (fixed != 0) assertEquals(k, Color(fixed), PlayerAccent.of(app, prefs, k, face = false, themeDark = false, cover = 0))
        }
        val cover = 0xFFF0E8A0.toInt()
        val fit = com.oneuibook.siren.next.settings.AccentFit
        assertEquals("face off, light theme: the dark ground's album colour", Color(fit.fit(cover, true)),
            PlayerAccent.of(app, prefs, "album", face = false, themeDark = false, cover = cover))
        assertEquals("face on, light theme: the light face's", Color(fit.fit(cover, false)),
            PlayerAccent.of(app, prefs, "album", face = true, themeDark = false, cover = cover))
        assertNotEquals("album follows the cover", PlayerAccent.of(app, prefs, "album", false, true, cover),
            PlayerAccent.of(app, prefs, "album", false, true, 0xFF2040C0.toInt()))
    }

    /**
     * 3.6.0 item 5 (user 12-20 "꺼진 플래토를 더 다듬어서"): with the face off the faint inks come up (the artist line
     * brighter in the shot than with the face on, over the same ground), and the soft dark under the rows is there on a
     * bright cover only, never past [BareShade.MAX].
     */
    @Test fun offTheFaintInksComeUpAndTheShadeIsForBrightCoversOnly() {
        assertTrue(BareInk.ARTIST > 0.7f && BareInk.SMALL > 0.6f && BareInk.OFF > 0.38f)
        val artist = PlateauRows.of(w, 0f)[Part.ARTIST].box
        fun lit(b: Pair<Bitmap, Float>): Int {
            var n = 0
            val (bmp, d) = b
            for (y in ((artist.t + 8f) * d).toInt() until ((artist.b + 8f) * d).toInt()) for (x in ((artist.l + 8f) * d).toInt() until ((artist.r + 8f) * d).toInt()) {
                if (x !in 0 until bmp.width || y !in 0 until bmp.height) continue
                if ((bmp.getPixel(x, y) shr 8 and 255) > 190) n++
            }
            return n
        }
        assertTrue("the artist line brighter with the face off", lit(shot(face = false)) > 0)
        val bright = Palette(0xFFF0F0E0.toInt(), listOf(0xFFF0F0E0.toInt()), corners = List(4) { 0xFFF4F0E4.toInt() })
        val dark = Palette(0xFF101018.toInt(), listOf(0xFF181820.toInt()), corners = List(4) { 0xFF141420.toInt() })
        assertEquals(BareShade.MAX, BareShade.of(bright), 1e-3f)
        assertEquals(0f, BareShade.of(dark), 0f)
        val mid = BareShade.of(Palette(0xFF808080.toInt(), listOf(0xFF808080.toInt()), corners = List(4) { 0xFFA0A0A0.toInt() }))
        assertTrue("in between: $mid", mid > 0f && mid < BareShade.MAX)
    }

    /**
     * 3.6.0 item 9 (user 12-20 13:58 KST "무지개 음질표시 기본 설정으로. 플래토 끄기 기본 설정으로"): never switched, the face is
     * off and the rainbow quality on; a choice is kept. (Was: the face on at first.)
     */
    @Test fun theFaceIsOffAndTheRainbowOnAtFirstAndKept() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("face_test", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Looks.load(prefs)
        assertFalse(Looks.plateauFace)
        assertTrue(Looks.rainbow)
        Looks.set(prefs, Looks.PLATEAU_FACE, true)
        Looks.set(prefs, Looks.RAINBOW, false)
        Looks.load(prefs)
        assertTrue(Looks.plateauFace)
        assertFalse(Looks.rainbow)
        prefs.edit().clear().commit()
        Looks.load(prefs)
    }
}
