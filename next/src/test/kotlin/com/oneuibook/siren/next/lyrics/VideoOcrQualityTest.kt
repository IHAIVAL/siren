package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 3.0.1 (user 12-19 "OCR이 이상하게 가져오는 경우 있음", "back shot이 OCR에서도 … 오류남"): how a lyric video's Korean
 * lines are read, kept and put on the lyrics (analysis O2–O10). Made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
class VideoOcrQualityTest {

    /** O3: a Korean row with English words in it is kept; an English or Japanese row is not. */
    @Test fun aKoreanRowWithEnglishWordsIsKept() {
        assertTrue(VideoOcr.koreanLine("숨기지 말고 알려줘 your back shot"))
        assertFalse(VideoOcr.koreanLine("your back shot"))
        assertFalse(VideoOcr.koreanLine("隠さないで教えて 너"))
        assertEquals(-1, VideoOcr.dropWhy(VideoOcr.Read("숨기지 말고 알려줘 your back shot", 0.93f, 0.7f)))
    }

    /** O5 / O2: one unsure letter leaves the row out; only a sure read is reused for the next frame. */
    @Test fun anUnsureLetterLeavesTheRowOutAndOnlySureReadsAreReused() {
        assertEquals(1, VideoOcr.dropWhy(VideoOcr.Read("숨기지 말고 알려줘", 0.86f, 0.31f)))
        assertEquals(0, VideoOcr.dropWhy(VideoOcr.Read("숨기지 말고 알려줘", 0.6f, 0.5f)))
        assertFalse(VideoOcr.reusable(VideoOcr.Read("숨기지 말고", 0.8f, 0.7f)))
        assertTrue(VideoOcr.reusable(VideoOcr.Read("숨기지 말고", 0.95f, 0.8f)))
        // the lowest letter is kept by the decoding
        val chars = listOf("가", "나")
        val out = floatArrayOf(0.05f, 0.9f, 0.05f, 0.05f, 0.05f, 0.9f, 0.4f, 0.3f, 0.3f)   // 가 나, then a blank
        val r = VideoOcr.ctcRead(out, 3, 3, chars)
        assertEquals("가나", r.text)
        assertEquals(0.9f, r.min, 1e-4f)
    }

    private fun smp(t: Long, rows: List<Pair<String, Float>>, box: IntArray? = null) = VideoOcr.Sample(t, rows.map { it.first },
        rows.maxOf { it.second }, IntArray(rows.size) { it }, rows.map { it.second }.toFloatArray(), box?.let { b -> rows.indices.map { i -> intArrayOf(b[0], b[1] + i * 30, b[2], b[3] + i * 30) } })

    /** O4: each row is voted on alone, and of two read as often the one read more surely wins. */
    @Test fun rowsAreVotedOnAloneAndTiesGoToTheSurerRead() {
        val list = listOf(
            smp(0, listOf("카쿠사나이데" to 0.95f, "숨기지 말고 알려줘" to 0.80f)),
            smp(500, listOf("카쿠사나이데" to 0.95f, "숨기지 말고 알려줘" to 0.80f)),
            smp(1000, listOf("카쿠사나이데" to 0.95f, "숨기지 말고 알려줘요" to 0.97f)),
            smp(1500, listOf("카쿠사나이데" to 0.96f, "숨기지 말고 알려줘요" to 0.97f)),
            smp(2000, listOf("카쿠사나이테" to 0.80f, "숨기지 말고 알려줘요" to 0.97f)),
        )
        val c = VideoOcr.buildCues(list, 500).single()
        assertEquals("카쿠사나이데\n숨기지 말고 알려줘요", c.text)
        assertEquals(0.96f, c.conf, 1e-4f)
    }

    /** O9: a channel name read a little differently in each frame, at one place, is still left out. */
    @Test fun wordsThatStayAreLeftOutThoughReadALittleDifferently() {
        val list = ArrayList<VideoOcr.Sample>()
        val names = listOf("한글번역채널", "한글번역채닐", "한글번역체널")
        var t = 0L
        fun add(n: Int, line: String?) = repeat(n) {
            val name = names[list.size % 3]
            val texts = listOfNotNull(name, line)
            list.add(VideoOcr.Sample(t, texts, 0.95f, IntArray(texts.size) { it }, FloatArray(texts.size) { 0.95f },
                texts.indices.map { i -> if (i == 0) intArrayOf(10 + list.size % 3, 10, 200, 40) else intArrayOf(100, 600, 900, 640) }))
            t += 500
        }
        add(4, null); add(6, "첫 번째 줄의 번역"); add(3, null); add(8, "두 번째 줄을 옮긴 말"); add(6, "세 번째 줄"); add(4, null)
        assertEquals(listOf("첫 번째 줄의 번역", "두 번째 줄을 옮긴 말", "세 번째 줄"), VideoOcr.buildCues(list, 500).map { it.text })
    }

