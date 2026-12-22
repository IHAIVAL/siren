package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.LyricsProvider
import com.oneuibook.siren.next.core.ffi.lyricsParseAny
import com.oneuibook.siren.next.core.ffi.lyricsParseKaraoke
import com.oneuibook.siren.next.core.ffi.lyricsParseLyricsPlus
import com.oneuibook.siren.next.core.ffi.lyricsParseUnison
import com.oneuibook.siren.next.core.ffi.lyricsPlusLastGood
import com.oneuibook.siren.next.core.ffi.lyricsPlusMirrors
import com.oneuibook.siren.next.core.ffi.lyricsPlusSetLastGood
import com.oneuibook.siren.next.core.ffi.moreSyncAllowed
import com.oneuibook.siren.next.core.wire

/*
 * More synced-lyrics sources, ported from upstream Prism (MIT, Bundelldebug/prism-music-android 2787891,
 * LyricsSources.java "B1A1"; user 12-12 "프리즘도 재탐구 · 신기능도", items 1–4 picked):
 *
 *  - LyricsPlus     the YouLy+ backend on volunteer mirrors, all raced at once, the last one that answered asked first
 *  - BetterLyrics   Apple Music TTML through the BetterLyrics backend (lyrics-api.boidu.dev/getLyrics)
 *  - BL Portato     QQ Music karaoke timing through the same backend (/qq/getLyrics)
 *  - Unison         community-submitted lyrics (TTML, LRC or plain; unison.boidu.dev)
 *  - YouTube Music  a YouTube Music song's own Lyrics tab ([YtmLyricsSource], "ytm:" songs only)
 *
 * All are unofficial community hosts, like Apple's TTML (an exception to CLAUDE.md written in PROGRESS): optional, on by
 * default, every failure ignored. Only https and only their own hosts; what is sent is the title, artist, album and length
 * (no account, no token). They are word-sync backups after Apple's TTML (Settings > Lyrics). Asked and read in the core
 * (core/siren-lyrics, find/more.rs, formats.rs).
 */
object MoreSync {
    const val LYRICSPLUS = "lyricsplus"
    const val BETTER = "betterlyrics"
    const val PORTATO = "portato"
    const val UNISON = "unison"
    const val YTM = "ytm_lyrics"

    /** The new ids in their built-in order (right after Apple's TTML). */
    val IDS = listOf(LYRICSPLUS, BETTER, PORTATO, UNISON, YTM)

    /** The LyricsPlus mirrors (upstream LP_MIRRORS). */
    val LP_MIRRORS: List<String> get() = lyricsPlusMirrors(false)

    /** https, one of these sources' hosts exactly, no user part, the default port. */
    fun allowed(url: String?): Boolean = moreSyncAllowed(url.wire())

    // ------------------------------------------------------------------ wire formats (upstream parseAny)
    /** TTML, QRC / YRC karaoke, LRC or plain text, possibly in one to three JSON envelopes. */
    fun parseAny(raw: String?, wantKorean: Boolean = true): Lyrics? = lyricsParseAny(raw.wire(), wantKorean)?.app()

    /** QRC (`text(start,dur)`) and YRC (`(start,dur,0)text`) karaoke lines, or null when it is neither. */
    fun karaoke(v: String): Lyrics? = lyricsParseKaraoke(v.wire())?.app()
}

/**
 * LyricsPlus (`/v2/lyrics/get`): every mirror asked at once, the first good answer wins and its mirror is asked first
 * next time (upstream lyricsPlus). Syllables marked as background vocals are left out, as the TTML reader does.
 */
class LyricsPlus(http: LyricsHttp, isrcOf: (String) -> String? = { null }) : CoreProvider(LyricsProvider.lyricsPlus(LyricsHttp.net(http), asking(isrcOf))) {
    companion object {
        /** The mirror that answered last, asked first (process-wide, as upstream). */
        var lastGood: String?
            get() = lyricsPlusLastGood()
            set(host) = lyricsPlusSetLastGood(host)

        fun hosts(): List<String> = lyricsPlusMirrors(true)

        /** One answer: `lyrics[]` of `{time, duration, text, syllabus[{time, duration, text, isBackground}]}` (ms). */
        fun parse(body: String?): Lyrics? = lyricsParseLyricsPlus(body.wire())?.app()
    }
}

/** BetterLyrics: Apple Music's TTML ([portato] false) or QQ Music's karaoke timing ([portato] true, "BL Portato"). */
class BetterLyrics(http: LyricsHttp, portato: Boolean) : CoreProvider(LyricsProvider.betterLyrics(LyricsHttp.net(http), portato))

/** Unison: `{success, data: {lyrics, format, syncType}}`, the lyrics as TTML, LRC or plain text. */
class Unison(http: LyricsHttp) : CoreProvider(LyricsProvider.unison(LyricsHttp.net(http))) {
    companion object {
        fun parse(body: String?, wantKorean: Boolean = true): Lyrics? = lyricsParseUnison(body.wire(), wantKorean)?.app()
    }
}

/**
 * A YouTube Music song's own Lyrics tab (upstream LyricsSources.youtubeMusic): only for songs played from YouTube Music
 * (key "ytm:<video id>"), the very recording, so its length is the track's. [read]: the tab as LRC when YouTube Music
 * times it (`timedLyricsData`), else its plain text, or null ([com.oneuibook.siren.next.ytm.YtmCatalog.lyrics]).
 */
class YtmLyricsSource(read: (String) -> String?) : CoreProvider(LyricsProvider.ytmTab(asking(read)))
