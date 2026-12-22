package com.oneuibook.siren.next.golden

import com.oneuibook.siren.next.lyrics.AppleTtml
import com.oneuibook.siren.next.lyrics.Genius
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsCand
import com.oneuibook.siren.next.lyrics.LyricsJson
import com.oneuibook.siren.next.lyrics.LyricsPlus
import com.oneuibook.siren.next.lyrics.LyricsText
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.lyrics.LyricsTitle
import com.oneuibook.siren.next.lyrics.MoreSync
import com.oneuibook.siren.next.lyrics.PageLine
import com.oneuibook.siren.next.lyrics.Pairs
import com.oneuibook.siren.next.lyrics.Romaji
import com.oneuibook.siren.next.lyrics.SyncOrder
import com.oneuibook.siren.next.lyrics.Ttml
import com.oneuibook.siren.next.lyrics.Unison
import org.json.JSONObject

private fun JSONObject.lyrics(k: String = "lyrics"): Lyrics = one(k)
private fun JSONObject.keep(): Pairs.Keep = one("keep")

/** Synced lyrics read, put in order, and joined with a page's Korean lines and the way they sound. */
internal val lyricsTopics = listOf(
    // ---- the files the providers answer with
    Calls("lyrics/lrc", "LyricsText.parse") { LyricsText.parse(it.text("synced"), it.text("plain")) },
    Calls("lyrics/yrc", "LyricsText.parseYrc") { LyricsText.parseYrc(it.text("text")) },
    Calls("lyrics/any", "MoreSync.parseAny") { MoreSync.parseAny(it.text("raw"), it.optBoolean("wantKorean")) },
    Calls("lyrics/lyrics-plus", "LyricsPlus.parse") { LyricsPlus.parse(it.text("body")) },
    Calls("lyrics/unison", "Unison.parse") { Unison.parse(it.text("body"), it.optBoolean("wantKorean")) },
    Calls("lyrics/ttml", "Ttml.parse") { Ttml.parse(it.text("xml"), it.optBoolean("wantKorean")) },
    Calls("lyrics/ttml-time", "Ttml.time") { Ttml.time(it.text("s")) },
    Calls("lyrics/store", "LyricsJson.from, to (a song's lyrics as the phone keeps them)") {
        val l = LyricsJson.from(it.getJSONObject("json"))
        mapOf("lyrics" to l, "json" to LyricsJson.to(l))
    },
    // ---- which answer is taken
    Calls("lyrics/rank", "SyncOrder.rank (each candidate's order, best first)") { SyncOrder.rank(it.list("cands"), it.optLong("trackMs")).map { c -> c.order } },
    Calls("lyrics/title", "LyricsText.cleanTitle, norm, scripts; LyricsTitle.isLatinOnly, isJapaneseTitle; LyricsBorrow.isSpeedVersion") {
        val s = it.getString("s")
        mapOf("clean" to LyricsText.cleanTitle(s), "norm" to LyricsText.norm(s), "scripts" to LyricsText.scripts(s), "latinOnly" to LyricsTitle.isLatinOnly(s),
            "japanese" to LyricsTitle.isJapaneseTitle(s), "speedVersion" to LyricsBorrow.isSpeedVersion(s))
    },
    Calls("lyrics/same-title", "LyricsText.sameTitle, versionMismatch") {
        mapOf("same" to LyricsText.sameTitle(it.getString("want"), it.getString("found")), "otherVersion" to LyricsText.versionMismatch(it.getString("want"), it.getString("found")))
    },
    Calls("lyrics/same-artist", "LyricsText.primaryArtist, sameArtist") {
        val p = LyricsText.primaryArtist(it.getString("want"))
        mapOf("primary" to p, "same" to LyricsText.sameArtist(p, it.getString("found")))
    },
    Calls("lyrics/unrelated", "LyricsText.unrelated") {
        LyricsText.unrelated(it.getString("artist"), it.getString("title"), it.getString("foundTitle"), it.getString("foundArtists"), it.optBoolean("lengthsClose"))
    },
    Calls("lyrics/apple-ranked", "AppleTtml.ranked, dropped") {
        val hits = it.list<AppleTtml.Hit>("hits")
        mapOf("ranked" to AppleTtml.ranked(hits, it.one("query")), "dropped" to AppleTtml.dropped(hits, it.one("query")))
    },
    Calls("lyrics/apple-file-fits", "AppleTtml.fileFits") { AppleTtml.fileFits(it.optLong("fileMs"), it.one("cand"), it.one("query")) },
    Calls("lyrics/original-title", "LyricsTitle.pick") { LyricsTitle.pick(it.getString("title"), it.getString("artist"), it.optLong("durationMs"), it.list<LyricsCand>("cands")) },
    Calls("lyrics/original-title-genius", "LyricsTitle.originalTitleIn") { LyricsTitle.originalTitleIn(it.getString("artist"), it.getString("title"), it.list<Genius.Hit>("hits")) },
    Calls("lyrics/reads-same", "LyricsTitle.readsSame") { LyricsTitle.readsSame(it.getString("latin"), it.getString("japanese")) },
    // ---- the lines themselves
    Calls("lyrics/credit", "LyricsText.isCreditLine, creditInKorean") {
        val s = it.getString("s")
        mapOf("credit" to LyricsText.isCreditLine(s), "korean" to LyricsText.creditInKorean(s))
    },
    Calls("lyrics/vocal-ms", "LyricsText.vocalMs") { LyricsText.vocalMs(it.getString("s")) },
    Calls("lyrics/fit-ends", "LyricsText.fitEnds") { LyricsText.fitEnds(it.lyrics(), it.optLong("trackMs")) },
    Calls("lyrics/dual-korean", "LyricsText.mergeDualKorean, mixedKorean, needsKorean") {
        val l = it.lyrics()
        mapOf("mixed" to LyricsText.mixedKorean(l), "needsKorean" to LyricsText.needsKorean(l), "merged" to LyricsText.mergeDualKorean(l))
    },
    Calls("lyrics/merge-translation", "LyricsText.mergeTranslation") { LyricsText.mergeTranslation(it.lyrics(), it.lyrics("trans")) },
    Calls("lyrics/line-at", "Lyrics.lineAt (one answer for each of at)") { val l = it.lyrics(); it.getJSONArray("at").let { a -> (0 until a.length()).map { i -> l.lineAt(a.getLong(i)) } } },
    // ---- a page's lines beside them
    Calls("lyrics/page-line-kind", "Pairs.noFootnotes, isMetaLine, isRomajiLine, isJunkLine, hasLetters") {
        val s = it.getString("s")
        mapOf("text" to Pairs.noFootnotes(s), "meta" to Pairs.isMetaLine(s), "romaji" to Pairs.isRomajiLine(s), "junk" to Pairs.isJunkLine(s), "letters" to Pairs.hasLetters(s))
    },
    Calls("lyrics/page-pairs", "Pairs.fromSequential") { Pairs.fromSequential(it.texts("lines")) },
    Calls("lyrics/page-ordered", "Pairs.ordered") { Pairs.ordered(it.list("pairs")) },
    Calls("lyrics/page-retime", "Pairs.retime") { Pairs.retime(it.lyrics(), it.list("pairs"), it.optBoolean("wantKorean"), it.keep()) },
    Calls("lyrics/page-lay", "Pairs.lay") { Pairs.lay(it.lyrics(), it.list("pairs"), it.optBoolean("wantKorean"), it.keep()) },
    Calls("lyrics/page-overlay", "Pairs.overlay") { Pairs.overlay(it.lyrics(), it.list("pairs"), it.optBoolean("wantKorean")) },
    Calls("lyrics/page-apply", "Pairs.apply (the lyrics and how many lines were paired)") { Pairs.apply(it.lyrics(), it.list("pairs")) },
    Calls("lyrics/repeats", "Pairs.repeats") { Pairs.repeats(it.lyrics()) },
    Calls("lyrics/similarity", "Pairs.similarity", 1e-5) { Pairs.similarity(it.getString("a"), it.getString("b")) },
    // ---- how they sound in Hangul
    Calls("lyrics/kana-to-hangul", "Romaji.kanaToHangul") { Romaji.kanaToHangul(it.text("s")) },
    Calls("lyrics/romaji-to-hangul", "Romaji.romajiToHangul") { Romaji.romajiToHangul(it.text("s")) },
    Calls("lyrics/romaji-fill", "Romaji.isJapanese, fill") { mapOf("japanese" to Romaji.isJapanese(it.lyrics()), "filled" to Romaji.fill(it.lyrics(), it.one<Lyrics?>("romaji"))) },
    // ---- another recording's timing
    Calls("lyrics/borrow", "LyricsBorrow.forTrack", 1e-6) {
        LyricsBorrow.forTrack(it.one<Lyrics?>("lyrics"), it.text("title"), it.optLong("trackMs"), it.optLong("savedStartMs", -1), it.text("note"), it.optDouble("trackBpm", 0.0).toFloat())
    },
    Calls("lyrics/borrow-rate", "LyricsBorrow.rateFor, guessStartMs, otherLength, isLooseLength", 1e-9) {
        val src = it.optLong("srcMs"); val track = it.optLong("trackMs")
        val rate = LyricsBorrow.rateFor(it.text("title"), src, track, it.optDouble("trackBpm", 0.0).toFloat(), it.optDouble("srcBpm", 0.0).toFloat())
        mapOf("rate" to rate, "startMs" to LyricsBorrow.guessStartMs(it.optLong("firstMs"), src, track, rate), "otherLength" to LyricsBorrow.otherLength(track, src),
            "loose" to LyricsBorrow.isLooseLength(track, src))
    },
    // ---- what the page draws and when
    Calls("lyrics/timeline", "LyricsTimeline.shown, slot (one slot for each of at)") {
        val shown = LyricsTimeline.shown(it.lyrics(), it.optBoolean("sing"), it.optBoolean("preview"), it.optBoolean("koreanCredits"))
        val at = it.getJSONArray("at")
        mapOf("lines" to shown, "slots" to (0 until at.length()).map { i -> slot(LyricsTimeline.slot(shown, at.getLong(i))) })
    },
    Calls("lyrics/tag-line", "LyricsTimeline.isTagLine") { LyricsTimeline.isTagLine(it.getString("s")) },
)

private fun slot(s: LyricsTimeline.Slot): Map<String, Any?> = when (s) {
    is LyricsTimeline.Slot.Sung -> mapOf("sung" to s.index)
    is LyricsTimeline.Slot.Break -> mapOf("breakBefore" to s.next, "fromMs" to s.fromMs, "toMs" to s.toMs)
    LyricsTimeline.Slot.Quiet -> emptyMap()
}
