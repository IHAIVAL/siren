package com.oneuibook.siren.next.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 워치용 토대: what the watch and the phone say to each other comes out as it went in, and rubbish is passed over. */
@RunWith(RobolectricTestRunner::class)
class WatchWireTest {
    private val now = WatchNow("spotify:a", "제목", "가수", true, 10_000, 200_000, 5_000, true, 40, "Buds", "EARBUDS", 0xFF102030.toInt(), 0xFFAABBCC.toInt(), 77)

    @Test fun everyMessageComesOutAsItWent() {
        val a = WatchAsk(WatchAsk.SEEK, 61_500, 450, "spotify:a", 99)
        assertEquals(a, WatchAsk.of(a.bytes()))
        assertEquals(190L, WatchAsk.of(WatchAsk(WatchAsk.OPEN, build = 190).bytes())!!.build)
        assertEquals("a watch app of before 3.14.0 does not say its build", 0L, WatchAsk.of("""{"what":"open","px":480}""".toByteArray())!!.build)
        assertEquals(now, WatchNow.of(now.bytes()))
        val p = WatchPicture.of(WatchPicture("ytm:가", byteArrayOf(1, 2, 3)).bytes())!!
        assertEquals("ytm:가", p.key); assertEquals(listOf<Byte>(1, 2, 3), p.jpeg.toList())
        val l = WatchLyrics("spotify:a", true, listOf(WatchLyrics.Line(1000, 3000, "君の", "너의", listOf(WatchLyrics.Span(1, 1000, 1500), WatchLyrics.Span(2, 1500, 3000))), WatchLyrics.Line(3000, 4000, "la")))
        assertEquals(l, WatchLyrics.of(l.bytes()))
        val o = WatchOutputs(listOf(WatchOutputs.Row("local", "이 휴대폰", "DEVICE_PHONE", true), WatchOutputs.Row("connect:x", "TV", "SPEAKER", false, enabled = false)), "메모")
        assertEquals(o, WatchOutputs.of(o.bytes()))
    }

    @Test fun rubbishIsPassedOver() {
        val b = byteArrayOf(9, 9, 9)
        assertNull(WatchAsk.of(b)); assertNull(WatchNow.of(b)); assertNull(WatchPicture.of(b)); assertNull(WatchLyrics.of(b)); assertNull(WatchOutputs.of(b))
        assertNull(WatchPicture.of(ByteArray(0))); assertNull(WatchAsk.of("{}".toByteArray()))
    }

    @Test fun listsAndTheirPictures() {
        val l = WatchList("k", "플레이리스트", listOf(WatchList.Row("A", "42", open = "o", thumb = "t", head = "h"), WatchList.Row("B", icon = "HEART")), true,
            listOf(WatchList.Source("Spotify", "s", "SPOTIFY", 0xFF1ED760.toInt(), 0xFF000000.toInt(), true)), 30, true, "note")
        assertEquals(l, WatchList.of(l.bytes()))
        assertEquals(null, WatchList.of("no list".toByteArray()))
        val t = WatchThumbs.of(WatchThumbs(mapOf("a" to byteArrayOf(1, 2), "b" to byteArrayOf())).bytes())!!
        assertEquals(listOf("a", "b"), t.all.keys.toList()); assertEquals(listOf<Byte>(1, 2), t.all["a"]!!.toList())
        // (cut short, or a size that is not there)
        assertEquals(null, WatchThumbs.of(WatchThumbs(mapOf("a" to byteArrayOf(1, 2))).bytes().dropLast(1).toByteArray()))
        val p = WatchPlaying("spotify:T", "제목", "가수", playing = true, session = false, at = 5)
        assertEquals(p, WatchPlaying.of(p.bytes())); assertEquals(null, WatchPlaying.of("{}".toByteArray()))
    }

    /** The path is all the watch knows of what comes: one that is not whole is no offer. */
    @Test fun theWatchAppSentAndWhatTheWatchSaysOfIt() {
        val o = WatchOffer(201, 4_194_304, "0a".repeat(32))
        assertEquals("/siren/apk/201/4194304/" + "0a".repeat(32), o.path); assertEquals(o, WatchOffer.of(o.path))
        for (bad in listOf("/siren/apk/", "/siren/apk/201/5/abc", o.path + "/x", o.path.uppercase(), "/siren/apk/-1/5/" + "0a".repeat(32), "/siren/apk/99999999999/5/" + "0a".repeat(32))) assertNull(bad, WatchOffer.of(bad))
        for (h in WatchTold.How.entries) assertEquals(WatchTold(h), WatchTold.of(WatchTold(h).toString()))
        val t = WatchTold(WatchTold.How.REFUSED, "INSTALL_FAILED_X said no"); assertEquals(t, WatchTold.of(t.toString()))
        assertNull(WatchTold.of("")); assertNull("a newer watch app's", WatchTold.of("SOMETHING later"))
        val a = WatchAsk(WatchAsk.UPDATE, have = t.toString(), build = 200); assertEquals(a, WatchAsk.of(a.bytes()))
    }

    @Test fun aFieldOfANewerAppIsPassedOver() {
        assertEquals("next", WatchAsk.of("""{"what":"next","later":{"x":1}}""".toByteArray())!!.what)
    }

    @Test fun theSongRunsOnByItself() {
        assertEquals(12_500, now.positionAt(7_500)); assertEquals(200_000, now.positionAt(900_000)); assertEquals(10_000, now.copy(playing = false).positionAt(7_500))
        assertTrue(now.sameBut(now.copy(positionMs = 1, clock = 2, echo = 3))); assertFalse(now.sameBut(now.copy(liked = false)))
    }

    @Test fun theLineSungNow() {
        val l = WatchLyrics("a", true, listOf(WatchLyrics.Line(1000, 2000, "a"), WatchLyrics.Line(2000, 3000, "b")))
        assertEquals(listOf(-1, 0, 1, 1), listOf(500L, 1000L, 2000L, 9000L).map(l::lineAt))
        assertEquals(-1, l.copy(synced = false).lineAt(1500))
    }

    /** The phone's clock is 1,000,000 ahead; the quickest there-and-back wins, a restarted phone starts anew. */
    @Test fun thePhonesClock() {
        val c = WatchClock()
        c.heard(1_000_500, 0, 500)
        assertEquals(1_000_600, c.phone(600))
        c.heard(1_001_300, 1_000, 1_600)   // 600 there and back: 300 old
        assertEquals(1_001_600, c.phone(1_600))
        c.heard(1_002_050, 2_000, 2_100)   // 100: surer
        assertEquals(1_002_100, c.phone(2_100))
        c.heard(1_003_000, 3_000, 4_000)   // slow: no word
        assertEquals(1_004_000, c.phone(4_000))
        c.heard(50, 0, 5_000)
        assertEquals(50, c.phone(5_000))
    }
}
