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
import com.oneuibook.siren.next.preview.PreviewFeed
import kotlin.math.roundToInt

/**
 * What the window's keys do (docs/PC_REBUILD_PLAN.md §3.2): Space, Ctrl+← →: the player; Ctrl+↑ ↓: louder, quieter;
 * Ctrl+K, Ctrl+L, Ctrl+,: the search, the lyrics, the settings; F11: the whole screen; Esc, Alt+← →: back and forward.
 * On 미리듣기 ↑ and ↓ are the song before and the next, Space stops and goes on with the preview, and Enter plays the song itself.
 * The song table on the page has the arrows, Home, End, Enter, Delete, Ctrl+A and Ctrl+F ([com.oneuibook.siren.next.browse.TrackTable]).
 * The keys a text is written with do nothing here while one is.
 */
class PcKeys(private val app: PcApp) {
    /** Set by the window ([Main]): over the whole screen, and there and back again. */
    var full: () -> Boolean = { false }
    var fill: () -> Unit = {}
    /** Set by [com.oneuibook.siren.next.desktop.shell.PcShell]: the lyrics are opened or shut. */
    var lyrics: () -> Unit = {}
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
    private fun feed(): PreviewFeed? = app.browse.preview?.takeIf { app.browse.previewing && !app.shell.whole && !over() && it.current != null }

    /** What nothing in the window took. */
    fun rest(e: KeyEvent): Boolean {
        val typing = app.desk.typing
        val ctrl = e.isCtrlPressed && !e.isAltPressed && !e.isMetaPressed
        val alt = e.isAltPressed && !e.isCtrlPressed && !e.isMetaPressed
        if (!over() && (!typing || (ctrl && e.key == Key.F)) && app.desk.key(e)) return true
        return when {
            plain(e) -> when (e.key) {
                Key.Escape -> down(e) { if (full() && !over()) fill() else BackStack.back() }
                Key.F11 -> down(e) { fill() }
                Key.Spacebar -> !typing && down(e) { app.toggle() }
                else -> false
            }
            alt -> when (e.key) {
                Key.DirectionLeft -> down(e) { BackStack.back() }
                Key.DirectionRight -> down(e) { app.trail.forward() }
                else -> false
            }
            ctrl -> when (e.key) {
                Key.K -> down(e) { app.shell.search() }
                Key.L -> down(e) { if (app.store.value.track != null) lyrics() }
                Key.Comma -> down(e) { app.shell.leave(); if (app.browse.stack().lastOrNull() !is Route.Settings) app.browse.open(Route.Settings("main")) }
                Key.DirectionRight -> !typing && down(e) { app.play.next() }
                Key.DirectionLeft -> !typing && down(e) { app.play.previous() }
                Key.DirectionUp -> !typing && down(e, again = true) { louder(1) }
                Key.DirectionDown -> !typing && down(e, again = true) { louder(-1) }
                else -> false
            }
            else -> false
        }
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

    private fun louder(way: Int) {
        val now = app.loud.level()
        if (now < 0f) return
        val v = ((now * STEPS).roundToInt() + way).coerceIn(0, STEPS) / STEPS.toFloat()
        app.loud.set(v, true)
        app.say(app.getString(R.string.pc_volume_now, (v * 100).roundToInt()))
    }

    private companion object { const val STEPS = 20 }
}
