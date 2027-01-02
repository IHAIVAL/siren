package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.KeyName
import com.oneuibook.siren.next.desktop.design.MenuButton
import com.oneuibook.siren.next.desktop.design.PanelButton
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.named
import com.oneuibook.siren.next.desktop.frame.FrameSize
import com.oneuibook.siren.next.desktop.frame.LocalWindowFrame
import com.oneuibook.siren.next.desktop.frame.kept
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.menuAnchor
import com.oneuibook.siren.next.ytm.YtmAuth

internal const val TAG_TOP = "pc_top"
internal const val TAG_SEARCH = "pc_search"
internal const val TAG_ACCOUNT = "pc_account"

/**
 * The window's upper row, in its title bar's place: the menu, back and forward, the search field, the account, the lyrics, the queue, the panel's switch. What
 * lies between them moves the window. [side]: how wide the left menu is, dp, whose edge the field begins at while it is [open] with its
 * names (0 to 1); [menu]: ☰ pressed.
 */
@Composable
internal fun TopRow(p: Player, side: () -> Float, open: () -> Float, full: Boolean, menu: () -> Unit) {
    val app = p.app
    val shell = p.shell
    val look = LocalLook.current
    val trail = app.trail
    Row(Modifier.fillMaxWidth().height(Sizes.TOP.dp).testTag(TAG_TOP), verticalAlignment = Alignment.CenterVertically) {
        @Composable fun ways() = Row(Modifier.kept()) {
            IconButton(BIcon.BACK, stringResource(R.string.a11y_back), ink = look.text, size = 16, enabled = trail.hasBack) { trail.back() }
            IconButton(BIcon.CHEVRON, stringResource(R.string.pc_forward), ink = look.text, size = 16, enabled = trail.hasForward) { trail.forward() }
        }
        // (over the menu's icons ☰ stands on their middle, and the two after it beside them)
        Layout({ MenuButton(stringResource(R.string.pc_menu), Modifier.kept(), menu); ways() }) { l, c ->
            val (one, two) = l.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
            val k = open()
            layout((maxOf(side(), Sizes.SIDE_FOLDED.toFloat()).dp + (two.width.toDp() + 8.dp) * (1f - k)).roundToPx(), maxOf(one.height, two.height)) {
                one.place(lerp(16.dp, 12.dp, k).roundToPx(), 0)
                two.place(lerp(Sizes.SIDE_FOLDED.dp, 20.dp + one.width.toDp(), k).roundToPx(), 0)
            }
        }
        Box(Modifier.weight(1f)) { if (!(System.getenv("AU") != null && app.browse.tab == com.oneuibook.siren.next.browse.Tab.SEARCH)) SearchField(app, shell, Modifier.widthIn(max = 380.dp).fillMaxWidth().kept()) }
        AccountFace(p, Modifier.padding(start = 12.dp).kept())
        Spacer(Modifier.width(6.dp))
        PanelTabs(shell, look.text, look.accent, Modifier.kept())
        PanelButton(shell.panel != null, stringResource(R.string.pc_panel), Modifier.kept()) { shell.panel() }
        // (the window's own three; over the whole screen the way out of it)
        val frame = LocalWindowFrame.current
        Spacer(Modifier.width(if (full) 46.dp else if (frame?.on == true) (6 + FrameSize.BUTTON * 3).dp else 12.dp))
    }
}

@Composable
private fun SearchField(app: PcApp, shell: ShellState, modifier: Modifier) {
    val m = app.browse
    val s = m.search
    val focus = remember { FocusRequester() }
    val clear = LocalFocusManager.current
    val mode = LocalInputModeManager.current
    LaunchedEffect(shell.searchAsked) { if (shell.searchAsked > 0) runCatching { if (m.tab != Tab.SEARCH) m.select(Tab.SEARCH); focus.requestFocus(); s.field.edit { selection = androidx.compose.ui.text.TextRange(0, length) } } }
    // (the keyboard is the page's again once the search is left)
    LaunchedEffect(m.tab) { if (m.tab != Tab.SEARCH) clear.clearFocus() }
    fun page() { if (m.tab != Tab.SEARCH) { shell.leave(); m.select(Tab.SEARCH) } }
    // (what is typed is searched for, and its page comes up with the first letter)
    LaunchedEffect(Unit) {
        var first = true
        snapshotFlow { s.field.text.toString() }.collect { now ->
            if (first) { first = false; return@collect }
            s.typed()
            if (now.isNotEmpty()) page()
        }
    }
    Field(s.field, stringResource(R.string.pc_search_hint), modifier.testTag(TAG_SEARCH), icon = BIcon.SEARCH, focus = focus, action = ImeAction.Search,
        // (Tab on its way through the window does not leave the page)
        focused = { if (it && mode.inputMode != InputMode.Keyboard) page() }, enter = { if (s.field.text.isNotEmpty()) page(); s.submit(); clear.clearFocus() }) {
        if (s.field.text.isEmpty()) KeyName("Ctrl K") else IconButton(BIcon.CLOSE, stringResource(R.string.search_clear), ink = look2(), size = 11, box = 24) { s.type("") }
    }
}

@Composable private fun look2() = LocalLook.current.text2

/** Whose music the pages show: the account's picture, or its source's sign. */
@Composable
private fun AccountFace(p: Player, modifier: Modifier) {
    val m = p.app.browse
    val look = LocalLook.current
    val profile by m.profile.collectAsState()
    val ytm by YtmAuth.account.collectAsState()
    fun face(s: Source?): String? = when (s) { Source.SPOTIFY -> profile?.image; Source.YTM -> ytm?.photo?.ifEmpty { null }; else -> null }
    val image = if (m.mode == BrowseMode.UNIFIED) PlayOrder.of(m.prefs).firstNotNullOfOrNull(::face) else face(m.mode.source)
    val name = stringResource(R.string.pc_account)
    Box(modifier.size(Sizes.CONTROL.dp).menuAnchor("account").testTag(TAG_ACCOUNT).hit(p.menus::account, name, Mark.ROUND).named(name), contentAlignment = Alignment.Center) {
        if (image != null) Art(image, Modifier.size(28.dp), CircleShape, px = 160, glyph = null)
        else Box(Modifier.size(28.dp).background(look.chip, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.PROFILE, look.text2, Modifier.size(16.dp)) }
    }
}
