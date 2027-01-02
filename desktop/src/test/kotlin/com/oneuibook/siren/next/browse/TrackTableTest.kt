package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.desktop.Libraries
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** The song table without its drawing: its columns, orders, finding and picking (docs/PC_REBUILD_PLAN.md §3.4). */
class TrackTableTest {
    /** The machine's own, which the other tests of this process read their texts in. */
    private val language = Locale.getDefault()

    @Before fun start() { Libraries.find(); Locale.setDefault(Locale.KOREA) }
    @After fun end() = Locale.setDefault(language)

    private fun song(title: String, artist: String, album: String = "", ms: Long = 1000, added: Long = 0) =
        BrowseItem("track", title, "spotify:track:$title", title, artist, albumName = album, durationMs = ms, added = added)

    /** (made after [start]: a song's row asks the core, browse/SawSong.kt) */
    private val five by lazy { listOf(
        song("하늘", "가수 2", "Harbour", 3000, 30), song("Alpha", "가수 1", "雨の日", 1000, 50), song("ミスター", "Sou", "だって", 2000, 10),
        song("beta", "가수 1", "Harbour", 2000, 40), song("가을", "Sou", "", 5000, 20)) }
    private fun table() = TrackTable().apply { take(TableSong.of(five)) }
    private fun TrackTable.titles() = shown.map { this.songs[it].item.title }
    private fun TrackTable.keyOf(title: String) = this.songs.first { it.item.title == title }.key
    private fun TrackTable.pickedTitles() = pickedPlaces().map { this.songs[it].item.title }

    @Test fun `the columns come one by one as the page gets wider`() {
        val l = TableSong.of(five)
        fun at(w: Float, l: List<TableSong>, albumOf: String? = null) = TableCols.of(w, l, albumOf).let { listOf(it.cover, it.artist, it.album, it.added) }
        for (w in listOf(520f, 599f)) assertEquals("$w", listOf(true, false, false, false), at(w, l))
        for (w in listOf(600f, 859f)) assertEquals("$w", listOf(true, false, true, false), at(w, l))
        for (w in listOf(860f, 1600f)) assertEquals("$w", listOf(true, false, true, true), at(w, l))
        // (nothing is known of the days or the albums: no empty column)
        val bare = TableSong.of(listOf(song("a", "b"), song("c", "d")))
        assertEquals(listOf(true, false, false, false), at(1600f, bare))
        // (an album's page: no covers, and the artists where one is not the album's)
        assertEquals(listOf(false, true, false, false), at(600f, l, "Sou"))
        assertEquals(listOf(false, false, false, false), at(599f, l, "Sou"))
        assertEquals(listOf(false, false, false, false), at(1600f, TableSong.of(five.filter { it.subtitle == "Sou" }), "sou"))
        // (the rows' ends stand out from the page's 28 by what lies around a name: docs/PC_FOUNDATION_PLAN.md 4.5)
        assertEquals(8f to 16f, TableCols.side(599f).value to TableCols.side(600f).value)
    }

    @Test fun `a column's name goes through its orders and back to the list's own`() {
        val t = table()
        val own = five.map { it.title }
        val heard = ArrayList<Pair<TableSort, Boolean>>()
        t.onSort = { s, d -> heard += s to d }
        assertTrue(t.own)
        t.press(TableSort.TITLE, artistToo = true)
        // (of any script, without regard to case)
        val up = t.titles()
        assertEquals(listOf("Alpha", "beta"), up.filter { it[0] < '\u0100' })
        assertEquals(listOf("가을", "하늘"), up.filter { it[0] in '가'..'힣' })
        assertFalse(t.own)
        t.press(TableSort.TITLE, artistToo = true)
        assertEquals(up.reversed(), t.titles())
        t.press(TableSort.TITLE, artistToo = true)
        assertEquals(TableSort.ARTIST, t.sort)
        val byArtist = t.titles()
        // (one artist's stay in the list's order)
        assertEquals(listOf("Alpha", "beta", "하늘"), byArtist.filter { it !in listOf("ミスター", "가을") })
        assertEquals(listOf("ミスター", "가을"), byArtist.filter { it in listOf("ミスター", "가을") })
        t.press(TableSort.TITLE, artistToo = true)
        assertTrue(t.down)
        t.press(TableSort.TITLE, artistToo = true)
        assertEquals(own, t.titles())
        assertTrue(t.own)
        assertEquals(listOf(TableSort.TITLE to false, TableSort.TITLE to true, TableSort.ARTIST to false, TableSort.ARTIST to true, TableSort.OWN to false), heard)

        // (the newest day first, the shortest song first; another column starts at its own first order)
        t.press(TableSort.ADDED, false)
        assertEquals(listOf("Alpha", "beta", "하늘", "가을", "ミスター"), t.titles())
        t.press(TableSort.LENGTH, false)
        assertEquals(listOf("Alpha", "ミスター", "beta", "하늘", "가을"), t.titles())
        t.press(TableSort.LENGTH, false)
        assertEquals(listOf("가을", "하늘", "ミスター", "beta", "Alpha"), t.titles())
        t.press(TableSort.LENGTH, false)
        assertEquals(own, t.titles())
        // (the artists' own column does not go through them under the title)
        t.press(TableSort.TITLE, false); t.press(TableSort.TITLE, false); t.press(TableSort.TITLE, false)
        assertEquals(TableSort.OWN, t.sort)
    }

