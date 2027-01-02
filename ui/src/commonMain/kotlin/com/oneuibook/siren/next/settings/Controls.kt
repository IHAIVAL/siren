package com.oneuibook.siren.next.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalRowName
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.keyPress
import com.oneuibook.siren.next.browse.keyStep
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The One UI switch (old Widgets.Toggle / OneUiSwitch): a 32 × 20dp capsule with a 16dp thumb in a 64 × 36dp touch area,
 * thumb spring 380, press dip 460; tap to flip or drag the thumb across.
 */
@Composable
fun OneUiSwitch(checked: Boolean, name: String? = LocalRowName.current, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    var on by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) { on = checked }
    val pos = remember { Animatable(if (checked) 1f else 0f) }
    val dip = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val moveSpec = spring<Float>(dampingRatio = 1f, stiffness = 380f)
    val dipSpec = spring<Float>(dampingRatio = 1f, stiffness = 460f)
    LaunchedEffect(on) { pos.animateTo(if (on) 1f else 0f, moveSpec) }
    // (turned without a finger on it: by a screen reader, by the keyboard)
    fun turn() { on = !on; scope.launch { pos.animateTo(if (on) 1f else 0f, moveSpec) }; onChange(on) }
    Canvas(Modifier.size(64.dp, 36.dp).semantics {
            role = Role.Switch; toggleableState = ToggleableState(on)
            if (name != null) contentDescription = name
            onClick { turn(); true }
        }.keyPress(Mark.PILL) { turn() }
        .pointerInput(Unit) {
            val travel = (32 - 16 - 4).dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                scope.launch { dip.animateTo(1f, dipSpec) }
                var dx = 0f
                var dragged = false
                val start = if (on) 1f else 0f
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (!c.pressed) { c.consume(); break }
                    dx += c.positionChange().x
                    c.consume()
                    if (abs(dx) > 3.dp.toPx()) dragged = true
                    if (dragged) scope.launch { pos.snapTo((start + dx / travel).coerceIn(0f, 1f)) }
                }
                val next = if (dragged) pos.value >= 0.5f else !on
                val changed = next != on
                on = next
                scope.launch { pos.animateTo(if (on) 1f else 0f, moveSpec) }
                scope.launch { kotlinx.coroutines.delay(110); dip.animateTo(0f, dipSpec) }
                if (changed) onChange(on)
            }
        }) {
        val k = pos.value.coerceIn(0f, 1f)
        val tw = 32.dp.toPx(); val th = 20.dp.toPx()
        val right = size.width - 2.dp.toPx()
        val top = (size.height - th) / 2f
        val off = if (look.dark) Color(0xFF636368) else Color(0xFFA3A3A7)
        drawRoundRect(lerp(off, look.accent, k), Offset(right - tw, top), Size(tw, th), CornerRadius(th / 2f))
        val ts = 16.dp.toPx(); val inset = 2.dp.toPx(); val travel = tw - ts - inset * 2
        val r = ts / 2f * (1f - 0.08f * dip.value.coerceIn(0f, 1f))
        drawCircle(Color(0xFFFCFCFF), r, Offset(right - tw + inset + ts / 2f + travel * k, top + th / 2f))
    }
}

/**
 * The One UI slider (old OneUiSlider): a track that thickens while held, the accent fill, a white thumb with an accent ring.
 * [steps] > 0 snaps to that many steps. [onDone]: the finger has left it. [name]: what it sets.
 */
@Composable
fun OneUiSlider(value: Float, steps: Int, modifier: Modifier = Modifier, onDone: () -> Unit = {}, name: String = "", onChange: (Float) -> Unit) {
    val look = LocalLook.current
    var v by remember { mutableFloatStateOf(value) }
    val lift = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val liftSpec = spring<Float>(dampingRatio = 0.72f, stiffness = 520f)
    // (moved without a finger on it: a step at a time, or a twentieth where there are more)
    fun to(x: Float): Boolean {
        val t = x.coerceIn(0f, 1f).let { if (steps > 0) (it * steps).roundToInt() / steps.toFloat() else it }
        if (t == v) return false
        v = t; onChange(t); onDone()
        return true
    }
    Canvas(modifier.fillMaxWidth().height(40.dp).semantics {
        if (name.isNotEmpty()) contentDescription = name
        progressBarRangeInfo = ProgressBarRangeInfo(v, 0f..1f, (steps - 1).coerceIn(0, 19))
        setProgress { to(it) }
    }.keyStep(Mark.PILL) { to(v + it / (if (steps > 0) steps.toFloat() else 20f)) }.pointerInput(steps) {
        val pad = 18.dp.toPx()
        fun at(x: Float): Float {
            var t = ((x - pad) / (size.width - pad * 2)).coerceIn(0f, 1f)
            if (steps > 0) t = (t * steps).roundToInt() / steps.toFloat()
            return t
        }
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            scope.launch { lift.animateTo(1f, liftSpec) }
            at(down.position.x).let { if (it != v) { v = it; onChange(it) } }
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                c.consume()
                at(c.position.x).let { if (it != v) { v = it; onChange(it) } }
            }
            scope.launch { lift.animateTo(0f, liftSpec) }
            onDone()
        }
    }) {
        val pad = 18.dp.toPx()
        val l = lift.value
        val cx = pad + (size.width - pad * 2) * v
        val cy = size.height / 2f
        val half = (2.5f + (6.5f - 2.5f) * l).dp.toPx()
        drawRoundRect(if (look.dark) Color(0xFF3A3A3D) else Color(0xFFE4E4E7), Offset(pad, cy - half), Size(size.width - pad * 2, half * 2), CornerRadius(half))
        drawRoundRect(look.accent, Offset(pad, cy - half), Size(maxOf(half * 2, cx - pad), half * 2), CornerRadius(half))
        val rad = (9.5f + 3f * l).dp.toPx()
        drawCircle(Color(0x33000000), rad + 1.dp.toPx(), Offset(cx, cy + 1.5.dp.toPx()))
        drawCircle(Color.White, rad, Offset(cx, cy))
        drawCircle(look.accent, rad - 1.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))
    }
}

/** A chevron in a 40dp circle (move up / down): accent when it can move, grey when it cannot. */
@Composable
fun MoveButton(up: Boolean, enabled: Boolean, label: String, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.size(40.dp).semantics { contentDescription = label }.pressable(Press.ICON, if (enabled) onClick else null)) {
        Icon(BIcon.CHEVRON_UP, if (enabled) look.accent else look.text3, Modifier.size(40.dp).rotate(if (up) 0f else 180f), size = 18f)
    }
}
