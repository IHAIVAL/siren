package com.oneuibook.siren.next.ytm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * b106, user 12-13 "썸네일로 만든 앨범커버 화질은 이게 최선이야?": a YouTube Music song's cover was asked at 544×544 and a
 * video's as the row listed it or at 480×360 with its black bars. The player's cover asks the largest YouTube keeps
 * first, the smaller ones where that one is not there, and a video's picture is cut to its middle square.
 */
class YtmArtTest {
    private val v = "https://i.ytimg.com/vi/dQw4w9WgXcQ"

    @Test fun aSongsCoverIsAskedAtThePlayersSize() {
        assertEquals(listOf("https://lh3.googleusercontent.com/abc=w1200-h1200-l90-rj", "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"),
            YtmArt.best("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"))
        assertEquals(listOf("https://yt3.ggpht.com/abc=s1200", "https://yt3.ggpht.com/abc=s192"), YtmArt.best("https://yt3.ggpht.com/abc=s192"))
        // (an address without a size in it is asked as it is, once)
        assertEquals(listOf("https://lh3.googleusercontent.com/abc"), YtmArt.best("https://lh3.googleusercontent.com/abc"))
    }

    @Test fun aVideosCoverIsAskedLargestFirstThenTheListedOne() {
        assertEquals(listOf("$v/maxresdefault.jpg", "$v/hq720.jpg", "$v/sddefault.jpg", "$v/hqdefault.jpg"), YtmArt.best("$v/hqdefault.jpg"))
        // (the listed one with its own cut and signature stays among them, before the plain 4:3 ones)
        val listed = "https://i.ytimg.com/vi/dQw4w9WgXcQ/sddefault.jpg?sqp=-oaymwEWCJADEOEB&rs=AMzJL3k"
        assertEquals(listOf("$v/maxresdefault.jpg", "$v/hq720.jpg", listed, "$v/sddefault.jpg", "$v/hqdefault.jpg"), YtmArt.best(listed))
    }

    @Test fun anotherServicesCoverIsLeftAlone() {
        val spotify = "https://i.scdn.co/image/ab67616d0000b273aaaa"
        assertEquals(listOf(spotify), YtmArt.best(spotify))
        assertEquals(listOf(spotify), YtmArt.steps(spotify))
        assertEquals(spotify, YtmArt.big(spotify))
        assertNull(YtmArt.videoId(spotify))
    }

    @Test fun aPageHeadsVideoPictureStepsDownWhereTheLargestIsNotThere() {
        assertEquals("$v/maxresdefault.jpg", YtmArt.big("$v/hqdefault.jpg"))
        assertEquals(listOf("$v/maxresdefault.jpg", "$v/hq720.jpg", "$v/sddefault.jpg", "$v/hqdefault.jpg"), YtmArt.steps("$v/maxresdefault.jpg"))
        // (a row's own small picture is asked alone: nothing larger was wanted there)
        assertEquals(listOf("$v/mqdefault.jpg"), YtmArt.steps("$v/mqdefault.jpg"))
    }

    @Test fun aListRowsVideoPictureIsThe16To9One() {
        assertEquals("$v/mqdefault.jpg", YtmArt.wide("dQw4w9WgXcQ"))
        assertNull("not a video's id", YtmArt.wide("MPREb_abc"))
        assertEquals("dQw4w9WgXcQ", YtmArt.videoId("https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/maxresdefault.webp"))
    }

    @Test fun aVideosPictureIsCutToItsMiddleSquareWithoutTheBlackBars() {
        // 16:9: the whole height, the middle of the width
        assertEquals(Triple(280, 0, 720), YtmArt.square(1280, 720))
        // 4:3 with the video in a 16:9 band: the band's height (480×270 of 480×360), not the bars above and under it
        assertEquals(Triple(105, 45, 270), YtmArt.square(480, 360))
        assertEquals(Triple(140, 60, 360), YtmArt.square(640, 480))
    }
}
