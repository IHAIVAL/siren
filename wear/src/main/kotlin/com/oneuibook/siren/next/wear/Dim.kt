package com.oneuibook.siren.next.wear

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.display.DisplayManager
import android.text.format.DateFormat
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import java.util.Date

/**
 * Whether the watch has dimmed its screen (the wrist is down, "always on" is set): from Wear OS 6 on Siren stays on it, for
 * as long as the watch leaves it there. Read from the display itself, so no library is needed for it.
 */
@Composable
fun rememberDim(): Boolean {
    val c = LocalContext.current
    var dim by remember { mutableStateOf(false) }
    DisposableEffect(c) {
        val dm = c.getSystemService(DisplayManager::class.java)
        fun read() { dim = dims(dm.getDisplay(Display.DEFAULT_DISPLAY)?.state ?: Display.STATE_ON) }
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) {}
            override fun onDisplayRemoved(id: Int) {}
            override fun onDisplayChanged(id: Int) = read()
        }
        dm.registerDisplayListener(l, null)
        read()
        onDispose { dm.unregisterDisplayListener(l) }
    }
    return dim
}

internal fun dims(state: Int) = state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND

/** The dimmed screen: black but for the time and the song's name, at its usual place. Nothing moves; the time once a minute. */
@Composable
fun DimScreen(m: WatchModel, d: Dp) {
    val c = LocalContext.current
    var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
    DisposableEffect(c) {
        val tick = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { at = System.currentTimeMillis() } }
        c.registerReceiver(tick, IntentFilter(Intent.ACTION_TIME_TICK))
        onDispose { c.unregisterReceiver(tick) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Line(DateFormat.getTimeFormat(c).format(Date(at)), d, 0.42f, 0.8f, 0.15f, FontWeight.Light, Color.White.copy(alpha = 0.8f), still = true)
        if (m.link == WatchModel.Link.OK && m.now.hasSong) Words(d, m.now.title, m.now.artist, Color.White.copy(alpha = 0.7f), still = true)
    }
}
