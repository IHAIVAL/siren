package android.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import com.oneuibook.siren.next.playback.ClipTarget

// The place a phone's video player draws into, as far as the shared screens' clips ask for it. On the PC it is a [ClipTarget],
// which playback/ClipView.kt draws (viewinterop/AndroidView.kt puts it on the screen).

class Surface(texture: SurfaceTexture) {
    internal val target: ClipTarget = texture.target
    fun release() {}
}

open class TextureView(@Suppress("UNUSED_PARAMETER") c: Context) : View() {
    /** A clip covers all of its place, so there is nothing behind it to ask about. */
    var isOpaque: Boolean = true
    val isAvailable: Boolean get() = surfaceTexture != null
    var surfaceTexture: SurfaceTexture? = null
        private set
    fun setSurfaceTexture(t: SurfaceTexture) { surfaceTexture = t }
    var surfaceTextureListener: SurfaceTextureListener? = null

    val bitmap: Bitmap? get() = surfaceTexture?.target?.let { getBitmap(it.w, it.h) }

    /** The picture now, [w] times [h]; null before the first. */
    fun getBitmap(w: Int, h: Int): Bitmap? {
        val p = surfaceTexture?.target?.picture?.takeIf { w > 0 && h > 0 } ?: return null
        return Bitmap.of(p, w, h)
    }

    /** It stands on the screen, or stands there in another size. */
    internal fun sized(w: Int, h: Int) {
        val there = surfaceTexture
        if (there != null) { surfaceTextureListener?.onSurfaceTextureSizeChanged(there, w, h); return }
        val made = SurfaceTexture()
        made.target.sized(w, h)
        made.target.updated = { surfaceTextureListener?.onSurfaceTextureUpdated(made) }
        surfaceTexture = made
        surfaceTextureListener?.onSurfaceTextureAvailable(made, w, h)
    }

    /** It left the screen for good. */
    internal fun gone() {
        val t = surfaceTexture ?: return
        surfaceTexture = null
        if (surfaceTextureListener?.onSurfaceTextureDestroyed(t) != false) t.release()
    }

    interface SurfaceTextureListener {
        fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int)
        fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int)
        fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean
        fun onSurfaceTextureUpdated(st: SurfaceTexture)
    }
}
