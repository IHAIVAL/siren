package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Looper
import android.view.MotionEvent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** MusicBackgroundEffect: blur, multi-radial glow and tint as separate layers behind the player (user brief 2026-12-02). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MusicBackgroundEffectTest {
    private val savedDensity = Ui.density
    private val savedDark = Ui.dark

    @Before fun setUp() {
        Ui.density = 2.625f
        Ui.dark = true
        BlurBitmapCache.clear()
        MusicBackgroundEffect.inline = true
    }

    @After fun restore() {
        Ui.density = savedDensity; Ui.dark = savedDark
        MusicBackgroundEffect.inline = false
        BlurBitmapCache.clear()
    }

    /** A cover like the reference's: mint at the top, green, lime and a teal corner. */
    private fun greenCover(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, 300f, intArrayOf(0xFF7FD8C0.toInt(), 0xFF22A050.toInt(), 0xFF0E8A2E.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 300f, 300f, p)
        p.shader = RadialGradient(260f, 240f, 120f, 0xFF9AD860.toInt(), 0x009AD860, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 300f, 300f, p)
        p.shader = RadialGradient(60f, 40f, 110f, 0xFF20C8C0.toInt(), 0x0020C8C0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 300f, 300f, p)
        return b
    }

    private fun sunsetCover(): Bitmap {
        val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 300f, 300f, intArrayOf(0xFF2A3E9A.toInt(), 0xFF8A4A60.toInt(), 0xFFE07020.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 300f, 300f, p)
        p.shader = null
        p.color = 0xFFE8C878.toInt()
        c.drawCircle(160f, 120f, 60f, p)
        return b
    }

    private fun flat(col: Int): Bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(col) }

    private fun hue(c: Int): Float { val h = FloatArray(3); Color.colorToHSV(c, h); return h[0] }
    private fun sat(c: Int): Float { val h = FloatArray(3); Color.colorToHSV(c, h); return h[1] }

    @Test fun colorsComeFromTheCoverAndDoNotRepeat() {
        val e = AlbumColorExtractor.extract(greenCover())
        for ((name, c) in listOf("primary" to e.primary, "secondary" to e.secondary, "accent" to e.accent)) {
            // the cover's colours lie between lime (~90°) and teal (~180°): nothing from outside them
            assertTrue("$name ${Integer.toHexString(c)} is one of the cover's hues", hue(c) in 70f..190f)
        }
        assertTrue("secondary differs from primary", AlbumColorExtractor.dist(e.primary, e.secondary) >= AlbumColorExtractor.MIN_RGB_APART)
        assertTrue("accent differs from both", AlbumColorExtractor.dist(e.accent, e.primary) >= AlbumColorExtractor.MIN_RGB_APART - 1
                && AlbumColorExtractor.dist(e.accent, e.secondary) >= AlbumColorExtractor.MIN_RGB_APART - 1)
        // another cover gives other colours (none forced on every album)
        val s = AlbumColorExtractor.extract(sunsetCover())
        assertTrue("sunset primary is not green (${Integer.toHexString(s.primary)})", hue(s.primary) !in 70f..190f)
        // a grey cover stays grey; a black one is lifted, a white one lowered
        val g = AlbumColorExtractor.extract(flat(0xFF808080.toInt()))
        assertTrue("grey stays grey", sat(g.primary) < 0.15f && sat(g.secondary) < 0.15f && sat(g.accent) < 0.15f)
        val hsv = FloatArray(3)
        Color.colorToHSV(AlbumColorExtractor.extract(flat(0xFF000000.toInt())).primary, hsv)
        assertTrue("black lifted", hsv[2] >= AlbumColorExtractor.MIN_V - 0.01f)
        Color.colorToHSV(AlbumColorExtractor.extract(flat(0xFFFFFFFF.toInt())).primary, hsv)
        assertTrue("white lowered", hsv[2] <= AlbumColorExtractor.MAX_V + 0.01f)
        // an over-saturated colour is calmed
        Color.colorToHSV(AlbumColorExtractor.extract(flat(0xFFFF0000.toInt())).primary, hsv)
        assertTrue("saturation limited", hsv[1] <= AlbumColorExtractor.MAX_S + 0.01f)
    }

    @Test fun blurCoversTheScreenAndLeavesTheCoverAlone() {
        val cover = greenCover()
        val before = cover.copy(Bitmap.Config.ARGB_8888, false)
        val s = MusicBackgroundEffect.build("a", cover, 1080, 2340, Ui.density, true)
        assertTrue("the cover itself is not blurred or changed", cover.sameAs(before))
        val blurred = s.blurredArtwork!!
        // cropped to the screen's shape (tall), small
        assertEquals("blur has the screen's shape", 1080f / 2340f, blurred.width / blurred.height.toFloat(), 0.04f)
        assertTrue("blur is small", maxOf(blurred.width, blurred.height) <= AlbumBlurGenerator.WORK_PX)
        val out = render(s, 1080, 2340, MusicBackgroundRenderer(true, false, false))
        for (y in intArrayOf(0, 1170, 2339)) for (x in intArrayOf(0, 540, 1079)) {
            assertEquals("blur fills the screen at $x,$y", 255, Color.alpha(out.getPixel(x, y)))
        }
        // smooth: neighbouring pixels close everywhere along a column (no blocks, no lines)
        for (y in 1 until 2340) {
            val a = out.getPixel(540, y - 1); val b = out.getPixel(540, y)
            assertTrue("smooth at y=$y", Math.abs(Color.green(a) - Color.green(b)) <= 4)
        }
    }

    @Test fun layersAreSeparateAndGlowNeverHidesTheBlur() {
        val s = MusicBackgroundEffect.build("a", sunsetCover(), 1080, 2340, Ui.density, true)
        val blurOnly = render(s, 1080, 2340, MusicBackgroundRenderer(true, false, false))
        val glowOnly = render(s, 1080, 2340, MusicBackgroundRenderer(false, true, false))
        val both = render(s, 1080, 2340, MusicBackgroundRenderer(true, true, false))
        val all = render(s, 1080, 2340, MusicBackgroundRenderer(true, true, true))
        assertEquals("three glows in the config", 3, s.glowConfig.portrait.size)
        assertEquals("three glows wide too", 3, s.glowConfig.landscape.size)
        assertFalse("wide glows are placed for the wide shape", s.glowConfig.portrait == s.glowConfig.landscape)
        var changedByGlow = 0
        var changedByTint = 0
        var blurShows = 0
        for (y in 0 until 2340 step 117) for (x in 0 until 1080 step 108) {
            val b = blurOnly.getPixel(x, y); val g = both.getPixel(x, y)
            if (b != g) changedByGlow++
            if (all.getPixel(x, y) != g) changedByTint++
            // the glow is see-through: with the blur under it the picture is not what the glow gives alone
            if (glowOnly.getPixel(x, y) != g) blurShows++
        }
        assertTrue("glow changes the picture", changedByGlow > 50)
        assertTrue("tint changes the picture", changedByTint > 50)
        assertTrue("the blur shows through the glow", blurShows > 50)
        val maxA = maxOf(GlowGradientGenerator.PRIMARY_ALPHA, GlowGradientGenerator.SECONDARY_ALPHA, GlowGradientGenerator.ACCENT_ALPHA)
        assertTrue("no glow is opaque: the blur always shows", maxA <= 0.65f)
    }

    @Test fun tintKeepsWhiteReadableOnALightCover() {
        val s = MusicBackgroundEffect.build("w", flat(0xFFF4F4EE.toInt()), 1080, 2340, Ui.density, true)
        val out = render(s, 1080, 2340, MusicBackgroundRenderer())
        for ((i, t) in BackgroundTintLayer.STOPS.withIndex()) {
            val y = (t * 2339).toInt()
            val c = out.getPixel(540, y)
            val l = Backdrops.lum(Color.red(c), Color.green(c), Color.blue(c))
            assertTrue("band $i luminance $l under ${BackgroundTintLayer.MAX_LUM_DARK[i] + 0.03}", l <= BackgroundTintLayer.MAX_LUM_DARK[i] + 0.03)
        }
        // a dark cover gets (almost) no tint
        val d = MusicBackgroundEffect.build("d", flat(0xFF101830.toInt()), 1080, 2340, Ui.density, true)
        assertTrue("dark cover: light tint", d.tint.alphas.all { it <= 0.2f })
        // the light theme allows a brighter background than the dark one
        val l = MusicBackgroundEffect.build("w", flat(0xFFF4F4EE.toInt()), 1080, 2340, Ui.density, false)
        assertTrue("light theme tints less", l.tint.alphas.last() < s.tint.alphas.last())
    }

    @Test fun cacheIsReusedForTheSameCover() {
        val cover = greenCover()
        MusicBackgroundEffect.build("a", cover, 1080, 2340, Ui.density, true)
        assertEquals(1, BlurBitmapCache.blurBuilds)
        assertEquals(1, BlurBitmapCache.colorBuilds)
        // the same picture in another bitmap (another song of the album): nothing made again
        val again = MusicBackgroundEffect.cached("b", cover.copy(Bitmap.Config.ARGB_8888, false), 1080, 2340, Ui.density, true)
        assertNotNull("the same cover is ready at once", again)
        assertEquals("for the new song", "b", again!!.trackId)
        assertEquals(1, BlurBitmapCache.blurBuilds)
        // another size (unfolded): a new blur, the same colours
        MusicBackgroundEffect.build("a", cover, 2176, 1812, Ui.density, true)
        assertEquals(2, BlurBitmapCache.blurBuilds)
        assertEquals("colours are kept by cover, not size", 1, BlurBitmapCache.colorBuilds)
        assertTrue("held bytes are bounded", BlurBitmapCache.blurBytesUsed() <= BlurBitmapCache.blurBytes)
    }

    @Test fun onlyTheLastSongOfAQuickRunIsShown() {
        var frames = 0
        val t = BackgroundTransition { frames++ }
        val states = listOf("A", "B", "C", "D").map { MusicBackgroundEffect.build(it, flat(Color.rgb(it[0].code * 2, 60, 90)), 400, 800, 1f, true) }
        val ids = states.map { t.begin() }
        // the answers come back out of order: B, D, A, C
        assertFalse("B is stale", t.show(states[1], ids[1]))
        assertTrue("D is the newest", t.show(states[3], ids[3], animate = false))
        assertFalse("A is stale", t.show(states[0], ids[0]))
        assertFalse("C is stale", t.show(states[2], ids[2]))
        assertEquals("D on screen", "D", t.current!!.trackId)
        assertNull("nothing of the others left", t.previous)
        assertEquals(BackgroundTransition.DEFAULT_MS, t.durationMs)
    }

    @Test fun crossFadeKeepsTheOldBackgroundUntilTheNewOneIsReady() {
        MusicBackgroundEffect.inline = false
        val app = RuntimeEnvironment.getApplication()
        val v = MusicBackgroundView(app)
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(400, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(800, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 400, 800)
        v.setTrack("A", sunsetCover())
        waitFor { v.transition.current != null }
        v.transition.finish()
        assertEquals("A", v.transition.current!!.trackId)
        v.transition.durationMs = 60_000   // (the fade must still be running when it is looked at)
        v.setTrack("B", greenCover())
        // not ready yet: A stays
        assertEquals("A stays until B is ready", "A", v.transition.current!!.trackId)
        waitFor { v.transition.current?.trackId == "B" }
        v.transition.finish()
        assertNull(v.transition.previous)
        // the fade itself: the old background is drawn under the new one while it runs
        val seen = ArrayList<String?>()
        lateinit var t: BackgroundTransition
        t = BackgroundTransition { seen.add(t.previous?.trackId) }
        t.show(MusicBackgroundEffect.build("A", sunsetCover(), 400, 800, 1f, true), t.begin(), animate = false)
        t.show(MusicBackgroundEffect.build("B", greenCover(), 400, 800, 1f, true), t.begin())
        assertTrue("A under B during the fade ($seen)", seen.contains("A"))
        t.finish()
        assertEquals("B", t.current!!.trackId)
    }

    @Test fun backgroundNeverTakesTouches() {
        val v = MusicBackgroundView(RuntimeEnvironment.getApplication())
        assertFalse(v.isClickable)
        assertFalse(v.isFocusable)
        val e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        assertFalse("touches go through", v.dispatchTouchEvent(e))
        e.recycle()
    }

    /** Pictures for the comparison with the reference (build/outputs/ui-screens/bgfx_*.png). */
    @Test fun previews() {
        val dir = System.getProperty("prism.output")?.let { File(it) } ?: return
        dir.mkdirs()
        val covers = mutableListOf("green" to greenCover(), "sunset" to sunsetCover(), "white" to flat(0xFFF2F0EA.toInt()))
        System.getenv("SIREN_BG_COVER")?.let { p -> BitmapFactory.decodeFile(p)?.let { covers.add(0, "ref" to it) } }
        // cover screen upright, cover screen on its side, unfolded on its side, unfolded upright (px at 2.625)
        val sizes = listOf("port" to (1080 to 2340), "land" to (2340 to 1080), "main_land" to (2176 to 1812), "main_port" to (1812 to 2176))
        for (dark in listOf(true, false)) for ((name, cover) in covers) for ((sn, wh) in sizes) {
            val (w, h) = wh
            val s = MusicBackgroundEffect.build(name, cover, w, h, Ui.density, dark)
            if (sn == "port") println("bgfx $name dark=$dark colours " + listOf(s.colors.primary, s.colors.secondary, s.colors.accent, s.colors.background)
                .joinToString { Integer.toHexString(it) } + " tint " + s.tint.alphas.joinToString())
            val out = render(s, w, h, MusicBackgroundRenderer())
            // the sharp cover where a player would put it, to judge the colour around it
            val c = Canvas(out)
            val side = if (w < h) w * 0.58f else h * 0.55f
            val l = if (w < h) (w - side) / 2f else w * 0.08f
            val t = if (w < h) h * 0.15f else (h - side) / 2f
            c.drawBitmap(cover, null, RectF(l, t, l + side, t + side), Paint(Paint.FILTER_BITMAP_FLAG))
            FileOutputStream(File(dir, "bgfx_${name}_${sn}_${if (dark) "dark" else "light"}.png")).use {
                Bitmap.createScaledBitmap(out, w / 2, h / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    private fun render(s: BackgroundState, w: Int, h: Int, r: MusicBackgroundRenderer): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.eraseColor(0xFF000000.toInt())
        r.draw(Canvas(out), RectF(0f, 0f, w.toFloat(), h.toFloat()), s)
        return out
    }

    private fun waitFor(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 5000
        while (!cond() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(5)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("timed out", cond())
    }
}
