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
}
