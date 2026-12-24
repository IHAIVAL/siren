package com.oneuibook.siren.next.ui

import android.os.Looper
import androidx.compose.ui.platform.AndroidUiDispatcher
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration

/**
 * Compose screens that read the time every frame (lyrics, wave bar) never go idle when Robolectric hands out vsyncs at
 * once: frames are given only as the test clock moves (16 ms each), and [run] moves it.
 */
object Frames {
    @Volatile private var read = false

    /**
     * A picture read on the test's own thread, once a JVM, before any worker thread reads one. A behaviour test's JVM
     * aborted in CI runs 164 and 168 ("Class not found: java/nio/LongBuffer") with no test failed: the native graphics
     * look their java.nio classes up once, at their first use, and that seems to have fallen to a worker thread as the
     * JVM went down. Not reproduced here, so this is a precaution.
     */
    fun firstPicture() {
        if (read) return
        read = true
        val b = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        val png = java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size)
        val f = java.io.File.createTempFile("first", ".png").apply { writeBytes(png) }
        android.graphics.BitmapFactory.decodeFile(f.path)
        java.io.FileInputStream(f).use { android.graphics.BitmapFactory.decodeStream(it) }
        f.delete()
    }

    fun pace() {
        firstPicture()
        ShadowChoreographer.setPaused(true)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
    }

    /**
     * The main thread's Compose dispatchers outlive each test: one left by an earlier test with a run or a frame asked
     * for and never given (Robolectric clears the queues between tests) waits for it for good, and then no state change
     * reaches the screen, the snapshot's notices being carried on it too. Before each test of a class with several.
     */
    fun fresh() {
        val c = AndroidUiDispatcher::class.java
        fun f(n: String) = c.getDeclaredField(n).apply { isAccessible = true }
        for (d in listOf(AndroidUiDispatcher.Main, AndroidUiDispatcher.CurrentThread)
            .map { it[kotlin.coroutines.ContinuationInterceptor] as AndroidUiDispatcher }.distinct()) {
            synchronized(f("lock").get(d)!!) {
                f("scheduledTrampolineDispatch").setBoolean(d, false)
                f("scheduledFrameDispatch").setBoolean(d, false)
            }
            // (what was waiting runs now; frames asked for are asked again by their own loops)
            c.getDeclaredMethod("performTrampolineDispatch").apply { isAccessible = true }.invoke(d)
            synchronized(f("lock").get(d)!!) { (f("toRunOnFrame").get(d) as MutableList<*>).clear() }
        }
    }

    /** The screens standing now: this test's own, and those earlier tests left without taking them down. */
    fun standing(): Int = androidx.compose.runtime.Recomposer.runningRecomposers.value.size

    /**
     * Screens left standing by earlier tests go now. What is one for the whole app is one for them too: they write the status
     * bar's icons ([StatusInk]) and take what a widget asked for ([com.oneuibook.siren.next.widget.WidgetOpen]) before this
     * test's own screen has seen it.
     */
    fun alone() {
        for (r in androidx.compose.runtime.Recomposer.runningRecomposers.value) {
            val its = r.javaClass.declaredFields.first { it.type == androidx.compose.runtime.Recomposer::class.java }.apply { isAccessible = true }
            (its.get(r) as androidx.compose.runtime.Recomposer).cancel()
        }
        run(64)
    }

    /**
     * The window of [v] is the one in front, as on a phone: Robolectric does not tell the window's listeners, and without
     * it a text field that has the focus starts no session with a keyboard (no input connection to type through).
     */
    fun front(v: android.view.View) {
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Any?>(v.viewTreeObserver, "dispatchOnWindowFocusChange",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true))
    }

    fun run(ms: Long = 400) {
        // state written outside a composition (a test's snapTo) reaches the recomposer only once applied
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        val looper = shadowOf(Looper.getMainLooper())
        looper.idle()
        repeat((ms / 16).toInt()) { looper.idleFor(Duration.ofMillis(16)) }
    }

    /**
     * Lets work on other threads finish and its results reach the screen: the lyrics library (Accompanist lyrics-ui)
     * lays its lines out off the main thread, so a page shot straight after it is composed is still empty.
     */
    fun work(rounds: Int = 12) = repeat(rounds) { Thread.sleep(30); run(64) }
}
