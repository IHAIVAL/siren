package com.oneuibook.siren.next.desktop.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.ui.LocalMenus
import kotlinx.coroutines.launch

internal const val TAG_DIALOG = "pc_dialog"

/**
 * A question in the middle of the window, with the page dimmed behind it: what asks, picks from a list or takes a name. Esc, ✕ and a
 * press beside it close it. [rows] get the way to close it.
 */
@Composable
internal fun Dialog(key: String, title: String, subtitle: String, art: String?, onClose: () -> Unit, width: Int = 420, rows: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit) {
    val look = LocalLook.current
    val seen = remember(key) { Animatable(0f) }
    var closing by remember(key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val closed by rememberUpdatedState(onClose)
    LaunchedEffect(key) { seen.animateTo(1f, tween(120)) }
    // (the keyboard comes into it, and stays until it is shut)
    val here = remember { FocusRequester() }
    LaunchedEffect(key) { runCatching { here.requestFocus() } }
    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch { seen.animateTo(0f, tween(80)); closed() }
        }
    }
    BackHandler { dismiss() }
    val menus = LocalMenus.current
    DisposableEffect(menus) { menus?.let { it.sheets++ }; onDispose { menus?.let { it.sheets-- } } }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }.background(Color.Black.copy(alpha = if (look.dark) 0.5f else 0.32f)).hit(dismiss, mark = Mark.NONE))
        Column(Modifier.padding(24.dp).widthIn(max = width.dp).fillMaxWidth().heightIn(max = maxHeight - 96.dp).testTag(TAG_DIALOG).focusRequester(here).focusProperties { onExit = { if (!closing) cancelFocusChange() } }.focusGroup().graphicsLayer {
            alpha = seen.value
            val k = 0.98f + 0.02f * seen.value
            scaleX = k; scaleY = k
        }.floating(16, 32)
            // (a press on it stays with it)
            .hit({}, mark = Mark.NONE)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (art != null) Art(art, Modifier.padding(end = 14.dp).size(48.dp), RoundedCornerShape(8.dp), px = 160)
                Column(Modifier.weight(1f)) {
                    Words(title, ink(16f, look.text, STRONG), lines = 2)
                    if (subtitle.isNotEmpty()) Words(subtitle, ink(12.5f, look.text2), Modifier.padding(top = 2.dp), lines = 2)
                }
                IconButton(BIcon.CLOSE, stringResource(R.string.close), ink = look.text2, size = 12, onClick = dismiss)
            }
            val scroll = rememberScrollState()
            Box(Modifier.weight(1f, fill = false)) {
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(start = 10.dp, end = 10.dp, bottom = 14.dp)) { rows(dismiss) }
                Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) { DeskBar(scroll, Modifier.fillMaxHeight()) }
            }
        }
    }
}

/** A row of a dialog: an icon or a small picture, and its words. */
@Composable
internal fun DialogRow(title: String, icon: BIcon, art: String?, color: Color?, onClick: () -> Unit) {
    val look = LocalLook.current
    val fg = color ?: look.text
    Row(Modifier.fillMaxWidth().heightIn(min = Sizes.ITEM.dp).hit(onClick, mark = Mark.TABLE).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (art != null) Art(art, Modifier.padding(end = 12.dp).size(26.dp), RoundedCornerShape(5.dp), px = 160, glyph = BIcon.LIST)
        else Icon(icon, fg, Modifier.padding(start = 4.dp, end = 16.dp).size(17.dp))
        Words(title, ink(Sizes.BODY, fg), Modifier.weight(1f), lines = 3)
    }
}
