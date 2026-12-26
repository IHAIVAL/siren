package com.oneuibook.siren.next.link

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Parcel
import com.oneuibook.siren.next.core.ffi.ParcelState
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.ui.Glyph
import kotlinx.coroutines.flow.StateFlow

/** Song files sent to another of the user's devices, which keeps them ("다른 기기로 보내기", [Link] does it), as the shared screens see it. */
interface Giving {
    /** The link is on and this device is paired with another: what else there is to send to says [peers]. */
    val givable: Boolean
    /** The user's other Sirens in reach. */
    val peers: StateFlow<List<Peer>>
    /** The picture of [peer]'s kind of device. */
    fun glyph(peer: Peer): Glyph
    /** What is on its way, sent or coming, and what ended and was not seen yet. */
    val parcels: StateFlow<List<Parcel>>

    /** The files of [songs], files of this device, go to [to]. */
    fun give(to: Peer, songs: List<LocalSong>)
    /** The parcel [id] is off; one that ended is shown no more. */
    fun stopParcel(id: String)
    /** The user saw how the parcels ended. */
    fun parcelsSeen()
}

/** It is over, one way or another. */
val Parcel.ended: Boolean get() = state != ParcelState.GOING && state != ParcelState.WAITING

/** How far [p] is, or how it ended. */
fun wordsOf(c: Context, p: Parcel): String {
    val through = (p.done + p.had + p.failed).toInt()
    val res = when (p.state) {
        ParcelState.GOING -> return if (p.title.isEmpty()) c.getString(R.string.give_starting)
            else c.getString(R.string.give_going, minOf(through + 1, p.total.toInt()), p.total.toInt(), p.title, p.percent.toInt())
        ParcelState.WAITING -> return c.getString(R.string.give_waiting, p.name, through, p.total.toInt())
        ParcelState.FULL -> if (p.sent) R.string.give_sent_full else R.string.give_came_full
        ParcelState.LOST -> R.string.give_lost
        ParcelState.STOPPED -> if (p.sent) R.string.give_sent_stopped else R.string.give_came_stopped
        ParcelState.DONE -> when {
            p.failed > 0u -> if (p.sent) R.string.give_sent_part else R.string.give_came_part
            p.done == 0u -> if (p.sent) R.string.give_sent_had else R.string.give_came_had
            else -> if (p.sent) R.string.give_sent else R.string.give_came
        }
    }
    val said = c.getString(res, p.name, p.done.toInt(), p.failed.toInt())
    return if (p.had > 0u && p.done > 0u) said + " " + c.getString(R.string.give_had, p.had.toInt()) else said
}
