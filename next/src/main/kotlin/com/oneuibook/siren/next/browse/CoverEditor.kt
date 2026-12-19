package com.oneuibook.siren.next.browse

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.CropBox
import com.oneuibook.siren.next.art.CropMath
import com.oneuibook.siren.next.art.MyCoverGate
import kotlin.math.roundToInt

internal const val TAG_COVER_EDITOR = "cover_editor"
internal const val TAG_COVER_EDIT_DONE = "cover_edit_done"
internal const val TAG_COVER_EDIT_SHAPE = "cover_edit_shape"

/**
 * One photo to crop on the edit screen (3.3.0 E3, docs/COVER_EDIT_PLAN.md 2.3): [load] reads it (off the main thread,
 * upright); [start] where a crop of it was (cropping again), else a square in its middle; [squareOnly] only a square frame
 * (a shared playlist's cover, E7). [done] gets the box (shares of the photo) on "완료", [cancel] the rest.
 */
class CoverEditJob(
    val load: () -> android.graphics.Bitmap?,
    val start: CropBox?,
    val squareOnly: Boolean,
    val done: (CropBox) -> Unit,
    val cancel: () -> Unit,
    /** The photo when it is read already ([load] is not asked then). */
    val picture: android.graphics.Bitmap? = null,
)

/** The frames offered: a ratio (w / h) each; [ORIGINAL] the photo's own. */
internal enum class Frame(val ratio: Float, val label: Int) {
    SQUARE(1f, R.string.cover_edit_square), TALL_3_4(3f / 4f, R.string.cover_edit_tall34), TALL_9_16(9f / 16f, R.string.cover_edit_tall916),
    WIDE(16f / 9f, R.string.cover_edit_wide), ORIGINAL(0f, R.string.cover_edit_original),
}

/**
 * Where the frame stands on the edit screen and how the photo lies under it (screen px). Pure: the tests read it.
 * [fit]: the box's frame as large as fits the [vw] × [vh] view, in its middle; the photo at [scale] screen px a photo px.
 */
internal object CoverEditView {
    class Placed(val l: Float, val t: Float, val w: Float, val h: Float, val scale: Float) {
        val r get() = l + w
        val b get() = t + h
        /** Where the photo's corner (0, 0) is on the screen. */
        fun photoAt(box: CropBox, pw: Int, ph: Int) = Offset(l - box.l * pw * scale, t - box.t * ph * scale)
    }

    fun fit(box: CropBox, pw: Int, ph: Int, vw: Float, vh: Float): Placed {
        val bw = box.w(pw); val bh = box.h(ph)
        val s = minOf(vw / bw, vh / bh)
        val w = bw * s; val h = bh * s
        return Placed((vw - w) / 2f, (vh - h) / 2f, w, h, s)
    }
}

/**
 * The edit screen (3.3.0 E3, user 12-20 "사진도 비율 좀 자유롭게"): the photo under a frame, moved with a finger and zoomed
 * with two; the frame's shape from the row below (정사각형, 세로 3:4, 세로 9:16, 가로 16:9, 원본) or by dragging one of its
 * corners (9:16 to 16:9). A tall frame shows its 대표 네모 (dashed), moved with "대표 네모 옮기기" on; a wide one's is its
 * middle. "완료" only while the crop keeps the rules ([MyCoverGate.check]). Over everything, the system bars' room kept.
 */
