package com.oneuibook.siren.next.settings

import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.output.AudioInfo
import com.oneuibook.siren.next.output.SignalPath
import com.oneuibook.siren.next.output.WiredLossless
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source

/** The on-device player hears a sound setting at once (balance, ReplayGain, gapless, crossfade). */
internal fun soundChanged(c: android.content.Context) {
    val app = c.applicationContext as? SirenApp ?: return
    runCatching { app.soundAgain() }
}

/**
 * Settings > 소리 (old Settings.BitPerfectAssistPage, user 12-01 "비트퍼펙트 보정 기능 빼지?"; PORT_PLAN P2 2.8): the audio
 * signal path (source → processing → output), the phone's equalizer and the fine-tuning page, the quality line's
 * rainbow. Bit-perfect output is not ported (user 12-06 Q2): processing is always the system's own output.
 */
@Composable
fun SoundSettings(m: BrowseModel) {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    val app = ctx.applicationContext as? SirenApp
    var tick by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        app?.routes?.read()
        AudioInfo.init(ctx, force = true) { tick++ }
        tick++
    }
    // (3.7.4: the output the sound really goes to, followed; it was guessed from what is connected)
    val now = app?.routes?.now?.collectAsState()?.value
    val spec = remember(tick, now) { AudioInfo.current(ctx, now?.current) }
    Group(stringResource(R.string.bpa_signal_path)) {
        PathCard(spec)
        GroupSeparator()
        GroupRow(stringResource(R.string.sig_check), BIcon.CHECK, onClick = { m.open(Route.Settings("signal_path")) })
    }
    // (the link's codec is read only with "Nearby devices"; asked here only, when the row is tapped)
    if (spec.isBt && !AudioInfo.btAllowed(ctx)) {
        Group(null) {
            GroupRow(stringResource(R.string.bt_codec_show), BIcon.HEADPHONES, onClick = { runCatching { ask.launch(com.oneuibook.siren.next.output.SystemRoutes.PERMISSIONS) } })
        }
        Caption(stringResource(R.string.bt_codec_note))
    }
    LosslessGroup(m)
    YtmEvenGroup(m)
    WiredLosslessGroup()
    val off = offNow()
    Group(stringResource(R.string.bpa_categories)) {
        if (act != null && SystemEq.available(ctx)) {
            if (off != null) ValueRow(stringResource(R.string.eq_title), BIcon.WAVE, off) { SystemEq.open(act) }
            else GroupRow(stringResource(R.string.eq_title), BIcon.WAVE, stringResource(R.string.eq_system), { SystemEq.open(act) })
        }
        val on = (if (ReplayGain.on(m.prefs)) 1 else 0) + (if (LocalSound.balance(m.prefs) != 0) 1 else 0)
        if (off != null) ValueRow(stringResource(R.string.bpa_dsp_section), BIcon.SLIDERS, off) { m.open(Route.Settings("sound_dsp")) }
        else GroupRow(stringResource(R.string.bpa_dsp_section), BIcon.SLIDERS,
            if (on == 0) stringResource(R.string.glass_default) else stringResource(R.string.bpa_active_count, on), { m.open(Route.Settings("sound_dsp")) })
    }
    // (3.7.0 S1: the quality line's rainbow moved to 화면 꾸미기 > 플레이어 화면)
}

internal const val TAG_YTM_EVEN = "ytm_even"

/** YouTube Music's own evening out (docs/FULL_SPEC_PLAN.md A5): loud songs lowered by what YouTube says, off at first. */
@Composable
private fun YtmEvenGroup(m: BrowseModel) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(LocalSound.ytmEven(m.prefs)) }
    Group(null) {
        Box(Modifier.testTag(TAG_YTM_EVEN)) {
            SoundToggle(BIcon.SLIDERS, stringResource(R.string.ytm_even), on, stringResource(R.string.ytm_even_note)) { on = it; m.prefs.edit().putBoolean(LocalSound.PREF_YTM_EVEN, it).apply(); soundChanged(ctx) }
        }
    }
}

