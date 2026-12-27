package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.Sounds
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.app
import kotlin.math.abs

/**
 * What a Spotify song on another Siren's own player comes in, for a device that sees that player on Spotify Connect: Spotify tells
 * nobody, and that Siren does over the link ([Peer.sounds]; user 12-27 "리모컨에서 음질 보아게 해달라니까", whose PC played lossless).
 * Once told of a song there, it stays with it: the link may rest or lose the other device meanwhile.
 */
internal class ToldQuality {
    /** What was told last: of [track] on [device], which goes by [song] there. */
    private class Told(val device: String, val track: String, val song: String, val quality: Quality)
    private var last: Told? = null

    /** [s] with that quality, or without one that is not its song's; [s] itself when there is nothing to change. */
    fun on(s: PlayerState, sirens: List<Peer>): PlayerState {
        val t = s.track
        // (a remote of the link is told with the song, and a song of the user's own or of YouTube Music's is read here)
        if (t == null || t.id.source != Source.SPOTIFY || s.output.kind == OutputDevice.Kind.SIREN) return s
        val told = if (s.output.kind == OutputDevice.Kind.CONNECT) told(s.output, t, sirens) else null
        return if (s.fileQuality == told) s else s.copy(fileQuality = told)
    }

    private fun told(there: OutputDevice, t: Track, sirens: List<Peer>): Quality? {
        val before = last?.takeIf { it.device == there.id && it.track == t.id.value }
        val p = Outputs.ownerOf(there.id, there.name, sirens)
        val x = p?.sounds?.takeIf { isSong(it, p.title, t, before?.song) } ?: return before?.quality
        return x.quality.app().also { last = Told(there.id, t.id.value, x.song, it) }
    }

    /**
     * Whether [x], called [title], is [t], and not the song before or after it: the two devices hear of the next song at their own times.
     * Spotify may know one recording by several ids and in several languages, so where [t] was not told of yet ([before]: what it goes by
     * there), its length will do.
     */
    private fun isSong(x: Sounds, title: String, t: Track, before: String?): Boolean =
        x.song == t.id.value || title.trim().equals(t.title.trim(), true) ||
            if (before != null) x.song == before else x.durationMs > 0 && abs(x.durationMs - t.durationMs) <= SAME_MS

    private companion object { const val SAME_MS = 500L }
}
