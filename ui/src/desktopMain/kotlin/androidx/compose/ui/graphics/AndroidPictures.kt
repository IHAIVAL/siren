package androidx.compose.ui.graphics

import java.util.WeakHashMap

// What Compose has on Android for its pictures and paths, under the same names, for the PC's stand-ins (android/graphics).

private val shown = WeakHashMap<org.jetbrains.skia.Image, ImageBitmap>()

/** This bitmap for Compose: its pixels as they are now (a bitmap drawn on later is asked again). */
fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = synchronized(shown) {
    val i = image()
    shown.getOrPut(i) { i.toComposeImageBitmap() }
}

fun ImageBitmap.asAndroidBitmap(): android.graphics.Bitmap = android.graphics.Bitmap.of(asSkiaBitmap())

/** Compose drawing on a bitmap. */
fun Canvas(c: android.graphics.Canvas): Canvas = c.raw().asComposeCanvas()

fun Path.asAndroidPath(): android.graphics.Path = android.graphics.Path(asSkiaPath())
fun android.graphics.Path.asComposePath(): Path = skia().asComposePath()

fun android.graphics.RenderEffect.asComposeRenderEffect(): RenderEffect = filter.asComposeRenderEffect()

/** A brush over a small per-pixel program, as it stands when it is asked for. */
fun ShaderBrush(shader: android.graphics.RuntimeShader): ShaderBrush = ShaderBrush(shader.make().asComposeShader())
