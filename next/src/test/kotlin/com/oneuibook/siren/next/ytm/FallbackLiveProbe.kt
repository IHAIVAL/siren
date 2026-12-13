package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.UrlHttp
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A networked probe, skipped unless SIREN_LIVE=1 (CI's ytm-probe workflow only; the cloud sessions get no song rows
 * from YouTube Music): the real search answers for the songs of the user's 12-13 recordings (폴백 모드 played another
 * song for BLOODY STREAM), each through the app's own [YtmFallback.query] and [YtmFallback.pick]. Song names only.
 */
@RunWith(RobolectricTestRunner::class)
class FallbackLiveProbe {
    private fun out(s: String) = println("PROBE $s")
    private fun row(y: YtmItem) = "${y.kind} ${y.id} [${y.videoType.removePrefix("MUSIC_VIDEO_TYPE_")}] '${y.title}' by '${y.artist}' sub '${y.subtitle}' ${y.durationMs / 1000}s"

    @Test fun probe() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        val catalog = YtmCatalog(UrlHttp, "ko", "KR")
        val wants = listOf(
            Triple("SPIN", "Kroi", 0L), Triple("死ぬか生きるか", "千葉雄喜", 0L), Triple("Dance with STEEL BALL RUN", "Yugo Kanno", 0L),
            Triple("Theme of Stone Ocean", "Yugo Kanno", 0L), Triple("il vento d'oro", "Yugo Kanno", 0L), Triple("BLOODY STREAM", "Coda", 0L),
            Triple("Heaven's falling down", "sana (sajou no hana)", 0L), Triple("STONE OCEAN", "ichigo from 岸田教団&THE明星ロケッツ", 0L),
            Triple("Distant Dreamer", "Duffy", 0L), Triple("夜に駆ける", "YOASOBI", 0L),
        )
        for ((title, artist, ms) in wants) {
            val w = YtmFallback.Want("spotify:track:probe", title, artist, ms)
            out("===== $title / $artist  query '${YtmFallback.query(w)}'")
            runCatching {
                val r = catalog.search(YtmFallback.query(w))
                out("top: " + (r.top?.let(::row) ?: "-"))
                r.songs.take(6).forEach { out("song: " + row(it)) }
                r.videos.take(4).forEach { out("video: " + row(it)) }
                val found = listOfNotNull(r.top) + r.songs + r.videos
                out("PICK: " + (YtmFallback.pick(w, found)?.let(::row) ?: "none"))
                // (which Songs filter gives song rows with their lengths: the app's, and the one ytmusicapi sends)
                for ((name, params) in listOf("app-filter" to YtmCatalog.PARAMS_SONGS, "std-filter" to "EgWKAQIIAWoMEA4QChADEAQQCRAF", "std-exact" to "EgWKAQIIAUICCAFqDBAOEAoQAxAEEAkQBQ%3D%3D")) {
                    runCatching { catalog.searchList(YtmFallback.query(w), params).take(4).forEach { out("$name: " + row(it)) } }
                        .onFailure { out("$name error: ${it.message}") }
                }
            }.onFailure { out("error: ${it.javaClass.simpleName}: ${it.message}") }
        }
    }
    /**
     * 2.8.2 (user 12-13: no songs in the phone's search; "당연히 있는 노래를 못찾고 있음"): the real rows as they came with
     * what the app's reading makes of each ([YtmCatalog.probe], the self test's row), and the album route alone, as
     * though the search had no song rows ([YtmFallback.albumTracks] then [YtmFallback.pick]). Song names only.
     */
    @Test fun rowsAndAlbumRoute() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        val catalog = YtmCatalog(UrlHttp, "ko", "KR")
        out("##### rows as they came: BLOODY STREAM Coda")
        runCatching { catalog.probe("BLOODY STREAM Coda", 8).lines().forEach { out("rows: $it") } }.onFailure { out("rows error: ${it.message}") }
        out("last search: " + catalog.lastSearch)
        val wants = listOf(
            YtmFallback.Want("spotify:track:probe1", "BLOODY STREAM", "Coda", 262_000, album = "BLOODY STREAM"),
            YtmFallback.Want("spotify:track:probe2", "il vento d'oro", "Yugo Kanno", 0),
            YtmFallback.Want("spotify:track:probe3", "夜に駆ける", "YOASOBI", 261_000, album = "THE BOOK"),
        )
        for (w in wants) {
            out("##### album route: ${w.title} / ${w.artist} (album '${w.album}')")
            runCatching {
                val tracks = YtmFallback.albumTracks(w, { q -> catalog.search(q).albums.also { a -> out("albums for '$q': " + a.take(5).joinToString("; ") { "'${it.title}' by '${it.artist}' sub '${it.subtitle}'" }) } },
                    { id -> catalog.detail(id, YtmKind.ALBUM).tracks })
                tracks.take(8).forEach { out("album song: " + row(it)) }
                out("ALBUM PICK: " + (YtmFallback.pick(w, tracks)?.let(::row) ?: "none of ${tracks.size}"))
            }.onFailure { out("error: ${it.javaClass.simpleName}: ${it.message}") }
        }
    }

    /**
     * b106 (user 12-13 "빗코드 검색결과도 참고"): what YouTube Music answers for each kind's filter of the search page's
     * tabs, as the app reads it, and the whole answer's songs and videos with their types. Song names only.
     */
    @Test fun kindFilters() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        val catalog = YtmCatalog(UrlHttp, "ko", "KR")
        val q = "怪獣の花唄"
        for ((name, params) in listOf("songs" to YtmCatalog.PARAMS_SONGS, "videos" to YtmCatalog.PARAMS_VIDEOS, "videos (the Artists filter's form)" to "EgWKAQIQAWoKEAMQBBAJEAoQBQ==", "albums" to YtmCatalog.PARAMS_ALBUMS, "artists" to YtmCatalog.PARAMS_ARTISTS)) {
            out("##### kind filter: $name")
            runCatching { catalog.searchList(q, params).also { out("$name: ${it.size} rows, kinds ${it.groupingBy { r -> r.kind }.eachCount()}") }.take(6).forEach { out("$name: " + row(it) + " album '${it.album}' ${it.albumId} thumb ${it.thumb.take(60)}") } }
                .onFailure { out("$name error: ${it.javaClass.simpleName}: ${it.message}") }
        }
        out("##### whole answer")
        runCatching {
            val r = catalog.search(q)
            r.songs.take(8).forEach { out("all song: " + row(it)) }
            r.videos.take(8).forEach { out("all video: " + row(it)) }
            out("last search: " + catalog.lastSearch)
        }.onFailure { out("all error: ${it.javaClass.simpleName}: ${it.message}") }
    }

    /**
     * b108 (user 12-13 "없는건 아닌데 못잡네": 裏切り者のレクイエム - Giorno Ver. and ジョジョ～その血の運命 marked 재생 불가
     * while YouTube has both under their artists' Topic channels): every row each of the lookup's searches answers for
     * the two, with albums, under a few spellings of the query, and what [YtmFallback.pick] takes. Song names only.
     */
    @Test fun missed() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        val catalog = YtmCatalog(UrlHttp, "ko", "KR")
        val wants = listOf(
            YtmFallback.Want("spotify:track:m1", "裏切り者のレクイエム - Giorno Ver.", "Yugo Kanno", 219_000),
            YtmFallback.Want("spotify:track:m2", "ジョジョ〜その血の運命", "Hiroaki Tommy Tominaga", 262_000),
            YtmFallback.Want("spotify:track:m3", "ダイヤモンドは砕けない〜メインテーマ〜", "Yugo Kanno", 247_000),
        )
        for (w in wants) {
            val q = YtmFallback.query(w)
            val bare = w.title.replace(" - ", " ")
            for (query in listOf(q, w.title, bare + " " + w.artist, q.replace('〜', '～')).distinct()) {
                out("##### missed: '${w.title}' / '${w.artist}' ${w.durationMs / 1000}s, query '$query'")
                val songs = runCatching { catalog.searchList(query, YtmCatalog.PARAMS_SONGS) }.onFailure { out("songs error: ${it.message}") }.getOrDefault(emptyList())
                songs.take(20).forEach { out("m-song: " + row(it) + " album '${it.album}'") }
                val all = runCatching { catalog.search(query).let { r -> listOfNotNull(r.top) + r.songs + r.videos } }.onFailure { out("all error: ${it.message}") }.getOrDefault(emptyList())
                all.take(20).forEach { out("m-all: " + row(it) + " album '${it.album}'") }
                out("M-PICK: " + (YtmFallback.pick(w, songs + all)?.let(::row) ?: "none of ${songs.size + all.size}"))
            }
            runCatching {
                val tracks = YtmFallback.albumTracks(w, { qq -> catalog.search(qq).albums.also { a -> out("m-albums for '$qq': " + a.take(6).joinToString("; ") { "'${it.title}' by '${it.artist}' sub '${it.subtitle}'" }) } },
                    { id -> catalog.detail(id, YtmKind.ALBUM).tracks })
                tracks.take(40).forEach { out("m-album song: " + row(it) + " album '${it.album}'") }
                out("M-ALBUM PICK: " + (YtmFallback.pick(w, tracks)?.let(::row) ?: "none of ${tracks.size}"))
            }.onFailure { out("m-album error: ${it.javaClass.simpleName}: ${it.message}") }
        }
    }
}
