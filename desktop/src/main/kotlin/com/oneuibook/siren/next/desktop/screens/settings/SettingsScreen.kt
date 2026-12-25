package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PLAIN
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.menuAnchor

internal const val TAG_SETTINGS = "pc_settings"
/** One of the parts at the left. */
internal const val TAG_SETTINGS_PART = "pc_settings_part"

/** The page in two panes: the parts with the search over them, and what is to be set in the picked one. [page]: where it was opened, [w]: dp wide. */
@Composable
internal fun SettingsScreen(app: PcApp, page: String, w: Float) {
    var part by rememberSaveable(page) { mutableStateOf(Part.of(page)) }
    val query = rememberTextFieldState()
    val look = LocalLook.current
    val all = remember(app, page) { settingsOf(app, page == "guide") }
    val asked = query.text.toString().trim()
    val shown = if (asked.isEmpty()) null else found(all, asked, app::getString)
    val pick = { p: Part -> part = p; query.clearText() }
    val narrow = w < TWO_PANES
    Row(Modifier.fillMaxSize().testTag(TAG_SETTINGS)) {
        if (!narrow) Column(Modifier.width(PARTS.dp).fillMaxHeight().padding(start = 14.dp, top = 18.dp)) {
            Words(stringResource(R.string.tab_settings), ink(22f, look.text, STRONG, -0.01f), Modifier.padding(start = 10.dp, bottom = 12.dp))
            Find(query, Modifier.fillMaxWidth())
            Column(Modifier.weight(1f).padding(top = 10.dp).verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) { for (p in Part.entries) PartItem(p, shown == null && p == part) { pick(p) } }
        }
        val list = key(part, asked.isEmpty()) { rememberLazyListState() }
        ScrollPage(list, modifier = Modifier.weight(1f)) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (narrow) {
                        PartMenu(part, pick)
                        Spacer(Modifier.weight(1f))
                        Find(query, Modifier.width(200.dp))
                    } else Words(if (shown == null) stringResource(part.title) else "“$asked”", ink(22f, look.text, STRONG, -0.01f))
                }
            }
            if (shown?.isEmpty() == true) item(key = "none") { Note(stringResource(R.string.pc_set_none, asked), Modifier.padding(horizontal = Sizes.EDGE.dp, vertical = 16.dp)) }
            for ((p, groups) in shown ?: mapOf(part to all.getValue(part))) item(key = p.name) {
                var turned by remember { mutableIntStateOf(0) }
                Column(Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp).widthIn(max = WIDEST.dp).fillMaxWidth()) {
                    for ((i, g) in groups.withIndex()) key(p, g.title, i) {
                        val title = if (shown != null && i == 0) listOfNotNull(p.title, g.title).distinct().map { stringResource(it) }.joinToString(" · ") else g.title?.let { stringResource(it) }
                        if (title != null) SettingHead(title) else Spacer(Modifier.height(if (i == 0) 8.dp else 14.dp))
                        for (s in g.all) key(s.name) { SettingLine(s, app.browse.prefs, turned) { turned++ } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Find(query: TextFieldState, modifier: Modifier) = Field(query, stringResource(R.string.pc_set_find), modifier, BIcon.SEARCH) {
    if (query.text.isNotEmpty()) IconButton(BIcon.CLOSE, stringResource(R.string.search_clear), ink = LocalLook.current.text2, size = 9, box = 22) { query.clearText() }
}

@Composable
private fun PartItem(p: Part, on: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(Sizes.ITEM.dp).testTag(TAG_SETTINGS_PART).hit(onClick, mark = Mark.TABLE).semantics { selected = on }.background(if (on) look.under else Color.Transparent, SquircleShape), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(3.dp, 16.dp).background(if (on) look.accent else Color.Transparent, RoundedCornerShape(2.dp)))
        Icon(p.icon, if (on) look.accent else look.text, Modifier.padding(start = 9.dp).size(17.dp))
        Words(stringResource(p.title), ink(Sizes.BODY, look.text, if (on) STRONG else PLAIN), Modifier.padding(start = 12.dp, end = 8.dp))
    }
}

/** The parts where they have no room of their own: a menu under the name of the one that is there. */
@Composable
private fun PartMenu(now: Part, pick: (Part) -> Unit) {
    val look = LocalLook.current
    val menus = LocalMenus.current ?: return
    val names = Part.entries.map { stringResource(it.title) }
    Row(Modifier.height(Sizes.CONTROL.dp).menuAnchor(MENU).hit({ menus.pop(Part.entries.mapIndexed { i, p -> MenuEntry(names[i], checked = p == now, checkable = true) { pick(p) } }, anchor = menus.anchor(MENU)) }, mark = Mark.BUTTON)
        .background(look.soft, SquircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(names[now.ordinal], ink(Sizes.BODY, look.text, STRONG))
        Chevron(look.text2, Modifier.padding(start = 8.dp))
    }
}

private const val MENU = "pc_settings_parts"
private const val PARTS = 208
/** dp of the page from where on both panes stand beside each other, and how wide the right one's rows get. */
private const val TWO_PANES = 680f
private const val WIDEST = 760
