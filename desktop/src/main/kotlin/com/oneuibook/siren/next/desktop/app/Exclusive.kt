package com.oneuibook.siren.next.desktop.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcSettings
import com.oneuibook.siren.next.desktop.SongOut
import com.oneuibook.siren.next.desktop.SoundWay
import com.oneuibook.siren.next.state.Quality
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 독점 출력 (docs/PC_FEATURES_PLAN.md A1): its switch, kept on this PC alone as the output is, and the way the songs' sound goes
 * now, for the window. [heard]: the player is to set the levels of what plays anew.
 */
class Exclusive(private val settings: PcSettings, private val out: SongOut, scope: CoroutineScope, private val heard: () -> Unit) {
    var way by mutableStateOf(out.way.value)
        private set

    val on: Boolean get() = settings[KEY] == "true"

    init {
        out.exclusive(on)
        scope.launch { out.way.collect { way = it } }
    }

    fun turn(to: Boolean) {
        settings[KEY] = if (to) "true" else null
        out.exclusive(to)
        heard()
    }

    private companion object { const val KEY = "exclusive" }
}

/** What the quality line says of [way] after [song]'s own figures; null: nothing, for Windows mixes it as ever. */
internal fun Context.wordsOf(way: SoundWay, song: Quality): String? = when {
    !way.alone -> null
    way.exact(song) -> getString(R.string.pc_excl_exact)
    way.fitted(song) -> getString(R.string.pc_excl_at, khz(way.rate))
    else -> getString(R.string.pc_excl_open)
}

internal fun khz(hz: Int): String = Quality.khzText(hz / 1000f)

/** The song has another rate than what the output is opened at, for the core or [SoundWay.mixRate] of Windows to change. */
internal fun SoundWay.fitted(song: Quality?): Boolean = song != null && song.khz > 0f && (song.khz * 1000).roundToInt() != rate

/** Why the output is shared all the same. */
internal fun wordsOf(why: SoundWay.Why): Int = when (why) {
    SoundWay.Why.IN_USE -> R.string.pc_excl_in_use
    SoundWay.Why.NOT_ALLOWED -> R.string.pc_excl_not_allowed
    SoundWay.Why.NO_FORMAT -> R.string.pc_excl_no_format
    SoundWay.Why.FAILED -> R.string.pc_excl_failed
}
