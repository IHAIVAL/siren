package com.oneuibook.siren.next.spotify.soloist

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Job
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import java.util.Locale

/** The four things the user does once, in their order; [LOSSLESS]: all but the last are done. */
enum class SetUp { FILE, KEY, CONNECT, LOSSLESS }

/** What the settings and the first setup say of Soloist, whatever they look like (docs/SOLOIST_SCREENS.md); read anew at each drawing. */
class SoloistView(private val s: SpotifySoloist) {
    /** A text of the strings' files, and what goes into it (a [Line] too). */
    data class Line(val id: Int, val with: List<Any> = emptyList())

    private fun line(id: Int, vararg with: Any) = Line(id, with.toList())

    /** What the user looks for in Spotify's app. */
    val name: String get() = s.connectName

    /** Where the first setup stands; it goes on from there by itself. */
    val setUp: SetUp get() = when {
        s.job == Job.PAIR -> SetUp.CONNECT
        !s.hasFile -> SetUp.FILE
        !s.hasKey -> SetUp.KEY
        s.on && (s.ready || s.resting && s.step == Step.READY) -> SetUp.LOSSLESS
        else -> SetUp.CONNECT
    }

    /** What the one button beside [status] does. */
    enum class Way { SET_UP, FETCH, RETRY, PAIR }

    /** The one line under the switch. */
    val status: Line get() = when (s.step) {
        Step.OFF -> line(R.string.sol_off)
        Step.SIGNED_OUT -> line(R.string.sol_need_siren)
        Step.NO_FILE, Step.NO_KEY, Step.PAIRING -> line(R.string.sol_left)
        Step.STARTING -> line(R.string.sol_starting)
        Step.AGAIN -> line(R.string.sol_again)
        Step.NOT_LISTED -> line(R.string.sol_other_account)
        Step.READY -> arrives?.let { line(if (lossy) R.string.sol_now_lossy else R.string.sol_now, if (lossy) it else figures) } ?: line(R.string.sol_on)
        Step.FAILED -> if (expired) line(R.string.sol_old_line) else s.trouble?.let(::why) ?: line(R.string.sol_silent)
    }

    /** null: there is nothing for the user to do. */
    val way: Way? get() = when (s.step) {
        Step.SIGNED_OUT, Step.NO_FILE, Step.NO_KEY, Step.PAIRING -> Way.SET_UP
        Step.NOT_LISTED -> Way.PAIR
        Step.FAILED -> if (expired) Way.FETCH else Way.RETRY
        else -> null
    }

    /** Its 90 days are over. */
    private val expired: Boolean get() = s.trouble?.kind == SoloistTrouble.Kind.OLD

    /** The days it has left once they are few; null: enough, or not known. */
    val soon: Long? get() = s.daysLeft?.takeIf { s.on && !expired && it < SOON_DAYS }?.coerceAtLeast(0)

    /** The figures of what plays, "FLAC 24bit/44.1kHz"; null: nothing plays, or it is not said yet. */
    val arrives: String? get() = s.quality?.steps()?.first()

    /** [arrives] without the format's name, which "lossless" has said already. */
    val figures: String get() = arrives.orEmpty().substringAfter(' ')

    /** What plays is not lossless: the way to it is to be seen again. */
    val lossy: Boolean get() = s.quality?.lossless == false

    /** Why the last start or connection did not work, for the third step; null: nothing is wrong. */
    val stuck: Line? get() = s.refused?.takeIf { it.first == Job.PAIR }?.let { why(it.second) } ?: if (s.job != null) null else when (s.step) {
        Step.SIGNED_OUT -> line(R.string.sol_need_siren)
        Step.NOT_LISTED -> line(R.string.sol_other_account)
        Step.AGAIN, Step.FAILED -> s.trouble?.let(::why) ?: line(R.string.sol_silent)
        else -> null
    }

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

    /** What is wrong with the key that came last, or that it is being handed over. */
    val key: Line? get() = when {
        s.job == Job.KEY -> line(R.string.sol_busy)
        s.refused?.first == Job.KEY -> why(s.refused!!.second)
        else -> null
    }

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

    /** An exit code; a large one is Windows' own, as Windows shows it. */
    private fun code(n: Int) = if (n in 0..255) "$n" else "0x%08X".format(Locale.ROOT, n)

    companion object {
        const val SOON_DAYS = 14

        /** Spotify's own pages: the user makes the key there, and can get the file there themselves instead of by [SpotifySoloist.fetch]. */
        const val KEY_PAGE = "https://developer.spotify.com/dashboard/soloist"
        const val FILE_PAGE = "https://developer.spotify.com/personal/documentation/soloist/reference/downloads-and-updates"
        /** What others made that is in the program. */
        const val NOTICES_PAGE = "https://developer.spotify.com/personal/documentation/third-party-licenses#soloist"
    }
}
