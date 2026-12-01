package com.oneuibook.prism

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * Foldable directive 2026-12-01 (4, 5, 13): the device's posture, read without a library. The hinge angle comes from the
 * platform's hinge sensor ([Sensor.TYPE_HINGE_ANGLE], Android 11+, present on Galaxy Z Folds); the fold line is taken
 * as the middle of the inner screen, and only while the window fills that screen (a split-screen window or the cover
 * screen has no fold through it). AndroidX WindowManager would give the fold's exact bounds; the user chose to keep the
 * app free of libraries (2026-12-01), so a device whose fold is not in the middle is treated as flat.
 *
 * - BOOK: half opened (30° to 150°) with the fold running top to bottom (the inner screen upright).
 * - TABLETOP: half opened with the fold running across (the inner screen on its side).
 * - FLAT: anything else, laid out by window size alone ([ScreenClass]).
 */
object Posture {
    const val FLAT = 0
    const val BOOK = 1
    const val TABLETOP = 2

    /** Hinge angles counted as half opened. */
    const val HALF_MIN = 30f
    const val HALF_MAX = 150f

    /** The inner screen's shorter side is at least this wide (the cover screen is a phone-sized one). */
    const val INNER_MIN_DP = 600f

    /** Last hinge angle in degrees (-1: no sensor, or nothing read yet). Tests set it through [setAngleForTest]. */
    @Volatile var angle = -1f
        private set

    /** Called on the main thread when the angle crosses into or out of half opened. */
    private val listeners = ArrayList<Runnable>()
    private var sensors: SensorManager? = null
    private var halfWas = false

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            if (e.values.isEmpty()) return
            update(e.values[0])
        }

        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private fun update(a: Float) {
        angle = a
        val half = halfOpen()
        if (half == halfWas) return
        halfWas = half
        for (r in ArrayList(listeners)) r.run()
    }

    @JvmStatic
    fun halfOpen(): Boolean = angle in HALF_MIN..HALF_MAX

    /** Starts reading the hinge (while the activity is in front); a device without the sensor stays FLAT. */
    @JvmStatic
    fun start(a: Activity) {
        if (sensors != null) return
        val sm = a.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val s = sm.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE) ?: return
        sensors = sm
        sm.registerListener(sensorListener, s, SensorManager.SENSOR_DELAY_UI)
    }

    @JvmStatic
    fun stop() {
        sensors?.unregisterListener(sensorListener)
        sensors = null
    }

    @JvmStatic
    fun listen(r: Runnable) { if (r !in listeners) listeners.add(r) }

    @JvmStatic
    fun unlisten(r: Runnable) { listeners.remove(r) }

    /**
     * The posture for a window [wPx] x [hPx] that fills the display ([fillsDisplay]): BOOK or TABLETOP only on an inner
     * foldable screen, half opened.
     */
    @JvmStatic
    fun of(wPx: Int, hPx: Int, fillsDisplay: Boolean): Int {
        if (!fillsDisplay || !halfOpen()) return FLAT
        if (Math.min(wPx, hPx) / Ui.density < INNER_MIN_DP) return FLAT
        return if (hPx >= wPx) BOOK else TABLETOP
    }

    /** Tests: as if the hinge sensor had read [a] degrees (negative: no sensor). */
    @JvmStatic
    fun setAngleForTest(a: Float) {
        if (a < 0f) { angle = -1f; halfWas = false; for (r in ArrayList(listeners)) r.run(); return }
        update(a)
    }
}
