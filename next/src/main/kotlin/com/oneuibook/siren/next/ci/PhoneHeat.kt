package com.oneuibook.siren.next.ci

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import java.util.Locale

/**
 * docs/STUTTER_ROUND4_PLAN.md V0-1: how warm the phone was during a frame record ([FrameStats]), and whether it saved power.
 * The same build on the same 폴드 울트라 lost 9.3 % of the frames of the lyrics opening cool and 64.9 % hot, and nothing in the
 * record said which of the two it was. Only what Android tells every app is read; no permission.
 */
internal object PhoneHeat {
    private var app: Context? = null
    private val power get() = app?.getSystemService(PowerManager::class.java)
    /** The thermal status, each time it was another: ms since the record began, and which (PowerManager.THERMAL_STATUS_*). */
    private val seen = ArrayList<Pair<Long, Int>>()
    private var since = 0L
    private var batteryAtFirst: Float? = null
    private var savedAtFirst = false

    /** From the first window on; again does nothing. */
    fun start(c: Context) {
        if (app != null) return
        app = c.applicationContext
        reset()
        runCatching { power?.addThermalStatusListener(c.mainExecutor) { told(it) } }
    }

    /** A new record begins. */
    @Synchronized fun reset() {
        since = SystemClock.elapsedRealtime()
        seen.clear(); seen += 0L to (runCatching { power?.currentThermalStatus }.getOrNull() ?: 0)
        batteryAtFirst = battery(); savedAtFirst = power?.isPowerSaveMode == true
    }

    @Synchronized internal fun told(status: Int) {
        if (seen.lastOrNull()?.second != status && seen.size < MOST) seen += (SystemClock.elapsedRealtime() - since) to status
    }

    /** °C. */
    private fun battery(): Float? = runCatching {
        app?.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)?.takeIf { it > 0 }?.let { it / 10f }
    }.getOrNull()

    /** The record's first line where the phone was more than lightly warm: such a one says nothing beside another. */
    @Synchronized fun warning(): String {
        val most = seen.maxOfOrNull { it.second } ?: 0
        return if (most <= PowerManager.THERMAL_STATUS_LIGHT) "" else "뜨거움: 다른 기록과 견주지 말 것 (HOT, thermal ${name(most)}: not to be compared with other records)\n"
    }

    /** "phone: thermal none, light after 34 s; battery 36.1 → 37.4 °C; power saving off; app started 812 s ago". */
    @Synchronized fun line(): String {
        if (app == null) return "phone: not watched\n"
        val now = SystemClock.elapsedRealtime()
        val heat = seen.withIndex().joinToString { (i, s) -> name(s.second) + if (i == 0) "" else " after ${s.first / 1000} s" }
        val b = battery()
        val warm = listOfNotNull(batteryAtFirst, b).joinToString(" → ") { String.format(Locale.US, "%.1f", it) }.ifEmpty { "?" }
        val saves = power?.isPowerSaveMode == true
        val saving = if (saves == savedAtFirst) (if (saves) "on" else "off") else if (saves) "off, then on" else "on, then off"
        return "phone: thermal $heat; battery $warm °C; power saving $saving; app started ${(now - android.os.Process.getStartElapsedRealtime()) / 1000} s ago\n"
    }

    private fun name(s: Int) = when (s) {
        PowerManager.THERMAL_STATUS_NONE -> "none"; PowerManager.THERMAL_STATUS_LIGHT -> "light"; PowerManager.THERMAL_STATUS_MODERATE -> "moderate"
        PowerManager.THERMAL_STATUS_SEVERE -> "severe"; PowerManager.THERMAL_STATUS_CRITICAL -> "critical"; else -> "$s"
    }

    internal fun clearForTest() { app = null; seen.clear() }
    private const val MOST = 20
}
