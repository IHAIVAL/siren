package com.oneuibook.siren.next.rest

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobScheduler
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.ci.Ci
import com.oneuibook.siren.next.playback.EventLogs

/**
 * The test app's sleep mode (user 12-22 "테스트 앱에 휴면모드 넣어 안쓸때는 아예 동작 안하게"): "Siren (테스트)" is installed beside
 * the release app, and while nobody uses it, it does nothing at all. The release app has none of this
 * ([BuildConfig.TEST_APP] false: always awake, nothing here runs).
 *
 * This is the one gate. In use = on screen, playing something it was asked to play, or in the middle of something the
 * user started ([Host.inUse], [Host.held]). Not in use for [GRACE_MS] (closed from Recents: [CLOSED_MS]), it goes to sleep:
 *  - the app stops what others can see of it at once ([Host.rest]: media session, Siren 링크, the Connect device);
 *  - every scheduled job and the app's alarm are taken away ([jobs] gives none out while the mode is on);
 *  - every service and receiver of the app but the widgets is switched off, so no other app and no system event can
 *    start it (media browser, media keys; also those added later: they are read from the manifest, [closed]);
 *  - then its process ends ([exit]), and with it every thread, timer, socket, hidden web page and scan there is.
 *
 * It wakes only by the user: the app opened, or a button of its widget on the home screen ([wake]). A process started by
 * anything else (the widgets drawn after a restart of the phone, a shared picture read) starts asleep: what the app
 * starts by itself waits in [whenAwake], and it ends again after [START_MS].
 *
 * Everything on the main thread, but [awake] and [jobs].
 */
class Dormant(private val c: Context, private val main: Handler, private val host: Host) {
    interface Host {
        /** On screen, or playing for the user: an end of it is told by [look]. */
        fun inUse(): Boolean
        /** In the middle of something the user started, or that ends by itself: asked again each [GRACE_MS]. */
        fun held(): Boolean
        /** Everything others can see or that runs on is stopped. */
        fun rest()
        /** Awake again in the same process, after [rest]. */
        fun rise()
    }

    /** Whether the app may run anything of its own. Always true in the release app and with the mode off. */
    @Volatile var awake = !on(c)
        private set
    private val waiting = ArrayList<() -> Unit>()
    private var rested = false
    private var timing = false

    /** What the app starts by itself (reads, checks, loops, sign-in warm-ups): now, or once the user wakes the app. */
    fun whenAwake(f: () -> Unit) { if (awake) f() else waiting += f }

    /** The end of the application's start: a process nobody opened goes again. */
    fun started() { if (!awake) main.postDelayed(fall, START_MS) }

    /** The user is here ([why], for the log): everything that waited starts, in its order. */
    fun wake(why: String) {
        if (awake) return
        awake = true
        main.removeCallbacks(fall); main.removeCallbacks(end)
        EventLogs.connect.add("test app awake: $why")
        runCatching { closed(c, false) }
        val l = ArrayList(waiting)
        waiting.clear()
        l.forEach { it() }
        if (rested) { rested = false; host.rise() }
        look()
    }

    /** Something changed (on or off screen, the player's state): in use, or the time to sleep starts to run. */
    fun look(afterMs: Long = GRACE_MS) {
        if (!awake || !on(c)) { if (awake) stopTiming(); return }
        if (host.inUse()) { stopTiming(); return }
        if (timing && afterMs >= GRACE_MS) return
        time(afterMs)
    }

    /** The app was closed from Recents: nobody comes back to it in a moment. */
    fun closed() = look(CLOSED_MS)

