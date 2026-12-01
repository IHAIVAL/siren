package com.example.foldable.transition

import android.content.Context
import android.content.res.XmlResourceParser
import android.provider.Settings
import androidx.annotation.XmlRes
import androidx.lifecycle.ViewModel
import com.example.foldable.R
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.PlayerLayoutSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.xmlpull.v1.XmlPullParser

enum class TransitionDirection {
    EXPAND,
    COLLAPSE,
    BOOK,
    TABLETOP,
}

/**
 * @param generation grows by one on every new target. A finish report from an older animation is ignored, so a
 *   fold that comes in mid-animation never leaves [isAnimating] stuck or cleared too early.
 */
data class FoldTransitionState(
    val previous: PlayerLayoutMode,
    val current: PlayerLayoutMode,
    val isAnimating: Boolean,
    val direction: TransitionDirection? = null,
    val generation: Int = 0,
)

/**
 * Keeps the transition state: what the layout was, what it is heading to, and whether it is still moving.
 *
 * - The same target twice is ignored (no duplicate transition).
 * - A new target during an animation replaces the old one; the morph continues from where the elements are now
 *   toward the newest target, so quick fold/unfold sequences always end on the final layout.
 * - Playback and artwork are not here: they live in PlayerViewModel and are never touched by a transition.
 */
class FoldTransitionManager(initial: PlayerLayoutMode) {

    private val _state = MutableStateFlow(FoldTransitionState(initial, initial, isAnimating = false))
    val state: StateFlow<FoldTransitionState> = _state.asStateFlow()

    /** Returns true when this started a new transition. */
    fun onTarget(mode: PlayerLayoutMode): Boolean {
        val s = _state.value
        if (mode == s.current) return false
        _state.value = FoldTransitionState(
            previous = s.current,
            current = mode,
            isAnimating = true,
            direction = directionOf(s.current, mode),
            generation = s.generation + 1,
        )
        return true
    }

    /** Called by the morph when every element reached the target of [generation]. */
    fun onAnimationFinished(generation: Int) {
        val s = _state.value
        if (s.generation == generation && s.isAnimating) _state.value = s.copy(isAnimating = false)
    }

    companion object {
        private fun size(mode: PlayerLayoutMode) = when (mode) {
            PlayerLayoutMode.COMPACT -> 0
            PlayerLayoutMode.MEDIUM, PlayerLayoutMode.TABLETOP -> 1
            PlayerLayoutMode.EXPANDED, PlayerLayoutMode.BOOK -> 2
        }

        fun directionOf(from: PlayerLayoutMode, to: PlayerLayoutMode): TransitionDirection = when {
            to == PlayerLayoutMode.BOOK -> TransitionDirection.BOOK
            to == PlayerLayoutMode.TABLETOP -> TransitionDirection.TABLETOP
            size(to) >= size(from) -> TransitionDirection.EXPAND
            else -> TransitionDirection.COLLAPSE
        }
    }
}

/** Survives activity re-creation, so a re-created screen morphs from where the old one stopped. */
class FoldTransitionViewModel : ViewModel() {
    var manager: FoldTransitionManager? = null
        private set

    /** Last layout the morph settled on or was moving toward. */
    var lastSpec: PlayerLayoutSpec? = null

    fun manager(initial: PlayerLayoutMode): FoldTransitionManager =
        manager ?: FoldTransitionManager(initial).also { manager = it }
}

/** Durations (ms) for one direction, read from res/xml/fold_*_scene.xml. */
data class SceneTiming(
    val transition: Int,
    val artwork: Int,
    val content: Int,
    val navigation: Int,
    val fade: Int,
) {
    fun scaled(scale: Float) = SceneTiming(
        (transition * scale).toInt(), (artwork * scale).toInt(), (content * scale).toInt(),
        (navigation * scale).toInt(), (fade * scale).toInt(),
    )

    companion object {
        val EXPAND_DEFAULT = SceneTiming(transition = 400, artwork = 400, content = 350, navigation = 350, fade = 250)
        val COLLAPSE_DEFAULT = SceneTiming(transition = 350, artwork = 350, content = 300, navigation = 300, fade = 200)
    }
}

/**
 * Motion settings for the whole morph.
 *
 * @param reduceMotion the user turned animations off (animator duration scale 0): changes are applied at once.
 * @param lowEnd low-RAM device: no blurred background and no reflection, which are the costly layers.
 */
data class FoldMotion(
    val expand: SceneTiming,
    val collapse: SceneTiming,
    val reduceMotion: Boolean,
    val lowEnd: Boolean,
) {
    fun timing(direction: TransitionDirection?): SceneTiming {
        if (reduceMotion) return SceneTiming(0, 0, 0, 0, 0)
        return if (direction == TransitionDirection.COLLAPSE) collapse else expand
    }

    companion object {
        fun load(context: Context): FoldMotion {
            val scale = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            val am = context.getSystemService(android.app.ActivityManager::class.java)
            return FoldMotion(
                expand = readScene(context, R.xml.fold_expand_scene, SceneTiming.EXPAND_DEFAULT),
                collapse = readScene(context, R.xml.fold_collapse_scene, SceneTiming.COLLAPSE_DEFAULT),
                reduceMotion = scale == 0f,
                lowEnd = am?.isLowRamDevice == true,
            )
        }

        private fun readScene(context: Context, @XmlRes id: Int, fallback: SceneTiming): SceneTiming {
            var t = fallback
            val parser: XmlResourceParser = context.resources.getXml(id)
            parser.use { p ->
                while (p.next() != XmlPullParser.END_DOCUMENT) {
                    if (p.eventType != XmlPullParser.START_TAG) continue
                    val d = p.getAttributeIntValue(null, "duration", -1)
                    if (d < 0) continue
                    t = when (p.name) {
                        "Transition" -> t.copy(transition = d)
                        "Element" -> when (p.getAttributeValue(null, "id")) {
                            "artwork" -> t.copy(artwork = d)
                            "content" -> t.copy(content = d)
                            "navigation" -> t.copy(navigation = d)
                            "fade" -> t.copy(fade = d)
                            else -> t
                        }
                        else -> t
                    }
                }
            }
            return t
        }
    }
}
