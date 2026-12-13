package com.oneuibook.siren.next.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.lyrics.MachineTranslate as MT

/**
 * Settings > Lyrics > "가사 번역" (old Settings.java's mt group): the engine (old pickEngine: off, on-device, DeepL,
 * Google, Papago; the list opens under the row instead of a dialog), the chosen engine's keys (old editSecret: kept in
 * [SecureVault], "설정됨" once saved; saving or removing one looks the lyrics up again), a line when this phone has no
 * on-device translation, and the note.
 */
@Composable
internal fun MachineTranslateSettings(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val p = m.prefs
    var tick by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    val device = stringResource(R.string.mt_engine_device)
    val off = stringResource(R.string.mt_engine_off)
    val gweb = stringResource(R.string.mt_engine_gweb)
    androidx.compose.runtime.key(tick) {
        val eng = MT.engine(p)
        Group(stringResource(R.string.mt_group)) {
            GroupRow(stringResource(R.string.mt_engine), BIcon.GLOBE, MT.engineName(eng, device, off, gweb), onClick = { picking = !picking })
            if (picking) for (e in MT.ENGINES) {
                GroupRow(MT.engineName(e, device, off, gweb), if (e == eng) BIcon.CHECK else null, onClick = {
                    picking = false
                    if (e != eng) { p.edit().putString(MT.PREF_ENGINE, e).apply(); a.lyricsChanged(true) }
                    tick++
                })
            }
            val keys = when (eng) {
                MT.DEEPL -> listOf(Triple("DeepL " + stringResource(R.string.mt_key), R.string.mt_key_help_deepl, MT.KEY_DEEPL))
                MT.GOOGLE -> listOf(Triple("Google " + stringResource(R.string.mt_key), R.string.mt_key_help_google, MT.KEY_GOOGLE))
                MT.PAPAGO -> listOf(Triple("Papago Client ID", R.string.mt_key_help_papago, MT.KEY_PAPAGO_ID),
                    Triple("Papago Client Secret", R.string.mt_key_help_papago, MT.KEY_PAPAGO_SECRET))
                else -> emptyList()
            }
            for ((title, help, k) in keys) {
                val has = SecureVault.has(p, k)
                GroupRow(title, BIcon.KEY, stringResource(if (has) R.string.key_set else R.string.not_set), onClick = { editing = if (editing == k) null else k })
                if (editing == k) {
                    var v by remember(k) { mutableStateOf("") }
                    BasicText(stringResource(help), Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp),
                        style = TextStyle(fontSize = 13.5.sp, color = LocalLook.current.text2))
                    SecretField(v, { v = it }, if (has) stringResource(R.string.key_set) else title)
                    KeyButtons(has,
                        remove = { SecureVault.remove(p, k); editing = null; a.lyricsChanged(true); tick++ },
                        cancel = { editing = null },
                        save = {
                            val t = v.trim()
                            if (t.isNotEmpty()) {
                                if (!SecureVault.put(p, k, t)) android.widget.Toast.makeText(ctx, R.string.action_failed, android.widget.Toast.LENGTH_SHORT).show()
                                editing = null; a.lyricsChanged(true); tick++
                            }
                        })
                }
            }
        }
        if (eng == MT.DEVICE && !remember { MT.deviceAvailable(ctx) }) Caption(stringResource(R.string.mt_device_unavailable))
        if (eng == MT.GWEB) Caption(stringResource(R.string.mt_gweb_note))
        Caption(stringResource(R.string.mt_note))
    }
}

/** A key's field (the Client ID field's look): dots, no suggestions. */
@Composable
private fun SecretField(value: String, onChange: (String) -> Unit, hint: String) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).background(look.chip, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        if (value.isEmpty()) BasicText(hint, style = TextStyle(fontSize = 15.sp, color = look.text3))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = look.text),
            cursorBrush = SolidColor(look.accent), visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password))
    }
}

@Composable
private fun KeyButtons(has: Boolean, remove: () -> Unit, cancel: () -> Unit, save: () -> Unit) {
    val look = LocalLook.current
    val st = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)) {
        if (has) BasicText(stringResource(R.string.key_remove), Modifier.pressable(Press.BUTTON, remove).padding(12.dp), style = st.copy(color = look.text2))
        Column(Modifier.weight(1f)) {}
        BasicText(stringResource(R.string.cancel), Modifier.pressable(Press.BUTTON, cancel).padding(12.dp), style = st.copy(color = look.text2))
        BasicText(stringResource(R.string.save), Modifier.pressable(Press.BUTTON, save).padding(12.dp), style = st.copy(color = look.accent))
    }
}
