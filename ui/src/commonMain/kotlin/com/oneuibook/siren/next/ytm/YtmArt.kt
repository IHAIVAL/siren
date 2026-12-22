package com.oneuibook.siren.next.ytm

/**
 * YouTube Music's pictures at the size they are drawn (b106, user 12-13 "썸네일로 만든 앨범커버 화질은 이게 최선이야?").
 * A song's cover (googleusercontent) takes its size in its address and was asked at 544×544; a video's picture
 * (i.ytimg.com) was the row's listed one or the 480×360 one with its black bars, while YouTube keeps a 1280×720 one for
 * most videos. Pure: addresses only.
 */
object YtmArt {
    /** The player's cover is drawn about this large on a tablet. */
    const val COVER_PX = 1200
    private val VIDEO = Regex("^https://i\\.ytimg\\.com/vi(?:_webp)?/([A-Za-z0-9_-]{6,20})/")
    private val SIZED = Regex("=w\\d+-h\\d+")
    private val SIDE = Regex("=s\\d+")
    /** A video's pictures, largest first: the last two are 4:3 with the video between black bars. */
    private val STEPS = listOf("maxresdefault", "hq720", "sddefault", "hqdefault")

    /** The video a picture's address is of, null when it is not a video's picture. */
    fun videoId(url: String): String? = VIDEO.find(url)?.groupValues?.get(1)

    private fun googles(url: String) = url.contains("googleusercontent.com") || url.contains("ggpht.com")
    private fun of(id: String, name: String) = "https://i.ytimg.com/vi/$id/$name.jpg"

    /** A video's own 16:9 picture for a list's row (320×180, there for every video). */
    fun wide(videoId: String): String? = if (YtmStream.isVideoId(videoId)) of(videoId, "mqdefault") else null

    /** A page head's picture: a video's largest (asked down [steps] where a video has none that large), else [url]. */
    fun big(url: String): String = videoId(url)?.let { of(it, STEPS[0]) } ?: url

    /** What to ask for [url] in turn until one answers: a video's largest picture down to its smallest, else [url] alone. */
    fun steps(url: String): List<String> {
        val id = videoId(url) ?: return listOf(url)
        return if (url == of(id, STEPS[0])) STEPS.map { of(id, it) } else listOf(url)
    }

    /**
     * The player's cover for a song whose picture is [url]: the addresses to ask in turn, the largest first, [url]
     * itself among them (it answered for the lists already).
     */
    fun best(url: String): List<String> {
        val id = videoId(url)
        return when {
            // (a row's own cut of the picture, with its signature, after the two 16:9 ones and before the 4:3 ones)
            id != null -> STEPS.map { of(id, it) }.let { all -> if (url in all) all else all.take(2) + url + all.drop(2) }
            googles(url) -> {
                val sized = SIZED.replace(url, "=w$COVER_PX-h$COVER_PX")
                listOf(if (sized != url) sized else SIDE.replace(url, "=s$COVER_PX"), url).distinct()
            }
            else -> listOf(url)
        }
    }

    /**
     * The middle square of a video's picture [w]×[h], as (left, top, side): the whole height of a 16:9 picture; of a
     * 4:3 one the 16:9 band in its middle, without the black bars above and under it.
     */
    fun square(w: Int, h: Int): Triple<Int, Int, Int> {
        val side = minOf(h, w * 9 / 16).coerceAtLeast(1)
        return Triple((w - side) / 2, (h - side) / 2, side)
    }
}
