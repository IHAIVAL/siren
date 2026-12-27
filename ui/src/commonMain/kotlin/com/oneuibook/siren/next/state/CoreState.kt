package com.oneuibook.siren.next.state

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.NumberNow
import com.oneuibook.siren.next.core.ffi.OutputKind
import com.oneuibook.siren.next.core.ffi.Place
import com.oneuibook.siren.next.core.ffi.PlaceKind
import com.oneuibook.siren.next.core.ffi.QualityNow
import com.oneuibook.siren.next.core.ffi.Repeat
import com.oneuibook.siren.next.core.ffi.Setting
import com.oneuibook.siren.next.core.ffi.StateChange
import com.oneuibook.siren.next.core.ffi.TextNow
import com.oneuibook.siren.next.core.ffi.TrackNow
import com.oneuibook.siren.next.core.ffi.Output as CoreOutput
import com.oneuibook.siren.next.core.ffi.Playback as CorePlayback
import com.oneuibook.siren.next.core.ffi.Quality as CoreQuality
import com.oneuibook.siren.next.core.ffi.Track as CoreTrack

// The player's state as the core has it (siren-play's state.rs) and as the screens do. The cover's colours are the screens' own.

fun Track.core() = CoreTrack(id.value, title, artist, album, durationMs, artUrl, liked, albumId, artistId, appLiked)
fun CoreTrack.app() = Track(TrackId(id), title, artist, album, durationMs, art, liked, albumId, artistId, appLiked)

fun Quality.core() = CoreQuality(codec, kbps, bits, khz)
fun CoreQuality.app() = Quality(codec, kbps, bits, khz)

internal fun PlayContext.core() = Place(PlaceKind.entries[kind.ordinal], name, artUrl, uri, count)
private fun Place.app() = PlayContext(ContextKind.entries[kind.ordinal], name, art, uri, count)

private fun Playback.core() = CorePlayback(playing, positionMs, reportedAtMs, speed, durationMs, seekMark, heardMs, heardAtMs)
private fun CorePlayback.app() = Playback(playing, positionMs, reportedAtMs, speed, durationMs, seekMark, heardMs, heardAtMs)

private fun OutputDevice.core() = CoreOutput(id, name, OutputKind.entries[kind.ordinal], type)
private fun CoreOutput.app() = OutputDevice(id, name, OutputDevice.Kind.entries[kind.ordinal], form)

/** The parts of this state that are other than in [was]; null: none of the core's. */
internal fun PlayerState.changeFrom(was: PlayerState): StateChange? {
    fun <T, R> part(was: T, now: T, of: (T) -> R): R? = if (was == now) null else of(now)
    val c = StateChange(
        track = part(was.track, track) { TrackNow(it?.core()) },
        upNext = if (was.upNext === upNext) null else part(was.upNext, upNext) { l -> l.map { it.core() } },
        place = part(was.context, context) { it.core() },
        playback = part(was.playback, playback) { it.core() },
        shuffle = part(was.shuffle, shuffle) { it },
        repeat = part(was.repeat, repeat) { Repeat.entries[it.ordinal] },
        output = part(was.output, output) { it.core() },
        singFor = part(was.singFor, singFor) { TextNow(it?.value) },
        bpm = part(was.bpm, bpm) { NumberNow(it) },
        quality = part(was.fileQuality, fileQuality) { QualityNow(it?.core()) },
    )
    return c.takeIf { it != NOTHING }
}

private val NOTHING = StateChange(null, null, null, null, null, null, null, null, null, null)

internal fun PlayerState.with(c: StateChange): PlayerState = copy(
    track = c.track.let { t -> if (t == null) track else t.v?.app() },
    upNext = c.upNext?.map { it.app() } ?: upNext,
    context = c.place?.app() ?: context,
    playback = c.playback?.app() ?: playback,
    shuffle = c.shuffle ?: shuffle,
    repeat = c.repeat?.let { RepeatMode.entries[it.ordinal] } ?: repeat,
    output = c.output?.app() ?: output,
    singFor = c.singFor.let { s -> if (s == null) singFor else s.v?.let(::TrackId) },
    bpm = c.bpm.let { b -> if (b == null) bpm else b.v },
    fileQuality = c.quality.let { q -> if (q == null) fileQuality else q.v?.app() },
)

/** Settings the core wants kept, all at once. */
internal fun SharedPreferences.keep(settings: List<Setting>) {
    val e = edit()
    for (s in settings) when (s) {
        is Setting.Text -> e.putString(s.name, s.v)
        is Setting.Flag -> e.putBoolean(s.name, s.v)
        is Setting.Number -> e.putInt(s.name, s.v)
        is Setting.Long -> e.putLong(s.name, s.v)
    }
    e.apply()
}
