package com.oneuibook.siren.next.look

import android.graphics.Canvas
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * MusicBackgroundEffect: draws a background in its layers, bottom to top:
 *
 * 1. base: the cover's overall tone;
 * 2. blur: the cover blurred over the whole background ([BlurBackgroundLayer]);
 * 3. glow: primary, secondary and accent glows ([GlowBackgroundLayer]);
 * 4. tint ([BackgroundTintLayer]);
 *
 * and nothing else: the sharp cover, its reflection, the song's title and the controls are the player's, drawn over
 * this by the player. Each layer can be switched off on its own ([blurEnabled], [glowEnabled], [tintEnabled]).
 *
 * A song change: [drawTransition] draws the old background, the new one's blur and glow over it fading in, and one
 * tint blended between the two (so the darkening never doubles mid-way).
 *
 * The project has no Jetpack Compose (its rules keep it out), so this is the View-system form of the brief's
 * `MusicBackgroundRenderer(state, modifier, blurEnabled, glowEnabled, tintEnabled)`: a player that draws its own
 * background calls it from its draw ([NowPlaying]); one that does not puts a [MusicBackgroundView] behind its content.
 */
class MusicBackgroundRenderer @JvmOverloads constructor(
    @JvmField var blurEnabled: Boolean = true,
    @JvmField var glowEnabled: Boolean = true,
    @JvmField var tintEnabled: Boolean = true,
) {
    private val blur = BlurBackgroundLayer()
    private val glow = GlowBackgroundLayer()
    private val tint = BackgroundTintLayer()

    /** One background, all layers, at [alpha]. */
    fun draw(c: Canvas, rect: RectF, state: BackgroundState, alpha: Float = 1f) {
        drawLayers(c, rect, state, alpha)
        drawTint(c, rect, null, state, 1f, alpha)
    }

    /** From [from] to [to] at [progress] (0 = all [from], 1 = all [to]). */
    fun drawTransition(c: Canvas, rect: RectF, from: BackgroundState?, to: BackgroundState, progress: Float, alpha: Float = 1f) {
        val p = progress.coerceIn(0f, 1f)
        if (from == null || p >= 1f) { draw(c, rect, to, alpha); return }
        drawLayers(c, rect, from, alpha)
        drawLayers(c, rect, to, alpha * p)
        drawTint(c, rect, from, to, p, alpha)
    }

    /** Base, blur and glow of [state] (no tint), put together for a background [w] x [h] px and laid over [rect]. */
    fun drawLayers(c: Canvas, rect: RectF, state: BackgroundState, alpha: Float, w: Int = rect.width().roundToInt(), h: Int = rect.height().roundToInt()) {
        if (alpha <= 0.004f) return
        // (the base only where the blur does not cover: switched off, or not made)
        if (!blurEnabled || state.blurredArtwork == null) blur.drawBase(c, rect, state.colors.background, alpha)
        if (blurEnabled && glowEnabled && state.blurredArtwork != null) {
            // (the two put together into one picture once, drawn as one: BlurBackgroundLayer)
            blur.draw(c, rect, state.blurredArtwork, state.glowConfig, alpha, w, h)
            return
        }
        if (blurEnabled) blur.draw(c, rect, state.blurredArtwork, alpha)
        if (glowEnabled) glow.draw(c, rect, state.glowConfig, alpha)
    }

    /** The tint of [to], blended from [from]'s by [mix]. */
    fun drawTint(c: Canvas, rect: RectF, from: BackgroundState?, to: BackgroundState, mix: Float, alpha: Float) {
        if (!tintEnabled) return
        tint.draw(c, rect, from?.tint, to.tint, mix, alpha)
    }
}
