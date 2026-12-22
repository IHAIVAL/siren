package com.oneuibook.siren.next.settings

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.art.CanvasStore

/**
 * The Canvas clip's ambient glow, as the user sets it (user 12-08 "캔버스 주변 앰비언트 강도/응답속도 조절 옵션"), and
 * the player's ⋮ "Canvas 잠시 끄기" (user 12-08 "플레이어에서 캔버스 끄기 삼점메뉴 안에(일시적)").
 *
 *  - [glowPct]: how bright the glow stays away from the clip, % of the built-in brightness ([com.oneuibook.siren.next.look.Ambient.FAR]);
 *    at the clip's edge it is always the clip's own light, so no step there at any setting. 100 = as before.
 *  - [follow]: how fast the glow follows the clip's colours, an index into [FADES] (slow → fast); each new colour fades in
 *    over that long, and the next one is read when it is in. The default is the old [com.oneuibook.siren.next.ui.ClipShow.GLOW_FADE_MS].
 *  - [offForNow]: no Canvas clip on the player until it is turned on again from the same menu or the app's process starts
 *    anew; never saved (the Canvas setting itself stays as it is). The Canvas clips only (3.7.2, user card 12-22 "⋮ 한 줄은
 *    Canvas만"): Apple's moving covers and the user's own go on playing, switched in Settings only.
 */
object CanvasLook {
    const val PREF_GLOW = "canvas_glow_pct"
    const val PREF_FOLLOW = "canvas_glow_follow"
    const val GLOW_MIN = 0
    const val GLOW_MAX = 200
    const val GLOW_STEP = 10
    const val GLOW_DEFAULT = 100
    /** The glow's fade per speed, ms, slowest first. */
    val FADES = longArrayOf(3000L, 1500L, 800L, 400L, 200L)
    const val FOLLOW_DEFAULT = 3

    var glowPct by mutableIntStateOf(GLOW_DEFAULT)
        private set
    var follow by mutableIntStateOf(FOLLOW_DEFAULT)
        private set
    /** The player's ⋮ "Canvas 잠시 끄기": this run of the app only. */
    var offForNow by mutableStateOf(false)

    /** The glow's strength for [com.oneuibook.siren.next.look.Ambient.make] (1 = as before). */
    val strength: Float get() = glowPct / 100f
    /** How long a new glow colour takes to come in, ms. */
    val fadeMs: Long get() = FADES[follow]

    /** Whether the player shows clips: the Canvas setting is not off, and they are not turned off for now. */
    fun clipsOn(mode: CanvasStore.Mode = Looks.canvas, off: Boolean = offForNow): Boolean = mode != CanvasStore.Mode.OFF && !off

    /**
     * The clip lists the player picks from ([com.oneuibook.siren.next.art.ClipOrder.shown]): the Canvas clips while
     * [clipsOn], Apple's moving covers under their own switch, the user's own always. The ⋮ "Canvas 잠시 끄기" ([off])
     * stills the Canvas clips only (3.7.2, docs/CANVAS_ROUND_PLAN.md 5, user card 12-22 01:39 KST "⋮ 한 줄은 Canvas만"),
     * so a song with both shows its moving cover then.
     */
    fun <K, V> lists(canvas: Map<K, V>, apple: Map<K, V>, mine: Map<K, V>, appleSwitch: Boolean = Looks.appleMotion,
                     mode: CanvasStore.Mode = Looks.canvas, off: Boolean = offForNow): Triple<Map<K, V>, Map<K, V>, Map<K, V>> =
        Triple(if (clipsOn(mode, off)) canvas else emptyMap(), if (appleSwitch) apple else emptyMap(), mine)

    /**
     * The player ⋮ row's title: "Canvas 잠시 끄기", or "Canvas 다시 켜기" while it is off for now; none while Canvas is
     * off in Settings (nothing to turn off).
     */
    fun menuTitle(mode: CanvasStore.Mode = Looks.canvas, off: Boolean = offForNow): Int? = when {
        mode == CanvasStore.Mode.OFF -> null
        off -> com.oneuibook.siren.next.R.string.canvas_on_again
        else -> com.oneuibook.siren.next.R.string.canvas_off_now
    }

    /** The ⋮ row's tap. */
    fun toggleForNow() { offForNow = !offForNow }

    fun glowOf(p: Int): Int = (Math.round(p / GLOW_STEP.toFloat()) * GLOW_STEP).coerceIn(GLOW_MIN, GLOW_MAX)
    fun followOf(i: Int): Int = i.coerceIn(0, FADES.size - 1)

    fun load(p: SharedPreferences) {
        glowPct = glowOf(p.getInt(PREF_GLOW, GLOW_DEFAULT))
        follow = followOf(p.getInt(PREF_FOLLOW, FOLLOW_DEFAULT))
    }

    fun setGlow(p: SharedPreferences, pct: Int) {
        glowPct = glowOf(pct)
        p.edit().putInt(PREF_GLOW, glowPct).apply()
    }

    fun setFollow(p: SharedPreferences, i: Int) {
        follow = followOf(i)
        p.edit().putInt(PREF_FOLLOW, follow).apply()
    }
}
