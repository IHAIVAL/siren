package com.oneuibook.siren.next.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R

/** A provider's name in the lists (old LyricsProviders names; the Korean ones from the strings). */
@Composable
fun providerName(id: String): String = when (id) {
    "apple_ttml" -> com.oneuibook.siren.next.lyrics.AppleTtml.NAME; "netease" -> "NetEase Cloud Music"; "lrclib" -> "LRCLIB"; "qq" -> "QQ Music"; "kugou" -> "Kugou Lyrics"
    com.oneuibook.siren.next.lyrics.MoreSync.LYRICSPLUS -> "LyricsPlus"; com.oneuibook.siren.next.lyrics.MoreSync.BETTER -> "BetterLyrics"
    com.oneuibook.siren.next.lyrics.MoreSync.PORTATO -> "BetterLyrics Portato"; com.oneuibook.siren.next.lyrics.MoreSync.UNISON -> "Unison"
    com.oneuibook.siren.next.lyrics.MoreSync.YTM -> stringResource(R.string.lyr_src_ytm)
    "tistory" -> stringResource(R.string.lyr_src_tistory); "web" -> stringResource(R.string.lyr_src_web); "namu" -> stringResource(R.string.lyr_src_namu)
    "youtube" -> "YouTube"; "genius" -> "Genius"; "yure" -> "yure.me"; LyricsPrefs.WEB_ROW -> stringResource(R.string.lyr_src_web_pages); com.oneuibook.siren.next.lyrics.Fill.LOOSE -> stringResource(R.string.lyr_src_loose); else -> id
}
