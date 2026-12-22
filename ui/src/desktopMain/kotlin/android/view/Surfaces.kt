package android.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture

// The place a phone's video player draws into. The PC's clip players need none (ClipPlayers.needsSurface is false there), so
// these are only the names the shared screens' phone branch is written with.

class Surface(@Suppress("UNUSED_PARAMETER") texture: SurfaceTexture) { fun release() {} }

open class TextureView(@Suppress("UNUSED_PARAMETER") c: Context) : View() {
    var isOpaque: Boolean = true
    val isAvailable: Boolean get() = false
    val bitmap: Bitmap? get() = null
    @Suppress("UNUSED_PARAMETER") fun getBitmap(w: Int, h: Int): Bitmap? = null
    var surfaceTexture: SurfaceTexture? = null
        private set
    fun setSurfaceTexture(t: SurfaceTexture) { surfaceTexture = t }
    var surfaceTextureListener: SurfaceTextureListener? = null

    interface SurfaceTextureListener {
        fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int)
        fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int)
        fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean
        fun onSurfaceTextureUpdated(st: SurfaceTexture)
    }
}
