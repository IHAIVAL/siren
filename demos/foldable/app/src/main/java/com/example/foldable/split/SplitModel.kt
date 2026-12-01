package com.example.foldable.split

import android.content.Context
import android.content.res.XmlResourceParser
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.annotation.XmlRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.foldable.R
import org.xmlpull.v1.XmlPullParser

/** Where the now-playing panel is. */
enum class PanelState {
    /** Home page with the music bar at the bottom. */
    CLOSED,

    /** Home on the left, player panel on the right (unfolded / tablet). On a phone-width window this is the same as [FULL]. */
    SPLIT,

    /** Player over the whole window. */
    FULL,
}

/** How the panel arrives from the music bar. Chosen on the home page to compare them. */
enum class PanelEntry(@StringRes val label: Int) {
    /**
     * The music bar grows into the panel and the cover flies to its place, like [MORPH], but the title fades out of the bar
     * early and the text and controls fade in at their own places inside the growing panel instead of flying there.
     * The user's pick (2026-12-01: morph, "with part of the fade").
     */
    MORPH_FADE(R.string.entry_morph_fade),

    /** The music bar itself turns into the panel: cover, title and controls fly from the bar to their places. */
    MORPH(R.string.entry_morph),

    /** The panel rises out of the music bar (reveal from the bottom). */
    RISE(R.string.entry_rise),

    /** The panel fades in while growing slightly (no movement). */
    FADE(R.string.entry_fade),

    /** The panel slides in from the right edge. */
    SLIDE(R.string.entry_slide),
}

/** What the home page does while the panel opens. */
enum class HomeMotion(@StringRes val label: Int) {
    /** Home keeps its full-width layout under the panel and re-lays out once, after the panel has settled. */
    HOLD(R.string.home_hold),

    /** Home narrows together with the panel; its grid re-flows during the animation. */
    SQUEEZE(R.string.home_squeeze),
}

enum class Speed(val factor: Float, @StringRes val label: Int) {
    NORMAL(1f, R.string.speed_normal),
    SLOW(5f, R.string.speed_slow),
}

/** Panel state and the comparison settings. Kept in [ShellViewModel], so it survives folds and re-creation. */
class ShellController {
    var target by mutableStateOf(PanelState.CLOSED)
    var entry by mutableStateOf(PanelEntry.MORPH_FADE)
    var homeMotion by mutableStateOf(HomeMotion.SQUEEZE)
    var speed by mutableStateOf(Speed.NORMAL)

    /** Music bar tapped. A phone-width window has no split, so the player opens full. */
    fun open(compact: Boolean) {
        target = if (compact) PanelState.FULL else PanelState.SPLIT
    }

    fun expand() {
        target = PanelState.FULL
    }

    /** One step back: full → split → closed (phone width: full → closed). Returns false when already closed. */
    fun back(compact: Boolean): Boolean {
        target = when (target) {
            PanelState.CLOSED -> return false
            PanelState.SPLIT -> PanelState.CLOSED
            PanelState.FULL -> if (compact) PanelState.CLOSED else PanelState.SPLIT
        }
        return true
    }
}

class ShellViewModel : ViewModel() {
    val controller = ShellController()
}

/**
 * Durations (ms) from res/xml/fold_expand_scene.xml (opening) and fold_collapse_scene.xml (closing).
 *
 * @param reduceMotion the user turned animations off: every change is applied at once.
 * @param lowEnd low-RAM device: no reflection, flat background.
 */
data class SplitMotion(val openMs: Int, val closeMs: Int, val reduceMotion: Boolean, val lowEnd: Boolean) {

    fun duration(opening: Boolean, speed: Speed): Int =
        if (reduceMotion) 0 else ((if (opening) openMs else closeMs) * speed.factor).toInt()

    companion object {
        val DEFAULT = SplitMotion(openMs = 400, closeMs = 350, reduceMotion = false, lowEnd = false)

        fun load(context: Context): SplitMotion {
            val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            val am = context.getSystemService(android.app.ActivityManager::class.java)
            return SplitMotion(
                openMs = readDuration(context, R.xml.fold_expand_scene, DEFAULT.openMs),
                closeMs = readDuration(context, R.xml.fold_collapse_scene, DEFAULT.closeMs),
                reduceMotion = scale == 0f,
                lowEnd = am?.isLowRamDevice == true,
            )
        }

        private fun readDuration(context: Context, @XmlRes id: Int, fallback: Int): Int {
            val parser: XmlResourceParser = context.resources.getXml(id)
            parser.use { p ->
                while (p.next() != XmlPullParser.END_DOCUMENT) {
                    if (p.eventType == XmlPullParser.START_TAG && p.name == "Transition") {
                        return p.getAttributeIntValue(null, "duration", fallback)
                    }
                }
            }
            return fallback
        }
    }
}
