package com.oneuibook.siren.next.lyrics

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

/**
 * Korean lines burned into a lyric video (user 2026-12-02: "번역은 있는데 자막으로 되어있진 않고 영상만 있는건 어쩌지"):
 * the steps after the models, which need no network, no video and no model. All lyrics are made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ko")
class VideoOcrTest {
    /** (the old tests changed one lyrics object in place: the lyrics here are values, kept in this box) */
    private class R(var lyrics: Lyrics) {
        val lines get() = lyrics.lines
        var source: String
            get() = lyrics.source
            set(v) { lyrics = lyrics.copy(source = v) }
    }

    private fun apply(r: R, cues: List<VideoOcr.Cue>): Int {
        val a = VideoOcr.applyCues(r.lyrics, cues, null, "test") ?: return 0
        r.lyrics = a.lyrics
        return a.lines
    }


    @Test fun offInUnitTests() {
        assertTrue("no network or models in tests", VideoOcr.off)
    }

    @Test fun ctcDropsBlanksAndRepeats() {
        val chars = listOf("가", "나", "다", " ")
        // classes: 0 blank, 1 가, 2 나, 3 다, 4 space
        val seq = intArrayOf(1, 1, 0, 1, 2, 2, 0, 4, 3, 0)
        val c = 5
        val out = FloatArray(seq.size * c)
        for ((t, k) in seq.withIndex()) { for (j in 0 until c) out[t * c + j] = 0.02f; out[t * c + k] = 0.9f }
        val (text, conf) = VideoOcr.ctcDecode(out, seq.size, c, chars)
        assertEquals("가가나 다", text)
        assertEquals(0.9f, conf, 1e-4f)
    }

    @Test fun componentsFindTwoLinesAndGrowThem() {
        val w = 64; val h = 32
        val prob = FloatArray(w * h)
        fun fill(x0: Int, y0: Int, x1: Int, y1: Int, v: Float) { for (y in y0 until y1) for (x in x0 until x1) prob[y * w + x] = v }
        fill(10, 4, 50, 10, 0.9f)    // a line
        fill(12, 20, 40, 26, 0.9f)   // another
        fill(55, 28, 57, 30, 0.9f)   // a speck (2 px): left out
        fill(2, 14, 8, 18, 0.4f)     // faint: left out (mean under 0.6)
        val boxes = VideoOcr.components(prob, w, h).sortedBy { it[1] }
        assertEquals(2, boxes.size)
        assertTrue(boxes[0][0] < 10 && boxes[0][2] > 50 && boxes[0][1] < 4 && boxes[0][3] > 10)
        assertTrue(boxes[1][1] < 20 && boxes[1][3] > 26)
    }

    private fun s(t: Long, vararg texts: String) = VideoOcr.Sample(t, texts.toList(), if (texts.isEmpty()) 0f else 0.95f)

    @Test fun cuesJoinFramesSkipFlashesAndDropWatermarks() {
        val list = ArrayList<VideoOcr.Sample>()
        var t = 0L
        fun add(n: Int, vararg texts: String) { repeat(n) { list.add(s(t, *texts)); t += 500 } }
        add(4, "채널이름")
        add(6, "채널이름", "첫 번째 줄의 번역")
        add(1, "채널이름")                          // one frame without the line: not split
        add(2, "채널이름", "첫 번째 줄의 번엮")       // misread: same line
        add(3, "채널이름")
        add(8, "채널이름", "두 번째 줄을 옮긴 말")
        add(6, "채널이름", "세 번째 줄")
        add(4, "채널이름")
        val cues = VideoOcr.buildCues(list, 500)
        assertEquals(listOf("첫 번째 줄의 번역", "두 번째 줄을 옮긴 말", "세 번째 줄"), cues.map { it.text })
        assertEquals(2000L, cues[0].startMs)
        assertEquals(6500L, cues[0].endMs)
    }

    private fun lyrics(starts: LongArray): R =
        R(Lyrics(starts.mapIndexed { i, st -> Line(st, 0, "夢の中で歌う声 その$i") }, true, "LRCLIB"))

    @Test fun cuesGoOnTheLinesTheyOverlapAfterTheVideosOffset() {
        val starts = longArrayOf(10_000, 14_000, 18_500, 22_000, 27_000, 31_000, 35_500, 40_000)
        val r = lyrics(starts)
        // the video starts 3.2 s later than the recording (a title card) and misses line 5
        val cues = starts.indices.filter { it != 5 }.map { i ->
            VideoOcr.Cue(starts[i] + 3200 + 200, starts[i] + 3200 + 3300, "꿈속에서 노래하는 목소리 $i")
        }
        val n = apply(r, cues)
        assertEquals(7, n)
        assertEquals("꿈속에서 노래하는 목소리 0", r.lines[0].trans)
        assertEquals("꿈속에서 노래하는 목소리 4", r.lines[4].trans)
        assertNull(r.lines[5].trans)
        assertEquals("꿈속에서 노래하는 목소리 7", r.lines[7].trans)
        assertTrue(r.source.startsWith("YouTube OCR"))
        assertEquals(3400L, VideoOcr.offset(starts, cues))   // (the lines show 0.2 s into the line)
    }

    /** (old Lyrics.addLateTranslation) a video's lines only go on synced lyrics without a translation of their own. */
    @Test fun onlySyncedLyricsWithoutTheirOwnTranslationTakeAVideosLines() {
        val lines = listOf(Line(1000, 3000, "君の声"), Line(4000, 6000, "夜の空"))
        assertTrue(VideoOcr.takes(Lyrics(lines, true, "Musixmatch")))
        assertFalse(VideoOcr.takes(Lyrics(lines, false, "Musixmatch")))
        val translated = lines.map { it.copy(trans = "너의 목소리") }
        assertFalse(VideoOcr.takes(Lyrics(translated, true, "Musixmatch + Namuwiki")))
        // (a video's lines may be read again over a video's lines)
        assertTrue(VideoOcr.takes(Lyrics(translated, true, "YouTube OCR + Musixmatch")))
    }

    @Test fun cuesThatLineUpWithNothingChangeNothing() {
        val r = lyrics(longArrayOf(10_000, 14_000, 18_000, 22_000, 26_000, 30_000))
        // random times, no rhythm in common with the lyrics
        val cues = listOf(1_300L, 2_100L, 9_700L, 47_000L, 77_700L).map { VideoOcr.Cue(it, it + 900, "아무 말") }
        assertEquals(0, apply(r, cues))
        assertTrue(r.lines.all { it.trans == null })
        assertEquals("LRCLIB", r.source)
    }

    // (user 2026-12-02, "OCR은 됐는데 발음과 번역을 구분 못하네") made-up lines, with how they sound and what they mean
    private val sung = listOf(
        Triple("どんな無礼も", "돈나 부레이모", "어떤 무례함도"),
        Triple("僕に超能力があったとして", "보쿠니 초-노-료쿠가 앗타토 시테", "나에게 초능력이 있다고 치고"),
        Triple("君の声が聞こえる", "키미노 코에가 키코에루", "너의 목소리가 들려"),
        Triple("夢を見ていたんだ", "유메오 미테이탄다", "꿈을 꾸고 있었어"),
        Triple("さよならを言えずに", "사요나라오 이에즈니", "작별 인사도 못 하고"),
        Triple("空に手を伸ばして", "소라니 테오 노바시테", "하늘에 손을 뻗어서"),
    )

    private fun sungLyrics(): Pair<R, LongArray> {
        val starts = longArrayOf(10_000, 14_000, 18_500, 22_000, 27_000, 31_000)
        return R(Lyrics(starts.mapIndexed { i, st -> Line(st, 0, sung[i].first) }, true, "LRCLIB")) to starts
    }

    private fun assertSplit(r: R) {
        for ((i, x) in sung.withIndex()) {
            assertEquals("line $i sounds", x.second, r.lines[i].pron)
            assertEquals("line $i means", x.third, r.lines[i].trans)
        }
    }

    @Test fun rowsOnScreenStayApartInACue() {
        val list = (0 until 6).map { VideoOcr.Sample(it * 500L, listOf("돈나 부레이모", "어떤", "무례함도"), 0.95f, intArrayOf(0, 1, 1)) }
        assertEquals("돈나 부레이모\n어떤 무례함도", VideoOcr.buildCues(list, 500).single().text)
    }

    @Test fun aVideosPronunciationRowGoesOnThePronunciationLine() {
        val (r, starts) = sungLyrics()
        val cues = sung.indices.map { i -> VideoOcr.Cue(starts[i] + 1200, starts[i] + 3500, sung[i].second + "\n" + sung[i].third) }
        assertEquals(6, apply(r, cues))
        assertSplit(r)
    }

    /** (12-23) A machine's reading ([Line.pronMade]) is none of a source's: a video's own row still goes on the line. */
    @Test fun aMachinesPronunciationDoesNotKeepAVideosOut() {
        val (r, starts) = sungLyrics()
        r.lyrics = r.lyrics.copy(lines = r.lyrics.lines.map { it.copy(pronMade = "기계가 읽은 줄") })
        val cues = sung.indices.map { i -> VideoOcr.Cue(starts[i] + 1200, starts[i] + 3500, sung[i].second + "\n" + sung[i].third) }
        assertEquals(6, apply(r, cues))
        assertSplit(r)
        assertTrue("shown over the machine's", r.lyrics.pronMadeLines == 0 && r.lines.all { it.pronMade != null })
    }

    @Test fun pronunciationUnderTheTranslationToo() {
        val (r, starts) = sungLyrics()
        val cues = sung.indices.map { i -> VideoOcr.Cue(starts[i] + 1200, starts[i] + 3500, sung[i].third + "\n" + sung[i].second) }
        assertEquals(6, apply(r, cues))
        assertSplit(r)
    }

    @Test fun linesReadBeforeAsOneAreSplitByWords() {
        // what was kept before rows were told apart: both on one line, and the lyrics already carry them joined
        val (r, starts) = sungLyrics()
        r.lyrics = r.lyrics.copy(lines = r.lyrics.lines.mapIndexed { i, l -> l.copy(trans = sung[i].second + " " + sung[i].third) })
        r.source = "YouTube OCR · LRCLIB"
        val cues = sung.indices.map { i -> VideoOcr.Cue(starts[i] + 1200, starts[i] + 3500, sung[i].second + " " + sung[i].third) }
        assertEquals(6, apply(r, cues))
        assertSplit(r)
        assertEquals("YouTube OCR · LRCLIB", r.source)
    }

    @Test fun soundsIgnoreHowHardAConsonantIsAndTheFinal() {
        assertTrue(VideoOcr.sounds("앗타토").contentEquals(VideoOcr.sounds("아따도")))
        assertTrue(VideoOcr.sounds("돈나 -").contentEquals(VideoOcr.sounds("도나")))
    }

    private fun v(id: String, title: String, ch: String, len: Long) = YouTube.Video(id, title, ch, len, false)

    @Test fun pickTakesFanLyricVideosOfThisSong() {
        val all = listOf(
            v("a", "YOASOBI「夜に駆ける」Official Music Video", "Ayase / YOASOBI", 261_000),
            v("b", "[한글자막] YOASOBI - 夜に駆ける", "번역채널", 258_000),
            v("c", "夜に駆ける 가사 (cover)", "someone", 258_000),
            v("d", "YOASOBI 夜に駆ける 1시간 가사", "loop", 3_600_000),
            v("e", "YOASOBI - 夜に駆ける (가사/발음)", "번역2", 259_500),
            v("f", "[한글자막] YOASOBI - ハルジオン", "번역채널", 258_000),
        )
        val got = VideoOcr.pick(all, "YOASOBI", "夜に駆ける", null, 258_000)
        assertEquals(listOf("b", "e"), got.map { it.id })
    }

    @Test fun pickStreamsPrefers480pPictureOnly() {
        val o = JSONObject("""{"streamingData":{"adaptiveFormats":[
            {"itag":137,"mimeType":"video/mp4; codecs=\"avc1.640028\"","width":1920,"height":1080,"contentLength":"90000000","url":"https://r1.googlevideo.com/a"},
            {"itag":135,"mimeType":"video/mp4; codecs=\"avc1.4d401f\"","width":854,"height":480,"contentLength":"9000000","url":"https://r1.googlevideo.com/b"},
            {"itag":244,"mimeType":"video/webm; codecs=\"vp9\"","width":854,"height":480,"contentLength":"7000000","url":"https://r1.googlevideo.com/c"},
            {"itag":134,"mimeType":"video/mp4; codecs=\"avc1.4d401e\"","width":640,"height":360,"contentLength":"5000000","url":"https://r1.googlevideo.com/d"},
            {"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","contentLength":"4000000","url":"https://r1.googlevideo.com/e"},
            {"itag":136,"mimeType":"video/mp4; codecs=\"avc1.4d401f\"","width":1280,"height":720,"signatureCipher":"s=x"}
        ]}}""")
        val s = VideoOcr.pickStreams(o)
        assertEquals(listOf("b", "c", "d", "a"), s.map { it.url.substringAfterLast('/') })
        assertTrue("no sound is fetched", s.none { it.mime.startsWith("audio") })
    }

    @Test fun readLinesAreKept() {
        VideoOcr.dirForTest = Files.createTempDirectory("ocr").toFile()
        try {
            val cues = listOf(VideoOcr.Cue(1000, 3000, "하나"), VideoOcr.Cue(4000, 6000, "둘"))
            VideoOcr.saveCues(null, "track:1", "영상", cues)
            val back = VideoOcr.readCues(null, "track:1")
            assertNotNull(back)
            assertEquals("영상", back!!.title)
            assertEquals(listOf("하나", "둘"), back.cues.map { it.text })
            assertEquals(4000L, back.cues[1].startMs)
        } finally {
            VideoOcr.dirForTest = null
        }
    }

    @Test fun resizeKeepsAFlatPictureFlat() {
        val g = VideoOcr.Gray(10, 4, ByteArray(40) { 200.toByte() })
        val out = VideoOcr.resize(g, 2, 1, 6, 3, 12, 48)
        assertTrue(out.all { Math.abs(it - 200f) < 0.01f })
    }

    /** 0.0.8 (Ally: 0 → 99 %, then only "asked: nothing usable found"): the end note carries the log's last reason. */
    @Test
    fun nothingFoundSaysWhy() {
        assertEquals("asked: nothing usable found: Some video: 2 Korean lines on screen",
            VideoOcr.nothingFound("searching\nSome video: 41 frames read, 2 Korean lines\nSome video: 2 Korean lines on screen\n"))
        assertEquals("asked: nothing usable found", VideoOcr.nothingFound(""))
        // (and the progress runs over the video's own length, not the song's)
        assertEquals(245_000L, VideoOcr.lengthMs(org.json.JSONObject("{\"videoDetails\":{\"lengthSeconds\":\"245\"}}")))
        assertEquals(0L, VideoOcr.lengthMs(null))
    }
}
