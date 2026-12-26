package com.oneuibook.siren.next.browse

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.lyrics.LyricsEdit
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.settings.providerName
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.SirenField
import com.oneuibook.siren.next.ui.put
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val TAG_EDIT_TEXT = "lyrics_edit_text"

/**
 * "가사 직접 입력·편집" (old LyricsEdit.show, a sheet as the link sheet): the text starts from the lyrics saved before, or
 * from what is shown; a template (one provider's lyrics), a .lrc / .txt file or the lyrics shown now can be loaded; the
 * line below the text says what would be saved. "이 곡에 저장" keeps them for the song over every source; "삭제" sends
 * the song back to automatic.
 */
@Composable
fun LyricsEditSheet(app: SirenApp, t: Track) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val link = app.lyricsLink
    val all by app.lyrics.lyrics.collectAsState()
    val shown = (all[t.id] as? LyricsFor.Found)?.lyrics
    val field = remember(t.id) { TextFieldState() }
    // (its letters without the caret; the whole of a long text is read for the line under it only when a letter changes)
    val text by remember(t.id) { computedStateOf { field.text.toString() } }
    var begun by remember(t.id) { mutableStateOf(false) }
    var saved by remember(t.id) { mutableStateOf(false) }
    // (what was said of the text as it was then: a letter typed since, and the line is about the text again)
    var said by remember(t.id) { mutableStateOf<Pair<String, String>?>(null) }
    fun say(s: String) { said = text to s }
    var templates by remember(t.id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // (old: the saved lyrics first, else what is shown)
    LaunchedEffect(t.id) {
        val mine = withContext(Dispatchers.IO) { link.local(t) }
        saved = mine != null
        if (!begun && text.isEmpty()) field.put(LyricsEdit.toText(mine ?: shown), end = false)
        begun = true
    }
    fun checkLine(s: String?): String {
        val c = LyricsEdit.check(s) ?: return ctx.getString(if (s.isNullOrBlank()) R.string.lyrics_edit_hint else R.string.lyrics_edit_empty)
        val base = ctx.getString(if (c.first) R.string.lyrics_edit_check_synced else R.string.lyrics_edit_check_plain, c.second)
        return if (c.third > 0) base + " · " + ctx.getString(R.string.lyrics_edit_check_trans, c.third) else base
    }
    fun put(s: String) { field.put(s, end = false); said = null }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val s = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)?.use { ins -> LyricsEdit.decode(ins.readBytes()) } }.getOrNull()
            }
            if (s.isNullOrBlank()) say(ctx.getString(R.string.action_failed)) else put(s.trim())
        }
    }
    Sheet(key = "lyrics_edit:" + t.id.value, title = stringResource(R.string.lyrics_edit), subtitle = listOf(t.title, t.artist).filter { it.isNotEmpty() }.joinToString(" · "),
        art = t.artUrl, onClose = { app.editing = null }, wide = true) { dismiss ->
        Pills(listOfNotNull(
            AskButton(stringResource(R.string.lyrics_edit_template), BIcon.LYRICS) { templates = !templates },
            AskButton(stringResource(R.string.lyrics_edit_file), BIcon.STORAGE) { file.launch(arrayOf("*/*")) },
            if (shown != null && shown.lines.isNotEmpty()) AskButton(stringResource(R.string.lyrics_edit_current), BIcon.CLOCK) { put(LyricsEdit.toText(shown)) } else null))
        if (templates) for (id in LyricsEdit.TEMPLATES) {
            val name = providerName(id)
            SheetRow(name, BIcon.LYRICS) {
                templates = false
                say(ctx.getString(R.string.lyrics_edit_loading, name))
                scope.launch {
                    val r = withContext(Dispatchers.IO) { link.template(t, id) }
                    if (r == null) say(ctx.getString(R.string.lyrics_edit_none, name))
                    else { put(LyricsEdit.toText(r)); say(ctx.getString(R.string.lyrics_edit_loaded, name, r.lines.size)) }
                }
            }
        }
        fun save() {
            val raw = text
            if (LyricsEdit.parse(raw) == null) { say(ctx.getString(R.string.lyrics_edit_empty)); return }
            val label = ctx.getString(R.string.lyrics_local_label)
            scope.launch {
                val ok = withContext(Dispatchers.IO) { link.saveLocal(t, raw, label) }
                app.browse.menu.say(if (ok) R.string.lyrics_edit_saved else R.string.action_failed)
                if (ok) dismiss()
            }
        }
        val label = stringResource(R.string.lyrics_edit_label)
        val hint = stringResource(R.string.lyrics_edit_hint)
        val line = said?.takeIf { it.first == text }?.second ?: checkLine(text)
        val desk = LocalDesk.current
        if (desk != null) {
            desk.AskText(field, label, hint, Modifier.testTag(TAG_EDIT_TEXT), ::save)
            desk.AskLine(line, Modifier, true)
        } else {
            SirenField(field, label, Modifier.padding(horizontal = 16.dp, vertical = 4.dp).testTag(TAG_EDIT_TEXT),
                hint = hint, lines = TextFieldLineLimits.MultiLine(), least = 180.dp, most = 320.dp, size = 14.sp)
            BasicText(line, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
        }
        Ends(listOfNotNull(
            AskButton(stringResource(R.string.lyrics_edit_save), BIcon.DOWNLOAD, main = true, onClick = ::save),
            if (saved) AskButton(stringResource(R.string.lyrics_edit_delete), BIcon.CLOSE) {
                scope.launch {
                    withContext(Dispatchers.IO) { link.backToAutomatic(t) }
                    app.browse.menu.say(R.string.lyrics_edit_deleted)
                    dismiss()
                }
            } else null))
    }
}

/** What the text is filled from, over it. */
@Composable
private fun Pills(all: List<AskButton>) {
    LocalDesk.current?.let { it.AskButtons(all, foot = false); return }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp)) { for (b in all) Pill(b.label, b.onClick) }
}

/** What is done with the text, under it. */
@Composable
private fun Ends(all: List<AskButton>) {
    LocalDesk.current?.let { it.AskButtons(all, foot = true); return }
    for (b in all) SheetRow(b.label, b.icon, onClick = b.onClick)
}

@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    val look = LocalLook.current
    BasicText(label, Modifier.padding(4.dp).background(look.chip, RoundedCornerShape(16.dp)).pressable(Press.BUTTON, onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
}
