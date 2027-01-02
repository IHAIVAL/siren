package com.oneuibook.siren.next.browse

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.playback.free

/**
 * Whether the pages are under the player now (a phone's player over them, the split's player at full screen): a moving
 * cover there stops. Null outside the shell.
 */
val LocalPagesCovered = androidx.compose.runtime.staticCompositionLocalOf<(() -> Boolean)?> { null }

/**
 * b83 item 7 (user 12-12 "움직이는 커버 여기서도 보여야하는데", Apple Music's album page in the recording): an album page's
 * square moving cover, the same kept file the player shows on that album's songs, played silent and looping by Canvas's
 * [com.oneuibook.siren.next.playback.ClipPlayer] in the cover's own place. It comes over the still cover once its
 * first picture is there; it stops while the player covers the pages, and goes with the page or when scrolled away
 * (the list lets go of the head). Square only: Apple's tall 3:4 one over the page's top is not in this round.
 */
object AlbumMotion {
    /** For the tests: the files opened, and whether the last player was asked to play. */
    val opened = java.util.concurrent.CopyOnWriteArrayList<String>()
    @Volatile var playing: Boolean? = null

    /** [clip] in [modifier]'s place; [plays]: it moves, else its last picture stays. */
    @Composable
    fun Layer(clip: Clip, modifier: Modifier, plays: Boolean = true) {
        // (under another page there is none: its player would hold the phone's decoder)
        if (LocalPageLife.current?.covered == true) return
        // (docs/ALBUM_STUTTER_PLAN.md S4: opened once its page stands, and held while that is on its way; every picture of
        // it has the whole page drawn again)
        if (!rememberStood()) return
        val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp ?: return
        val players = clip.players ?: app.clips
        val key = clip.file.path
        val player = remember(key) { players.make() }
        var shown by remember(key) { mutableStateOf(false) }
        val a by animateFloatAsState(if (shown) 1f else 0f, tween(300), label = "album_motion")
        val cov = LocalPagesCovered.current
        val life = LocalPageLife.current
        val under by remember(cov) { computedStateOf { cov?.invoke() == true } }
        val covered = under || life?.moves == true || !plays
        DisposableEffect(key) { onDispose { player.release(); playing = null } }
        LaunchedEffect(player, covered) { player.play(!covered); playing = !covered }
        if (!players.needsSurface) {
            LaunchedEffect(key) { opened += key; player.open(clip.file, null) { shown = true }; player.play(!covered); playing = !covered }
            return
        }
        androidx.compose.ui.viewinterop.AndroidView({ ctx ->
            android.view.TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                    var surface: android.view.Surface? = null
                    override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                        surface = android.view.Surface(st)
                        opened += key
                        player.open(clip.file, surface) { shown = true }
                        player.play(!covered)
                    }
                    override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                        player.release(); shown = false; players.free(surface, st); surface = null; return false
                    }
                    override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                }
            }
        }, modifier.testTag("album_motion").graphicsLayer { alpha = a })
    }
}
