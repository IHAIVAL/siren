package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.LyricsBrowser
import com.oneuibook.siren.next.browse.LyricsPages
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_EDIT_TEXT
import com.oneuibook.siren.next.browse.TAG_INFO_LINE
import com.oneuibook.siren.next.browse.TAG_LINK_CAND
import com.oneuibook.siren.next.browse.TAG_LINK_QUERY
import com.oneuibook.siren.next.desktop.app.OwnWords
import com.oneuibook.siren.next.desktop.app.report
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.design.WIDE_DIALOG
import com.oneuibook.siren.next.lyrics.Genius
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsCand
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.lyrics.LyricsLink
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.lyrics.LyricsQuery
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.lyrics.MachineTranslate
import com.oneuibook.siren.next.lyrics.Namuwiki
import com.oneuibook.siren.next.lyrics.SyncProvider
import com.oneuibook.siren.next.lyrics.VideoOcr
import com.oneuibook.siren.next.lyrics.VideoRecord
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** The lyric tools in the PC's own dialogs (docs/PC_FEATURES_PLAN.md 5.4). */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class LyricToolsTest : PcWindowRig() {
    private val song = Track(TrackId("spotify:track:idea"), "イデアが溢れて眠れない", "Vaundy", "replica", 214_000)
    private val searched = CopyOnWriteArrayList<String>()

    /** The song plays with lyrics nobody is asked over the network for; [found]: what a search brings. */
    private fun playing(found: List<LyricsCand> = emptyList()) {
        val http = LyricsHttp { _, _, _ -> null }
        val one = object : SyncProvider {
            override val id = "netease"
            override val name = "NetEase Cloud Music"
            override fun lookup(q: LyricsQuery, wantKorean: Boolean) = Lyrics(List(6) { Line(it * 3000L, it * 3000L + 2800, "本の一行 $it") }, true, name)
            override fun candidates(keyword: String, q: LyricsQuery?): List<LyricsCand> { searched += keyword; return found }
            override fun load(c: LyricsCand, wantKorean: Boolean) = Lyrics(List(8) { Line(it * 2000L, it * 2000L + 1900, "選んだ歌詞 $it") }, true, name)
        }
        val pins = LyricsPins(File(dir, "pins"))
        EventQueue.invokeAndWait {
            app.lyrics = LyricsStore(File(dir, "lyrics"), Executors.newSingleThreadExecutor(), { q, _ -> one.lookup(q, true) }, pinned = { pins.shown(it.value) }, pinnedTrack = { app.lyricsLink.shown(it) })
            app.lyricsLink = LyricsLink(pins, listOf(one), Namuwiki(http, null), Genius(http), http, Executors.newFixedThreadPool(2), auto = { one.lookup(it, true) }, wantKo = { true },
                pastedLabel = { app.getString(R.string.lyrics_src_pasted) }, changed = { app.lyrics.again(it) })
            app.lyricsLink.readVideo = null
            app.store.update { it.copy(track = song) }
        }
        shotUntil("lyrics_wait") { shown() != null }
    }

    private fun shown() = (app.lyrics.lyrics.value[song.id] as? LyricsFor.Found)?.lyrics
    private fun words(id: Int, vararg with: Any) = app.getString(id, *with)
    /** (The dialog before it is gone from the window first: shut and opened between two pictures it stays the same one, which read the song's lyrics before they were saved. Windows, 12-25) */
    private fun open(name: String, set: () -> Unit) { shotUntil(name) { findAll(TAG_DIALOG).isEmpty() }; EventQueue.invokeAndWait(set); shot(name, 0.8f); assertEquals(name, 1, findAll(TAG_DIALOG).size) }
    private fun gone(name: String) { shot(name, 0.6f); assertTrue(name, findAll(TAG_DIALOG).isEmpty()) }
    private fun type(tag: String, text: String) {
        find(tag) { n ->
            n.config.getOrElseNullable(SemanticsActions.SetText) { null }?.action?.invoke(androidx.compose.ui.text.AnnotatedString(text))
            true
        }
    }

    private val three by lazy { listOf<Triple<String, () -> Unit, () -> Any?>>(
        Triple("link", { app.linking = song }, { app.linking }), Triple("edit", { app.editing = song }, { app.editing }), Triple("info", { app.lyricsInfo = song }, { app.lyricsInfo })) }

    @Test fun `each of the three is a dialog in the window's middle, shut by Esc and by a press beside it`() {
        playing()
        for ((name, set, now) in three) {
            open("lyr_$name", set)
            val d = find(TAG_DIALOG)
            assertEquals("$name: in the middle", 640f, d.center.x, 1f)
            assertEquals("$name: as wide as one to read in", WIDE_DIALOG.toFloat(), d.width, 1f)
            assertTrue("$name: within the window: $d", d.top >= 24f && d.bottom <= 696f)
            key(Key.Escape)
            gone("lyr_${name}_esc")
            assertNull(name, now())
            open("lyr_${name}_again", set)
            click(40f, 360f)
            gone("lyr_${name}_beside")
            assertNull(name, now())
        }
    }

    @Test fun `a search is typed and sent with Enter, and what is picked is the song's`() {
        playing(listOf(LyricsCand("netease", "1", "イデアが溢れて眠れない", "Vaundy", 216_000, true), LyricsCand("netease", "2", "Idea (Live)", "Vaundy", 251_000, false)))
        open("lyr_link_before") { app.linking = song }
        // (what the PC has not got is not offered)
        assertTrue(findAll(words = words(R.string.lyrics_hook_video)).isEmpty())
        type(TAG_LINK_QUERY, "vaundy idea")
        assertTrue("the keyboard is in the search", key(Key.Enter))
        shotUntil("lyr_link_found") { findAll(TAG_LINK_CAND).size == 2 }
        assertEquals(listOf("vaundy idea"), searched.toList())
        press(TAG_LINK_CAND)
        shotUntil("lyr_link_done") { app.linking == null && shown()?.lines?.size == 8 }
        assertEquals("選んだ歌詞 0", shown()!!.lines[0].text)
        assertTrue(app.lyricsLink.pinned(song))
        // back to automatic, from the same dialog
        open("lyr_link_pinned") { app.linking = song }
        press(words = words(R.string.lyrics_hook_auto))
        shotUntil("lyr_link_auto") { app.linking == null && shown()?.lines?.size == 6 }
        assertFalse(app.lyricsLink.pinned(song))
    }

    @Test fun `a video without words of its own says so at once, as none is read here`() {
        playing()
        app.lyricsLink.captions = { _, _ -> null }
        assertEquals(LyricsLink.Outcome.NOTHING, app.lyricsLink.linkAddress(song, "https://www.youtube.com/watch?v=jNQXAC9IVRw", shown()))
    }

    @Test fun `where videos can be read, the dialog offers it, and says how the reading ended`() {
        playing()
        MediaClips.engine = FakeClips()
        try {
            // (nothing is fetched in a test: the reading ends at once as skipped)
            assertTrue(VideoOcr.HERE && VideoOcr.off)
            open("lyr_link_video") { app.linking = song }
            press(words = words(R.string.lyrics_hook_video))
            shotUntil("lyr_link_video_said") { findAll(words = words(VideoOcr.outcomeText(VideoOcr.SKIPPED))).isNotEmpty() }
        } finally { MediaClips.engine = null }
    }

    @Test fun `the report tells how a reading went, not of which song or what was read`() {
        VideoOcr.records(app)!!.add(VideoRecord(song.id.value, "Vaundy - secret song", 1L, true).apply { code = VideoOcr.BLOCKED; step("player IOS: HTTP 403"); step("line 1.0 s: secret line") })
        val said = app.report()
        assertTrue(said, "by hand, video could not be fetched; player IOS: HTTP 403" in said)
        assertFalse(said, "secret" in said)
    }

    @Test fun `lyrics pasted into the dialog have a field of many lines`() {
        playing()
        open("lyr_paste_before") { app.linking = song }
        press(words = words(R.string.lyrics_hook_paste))
        shot("lyr_paste", 0.6f)
        val field = find(words = words(R.string.lyrics_hook_paste)) { it.config.contains(SemanticsActions.SetText) }
        assertTrue("$field", field.height >= 95f)
        val button = find(words = words(R.string.lyrics_hook_link))
        assertTrue("the button stands at its side", button.center.x > field.right)
    }

    @Test fun `a page found in the browser is the song's lyrics, and the dialog is shut`() {
        playing()
        val was = LyricsBrowser.window
        var link: ((String, String?) -> LyricsLink.Outcome)? = null
        lateinit var done: () -> Unit
        val at = ArrayList<String>()
        LyricsBrowser.window = LyricsBrowser.Opener { address, _, l, d, _ -> at += address; link = l; done = d; true }
        try {
            open("lyr_browser_before") { app.linking = song }
            type(TAG_LINK_QUERY, "vaundy idea")
            press(words = words(R.string.lyrics_hook_browser))
            shotUntil("lyr_browser_open") { link != null }
            assertEquals(listOf(LyricsPages.searchUrl("vaundy idea", words(R.string.lyrics_hook_search_word))), at)
            // (an article of Namuwiki's as the browser shows it: the app's own request for one is refused there)
            val rows = (0 until 6).joinToString("") { "本の一行 $it<br>발음 $it<br>책의 한 줄 $it<br>" }
            val page = "<html><head><title>x - 나무위키</title></head><body><h2>1. 개요</h2><p>노래</p><h2>2. 가사</h2><details><summary>[ 가사 보기 ]</summary>$rows</details><h2>3. 여담</h2></body></html>"
            assertEquals(LyricsLink.Outcome.OK, link!!("https://namu.wiki/w/x", page))
            EventQueue.invokeAndWait(done)
            shotUntil("lyr_browser_done") { app.linking == null && findAll(TAG_DIALOG).isEmpty() && shown()?.lines?.any { l -> l.toString().contains("책의 한 줄") } == true }
            assertTrue(app.lyricsLink.pinned(song))
            // (another song's dialog that is open by then stays)
            val other = song.copy(id = TrackId("spotify:track:other"))
            EventQueue.invokeAndWait { app.linking = other; done() }
            assertEquals(other, app.linking)
        } finally { LyricsBrowser.window = was }
    }

    @Test fun `lyrics are written, saved with Ctrl Enter, and deleted`() {
        playing()
        open("lyr_edit_open") { app.editing = song }
        assertEquals("nothing to delete yet", 0, findAll(words = words(R.string.lyrics_edit_delete)).size)
        type(TAG_EDIT_TEXT, "[00:01.00]첫 줄\n[00:03.00]둘째 줄\n[00:05.00]셋째 줄")
        shot("lyr_edit_typed", 0.5f)
        val d = find(TAG_DIALOG)
        for (w in listOf(R.string.lyrics_edit_save, R.string.lyrics_edit_template)) assertTrue(find(words = words(w)).let { it.top > d.top && it.bottom < d.bottom })
        assertNotNull(find(words = words(R.string.lyrics_edit_check_synced, 3)))
        assertTrue(key(Key.Enter, ctrl = true))
        shotUntil("lyr_edit_saved") { app.editing == null && shown()?.lines?.size == 3 }
        assertEquals(listOf("첫 줄", "둘째 줄", "셋째 줄"), shown()!!.lines.map { it.text })
        open("lyr_edit_mine") { app.editing = song }
        shotUntil("lyr_edit_mine") { findAll(words = words(R.string.lyrics_edit_delete)).isNotEmpty() }
        press(words = words(R.string.lyrics_edit_delete))
        shotUntil("lyr_edit_deleted") { app.editing == null && shown()?.lines?.size == 6 }
        assertFalse(app.lyricsLink.pinned(song))
    }

    @Test fun `the source is told, and every source is asked again`() {
        playing()
        open("lyr_info_open") { app.lyricsInfo = song }
        val lines = findAll(TAG_INFO_LINE)
        assertTrue("${lines.size}", lines.size >= 2)
        assertTrue(findAll(words = words(R.string.lyrics_info_lyrics, "NetEase Cloud Music")).isNotEmpty())
        press(words = words(R.string.lyrics_info_search_again))
        gone("lyr_info_again")
    }

    @Test fun `the words beside one's own song are its lyrics, before anyone is asked`() {
        val folder = File(dir, "music/가수 1/새벽 산책")
        File(folder, "01 - 노래 1.LRC").writeBytes("[00:01.00]새벽 공기가\n[00:03.50]아직 차가워".toByteArray(charset("EUC-KR")))
        File(folder, "02 - 노래 2.lrc").writeText("")
        songs()
        val of = app.library.songs.associateBy { File(app.folders.file(it.trackId.value)!!.file).name }
        val t = of.getValue("01 - 노래 1.wav")
        assertEquals("[00:01.00]새벽 공기가\n[00:03.50]아직 차가워", OwnWords.beside(File(folder, "01 - 노래 1.wav")))
        assertNull("an empty one is none", OwnWords.beside(File(folder, "02 - 노래 2.wav")))
        assertNull(OwnWords.beside(File(folder, "03 - 노래 3.wav")))
        EventQueue.invokeAndWait { app.store.update { it.copy(track = t.track()) } }
        shotUntil("lyr_own") { app.lyrics.lyrics.value[t.trackId] is LyricsFor.Found }
        val l = (app.lyrics.lyrics.value[t.trackId] as LyricsFor.Found).lyrics
        assertEquals(listOf("새벽 공기가", "아직 차가워"), l.lines.map { it.text })
        assertTrue(l.synced)
        assertTrue(l.source, l.source.startsWith(app.getString(R.string.net_lyrics)))
    }

    @Test fun `an engine is chosen, and its key is typed as dots, kept sealed and taken out again`() {
        SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain.reversed(); override fun open(sealed: String) = sealed.reversed() }
        val p = app.browse.prefs
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("lyrics")) }
        shot("mt_page", 0.8f)
        assertTrue("the phone's own translator is not offered", findAll(words = words(R.string.mt_engine_device)).isEmpty())
        inSight("DeepL").center.let { click(it.x, it.y) }
        shot("mt_deepl", 0.6f)
        assertEquals(MachineTranslate.DEEPL, MachineTranslate.engine(p))
        val name = "DeepL " + words(R.string.mt_key)
        inSight(words(R.string.save))
        find(words = name) { it.config.contains(SemanticsActions.SetText) }.center.let { click(it.x, it.y) }
        find(words = name) { n -> n.config.contains(SemanticsActions.SetText).also { if (it) n.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString("secret-key:fx")) } }
        shot("mt_typed", 0.5f)
        assertTrue("it is not to be read", findAll(words = "secret-key:fx").isEmpty())
        press(words = words(R.string.save))
        shot("mt_saved", 0.6f)
        assertEquals("secret-key:fx", SecureVault.get(p, MachineTranslate.KEY_DEEPL))
        assertTrue(findAll(words = words(R.string.key_set)).isNotEmpty())
        assertFalse("not in what the user copies for a report", "secret-key" in app.report())
        assertTrue("nor as it is on the disk", File(dir, "app").walk().filter { it.isFile && it.length() < 1_000_000 }.none { "secret-key" in it.readText() })
        press(words = words(R.string.key_remove))
        shot("mt_removed", 0.5f)
        assertFalse(SecureVault.has(p, MachineTranslate.KEY_DEEPL))
        inSight(words(R.string.mt_engine_gweb)).center.let { click(it.x, it.y) }
        shot("mt_gweb", 0.5f)
        assertTrue(findAll(words = words(R.string.mt_gweb_note)).isNotEmpty())
    }

    /** Where [name] is once the page is scrolled to it. */
    private fun inSight(name: String): Rect {
        repeat(24) {
            findAll(words = name).firstOrNull { it.top > 60f && it.bottom < 620f }?.let { return it }
            mouse(androidx.compose.ui.input.pointer.PointerEventType.Scroll, 900f, 400f, wheel = 1.5f); shot("set_lyrics_scroll", 0.4f)
        }
        throw AssertionError("$name not come to")
    }

    @Test fun `the sources have an order and a switch each, and the letters a size for the window and one for the panel`() {
        val l = app.browse.lyrics
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("lyrics")) }
        val b = shot("set_lyrics_rows", 1f)
        assertTrue(colours(b) > 15)
        for (r in listOf(R.string.lyrics_online, R.string.lyrics_ko_trans, R.string.lyrics_size, R.string.pc_whole, R.string.pc_panel)) assertTrue(words(r), findAll(words = words(r)).isNotEmpty())
        val before = l.rows(true)
        assertEquals("apple_ttml", before[0])
        val down = words(R.string.nav_move_down) + ": " + com.oneuibook.siren.next.lyrics.AppleTtml.NAME
        inSight(down).center.let { click(it.x, it.y) }
        shot("set_lyrics_moved", 0.6f)
        assertEquals(listOf(before[1], before[0]) + before.drop(2), l.rows(true))
        inSight("LRCLIB")
        find(TAG_SWITCH, "LRCLIB").center.let { click(it.x, it.y) }
        assertFalse(l.rowOn("lrclib"))
        inSight(words(R.string.lyrics_video_ocr))
        find(TAG_SWITCH, words(R.string.lyrics_video_ocr)).center.let { click(it.x, it.y) }
        shot("set_lyrics_video", 0.4f)
        assertFalse(VideoOcr.enabled(app))
        inSight(words(R.string.lyrics_clear_cache))
        shot("set_lyrics_end", 0.4f)
        l.setSp(LyricsPrefs.Size.MAIN_PAGE, 40f)
        assertEquals(40f, l.sp(LyricsPrefs.Size.MAIN_PAGE), 0f)
    }
}
