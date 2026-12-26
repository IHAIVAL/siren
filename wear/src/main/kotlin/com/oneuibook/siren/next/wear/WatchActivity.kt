package com.oneuibook.siren.next.wear

import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

class WatchActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val model by lazy {
        WatchModel(PlayServicesPhone(applicationContext), scope, SystemClock::elapsedRealtime) { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent { WatchScreen(model, leave = ::finish) }
        // (asked once, the first time Siren is opened: without it there is no entry in the Now Bar, all else works)
        val p = getPreferences(MODE_PRIVATE)
        if (!NowBar.allowed(this) && !p.getBoolean(ASKED, false)) { p.edit().putBoolean(ASKED, true).apply(); requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1) }
    }

    override fun onStart() { super.onStart(); onScreen = true; model.show(resources.displayMetrics.widthPixels); SelfUpdate.shown(applicationContext) }

    override fun onStop() { onScreen = false; model.hide(); super.onStop(); SelfUpdate.left(applicationContext) }

    override fun onDestroy() { super.onDestroy(); scope.cancel() }

    companion object {
        private const val ASKED = "asked_notifications"
        /** The app holds the line to the phone: the tile must not end it. */
        @Volatile var onScreen = false
            private set
    }
}
