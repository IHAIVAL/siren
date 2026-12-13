package com.oneuibook.prism

import android.content.Intent
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile (F1, user 2026-12-01): play / pause with the song's title under it. Works while Siren knows a
 * song (the app or its playback service is running); otherwise a tap opens the app.
 */
class PlayTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (Player.track == null) {
            val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = android.app.PendingIntent.getActivity(this, 30, i, android.app.PendingIntent.FLAG_IMMUTABLE)
            try { if (android.os.Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(pi) else @Suppress("DEPRECATION") startActivityAndCollapse(i) } catch (_: Exception) {}
            return
        }
        Player.toggle()
        Spotify.MAIN.postDelayed({ refresh() }, 300)
    }

    private fun refresh() {
        val t = qsTile ?: return
        val song = Player.track
        t.state = if (song == null) Tile.STATE_INACTIVE else if (Player.playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(R.string.app_name)
        t.subtitle = song?.name ?: getString(R.string.widget_empty)
        t.icon = Icon.createWithResource(this, if (Player.playing) R.drawable.ic_stat_pause else R.drawable.ic_stat_play)
        t.contentDescription = getString(if (Player.playing) R.string.widget_pause else R.string.widget_play)
        t.updateTile()
    }
}
