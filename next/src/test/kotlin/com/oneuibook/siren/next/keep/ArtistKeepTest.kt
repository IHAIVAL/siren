package com.oneuibook.siren.next.keep

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** ARTIST_PAGE_PLAN A2: the artist records and files kept as data (K1, K2, K4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ArtistKeepTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private var clock = 1_000_000_000_000L
    private fun dirs(n: String) = File(ctx.filesDir, "kt_$n").apply { deleteRecursively() } to File(ctx.cacheDir, "kt_$n").apply { deleteRecursively() }
    private fun keep(n: String, budget: Long = ArtistKeep.BUDGET): ArtistKeep { val (f, c) = dirs(n); return ArtistKeep(f, c, { clock }, budget) }

    @Test fun aRecordComesBackAsItWasKeptAfterARestart() {
        val (f, c) = dirs("round")
        val k = ArtistKeep(f, c, { clock })
        val r = ArtistKeep.Rec("a1", "Vaundy", seen = clock, appleAt = clock, found = true, appleId = "1487570516", page = "https://music.apple.com/jp/artist/vaundy/1487570516",
            bg = 0xFFB31E23.toInt(), key = 0xFFFFD83A.toInt(), text1 = 0xFFFDF6F0.toInt(), heroW = 1280, heroH = 1280, logoW = 840, logoH = 336,
            thumb = "AAAA", motion = "https://mvod.itunes.apple.com/x.m3u8", spotUrl = "https://i.scdn.co/image/a1", spotBg = 0xFF102030.toInt(),
            shape = ArtistKeep.SHAPE_WIDE)
        k.put(r, hero = byteArrayOf(1, 2, 3), logo = byteArrayOf(4, 5))
        val again = ArtistKeep(f, c, { clock })
        assertEquals(r, again.get("a1"))
        // (G12 12-1) the head's shape comes back with it, and a round one is not drawn across the page
        assertTrue(again.get("a1")!!.wide)
        val round = ArtistKeep(f, c, { clock }).also { it.put(r.copy(id = "a2", shape = ArtistKeep.SHAPE_ROUND)) }
        assertEquals(ArtistKeep.SHAPE_ROUND, round.get("a2")!!.shape)
        assertFalse(ArtistKeep(f, c, { clock }).get("a2")!!.wide)
        assertEquals(3L, again.file("a1", ArtistKeep.HERO)!!.length())
        assertEquals(2L, again.file("a1", ArtistKeep.LOGO)!!.length())
        assertNull(again.file("a1", ArtistKeep.SPOT))
        // an empty array takes a file away (Apple no longer has a logo)
        again.put(r.copy(logoW = 0, logoH = 0), logo = ByteArray(0))
        assertNull(again.file("a1", ArtistKeep.LOGO))
    }

    @Test fun anArtistFoundOnAnotherSourceIsKeptWithBoth() {
        val (f, c) = dirs("places")
        val k = ArtistKeep(f, c, { clock })
        k.put(ArtistKeep.Rec("sp1", "IU", found = true, appleAt = clock))
        val before = k.get("sp1")!!
        k.join(mapOf("spotify" to "sp1", "ytm" to "UC1"), mapOf("spotify" to "IU", "ytm" to "아이유"))
        // (its page's look read meanwhile, from the record as it was before)
        k.put(before.copy(bg = 7))
        k.join(mapOf("local" to "lartist:아이유", "ytm" to "UC1"), emptyMap())
        val again = ArtistKeep(f, c, { clock })
        val all = mapOf("spotify" to "sp1", "ytm" to "UC1", "local" to "lartist:아이유")
        for (id in all.values) assertEquals(all, again.places(id))
        assertEquals("아이유", again.get("UC1")!!.name)
        assertEquals(7, again.get("sp1")!!.bg)
        assertTrue(again.get("sp1")!!.found)
        assertNull("the device's has no record: its key is its name", again.get("lartist:아이유"))
        assertEquals(emptyMap<String, String>(), again.places("sp2"))
    }

    @Test fun mineLiveInTheDataFolderAndOthersInTheCache() {
        val (f, c) = dirs("tiers")
        val k = ArtistKeep(f, c, { clock })
        k.put(ArtistKeep.Rec("a1", "A"), hero = byteArrayOf(1))
        assertTrue(k.file("a1", ArtistKeep.HERO)!!.path.startsWith(c.path))
        k.setMine(listOf("a1"))
        assertTrue(k.isMine("a1"))
        assertTrue(k.file("a1", ArtistKeep.HERO)!!.path.startsWith(f.path))
        k.setMine(emptyList())
        assertFalse(k.isMine("a1"))
        assertTrue(k.file("a1", ArtistKeep.HERO)!!.path.startsWith(c.path))
        assertNotNull(k.get("a1"))
    }

    @Test fun pastTheBudgetTheOldestLikedOrFollowedGoFirst() {
        val k = keep("budget", budget = 2500)
        k.setMine(listOf("new", "mid", "old"))
        for (id in listOf("old", "mid", "new")) k.put(ArtistKeep.Rec(id, id), hero = ByteArray(1000))
        assertEquals(listOf("new", "mid"), k.mineIds())
        assertNotNull(k.file("new", ArtistKeep.HERO)); assertNotNull(k.file("mid", ArtistKeep.HERO))
        assertNull(k.file("old", ArtistKeep.HERO))
        assertNotNull("the record stays (a seen one)", k.get("old"))
        assertTrue(k.bytes() <= 2500)
    }

    @Test fun theLast200OpenedOtherArtistsAreKept() {
        val k = keep("seen")
        for (i in 0 until ArtistKeep.SEEN_MAX + 5) { clock += 1000; k.put(ArtistKeep.Rec("s$i", "S$i", seen = clock), hero = byteArrayOf(1)) }
        assertNull(k.get("s0")); assertNull(k.get("s4"))
        assertNotNull(k.get("s5")); assertNotNull(k.get("s204"))
        assertNull(File(ctx.cacheDir, "kt_seen/artist/s0").takeIf { it.exists() })
        // opening one makes it the newest
        k.opened("s5"); clock += 1000
        k.put(ArtistKeep.Rec("s999", "S", seen = clock))
        assertNotNull(k.get("s5")); assertNull(k.get("s6"))
    }

    @Test fun notOnAppleIsAskedAgainAfter14DaysFoundAfter30() {
        val k = keep("due")
        val none = ArtistKeep.Rec("a", "A", appleAt = clock, found = false)
        val found = none.copy(found = true, shape = ArtistKeep.SHAPE_WIDE, pageRead = ArtistKeep.PAGE_READ)
        assertTrue(k.due(null)); assertTrue(k.due(none.copy(appleAt = 0)))
        assertFalse(k.due(none, clock + 13 * ArtistKeep.DAY))
        assertTrue(k.due(none, clock + 15 * ArtistKeep.DAY))
        assertFalse(k.due(found, clock + 29 * ArtistKeep.DAY))
        assertTrue(k.due(found, clock + 31 * ArtistKeep.DAY))
        assertFalse(k.due(found.copy(shape = ArtistKeep.SHAPE_ROUND), clock + 29 * ArtistKeep.DAY))
        // (b92) a page read before every video key was read: read again at once, for the moving photo
        assertTrue(k.due(found.copy(pageRead = 0), clock + 1))
        assertFalse(k.due(none.copy(pageRead = 0), clock + 1))
        // the aspect and how the page was read are kept
        k.put(found.copy(motionAspect = 16f / 9f)); assertEquals(16f / 9f, k.get("a")!!.motionAspect, 0.001f); assertEquals(ArtistKeep.PAGE_READ, k.get("a")!!.pageRead)
        // (G12 12-1) a record found before the shape was kept has none: asked again at once, not in 30 days
        val old = found.copy(shape = ArtistKeep.SHAPE_UNKNOWN)
        assertTrue("a found record without the shape is due", k.due(old, clock + 1))
        // and once it is asked and kept with a shape it waits the 30 days again
        assertFalse(k.due(old.copy(shape = ArtistKeep.SHAPE_ROUND), clock + 1))
        // a "none" record carries no shape and still waits its 14 days
        assertFalse(k.due(none.copy(shape = ArtistKeep.SHAPE_UNKNOWN), clock + 13 * ArtistKeep.DAY))
    }

    @Test fun aPhotoGivesASmallPreviewAndItsColours() {
        val b = Bitmap.createBitmap(200, 300, Bitmap.Config.ARGB_8888)
        Canvas(b).apply { drawColor(Color.rgb(240, 240, 240)); drawRect(0f, 220f, 200f, 300f, android.graphics.Paint().apply { color = Color.rgb(30, 60, 160) }) }
        val png = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val t = ArtistFetch.thumb(png)
        assertTrue("about 700 bytes, got ${t.length}", t.isNotEmpty() && t.length < 2000)
        val back = ArtistFetch.thumbBitmap(t)!!
        assertEquals(ArtistFetch.THUMB_PX, back.width); assertEquals(36, back.height)
        val (bg, _) = ArtistFetch.colours(b)
        assertTrue("the foot's blue: ${Integer.toHexString(bg)}", Color.blue(bg) > 120 && Color.red(bg) < 90)
        assertTrue(ArtistFetch.topLight(b))
    }
}
