package com.oneuibook.siren.next.golden

import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.ytm.KanaReading
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmHandoff
import com.oneuibook.siren.next.ytm.YtmHandoff.Candidate
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmMatch
import org.json.JSONObject

/** The four same-song matchers (UnifiedPlaylists.match, YtmMatch, YtmFallback.pick, SirenApp.ytmSpotifyId) and what they are made of. */
internal val matchTopics = listOf(
    Calls("match/norm", "UnifiedPlaylists.norm") { UnifiedPlaylists.norm(it.text("s")) },
    Calls("match/same-song", "UnifiedPlaylists.sameSong") { UnifiedPlaylists.sameSong(it.text("title1"), it.text("artist1"), it.text("title2"), it.text("artist2")) },
    Calls("match/entry", "UnifiedPlaylists.match") { UnifiedPlaylists.match(it.one("want"), it.one("found")) },
    Calls("match/best", "UnifiedPlaylists.best (the place in found)") {
        val found = it.list<Entry>("found")
        UnifiedPlaylists.best(it.one("want"), found)?.let { b -> found.indexOfFirst { e -> e === b } }
    },
    Calls("match/unplayable", "UnifiedPlaylists.unplayable") {
        UnifiedPlaylists.unplayable(it.list("tracks"), it.optBoolean("permitted"), it.optBoolean("loaded"), it.texts("ids").toSet(), it.texts("uris").toSet()).sorted()
    },
    Calls("match/ytm-wanted", "YtmMatch.wanted, spotifyQueries, appleTerm") {
        YtmMatch.wanted(it.one("item"))?.let { w -> mapOf("wanted" to w, "spotifyQueries" to YtmMatch.spotifyQueries(w), "appleTerm" to YtmMatch.appleTerm(w)) }
    },
    Calls("match/ytm-elsewhere", "YtmHandoff.find") {
        val asked = ArrayList<String>()
        val r = YtmHandoff.find(it.one("item"), if (it.has("local")) it.list<Candidate>("local") else null, it.optBoolean("signedIn"),
            listOf(com.oneuibook.siren.next.state.Source.LOCAL, com.oneuibook.siren.next.state.Source.SPOTIFY), spotify = search(it, asked))
        mapOf("asked" to asked) + when (r) {
            is YtmHandoff.Result.Local -> mapOf("local" to r.id)
            is YtmHandoff.Result.Spotify -> mapOf("spotify" to r.uri)
            is YtmHandoff.Result.Missing -> mapOf("missing" to r.why)
        }
    },
    // (private in the app, so its loop is made again here from the same functions: a change of the loop itself is not seen)
    Calls("match/ytm-spotify-id", "SirenApp.ytmSpotifyId") {
        val w = YtmMatch.Wanted(it.getString("title"), it.getString("artist"), it.optLong("durationMs"), "")
        val asked = ArrayList<String>()
        val find = search(it, asked)
        val id = try {
            YtmMatch.spotifyQueries(w).firstNotNullOfOrNull { q ->
                YtmMatch.pickAllowingNamedApart(w, find(q), { c -> c.title }, { c -> c.artist }, { c -> c.durationMs })?.id
            } ?: ""
        } catch (e: IllegalStateException) { null }
        mapOf("asked" to asked, "id" to id)
    },
    Calls("match/fallback-pick", "YtmFallback.pick (the row's id)") { YtmFallback.pick(it.one("want"), it.list<YtmItem>("found"))?.id },
    Calls("match/fallback-version", "YtmFallback.otherVersion, lacksVersion") {
        mapOf("other" to YtmFallback.otherVersion(it.getString("want"), it.getString("found")), "lacks" to YtmFallback.lacksVersion(it.getString("want"), it.getString("found")))
    },
    Calls("match/fallback-queries", "YtmFallback.query, albumQuery") {
        val w = it.one<YtmFallback.Want>("want")
        mapOf("query" to YtmFallback.query(w), "albumQuery" to YtmFallback.albumQuery(w))
    },
    Calls("match/kana-reading", "KanaReading.same") { KanaReading.same(it.getString("a"), it.getString("b")) },
)

/** Spotify's answers of a case: `answers` by the text searched for, "fails" one whose search fails; none is an empty answer. */
private fun search(case: JSONObject, asked: MutableList<String>): (String) -> List<Candidate> = { q ->
    asked += q
    val a = case.optJSONObject("answers")
    check(a?.opt(q) != "fails") { "no answer" }
    a?.takeIf { it.has(q) }?.list<Candidate>(q).orEmpty()
}
