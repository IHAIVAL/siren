package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.oneuibook.siren.next.browse.StartPage
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.Picker
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.under
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.settings.FontFile
import com.oneuibook.siren.next.settings.Fonts
import com.oneuibook.siren.next.settings.FontsHere
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_FONT_LIST = "pc_font_list"

/** 설정 > 화면 > 글자: the phone's page of that name, with the fonts installed on this PC. */
internal fun textRows(app: PcApp): List<Settings> = listOf(
    Settings(R.string.set_text,
        Setting.Own(R.string.font_app, R.string.font_system_pc, R.string.font_installed, R.string.font_file, R.string.font_note) { FontRow(app, Fonts.Slot.APP, R.string.font_app) },
        Setting.Amount(R.string.text_scale, (Fonts.SCALE_MAX - Fonts.SCALE_MIN) / Fonts.SCALE_STEP, R.string.text_scale_note, now = { (Fonts.scale - Fonts.SCALE_MIN) / Fonts.SCALE_STEP },
            says = { "${Fonts.SCALE_MIN + it * Fonts.SCALE_STEP}%" }) { Fonts.setScale(app.prefs, Fonts.SCALE_MIN + it * Fonts.SCALE_STEP) },
        Setting.Own(R.string.font_lyrics, R.string.font_same, R.string.font_installed, R.string.font_file) { FontRow(app, Fonts.Slot.LYRICS, R.string.font_lyrics) },
        Setting.Choice(R.string.lyrics_weight, Fonts.Weight.entries.map { it.key }.zip(listOf(R.string.weight_regular, R.string.weight_bold, R.string.weight_heavy)), now = { Fonts.weight.key }) { Fonts.setWeight(app.prefs, Fonts.Weight.of(it)) },
        Setting.Choice(R.string.lyrics_caption, Fonts.Caption.entries.map { it.key }.zip(listOf(R.string.size_small, R.string.size_normal, R.string.size_large)), now = { Fonts.caption.key }) { Fonts.setCaption(app.prefs, Fonts.Caption.of(it)) }),
    Settings(null, Setting.Choice(R.string.start_page, listOf(StartPage.HOME.key to R.string.start_home, StartPage.LAST.key to R.string.start_last),
        now = { StartPage.of(app.prefs).takeIf { it == StartPage.LAST }?.key ?: StartPage.HOME.key }) { k -> StartPage.set(app.prefs, StartPage.entries.first { it.key == k }) }))

private const val PICK = "pick"

/** What [slot] is drawn in: as it was at first, one of this PC's fonts, or a file of the user's. */
@Composable
private fun FontRow(app: PcApp, slot: Fonts.Slot, title: Int) {
    val scope = rememberCoroutineScope()
    var bad by remember { mutableStateOf(false) }
    val now = Fonts.choice(slot)
    val own = now == Fonts.FILE
    val name = stringResource(title)
    val note = listOfNotNull(if (slot == Fonts.Slot.APP) stringResource(R.string.font_note) else null,
        if (bad) stringResource(R.string.font_file_bad) else if (Fonts.gone(slot)) stringResource(R.string.font_file_gone) else null,
        if (Fonts.tall(slot)) stringResource(R.string.font_tall) else null).joinToString("\n")
    val kind = stringResource(R.string.font_file_pick)
    val family = Fonts.family(now)
    SettingRow(name, note.ifEmpty { null }) {
        Picker(slot.key, listOfNotNull(slot.first to stringResource(if (slot == Fonts.Slot.APP) R.string.font_system_pc else R.string.font_same), family?.let { now to it },
            PICK to stringResource(R.string.font_installed) + "…", Fonts.FILE to (Fonts.fileName(slot)?.takeIf { own } ?: stringResource(R.string.font_file))), now) { k ->
            bad = false
            when (k) {
                PICK -> app.shell.fonts = slot
                Fonts.FILE -> scope.launch {
                    val f = withContext(Dispatchers.IO) { runCatching { app.windows.open(name, kind, FontFile.KINDS) }.getOrNull() }?.firstOrNull() ?: return@launch
                    bad = !Fonts.take(app.prefs, slot, f.name) { f.inputStream() }
                }
                else -> Fonts.set(app.prefs, slot, k)
            }
        }
    }
}

/** This PC's fonts by name, to look through and pick from; at the top a line written in the one that is picked. */
@Composable
internal fun FontDialog(app: PcApp, slot: Fonts.Slot) =
    Dialog("font:$slot", stringResource(if (slot == Fonts.Slot.APP) R.string.font_app else R.string.font_lyrics), "", null, { app.shell.fonts = null }) {
        val look = LocalLook.current
        val names = remember { FontsHere.names() }
        val query = rememberTextFieldState()
        val asked = query.text.toString().trim()
        val shown = remember(names, asked) { names.filter { it.contains(asked, ignoreCase = true) } }
        val now = Fonts.family(Fonts.choice(slot))
        val sample = ink(20f, look.text)
        Words("가나다 あいう Abc 123", if (slot == Fonts.Slot.LYRICS) sample.copy(fontFamily = Fonts.lyricsFont, fontWeight = Fonts.weight.line) else sample, Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
        Field(query, stringResource(R.string.font_installed), Modifier.fillMaxWidth().padding(horizontal = 10.dp), BIcon.SEARCH)
        val list = rememberLazyListState(maxOf(0, names.indexOf(now) - 3))
        LazyColumn(Modifier.fillMaxWidth().padding(top = 8.dp).height(360.dp).testTag(TAG_FONT_LIST).softEdges(list), list) {
            items(shown, key = { it }) { n ->
                Row(Modifier.fillMaxWidth().height(Sizes.ITEM.dp).hit({ Fonts.set(app.prefs, slot, Fonts.named(n)) }, mark = Mark.TABLE).semantics { selected = n == now }
                    .background(if (n == now) look.under else Color.Transparent, SquircleShape).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Words(n, ink(Sizes.BODY, look.text), Modifier.weight(1f))
                    if (n == now) Icon(BIcon.CHECK, look.accent, Modifier.size(15.dp)) else Spacer(Modifier.size(15.dp))
                }
            }
        }
        Box(Modifier.height(4.dp))
    }
