package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.design.Glass
import com.oneuibook.siren.next.desktop.design.GlassMaking
import com.oneuibook.siren.next.desktop.design.GlassWay
import com.oneuibook.siren.next.desktop.frame.Letters
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_PAGE
import java.io.File
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.After
import org.junit.Test

/**
 * The pictures of the glass mock-up (user 12-25 12:57 KST "PC 앱 시안 만들기"): the real app as it is and with each [GlassWay], in both
 * themes, over covers of the user's own screenshots. Only when asked, as the rest of [PcDrawRig].
 */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class PcGlassTest : PcDrawRig() {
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

    private fun jpg(name: String, seconds: Float) {
        pic(name, seconds)
        val png = File(out, "$name.png")
        Image.makeFromEncoded(png.readBytes()).use { File(out, "$name.jpg").writeBytes(it.encodeToData(EncodedImageFormat.JPEG, 94)!!.bytes) }
        png.delete()
    }

    /** The app as it is and each of the ways, on a page of cards and on one of rows. */
    private fun ways(tag: String, ways: List<GlassWay> = GlassWay.entries, rows: Boolean = true) {
        for (dark in listOf(true, false)) {
            ui { app.browse.app.setTheme(if (dark) "dark" else "light") }
            for (way in ways) {
                val name = "${tag}_${if (dark) "dark" else "light"}_${way.ordinal}${way.name.lowercase()}"
                ui { Glass.way = way; app.shell.open(PanelTab.NOW); app.browse.show(Tab.HOME, emptyList()) }
                jpg("${name}_home", 2.5f)
                if (!rows) continue
                ui { app.shell.open(PanelTab.LYRICS); app.browse.show(Tab.HOME, listOf(Route.Detail(list))) }
                pic("_", 2f)
                find(TAG_PAGE).let { at -> mouse(PointerEventType.Scroll, at.center.x, at.center.y, wheel = -60f); pic("_", 0.8f); repeat(5) { mouse(PointerEventType.Scroll, at.center.x, at.center.y, wheel = 1f); pic("_", 0.1f) } }
                mouse(PointerEventType.Move, 2f, 2f)
                jpg("${name}_rows", 1.5f)
            }
        }
        File(out, "_.png").delete()
    }

    @After fun off() { Glass.way = GlassWay.OFF }

    private fun book(name: String, album: String, at: Int, w: Int = 1186, h: Int = 754, rows: Boolean = true, ways: List<GlassWay> = GlassWay.entries) {
        only(name)
        Letters.set()
        ready()
        win(w, h, 1.25f)
        play(album, at)
        pic("_", 2f)
        ways(name, ways, rows)
        val cover = app.art.ready.value[app.store.value.track!!.id]!!.cover.asImageBitmap().asSkiaBitmap()
        val took = (1..12).map { val t = System.nanoTime(); GlassMaking.of(cover, IntSize(1920, 1080), it % 2 == 0); (System.nanoTime() - t) / 1e6 }
        File(out, "times.txt").appendText("$name: both pictures of ${cover.width} px for 1920x1080, ms: ${took.joinToString { "%.0f".format(it) }}\n")
    }

    @Test fun loom() = book("loom", "LOOM", 2)
    @Test fun wrecked() = book("wrecked", "Wrecked", 0)
    @Test fun moon() = book("moon", "Bloody Stream", 0)
    @Test fun replica() = book("replica", "replica", 9)
    /** The notebook's whole screen. */
    @Test fun large() = book("large", "replica", 4, 1536, 816, rows = false)
}
