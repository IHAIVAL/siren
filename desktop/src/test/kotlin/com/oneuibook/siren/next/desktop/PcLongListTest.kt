package com.oneuibook.siren.next.desktop

import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_TABLE_NAMES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** Audit BROWSE1-2 in the PC's table: a Spotify playlist longer than one page of Spotify's. */
@OptIn(InternalComposeUiApi::class)
class PcLongListTest : PcWindowRig() {
    private fun name(i: Int) = "곡 %03d".format(i)
    override val answers: Map<String, String> by lazy {
        fun entries(of: IntRange) = of.joinToString { i -> """{"type":"track","id":"s$i","uri":"spotify:track:s$i","name":"${name(i)}","duration_ms":180000,"artists":[{"name":"가수","id":"a","uri":"spotify:artist:a"}],
            "album":{"type":"album","id":"b","uri":"spotify:album:b","name":"앨범","images":[],"artists":[{"name":"가수"}]}}""".let { t -> """{"item":$t,"track":$t}""" } }
        fun page(of: IntRange, next: String?) = """{"total":120,"limit":50,"offset":${of.first - 1},"next":${next?.let { "\"https://api.spotify.com/v1/playlists/long/items?offset=$it&limit=50\"" }},"items":[${entries(of)}]}"""
        super.answers + mapOf(
            "/playlists/long" to """{"type":"playlist","id":"long","uri":"spotify:playlist:long","name":"긴 목록","images":[],"owner":{"display_name":"맨하탄","id":"me"},"items":${page(1..50, "50")}}""",
            "/playlists/long/items?offset=50&limit=50" to page(51..100, "100"),
            "/playlists/long/items?offset=100&limit=50" to page(101..120, null))
    }

    @Test fun `a long playlist put in another order is all of it`() {
        signIn()
        EventQueue.invokeAndWait { app.browse.open(Route.Detail(BrowseItem("playlist", "long", "spotify:playlist:long", "긴 목록"))) }
        shot("long_open")
        assertTrue("the first song", findAll(words = name(1)).isNotEmpty())
        assertTrue("no count of a part", findAll { n -> n.config.toString().contains("50곡") }.isEmpty())
        // (by title, then the other way round: the last song of all on top)
        val names = find(TAG_TABLE_NAMES)
        repeat(2) { findAll(words = "제목").first { names.contains(it.center) }.center.let { click(it.x, it.y) }; shot("long_by_title", 1f) }
        val end = System.nanoTime() + 10_000_000_000
        while (findAll(words = name(120)).isEmpty() && System.nanoTime() < end) shot("long_by_title", 0.3f)
        assertTrue("the 120th song on top", findAll(words = name(120)).isNotEmpty())
        assertTrue("the count of all", findAll { n -> n.config.toString().contains("120곡") }.isNotEmpty())
        assertEquals("each page asked once", listOf(50, 100), asked.filter { it.contains("/playlists/long/items") }.map { it.substringAfter("offset=").substringBefore('&').toInt() })
    }
}
