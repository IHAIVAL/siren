package com.oneuibook.siren.next.settings

import android.app.Application
import android.graphics.Bitmap
import com.oneuibook.siren.next.settings.ReleaseNotes.Block
import com.oneuibook.siren.next.settings.ReleaseNotes.Span
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

/** The update window's notes read from a release's Markdown (user 12-24: "## Siren 3.15.0", `<img src=…>` and `**통합**` as they are written). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ReleaseNotesTest {
    private val head = ReleaseNotes.head
    @After fun back() { ReleaseNotes.head = head }

    /** 3.15.0's page as published, the workflow's lines at its end included. */
    private val published = javaClass.getResource("/release-notes/next-v3.15.0.md")!!.readText()

    private fun Block.words(): String = when (this) {
        is Block.Heading -> ReleaseNotes.plain(text)
        is Block.Words -> ReleaseNotes.plain(text)
        else -> ""
    }

    private fun one(s: String) = (ReleaseNotes.parse(s).single() as Block.Words).text

    @Test fun thePublishedNotesBeginAtWhatChangedWithTheirPicturesOnTop() {
        val b = ReleaseNotes.shown(published)
        val row = (b[0] as Block.Pictures).row
        assertEquals(listOf("split-canvas.jpg", "full-canvas-hero.jpg"), row.map { it.url.substringAfterLast('/') })
        assertEquals("side by side", listOf(49f, 49f), row.map { it.share })
        assertEquals("펼친 화면: 홈과 Canvas 영상 플레이어", row[0].alt)
        assertEquals(Block.Heading(3, listOf(Span("3.15.0 새로 바뀐 점"))), b[1])
        assertFalse("what Siren is", b.any { "비공식 앱입니다" in it.words() })
        assertEquals(listOf("새 기능", "플레이어와 화면", "고친 것", "알아 둘 점"), b.drop(2).filter { it is Block.Heading && it.level == 3 }.map { it.words() })
        assertEquals("통합 모드", b.first { it is Block.Heading && it.level == 4 }.words())
        val first = b.filterIsInstance<Block.Words>().first { it.mark == "•" }
        assertEquals(listOf(Span("내 기기 음악, Spotify, YouTube Music을 한 화면에 모아 봐요. 화면 위쪽의 프로필 사진을 누르고 "), Span("통합", bold = true), Span("을 고르면 켜져요.")), first.text)
        assertEquals(listOf(Span("InnerTubeX", link = "https://github.com/MetrolistGroup/innertubex")), b.filterIsInstance<Block.Words>().flatMap { it.text }.filter { it.link != null })
        assertTrue("to its last line (the APK's sums are the page's)", b.last().words().endsWith("상대 쪽이 바뀌면 멈출 수 있어요."))
    }

    @Test fun noNotesOfAnyVersionShowTheirMarks() {
        val files = File("../docs/release-notes").listFiles { f -> f.extension == "md" }!!.toList()
        assertTrue("${files.size} notes", files.size >= 13)
        for ((name, text) in files.map { it.name to it.readText() } + ("published" to published)) {
            val all = ReleaseNotes.parse(text)
            for (b in all) for (mark in listOf("#", "**", "<", "](", "`", "&"))
                if (b !is Block.Words || b.text.none { it.code }) assertFalse("$name: $mark in ${b.words()}", mark in b.words())
            // (nothing lost: every line's own words are there)
            val shown = all.joinToString("\n") { it.words() }
            for (l in text.lines().filter { '<' !in it && '[' !in it }) {
                val bare = l.replace(Regex("^\\s*(#+|-|\\d+\\.)\\s+"), "").replace("**", "").replace("`", "").trim()
                // (a heading's underline is three dashes or more: 26.1229.5's notes have five, as GitHub reads them, user 12-29)
                if (!bare.matches(Regex("-{3,}"))) assertTrue("$name: $bare", bare in shown)
            }
        }
    }

    @Test fun marksAsGithubReadsThem() {
        assertEquals(listOf(Block.Heading(1, listOf(Span("큰 제목"))), Block.Heading(2, listOf(Span("3.17.0 새로 바뀐 점"))), Block.Words(listOf(Span("글")))),
            ReleaseNotes.parse("큰 제목\n===\n\n3.17.0 새로 바뀐 점\n------\n글"))
        assertEquals(listOf("• 0", "• 1", "• 1", "• 0", "1. 0", "• 1", "2. 0"),
            ReleaseNotes.parse("- a\n  - b\n  - c\n- d\n\n글\n\n1. e\n   - f\n2. g").filterIsInstance<Block.Words>().filter { it.mark != null }.map { "${it.mark} ${it.depth}" })
        assertEquals("a line's end stays one, as on a release's page", "첫 줄\n둘째 줄", ReleaseNotes.plain(one("첫 줄  \n둘째 줄")))
        assertEquals(listOf(Block.Words(listOf(Span("위"))), Block.Rule, Block.Words(listOf(Span("아래")))), ReleaseNotes.parse("위\n\n---\n<!-- 고칠 것\n- 안 보임 -->\n아래"))
        assertEquals(listOf(Span("앞"), Span("굵게", bold = true), Span("은 "), Span("기울임", italic = true), Span(" "), Span("코드 **그대로**", code = true)), one("앞**굵게**은 *기울임* `코드 **그대로**`"))
        assertEquals("2 * 3 * 4, a_file_name, ** 그대로, 5*", ReleaseNotes.plain(one("2 * 3 * 4, a_file_name, ** 그대로, 5*")))
        assertEquals("*별* A&B <태그>", ReleaseNotes.plain(one("\\*별\\* A&amp;B &lt;태그&gt;")))
        assertEquals(listOf(Span("주소는 "), Span("https://github.com/IHAIVAL/siren", link = "https://github.com/IHAIVAL/siren"), Span("에 있어요.")), one("주소는 https://github.com/IHAIVAL/siren에 있어요."))
        assertEquals("작은 글씨\n다음", ReleaseNotes.plain(one("<sub>작은 글씨</sub><br>다음")))
        assertEquals(emptyList<Block>(), ReleaseNotes.shown(""))
        assertEquals("without the heading: whole", listOf("notes"), ReleaseNotes.shown("notes").map { it.words() })
    }

    @Test fun picturesStandInRowsAndBetweenTheWords() {
        val own = "https://raw.githubusercontent.com/IHAIVAL/siren/next-v9.0.0/docs"
        val b = ReleaseNotes.parse("앞 <img src='$own/a.jpg' width=30%> ![나](${own}/b.png)\n<img alt=\"다\" src=\"$own/c.jpg\" width=\"300\">뒤")
        assertEquals("앞", b[0].words())
        assertEquals(listOf(listOf("a.jpg", "b.png"), listOf("c.jpg")), b.filterIsInstance<Block.Pictures>().map { r -> r.row.map { it.url.substringAfterLast('/') } })
        assertEquals(listOf(30f, null, 300f), b.filterIsInstance<Block.Pictures>().flatMap { it.row }.map { it.share })
        assertEquals("뒤", b.last().words())
    }

    @Test fun onlyThisProjectsPicturesAndHttpsLinks() {
        val raw = "https://raw.githubusercontent.com"
        for (u in listOf("http://raw.githubusercontent.com/IHAIVAL/siren/main/a.jpg", "$raw/someone/siren/main/a.jpg", "$raw/IHAIVAL/siren-x/a.jpg",
            "$raw/IHAIVAL/siren/../../someone/x/a.jpg", "$raw/IHAIVAL/siren/%2e%2e/%2e%2e/someone/x/a.jpg", "$raw/IHAIVAL/siren/main\\..\\a.jpg",
            "$raw@evil.example/IHAIVAL/siren/a.jpg", "$raw.evil.example/IHAIVAL/siren/a.jpg", "https://evil.example/a.jpg", "$raw/IHAIVAL/siren/a.jpg?who=me", "file:///sdcard/a.jpg", "")) {
            assertFalse(u, ReleaseNotes.own(u))
            assertEquals(u, listOf("앞뒤"), ReleaseNotes.parse("앞<img src=\"$u\" width=\"49%\">뒤").map { it.words() })
        }
        assertTrue(ReleaseNotes.own("$raw/IHAIVAL/siren/next-v3.15.0/docs/readme/split-canvas.jpg"))
        for (u in listOf("http://github.com/IHAIVAL/siren", "javascript:alert(1)", "intent://x#Intent;end", "content://x", "sirenmusic://callback"))
            assertEquals(u, listOf(Span("여기")), one("[여기]($u)"))
        assertEquals("no tag but img", "", ReleaseNotes.parse("<script src=\"https://evil.example/x.js\"></script><iframe src=x></iframe>").joinToString { it.words() })
    }

    @Test fun aLongAndBrokenTextIsReadSoon() {
        val t = System.currentTimeMillis()
        for (s in listOf("*", "**", "_", "[", "![", "<", "<img ", "`", "- ", "&", "](", "<!--", "https://")) ReleaseNotes.parse(s.repeat(40_000))
        assertTrue("${System.currentTimeMillis() - t} ms", System.currentTimeMillis() - t < 20_000)
    }

    @Test fun thePicturesSizesComeFromTheirFirstBytesAndOneWithoutAnAnswerHasNone() {
        val jpg = ByteArrayOutputStream().also { Bitmap.createBitmap(140, 155, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
        val asked = ArrayList<String>()
        ReleaseNotes.head = { asked += it; if ("split" in it) jpg else throw java.io.IOException("offline") }
        val s = ReleaseNotes.sizes(published)
        assertEquals(listOf("split-canvas.jpg", "full-canvas-hero.jpg"), asked.map { it.substringAfterLast('/') })
        assertEquals(listOf("split-canvas.jpg"), s.keys.map { it.substringAfterLast('/') })
        assertTrue(s.values.single().let { it.width > 0 && it.height > 0 })
    }
}
