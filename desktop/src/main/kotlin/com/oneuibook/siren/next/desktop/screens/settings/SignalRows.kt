package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.SoundWay
import com.oneuibook.siren.next.desktop.app.fitted
import com.oneuibook.siren.next.desktop.app.khz
import com.oneuibook.siren.next.desktop.app.outputName
import com.oneuibook.siren.next.desktop.app.wordsOf
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

internal const val TAG_SIGNAL = "pc_signal"

/** One place the sound goes through: which, what is so there, and a line on it. */
internal data class SignalStep(val place: String, val value: String, val note: String = "")

/** What Siren is set to do to a song of its own ([SoundWay.plain] says whether it does). */
internal class SignalSets(val volume: Float = 1f, val gain: Float = 1f, val balance: Int = 0, val crossfadeS: Int = 0, val pauseFade: Boolean = false)

/** The way of what plays from its file to this PC's output (the phone's SignalPath.kt, as far as a PC tells it). */
internal fun PcApp.signalSteps(s: PlayerState, way: SoundWay, sets: SignalSets): List<SignalStep> {
    val track = s.track
    val source = getString(R.string.bpa_step_source)
    val output = getString(R.string.pc_sig_out)
    if (track == null) return listOf(SignalStep(source, getString(R.string.sig_none), getString(R.string.sig_none_note)))
    if (s.output.remote) return listOf(SignalStep(getString(R.string.bpa_step_output), Outputs.nameOf(s.output, link.peers.value, link.friends.value).ifEmpty { getString(R.string.sig_away_other) }, getString(R.string.sig_away)))
    if (track.id.source == Source.SPOTIFY) return listOfNotNull(SignalStep(source, "Spotify", if (device.hifi && soloist.evened) getString(R.string.sig_siren_evened) else ""), SignalStep(output, getString(R.string.pc_sig_spotify), getString(R.string.pc_sig_spotify_note)),
        outputName()?.let { SignalStep(getString(R.string.bpa_step_output), it) })
    val song = s.fileQuality
    val own = song?.takeIf { it.khz > 0f }?.let { khz((it.khz * 1000).roundToInt()) }.orEmpty()
    val fitted = way.device != null && way.fitted(song)

    fun engine(): SignalStep {
        val place = getString(R.string.bpa_step_engine)
        val quiet = (sets.volume * 100).roundToInt().takeIf { it < 100 }
        val always = listOfNotNull(
            if (fitted) getString(R.string.sig_siren_rate, khz(way.rate)) else null,
            quiet?.let { getString(R.string.pc_sig_volume, it) },
            if (abs(sets.gain - 1f) > 0.001f) getString(R.string.sig_siren_gain, String.format(Locale.US, "%+.1f", 20 * log10(sets.gain.coerceAtLeast(0.0001f)))) else null,
            if (sets.balance != 0) getString(R.string.sig_siren_balance, (if (sets.balance < 0) "L " else "R ") + abs(sets.balance)) else null)
        val ends = listOfNotNull(if (sets.crossfadeS > 0) getString(R.string.sig_siren_crossfade, sets.crossfadeS) else null, if (sets.pauseFade) getString(R.string.sig_siren_fade) else null)
        return when {
            always.isNotEmpty() -> SignalStep(place, (always + ends).joinToString(" · "), if (way.alone && quiet != null && always.size == 1) getString(R.string.pc_sig_full) else "")
            way.plain == true -> SignalStep(place, getString(R.string.sig_wl_through), if (ends.isEmpty()) getString(R.string.pc_sig_through) else getString(R.string.pc_sig_ends, ends.joinToString(" · ")))
            way.plain == false -> SignalStep(place, ends.joinToString(" · ").ifEmpty { getString(R.string.sig_wl_touched) }, getString(R.string.pc_sig_touched))
            else -> SignalStep(place, ends.joinToString(" · ").ifEmpty { getString(R.string.sig_siren_none) })
        }
    }

    fun out(): SignalStep {
        val why = way.why?.let { getString(R.string.pc_excl_shared, getString(wordsOf(it))) }.orEmpty()
        return when {
            way.device == null -> SignalStep(output, getString(R.string.pc_sig_idle), why)
            way.alone -> SignalStep(output, getString(R.string.pc_excl_open) + " · ${way.bits}bit/" + khz(way.rate), if (fitted) getString(R.string.pc_sig_fitted, own, khz(way.rate)) else getString(R.string.pc_sig_alone))
            else -> SignalStep(output, listOf(getString(R.string.pc_sig_mixer), if (way.mixRate > 0) khz(way.mixRate) else "").filter { it.isNotEmpty() }.joinToString(" · "),
                why.ifEmpty { if (way.mixRate > 0 && way.mixRate != way.rate) getString(R.string.pc_sig_mixed_to, khz(way.rate), khz(way.mixRate)) else getString(R.string.pc_sig_mixed) })
        }
    }

    return listOfNotNull(
        SignalStep(source, song?.steps()?.first() ?: getString(R.string.sig_source_unread), if (song != null && !song.lossless) getString(R.string.sig_lossy) else ""),
        engine(), out(), way.device?.let { SignalStep(getString(R.string.bpa_step_output), it) })
}

