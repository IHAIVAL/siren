package com.oneuibook.siren.next.spotify.soloist

import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import java.time.LocalDate

/** This phone's lossless player of Spotify, as its screens need it: what they read, and the two things that are more than the player's own. */
interface LosslessPlayer {
    val soloist: SpotifySoloist
    /** The user's switch: kept for the next start, and the web player steps back or takes over. */
    fun use(on: Boolean)
    /** Spotify evens out how loud its songs are, or not: kept for the next start, and a player that runs begins anew with it. */
    fun even(on: Boolean)
    /** Takes away all it keeps on this phone, and puts the switch off. */
    fun erase()
}

/**
 * "Spotify 무손실" as the phone's screens see it (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.5): the row in 설정 > 소리, its setup sheet, its
 * notices. [player] is put here by the one who runs it; until then the row says that this build has none. On the window's thread.
 */
class SpotifyLossless(
    private val prefs: SharedPreferences,
    /** Every build has it, the official one since 26.1229.5 (user 12-29 14:16 KST "무손실 왜빼"); false: there is no row at all. */
    val offered: Boolean = true,
    private val sdk: Int = Build.VERSION.SDK_INT,
) {
    var player by mutableStateOf<LosslessPlayer?>(null)
    /** The setup sheet is up, over whatever the app shows. */
    var setup by mutableStateOf(false)
    val hint = LosslessHint(prefs)

    /** Why it is not to be had on this phone or in this build, in words; null: it is. */
    val missing: Int? get() = when {
        sdk < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> R.string.sol_needs_14
        player == null -> R.string.sol_not_in_build
        else -> null
    }

    /** What to tell of the program's 90 days: few are left, or none. Once a day; null: nothing, or it was told today. */
    fun tellAge(today: LocalDate = LocalDate.now()): SoloistView.Line? {
        val s = player?.soloist?.takeIf { it.on } ?: return null
        val said = if (s.trouble?.kind == SoloistTrouble.Kind.OLD) SoloistView.Line(R.string.sol_say_old)
            else SoloistView(s).soon?.let { SoloistView.Line(R.string.sol_say_soon, listOf(it.toInt())) } ?: return null
        if (prefs.getString(TOLD, "") == "$today") return null
        prefs.edit().putString(TOLD, "$today").apply()
        return said
    }

    companion object {
        /** This phone's own state, no choice of the user's: neither goes into a backup. */
        const val TOLD = "lossless_age_told"
        const val CAME = "lossless_came"
    }
}

/**
 * Whether the way to lossless in Spotify's app is to be shown again (docs/SOLOIST_SCREENS.md 4): two different songs in a row came in
 * less, and none ever came lossless to this phone.
 */
class LosslessHint(private val prefs: SharedPreferences) {
    var due by mutableStateOf(false); private set
    private var poor: String? = null

    /** [song] plays from the lossless player; [lossless] null: how it comes is not known yet. */
    fun heard(song: String?, lossless: Boolean?) {
        if (song == null || lossless == null) return
        val came = prefs.getBoolean(SpotifyLossless.CAME, false)
        if (lossless) {
            poor = null
            due = false
            if (!came) prefs.edit().putBoolean(SpotifyLossless.CAME, true).apply()
            return
        }
        if (poor != null && poor != song && !came) due = true
        poor = song
    }
}
