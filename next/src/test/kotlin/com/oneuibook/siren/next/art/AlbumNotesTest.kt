package com.oneuibook.siren.next.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

/**
 * b83 item 8: an album page's editor's notes, by the same Apple album as the moving covers (looked up once for both),
 * kept per Apple album, "none" and faults told apart, nothing asked when asking is off. Made-up sentences only.
 */
@RunWith(RobolectricTestRunner::class)
class AlbumNotesTest {
    private class Rig {
        val dir: File = Files.createTempDirectory("notes").toFile()
        var now = 1_000_000_000L
        var asking = true
        val read = ArrayList<String>()
        var answer: (String) -> Triple<AppleMotion.Notes?, String, Boolean> = { Triple(AppleMotion.Notes("Made-up short.", "Made-up long.", "editorialNotes"), "", false) }
        val motion = MotionStore(File(dir, "m"), { it.run() }, albumOf = { MotionStore.Look(null) }, squareOf = { MotionStore.Look(null) },
            asking = { true }, canvasSaid = { null }, clock = { now }, recordFile = File(dir, MotionStore.RECORD))
        fun store() = AlbumNotes(File(dir, AlbumNotes.FILE), { it.run() }, albumOf = { k, f -> motion.appleAlbum(k, f) },
            read = { id -> read += id; answer(id) }, asking = { asking }, clock = { now })
    }

    private val key = MotionStore.pageKey("spotify:album:5")

    @Test fun notesShownAndKeptPerAppleAlbum() {
        val r = Rig()
        var finds = 0
        val s = r.store()
        s.follow(key) { finds++; MotionStore.Look("1649434996") }
        assertEquals("Made-up long.", s.ready.value[key]!!.full)
        assertEquals(listOf("1649434996"), r.read)
        // (a new run: read from the file, the album from the moving covers' record; nothing asked)
        val again = r.store()
        again.follow(key) { finds++; MotionStore.Look("x") }
        assertEquals("Made-up short.", again.ready.value[key]!!.lead)
        assertEquals(1, finds); assertEquals(1, r.read.size)
        // (the moving cover's lookup of the same page finds the album written down)
        r.motion.followPage(key) { finds++; MotionStore.Look("y") }
        assertEquals(1, finds)
        // (after a month they are read again)
        r.now += AlbumNotes.KEEP_MS + 1
        r.store().follow(key) { MotionStore.Look("x") }
        assertEquals(2, r.read.size)
    }

    @Test fun noneIsWrittenDownAFaultIsAskedAgain() {
        val r = Rig()
        r.answer = { Triple(null, "none on the page", false) }
        r.store().follow(key) { MotionStore.Look("1") }
        r.store().follow(key) { MotionStore.Look("1") }
        assertEquals(1, r.read.size)
        assertEquals(0 to 1, r.store().counts())
        val f = Rig()
        f.answer = { Triple(null, "page: no answer", true) }
        val s = f.store()
        s.follow(key) { MotionStore.Look("1") }
        s.follow(key) { MotionStore.Look("1") }
        assertEquals(1, f.read.size)
        f.now += AlbumNotes.RETRY_MS + 1
        f.answer = { Triple(AppleMotion.Notes("", "Made-up.", "editorialNotes"), "", false) }
        s.follow(key) { MotionStore.Look("1") }
        assertEquals("Made-up.", s.ready.value[key]!!.full)
    }

    @Test fun noMatchingAlbumOrNotAskingReadsNothing() {
        val r = Rig()
        val s = r.store()
        s.follow(key) { MotionStore.Look(null, "no album with the same artist and name") }
        assertNull(s.ready.value[key])
        assertTrue(r.read.isEmpty())
        val off = Rig()
        off.asking = false
        off.store().follow(MotionStore.pageKey("spotify:album:6")) { MotionStore.Look("1") }
        assertTrue(off.read.isEmpty())
    }
}