    @Test fun `finding looks in titles, artists and albums, each word anywhere`() {
        fun found(what: String) = TrackTable(find = what).apply { take(TableSong.of(five)) }.titles()
        assertEquals(listOf("하늘", "beta"), found("harbour"))
        assertEquals(listOf("beta"), found("  HARBOUR 가수 1 "))
        assertEquals(listOf("Alpha"), found("雨"))
        // (全角 and 半角 are the same letters)
        assertEquals(listOf("Alpha"), found("ＡＬＰＨＡ"))
        assertEquals(listOf("ミスター"), found("ﾐｽﾀｰ"))
        assertEquals(emptyList<String>(), found("nothing"))
        assertEquals(five.map { it.title }, found("   "))
    }

    @Test fun `what plays is the list as it is, or as the table shows it`() {
        val t = table()
        val heard = ArrayList<Pair<List<Int>?, Int?>>()
        val does = TableDoes({ o, at -> heard += o to at })
        t.play(t.keyOf("ミスター"), does); t.playAll(does)
        t.press(TableSort.LENGTH, false)
        t.play(t.keyOf("ミスター"), does); t.playAll(does)
        assertEquals(listOf(null to 2, null to null, listOf(1, 2, 3, 0, 4) to 1, listOf(1, 2, 3, 0, 4) to null), heard)
        // (a song that is no longer shown plays nothing)
        heard.clear()
        TrackTable(find = "beta").apply { take(TableSong.of(five)); play(keyOf("ミスター"), does); play(keyOf("beta"), does) }
        assertEquals(listOf<Pair<List<Int>?, Int?>>(listOf(3) to 0), heard)
    }

    @Test fun `Ctrl picks one more or less, Shift all from the last one`() {
        val t = table()
        t.press(t.keyOf("Alpha"))
        assertEquals(listOf("Alpha"), t.pickedTitles())
        t.press(t.keyOf("beta"), shift = true)
        assertEquals(listOf("Alpha", "ミスター", "beta"), t.pickedTitles())
        // (from the same one the other way)
        t.press(t.keyOf("하늘"), shift = true)
        assertEquals(listOf("하늘", "Alpha"), t.pickedTitles())
        t.press(t.keyOf("가을"), ctrl = true)
        assertEquals(listOf("하늘", "Alpha", "가을"), t.pickedTitles())
        t.press(t.keyOf("하늘"), ctrl = true)
        assertEquals(listOf("Alpha", "가을"), t.pickedTitles())
        // (in the table's order, whatever that is; and a row of them goes by it as well)
        t.press(TableSort.LENGTH, false)
        t.press(t.keyOf("Alpha")); t.press(t.keyOf("beta"), shift = true)
        assertEquals(listOf("Alpha", "ミスター", "beta"), t.pickedTitles())
        t.press(t.keyOf("ミスター"))
        assertEquals(listOf("ミスター"), t.pickedTitles())
        t.all()
        assertEquals(5, t.picked.size)
        // (gone from the list, gone from the picked)
        t.take(TableSong.of(five.take(2)))
        assertEquals(setOf(t.songs[0].key, t.songs[1].key), t.picked)
        assertNull(t.cursor)
    }

    @Test fun `the second press of a double click is on the same song and soon`() {
        val t = table()
        assertFalse(t.twice("a", 1000, 500))
        assertTrue(t.twice("a", 1400, 500))
        // (a third is a first again)
        assertFalse(t.twice("a", 1500, 500))
        assertFalse(t.twice("b", 1600, 500))
        assertFalse(t.twice("b", 2200, 500))
        assertTrue(t.twice("b", 2300, 500))
    }

    @Test fun `songs let go where they stand stay there`() {
        assertTrue(TrackTable.stays(listOf(2), 2))
        assertFalse(TrackTable.stays(listOf(2), 1))
        assertTrue(TrackTable.stays(listOf(2, 3), 2))
        assertFalse(TrackTable.stays(listOf(2, 4), 2))
        assertTrue(TrackTable.stays(emptyList(), 0))
    }

    /** The phone's rows use the same table (browse/SongEdit.kt): moved by a step, and making room for the one in the hand. */
    @Test fun `songs go a step or all the way together and the others make room`() {
        fun to(held: List<Int>, by: Int, far: Boolean = false) = TrackTable.stepped(held, 6, by, far)
        assertEquals(1, to(listOf(2), -1))
        assertEquals(3, to(listOf(2), 1))
        // (apart: they come together, one place on from the first or the last of them)
        assertEquals(0, to(listOf(1, 3), -1))
        assertEquals(3, to(listOf(1, 3), 1))
        assertEquals(0, to(listOf(1, 3), -1, far = true))
        assertEquals(4, to(listOf(1, 3), 1, far = true))
        // (at the end already; apart at the end they still come together)
        assertNull(to(listOf(0, 1), -1)); assertNull(to(listOf(4, 5), 1)); assertNull(to(listOf(5), 1, far = true)); assertNull(to(emptyList(), 1))
        assertEquals(0, to(listOf(0, 2), -1))
        assertEquals(4, to(listOf(3, 5), 1))
        assertNull(to((0..5).toList(), 1))

        // (the row at 2 over the one at 4: 3 and 4 go up, it goes behind them; over the one at 0: 0 and 1 go down)
        assertEquals(5, TrackTable.instead(2, 4)); assertEquals(0, TrackTable.instead(2, 0)); assertEquals(-1, TrackTable.instead(2, 2))
        assertEquals(listOf(0, 0, 0, -1, -1, 0), (0..5).map { TrackTable.aside(it, 2, 5) })
        assertEquals(listOf(1, 1, 0, 0, 0, 0), (0..5).map { TrackTable.aside(it, 2, 0) })
        assertEquals(List(6) { 0 }, (0..5).map { TrackTable.aside(it, 2, -1) })
    }
}