@Composable
fun CoverEditor(job: CoverEditJob, onClose: () -> Unit) {
    val look = LocalLook.current
    var pic by remember(job) { mutableStateOf(job.picture?.asImageBitmap()) }
    var failed by remember(job) { mutableStateOf(false) }
    var box by remember(job) { mutableStateOf(job.picture?.let { b -> job.start ?: CropMath.fit(b.width, b.height, 1f) }) }
    var moveSquare by remember(job) { mutableStateOf(false) }
    // (the photo read on a thread of its own, its answer posted back to the main thread)
    if (job.picture == null) androidx.compose.runtime.DisposableEffect(job) {
        var live = true
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            val b = runCatching { job.load() }.getOrNull()
            main.post {
                if (!live) return@post
                if (b == null) { failed = true; return@post }
                pic = b.asImageBitmap()
                box = job.start ?: CropMath.fit(b.width, b.height, 1f)
            }
        }, "siren-cover-edit").start()
        onDispose { live = false }
    }
    val close = { job.cancel(); onClose() }
    androidx.activity.compose.BackHandler(onBack = close)
    val white = Color.White
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, null) {}.testTag(TAG_COVER_EDITOR)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val p = pic
            val b = box
            val pw = p?.width ?: 1
            val ph = p?.height ?: 1
            val px = b?.px(pw, ph)
            val fails = if (px != null) MyCoverGate.check(px[2], px[3]) else listOf(MyCoverGate.Rule.SIZE)
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(stringResource(R.string.cover_edit_cancel), white, Modifier) { close() }
                BasicText(stringResource(R.string.cover_edit_title), Modifier.weight(1f), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = white, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                val ok = b != null && fails.isEmpty()
                TextButton(stringResource(R.string.cover_edit_done), if (ok) look.accent else white.copy(alpha = 0.35f), Modifier.testTag(TAG_COVER_EDIT_DONE)) {
                    // (the crop as it is at the tap, not as it was drawn last: a frame chosen a moment before counts; CI 145)
                    val now = box
                    val at = now?.px(pw, ph)
                    if (now != null && at != null && MyCoverGate.check(at[2], at[3]).isEmpty()) { job.done(now); onClose() }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                when {
                    failed -> BasicText(stringResource(R.string.my_motion_refused_picture), style = TextStyle(fontSize = 15.sp, color = white))
                    p == null || b == null -> BasicText(stringResource(R.string.cover_edit_reading), style = TextStyle(fontSize = 15.sp, color = white.copy(alpha = 0.7f)))
                    else -> Stage(p, b, moveSquare && MyCoverGate.shapeOf(px!![2], px[3]) == MyCoverGate.Shape.TALL) { box = it }
                }
            }
            if (b != null && p != null) {
                val shape = MyCoverGate.shapeOf(px!![2], px[3])
                Note(stringResource(when {
                    fails.isNotEmpty() -> R.string.cover_edit_small
                    shape == MyCoverGate.Shape.SQUARE -> R.string.cover_edit_note_square
                    shape == MyCoverGate.Shape.TALL -> R.string.cover_edit_note_tall
                    else -> R.string.cover_edit_note_wide
                }), if (fails.isNotEmpty()) Color(0xFFE5484D) else white.copy(alpha = 0.75f))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val frames = if (job.squareOnly) listOf(Frame.SQUARE) else Frame.entries
                    val ratio = b.w(pw) / b.h(ph)
                    for (f in frames) {
                        val r = if (f == Frame.ORIGINAL) CropMath.original(pw, ph) else f.ratio
                        val on = kotlin.math.abs(ratio - r) < 0.01f && (f != Frame.ORIGINAL || Frame.entries.none { it != Frame.ORIGINAL && kotlin.math.abs(it.ratio - r) < 0.01f })
                        Chip(stringResource(f.label), on, Modifier.testTag(TAG_COVER_EDIT_SHAPE + ":" + f.name.lowercase())) {
                            val c = box ?: b
                            box = CropMath.fit(pw, ph, r, (c.l + c.r) / 2f, (c.t + c.b) / 2f, c.sq)
                        }
                    }
                    if (shape == MyCoverGate.Shape.TALL) Chip(stringResource(R.string.cover_edit_move_square), moveSquare, Modifier) { moveSquare = !moveSquare }
                }
            }
        }
    }
}

