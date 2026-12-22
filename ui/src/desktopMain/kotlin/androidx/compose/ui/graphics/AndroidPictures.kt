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

fun Path.asAndroidPath(): android.graphics.Path = android.graphics.Path(asSkiaPath())
fun android.graphics.Path.asComposePath(): Path = skia().asComposePath()