    /** O6: two lines touching through a thin bridge in the map are two boxes; one line stays one. */
    @Test fun twoTouchingLinesArePartedOneLineIsNot() {
        val w = 64; val h = 40
        val prob = FloatArray(w * h)
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int) { for (y in y0 until y1) for (x in x0 until x1) prob[y * w + x] = 0.9f }
        fill(8, 4, 56, 12)      // the pronunciation row
        fill(30, 12, 31, 15)    // a stroke reaching down
        fill(10, 15, 50, 23)    // the translation row
        val boxes = VideoOcr.components(prob, w, h).sortedBy { it[1] }
        assertEquals(2, boxes.size)
        assertTrue(boxes[0][3] < boxes[1][3] && boxes[0][1] < 4)
        val one = FloatArray(w * h); for (y in 4 until 14) for (x in 8 until 56) one[y * w + x] = 0.9f
        assertEquals(1, VideoOcr.components(one, w, h).size)
    }

    private fun lyr(starts: LongArray, text: (Int) -> String) = Lyrics(starts.mapIndexed { i, st -> Line(st, 0, text(i)) }, true, "LRCLIB")

    /** O7: a quarter of the lines lined up is no longer enough; nor starts that are 0.7 s off. */
    @Test fun looseFitsAreRefused() {
        val starts = LongArray(12) { 10_000L + it * 4_000 }
        val r = lyr(starts) { "夢の中で歌う声 その$it" }
        val quarter = (0 until 4).map { i -> VideoOcr.Cue(starts[i] + 200, starts[i] + 3300, "꿈속에서 노래하는 목소리 $i") }
        assertNull(VideoOcr.applyCues(r, quarter, null, "t"))
        val sloppy = starts.indices.map { i -> val e = if (i % 2 == 0) 700 else -700; VideoOcr.Cue(starts[i] + e, starts[i] + e + 3000, "꿈속에서 노래하는 목소리 $i") }
        assertNull(VideoOcr.applyCues(r, sloppy, null, "t"))
        val good = starts.indices.map { i -> VideoOcr.Cue(starts[i] + 150, starts[i] + 3300, "꿈속에서 노래하는 목소리 $i") }
        assertEquals(12, VideoOcr.applyCues(r, good, null, "t")!!.lines)
    }

    private val sung = listOf(
        Triple("どんな無礼も", "돈나 부레이모", "어떤 무례함도"),
        Triple("僕に超能力があったとして", "보쿠니 초-노-료쿠가 앗타토 시테", "나에게 초능력이 있다고 치고"),
        Triple("君の声が聞こえる", "키미노 코에가 키코에루", "너의 목소리가 들려"),
        Triple("夢を見ていたんだ", "유메오 미테이탄다", "꿈을 꾸고 있었어"),
        Triple("さよならを言えずに", "사요나라오 이에즈니", "작별 인사도 못 하고"),
        Triple("空に手を伸ばして", "소라니 테오 노바시테", "하늘에 손을 뻗어서"),
    )

    /** O7: a video whose lines sit one line off (another cut) is told by its pronunciations and refused. */
    @Test fun aVideoOneLineOffIsRefusedByItsPronunciations() {
        val starts = longArrayOf(10_000, 14_000, 18_500, 22_000, 27_000, 31_000)
        val r = lyr(starts) { sung[it].first }
        val off = starts.indices.map { i -> val x = sung[(i + 1) % sung.size]; VideoOcr.Cue(starts[i] + 200, starts[i] + 3500, x.second + "\n" + x.third) }
        assertNull(VideoOcr.applyCues(r, off, null, "t"))
        val right = starts.indices.map { i -> VideoOcr.Cue(starts[i] + 200, starts[i] + 3500, sung[i].second + "\n" + sung[i].third) }
        assertEquals(6, VideoOcr.applyCues(r, right, null, "t")!!.lines)
    }

    /** O10: a line of kanji only (its sound unknown) takes the video's row order once the other lines told it. */
    @Test fun aKanjiLineTakesTheVideosRowOrder() {
        val lines = sung + Triple("夢幻泡影", "무겐호오에이", "꿈과 환상과 물거품")
        val starts = longArrayOf(10_000, 14_000, 18_500, 22_000, 27_000, 31_000, 35_000)
        val r = lyr(starts) { lines[it].first }
        val cues = starts.indices.map { i -> VideoOcr.Cue(starts[i] + 200, starts[i] + 3500, lines[i].second + "\n" + lines[i].third) }
        val got = VideoOcr.applyCues(r, cues, null, "t")!!.lyrics
        assertEquals("무겐호오에이", got.lines[6].pron)
        assertEquals("꿈과 환상과 물거품", got.lines[6].trans)
    }

    /** O8: an English lyric video, another version's or one with no Korean anywhere is not read. */
    @Test fun onlyKoreanLyricVideosAreRead() {
        fun v(id: String, title: String, ch: String) = YouTube.Video(id, title, ch, 183_000, false)
        val all = listOf(
            v("ko", "오토다 마사노리 - 백 샷 (バックショット/back shot) [가사/발음/해석]", "어떤 채널"),
            v("en", "Masanori Otoda - back shot (Lyrics)", "Lyric Vibes"),
            v("ver", "back shot (TV ver.) 가사", "채널"),
            v("jp", "音田雅則 back shot 歌詞付き", "JP Lyrics"),
            v("ch", "back shot lyrics", "한글 번역 채널"),
        )
        assertEquals(listOf("ko", "ch"), VideoOcr.pick(all, "音田 雅則", "back shot", null, 183_800).map { it.id })
    }
}