/** What is set for the song that plays; an output that is Siren's alone lets all but the volume rest. */
private fun PcApp.sets(s: PlayerState, volume: Float, uri: String?): SignalSets {
    val rests = out.acting
    // (a song of YouTube Music's keeps its levels, LocalPlayback.level)
    val levels = !rests || s.track?.id?.source == Source.YTM
    return SignalSets(volume, if (levels) LocalSound.factorFor(prefs, uri) else 1f, if (levels) LocalSound.balance(prefs) else 0,
        if (rests) 0 else LocalSound.crossfadeMs(prefs) / 1000, !rests && LocalSound.pauseFadeMs(prefs) > 0)
}

/** [turned]: read for the card to be drawn anew when something next to it was set. */
@Composable
internal fun SignalPath(app: PcApp, turned: () -> Int) {
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val id = s.track?.id
    val uri = remember(id) { id?.takeIf { it.source == Source.LOCAL }?.let { i -> app.local.fullQueue().firstOrNull { it.trackId == i }?.uri } }
    turned()
    val au = System.getenv("AU") != null
    val steps = app.signalSteps(s, if (au) SoundWay(wanted = true, device = "USB Audio DAC", rate = 44100, bits = 16, plain = true) else app.exclusive.way, app.sets(s, app.loud.shown.coerceAtLeast(0f), uri))
    if (au && steps.size >= 3) { SignalCard(app, steps); return }
    Column(Modifier.fillMaxWidth().testTag(TAG_SIGNAL)) {
        Words(app.getString(R.string.bpa_signal_path), ink(Sizes.BODY, look.text), Modifier.padding(top = 14.dp, bottom = 4.dp))
        for (step in steps) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Words(step.place, ink(12.5f, look.text2, line = 1.4f), Modifier.width(PLACE.dp).padding(end = 12.dp), lines = 2)
            Column(Modifier.weight(1f)) {
                Words(step.value, ink(12.5f, look.text, line = 1.4f), lines = 3)
                if (step.note.isNotEmpty()) Words(step.note, ink(12.5f, look.text2, line = 1.4f), lines = 3)
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 9.dp).height(1.dp).background(look.separator))
    }
}

private const val PLACE = 120

/** MOCK of 01-02, never merge: the signal path as a card, what the song is → what goes out, large. */
@Composable
private fun SignalCard(app: PcApp, steps: List<SignalStep>) {
    val look = LocalLook.current
    val from = steps.first()
    val out = steps.first { it.place == app.getString(R.string.pc_sig_out) }
    val rest = steps.filter { it !== from && it !== out }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp).testTag(TAG_SIGNAL).background(look.under, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(horizontal = 22.dp, vertical = 18.dp)) {
        Words(app.getString(R.string.bpa_signal_path), ink(12.5f, look.text2, com.oneuibook.siren.next.desktop.design.STRONG))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Words(from.place, ink(12f, look.text2))
                Words(from.value, ink(21f, look.text, com.oneuibook.siren.next.desktop.design.STRONG, -0.01f, 1.3f), lines = 2)
                if (from.note.isNotEmpty()) Words(from.note, ink(12.5f, look.text2, line = 1.4f), lines = 2)
            }
            Words("→", ink(24f, look.accent), Modifier.padding(horizontal = 16.dp))
            Column(Modifier.weight(1.2f)) {
                Words(out.place, ink(12f, look.text2))
                Words(out.value, ink(21f, look.accent, com.oneuibook.siren.next.desktop.design.STRONG, -0.01f, 1.3f), lines = 2)
                if (out.note.isNotEmpty()) Words(out.note, ink(12.5f, look.text2, line = 1.4f), lines = 2)
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp).height(1.dp).background(look.separator))
        Row(Modifier.fillMaxWidth()) {
            for (step in rest.reversed()) Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Words(step.place, ink(12f, look.text2))
                Words(step.value, ink(13.5f, look.text, line = 1.4f), lines = 2)
                if (step.note.isNotEmpty()) Words(step.note, ink(12.5f, look.text2, line = 1.4f), lines = 2)
            }
        }
    }
}
