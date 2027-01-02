package com.oneuibook.siren.next.link

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.NotSynced
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.Status
import com.oneuibook.siren.next.core.ffi.Syncing
import com.oneuibook.siren.next.core.ffi.Typed

/** How one of the user's other devices stands to this one. */
enum class At { HERE, AGAIN, LOOKING, CLOCK, NOT_FOUND, NO_WIFI, OFF }

/** One of the user's other devices, in reach ([peer]) or met not long ago. */
data class MyDevice(val id: String, val name: String, val at: At, val peer: Peer? = null)

/** What the link knows of the devices that are not in reach. */
data class Reach(val running: Boolean = false, val coming: Set<String> = emptySet(), val otherTime: Set<String> = emptySet(), val looked: Boolean = false, val wifi: Boolean = true,
    /** Where this device can be dialled; 0: it can't. */
    val port: Int = 0) {
    constructor(s: Status) : this(s.running, s.coming.toSet(), s.otherTime.toSet(), s.looked, s.wifi, s.port.toInt())

    private fun of(id: String) = when {
        !running -> At.OFF
        !wifi -> At.NO_WIFI
        id in otherTime -> At.CLOCK
        id in coming -> At.AGAIN
        looked -> At.NOT_FOUND
        else -> At.LOOKING
    }

    /**
     * Those in reach, then the others of [met]. A device that got a new id (installed again, [Link.idTaken]) is not there twice: it has
     * its name and form still.
     */
    fun devices(peers: List<Peer>, met: List<Met>): List<MyDevice> {
        val here = peers.map { it.id }.toSet()
        val called = peers.map { it.name to it.form }.toSet()
        return peers.map { MyDevice(it.id, it.name, At.HERE, it) } +
            met.filter { it.id !in here && (it.name to it.form) !in called }.map { MyDevice(it.id, it.name, of(it.id)) }
    }
}

/** The line under [d]'s name (설정 > 내 Siren 기기, on the phone and on the PC). */
fun wordsOf(c: Context, d: MyDevice): String = when (d.at) {
    At.HERE -> c.getString(R.string.link_at_here, listOfNotNull(d.peer?.title, d.peer?.artist).filter { it.isNotEmpty() }.joinToString(" · ")
        .ifEmpty { c.getString(R.string.link_idle) })
    At.AGAIN -> c.getString(R.string.link_at_again)
    At.LOOKING -> c.getString(R.string.link_at_looking)
    At.CLOCK -> c.getString(R.string.link_at_clock)
    At.NOT_FOUND -> c.getString(R.string.link_at_not_found)
    At.NO_WIFI -> c.getString(R.string.link_at_no_wifi)
    At.OFF -> c.getString(R.string.link_at_off)
}

/**
 * How far what is kept the same on the devices is: a title, and the line under it. Null: no device was met yet. [time]: how a time of the
 * clock is written here.
 */
fun wordsOf(c: Context, s: Syncing, time: (Long) -> String): Pair<String, String>? {
    val t = s.trouble
    return when {
        s.of > 0u -> c.getString(R.string.link_sync_going) to c.getString(R.string.link_sync_count, s.done.toInt(), s.of.toInt())
        t != null -> c.getString(R.string.link_sync_failed) to c.getString(when (t.why) {
            NotSynced.CUT -> R.string.link_sync_cut
            NotSynced.NO_ROOM -> R.string.link_sync_full
            NotSynced.UNREADABLE -> R.string.link_sync_unreadable
        }, t.device, t.docs.toInt())
        s.at > 0 -> c.getString(R.string.link_sync_done) to "${s.with} · ${time(s.at)}"
        else -> null
    }
}

/** What became of the address typed for "주소로 연결"; null: none was. */
fun wordsOf(c: Context, t: Typed): String? = when (t) {
    Typed.Idle -> null
    Typed.Trying -> c.getString(R.string.link_address_trying)
    is Typed.Reached -> c.getString(R.string.link_address_reached, t.v1)
    Typed.Failed -> c.getString(R.string.link_address_failed)
}
