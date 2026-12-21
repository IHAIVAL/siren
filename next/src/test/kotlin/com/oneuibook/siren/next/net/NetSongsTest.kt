package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A server's scan as 내 기기 음악's songs (plan 4.2, 4.3): ids, albums, names when the tags lack them. */
class NetSongsTest {
    private val s = NetServer("0a1b2c3d", NetServer.SMB, "PC", "pc", 445, "Music", listOf("Albums"))

    private fun f(path: String, key: String = NetNames.hash(path), tagged: Boolean = false, title: String = "", artist: String = "",
                  album: String = "", albumArtist: String = "", track: Int = 0, disc: Int = 0) =
        NetFile(key, path, 100, 1, 500, tagged, title, artist, album, albumArtist, track, disc, 1000)

    private fun songs(vararg files: NetFile, covers: Map<String, String> = emptyMap(), merge: Boolean = true) =
        NetSongs.of(s, NetIndex(files.toList(), covers, 1), merge, "Unknown") { k -> "art:$k" }

    @Test fun idsAreTheServersAndTheKeys() {
        val r = songs(f("Albums/Artist/Album/01 - One.flac", key = "00112233445566aa"))
        val t = r.songs.single()
        assertEquals("local:net.0a1b2c3d.00112233445566aa", t.trackId.value)
        assertEquals("0a1b2c3d.00112233445566aa", t.net)
        assertEquals("net:0a1b2c3d.00112233445566aa", t.uri)
        assertEquals(0L, t.id)
        assertTrue(t.streamed)
        assertTrue(t.albumKey.startsWith("lalbumn:0a1b2c3d:"))
        assertEquals("art:" + t.albumKey, t.art)
        assertEquals("0a1b2c3d" to "00112233445566aa", NetSongs.split(t.net!!))
    }

    @Test fun namesFillWhatTheTagsLack() {
        val t = songs(f("Albums/Artist/Album/03 - Three.flac")).songs.single()
        assertEquals("Three", t.title); assertEquals(3, t.trackNo)
        assertEquals("Album", t.album); assertEquals("Artist", t.artist)
        // (straight in a chosen folder: no artist from a folder name)
        val u = songs(f("Albums/Song.mp3")).songs.single()
        assertEquals("Unknown", u.artist); assertEquals("Albums", u.album)
    }

    @Test fun tagsWin() {
        val t = songs(f("Albums/x/y/01 - a.flac", tagged = true, title = "Real", artist = "Who", album = "LP", track = 9)).songs.single()
        assertEquals("Real", t.title); assertEquals("Who", t.artist); assertEquals("LP", t.album); assertEquals(9, t.trackNo)
    }

    @Test fun albumsByAlbumArtistAcrossFoldersElseByFolder() {
        val a = songs(
            f("Albums/A/LP/1.flac", tagged = true, title = "1", album = "LP", albumArtist = "Band"),
            f("Albums/B/LP/2.flac", tagged = true, title = "2", album = "LP", albumArtist = "Band"),
            f("Albums/C/Hits/1.flac", tagged = true, title = "3", album = "Hits"),
            f("Albums/D/Hits/1.flac", tagged = true, title = "4", album = "Hits"),
        ).songs
        assertEquals(a[0].albumKey, a[1].albumKey)
        assertNotEquals(a[2].albumKey, a[3].albumKey)   // same name, no album artist, other folders: two albums
    }

    @Test fun discFoldersAreOneAlbumWhenMerging() {
        val l = songs(f("Albums/Band/Live/CD1/01 - a.flac"), f("Albums/Band/Live/CD2/01 - b.flac"),
            covers = mapOf("Albums/Band/Live" to "Albums/Band/Live/cover.jpg"))
        assertEquals(l.songs[0].albumKey, l.songs[1].albumKey)
        assertEquals(listOf(1, 2), l.songs.map { it.disc })
        assertEquals("Live", l.songs[0].album)
        assertEquals("Band", l.songs[0].artist)
        val art = l.art.getValue(l.songs[0].albumKey)
        assertEquals("Albums/Band/Live/cover.jpg", art.cover)
        assertEquals("Albums/Band/Live/CD1/01 - a.flac", art.song)
        val apart = songs(f("Albums/Band/Live/CD1/01 - a.flac"), f("Albums/Band/Live/CD2/01 - b.flac"), merge = false).songs
        assertNotEquals(apart[0].albumKey, apart[1].albumKey)
    }

    @Test fun discNamesInAlbumTagsMergeToo() {
        val l = songs(f("Albums/x/1.flac", tagged = true, title = "a", album = "Best (Disc 1)", albumArtist = "Z"),
            f("Albums/y/1.flac", tagged = true, title = "b", album = "Best (Disc 2)", albumArtist = "Z")).songs
        assertEquals(l[0].albumKey, l[1].albumKey)
        assertEquals("Best", l[0].albumGroup)
        assertEquals(listOf(1, 2), l.map { it.disc })
    }

    @Test fun anAlbumWithoutAFolderPictureUsesItsFirstSong() {
        val r = songs(f("Albums/A/LP/02 - b.flac"), f("Albums/A/LP/01 - a.flac"))
        val art = r.art.values.single()
        assertNull(art.cover)
        assertEquals("Albums/A/LP/01 - a.flac", art.song)
    }

    @Test fun splitRefusesOddTokens() {
        assertNull(NetSongs.split("nodot")); assertNull(NetSongs.split(".x")); assertNull(NetSongs.split("x."))
    }
}
