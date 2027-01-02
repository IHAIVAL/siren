package com.oneuibook.siren.next.settings

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.ui.LyricsStyle
import kotlinx.coroutines.launch

internal const val TAG_TEXT_SAMPLE = "text_sample"

/**
 * Settings > 화면 꾸미기 > 글자 (user 12-26 "폰트 커스텀 등등 소소한것도 추가"): the app's font, the letters' size, and the lyrics'
 * font, thickness and small lines ([Fonts]), over two lines written with them.
 */
@Composable
internal fun TextSettings(m: BrowseModel) {
    val p = m.prefs
    Sample()
    FontChoice(m, Fonts.Slot.APP, R.string.font_app)
    Group(stringResource(R.string.text_scale)) {
        // (set as the finger leaves it: the page itself grows with it, and would slip away under the finger)
        key(Fonts.scale) {
            var now by remember { mutableIntStateOf(Fonts.scale) }
            GroupRow(stringResource(R.string.text_scale), BIcon.NOTE, "$now%")
            val span = Fonts.SCALE_MAX - Fonts.SCALE_MIN
            OneUiSlider((now - Fonts.SCALE_MIN) / span.toFloat(), span / Fonts.SCALE_STEP, Modifier.padding(horizontal = 4.dp),
                onDone = { Fonts.setScale(p, now) }, name = stringResource(R.string.text_scale)) { now = Fonts.SCALE_MIN + Math.round(it * span) }
        }
    }
    Caption(stringResource(R.string.text_scale_note))
    FontChoice(m, Fonts.Slot.LYRICS, R.string.font_lyrics)
    Group(stringResource(R.string.lyrics_weight)) {
        listOf(R.string.weight_regular, R.string.weight_bold, R.string.weight_heavy).forEachIndexed { i, name ->
            if (i > 0) GroupSeparator()
            val w = Fonts.Weight.entries[i]
            Option(stringResource(name), Fonts.weight == w) { Fonts.setWeight(p, w) }
        }
    }
    Group(stringResource(R.string.lyrics_caption)) {
        listOf(R.string.size_small, R.string.size_normal, R.string.size_large).forEachIndexed { i, name ->
            if (i > 0) GroupSeparator()
            val c = Fonts.Caption.entries[i]
            Option(stringResource(name), Fonts.caption == c) { Fonts.setCaption(p, c) }
        }
    }
    Group(null) { GroupRow(stringResource(R.string.lyrics_size), BIcon.LYRICS, onClick = { m.open(Route.Settings("lyrics")) }) }
    Group(null) { GroupRow(stringResource(R.string.reset_default), BIcon.REPEAT, onClick = if (Fonts.asAtFirst) null else ({ Fonts.reset(p) })) }
}

/** A song's row as the pages have it, and a line of lyrics with its translation. */
@Composable
private fun Sample() {
    val look = LocalLook.current
    Group(null) {
        Column(Modifier.fillMaxWidth().testTag(TAG_TEXT_SAMPLE).padding(horizontal = 22.dp, vertical = 12.dp)) {
            BasicText("밤의 노래 Night Song 夜の歌", style = TextStyle(fontSize = 16.5.sp, fontWeight = FontWeight.Medium, color = look.text))
            BasicText("Siren · 3:25", Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 14.sp, color = look.text2))
            OwnSizes {
                val s = LyricsStyle.ofSp(24f)
                BasicText("오늘 밤 sing along 歌おう", Modifier.padding(top = 14.dp), style = TextStyle(fontSize = s.lineSp.sp, fontWeight = s.weight.line, fontFamily = s.font, color = look.text))
                BasicText("Let's sing tonight", Modifier.padding(top = 3.dp), style = TextStyle(fontSize = s.captionSp.sp, fontWeight = s.weight.line, fontFamily = s.font, color = look.text2))
            }
        }
    }
}

/** The fonts [slot] can be drawn in; the user's own file is asked for with the system's window. */
@Composable
private fun FontChoice(m: BrowseModel, slot: Fonts.Slot, title: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bad by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) scope.launch { bad = !Fonts.take(m.prefs, slot, nameOf(ctx, u)) { ctx.contentResolver.openInputStream(u) } }
    }
    val now = Fonts.choice(slot)
    fun set(v: String) { bad = false; Fonts.set(m.prefs, slot, v) }
    Group(stringResource(title)) {
        Option(stringResource(if (slot == Fonts.Slot.APP) R.string.font_system else R.string.font_same), now == slot.first) { set(slot.first) }
        if (FontsHere.serif) { GroupSeparator(); Option(stringResource(R.string.font_serif), now == Fonts.SERIF) { set(Fonts.SERIF) } }
        GroupSeparator()
        val own = now == Fonts.FILE
        GroupRow(stringResource(R.string.font_file), null, when {
            own && Fonts.gone(slot) -> stringResource(R.string.font_file_gone)
            own -> Fonts.fileName(slot) ?: stringResource(R.string.font_file_pick)
            else -> stringResource(R.string.font_file_pick)
        }, { bad = false; pick.launch(arrayOf("*/*")) }) {
            Box(Modifier.size(22.dp)) { if (own && !Fonts.gone(slot)) Icon(BIcon.CHECK, LocalLook.current.accent, Modifier.size(22.dp), size = 18f) }
        }
    }
    if (bad) Caption(stringResource(R.string.font_file_bad))
    if (Fonts.tall(slot)) Caption(stringResource(R.string.font_tall))
    if (slot == Fonts.Slot.APP) Caption(stringResource(R.string.font_note))
}

private fun nameOf(ctx: Context, u: Uri): String = runCatching {
    ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/').orEmpty()
