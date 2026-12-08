package com.oneuibook.siren.next.browse

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.oneuibook.siren.next.R

/**
 * Spotify's own listening stats (2.0.0 b68 item 10, user 12-08 "스포티파이 공식 청취통계 못가져오나 함 보고"). The stats
 * screen is in Spotify's mobile app only, with no API and no known link straight to it (T1): the app is opened and the
 * way there is said; without the app, Spotify's help page about it. Spotify's data files (T2) are asked for on its
 * privacy page, by the user, and read by [SpotifyHistory].
 */
object SpotifyStats {
    const val PACKAGE = "com.spotify.music"
    const val HELP = "https://support.spotify.com/article/listening-stats/"
    /** Where the data files are asked for (T2: the request is the user's, by hand). */
    const val PRIVACY = "https://www.spotify.com/account/privacy/"

    /** "2019.03 – 2026.12" (the months the history spans). */
    fun span(from: Long, until: Long): String {
        val f = java.text.SimpleDateFormat("yyyy.MM", java.util.Locale.US)
        return f.format(java.util.Date(from)) + " – " + f.format(java.util.Date(until))
    }

    fun openPrivacy(c: Context) {
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun open(c: Context) {
        val app = runCatching { c.packageManager.getLaunchIntentForPackage(PACKAGE) }.getOrNull()
        if (app != null && runCatching { c.startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
            Toast.makeText(c, R.string.stats_opened, Toast.LENGTH_LONG).show()
            return
        }
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(HELP)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
