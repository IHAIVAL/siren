package com.example.foldable.transition

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.foldable.R
import kotlin.math.roundToInt

enum class NavTab(@StringRes val label: Int) {
    NOW_PLAYING(R.string.tab_now_playing),
    QUEUE(R.string.tab_queue),
    LIBRARY(R.string.tab_library),
}

/**
 * One navigation for every layout: a bottom bar when [rail] is 0, a side rail when it is 1. The same item
 * composables glide between the two arrangements, so the selected tab (kept by the caller with rememberSaveable)
 * and the items' state survive every fold.
 */
@Composable
fun MorphingNavigation(rail: () -> Float, selected: NavTab, onSelect: (NavTab) -> Unit, modifier: Modifier = Modifier) {
    Layout(
        content = { NavTab.entries.forEach { NavItem(it, it == selected) { onSelect(it) } } },
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color.Black.copy(alpha = 0.38f)),
    ) { measurables, constraints ->
        val itemW = 76.dp.roundToPx()
        val itemH = 60.dp.roundToPx()
        val placeables = measurables.map { it.measure(Constraints.fixed(itemW, itemH)) }
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        layout(w, h) {
            val f = rail().coerceIn(0f, 1f)
            val n = placeables.size
            val barY = (h - itemH) / 2f
            val railTop = 24.dp.toPx()
            val railGap = 12.dp.toPx()
            placeables.forEachIndexed { i, p ->
                val barX = w / n.toFloat() * (i + 0.5f) - itemW / 2f
                val railX = (w - itemW) / 2f
                val railY = railTop + i * (itemH + railGap)
                p.place(lerp(barX, railX, f).roundToInt(), lerp(barY, railY, f).roundToInt())
            }
        }
    }
}

@Composable
private fun NavItem(tab: NavTab, selected: Boolean, onClick: () -> Unit) {
    val color = if (selected) Color.White else Color.White.copy(alpha = 0.6f)
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .padding(top = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Canvas(Modifier.size(20.dp)) { drawTabIcon(tab, color) }
        }
        Text(stringResource(tab.label), color = color, fontSize = 11.sp, maxLines = 1)
    }
}

private fun DrawScope.drawTabIcon(tab: NavTab, color: Color) {
    val w = size.width
    val h = size.height
    when (tab) {
        NavTab.NOW_PLAYING -> drawPath(Path().apply { moveTo(w * 0.2f, 0f); lineTo(w, h / 2); lineTo(w * 0.2f, h); close() }, color)
        NavTab.QUEUE -> for (i in 0..2) drawRoundRect(color, Offset(0f, h * (0.1f + i * 0.35f)), Size(w, h * 0.14f), CornerRadius(h * 0.07f))
        NavTab.LIBRARY -> {
            drawRoundRect(color.copy(alpha = color.alpha * 0.5f), Offset(w * 0.2f, 0f), Size(w * 0.8f, h * 0.8f), CornerRadius(w * 0.1f))
            drawRoundRect(color, Offset(0f, h * 0.2f), Size(w * 0.8f, h * 0.8f), CornerRadius(w * 0.1f))
        }
    }
}
