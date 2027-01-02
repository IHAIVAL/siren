package com.oneuibook.siren.next.output

import android.media.MediaRoute2Info
import androidx.annotation.RequiresApi
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.state.OutputDevice
import java.util.Locale

/**
 * The device this phone is the remote of, made known to Android as an output of Siren's (user 12-26: with Spotify's own app
 * the Now Bar names the device that plays, Siren's said "이 휴대전화"). The media card takes the name from the system's
 * routing session whose id the media session carries ([id]; AOSP MediaDeviceManager, MediaRouter2Manager.areSessionsMatched),
 * and what a tap on the name lists from the routes published beside it: Siren's other devices, and this phone.
 *
 * Nothing sounds through it and nothing is asked of anyone: it says what the store already knows. There is a routing
 * session only while the media session shows another device's song; for this phone's own sound the system names the output
 * by itself, as ever.
 *
 * The system binds the provider ([RemoteRouteService]) to begin with only while the app is on the screen and looks for
 * routes, so that is when a session can begin ([app]); once there, it stays and can change with the app off the screen.
 *
 * Everything on the main thread; [later] and [cancel] run and take back a task there, [clock] is elapsedRealtime.
 */
class RemoteRoute(
    private val phone: Phone,
    private val clock: () -> Long,
    private val later: (Long, Runnable) -> Unit,
    private val cancel: (Runnable) -> Unit,
    /** Picked in the phone's own list of outputs: that device, or null, this phone. */
    private val pick: (Spot?) -> Unit,
    /** [id] is another now. */
    private val changed: () -> Unit,
    /** What plays elsewhere is shown here because that device began, not because the user picked it. */
    private val byItself: () -> Boolean = { false },
) {
    /** A device that plays or can. */
    data class Spot(val kind: OutputDevice.Kind, val device: String, val name: String, val form: String = "") {
        /** Its route's id: another name is another route (a session keeps the name it began with). */
        val route: String get() = kind.name.lowercase(Locale.ROOT) + "-" + device + "-" + Integer.toHexString((name + "/" + form).hashCode())
        fun same(o: Spot?) = o != null && o.kind == kind && o.device == device
    }

    /** The system's side ([RouterPhone]). An interface so that this is tested without a phone. */
    interface Phone {
        var heard: Heard
        /** The routes there are, the playing one first; none: empty. A session offers those it is not on. */
        fun publish(spots: List<Spot>)
        /** Looks for routes ([looking]: the system may bind the provider for it), only listens, or neither (null). */
        fun look(looking: Boolean?)
        /** Asks for a routing session on [route]; false when the system does not list it (yet). */
        fun go(route: String): Boolean
        /** The session there is gives way to one on [route], which the system has or is about to have. */
        fun move(route: String)
        /** Lets the routing session go. */
        fun drop()
    }

    /** What the system tells. */
    interface Heard {
        /** The routes it lists changed. */
        fun listed()
        /** The routing session is on [route] now, and found by [id]. */
        fun on(id: String, route: String)
        fun refused()
        /** That device was picked in the phone's own list. */
        fun picked(route: String)
        /** This phone was picked there, or the session ended by a button of the system's. */
        fun left()
        /**
         * The phone's own output took over, and Android says that nobody asked for it. What this device follows by itself is not
         * brought here then: that would start sound on it with no hand on it, and take the playback from the device that began.
         */
        fun fellBack()
        /** The session is gone by itself. */
        fun lost()
    }

    /** The routing session's id for the media session to carry, null: none. */
    var id: String? = null
        private set
    /** Where that session is. */
    private var at: Spot? = null
    /** What plays and what else can, as the app has it. */
    private var playing: Spot? = null
    private var others = emptyList<Spot>()
    /** A pick on its way: the store follows a moment later, or, after [until], not at all. */
    private class Move(val to: Spot?, val until: Long)
    private var move: Move? = null
    private var published = emptyList<Spot>()
    /** Where the session was asked to be, and until when an answer is waited for. */
    private var asked: Spot? = null
    private var askedUntil = 0L
    /** Not asked for again until the app is on the screen once more. */
    private var refused: Spot? = null
    private var onScreen = false
    /** Routes are looked for until then. */
    private var lookUntil = 0L
    private val tick = Runnable { settle() }

    init {
        phone.heard = object : Heard {
            override fun listed() { if (target() != null) settle() }
            override fun on(id: String, route: String) = this@RemoteRoute.on(id, route)
            override fun refused() { if (asked != null) { giveUp(); settle() } }
            override fun picked(route: String) {
                val to = published.firstOrNull { it.route == route }
                if (to == null || id == null || to.same(target())) return
                move = Move(to, clock() + MOVE_MS)
                settle()
                pick(to)
            }
            override fun left() { if (id != null) { leave(); pick(null) } }
            override fun fellBack() = if (byItself()) lost() else left()
            override fun lost() {
                if (id == null) return
                refused = at
                id = null; at = null; asked = null
                changed()
                settle()
            }
        }
    }

    /** What the media session shows: a song [playing] on another device (null: none, or this phone's), and what [others] could take it over. */
    fun follow(playing: Spot?, others: List<Spot>) {
        if (playing == this.playing && others == this.others && move == null) return
        if (playing != null && this.playing == null) lookAgain()
        this.playing = playing; this.others = others
        settle()
    }

    fun app(onScreen: Boolean) {
        if (this.onScreen == onScreen) return
        this.onScreen = onScreen
        if (onScreen) lookAgain()
        if (target() != null) settle()
    }

    /** The one asked for does not come: no name then, never the last device's. */
    private fun giveUp() {
        refused = asked; asked = null
        if (id != null) { phone.drop(); id = null; at = null; changed() }
    }

    private fun lookAgain() { refused = null; lookUntil = clock() + LOOK_MS }

    /** The sound comes to this phone: no session from now on, before the store says so. */
    fun leave() {
        if (target() == null) return
        move = Move(null, clock() + MOVE_MS)
        settle()
    }

    private fun target(): Spot? = move.let { if (it != null) it.to else playing }

    private fun settle() {
        cancel(tick)
        val now = clock()
        move?.let { m ->
            if (if (m.to == null) playing == null else m.to.same(playing)) move = null
            // (it came to nothing: back to the device that plays)
            else if (now >= m.until) { move = null; lookAgain() }
        }
        val to = target()
        if (to == null) { end(); again(now); return }
        publish(listOf(to) + others.filter { !it.same(to) })
        if (asked != null && now >= askedUntil) giveUp()
        if (at != to && asked != to && refused != to) {
            // (from a session to the next needs neither a search nor the app on the screen: the provider is bound)
            if (if (id != null) { phone.move(to.route); true } else phone.go(to.route)) { asked = to; askedUntil = now + ASK_MS }
        }
        phone.look(id == null && onScreen && now < lookUntil)
        again(now)
    }

    /** Looks again when the next thing waited for is over. */
    private fun again(now: Long) {
        val next = listOfNotNull(move?.until, askedUntil.takeIf { asked != null }, lookUntil.takeIf { target() != null && id == null && onScreen }).filter { it > now }.minOrNull() ?: return
        later(next - now, tick)
    }

    private fun publish(l: List<Spot>) { if (l != published) { published = l; phone.publish(l) } }

    private fun end() {
        asked = null; refused = null
        val was = id
        id = null; at = null
        if (was != null) phone.drop()
        phone.look(null)
        publish(emptyList())
        if (was != null) changed()
    }

    private fun on(new: String, route: String) {
        // (asked for a moment ago, and nothing plays elsewhere any more)
        if (target() == null) { phone.drop(); return }
        at = published.firstOrNull { it.route == route }
        if (asked == at) asked = null
        if (id != new) { id = new; changed() }
        settle()
    }

    companion object {
        /** A pick is taken to have failed after this long. */
        const val MOVE_MS = 15_000L
        const val ASK_MS = 10_000L
        /** With the app on the screen routes are looked for this long, no longer. */
        const val LOOK_MS = 15_000L

        /**
         * Where [o] is. One of [sirens]' own player on Spotify Connect is that Siren, as its row in the list is ([Outputs.rows]): one
         * name for a device, and not itself once more beside it.
         */
        fun spot(o: OutputDevice, sirens: List<Peer> = emptyList()): Spot? = when {
            !o.remote || o.name.isEmpty() -> null
            o.kind == OutputDevice.Kind.SIREN -> Spot(o.kind, o.id, o.name, o.type)
            else -> Outputs.sirenOf(o, sirens)?.let { Spot(OutputDevice.Kind.SIREN, it.id, it.name, it.form) } ?: Spot(o.kind, o.id, o.name, o.type)
        }

        /** The system's kind of device, for its icon. */
        @RequiresApi(35)
        fun typeOf(s: Spot): Int {
            val siren = if (s.kind == OutputDevice.Kind.SIREN) s.form else DeviceForm.ofSirenName(s.name)?.name
            return when (siren?.uppercase(Locale.ROOT) ?: s.form.uppercase(Locale.ROOT)) {
                "PHONE", "FOLDABLE", "SMARTPHONE" -> MediaRoute2Info.TYPE_REMOTE_SMARTPHONE
                "TABLET" -> MediaRoute2Info.TYPE_REMOTE_TABLET
                "PC", "COMPUTER" -> MediaRoute2Info.TYPE_REMOTE_COMPUTER
                "TV", "CASTVIDEO", "STB" -> MediaRoute2Info.TYPE_REMOTE_TV
                "AVR" -> MediaRoute2Info.TYPE_REMOTE_AUDIO_VIDEO_RECEIVER
                "GAMECONSOLE" -> MediaRoute2Info.TYPE_REMOTE_GAME_CONSOLE
                "AUTOMOBILE" -> MediaRoute2Info.TYPE_REMOTE_CAR
                else -> MediaRoute2Info.TYPE_REMOTE_SPEAKER
            }
        }
    }
}
