package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AccountButton
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.look.frosted
import com.oneuibook.siren.next.ui.FieldFocus
import com.oneuibook.siren.next.ui.SearchField
import com.oneuibook.siren.next.ui.rememberFieldMotion
import com.oneuibook.siren.next.ui.scopeLabel
import dev.chrisbanes.haze.HazeState

internal val SHAPE = RoundedCornerShape(26.dp)

@Composable
internal fun chosen(on: Boolean): Color = LocalLook.current.let { if (on) it.accent.copy(alpha = if (it.dark) 0.24f else 0.14f) else it.text.copy(alpha = 0.08f) }

@Composable
internal fun RowButton(icon: BIcon, label: String, on: Boolean, enabled: Boolean = true, flip: Boolean = false, plain: Boolean = false, size: Float = 44f, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(Modifier.size(size.dp).pressable(Press.ICON, if (enabled) onClick else null, label).then(if (plain) Modifier else Modifier.background(chosen(on), CircleShape)).lit(CircleShape, enabled), contentAlignment = Alignment.Center) {
        Icon(icon, if (on) look.accent else if (enabled) look.text else look.text3, Modifier.size(24.dp).graphicsLayer { scaleX = if (flip) -1f else 1f }, size = 22f)
    }
}

/** Lit while the mouse is over it; a finger never is. */
@Composable
internal fun Modifier.lit(shape: Shape, on: Boolean = true): Modifier {
    if (!on) return this
    val src = remember { MutableInteractionSource() }
    val over by src.collectIsHoveredAsState()
    return hoverable(src).then(if (over) Modifier.background(LocalLook.current.text.copy(alpha = 0.07f), shape) else Modifier)
}

/** What lies over the pages is outside the account card too: pressed while the card is open, it only closes that. */
@Composable
internal fun BoxScope.CloseAccount(m: BrowseModel) {
    if (m.accountOpen) Box(Modifier.matchParentSize().clickable(remember { MutableInteractionSource() }, null) { m.accountOpen = false })
}

/** The playing cover's two colours for the window's glass; null: nothing plays. */
@Composable
internal fun rememberGlow(app: PcApp): List<Int>? {
    val s = app.store.state.collectAsState()
    val glow by remember(s) { derivedStateOf { if (s.value.track != null) s.value.palette.glow.take(2) else null } }
    return glow
}

/** The row over the pages: back and forward, home and explore, the search field, the account (settings are in it). */
@Composable
internal fun PlacesRow(app: PcApp, layout: PcLayout, w: Float, back: HazeState, modifier: Modifier) {
    val m = app.browse
    val look = LocalLook.current
    val glow = rememberGlow(app)
    val searching = m.tab == Tab.SEARCH
    val slim = w < PcLayout.FIELD_FROM
    val focus = remember { FocusRequester() }
    val focused = LocalFocusManager.current
    val typing = remember { FieldFocus() }
    val has by remember(m) { derivedStateOf { m.search.text.isNotEmpty() } }
    val motion = rememberFieldMotion(m.search, { typing.on }, { has })
    // (asks from before the row was there are not its own)
    val before = remember { layout.searchAsked }
    LaunchedEffect(layout.searchAsked) { if (layout.searchAsked != before) runCatching { focus.requestFocus() } }
    // (left by a place or by back: the keys go to the player again)
    LaunchedEffect(searching) { if (!searching) focused.clearFocus() }
    Box(modifier.padding(start = 4.dp, top = PcLayout.GAP.dp, end = PcLayout.GAP.dp).fillMaxWidth().height(PcLayout.ROW.dp).testTag(TAG_ROW)
        .frosted(back, SHAPE, look.dark, wash = glow)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RowButton(BIcon.BACK, "back", false, enabled = app.trail.hasBack || m.stack().isNotEmpty() || searching, plain = true) { BackStack.back() }
            RowButton(BIcon.BACK, "forward", false, enabled = app.trail.hasForward, flip = true, plain = true) { app.trail.forward() }
            Spacer(Modifier.width(4.dp))
            if (!slim || !searching) for (k in listOf(NavTabs.HOME, NavTabs.EXPLORE)) {
                RowButton(NavTabs.icon(k, m.mode), stringResource(NavTabs.label(k, m.mode)), NavTabs.tabOf(k) == m.tab) { m.go(k) }
                Spacer(Modifier.width(8.dp))
            }
            if (slim && !searching) {
                RowButton(BIcon.SEARCH, stringResource(R.string.search), false) { layout.search(m) }
                Spacer(Modifier.weight(1f))
            } else Row(Modifier.weight(1f).height(44.dp).background(look.text.copy(alpha = 0.08f), CircleShape).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.SEARCH, look.text2, Modifier.size(20.dp))
                SearchField(m.search, scopeLabel(m.search.scope(m.mode)), motion, typing, look.dark, look.accent, {}, Modifier.padding(start = 10.dp).weight(1f).height(44.dp).focusRequester(focus)
                    .onFocusChanged { if (it.isFocused && m.tab != Tab.SEARCH) m.select(Tab.SEARCH) }.testTag(TAG_SEARCH))
                if (searching) Box(Modifier.size(40.dp).pressable(Press.ICON, { m.closeSearch() }, "close"), contentAlignment = Alignment.Center) { Icon(BIcon.CLOSE, look.text2, Modifier.size(20.dp), size = 18f) }
                else BasicText("Ctrl K", Modifier.padding(end = 10.dp), style = TextStyle(fontSize = 11.sp, color = look.text2))
            }
            Spacer(Modifier.width(10.dp))
            AccountButton(m)
        }
        CloseAccount(m)
    }
}

internal const val TAG_ROW = "pc_places"
internal const val TAG_SEARCH = "pc_search"
