package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.Shortcut.Group.LIST
import com.oneuibook.siren.next.desktop.Shortcut.Group.PLAYING
import com.oneuibook.siren.next.desktop.Shortcut.Group.PREVIEW
import com.oneuibook.siren.next.desktop.Shortcut.Group.WINDOW
import com.oneuibook.siren.next.desktop.shell.Player
import com.oneuibook.siren.next.preview.PreviewFeed
import kotlin.math.roundToInt

/**
 * What the window's keys do (docs/PC_REBUILD_PLAN.md §3.2), all of them in one table ([all]), which the settings show too. The song
 * table on the page is asked first ([com.oneuibook.siren.next.browse.TrackTable]).
 */
class PcKeys(private val app: PcApp) {
    /** Set by the window ([Main]): over the whole screen, and there and back again. */
    var full: () -> Boolean = { false }
    var fill: () -> Unit = {}
    /** Set by [com.oneuibook.siren.next.desktop.shell.PcShell]: what the buttons of the playing song do. */
    internal var player: Player? = null
    /** Set by [com.oneuibook.siren.next.desktop.shell.PcShell]: a menu or a sheet stands over everything, which Esc closes first. */
    var over: () -> Boolean = { false }
    /** Set by [com.oneuibook.siren.next.desktop.shell.PcShell]: the user goes from button to button with Tab. */
    var tabbing: () -> Boolean = { false }

    /** Set by [com.oneuibook.siren.next.desktop.shell.PcShell]: 재생 of the song 미리듣기 shows. */
    var playPreview: () -> Unit = {}

    /** Set while what plays is over the whole window: some key was pressed. */
    var heard: () -> Unit = {}

    /** The key that is held down: Windows sends it again and again. */
    private var held: Key? = null

    /** Every key the window takes, as the settings list them. */
    internal val all: List<Shortcut> = listOf(
        Shortcut(PLAYING, R.string.pc_key_toggle, Combo(Key.Spacebar, shift = null), over = true) { app.toggle() },
        Shortcut(PLAYING, R.string.pc_previous, Combo(Key.DirectionLeft, ctrl = true, shift = null), over = true) { app.play.previous() },
        Shortcut(PLAYING, R.string.pc_next, Combo(Key.DirectionRight, ctrl = true, shift = null), over = true) { app.play.next() },
        Shortcut(PLAYING, R.string.pc_key_back, Combo(Key.DirectionLeft, shift = true), again = true) { player?.skip(-SKIP_MS) },
        Shortcut(PLAYING, R.string.pc_key_ahead, Combo(Key.DirectionRight, shift = true), again = true) { player?.skip(SKIP_MS) },
        Shortcut(PLAYING, R.string.pc_key_louder, Combo(Key.DirectionUp, ctrl = true, shift = null), again = true, over = true) { louder(1) },
        Shortcut(PLAYING, R.string.pc_key_quieter, Combo(Key.DirectionDown, ctrl = true, shift = null), again = true, over = true) { louder(-1) },
        Shortcut(PLAYING, R.string.pc_mute, Combo(Key.M)) { player?.mute() },
        Shortcut(PLAYING, R.string.shuffle, Combo(Key.S, ctrl = true)) { player?.shuffleSaid() },
        Shortcut(PLAYING, R.string.pc_repeat, Combo(Key.R, ctrl = true)) { player?.repeat() },
        Shortcut(PLAYING, R.string.set_lyrics, Combo(Key.L), run = ::lyrics),
        Shortcut(PLAYING, R.string.set_lyrics, Combo(Key.L, ctrl = true, shift = null, shown = false), typing = true, over = true, run = ::lyrics),
        Shortcut(PLAYING, R.string.pc_queue, Combo(Key.Q)) { app.shell.queue() },
        Shortcut(PLAYING, R.string.pc_key_now, Combo(Key.J, ctrl = true)) { player?.whereItPlays() },
        Shortcut(WINDOW, R.string.pc_key_search, Combo(Key.K, ctrl = true, shift = null), typing = true, over = true) { app.shell.search() },
        Shortcut(WINDOW, R.string.tab_settings, Combo(Key.Comma, ctrl = true, shift = null), typing = true, over = true) {
            app.shell.leave()
            if (app.browse.stack().lastOrNull() !is Route.Settings) app.browse.open(Route.Settings("main"))
        },
        Shortcut(WINDOW, R.string.a11y_back, Combo(Key.DirectionLeft, alt = true, shift = null), typing = true, over = true, large = true) { BackStack.back() },
        Shortcut(WINDOW, R.string.pc_forward, Combo(Key.DirectionRight, alt = true, shift = null), typing = true, over = true, large = true) { app.trail.forward() },
        Shortcut(WINDOW, R.string.pc_key_close, Combo(Key.Escape, shift = null), typing = true, over = true, large = true) { if (full() && !over()) fill() else BackStack.back() },
        Shortcut(WINDOW, R.string.pc_key_full, Combo(Key.F11, shift = null), typing = true, over = true, large = true) { fill() },
        Shortcut(WINDOW, R.string.pc_mini, Combo(Key.M, ctrl = true, shift = true), typing = true) { app.shell.mini(!app.shell.mini) },
        // (＋ is on the key of = with Shift, and the number pad has one of its own)
        Shortcut(WINDOW, R.string.pc_key_larger, Combo(Key.Equals, ctrl = true, shift = null), Combo(Key.NumPadAdd, ctrl = true, shown = false), again = true) { app.zoom.step(1) },
        Shortcut(WINDOW, R.string.pc_key_smaller, Combo(Key.Minus, ctrl = true, shift = null), Combo(Key.NumPadSubtract, ctrl = true, shown = false), again = true) { app.zoom.step(-1) },
        Shortcut(WINDOW, R.string.pc_key_size, Combo(Key.Zero, ctrl = true), Combo(Key.NumPad0, ctrl = true, shown = false)) { app.zoom.put(Zoom.USUAL) },
        // ([first] has these, with Space)
        Shortcut(PREVIEW, R.string.pc_previous, Combo(Key.DirectionUp), run = null),
        Shortcut(PREVIEW, R.string.pc_next, Combo(Key.DirectionDown), run = null),
        Shortcut(PREVIEW, R.string.play, Combo(Key.Enter), run = null),
        Shortcut(LIST, R.string.pc_key_song, Combo(Key.DirectionUp), Combo(Key.DirectionDown), run = null),
        Shortcut(LIST, R.string.pc_key_ends, Combo(Key.MoveHome), Combo(Key.MoveEnd), run = null),
        Shortcut(LIST, R.string.play, Combo(Key.Enter), run = null),
        Shortcut(LIST, R.string.pc_key_all, Combo(Key.A, ctrl = true), run = null),
        Shortcut(LIST, R.string.pc_key_find, Combo(Key.F, ctrl = true), run = null),
        Shortcut(LIST, R.string.pl_remove_track, Combo(Key.Delete), run = null),
    )

