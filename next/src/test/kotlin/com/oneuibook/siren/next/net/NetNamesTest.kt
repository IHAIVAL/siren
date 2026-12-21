package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a server's file and folder names say before the tags are read (plan 5.1 step 1). */
class NetNamesTest {
    @Test fun numbersComeOffTitles() {
        assertEquals(NetNames.FromName(0, 1, "Title"), NetNames.fromName("01 - Title.flac"))
        assertEquals(NetNames.FromName(1, 3, "Title"), NetNames.fromName("1-03 Title.mp3"))
        assertEquals(NetNames.FromName(2, 5, "Title"), NetNames.fromName("2.05. Title.m4a"))
        assertEquals(NetNames.FromName(0, 7, "Title"), NetNames.fromName("07. Title.mp3"))
        assertEquals(NetNames.FromName(0, 3, "Title"), NetNames.fromName("3 - Title.mp3"))
        assertEquals(NetNames.FromName(0, 12, "봄날"), NetNames.fromName("12 봄날.flac"))
    }

    @Test fun titlesThatStartWithANumberStay() {
        assertEquals(NetNames.FromName(0, 0, "7 rings"), NetNames.fromName("7 rings.mp3"))
        assertEquals(NetNames.FromName(0, 0, "1979"), NetNames.fromName("1979.mp3"))
        assertEquals(NetNames.FromName(0, 0, "24K Magic"), NetNames.fromName("24K Magic.flac"))
        assertEquals(NetNames.FromName(0, 0, "Title"), NetNames.fromName("Title.mp3"))
    }

    @Test fun musicAndPicturesByExtension() {
        assertTrue(NetNames.isAudio("a.FLAC")); assertTrue(NetNames.isAudio("b.m4a")); assertTrue(NetNames.isAudio("c.opus"))
        assertFalse(NetNames.isAudio("cover.jpg")); assertFalse(NetNames.isAudio("._a.flac")); assertFalse(NetNames.isAudio("notes.txt"))
        assertTrue(NetNames.isImage("Folder.JPG"))
    }

    @Test fun coverPicturePick() {
        assertEquals("Cover.jpg", NetNames.cover(listOf("back.jpg", "Cover.jpg", "folder.png")))
        assertEquals("folder.png", NetNames.cover(listOf("back.jpg", "folder.png")))
        assertEquals("scan.jpg", NetNames.cover(listOf("scan.jpg")))
        assertNull(NetNames.cover(listOf("back.jpg", "inlay.jpg")))
        assertNull(NetNames.cover(emptyList()))
    }

    @Test fun discFoldersAndSkippedFolders() {
        assertEquals(2, NetNames.discDir("CD2")); assertEquals(1, NetNames.discDir("Disc 1")); assertEquals(3, NetNames.discDir("디스크 3"))
        assertEquals(0, NetNames.discDir("Abbey Road"))
        assertTrue(NetNames.skipDir(".git")); assertTrue(NetNames.skipDir("\$RECYCLE.BIN")); assertTrue(NetNames.skipDir("@eaDir"))
        assertFalse(NetNames.skipDir("Music"))
    }

    @Test fun hashIsShortAndStable() {
        assertEquals(16, NetNames.hash("a/b.flac").length)
        assertEquals(NetNames.hash("a/b.flac"), NetNames.hash("a/b.flac"))
        assertTrue(NetNames.hash("a/b.flac") != NetNames.hash("a/c.flac"))
    }

    @Test fun typedFoldersAreCleaned() {
        assertEquals("Music/Albums", netCleanPath("\\Music\\Albums\\"))
        assertEquals("", netCleanPath("/"))
        assertEquals("a/b", netCleanPath(" a / b "))
    }
}
