package com.oneuibook.siren.next.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.oneuibook.siren.next.settings.AppPrefs

/**
 * The player's accent (3.6.0, user 12-20 "재생바 색도 포인트 색 쫓아가게"): the played part of the seek bar, its wave and
 * thumb, the folded card's time tint and ＋'s ✓ take Settings > 화면 > 강조 색상, as the pages do. They were red always.
 * One place works it out for the plateau; the menus and the cover's back over the player read the pages' [LocalLook].
 */
object PlayerAccent {
    /**
     * The ground the accent stands on is dark (white letters over it): the card's face off (the rows over the cover) or the
     * app's dark theme; the light theme's face is light. Only "album" and "dynamic" differ by it.
     */
    fun darkGround(face: Boolean, themeDark: Boolean): Boolean = !face || themeDark

    /** The colour for [key] over that ground; [cover] the playing cover's colour (0: none yet). */
    fun of(c: Context, prefs: AppPrefs, key: String, face: Boolean, themeDark: Boolean, cover: Int): Color =
        prefs.accent(c, darkGround(face, themeDark), key, cover)

    /** [of], crossing over in the cover change's time when it changes (the "album" accent with the song, as the glow). */
    @Composable
    fun animated(prefs: AppPrefs, face: Boolean, themeDark: Boolean, cover: Int): Color {
        val key by prefs.accentKey.collectAsState()
        val rgb by prefs.rgb.collectAsState()
        val target = of(LocalContext.current, prefs, key, face, themeDark, cover).also { rgb.hashCode() }
        return animateColorAsState(target, tween(ArtChange.blendMs(PAL_BLEND_MS), easing = PlayerMotion.EASE), label = "playerAccent").value
    }
}