/** The photo under its frame, with the scrim round the frame, its corners, and a tall frame's 대표 네모. */
@Composable
private fun Stage(pic: ImageBitmap, box: CropBox, squareMode: Boolean, set: (CropBox) -> Unit) {
    val pw = pic.width; val ph = pic.height
    val current by rememberUpdatedState(box)
    val setNow by rememberUpdatedState(set)
    val d = LocalDensity.current.density
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val vw = constraints.maxWidth.toFloat(); val vh = constraints.maxHeight.toFloat()
        // (a corner held: the photo stays where it is on the screen until it is let go, then the frame fits the view again)
        var held by remember { mutableStateOf<CoverEditView.Placed?>(null) }
        var heldBox by remember { mutableStateOf<CropBox?>(null) }
        val fitNow = CoverEditView.fit(box, pw, ph, vw, vh)
        val place = held?.let { h0 ->
            val b0 = heldBox!!
            val at = h0.photoAt(b0, pw, ph)
            CoverEditView.Placed(at.x + box.l * pw * h0.scale, at.y + box.t * ph * h0.scale, box.w(pw) * h0.scale, box.h(ph) * h0.scale, h0.scale)
        } ?: fitNow
        val placeNow by rememberUpdatedState(place)
        Canvas(Modifier.fillMaxSize().clipToBounds().pointerInput(pw, ph, squareMode) {
            if (squareMode) detectDragGestures { ch, drag ->
                ch.consume()
                val pl = placeNow
                val c = current
                val d0 = if (c.h(ph) > c.w(pw)) drag.y else drag.x
                setNow(CropMath.moveSquare(c, pw, ph, d0 / pl.scale))
            } else detectTransformGestures { centroid, pan, zoom, _ ->
                val pl = placeNow
                var c = current
                if (zoom != 1f) c = CropMath.zoom(c, pw, ph, zoom, ((centroid.x - pl.l) / pl.w).coerceIn(0f, 1f), ((centroid.y - pl.t) / pl.h).coerceIn(0f, 1f))
                if (pan != Offset.Zero) c = CropMath.pan(c, pw, ph, pan.x / pl.scale, pan.y / pl.scale)
                setNow(c)
            }
        }) {
            val at = place.photoAt(box, pw, ph)
            drawImage(pic, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
                dstSize = IntSize((pw * place.scale).roundToInt(), (ph * place.scale).roundToInt()), filterQuality = FilterQuality.Medium)
            // (outside the frame: dimmed)
            clipRect(place.l, place.t, place.r, place.b, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = 0.62f)) }
            drawRect(Color.White, Offset(place.l, place.t), Size(place.w, place.h), style = Stroke(1.5f * d))
            // (the thirds, faint)
            for (i in 1..2) {
                drawLine(Color.White.copy(alpha = 0.22f), Offset(place.l + place.w * i / 3f, place.t), Offset(place.l + place.w * i / 3f, place.b), 1f)
                drawLine(Color.White.copy(alpha = 0.22f), Offset(place.l, place.t + place.h * i / 3f), Offset(place.r, place.t + place.h * i / 3f), 1f)
            }
            val px = box.px(pw, ph)
            if (MyCoverGate.shapeOf(px[2], px[3]) != MyCoverGate.Shape.SQUARE) {
                val s = MyCoverGate.square(px[2], px[3], box.sq)
                val k = place.w / px[2]
                drawRect(if (squareMode) Color(0xFFFFD60A) else Color.White.copy(alpha = 0.85f), Offset(place.l + s[0] * k, place.t + s[1] * k), Size(s[2] * k, s[2] * k),
                    style = Stroke(2f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f * d, 6f * d))))
            }
            val arm = 18f * d; val th = 3.5f * d
            for ((x, y, sx, sy) in listOf(Corner(place.l, place.t, 1, 1), Corner(place.r, place.t, -1, 1), Corner(place.l, place.b, 1, -1), Corner(place.r, place.b, -1, -1))) {
                drawLine(Color.White, Offset(x, y), Offset(x + sx * arm, y), th)
                drawLine(Color.White, Offset(x, y), Offset(x, y + sy * arm), th)
            }
        }
        // the corners' handles: dragging one changes the frame's shape (the opposite corner stays)
        val hs = 44.dp
        val half = 22f * d
        for (cn in listOf(false to false, true to false, false to true, true to true)) {
            val (right, bottom) = cn
            val cx = if (right) place.r else place.l
            val cy = if (bottom) place.b else place.t
            Box(Modifier.offset { IntOffset((cx - half).roundToInt(), (cy - half).roundToInt()) }.size(hs)
                .testTag("cover_edit_corner:" + (if (bottom) "b" else "t") + (if (right) "r" else "l"))
                .pointerInput(pw, ph, right, bottom) {
                    detectDragGestures(
                        onDragStart = { held = placeNow; heldBox = current },
                        onDragEnd = { held = null; heldBox = null },
                        onDragCancel = { held = null; heldBox = null },
                    ) { ch, drag ->
                        ch.consume()
                        val sc = (held ?: placeNow).scale
                        setNow(CropMath.corner(current, pw, ph, right, bottom, drag.x / sc, drag.y / sc))
                    }
                })
        }
    }
}

private data class Corner(val x: Float, val y: Float, val sx: Int, val sy: Int)

@Composable
private fun TextButton(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    BasicText(text, modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = color))
}

@Composable
private fun Chip(text: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    BasicText(text, modifier.background(if (on) Color.White else Color(0xFF2C2C2E), RoundedCornerShape(16.dp))
        .clickable(remember { MutableInteractionSource() }, null, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = TextStyle(fontSize = 14.sp, color = if (on) Color.Black else Color.White))
}

@Composable
private fun Note(text: String, color: Color) {
    BasicText(text, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp),
        style = TextStyle(fontSize = 13.sp, color = color, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
}