/** 유선 무손실 (docs/WIRED_LOSSLESS_PLAN.md 13.3): the switch, off at first; not to be had before Android 14. */
@Composable
private fun WiredLosslessGroup() {
    val old = Build.VERSION.SDK_INT < SignalPath.ANDROID_14
    val state by WiredLossless.state.collectAsState()
    Group(null) {
        if (old) Box(Modifier.testTag("wired_lossless").alpha(0.45f)) { GroupRow(stringResource(R.string.wired_lossless), BIcon.HEADPHONES, stringResource(R.string.wired_lossless_old), trailing = {}) }
        else Box(Modifier.testTag("wired_lossless")) { Toggle(BIcon.HEADPHONES, stringResource(R.string.wired_lossless), state.on) { WiredLossless.set(it) } }
    }
    Caption(stringResource(if (state.spotify) R.string.wired_lossless_note_spotify else R.string.wired_lossless_note))
}

/** What the rows say that change nothing while 유선 무손실 has a USB device; null: they are as ever. Their settings are kept. */
@Composable
private fun offNow(): String? {
    val state by WiredLossless.state.collectAsState()
    return if (state.on && state.usb) stringResource(R.string.wired_lossless_off_now) else null
}

/** A row with [value] in grey at its right that opens something all the same. */
@Composable
private fun ValueRow(title: String, icon: BIcon, value: String, note: String? = null, onClick: (() -> Unit)? = null) {
    val look = LocalLook.current
    GroupRow(title, icon, note, onClick) { BasicText(value, Modifier.padding(start = 8.dp), style = TextStyle(fontSize = 15.sp, color = look.text2)) }
}

/** A switch's row, [note] under its title. */
@Composable
private fun SoundToggle(icon: BIcon, title: String, on: Boolean, note: String?, onChange: (Boolean) -> Unit) =
    GroupRow(title, icon, note) { OneUiSwitch(on, onChange = onChange) }

/** Source → processing → output, as the old card (dots in the step's colour, a thin line between). */
@Composable
private fun PathCard(spec: AudioInfo.OutputSpec) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val app = ctx.applicationContext as? SirenApp
    val st = app?.store?.state?.collectAsState()?.value
    val local = st?.track?.id?.source?.phonePlayer == true
    val src = when {
        st?.track == null -> stringResource(R.string.this_device)
        local -> Quality.of(st)?.steps()?.first() ?: stringResource(R.string.source_local)
        else -> "Spotify"
    }
    val remote = st?.output?.remote == true
    val outName = if (remote) st?.output?.name.orEmpty() else spec.deviceName.ifEmpty { stringResource(R.string.this_device) }
    // (유선 무손실: what was measured, for a USB device's rate is not the phone's general one)
    val wired by WiredLossless.state.collectAsState()
    val opened = wired.opened?.takeIf { wired.acting && wired.there && !remote }
    val outFmt = if (remote) "" else if (opened != null) SignalPath.opened(opened, " / ") else spec.formatLine(" " + stringResource(R.string.badge_est))
    // (old tier colours: one of 24 bit / 96 kHz gold, both blue)
    val tier = (if (spec.bits > 16) 1 else 0) + (if (spec.khz >= 96f) 1 else 0)
    val engine = when (tier) { 2 -> Color(0xFF38BDF8); 1 -> Color(0xFFD4A017); else -> look.accent }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).testTag("signal_path")) {
        Step(BIcon.NOTE, look.text2, stringResource(R.string.bpa_step_source), src)
        Connector()
        Step(BIcon.WAVE, engine, stringResource(R.string.bpa_step_engine),
            stringResource(if (opened != null && wired.plain && (local || !wired.evened)) R.string.wired_lossless_through else R.string.bpa_proc_default))
        Connector()
        Step(if (spec.external || remote) BIcon.HEADPHONES else BIcon.DEVICE, look.accent, stringResource(R.string.bpa_step_output),
            if (outFmt.isEmpty()) outName else "$outName · $outFmt")
    }
}

/** One step: its dot, [tag] over [value]; [said] at the right of the tag in the dot's colour, [note] under the value. */
@Composable
internal fun Step(icon: BIcon, color: Color, tag: String, value: String, said: String = "", note: String = "") {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(color.copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, color, Modifier.size(17.dp), size = 15f)
        }
        Column(Modifier.padding(start = 11.dp).weight(1f)) {
            if (tag.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(tag, Modifier.weight(1f), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
                if (said.isNotEmpty()) BasicText(said, Modifier.padding(start = 8.dp), style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = color))
            }
            BasicText(value, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text))
            if (note.isNotEmpty()) BasicText(note, Modifier.padding(top = 1.dp), style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = look.text2))
        }
    }
}

