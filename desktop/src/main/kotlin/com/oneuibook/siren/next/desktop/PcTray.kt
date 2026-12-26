package com.oneuibook.siren.next.desktop

import android.graphics.Bitmap
import android.graphics.Canvas
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.ffi.Taskbar
import com.oneuibook.siren.next.desktop.ffi.TaskbarButton
import com.oneuibook.siren.next.desktop.ffi.TaskbarListener
import com.oneuibook.siren.next.desktop.ffi.TaskbarPictures
import com.oneuibook.siren.next.desktop.ffi.TaskbarWords
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.Glyphs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO
import kotlin.math.roundToInt

/**
 * Siren's icon in Windows' tray with its menu, and previous, play and next under the window's picture over the taskbar
 * ([Taskbar]). Nothing of it is needed to play: where Windows has none, [said] tells why.
 */
class PcTray(private val app: PcApp, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    /** The window is wanted, and the whole app's end: the window's to do (Main.kt). */
    var show: () -> Unit = {}
    var quit: () -> Unit = {}
    /** The small window is wanted, or the large one again. */
    var mini: () -> Unit = {}
    /** The last button Windows passed on, for the check. */
    @Volatile var last: TaskbarButton? = null
        private set
    @Volatile private var bar: Taskbar? = null
    @Volatile private var why = "not asked"
    private var window: Pair<Long, Double>? = null
    private var job: Job? = null

    /** For the report: what Windows made of it. */
    val said: String get() = bar?.report() ?: why

    /** Closing the window leaves Siren in the tray: the user's choice, and only while there is an icon to come back by. */
    val keeps: Boolean get() = app.prefs.getBoolean(KEEP, false) && bar?.inTray() == true

    /** [window]: its number at Windows; [scale]: how many pixels one of its dp has. */
    fun start(window: Long, scale: Double) {
        this.window = window to scale
        fun str(id: Int) = app.getString(id)
        val words = TaskbarWords(app = "Siren", previous = str(R.string.a11y_previous), play = str(R.string.play), pause = str(R.string.a11y_pause),
            next = str(R.string.a11y_next), show = str(R.string.pc_tray_show), mini = str(R.string.pc_mini), quit = str(R.string.pc_tray_quit))
        // (the size of Windows' small icons)
        val pictures = pictures((16 * scale).roundToInt())
        val before = job
        job = scope.launch(io) {
            before?.cancelAndJoin()
            bar?.let { bar = null; it.end() }
            val listener = object : TaskbarListener {
                override fun pressed(button: TaskbarButton) {
                    last = button
                    scope.launch { press(button) }
                }
            }
            val b = runCatching { Taskbar.open(window, words, pictures, listener) }.onFailure { why = "$it" }.getOrNull() ?: return@launch
            bar = b
            b.mini(small)
            app.store.state.map { it.track?.let { t -> name(t.title, t.artist) } to it.playback.playing }.distinctUntilChanged().collect { (song, playing) -> b.state(song, playing) }
        }
    }

    /** The window is the small one now, or the large one: the menu has a tick for it. */
    fun small(on: Boolean) { small = on; bar?.mini(on) }
    @Volatile private var small = false

    /** The app speaks another language: the icon and the buttons are asked for again with its words. */
    fun reword() { window?.let { (w, scale) -> start(w, scale) } }

    private fun press(b: TaskbarButton) {
        when (b) {
            TaskbarButton.SHOW -> show()
            TaskbarButton.QUIT -> quit()
            TaskbarButton.MINI -> mini()
            else -> if (acts(app.store.value)) when (b) {
                TaskbarButton.PREVIOUS -> app.play.previous()
                TaskbarButton.NEXT -> app.play.next()
                else -> app.toggle()
            }
        }
    }

    /** For the check: Windows says that [b] was pressed. */
    fun pretend(b: TaskbarButton) { bar?.press(b) }

    fun close() { bar?.end(); bar = null; why = "closed" }

    companion object {
        /** 설정 > 닫으면 트레이로: off until the user turns it on. */
        const val KEEP = "pc_close_to_tray"

        /** (a press may come after the song went: the buttons turn grey a moment later) */
        internal fun acts(s: PlayerState) = s.track != null

        internal fun name(title: String, artist: String) = if (artist.isBlank()) title else "$title · $artist"

        /** The window's icon and the player's own glyphs, [px] pixels a side. */
        internal fun pictures(px: Int): TaskbarPictures {
            fun glyph(g: Glyph): ByteArray {
                val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                Glyphs.draw(Canvas(b), g, px / 2f, px / 2f, px.toFloat(), -1)
                val ints = IntArray(px * px)
                b.getPixels(ints, 0, px, 0, 0, px, px)
                return bytes(ints)
            }
            return TaskbarPictures(px.toUInt(), app = bytes(icon(px)), previous = glyph(Glyph.PREV), play = glyph(Glyph.PLAY), pause = glyph(Glyph.PAUSE), next = glyph(Glyph.NEXT))
        }

        private fun icon(px: Int): IntArray {
            var b = ImageIO.read(PcApp::class.java.getResource("/siren.png"))
            // (halved step by step: in one step most of its pixels would not be looked at)
            while (b.width > px) {
                val to = maxOf(px, b.width / 2)
                b = BufferedImage(to, to, BufferedImage.TYPE_INT_ARGB).also {
                    val g = it.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    g.drawImage(b, 0, 0, to, to, null)
                    g.dispose()
                }
            }
            return b.getRGB(0, 0, b.width, b.height, null, 0, b.width)
        }

        /** Blue, green, red, how opaque: Windows' order. */
        private fun bytes(argb: IntArray): ByteArray =
            ByteBuffer.allocate(argb.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asIntBuffer().put(argb) }.array()
    }
}
