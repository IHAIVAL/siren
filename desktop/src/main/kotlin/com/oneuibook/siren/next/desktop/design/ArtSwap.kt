package com.oneuibook.siren.next.desktop.design

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.ffi.savingBattery
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.ArtChange
import com.oneuibook.siren.next.ui.Dissolve
import com.oneuibook.siren.next.ui.LeavingMask
import kotlin.random.Random

/** Which of the phone's cover changes ([ArtChange]) one song gives way to the next with; the panel and the whole window take the same. */
internal class SongChange(private val app: PcApp) {
    private val press = ArtChange.Press()
    private var from: TrackId? = null
    private var now: TrackId? = null
    private var last: (() -> Dissolve?) = { null }

    /** ⏭ (1) or ⏮ (-1) of the player's own. */
    fun pressed(way: Int) = press.pressed(way, SystemClock.elapsedRealtime())

    /** For the song [id] that came; null: at once. The same for whoever asks about this change. */
    fun to(id: TrackId): Dissolve? {
        if (id != now) {
            val way = press.take(SystemClock.elapsedRealtime())
            val picked = ArtChange.pick(Looks.artChangeAuto, Looks.artChangeButton, byButton = way != null, canSlide = true)
            // (nothing is pulled along by a finger here: the slide is the push it looks like)
            val style = if (picked == ArtChange.Style.SLIDE) ArtChange.Style.PUSH else ArtChange.resolve(picked, Looks.artChangePool, ArtChange.lastRandom)
            if (picked == ArtChange.Style.RANDOM) ArtChange.lastRandom = style
            val run = ArtChange.effective(style, Build.VERSION.SDK_INT, savingBattery())
            val dir = way ?: if (id == from) -1 else 1
            val seed = Random.nextFloat() * 97f
            last = { if (run.style == ArtChange.Style.NONE) null else Dissolve(null, null, null, seed, run.style == ArtChange.Style.BLOTCH, run.style, dir, run.ms) }
            from = now
            now = id
        }
        // (nobody is there to see it)
        return if (app.visible) last() else null
    }

    companion object {
        /** One picture becomes another of the same song's, or a video comes or goes. */
        fun plain() = Dissolve(null, null, null, 0f, false, ArtChange.Style.FADE, 1, CHANGE_MS)
    }
}

/**
 * [one] of [now]; when [key] changes, what was there goes over the new one as [how] says of it (null: at once), the two as one piece each.
 * [better]: only a better picture of what is there came (a cover's whole mirror follows its first one), and a change that runs goes on
 * with it. [middle] and [across]: the cover's in it, px.
 */
@Composable
internal fun <T> ArtSwap(now: T, key: Any?, how: (T) -> Dissolve?, middle: (Size) -> Offset, across: (Size) -> Float, modifier: Modifier = Modifier,
    better: (T) -> Boolean = { false }, one: @Composable (T) -> Unit) {
    val at = remember { Swapping(now, key) }
    if (at.key != key) {
        if (at.going == null || !better(at.now)) at.going = how(at.now)?.let { Going(at.now, at.key, it) }
        at.key = key
    }
    at.now = now
    val going = at.going
    val mask = remember { LeavingMask() }
    LaunchedEffect(going) {
        if (going == null) return@LaunchedEffect
        going.how.k.animateTo(1f, tween(going.how.ms, easing = LinearEasing))
        if (at.going === going) at.going = null
    }
    fun about(size: Size) = middle(size).let { TransformOrigin(it.x / size.width.coerceAtLeast(1f), it.y / size.height.coerceAtLeast(1f)) }
    Box(modifier) {
        key(key) {
            Box(if (going == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().graphicsLayer {
                val d = going.how
                scaleX = ArtChange.stageScale(d.style, d.k.value); scaleY = scaleX
                translationX = ArtChange.stageDx(d.style, d.k.value, d.dir) * size.width
                transformOrigin = about(size)
            }) { one(now) }
        }
        if (going != null) key(going.key) {
            val d = going.how
            Box(Modifier.fillMaxSize().graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = mask.alpha(d.style, d.k.value)
                scaleX = ArtChange.leavingScale(d.style, d.k.value); scaleY = scaleX
                translationX = ArtChange.leavingDx(d.style, d.k.value, d.dir) * size.width
                transformOrigin = about(size)
            }.drawWithContent {
                drawContent()
                with(mask) { wipe(d, d.k.value, Rect(Offset.Zero, size), middle(size), across(size)) }
            }) { one(going.of) }
        }
    }
}

private class Swapping<T>(var now: T, var key: Any?) { var going by mutableStateOf<Going<T>?>(null) }
private class Going<T>(val of: T, val key: Any?, val how: Dissolve)
