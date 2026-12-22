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
    }

    override fun onStart() { super.onStart(); onScreen = true; model.show(resources.displayMetrics.widthPixels) }

    override fun onStop() { onScreen = false; model.hide(); super.onStop() }

    override fun onDestroy() { super.onDestroy(); scope.cancel() }

    companion object {
        /** The app holds the line to the phone: the tile must not end it. */
        @Volatile var onScreen = false
            private set
    }
}