    /** Before anything in the window has them. True: it was one of these. */
    fun first(e: KeyEvent): Boolean {
        if (e.type == KeyEventType.KeyDown) heard()
        if (e.type == KeyEventType.KeyUp && held == e.key) held = null
        // (a button that was clicked keeps the keyboard, and Space would press it again)
        if (!plain(e) || e.isShiftPressed || tabbing() || app.desk.typing) return false
        val feed = feed()
        return when (e.key) {
            Key.Spacebar -> down(e) { feed?.toggle() ?: app.toggle() }
            Key.DirectionUp -> feed != null && down(e) { feed.step(-1) }
            Key.DirectionDown -> feed != null && down(e) { feed.step(1) }
            Key.Enter, Key.NumPadEnter -> feed != null && down(e) { playPreview() }
            else -> false
        }
    }

    /** 미리듣기 where it is what the user looks at, with a song. */
    private fun feed(): PreviewFeed? = app.browse.preview?.takeIf { app.browse.previewing && !app.shell.whole && !app.shell.mini && !over() && it.current != null }

    /** What nothing in the window took. */
    fun rest(e: KeyEvent): Boolean {
        val typing = app.desk.typing
        val ctrl = e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed
        if (!over() && (!typing || (ctrl && e.key == Key.F)) && app.desk.key(e)) return true
        val s = all.firstOrNull { it.run != null && it.fits(e) } ?: return false
        if (typing && !s.typing || !s.over && over() || s.large && app.shell.mini) return false
        return down(e, s.again) { s.run?.invoke() }
    }

    /** The window is left, and may not hear of the key's way up. */
    fun left() { held = null }

    private fun plain(e: KeyEvent) = !e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed

    /** [f] as the key goes down; while it is held only with [again]. */
    private fun down(e: KeyEvent, again: Boolean = false, f: () -> Unit): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val repeats = held == e.key
        held = e.key
        if (again || !repeats) f()
        return true
    }

    private fun lyrics() { if (app.store.value.track != null) app.shell.lyrics() }

    /** [way] steps louder, and how loud it is then said. */
    internal fun louder(way: Int) {
        val now = app.loud.level()
        if (now < 0f) return
        val v = ((now * STEPS).roundToInt() + way).coerceIn(0, STEPS) / STEPS.toFloat()
        app.loud.set(v, true)
        app.say(app.getString(R.string.pc_volume_now, (v * 100).roundToInt()))
    }

    private companion object {
        const val STEPS = 20
        const val SKIP_MS = 5_000L
    }
}
