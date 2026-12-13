package com.oneuibook.prism

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon

/**
 * The app icon's long-press shortcuts (F1, user 2026-12-01): Search, Liked songs, Shuffle music on this device.
 * Dynamic ones, so they carry this build's own package (debug and release differ) and only show what can work
 * (Liked songs needs Spotify, the device's music needs the permission). MainActivity handles [ACTION].
 */
object AppShortcuts {
    const val ACTION = "io.github.ihaival.siren.SHORTCUT"
    const val EXTRA = "shortcut"
    const val SEARCH = "search"
    const val LIKED = "liked"
    const val LOCAL_SHUFFLE = "local_shuffle"

    @JvmStatic
    fun publish(c: Context) {
        val sm = c.getSystemService(ShortcutManager::class.java) ?: return
        val l = ArrayList<ShortcutInfo>()
        l.add(info(c, SEARCH, R.string.shortcut_search, Icons.SEARCH))
        if (Spotify.loggedIn()) l.add(info(c, LIKED, R.string.lib_liked, Icons.HEART_FILL))
        if (LocalMusic.hasPermission(c)) l.add(info(c, LOCAL_SHUFFLE, R.string.shortcut_local_shuffle, Icons.SHUFFLE))
        try { sm.dynamicShortcuts = l } catch (_: Exception) {}
    }

    private fun info(c: Context, id: String, label: Int, icon: Int): ShortcutInfo =
        ShortcutInfo.Builder(c, id)
            .setShortLabel(c.getString(label))
            .setIcon(glyph(icon))
            .setIntent(Intent(c, MainActivity::class.java).setAction(ACTION).putExtra(EXTRA, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            .build()

    /** The app's own icon glyph on the accent colour, as an adaptive icon (108 px, the glyph in the middle 72). */
    private fun glyph(id: Int): Icon {
        val b = Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawColor(Ui.ACCENT)
        Icons.draw(cv, id, 54f, 54f, 40f, 0xFFFFFFFF.toInt())
        return Icon.createWithAdaptiveBitmap(b)
    }
}
