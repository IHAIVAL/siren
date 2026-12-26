package android.graphics

import com.oneuibook.siren.next.playback.ClipTarget

/** See [android.view.TextureView]: where a clip's pictures go. */
class SurfaceTexture internal constructor() {
    internal val target = ClipTarget()
    fun release() = target.close()
}
