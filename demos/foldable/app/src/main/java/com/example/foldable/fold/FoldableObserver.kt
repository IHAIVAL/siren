package com.example.foldable.fold

import android.app.Activity
import android.content.pm.PackageManager
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import androidx.window.layout.WindowLayoutInfo
import androidx.window.layout.WindowMetricsCalculator
import kotlinx.coroutines.flow.Flow

/**
 * Reads fold information with AndroidX WindowManager.
 *
 * [observe] emits a new [WindowLayoutInfo] whenever the fold state, angle class, or the window's place on the
 * display changes. The window's own size is not taken from here: the player measures its root instead, which also
 * follows split screen and free-form resizing.
 */
class FoldableObserver(
    private val activity: Activity,
) {

    private val tracker = WindowInfoTracker.getOrCreate(activity)

    fun observe(): Flow<WindowLayoutInfo> {
        return tracker.windowLayoutInfo(activity)
    }

    /** True on foldables. No folding feature alone does not mean "plain phone": a cover screen reports none. */
    fun deviceHasHinge(): Boolean =
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE)

    /** Smaller side of the largest window the current display allows, in dp. */
    fun displaySmallestDp(): Float {
        val bounds = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(activity).bounds
        val density = activity.resources.displayMetrics.density
        return minOf(bounds.width(), bounds.height()) / density
    }

    companion object {
        fun foldingFeature(info: WindowLayoutInfo): FoldingFeature? =
            info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
    }
}
