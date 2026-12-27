package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_ARTIST_TOP_PAGES
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.PcShell
import com.oneuibook.siren.next.ui.MenuHost
import java.awt.EventQueue
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An artist's popular songs on the PC's page: two cards of three beside each other where there is room (user 12-27, "이런 화면은 인기곡 타일 두개씩 띄워도 되잖아"). */
@OptIn(ExperimentalComposeUiApi::class)
class PcArtistSongsTest : PcWindowRig() {
    private val songs = listOf("しわあわせ", "Kaiju no Hanauta", "踊り子", "タイムパラドックス", "Tokyo Flash", "CHAINSAW BLOOD", "ホムンクルス", "Todome no Ichigeki (feat. Cory Wong)", "不可幸力", "napori")
    override val answers: Map<String, String> by lazy {
        fun pic(id: String) = """[{"url":"https://i.scdn.co/image/$id","width":300,"height":300}]"""
        val by = """[{"name":"Vaundy","id":"va","uri":"spotify:artist:va"}]"""
        fun album(n: Int, name: String, kind: String, date: String) = """{"type":"album","id":"al$n","uri":"spotify:album:al$n","name":"$name","album_type":"$kind","release_date":"$date","total_tracks":${if (kind == "single") 1 else 12},"images":${pic("al$n")},"artists":$by}"""
        val tracks = songs.mapIndexed { i, n -> """{"type":"track","id":"v$i","uri":"spotify:track:v$i","name":"$n","duration_ms":201000,"artists":$by,"album":{"type":"album","id":"al${i % 4}","uri":"spotify:album:al${i % 4}","name":"$n","images":${pic("al${i % 4}")},"artists":$by}}""" }
        super.answers + mapOf("/artists/va" to """{"type":"artist","id":"va","uri":"spotify:artist:va","name":"Vaundy","images":${pic("va")},"followers":{"total":1}}""",
            "/artists/va/top-tracks?market=from_token" to """{"tracks":[${tracks.joinToString()}]}""",
            "/artists/va/albums?include_groups=album&limit=10" to """{"items":[${album(1, "replica", "album", "2023-11-15")},${album(2, "strobo", "album", "2020-05-27")}],"total":2,"next":null}""",
            "/artists/va/albums?include_groups=single&limit=10" to """{"items":[${album(0, "僕らの事にさせて (Prod. Vaundy)", "single", "2026-11-04")}],"total":1,"next":null}""")
    }

    /** The artist's page in a window of [w] × [h] dp, with the panel at the right. */
    private fun at(w: Int, h: Int, name: String, scale: Float = 1f) {
        EventQueue.invokeAndWait {
            scene.close(); app.shell.open(PanelTab.NOW)
            scene = ImageComposeScene((w * scale).toInt(), (h * scale).toInt(), Density(scale), coroutineContext = Dispatchers.Main) { PcShell(app, menus = remember { MenuHost().also { menus = it } }) }
        }
        shot(name)
        shotUntil(name) { findAll(words = songs[0]).any { row().contains(it.center) } }
        shot(name)
    }
    private fun row() = findAll(TAG_ARTIST_TOP_PAGES).firstOrNull() ?: Rect.Zero
    private fun song(i: Int) = findAll(words = songs[i]).firstOrNull { row().contains(it.center) }

    @Test fun `a wide page has two cards of popular songs, a narrower one keeps one`() {
        signIn()
        EventQueue.invokeAndWait { app.browse.open(Route.Artist(BrowseItem("artist", "va", "spotify:artist:va", "Vaundy"))) }
        EventQueue.invokeAndWait { app.browse.app.setTheme("dark"); app.shell.fold(true); app.shell.widen(474f, true) }
        // the user's own window: 2560 × 1528 at 150 %, the left menu as icons, the panel drawn wide
        at(1707, 1019, "artist_songs_two", 1.5f)
        mouse(PointerEventType.Scroll, 1000f, 800f, wheel = 6f)
        shot("artist_songs_two")
        val first = song(0)!!; val second = song(3)!!
        assertEquals("beside each other", first.top, second.top, 1f)
        assertTrue("whole titles: $second in ${row()}", song(4)!!.right < row().right - 100f)
        // drawn on: it stops with a card's left edge where the page begins
        val edge = row().left + 20 * 1.5f
        draw(second.center.x, second.center.y, second.center.y, finger = true, x1 = second.center.x - 330f)
        shot("artist_songs_two_on")
        val inset = first.left - (row().left + (20 + 207 + 12) * 1.5f)
        assertEquals("the first card at the page's margin", edge + inset, song(0)!!.left, 4f)
        at(1280, 720, "artist_songs_one")
        assertTrue("one card: ${song(3)}", song(3).let { it == null || it.left > row().right - 40f })
    }
}