@Composable
internal fun Connector() {
    val look = LocalLook.current
    Box(Modifier.padding(start = 14.dp, top = 2.dp, bottom = 2.dp).width(2.dp).height(10.dp).background(look.separator))
}

/** Settings > 소리 > 사운드 세부 조정 (old BitPerfectDspPage): ReplayGain and the left / right balance. */
@Composable
fun SoundDspSettings(m: BrowseModel) {
    val ctx = LocalContext.current
    val off = offNow()
    Group(stringResource(R.string.bpa_dsp_section)) {
        var rg by remember { mutableStateOf(ReplayGain.on(m.prefs)) }
        SoundToggle(BIcon.WAVE, stringResource(R.string.bpa_replaygain), rg, off) { rg = it; m.prefs.edit().putBoolean(ReplayGain.PREF, it).apply(); soundChanged(ctx) }
        var bal by remember { mutableIntStateOf(LocalSound.balance(m.prefs)) }
        ValueRow(stringResource(R.string.bpa_balance), BIcon.SLIDERS, balanceText(bal), off)
        OneUiSlider((bal + 100) / 200f, 20, Modifier.padding(horizontal = 4.dp).testTag("balance"), name = stringResource(R.string.bpa_balance)) { x ->
            bal = LocalSound.balanceOf(x)
            m.prefs.edit().putInt(LocalSound.PREF_BALANCE, bal).apply()
            soundChanged(ctx)
        }
    }
}

@Composable
private fun balanceText(b: Int): String = when {
    b == 0 -> stringResource(R.string.bpa_balance_center)
    b < 0 -> "L ${-b}%"
    else -> "R $b%"
}

/**
 * Settings > 재생 > 듣기, the sound rows (old PlaybackPage.listeningRows, F1): crossfade 0–12 s, gapless, the pause /
 * play fade, ReplayGain with per song / per album.
 */
@Composable
fun ListeningSoundRows(m: BrowseModel) {
    val ctx = LocalContext.current
    val off = offNow()
    var xf by remember { mutableIntStateOf(m.prefs.getInt(LocalSound.PREF_XFADE, 0).coerceIn(0, LocalSound.XFADE_MAX_S)) }
    ValueRow(stringResource(R.string.crossfade), BIcon.WAVE, if (xf <= 0) stringResource(R.string.eq_state_off) else stringResource(R.string.crossfade_s, xf), off)
    OneUiSlider(xf / LocalSound.XFADE_MAX_S.toFloat(), LocalSound.XFADE_MAX_S, Modifier.padding(horizontal = 4.dp).testTag("crossfade"), name = stringResource(R.string.crossfade)) { v ->
        xf = Math.round(v * LocalSound.XFADE_MAX_S)
        m.prefs.edit().putInt(LocalSound.PREF_XFADE, xf).apply()
        soundChanged(ctx)
    }
    var gapless by remember { mutableStateOf(m.prefs.getBoolean(LocalSound.PREF_GAPLESS, true)) }
    Toggle(BIcon.INFINITY, stringResource(R.string.gapless), gapless) { gapless = it; m.prefs.edit().putBoolean(LocalSound.PREF_GAPLESS, it).apply(); soundChanged(ctx) }
    var fade by remember { mutableStateOf(m.prefs.getBoolean(LocalSound.PREF_FADE_PAUSE, false)) }
    SoundToggle(BIcon.PLAY, stringResource(R.string.fade_pause), fade, off) { fade = it; m.prefs.edit().putBoolean(LocalSound.PREF_FADE_PAUSE, it).apply() }
    // (the same switch as the fine-tuning page's, with per song / per album under it while it is on)
    var rg by remember { mutableStateOf(ReplayGain.on(m.prefs)) }
    SoundToggle(BIcon.SLIDERS, stringResource(R.string.bpa_replaygain), rg, off) { rg = it; m.prefs.edit().putBoolean(ReplayGain.PREF, it).apply(); soundChanged(ctx) }
    if (rg) {
        var mode by remember { mutableStateOf(ReplayGain.mode(m.prefs)) }
        listOf(ReplayGain.MODE_TRACK to R.string.rg_mode_track, ReplayGain.MODE_ALBUM to R.string.rg_mode_album).forEach { (k, name) ->
            GroupSeparator()
            Option(stringResource(name), mode == k) { mode = k; m.prefs.edit().putString(ReplayGain.PREF_MODE, k).apply(); soundChanged(ctx) }
        }
    }
}