    private fun time(ms: Long) {
        stopTiming()
        timing = true
        main.postDelayed(fall, ms)
        // (the timer stands still in a frozen app: the system's alarm looks too, whenever the phone is awake after it)
        if (ms >= GRACE_MS) runCatching { c.getSystemService(AlarmManager::class.java)?.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + ms, alarm(c)) }
    }

    private fun stopTiming() {
        if (!timing) return
        timing = false
        main.removeCallbacks(fall)
        runCatching { c.getSystemService(AlarmManager::class.java)?.cancel(alarm(c)) }
    }

    /** The alarm came. A process it had to start is asleep already ([started]). */
    internal fun alarmed() { if (awake && timing) { main.removeCallbacks(fall); fall.run() } }

    private val fall = Runnable {
        stopTiming()
        if (!on(c)) return@Runnable
        if (awake && host.inUse()) return@Runnable
        if (awake && host.held()) { time(GRACE_MS); return@Runnable }
        sleep()
    }

    private fun sleep() {
        awake = false
        rested = true
        runCatching { host.rest() }
        jobs(c)
        if (Build.VERSION.SDK_INT >= 34) runCatching { c.getSystemService(AlarmManager::class.java)?.cancelAll() }
        runCatching { closed(c, true) }
        // (the system answers the switched-off parts with a last round to the widgets: it comes while this process is there)
        main.postDelayed(end, LINGER_MS)
    }

    private val end = Runnable {
        if (awake) return@Runnable
        // (the self test's list of the app's exits names it)
        runCatching { c.getSystemService(ActivityManager::class.java)?.setProcessStateSummary(SUMMARY.toByteArray()) }
        exit()
    }

    /** Ends the process (tests: noted only). */
    internal var exit: () -> Unit = { android.os.Process.killProcess(android.os.Process.myPid()) }

    /** Settings > 디버그: the mode switched. */
    fun setOn(v: Boolean) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(PREF, v).apply()
        look()
    }

    companion object {
        /** Not used for this long: asleep. Long enough for a sign-in page or a photo picked in another app. */
        const val GRACE_MS = 3 * 60_000L
        const val CLOSED_MS = 5_000L
        /** A process nobody opened: long enough for the widgets to be drawn or a shared picture to be read. */
        const val START_MS = 10_000L
        const val LINGER_MS = 5_000L
        const val PREF = "test_sleep"
        private const val PREFS = "siren"
        const val SUMMARY = "asleep"

        /** (tests: the mode on, which is off under Robolectric) */
        @Volatile internal var forTests = false

        /** The test app with its sleep mode on (as it comes). */
        fun on(c: Context): Boolean = BuildConfig.TEST_APP && !Ci.on && (Build.FINGERPRINT != "robolectric" || forTests) &&
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(PREF, true)

        /**
         * The job scheduler, for everything the app plans for later: null with the sleep mode on, and what was planned
         * before is taken away (jobs here run when the app is not used, which is when the test app sleeps).
         */
        fun jobs(c: Context): JobScheduler? {
            val js = c.applicationContext.getSystemService(JobScheduler::class.java) ?: return null
            if (!on(c)) return js
            runCatching { js.cancelAll() }
            return null
        }

        private fun alarm(c: Context) = PendingIntent.getBroadcast(c, 0, Intent().setClassName(c.packageName, ALARM), PendingIntent.FLAG_IMMUTABLE)
        private const val ALARM = "com.oneuibook.siren.next.rest.DormantAlarm"

        /**
         * The parts of the app the sleep mode switches off: every service and receiver of its own. Not the widgets
         * (switched off, the launcher takes them off the home screen; they only draw, and wake the app at a press) and
         * not the mode's own alarm.
         */
        internal fun parts(c: Context): List<ComponentInfo> {
            val pi = c.packageManager.getPackageInfo(c.packageName,
                PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.MATCH_DISABLED_COMPONENTS)
            return (pi.services.orEmpty().toList<ComponentInfo>() + pi.receivers.orEmpty())
                .filter { it.name.startsWith("com.oneuibook.siren.next.") && !it.name.startsWith("com.oneuibook.siren.next.widget.") && it.name != ALARM }
        }

        /** [parts] switched off ([off]) or back to what the manifest says; untouched when already so. */
        internal fun closed(c: Context, off: Boolean) {
            val pm = c.packageManager
            val want = if (off) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            for (p in parts(c)) {
                val n = ComponentName(c.packageName, p.name)
                if (pm.getComponentEnabledSetting(n) != want) pm.setComponentEnabledSetting(n, want, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

/** The sleep mode's alarm (declared in the test app's manifest only, src/testapp). */
class DormantAlarm : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) { (c.applicationContext as? SirenApp)?.dormant?.alarmed() }
}
