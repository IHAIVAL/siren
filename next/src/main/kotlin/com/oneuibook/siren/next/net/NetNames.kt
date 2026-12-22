package com.oneuibook.siren.next.net

import java.security.MessageDigest
import java.util.Locale

/** What a server's file names say before the tags are read (plan 5.1 step 1), and the names the scan looks for. */
object NetNames {
    /** The music files the phone's player plays (by extension, case ignored). */
    val AUDIO = setOf("mp3", "flac", "m4a", "mp4", "aac", "ogg", "oga", "opus", "wav", "aif", "aiff", "mka", "ape", "wv", "3gp")

    private val IMAGE = setOf("jpg", "jpeg", "png", "webp")

    /** A folder's picture names, best first (plan 5.2). */
    private val COVER = listOf("cover", "folder", "front", "album")

    /** Folders never walked: hidden ones, Windows' and NAS' own. */
    private val SKIP = setOf("\$recycle.bin", "system volume information", "@eadir", "#recycle", "#snapshot", "@recycle", "lost+found")

    fun ext(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    fun isAudio(name: String): Boolean = !name.startsWith("._") && ext(name) in AUDIO
    fun isImage(name: String): Boolean = !name.startsWith("._") && ext(name) in IMAGE
    fun isLyrics(name: String): Boolean = !name.startsWith("._") && ext(name) == "lrc"
    fun skipDir(name: String): Boolean = name.startsWith(".") || name.lowercase(Locale.ROOT) in SKIP

    /** The folder's cover among its pictures ([images]: names), or null: a cover name first, else its only picture. */
    fun cover(images: List<String>): String? {
        if (images.isEmpty()) return null
        for (c in COVER) images.firstOrNull { it.substringBeforeLast('.').lowercase(Locale.ROOT) == c }?.let { return it }
        return images.singleOrNull()
    }

    /** (disc, track, title) read off a file name: "01 - Title.flac", "1-03 Title.mp3", "2.05. Title.m4a". */
    data class FromName(val disc: Int, val track: Int, val title: String)

    // (two digits or more, or one followed by a mark: "7 rings" stays a title)
    private val NUMBERED = Regex("^(?:(\\d{1,2})[-.](\\d{1,3})(?=[\\s\\-._)])|(\\d{2,3})(?=[\\s\\-._)])|(\\d)(?=\\s*[-._)]))\\s*[-._)]*\\s*(.+)$")

    fun fromName(fileName: String): FromName {
        val base = NetText.shown(fileName).substringBeforeLast('.').trim()
        val m = NUMBERED.matchEntire(base) ?: return FromName(0, 0, base.ifEmpty { NetText.shown(fileName) })
        val title = m.groupValues[5].trim().trimStart('-', '.', '_', ')', ' ')
        if (title.isEmpty()) return FromName(0, 0, base)
        val g = m.groupValues
        return if (g[1].isNotEmpty()) FromName(g[1].toInt(), g[2].toInt(), title)
        else FromName(0, (g[3].ifEmpty { g[4] }).toInt(), title)
    }

    // (a folder that holds one disc of an album: "CD1", "Disc 2", "디스크 3")
    private val DISC_DIR = Regex("^\\s*(?:disc|disk|cd|디스크)\\s*[\\.#_-]?\\s*(\\d{1,2})\\s*$", RegexOption.IGNORE_CASE)

    /** The disc number when [dirName] is a disc folder ("CD 2"), else 0. */
    fun discDir(dirName: String): Int = DISC_DIR.matchEntire(dirName)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** SHA-1 of [s] (UTF-8), its first 16 hex digits: songs' and albums' ids. */
    fun hash(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }.substring(0, 16)
    }
}
