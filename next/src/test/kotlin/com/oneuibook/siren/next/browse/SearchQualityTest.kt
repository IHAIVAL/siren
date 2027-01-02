package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.golden.Golden
import com.oneuibook.siren.next.golden.GoldenJson
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmParse
import com.oneuibook.siren.next.ytm.YtmSearch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * How good the search is today (user's spec 01-02, sections 34.2 and 36.1), in numbers that can be put beside later ones.
 * golden/search-quality/ holds the terms with what each should find (cases.json), the songs (songs.json), YouTube Music's
 * real answers (answers.json) and today's score (now.json). It changes no rule and wants none changed: it fails only when a
 * term that was right goes wrong, or a wrong pairing or a song shown twice is new. Better ones are printed; GOLDEN_RECORD=1
 * writes them down.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SearchQualityTest {
    /** SEARCH_QUALITY_RAW=<folder>: answers.json anew from YouTube Music's own answers (golden/README.md). Uploaders' names are left out. */
    @Test fun readTheAnswersAnew() {
        val raw = System.getenv("SEARCH_QUALITY_RAW")?.let(::File)
        assumeTrue(raw != null)
        val out = raw!!.listFiles { f -> f.extension == "json" }!!.sortedBy { it.lastModified() }.map { f ->
            val q = f.nameWithoutExtension.chunked(2).map { it.toInt(16).toByte() }.toByteArray().toString(Charsets.UTF_8)
            val s = YtmParse.parseSearch(JSONObject(f.readText()), false)
            fun row(x: YtmItem) = x.copy(thumb = "", artistId = "", albumId = "").let { y ->
                if (y.videoType.endsWith("_UGC") || (y.kind == YtmKind.VIDEO && !y.official)) y.copy(artist = UPLOADER, subtitle = UPLOADER) else y
            }
            JSONObject().put("q", q).put("out", GoldenJson.encode(s.copy(top = s.top?.let(::row), songs = s.songs.map(::row), videos = s.videos.map(::row), artists = s.artists.filterNot { it.subtitle.startsWith("프로필") }.map(::row), albums = s.albums.map(::row), playlists = emptyList())))
        }
        File(dir, "answers.json").writeText(out.joinToString(",\n", "{\n\"format\": 1,\n\"answers\": [\n", "\n]\n}\n") { GoldenJson.line(it) })
    }

    private val dir = File(Golden.dir, "search-quality")
    private fun rows(file: String, key: String) = JSONObject(File(dir, "$file.json").readText()).getJSONArray(key).let { a -> (0 until a.length()).map(a::getJSONObject) }
    private fun JSONObject.list(key: String) = optJSONArray(key)?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty()

    private val songs by lazy { rows("songs", "songs").associateBy { it.getString("key") } }
    private val files by lazy {
        songs.values.filter { it.has("file") }.mapIndexed { i, s ->
            val f = s.getJSONObject("file")
            s.getString("key") to LocalSong(i + 1L, "content://" + s.getString("key"), f.optString("title", s.getString("title")), f.optString("artist", s.getString("artist")),
                s.getString("album"), i + 1L, s.getLong("sec") * 1000, 1000L - i, 1, 1, "lalbum:$i")
        }
    }
    private fun onSpotify(key: String): BrowseItem = songs.getValue(key).let { s ->
        val f = s.getJSONObject("spotify")
        val by = f.optString("artist", s.getString("artist"))
        BrowseItem("track", key, "spotify:track:$key", f.optString("title", s.getString("title")), by, artistName = by, durationMs = s.getLong("sec") * 1000, albumName = s.getString("album"))
    }

    /** The song of songs.json a row is; "?" before it: perhaps it (another cut of its video). Null: none of them. */
    private fun key(uri: String): String? = when {
        uri.startsWith("content://") -> uri.removePrefix("content://")
        uri.startsWith("spotify:track:") -> uri.removePrefix("spotify:track:")
        else -> uri.removePrefix("ytm:").let { id -> songs.values.firstNotNullOfOrNull { s -> if (id in s.list("ytm")) s.getString("key") else if (id in s.list("maybe")) "?" + s.getString("key") else null } }
    }

    /** One term's marks. Where the right one stands: 1 first, 2 among the first five, 3 further down, 4 not in the answer. */
    private class Mark(val group: String, val q: String, val at: LinkedHashMap<String, Int>, val first: String, val joined: Int, val wrong: List<String>, val missed: List<String>, val twice: List<String>, val junk: Int, /** Lines made of several rows, and those of them that hold another recording. */ val lines: Int, val badLines: Int)

    private fun place(l: List<Boolean>): Int = when (l.indexOf(true)) { -1 -> 4; 0 -> 1; in 1..4 -> 2; else -> 3 }

    private fun mark(c: JSONObject, answer: YtmSearch): Mark {
        val q = c.getString("q")
        val want = c.list("want")
        val named = c.list("artist")
        fun right(uri: String) = key(uri)?.removePrefix("?") in want
        val at = LinkedHashMap<String, Int>()
        val here = LocalLibrary.search(files.map { it.second }, q).map(LocalLibrary::item)
        val likes = files.map { (k, f) -> UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, k, "content://$k", f.title, f.artist, durationMs = f.durationMs) }
        val liked = SearchLiked.find(q, likes) { e -> BrowseItem("ltrack", "local:" + e.id, e.uri, e.title, e.artist, artistName = e.artist, durationMs = e.durationMs) }
        if (want.any { songs.getValue(it).has("file") }) { at["기기"] = place(here.map { right(it.uri) }); at["좋아요"] = place(liked.map { right(it.uri) }) }

        val youtube = Found.ofYtm(q, answer)
        val page = SearchUi.of(SearchAsk(q, true, SearchScope.YTM, listOf(Source.YTM)), emptyList()) { Answer(youtube, sent = true) }
        val shown = listOfNotNull(page.top) + page.songs
        fun fits(h: Hit) = if (named.isEmpty()) right(h.item.uri) else h.kind == SearchKind.ARTISTS && h.item.title in named
        val whole = shown + (if (named.isEmpty()) youtube.songs + youtube.videos else youtube.artists)
        if (want.isNotEmpty()) at["YouTube Music"] = place(shown.map(::fits)).let { if (it == 4 && whole.any(::fits)) 3 else it }

        // the same songs from three places: which rows the search makes one, and which are one
        val three = listOf(Found.songs(Source.LOCAL, here), Found.songs(Source.SPOTIFY, c.list("spotify").map(::onSpotify)), youtube.songs)
        val all = SearchMerge.of(three).flatten()
        val wrong = ArrayList<String>(); val missed = ArrayList<String>(); var joined = 0
        val lines = HashSet<Any>(); val bad = HashSet<Any>()
        for ((i, a) in all.withIndex()) for (b in all.drop(i + 1)) {
            val x = key(a.item.uri); val y = key(b.item.uri)
            if (a.src == b.src || x == null) continue
            val text = "${a.src.prefix} ${a.item.title} / ${a.item.artistName} = ${b.src.prefix} ${b.item.title} / ${b.item.artistName}"
            when {
                a.song === b.song -> {
                    lines += a.song
                    if (x == y) joined++ else if (y?.removePrefix("?") != x.removePrefix("?")) { wrong += text; bad += a.song }
                }
                x == y -> missed += text
            }
        }
        val everywhere = SearchUi.of(SearchAsk(q, true, SearchScope.ALL, listOf(Source.LOCAL, Source.SPOTIFY, Source.YTM)), emptyList()) { s ->
            Answer(when (s) { Source.LOCAL -> Found.ofLocal(q, here); Source.SPOTIFY -> Found(q, songs = three[1]); Source.YTM -> youtube }, sent = true)
        }
        val twice = (listOfNotNull(everywhere.top) + everywhere.songs).mapNotNull { key(it.item.uri)?.removePrefix("?") }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        val first = page.top?.item?.let { it.title + " / " + it.artistName.ifEmpty { it.subtitle } }.orEmpty()
        return Mark(c.getString("group"), q, at, first, joined, wrong, missed, twice.map { songs.getValue(it).getString("title") }, if (want.isEmpty()) here.size + liked.size + shown.size else 0, lines.size, bad.size)
    }

    private fun score(marks: List<Mark>): JSONObject {
        val sum = JSONObject()
        for (s in listOf("기기", "좋아요", "YouTube Music")) marks.mapNotNull { it.at[s] }.let { l ->
            sum.put(s, JSONObject().put("총", l.size).put("1위 맞음", l.count { it == 1 }).put("5위 안", l.count { it <= 2 }).put("아래에 있음", l.count { it == 3 }).put("못 찾음", l.count { it == 4 }))
        }
        return sum.put("합침", marks.sumOf { it.joined }).put("합친 줄", marks.sumOf { it.lines }).put("다른 녹음이 섞인 줄", marks.sumOf { it.badLines }).put("잘못 합침", marks.sumOf { it.wrong.size }).put("못 합침", marks.sumOf { it.missed.size })
            .put("같은 곡이 두 번 보인 검색어", marks.count { it.twice.isNotEmpty() }).put("없는 말에 결과를 보인 검색어", marks.count { it.junk > 0 })
    }

    private fun row(m: Mark) = JSONObject().put("group", m.group).put("q", m.q).put("at", JSONObject(m.at as Map<*, *>)).put("first", m.first).put("wrong", JSONArray(m.wrong)).put("missed", JSONArray(m.missed))
        .put("twice", JSONArray(m.twice)).put("junk", m.junk)

    @Test fun noTermFindsLessThanItDid() {
        val answers = rows("answers", "answers").associate { it.getString("q") to GoldenJson.decode(it.getJSONObject("out"), YtmSearch::class.java) as YtmSearch }
        val marks = rows("cases", "cases").map { mark(it, answers.getValue(it.getString("q"))) }
        val sum = score(marks)
        println("검색 품질 " + GoldenJson.line(sum))
        for (m in marks) println("  ${m.group} | ${m.q} | ${m.at} | 첫째: ${m.first}" + listOf("잘못 합침" to m.wrong, "못 합침" to m.missed, "두 번" to m.twice).filter { it.second.isNotEmpty() }.joinToString("") { " | ${it.first}: ${it.second}" })
        val now = File(dir, "now.json")
        if (Golden.recording) {
            now.writeText(marks.joinToString(",\n", "{\n\"format\": 1,\n\"sum\": ${GoldenJson.line(sum)},\n\"cases\": [\n", "\n]\n}\n") { GoldenJson.line(row(it)) })
            return
        }
        val was = rows("now", "cases").associateBy { it.getString("q") }
        val worse = ArrayList<String>()
        for (m in marks) {
            val w = was[m.q] ?: run { worse += "${m.q}: not in now.json (GOLDEN_RECORD=1 writes it)"; null } ?: continue
            for ((s, p) in m.at) w.getJSONObject("at").optInt(s).let { o -> if (p > o) worse += "${m.q}: $s $o -> $p" else if (p < o) println("better: ${m.q}: $s $o -> $p") }
            (m.wrong - w.list("wrong").toSet()).forEach { worse += "${m.q}: taken for one: $it" }
            (m.twice - w.list("twice").toSet()).forEach { worse += "${m.q}: shown twice: $it" }
            if (m.junk > w.optInt("junk")) worse += "${m.q}: ${m.junk} rows for a term of nothing"
        }
        assertEquals("the search finds less than now.json says\n" + worse.joinToString("\n"), 0, worse.size)
    }

    private companion object {
        const val UPLOADER = "(올린 사람)"
    }
}
