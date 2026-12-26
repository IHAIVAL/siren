package com.oneuibook.siren.next.desktop.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcPlace
import com.oneuibook.siren.next.desktop.PcUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Siren's own files on this PC: whether all are there and it lies where it belongs, and whether something newer is out. */
class OwnFiles(private val app: PcApp) {
    /** Whether something newer is out, once a day and without a word when that cannot be told; only for the Siren that lies at its place. */
    fun lookForUpdate(now: Long = System.currentTimeMillis()) {
        if (!app.home.installed || !app.prefs.getBoolean(PcUpdate.AUTO, true) || now - app.prefs.getLong("pc_update_last", 0) in 0 until 24 * 3_600_000L) return
        app.prefs.edit().putLong("pc_update_last", now).apply()
        app.update.look(quiet = true)
    }

    /** Which of Siren's own files are not there ([PcPlace.missing]); empty: all are, or it runs from a build. */
    var missing by mutableStateOf(emptyList<String>()); private set

    /** Looks for them, and says once which one is missing: Siren opens without it, and something in it does not work. */
    suspend fun lookForMissing() {
        val lost = withContext(Dispatchers.IO) { app.home.here?.let(PcPlace::missing).orEmpty() }
        if (lost.isNotEmpty() && lost != missing) app.say(missingLine(lost))
        missing = lost
    }

    /** Why the last move to its place did not happen, for as long as this Siren runs; null: there was none, or it did. */
    var notPlaced by mutableStateOf<String?>(null); private set
    /** The file that was missing in the one it was started in place of. */
    internal var lostThere: String? = null; private set

    /** Started in place of one that could not take over; [lost]: the file that was missing there. (Kept for the settings: words over the window are gone after a moment.) */
    fun fellBack(lost: String?) {
        lostThere = lost?.substringAfterLast('/')
        val why = if (lost != null) app.getString(R.string.pc_place_missing, lostThere!!) else app.getString(R.string.pc_fell_back)
        notPlaced = why
        if (missing.isEmpty()) app.say(why)
    }

    fun missingLine(lost: List<String>): String =
        lost.first().substringAfterLast('/').let { if (lost.size == 1) app.getString(R.string.pc_missing, it) else app.getString(R.string.pc_missing_more, it, lost.size - 1) }
}
