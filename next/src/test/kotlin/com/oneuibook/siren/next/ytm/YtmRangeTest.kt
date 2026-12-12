package com.oneuibook.siren.next.ytm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.Executor

/** A YouTube stream read in small ranges, kept in memory only, its address asked again once when refused. */
class YtmRangeTest {
    private val file = ByteArray(2500) { (it % 251).toByte() }
    private fun audio(url: String = "https://a.googlevideo.com/v?x") =
        YtmAudio("abcdefghijk", url, 140, "audio/mp4; codecs=\"mp4a.40.2\"", 130, file.size.toLong(), 44.1f, 1000, "ANDROID_VR 1.65.10", "UA-1", Long.MAX_VALUE)

    private val now = Executor { it.run() }

    private class Fetch(val file: ByteArray, val refuse: (String) -> Int? = { null }) {
        val asked = ArrayList<Triple<String, Long, Long>>()
        val uas = ArrayList<String>()
        fun get(url: String, ua: String, from: Long, to: Long): ByteArray {
            asked += Triple(url, from, to)
            uas += ua
            refuse(url)?.let { throw YtmFetchError(it) }
            return file.copyOfRange(from.toInt(), to.toInt() + 1)
        }
    }

    private fun readAll(r: YtmRange): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(700)
        var pos = 0L
        while (true) {
            val n = r.read(pos, buf, 0, buf.size)
            if (n < 0) break
            out.write(buf, 0, n)
            pos += n
        }
        return out.toByteArray()
    }

    @Test fun theWholeFileComesInRangesWithTheClientsAgent() {
        val f = Fetch(file)
        val r = YtmRange(audio(), f::get, { null }, now, chunk = 1000)
        assertArrayEquals(file, readAll(r))
        assertEquals(listOf(0L to 999L, 1000L to 1999L, 2000L to 2499L), f.asked.map { it.second to it.third }.distinct())
        assertTrue(f.uas.all { it == "UA-1" })
        assertEquals(-1, r.read(2500, ByteArray(10), 0, 10))
    }

    @Test fun rangesAreFetchedOnceAndAhead() {
        val f = Fetch(file)
        val r = YtmRange(audio(), f::get, { null }, now, chunk = 1000)
        r.read(10, ByteArray(10), 0, 10)
        assertEquals("the one asked and two ahead", 3, f.asked.size)
        r.read(1500, ByteArray(10), 0, 10)
        assertEquals("already here: not fetched again", 3, f.asked.size)
    }

    @Test fun aRefusedAddressIsAskedForAgainOnce() {
        val f = Fetch(file) { url -> if (url.contains("old")) 403 else null }
        var refreshes = 0
        val r = YtmRange(audio("https://old.googlevideo.com/v?x"), f::get, { refreshes++; audio("https://new.googlevideo.com/v?x") }, now, chunk = 1000)
        assertArrayEquals(file, readAll(r))
        assertEquals(1, refreshes)
        assertEquals("https://new.googlevideo.com/v?x", r.audio.url)
    }

    @Test fun aSecondRefusalFailsTheRead() {
        val f = Fetch(file) { 403 }
        var refreshes = 0
        val r = YtmRange(audio(), f::get, { refreshes++; audio() }, now, chunk = 1000)
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (e: IOException) {}
        assertEquals(1, refreshes)
    }

    @Test fun aShortAnswerIsRetriedThenFails() {
        var calls = 0
        val r = YtmRange(audio(), { _, _, _, _ -> calls++; ByteArray(3) }, { null }, now, chunk = 1000)
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (e: IOException) {}
        assertEquals(YtmRange.TRIES, calls)
    }

    @Test fun nothingIsReadOnceClosed() {
        val r = YtmRange(audio(), Fetch(file)::get, { null }, now, chunk = 1000)
        r.close()
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (e: IOException) {}
    }

    // ---- mid-song: the address asked again whenever it is refused, before it expires, and a gap in the network

    @Test fun aRefusalLongAfterTheLastAskIsAskedAgain() {
        var t = 1_000_000L
        var refuse = true
        val f = Fetch(file) { if (refuse) 403 else null }
        var refreshes = 0
        val r = YtmRange(audio(), f::get, { refreshes++; refuse = false; audio() }, now, chunk = 100, now = { t }, pause = {})
        r.read(0, ByteArray(10), 0, 10)
        assertEquals(1, refreshes)
        // (hours later, paused: the new address is refused too, and asked for once more)
        t += 6 * 3600_000L
        refuse = true
        r.read(2000, ByteArray(10), 0, 10)
        assertEquals(2, refreshes)
    }

    @Test fun anAddressAboutToExpireIsAskedForBeforeUse() {
        var t = 1_000_000L
        val f = Fetch(file)
        var refreshes = 0
        val soon = audio("https://old.googlevideo.com/v?x").copy(expiresAtMs = t + 30_000)
        val r = YtmRange(soon, f::get, { refreshes++; audio("https://new.googlevideo.com/v?x") }, now, chunk = 1000, now = { t }, pause = {})
        r.read(0, ByteArray(10), 0, 10)
        assertEquals(1, refreshes)
        assertTrue(f.asked.all { it.first.contains("new") })
    }

    @Test fun aRangeIsFetchedOnceMoreBeforeThePlayerHearsOfAFailure() {
        var calls = 0
        // (the network gone through one round of tries, back for the second)
        val r = YtmRange(audio(), { _, _, from, to -> calls++; if (calls <= YtmRange.TRIES) throw IOException("network") else file.copyOfRange(from.toInt(), to.toInt() + 1) },
            { null }, now, chunk = 1000, pause = {})
        assertEquals(10, r.read(0, ByteArray(10), 0, 10))
    }

    @Test fun aRefusalIsNotTriedASecondRound() {
        val f = Fetch(file) { 403 }
        val r = YtmRange(audio(), f::get, { null }, now, chunk = 1000, pause = {})
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (e: YtmFetchError) {}
        assertEquals(1, f.asked.size)
    }

    @Test fun aStreamThatGivesUpSaysWhereBeforeThePlayerHears() {
        // (b97: refused past the first range, asked again, refused again: told with the place and that it was asked again)
        val f = Fetch(file) { 403 }
        var told: Triple<Long, Int?, Boolean>? = null
        val r = YtmRange(audio(), { u, ua, from, to -> if (from == 0L) file.copyOfRange(0, 1000) else f.get(u, ua, from, to) },
            { audio() }, now, chunk = 1000, pause = {}, broke = { _, at, e, again -> told = Triple(at, (e as? YtmFetchError)?.code, again) })
        r.read(0, ByteArray(10), 0, 10)
        try { r.read(1000, ByteArray(10), 0, 10); fail() } catch (e: IOException) { }
        assertEquals(Triple(1000L, 403, true), told)
        // (closed by the player: nothing broke)
        told = null
        r.close()
        try { r.read(0, ByteArray(10), 0, 10); fail() } catch (e: IOException) { }
        assertEquals(null, told)
    }
}
