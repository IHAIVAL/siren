package com.oneuibook.prism

import android.content.Context
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Bugs lyrics (user 2026-12-02: "한글가사 벅스라던가 이런데선 못가져와?"). The answers have the shapes read from Bugs on
 * 2026-12-02 (search page rows, `{"lyrics":"sec|line＃…"}`, a foreign song's plain lyrics as original / pronunciation /
 * translation with only the pronunciation synced). No real network; made-up lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko")
class LyricsBugsTest {
    private lateinit var ctx: Context
    private val savedTransport = LyricsNet.transport
    private val savedAppContext = Img.appContext

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
    }

    @After fun tearDown() {
        LyricsNet.transport = savedTransport
        Lyrics.clearCache(ctx)
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.remove(Lyrics.providerPrefKey(p))
        e.commit()
        Img.appContext = savedAppContext
    }

    private fun serve(vararg routes: Pair<String, String?>) {
        LyricsNet.transport = LyricsNet.Transport { url, _, _, _ -> routes.firstOrNull { url.contains(it.first) }?.second }
    }

    private fun only(vararg ids: String) {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.putBoolean(Lyrics.providerPrefKey(p), p in ids)
        e.commit()
    }

    private fun fetch(t: Player.Track): Lyrics.Result? {
        var got: Lyrics.Result? = null
        var done = false
        Lyrics.fetch(t) { r -> got = r; done = true }
        var i = 0
        while (!done && i++ < 500) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        assertTrue("lookup finished", done)
        return got
    }

    private fun row(id: String, title: String, artist: String) = """
        <tr albumId="1" artistId="2" mvId="0" trackId="$id" multiArtist="N" rowType="track" >
        <td class="check"><input type="checkbox" value="$id" name="check" title="$title"></td>
        <th scope="row"><p class="title" adult_yn="N">
        <a href="javascript:;" adultCheckVal="1"
        onclick="bugs.wiselog.area('list_tr_09_search');bugs.music.listen('$id',true);
        bugsSearchLog.setTrackListAction(${'$'}(this),'play','track');
        "
        title="$title" aria-label="새창">$title</a></p></th>
        <td class="left"><p class="artist">
        <a href="https://music.bugs.co.kr/artist/2?wl_ref=list_tr_10_search" title="$artist"
        onclick="bugsSearchLog.setTrackListAction(${'$'}(this),'info','artist');
        ">$artist</a></p></td></tr>"""

    private val searchPage = "<html><body><table>" + row("101", "夕焼け (Live)", "Someone") +
        row("102", "夕焼け", "Someone") + row("103", "夕焼け", "Another") + "</table></body></html>"

    private val lines = listOf(
        Triple("夕焼けの色を覚えている", "유우야케노 이로오 오보에테이루", "노을빛을 기억하고 있어"),
        Triple("空っぽの箱を満たすような何か", "카랏포노 하코오 미타스요-나 나니카", "빈 상자를 채우는 듯한 무언가"),
        Triple("窓の外の無数の何か", "마도노 소토노 무스-노 나니카", "창밖의 무수한 무언가"),
        Triple("差し出した手のひらの上で", "사시다시타 테노히라노 우에데", "내민 손바닥 위에서"))

    /** Only the pronunciation is synced (spaced a little differently from the plain lyrics' pronunciation). */
    private val syncedPron = """{"lyrics":"""" + lines.withIndex().joinToString("＃") { (i, l) ->
        "${1.2 + i * 4.5}|" + l.second.replace(" ", "") } + """","userId":null}"""

    /** Original, pronunciation and translation, blank lines and zero-width spaces between them. */
    private val plainTriples = """{"lyrics":""" + org.json.JSONObject.quote(lines.joinToString("\r\n​\r\n") {
        it.first + "\r\n\r\n" + it.second + "\r\n\r\n" + it.third + "\r\n" }) + ""","userId":null}"""

    private fun track(id: String) = Player.Track().also { it.id = id; it.name = "夕焼け"; it.artist = "Someone"; it.album = ""; it.duration = 200_000L }

    @Test fun searchRowsAndTheRightOnePicked() {
        val hits = LyricsBugs.parseSearch(searchPage)
        assertEquals(listOf("101", "102", "103"), hits.map { it.id })
        assertEquals("Someone", hits[1].artist)
        assertEquals("the studio version by this artist", "102", LyricsBugs.pick(hits, "Someone", "夕焼け", "夕焼け")!!.id)
    }

    @Test fun pronunciationSyncedLinesGetTheOriginalAndTranslation() {
        val r = LyricsBugs.combine(LyricsBugs.parseSynced(org.json.JSONObject(syncedPron).getString("lyrics")),
            org.json.JSONObject(plainTriples).getString("lyrics"))!!
        assertTrue(r.synced)
        assertEquals(4, r.lines.size)
        assertEquals("窓の外の無数の何か", r.lines[2].text)
        assertEquals("창밖의 무수한 무언가", r.lines[2].trans)
        assertEquals("마도노 소토노 무스-노 나니카", r.lines[2].pron)
        assertEquals(10200L, r.lines[2].time)
    }

    @Test fun pronunciationAloneIsNotUsedAsTheLyrics() {
        val synced = LyricsBugs.parseSynced(org.json.JSONObject(syncedPron).getString("lyrics"))
        val plainOnlyOriginal = lines.joinToString("\r\n") { it.first } + "\r\n" + lines.joinToString("\r\n") { it.first }
        assertNull(LyricsBugs.combine(synced, plainOnlyOriginal))
        // with no synced lyrics the plain lines come with their translation
        val plain = LyricsBugs.combine(null, org.json.JSONObject(plainTriples).getString("lyrics"))!!
        assertTrue(!plain.synced)
        assertEquals("빈 상자를 채우는 듯한 무언가", plain.lines[1].trans)
    }

    @Test fun aKoreanSongStaysAsItIs() {
        val k = listOf("하늘은 더 파랗고", "바람은 또 완벽해", "Oh baby", "모르는 척 웃어 봐", "오늘 했던 모든 말")
        val synced = LyricsBugs.parseSynced(k.withIndex().joinToString("＃") { (i, l) -> "${16.06 + i * 7}|$l" })!!
        val r = LyricsBugs.combine(synced, k.joinToString("\r\n"))!!
        assertTrue(r.synced)
        assertEquals(5, r.lines.size)
        assertTrue(r.lines.none { !it.trans.isNullOrEmpty() })
    }

    /**
     * User 2026-12-02 (Official HIGE DANdism "Cry Baby": "걍 얘가 이상해"): synced lyrics with some Korean lines timed as
     * lines of their own, one original line not there at all. No Korean line takes an original line's place.
     */
    @Test fun koreanLinesTimedOnTheirOwnGoUnderTheOriginal() {
        val s = listOf(
            "1.0|" + lines[0].first, "3.0|" + lines[0].third,          // the translation half a line later
            "5.0|" + lines[1].first,
            "9.0|" + lines[2].third,                                     // only the translation: the original is missing
            "13.0|" + lines[3].first, "15.0|어째서")                      // a Korean line nothing explains
        val synced = LyricsBugs.parseSynced(s.joinToString("＃"))!!
        val r = LyricsBugs.combine(synced, org.json.JSONObject(plainTriples).getString("lyrics"))!!
        assertEquals(listOf(lines[0].first, lines[1].first, lines[2].first, lines[3].first), r.lines.map { it.text })
        assertEquals(lines[0].third, r.lines[0].trans)
        assertEquals(lines[2].third, r.lines[2].trans)
        assertEquals(9000L, r.lines[2].time)
        assertTrue("every line has its translation", r.lines.all { !it.trans.isNullOrEmpty() })
        assertTrue("no Korean line in an original's place", r.lines.none { Lyrics.hasHangul(it.text) })
    }

    /** ... and synced lyrics like that from any provider are taken only when no provider has others ("싱크 원본을 바꾸니까 멀쩡해짐"). */
    @Test fun syncedLyricsWithKoreanLinesInTheOriginalsPlacesAreTheLastChoice() {
        fun synced(vararg s: String) = Lyrics.Result().also { r -> r.synced = true; s.forEachIndexed { i, x -> r.lines.add(Lyrics.Line(i * 3000L, x)) } }
        assertTrue(Lyrics.mixedKorean(synced(lines[0].first, lines[0].third, lines[1].first, lines[2].third, lines[3].first, "어째서")))
        assertTrue("the song's own lines only", !Lyrics.mixedKorean(synced(*lines.map { it.first }.toTypedArray())))
        assertTrue("a Korean song half in English", !Lyrics.mixedKorean(synced("Oh baby", "하늘은 더 파랗고", "Hold me tight", "바람은 또 완벽해",
            "You know", "모르는 척 웃어 봐", "Say my name", "오늘 했던 모든 말")))
        val withTrans = synced(*lines.map { it.first }.toTypedArray())
        withTrans.lines.forEachIndexed { i, l -> l.trans = lines[i].third }
        assertTrue("translations under their lines", !Lyrics.mixedKorean(withTrans))
    }

    @Test fun bugsAsAProvider() {
        only(Lyrics.SRC_BUGS)
        serve("music.bugs.co.kr/search/track" to searchPage, "player/lyrics/T/102" to syncedPron, "player/lyrics/N/102" to plainTriples)
        val r = fetch(track("bugs1"))
        assertNotNull(r)
        assertEquals("Bugs", r!!.source)
        assertTrue(r.synced)
        assertEquals("夕焼けの色を覚えている", r.lines[0].text)
        assertEquals("노을빛을 기억하고 있어", r.lines[0].trans)
    }
}
