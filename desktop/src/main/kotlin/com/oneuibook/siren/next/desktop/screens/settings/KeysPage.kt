package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.Shortcut
import com.oneuibook.siren.next.desktop.Zoom
import com.oneuibook.siren.next.desktop.design.KeyName
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.named

/** The page of every key ([Route.Settings]). */
internal const val KEYS = "keys"
internal const val TAG_KEY_ROW = "pc_key_row"

/** The row that opens it; the search of the settings finds it by what the keys do, too. */
internal fun keysRow(app: PcApp) = Setting.Own(R.string.pc_keys, R.string.pc_keys_note, *app.shortcuts.all.map { it.says }.toIntArray()) {
    SettingRow(stringResource(R.string.pc_keys), stringResource(R.string.pc_keys_note)) { WordButton(stringResource(R.string.pc_set_open)) { app.browse.open(Route.Settings(KEYS)) } }
}

@Composable
internal fun KeysPage(app: PcApp) = ScrollPage {
    val shown = app.shortcuts.all.filter { s -> s.keys.any { it.shown } }
    item(key = "title") { PageTitle(stringResource(R.string.pc_keys), stringResource(R.string.pc_keys_words)) }
    for (g in Shortcut.Group.entries) {
        item(key = g.name) { SettingHead(stringResource(g.title), Modifier.padding(horizontal = Sizes.EDGE.dp)) }
        for (s in shown) if (s.group == g) item { KeyRow(s) }
    }
}

@Composable
private fun KeyRow(s: Shortcut) = SettingRow(stringResource(s.says), modifier = Modifier.padding(horizontal = Sizes.EDGE.dp).widthIn(max = 720.dp).testTag(TAG_KEY_ROW)) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        for (k in s.keys) if (k.shown) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { for (w in k.words) KeyName(w, LocalLook.current.text) }
    }
}

/** 설정 > 테마와 색: how large everything in the window is. */
internal fun zoomRow(app: PcApp) = Setting.Own(R.string.pc_zoom, R.string.pc_zoom_note) {
    val look = LocalLook.current
    val now = app.zoom.now
    SettingRow(stringResource(R.string.pc_zoom), stringResource(R.string.pc_zoom_note)) {
        if (now != Zoom.USUAL) WordButton(stringResource(R.string.pc_zoom_usual), Modifier.padding(end = 8.dp)) { app.zoom.put(Zoom.USUAL) }
        Sign("−", stringResource(R.string.pc_key_smaller), now > Zoom.LEAST) { app.zoom.step(-1) }
        Words("$now %", ink(Sizes.BODY, look.text), Modifier.widthIn(min = 48.dp).padding(horizontal = 6.dp))
        Sign("+", stringResource(R.string.pc_key_larger), now < Zoom.MOST) { app.zoom.step(1) }
    }
}

@Composable
private fun Sign(sign: String, name: String, on: Boolean, onClick: () -> Unit) = Box(Modifier.size(Sizes.CONTROL.dp).hit(onClick, name, on = on).named(name), contentAlignment = Alignment.Center) {
    Words(sign, ink(18f, LocalLook.current.let { if (on) it.text else it.text3 }))
}
