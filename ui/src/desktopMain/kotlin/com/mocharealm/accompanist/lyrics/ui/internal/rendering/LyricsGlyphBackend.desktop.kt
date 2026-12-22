package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.asSkiaBitmap
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.MipmapMode

internal fun createGlyphShader(image: ImageBitmap): Shader =
    image.asSkiaBitmap().makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)).asComposeShader()

/** None: each letter is drawn from the page by itself, the library's own other way (Android's batch is its RenderThread's). */
internal fun createGlyphBatch(): GlyphBatch? = null
