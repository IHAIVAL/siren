package com.oneuibook.siren.next.look

import android.graphics.Bitmap

/**
 * Everything the background of one song needs, all made from the same cover: the cover itself, its blurred copy for
 * the size asked for, its colours, the glows and the tint. A new one is put on screen only once all of it is there
 * ([MusicBackgroundEffect]), so blur, glow, tint and cover always belong to the same song.
 *
 * [key] names the cover's picture and the size: the same cover in another bitmap or song is the same key, so its
 * pictures are reused from [BlurBitmapCache].
 */
data class BackgroundState(
    val trackId: String,
    val artwork: Bitmap?,
    val blurredArtwork: Bitmap?,
    val colors: ExtractedColors,
    val glowConfig: GlowConfig,
    val tint: TintConfig,
    val key: String,
)
