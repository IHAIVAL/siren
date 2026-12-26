package com.oneuibook.siren.next.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.StartPage
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.Haptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The letters the user chose ([Fonts]) and the small looks beside them (user 12-26 "폰트 커스텀 등등 소소한것도 추가"). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class FontsTest {
    private val ctx = RuntimeEnvironment.getApplication() as Context
    private val prefs = ctx.getSharedPreferences("fonts", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private val dir = File(ctx.filesDir, "fonts_test").apply { deleteRecursively() }

    @Before fun first() { Frames.pace(); Frames.fresh(); Fonts.load(prefs, dir) }
    /** (one object for the whole run: the next test's app has the device's font again) */
    @After fun last() { Fonts.reset(prefs); prefs.edit().clear().commit(); Looks.load(prefs); Haptics.trace = null }

    /** What the app does as a file is picked, waited for. */
    private fun take(slot: Fonts.Slot, name: String, bytes: ByteArray): Boolean {
        val job = CoroutineScope(Dispatchers.Unconfined).async { Fonts.take(prefs, slot, name) { bytes.inputStream() } }
        val until = System.currentTimeMillis() + 20_000
        while (!job.isCompleted && System.currentTimeMillis() < until) Thread.sleep(5)
        return job.getCompleted()
    }

    private val wide = TinyFont.of("AHWaeimn가", wide = 0.9f)

    private fun <T> shown(content: @Composable () -> T): Pair<T, ComponentActivity> {
        var got: T? = null
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Lettered { got = content() } }
        Frames.run(200)
        @Suppress("UNCHECKED_CAST")
        return (got as T) to act
    }

    /** How wide [text] is where a text names no font, or [family]; measured as the bars measure theirs. */
    private fun width(text: String, family: FontFamily? = null, weight: FontWeight = FontWeight.Normal): Int =
        shown { rememberTextMeasurer(0).measure(text, TextStyle(fontSize = 20.sp, fontFamily = family, fontWeight = weight)).size.width }.let { (w, act) -> act.finish(); w }

    private fun picture(content: @Composable () -> Unit): Bitmap = shown(content).let { (_, act) ->
        val v = act.window.decorView
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)); act.finish() }
    }

    @Test fun `at first nothing is put in the way of the device's font`() {
        assertTrue(Fonts.asAtFirst)
        assertNull(Fonts.made)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val seen = ArrayList<Any>()
        act.setContent {
            val out = LocalFontFamilyResolver.current to LocalDensity.current
            Lettered { seen.addAll(listOf(out.first, LocalFontFamilyResolver.current, out.second, LocalDensity.current)); OwnSizes { seen.add(LocalDensity.current) } }
        }
        Frames.run(100)
        assertSame(seen[0], seen[1]); assertSame(seen[2], seen[3]); assertSame(seen[2], seen[4])
        assertTrue("nothing kept", prefs.all.isEmpty())
    }

    @Test fun `the user's file draws what names no font, and the device what it lacks`() {
        val was = listOf("HHHH", "가", "나").associateWith(::width)
        val mono = width("HHHH", FontFamily.Monospace)
        val plain = picture { Column { BasicText("나나나", style = TextStyle(fontSize = 40.sp)) } }
        assertTrue(take(Fonts.Slot.APP, "My Font.ttf", wide))
        assertEquals(Fonts.FILE, Fonts.app)
        assertEquals("My Font.ttf", Fonts.fileName(Fonts.Slot.APP))
        assertNull(Fonts.trouble)
        assertEquals("boxes of 0.9 of 20 sp at 2 px", 4 * 36, width("HHHH"))
        assertEquals("bold too", 4 * 36, width("HHHH", weight = FontWeight.Bold))
        assertEquals("named Default as well", 4 * 36, width("HHHH", FontFamily.Default))
        assertNotEquals(was["HHHH"], width("HHHH"))
        assertEquals("a letter it lacks is the device's", was["나"], width("나"))
        assertEquals("one that names another keeps it", mono, width("HHHH", FontFamily.Monospace))
        // (as BasicText draws them: filled boxes, and the device's own letters, no empty box)
        val ink = { b: Bitmap -> IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }.count { it ushr 24 > 128 && it and 0xFFFFFF == 0 } }
        val boxes = ink(picture { BasicText("HH", style = TextStyle(fontSize = 40.sp)) })
        assertTrue("$boxes", boxes > 2 * 0.82 * 0.7 * 80 * 80 * 0.95)
        assertEquals("drawn as before", ink(plain), ink(picture { Column { BasicText("나나나", style = TextStyle(fontSize = 40.sp)) } }))
        // back at once
        Fonts.setApp(prefs, Fonts.SYSTEM)
        assertEquals(was["HHHH"], width("HHHH"))
        Fonts.load(prefs, dir)
        assertTrue("the file goes with the next start", dir.listFiles().orEmpty().isEmpty())
        assertNull(Fonts.fileName(Fonts.Slot.APP))
    }

    @Test fun `the lyrics have a font of their own, or the app's`() {
        assertTrue(take(Fonts.Slot.LYRICS, "a.ttf", wide))
        assertNotNull(Fonts.lyricsFont)
        val own = width("HHHH", Fonts.lyricsFont)
        assertEquals(4 * 36, own)
        assertNotEquals("the app keeps the device's", own, width("HHHH"))
        Fonts.setLyrics(prefs, Fonts.SAME)
        assertNull(Fonts.lyricsFont)
    }

    @Test fun `a file that is no font is turned away and all stays`() {
        assertTrue(take(Fonts.Slot.APP, "good.ttf", wide))
        val kept = dir.listFiles()!!.single()
        for ((what, bad) in listOf("empty" to ByteArray(0), "no font" to ByteArray(5000) { (it * 31).toByte() }, "cut off" to wide.copyOf(wide.size / 2), "its head only" to wide.copyOf(40))) {
            assertFalse(what, take(Fonts.Slot.APP, "bad.ttf", bad))
            assertEquals(what, listOf(kept), dir.listFiles()!!.toList())
            assertEquals(what, "good.ttf", Fonts.fileName(Fonts.Slot.APP))
            assertEquals(what, 4 * 36, width("HHHH"))
        }
        assertFalse(prefs.contains(Fonts.LOADING))
    }

    @Test fun `a font the app ended on is dropped at the next start`() {
        assertTrue(take(Fonts.Slot.APP, "a.ttf", wide))
        assertTrue(take(Fonts.Slot.LYRICS, "b.ttf", wide))
        prefs.edit().putString(Fonts.LOADING, Fonts.Slot.APP.id).commit()
        Fonts.load(prefs, dir)
        assertEquals(Fonts.SYSTEM, Fonts.app)
        assertEquals(Fonts.SYSTEM, prefs.getString("font_app", null))
        assertTrue("it is said", Fonts.dropped)
        assertEquals("the other one stays", Fonts.FILE, Fonts.lyrics)
        assertEquals(1, dir.listFiles()!!.size)
        Fonts.toldDropped()
        Fonts.load(prefs, dir)
        assertFalse("once", Fonts.dropped)
    }

    @Test fun `without its file the device's font is drawn and the row says so`() {
        val was = width("HHHH")
        prefs.edit().putString("font_app", "file").commit()
        Fonts.load(prefs, dir)
        assertTrue(Fonts.gone(Fonts.Slot.APP))
        assertFalse(Fonts.ownFile)
        assertEquals(was, width("HHHH"))
        // (a PC's, on the phone)
        prefs.edit().putString("font_app", "name:Malgun Gothic").commit()
        Fonts.load(prefs, dir)
        assertEquals(Fonts.SYSTEM, Fonts.app)
    }

    @Test fun `neither the file nor its name leaves the device`() {
        assertTrue(take(Fonts.Slot.APP, "Secret Name.ttf", wide))
        assertTrue(take(Fonts.Slot.LYRICS, "Secret Name.ttf", wide))
        val file = SettingsBackup(prefs, null).export().toString()
        assertFalse(file, file.contains("Secret") || file.contains(Fonts.LOADING) || file.contains("_name"))
        // nor does another's come in
        val other = JSONObject().put("format", SettingsBackup.FORMAT).put("version", 1).put("prefs", JSONObject()
            .put("font_app_name", JSONObject().put("t", "s").put("v", "Theirs.ttf")).put(Fonts.LOADING, JSONObject().put("t", "s").put("v", "app")))
        SettingsBackup(prefs, null).readFrom(other.toString().byteInputStream())
        assertEquals("Secret Name.ttf", prefs.getString("font_app_name", null))
        assertFalse(prefs.contains(Fonts.LOADING))
        assertFalse(Feedback.text(ctx, "x", null).contains("Secret"))
        val linked = LookKeys.ALL.map { it.key }
        assertTrue(linked.containsAll(listOf(Fonts.WEIGHT, Fonts.CAPTION, "nav_names")))
        assertTrue("$linked", linked.none { it.startsWith("font_") || it == Fonts.SCALE || it == StartPage.PREF || it == "haptics" })
    }

    @Test fun `what a font says of itself is read before the system opens it`() {
        fun of(b: ByteArray) = File(dir.apply { mkdirs() }, "f").let { it.writeBytes(b); FontFile.read(it) }
        val low = of(TinyFont.of("A", up = 0.7f, down = 0.1f, weight = 700))!!
        assertEquals(700, low.weight); assertEquals(0.8f, low.line, 0.001f); assertNull(low.weights)
        assertTrue(of(TinyFont.of("A", up = 1.4f, down = 0.6f))!!.line > FontFile.TALL)
        assertTrue(take(Fonts.Slot.APP, "tall.ttf", TinyFont.of("A", up = 1.4f, down = 0.6f)))
        assertTrue(Fonts.tall(Fonts.Slot.APP))
    }

    @Test fun `each change makes the lyrics' lines anew once and looks nothing up`() {
        val lp = LyricsPrefs(prefs, { true })
        val looked = lp.version.value
        fun once(what: String, does: () -> Unit) { val n = lp.sizes.value; does(); assertEquals(what, n + 1, lp.sizes.value) }
        once("weight") { Fonts.setWeight(prefs, Fonts.Weight.HEAVY) }
        once("translation") { Fonts.setCaption(prefs, Fonts.Caption.LARGE) }
        once("font") { assertTrue(take(Fonts.Slot.LYRICS, "a.ttf", wide)) }
        once("back") { Fonts.setLyrics(prefs, Fonts.SAME) }
        assertEquals(looked, lp.version.value)
        Fonts.load(prefs, dir)
        assertEquals(Fonts.Weight.HEAVY, Fonts.weight); assertEquals(Fonts.Caption.LARGE, Fonts.caption)
        Fonts.reset(prefs)
        assertTrue(Fonts.asAtFirst)
    }

    @Test fun `the letters' size goes in steps, no further than twice, and leaves the lyrics as they are`() {
        assertEquals(1f, Fonts.factor(1f, 100)); assertEquals(1.15f, Fonts.factor(1f, 115)); assertEquals(0.9f, Fonts.factor(2f, 90))
        assertEquals("the device has them at 1.9 already", 2f / 1.9f, Fonts.factor(1.9f, 115)); assertEquals(1f, Fonts.factor(2.5f, 115))
        Fonts.setScale(prefs, 113); assertEquals(115, Fonts.scale)
        Fonts.setScale(prefs, 300); assertEquals(115, Fonts.scale)
        Fonts.setScale(prefs, 10); assertEquals(90, Fonts.scale)
        for (percent in listOf(90, 115)) {
            Fonts.setScale(prefs, percent)
            var all: Density? = null; var lines: Density? = null
            shown { all = LocalDensity.current; OwnSizes { lines = LocalDensity.current; OwnSizes { lines = LocalDensity.current } } }.second.finish()
            assertEquals(percent / 100f, all!!.fontScale, 0.0001f)
            assertEquals(1f, lines!!.fontScale, 0.0001f)
        }
    }

    @Test fun `Siren opens where it is told to`() {
        val bar = listOf(NavTabs.SOURCE, NavTabs.LIBRARY, NavTabs.HOME, NavTabs.EXPLORE)
        assertEquals(Tab.HOME, StartPage.tab(prefs, bar))
        StartPage.set(prefs, StartPage.FIRST); assertEquals(Tab.LIBRARY, StartPage.tab(prefs, bar))
        StartPage.set(prefs, StartPage.LAST); assertEquals("none yet", Tab.HOME, StartPage.tab(prefs, bar))
        StartPage.seen(prefs, Tab.EXPLORE); StartPage.seen(prefs, Tab.SEARCH)
        assertEquals("search is none", Tab.EXPLORE, StartPage.tab(prefs, bar))
        StartPage.seen(prefs, Tab.PREVIEW)
        assertEquals("the preview feed would sound as Siren opens", Tab.EXPLORE, StartPage.tab(prefs, bar + NavTabs.PREVIEW))
        StartPage.set(prefs, StartPage.FIRST); assertEquals(Tab.LIBRARY, StartPage.tab(prefs, listOf(NavTabs.PREVIEW) + bar)); StartPage.set(prefs, StartPage.LAST)
        assertEquals("no longer on the bar", Tab.HOME, StartPage.tab(prefs, bar.take(3)))
        // (the song previews sound by themselves: Siren never opens on them)
        val heard = listOf(NavTabs.PREVIEW) + bar
        StartPage.seen(prefs, Tab.PREVIEW); assertEquals("the one before them", Tab.EXPLORE, StartPage.tab(prefs, heard))
        prefs.edit().putString(StartPage.SEEN, Tab.PREVIEW.name).commit(); assertEquals(Tab.HOME, StartPage.tab(prefs, heard))
        StartPage.set(prefs, StartPage.FIRST); assertEquals(Tab.LIBRARY, StartPage.tab(prefs, heard))
    }

    @Test fun `with touch feedback off nothing is felt`() {
        val felt = ArrayList<Haptics.Kind>()
        Haptics.trace = { felt += it }
        val v = android.view.View(ctx)
        Haptics.play(v, Haptics.Kind.PLAY)
        prefs.edit().putBoolean("haptics", false).commit(); Looks.load(prefs)
        Haptics.Kind.entries.forEach { Haptics.play(v, it) }
        assertEquals(listOf(Haptics.Kind.PLAY), felt)
    }
}
