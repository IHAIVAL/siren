package com.oneuibook.siren.next.desktop.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcSettings
import com.oneuibook.siren.next.desktop.ffi.PlacesListener
import com.oneuibook.siren.next.desktop.ffi.PlacesWatch
import com.oneuibook.siren.next.desktop.ffi.SoundPlace
import com.oneuibook.siren.next.desktop.ffi.soundPlaces
import com.oneuibook.siren.next.state.Source
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean

/** What [p] is called, also while it is not there. */
internal fun Context.nameOf(p: PcOutputs.Picked): String = p.name.ifEmpty { getString(R.string.pc_output_picked) }

/** The output that what plays now comes out of; null: not known. */
internal fun PcApp.outputName(): String? = if (store.value.track?.id?.source != Source.SPOTIFY) out.device ?: (outputs.here ?: outputs.usual)?.name
    // (Spotify's web player and its own app sound where Windows plays, whatever is picked)
    else (outputs.here?.takeIf { device.hifi && !store.value.output.remote && !soloist.outputRefused } ?: outputs.usual)?.name

/** What there is to hear this PC from, as Windows knows it. */
interface SoundPlaces {
    /** All that are plugged in and switched on. Not on the window's thread. */
    fun all(): List<SoundPlace>
    /** [changed]: one came or went, or Windows plays to another. On a thread that must not wait. */
    fun watch(changed: () -> Unit): AutoCloseable

    object Windows : SoundPlaces {
        override fun all(): List<SoundPlace> = soundPlaces()
        override fun watch(changed: () -> Unit): AutoCloseable = PlacesWatch.begin(object : PlacesListener { override fun changed() = changed() })
    }
}

/**
 * This PC's sound outputs, and the one the user picked for Siren alone: Windows' own choice is only looked at, never moved. It is
 * kept on this PC, as the outputs are. While the picked one is not there Siren sounds where Windows plays, and goes back once
 * it is there again. On the window's thread; [asks] is where Windows is asked, one after the other.
 */
class PcOutputs(private val settings: PcSettings, private val places: SoundPlaces, private val asks: ExecutorService, private val post: (() -> Unit) -> Unit) : AutoCloseable {
    class Picked(val id: String, val name: String)

    interface Listener {
        /** The user picked another one, or Windows' own. */
        fun onPick() {}
        /** The picked one is there: found at the start, or there again. */
        fun onBack() {}
        /** The picked one went away. */
        fun onGone(name: String) {}
    }

    var listener: Listener = object : Listener {}

    /** What there is; none until [start] was through. */
    var all by mutableStateOf<List<SoundPlace>>(emptyList()); private set
    /** What the user picked, under the name it had last; null: Windows' own. */
    var picked by mutableStateOf(settings[ID]?.ifEmpty { null }?.let { Picked(it, settings[NAME].orEmpty()) }); private set
    /** [picked], while it is there. */
    val here: SoundPlace? get() = picked?.let { p -> all.firstOrNull { it.id == p.id } }
    /** The one Windows plays to. */
    val usual: SoundPlace? get() = all.firstOrNull { it.usual }

    private var watch: AutoCloseable? = null
    private var closed = false
    private val waits = AtomicBoolean()

    /** Looks from now on. */
    fun start() {
        asks.execute { val w = runCatching { places.watch(::look) }.getOrNull(); post { if (closed) w?.close() else watch = w } }
        look()
    }

    /** Asks Windows once more, from any thread. */
    fun look() {
        if (!waits.compareAndSet(false, true)) return
        // (refused once the app closes)
        runCatching {
            asks.execute {
                // (what changes from here on is another look's)
                waits.set(false)
                runCatching(places::all).getOrNull()?.let { now -> post { if (!closed) took(now) } }
            }
        }
    }

    private fun took(now: List<SoundPlace>) {
        val was = here
        if (now != all) all = now
        val p = picked ?: return
        val new = here
        if (new != null && new.name != p.name) keep(Picked(new.id, new.name))
        if (was == null && new != null) listener.onBack() else if (was != null && new == null) listener.onGone(p.name)
    }

    /** From here on this PC sounds at [to]; null: where Windows plays, wherever that is. */
    fun pick(to: SoundPlace?) {
        keep(to?.let { Picked(it.id, it.name) })
        listener.onPick()
    }

    private fun keep(p: Picked?) {
        picked = p
        settings[ID] = p?.id.orEmpty()
        settings[NAME] = p?.name
    }

    override fun close() {
        closed = true
        watch?.close()
        asks.shutdown()
    }

    private companion object {
        const val ID = "output"
        const val NAME = "output_name"
    }
}
