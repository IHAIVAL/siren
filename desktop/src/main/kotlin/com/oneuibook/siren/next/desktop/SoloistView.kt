package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.SpotifySoloist.Job
import com.oneuibook.siren.next.desktop.SpotifySoloist.Step
import java.util.Locale

/** What 설정 > 소리 > Spotify 무손실 재생 says of Soloist, whatever the page looks like ([SoloistPage]); read anew at each drawing. */
class SoloistView(private val s: SpotifySoloist, private val inUse: Boolean) {
    /** A text of the strings' files, and what goes into it (a [Line] too). */
    data class Line(val id: Int, val with: List<Any> = emptyList())

    private fun line(id: Int, vararg with: Any) = Line(id, with.toList())

    /** The one line of how it stands. */
    val status: Line get() = if (s.job == Job.PAIR) line(R.string.sol_pair_wait, NAME) else when (s.step) {
        Step.OFF -> line(R.string.eq_state_off)
        Step.SIGNED_OUT -> line(R.string.sol_need_siren)
        Step.NO_FILE -> line(R.string.sol_need_file)
        Step.NO_KEY -> line(R.string.sol_need_key)
        Step.STARTING -> line(R.string.sol_starting)
        Step.PAIRING -> line(R.string.sol_need_pair, NAME)
        Step.NOT_LISTED -> line(R.string.sol_other_account)
        Step.READY -> line(if (inUse) R.string.sol_in_use else R.string.sol_ready)
        Step.AGAIN -> s.trouble?.let { line(R.string.sol_again, why(it)) } ?: line(R.string.sol_starting)
        Step.FAILED -> s.trouble?.let(::why) ?: line(R.string.sol_silent)
    }

    /** It waits for the user to say "once more". */
    val stuck: Boolean get() = s.job == null && (s.step == Step.FAILED || s.step == Step.NOT_LISTED)

    /** It runs: what arrives can be told, and the device is there to be set. */
    val connected: Boolean get() = s.ready

    /** The figures of what plays, "FLAC 24bit/44.1kHz"; null: nothing plays, or it is not said yet. */
    val arrives: String? get() = s.quality?.steps()?.first()

    /** What plays is not lossless: the way to it is to be seen again. */
    val lossy: Boolean get() = s.quality?.lossless == false

    /** What the button says that has Siren fetch the program: it stops what is on its way, too. */
    val fetch: Line get() = line(when {
        s.job == Job.FETCH -> R.string.sol_fetch_stop
        s.refused?.first == Job.FETCH -> R.string.retry
        s.hasFile -> R.string.sol_fetch_new
        else -> R.string.sol_fetch
    })

    /** The program: how far it is, what is wrong with the one that came last, or which one is here. */
    val file: Line? get() = when {
        s.job == Job.FETCH -> line(R.string.sol_fetching, "${(s.fetched * 100).toInt()}%")
        s.job == Job.FILE -> line(R.string.sol_busy)
        s.refused?.first == Job.FILE || s.refused?.first == Job.FETCH -> why(s.refused!!.second)
        s.hasNew -> line(R.string.sol_file_new)
        !s.hasFile -> null
        else -> s.version?.let { v -> line(R.string.sol_file_ok, v.number ?: "?", s.daysLeft?.coerceAtLeast(0) ?: "?") } ?: line(R.string.sol_file_there)
    }

    val key: Line? get() = when {
        s.job == Job.KEY -> line(R.string.sol_busy)
        s.refused?.first == Job.KEY -> why(s.refused!!.second)
        s.hasKey -> line(R.string.sol_key_ok)
        else -> null
    }

    /** The new connection with an account. */
    val pair: Line? get() = when {
        s.job == Job.PAIR -> line(R.string.sol_pair_wait, NAME)
        s.refused?.first == Job.PAIR -> why(s.refused!!.second)
        else -> null
    }
    val canPair: Boolean get() = s.hasFile && s.hasKey

    val erase: Line? get() = if (s.job == Job.ERASE) line(R.string.sol_busy) else null

    private fun why(t: SoloistTrouble): Line = when (t.kind) {
        SoloistTrouble.Kind.OTHER_SYSTEM -> line(R.string.sol_file_other)
        SoloistTrouble.Kind.NOT_SOLOIST -> line(R.string.sol_file_bad)
        SoloistTrouble.Kind.NOT_SPOTIFYS -> line(R.string.sol_file_unsigned)
        SoloistTrouble.Kind.OLD -> line(R.string.sol_old)
        SoloistTrouble.Kind.BLOCKED -> line(R.string.sol_blocked, "${t.number}")
        SoloistTrouble.Kind.GONE -> line(R.string.sol_file_gone)
        SoloistTrouble.Kind.ENDED -> line(R.string.sol_ended, code(t.number))
        SoloistTrouble.Kind.SILENT -> line(R.string.sol_silent)
        SoloistTrouble.Kind.CUT -> line(R.string.sol_cut)
        SoloistTrouble.Kind.KEY -> line(R.string.sol_key_failed)
        SoloistTrouble.Kind.NO_ANSWER -> if (t.number == 0) line(R.string.sol_fetch_net) else line(R.string.sol_fetch_code, "${t.number}")
        SoloistTrouble.Kind.MOVED -> line(R.string.sol_fetch_moved)
        SoloistTrouble.Kind.HALF -> line(R.string.sol_fetch_half)
        SoloistTrouble.Kind.NO_ROOM -> line(R.string.sol_fetch_room)
    }

    /** An exit code as Windows shows it. */
    private fun code(n: Int) = if (n in 0..255) "$n" else "0x%08X".format(Locale.ROOT, n)

    companion object {
        /** What the user looks for in Spotify's app. */
        val NAME: String get() = Pc.connectName
        /** Spotify's own pages: the user makes the key there, and can get the file there themselves instead of by [SpotifySoloist.fetch]. */
        const val KEY_PAGE = "https://developer.spotify.com/dashboard/soloist"
        const val FILE_PAGE = "https://developer.spotify.com/personal/documentation/soloist/reference/downloads-and-updates"
        /** What others made that is in the program. */
        const val NOTICES_PAGE = "https://developer.spotify.com/personal/documentation/third-party-licenses#soloist"
    }
}
