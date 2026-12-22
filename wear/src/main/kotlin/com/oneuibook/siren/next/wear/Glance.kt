package com.oneuibook.siren.next.wear

import com.oneuibook.siren.next.watch.WatchAsk
import com.oneuibook.siren.next.watch.WatchNow
import com.oneuibook.siren.next.watch.WatchPicture
import com.oneuibook.siren.next.watch.WatchWire
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The tile's one short look at the phone: asks what plays (and passes on the button that was tapped), waits for the
 * answer, says goodbye. Between two looks nothing listens and nothing is kept open.
 */
class Glance(private val phone: Phone, private val clock: () -> Long, private val appOpen: () -> Boolean) {
    /** [now] null: the phone did not say, [why]. [picture]: a new one it sent. [settled] false: the tapped button has not shown its effect yet. */
    class Seen(val now: WatchNow?, val picture: WatchPicture?, val why: WatchModel.Link, val settled: Boolean)

    private data class Heard(val now: WatchNow? = null, val picture: WatchPicture? = null, val lost: Phone.Lost? = null)

    /** [before]: what the tile shows; [have]: the song whose picture it has; [press]: a [WatchAsk] of the tapped button. */
    suspend fun look(px: Int, before: WatchNow?, have: String, press: String?): Seen {
        val heard = MutableStateFlow(Heard())
        phone.listen { path, b ->
            when (path) {
                WatchWire.NOW -> WatchNow.of(b)?.let { heard.value = heard.value.copy(now = it, lost = null) }
                WatchWire.ART -> WatchPicture.of(b)?.let { heard.value = heard.value.copy(picture = it) }
            }
        }
        fun say(a: WatchAsk) = phone.send(a) { heard.value = heard.value.copy(lost = it) }
        fun settled(h: Heard): Boolean {
            val n = h.now ?: return false
            return when (press) {
                null -> true
                WatchAsk.TOGGLE -> n.hasSong && n.playing != before?.playing
                else -> n.hasSong && n.key != before?.key
            }
        }
        try {
            say(WatchAsk(WatchAsk.OPEN, 1, px, have, clock()))
            if (press != null) say(WatchAsk(press, at = clock()))
            withTimeoutOrNull(ANSWER_MS) { heard.first { it.now != null || it.lost != null } }
            if (heard.value.now != null) withTimeoutOrNull(if (press == null) PICTURE_MS else PRESS_MS) {
                heard.first { h -> settled(h) && (h.now!!.key.let { it.isEmpty() || it == have || it == h.picture?.key }) }
            }
            val h = heard.value
            val why = when {
                h.now != null -> WatchModel.Link.OK
                h.lost == Phone.Lost.NO_PHONE -> WatchModel.Link.NO_PHONE
                h.lost == Phone.Lost.NO_SIREN -> WatchModel.Link.NO_SIREN
                else -> WatchModel.Link.NO_ANSWER
            }
            return Seen(h.now, h.picture, why, settled(h))
        } finally {
            if (!appOpen()) phone.send(WatchAsk(WatchAsk.CLOSE)) {}
            phone.unlisten()
        }
    }

    companion object {
        /** The phone's Siren may have to be started by the question. */
        const val ANSWER_MS = 4000L
        const val PICTURE_MS = 1500L
        /** A tapped button's effect: the next song's name and picture. */
        const val PRESS_MS = 2500L
    }
}
