package com.oneuibook.siren.next.ci

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.watch.SirenWatch
import com.oneuibook.siren.next.watch.install.CoreAdb
import com.oneuibook.siren.next.watch.install.PhoneKey
import com.oneuibook.siren.next.watch.install.Place
import com.oneuibook.siren.next.watch.install.WatchApk
import com.oneuibook.siren.next.watch.install.WatchFinder
import com.oneuibook.siren.next.watch.install.WatchInstall
import com.oneuibook.siren.next.watch.install.WatchInstall.Stage
import com.oneuibook.siren.next.watch.install.WatchPlaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Siren's watch app put on an emulated watch by the app itself (.github/watch-check): the phone's real key, the APK really inside,
 * the core, and Android's real wireless debugging at the other end. The emulators do not hear each other's names, so the
 * addresses are given; [names] listens for this phone's own. Lines: `watch …`, the last one `watch done …`.
 */
internal object CiWatch {
    private const val HOST = "10.0.2.2"
    private fun say(s: String) = Log.i("SirenCI", "watch $s")

    /** Every name's place is the one given: the check does not know the watch's. */
    private class Given(pair: String?, connect: String?) : WatchPlaces {
        private val p = pair?.let { Place.of("$HOST:$it") }
        private val c = connect?.let { Place.of("$HOST:$it")!! }
        override val pairing = MutableStateFlow(p)
        override val ready = MutableStateFlow<Map<String, Place>>(object : HashMap<String, Place>() { override fun get(key: String): Place? = c })
        override fun start() {}
        override fun stop() {}
    }

    fun start(app: SirenApp, i: Intent) {
        if (!Ci.on) return
        val main = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val p = app.getSharedPreferences("watch", Context.MODE_PRIVATE)
        val code = i.getStringExtra("code").orEmpty()
        val w = WatchInstall(Given(i.getStringExtra("pair"), i.getStringExtra("connect")), CoreAdb(PhoneKey), { WatchApk.inside(app) }, { WatchApk.take(app) }, { null },
            SirenWatch.said, main, Dispatchers.IO.limitedParallelism(1), SystemClock::elapsedRealtime, { p.getString("adb_name", null) }, { p.edit().putString("adb_name", it).apply() })
        val began = SystemClock.elapsedRealtime()
        main.launch {
            var asked = 0
            w.stage.collect { s ->
                say("$s at ${SystemClock.elapsedRealtime() - began} ms")
                val end = when (s) {
                    is Stage.Code -> if (asked++ == 0 && code.isNotEmpty()) { main.launch { delay(500); w.code(code) }; false } else true
                    is Stage.Looking -> s.note != null
                    is Stage.Sent, is Stage.Failed -> true
                    else -> false
                }
                if (end) { say("done $s leftOn=${w.leftOn.value} knows=${w.friend()} last=${w.last}"); w.stop() }
            }
        }
        main.launch { w.start(i.getStringExtra("anew") == "1") }
    }

    /** What this phone's own wireless debugging announces is found, told apart by its kind, and passed over by the app. */
    fun names(app: SirenApp) {
        if (!Ci.on) return
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch {
            val all = WatchFinder(app, app.main) { emptySet() }
            all.start(); delay(15_000)
            say("INFO everyone's: pairing=${all.pairing.value != null} ready=${all.ready.value.size} ports=${all.pairing.value?.port} ${all.ready.value.values.map { it.port }}"); all.stop()
            val others = WatchFinder(app, app.main)
            others.start(); delay(15_000)
            say("done pairing=${others.pairing.value != null} ready=${others.ready.value.size}"); others.stop()
        }
    }
}
