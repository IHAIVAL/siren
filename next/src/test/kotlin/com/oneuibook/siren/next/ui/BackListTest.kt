package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** b68 item 5 J3: ⏮ twice and more still knows the song coming back (it knew one, the second came in as a grey square). */
class BackListTest {
    private fun t(n: String) = Track(TrackId.of(Source.SPOTIFY, n), n, "a")

    @Test fun backTwiceKnowsBothSongs() {
        val b = BackList()
        val a = t("a"); val c = t("c"); val d = t("d"); val e = t("e")
        assertNull(b.step(a, null, null))
        assertEquals(a, b.step(c, a, c.id))
        assertEquals(c, b.step(d, c, d.id))
        assertEquals(d, b.step(e, d, e.id))
        // (back: d, then c, then a)
        assertEquals(c, b.step(d, e, null))
        assertEquals(a, b.step(c, d, e.id))
        assertNull(b.step(a, c, d.id))
        // (forward again from a)
        assertEquals(a, b.step(c, a, c.id))
    }

    @Test fun aPickedSongStartsAfresh() {
        val b = BackList()
        b.step(t("a"), null, null); b.step(t("c"), t("a"), t("c").id)
        assertNull(b.step(t("x"), t("c"), t("d").id))
    }

    @Test fun keepsTen() {
        val b = BackList()
        var last: Track? = null
        var before: Track? = null
        for (i in 0 until 15) { val n = t("s$i"); before = b.step(n, last, n.id); last = n }
        // (going back from the newest, song by song: ten songs are known)
        var known = 0
        var now = last!!
        while (before != null) { known++; val to = before; before = b.step(to, now, null); now = to }
        assertEquals(BACK_KEEP, known)
    }
}
