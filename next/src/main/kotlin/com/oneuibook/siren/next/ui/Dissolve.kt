package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.ImageBitmap
import com.oneuibook.siren.next.art.Art

/**
 * 2.0.0 b68 D1–D7 (user's card 12-07 23:48 KST, "저절로 넘어갈 때만"; docs bitchord-album-transition.md, written anew from
 * its behaviour and numbers, nothing of BitChord's GPL code): a song that changes without a slide (it ended, or another
 * device changed it) dissolves into the next in blotches: the leaving stage (its background, its cover and mirror as one
 * piece, or its clip's last picture) over the new one, a value-noise mask sweeping it away over [MS].
 *
 *  - D2 the pair is fixed at the change: the leaving art / picture is taken once and the incoming is the stage as it is;
 *  - D3 three octaves of value noise, [CELLS] cells across the cover, [SOFT] soft edge, a new seed each time; Android 13
 *    and later only (a runtime shader), else, with reduced motion or saving power, a plain cross-fade of [FADE_MS];
 *  - D5 [MS] long, on the frame clock, never back; smoothstep with a quarter straight line; a new change during one
 *    starts a new one from where the stage is;
 *  - D6 a clip leaves as its last picture; the new clip opens under it.
 */
class Dissolve(
    val leaving: Art?, val picture: ImageBitmap?, val clip: com.oneuibook.siren.next.art.Clip?, val seed: Float, val masked: Boolean,
) {
    /** 2.0.1 D8: this dissolve's own progress (0..1 straight, on the frame clock), 0 on the frame the song changes. */
    val k = androidx.compose.animation.core.Animatable(0f)

    companion object {
        const val MS = 1400
        const val FADE_MS = 400
        const val CELLS = 2.6f
        const val SOFT = 0.20f

        /** The eased progress for a straight [t] 0..1: smoothstep with a quarter straight line (D5). */
        fun curve(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return 0.75f * x * x * (3f - 2f * x) + 0.25f * x
        }

        /**
         * Whether a song change dissolves (D1): not after a slide, a song before it shown, art for both, the player open,
         * animations on.
         */
        fun wanted(slid: Boolean, hadSong: Boolean, leavingArt: Boolean, incomingArt: Boolean, open: Boolean, animations: Boolean): Boolean =
            !slid && hadSong && leavingArt && incomingArt && open && animations

        /** The mask's shader (AGSL): alpha 1 where the leaving stage still shows at [t]. */
        const val AGSL = """
            uniform float2 size;
            uniform float t;
            uniform float seed;
            uniform float cells;
            uniform float soft;
            float hash(float2 p) {
                p = fract(p * float2(123.34, 456.21) + seed);
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }
            float vnoise(float2 p) {
                float2 i = floor(p);
                float2 f = fract(p);
                float a = hash(i);
                float b = hash(i + float2(1.0, 0.0));
                float c = hash(i + float2(0.0, 1.0));
                float d = hash(i + float2(1.0, 1.0));
                float2 u = f * f * (3.0 - 2.0 * f);
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
            }
            half4 main(float2 xy) {
                float2 p = xy / size.x * cells;
                float n = (0.5 * vnoise(p) + 0.25 * vnoise(p * 2.03 + 7.1) + 0.125 * vnoise(p * 4.01 + 3.3)) / 0.875;
                float th = mix(-soft, 1.0 + soft, t);
                float a = smoothstep(th - soft, th + soft, n);
                return half4(0.0, 0.0, 0.0, a);
            }
        """

        /** The mask's alpha at a noise value [n] and progress [t] (the shader's own sum, for the tests). */
        fun alpha(n: Float, t: Float): Float {
            val th = -SOFT + (1f + 2f * SOFT) * t
            val lo = th - SOFT; val hi = th + SOFT
            val x = ((n - lo) / (hi - lo)).coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }
    }
}
