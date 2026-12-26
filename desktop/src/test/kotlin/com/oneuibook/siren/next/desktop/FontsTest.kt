package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.GenericFontFamily
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.desktop.frame.Letters
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.FontsHere
import com.oneuibook.siren.next.settings.Lettered
import com.oneuibook.siren.next.settings.TinyFont
import android.content.FilePreferences
import java.awt.EventQueue
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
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

/** The letters the user chose, on the PC ([Fonts]): drawn at once, and what a font lacks in the order it always came. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class FontsTest {
    private val prefs = FilePreferences(null)
    private val dir = Files.createTempDirectory("fonts").toFile()
    private lateinit var back: () -> Unit
    private val wide = TinyFont.of("AHWaeimn", wide = 0.9f)

    @Before fun open() {
        // (Compose says how its letters are drawn as it draws the first ones, and only once)
        ImageComposeScene(8, 8) { BasicText("a") }.apply { render(0).close() }.close()
        back = Letters.put(false, Letters.FAMILIES)
        Fonts.load(prefs, dir)
    }
    @After fun close() { Fonts.reset(prefs); back(); dir.deleteRecursively() }

    private fun families() = Class.forName("androidx.compose.ui.text.platform.PlatformFont_skikoKt").getMethod("getAliases", GenericFontFamily::class.java).invoke(null, FontFamily.SansSerif)

    /** How wide [text] is in one window that stays open while [between] changes something. */
    private fun widths(text: String, family: () -> FontFamily? = { null }, weight: FontWeight = FontWeight.Normal, vararg between: () -> Unit): List<Float> {
        val out = ArrayList<Float>()
        EventQueue.invokeAndWait {
            var laid: TextLayoutResult? = null
            val scene = ImageComposeScene(900, 200) {
                Lettered { BasicText(text, Modifier.fillMaxSize(), style = TextStyle(fontSize = 40.sp, fontFamily = family(), fontWeight = weight), onTextLayout = { laid = it }) }
            }
            var t = 0L
            fun look() { repeat(3) { t += 16_000_000; scene.render(t).close() }; out += laid!!.getLineRight(0) }
            look()
            for (b in between) { b(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); look() }
            scene.close()
        }
        return out
    }
    private fun take(slot: Fonts.Slot, bytes: ByteArray) = runBlocking { Fonts.take(prefs, slot, "My.ttf") { bytes.inputStream() } }

    @Test fun `at first the fonts are Siren's own and nothing is put in the way`() {
        assertNull(Fonts.made)
        assertEquals(Letters.FAMILIES, families())
        EventQueue.invokeAndWait {
            val seen = ArrayList<Any>()
            ImageComposeScene(8, 8) { val out = LocalFontFamilyResolver.current; Lettered { seen += out; seen += LocalFontFamilyResolver.current } }.close()
            assertSame(seen[0], seen[1])
        }
    }

    @Test fun `a file and an installed font change the open window at once`() {
        val list = Letters.FAMILIES.toList()
        val other = FontsHere.names().first { it.contains("Mono") }
        val w = widths("HHHH", between = arrayOf({ assertTrue(take(Fonts.Slot.APP, wide)) }, { Fonts.setApp(prefs, Fonts.named(other)) }, { Fonts.setApp(prefs, Fonts.SYSTEM) }))
        assertNull(Fonts.trouble)
        assertEquals("the file's boxes", 4 * 36f, w[1], 0.5f)
        assertNotEquals("the installed one's", w[0], w[2], 0.5f); assertNotEquals(w[1], w[2], 0.5f)
        assertEquals("and back", w[0], w[3], 0.01f)
        assertEquals(list, Letters.FAMILIES)
        assertEquals(Letters.FAMILIES, families())
    }

    @Test fun `a second file takes the first one's place`() {
        val w = widths("HHHH", between = arrayOf({ take(Fonts.Slot.APP, wide) }, { take(Fonts.Slot.APP, TinyFont.of("AH", wide = 0.6f)) }))
        assertEquals(4 * 36f, w[1], 0.5f); assertEquals(4 * 24f, w[2], 0.5f)
        Fonts.load(prefs, dir)
        assertEquals("the first one goes with the next start", 1, dir.listFiles()!!.size)
    }

    @Test fun `what the file lacks is drawn as without it, a Japanese title in one font`() {
        for (text in listOf("夜に駆ける", "바람이분다", "雨の日")) {
            val w = widths(text, between = arrayOf({ take(Fonts.Slot.APP, wide) }))
            assertEquals(text, w[0], w[1], 0.01f)
            Fonts.setApp(prefs, Fonts.SYSTEM)
        }
        assertEquals("one that names another keeps it", widths("HHHH", { FontFamily.Monospace }).single(), widths("HHHH", { FontFamily.Monospace }, between = arrayOf({ take(Fonts.Slot.APP, wide) })).last(), 0.01f)
    }

    @Test fun `the lyrics have one of their own`() {
        assertTrue(take(Fonts.Slot.LYRICS, wide))
        assertNotNull(Fonts.lyricsFont)
        assertEquals(4 * 36f, widths("HHHH", { Fonts.lyricsFont }).single(), 0.5f)
        assertEquals("bold too", 4 * 36f, widths("HHHH", { Fonts.lyricsFont }, FontWeight.Bold).single(), 0.5f)
        assertNotEquals("the app keeps its own", 4 * 36f, widths("HHHH").single(), 0.5f)
        assertEquals("what it lacks as the app", widths("夜に駆ける").single(), widths("夜に駆ける", { Fonts.lyricsFont }).single(), 0.01f)
    }

    @Test fun `what is no font is turned away, and a lost file is said`() {
        for (bad in listOf(ByteArray(0), ByteArray(4000) { it.toByte() }, wide.copyOf(wide.size / 2))) assertFalse(take(Fonts.Slot.APP, bad))
        assertEquals(Fonts.SYSTEM, Fonts.app)
        assertTrue(take(Fonts.Slot.APP, wide))
        dir.listFiles()!!.forEach { assertTrue(it.delete()) }
        Fonts.load(prefs, dir)
        assertTrue(Fonts.gone(Fonts.Slot.APP))
        assertEquals(Letters.FAMILIES, families())
    }
}
