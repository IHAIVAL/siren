package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.CoverGround
import com.oneuibook.siren.next.desktop.frame.Letters
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Test

/** The pictures of the glass ground as built. Only when asked, as the rest of [PcDrawRig]. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class CoverGroundLookTest : PcDrawRig() {
    override val albums = listOf(
        Triple("Imagine Dragons", "LOOM", listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don't Pray", "Don't Forget Me", "Kid", "Fire in These Hills")),
        Triple("Hoshimachi Suisei", "だって僕は", listOf("だって僕は", "ビビデバ", "もうどうなってもいいや")),
        Triple("Vaundy", "replica", listOf("Audio 001", "ZERO", "美電球", "カーニバル", "踊り子", "恋風邪にのせて", "常熱", "宮", "NEO JAPAN", "怪獣の花唄", "replica")),
        Triple("아이리 칸나", "怪獣の花唄", listOf("怪獣の花唄", "최종화", "새벽")),
        Triple("Coda", "BLOODY STREAM", listOf("BLOODY STREAM", "BLOODY STREAM (Instrumental)", "Great Days")),
        Triple("Imagine Dragons", "Wrecked", listOf("Wrecked", "Follow You", "Cutthroat")),
        Triple("Begmatt", "Bloody Stream", listOf("Bloody Stream", "Bloody Stream (Slowed)", "Night Walk")),
        Triple("ドラマストア", "アイシカケ", listOf("アイシカケ", "東京無理心中", "至上の空論")),
        Triple("Hoshimachi Suisei", "Specter", listOf("Stellar Stellar", "GHOST", "先駆者")),
        Triple("Vaundy", "NeverFiction", listOf("NeverFiction", "Tot Musica", "逆夢")),
        Triple("Onsei TV", "BLOODY STREAM", listOf("BLOODY STREAM", "STAND PROUD", "Fighting Gold")),
    )

    private val list = BrowseItem("playlist", "p1", "spotify:playlist:p1", "드라이브할 때", "맨하탄", "https://i.scdn.co/image/c0", "https://i.scdn.co/image/c0")
    private val album = BrowseItem("album", "b2", "spotify:album:b2", "replica", "Vaundy", "https://i.scdn.co/image/c2", "https://i.scdn.co/image/c2")
    private val artist = BrowseItem("artist", "a2", "spotify:artist:a2", "Vaundy", "", "https://i.scdn.co/image/c2", "https://i.scdn.co/image/c2")

    private fun jpg(name: String, seconds: Float) {
        pic(name, seconds)
        val png = File(out, "$name.png")
        Image.makeFromEncoded(png.readBytes()).use { File(out, "$name.jpg").writeBytes(it.encodeToData(EncodedImageFormat.JPEG, 94)!!.bytes) }
        png.delete()
    }

    private fun theme(dark: Boolean) = ui { app.browse.app.setTheme(if (dark) "dark" else "light") }
    private fun name(dark: Boolean) = if (dark) "dark" else "light"

    private fun rows() {
        ui { app.shell.open(PanelTab.LYRICS); app.browse.show(Tab.HOME, listOf(Route.Detail(list))) }
        pic("_", 2f)
        find(TAG_PAGE).let { at -> mouse(PointerEventType.Scroll, at.center.x, at.center.y, wheel = -60f); pic("_", 0.8f); repeat(5) { mouse(PointerEventType.Scroll, at.center.x, at.center.y, wheel = 1f); pic("_", 0.1f) } }
        mouse(PointerEventType.Move, 2f, 2f)
    }

    private fun begin(name: String, w: Int = 1186, h: Int = 754) { only(name); Letters.set(); ready(); win(w, h, 1.25f) }

    /** A page of cards and one of rows over a cover, in both themes. */
    private fun book(name: String, album: String, at: Int, w: Int = 1186, h: Int = 754, rows: Boolean = true) {
        begin(name, w, h)
        play(album, at)
        pic("_", 2f)
        for (dark in listOf(true, false)) {
            theme(dark)
            ui { app.shell.open(PanelTab.NOW); app.browse.show(Tab.HOME, emptyList()) }
            jpg("${name}_${name(dark)}_home", 2.5f)
            if (rows) { rows(); jpg("${name}_${name(dark)}_rows", 1.5f) }
        }
        val took = (1..12).map { val cover = app.art.ready.value[app.store.value.track!!.id]!!.cover; val t = System.nanoTime(); CoverGround.of(cover); (System.nanoTime() - t) / 1e6 }
        File(out, "times.txt").appendText("$name: a cover's four pictures, ms: ${took.joinToString { "%.0f".format(it) }}\n")
        File(out, "_.png").delete()
    }

    @Test fun loom() = book("loom", "LOOM", 2)
    @Test fun wrecked() = book("wrecked", "Wrecked", 0)
    @Test fun moon() = book("moon", "Bloody Stream", 0)
    @Test fun replica() = book("replica", "replica", 9)
    @Test fun large() = book("large", "replica", 4, 1536, 816, rows = false)

    /** Nothing plays; what is over the window; its menu folded. */
    @Test fun parts() {
        begin("parts")
        for (dark in listOf(true, false)) { theme(dark); ui { app.shell.open(null); app.browse.show(Tab.HOME, emptyList()) }; jpg("parts_${name(dark)}_nothing", 2f) }
        play("LOOM", 2)
        pic("_", 2f)
        for (dark in listOf(true, false)) {
            theme(dark)
            ui { app.shell.open(PanelTab.QUEUE); app.shell.fold(true); app.browse.show(Tab.EXPLORE, emptyList()) }
            jpg("parts_${name(dark)}_folded_explore", 2.5f)
            find(TAG_PAGE).let { at -> repeat(8) { mouse(PointerEventType.Scroll, at.center.x, at.center.y, wheel = 1f); pic("_", 0.1f) } }
            jpg("parts_${name(dark)}_explore_down", 1.5f)
            ui { app.shell.fold(false); app.browse.show(Tab.HOME, listOf(Route.Detail(album))) }
            jpg("parts_${name(dark)}_album", 2.5f)
            ui { app.browse.show(Tab.HOME, listOf(Route.Artist(artist))) }
            jpg("parts_${name(dark)}_artist", 2.5f)
            ui { app.browse.show(Tab.LIBRARY, listOf(Route.Settings("main"))) }
            jpg("parts_${name(dark)}_settings", 2f)
            ui { app.browse.show(Tab.HOME, emptyList()); app.browse.menu.open(list) }
            jpg("parts_${name(dark)}_menu", 1.5f)
            ui { app.browse.back(); app.shell.server = com.oneuibook.siren.next.settings.NEW }
            jpg("parts_${name(dark)}_dialog", 1.5f)
            ui { app.shell.server = null }
            pic("_", 1f)
        }
        File(out, "_.png").delete()
    }

    /** Windows with less room. */
    @Test fun narrow() {
        begin("narrow", 1280, 672)
        play("Wrecked", 0)
        for ((w, h) in listOf(1280 to 672, 900 to 640, 720 to 480)) {
            win(w, h, 1.25f)
            for (dark in listOf(true, false)) {
                theme(dark)
                ui { app.shell.drawer = false; app.shell.open(PanelTab.NOW); app.browse.show(Tab.HOME, emptyList()) }
                jpg("narrow_${w}_${name(dark)}", 2f)
            }
            if (w < 1100) { ui { app.shell.open(null); app.shell.drawer = true }; jpg("narrow_${w}_drawer", 1.5f) }
        }
        File(out, "_.png").delete()
    }
}
