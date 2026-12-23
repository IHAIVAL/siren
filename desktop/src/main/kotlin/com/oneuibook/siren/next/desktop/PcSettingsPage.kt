package com.oneuibook.siren.next.desktop

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.AccountButton
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.PageFrame
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.sourceName
import com.oneuibook.siren.next.core.ffi.coreVersion
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.settings.AppPrefs
import com.oneuibook.siren.next.settings.DragOrder
import com.oneuibook.siren.next.settings.HomeRowsSetting
import com.oneuibook.siren.next.settings.OneUiSlider
import com.oneuibook.siren.next.settings.OneUiSwitch
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFallback
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection

/** 설정 on the PC, in the phone's look and words: music folders, Spotify's account and its first setup, theme, lyrics, this version. */
@Composable
fun PcSettingsPage(app: PcApp, page: String, padding: PaddingValues, root: Boolean) {
    val m = app.browse
    val title = stringResource(when (page) {
        "net" -> R.string.pc_folders
        "account" -> R.string.set_spotify_account
        "guide" -> R.string.guide_title
        "ytm_account" -> R.string.set_ytm_account
        "look_home" -> R.string.set_content
        "playback" -> R.string.set_playback
        "appearance" -> R.string.set_appearance
        "lyrics" -> R.string.set_lyrics
        "about" -> R.string.set_about
        "sound" -> R.string.sound_title
        "soloist" -> R.string.sol_title
        else -> R.string.tab_settings
    })
    PageFrame(title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
        item(key = page) {
            Column(Modifier.fillMaxWidth()) {
                when (page) {
                    "net" -> Folders(app)
                    "account" -> Account(app)
                    "guide" -> Guide(app)
                    "ytm_account" -> YtmAccount(app)
                    "look_home" -> HomeRowsSetting(m)
                    "playback" -> Playback(app)
                    "appearance" -> Appearance(app)
                    "lyrics" -> Lyrics(app)
                    "about" -> About(app)
                    "sound" -> Sound(app)
                    "soloist" -> SoloistPage(app)
                    else -> Main(app)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The folder's own name, without the way to it. */
private fun lastName(f: String) = f.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { f }

@Composable
private fun Main(app: PcApp) {
    val m = app.browse
    val scan by app.folders.scan.collectAsState()
    val profile by m.profile.collectAsState()
    fun go(p: String) = m.open(Route.Settings(p))
    Group(null) {
        GroupRow(stringResource(R.string.pc_folders), BIcon.STORAGE, songs(app, scan), { go("net") })
        GroupSeparator()
        GroupRow(stringResource(R.string.set_spotify_account), BIcon.SPOTIFY, profile?.name?.ifEmpty { null } ?: state(app), { go("account") })
        GroupSeparator()
        val ytm by YtmAuth.account.collectAsState()
        GroupRow(stringResource(R.string.set_ytm_account), BIcon.NOTE, ytm?.let { it.name.ifEmpty { stringResource(R.string.connected) } } ?: stringResource(R.string.not_connected), { go("ytm_account") })
    }
    Group(null) {
        GroupRow(stringResource(R.string.set_appearance), BIcon.APPEARANCE, onClick = { go("appearance") })
        GroupSeparator()
        GroupRow(stringResource(R.string.set_content), BIcon.CONTENT, onClick = { go("look_home") })
        GroupSeparator()
        GroupRow(stringResource(R.string.set_playback), BIcon.PLAY, onClick = { go("playback") })
        GroupSeparator()
        GroupRow(stringResource(R.string.sound_title), BIcon.HEADPHONES, onClick = { go("sound") })
        GroupSeparator()
        GroupRow(stringResource(R.string.set_lyrics), BIcon.LYRICS, onClick = { go("lyrics") })
    }
    Group(null) {
        var keep by remember { mutableStateOf(m.prefs.getBoolean(PcTray.KEEP, false)) }
        GroupRow(stringResource(R.string.pc_close_to_tray), BIcon.DEVICE) { OneUiSwitch(keep) { keep = it; m.prefs.edit().putBoolean(PcTray.KEEP, it).apply() } }
    }
    Caption(stringResource(R.string.pc_close_to_tray_note))
    Group(null) {
        var drags by remember { mutableStateOf(m.prefs.getBoolean(Touch.AS_FINGER, false)) }
        GroupRow(stringResource(R.string.pc_mouse_finger), BIcon.DEVICE) { OneUiSwitch(drags) { drags = it; m.prefs.edit().putBoolean(Touch.AS_FINGER, it).apply() } }
    }
    Caption(stringResource(R.string.pc_mouse_finger_note))
    val update by app.update.step.collectAsState()
    val newer = when (val u = update) { is PcUpdate.Step.Found -> u.release.version; is PcUpdate.Step.Ready -> u.version; else -> null }
    Group(null) { GroupRow(stringResource(R.string.set_about), BIcon.INFO, newer?.let { stringResource(R.string.upd_available, it) } ?: "Siren PC $VERSION", { go("about") }) }
}

// ---- the user's folders

@Composable
private fun songs(app: PcApp, scan: PcLibrary.Scan): String? {
    val lib by app.folders.state.collectAsState()
    val left = scan.unread
    return when {
        scan.folders.isEmpty() -> null
        left == null -> stringResource(R.string.pc_songs, lib.songs.size)
        left == 0 -> stringResource(R.string.pc_looking)
        else -> stringResource(R.string.pc_reading, left)
    }
}

@Composable
private fun Folders(app: PcApp) {
    val scan by app.folders.scan.collectAsState()
    if (scan.folders.isNotEmpty()) Group(null) {
        scan.folders.forEachIndexed { i, f ->
            if (i > 0) GroupSeparator()
            val name = lastName(f)
            GroupRow(name, BIcon.STORAGE, f.takeIf { it != name }) {
                // (a button of its own: a tap on the row while scrolling takes nothing off)
                Icon(BIcon.CLOSE, LocalLook.current.text3, Modifier.size(48.dp).pressable(Press.ICON, { app.folders.useFolders(app.folders.scan.value.folders - f) }), size = 16f)
            }
        }
    }
    Group(null) {
        GroupRow(stringResource(R.string.pc_folder_add), BIcon.PLUS, onClick = { app.addFolder() })
        if (scan.folders.isNotEmpty()) {
            GroupSeparator()
            GroupRow(stringResource(R.string.net_rescan), BIcon.DOWNLOAD, songs(app, scan), { app.folders.reload() })
        }
    }
    Caption(stringResource(R.string.pc_folders_note))
}

// ---- Spotify

@Composable
private fun state(app: PcApp): String = if (app.device.hifi) stringResource(if (app.soloist.step == SpotifySoloist.Step.READY) R.string.pc_spotify_state_ready else R.string.pc_spotify_state_connecting)
else stringResource(when (app.spotify.step) {
    SpotifyPc.Step.NO_ENGINE -> R.string.pc_no_webview
    SpotifyPc.Step.STARTING, SpotifyPc.Step.CONNECTING -> R.string.pc_spotify_state_connecting
    SpotifyPc.Step.SIGNED_OUT -> if (app.auth.loggedIn) R.string.pc_spotify_state_connecting else R.string.pc_spotify_state_none
    SpotifyPc.Step.SIGNING_IN -> R.string.pc_spotify_state_signing
    SpotifyPc.Step.READY, SpotifyPc.Step.RESTING -> R.string.pc_spotify_state_ready
})

@Composable
private fun Account(app: PcApp) {
    val m = app.browse
    val actions = remember { PcActions(app, {}) {} }
    val profile by m.profile.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    val signed = tick + m.refresh >= 0 && m.loggedIn()
    Group(stringResource(R.string.set_status)) {
        if (signed) {
            val plan = when (profile?.product) { "premium" -> "Premium"; null, "" -> null; else -> "Free" }
            GroupRow(profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected), BIcon.PROFILE, plan)
            GroupSeparator()
            GroupRow(stringResource(R.string.pc_this), BIcon.DEVICE, state(app))
            GroupSeparator()
            GroupRow(stringResource(R.string.reconnect), BIcon.LINK, onClick = { actions.login() })
            GroupSeparator()
            GroupRow(stringResource(R.string.logout), BIcon.LOGOUT, onClick = { m.logout(actions); tick++ })
        } else {
            GroupRow(stringResource(R.string.not_connected), BIcon.PROFILE, state(app))
            GroupSeparator()
            GroupRow(stringResource(R.string.connect_spotify), BIcon.LINK, onClick = { actions.login() })
        }
    }
    Group(stringResource(R.string.set_developer)) {
        GroupRow(stringResource(R.string.guide_open), BIcon.INFO, onClick = { m.open(Route.Settings("guide")) })
    }
    Group(null) {
        val said = app.label
        GroupRow(stringResource(R.string.pc_label), BIcon.WAVE, if (said == "") stringResource(R.string.pc_label_reading) else said, { app.tryLabel() })
    }
    Caption(stringResource(R.string.pc_label_note))
}

/** The phone's page of the YouTube Music account. */
@Composable
private fun YtmAccount(app: PcApp) {
    val account by YtmAuth.account.collectAsState()
    Group(stringResource(R.string.set_status)) {
        val signed = account
        if (signed != null) {
            GroupRow(signed.name.ifEmpty { null } ?: stringResource(R.string.connected), BIcon.PROFILE)
            GroupSeparator()
            if (app.ytmOver) {
                GroupRow(stringResource(R.string.ytm_signin), BIcon.LINK, stringResource(R.string.pc_ytm_over), { app.ytmSignIn() })
                GroupSeparator()
            }
            GroupRow(stringResource(R.string.logout), BIcon.LOGOUT, onClick = { app.ytmSignOut() })
        } else {
            GroupRow(stringResource(R.string.not_connected), BIcon.PROFILE)
            GroupSeparator()
            GroupRow(stringResource(R.string.ytm_signin), BIcon.LINK, onClick = { app.ytmSignIn() })
        }
    }
    Caption(stringResource(R.string.ytm_account_note))
}

private val CLIENT_ID = Regex("(?<![0-9A-Fa-f])[0-9A-Fa-f]{32}(?![0-9A-Fa-f])")

/** A Client ID in what was copied (words or an address around it are fine), or null. */
internal fun clientIdIn(text: String): String? = CLIENT_ID.find(text)?.value?.lowercase()

internal fun copy(text: String) = Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)

/** The phone's first setup (SetupGuidePage) without its web player's sign-in, which the PC does not use. */
@Composable
private fun Guide(app: PcApp) {
    val m = app.browse
    val actions = remember { PcActions(app, {}) {} }
    var tick by remember { mutableIntStateOf(0) }
    var typing by remember { mutableStateOf(false) }
    fun say(id: Int) = Toast.makeText(app, id, Toast.LENGTH_LONG).show()
    fun dashboard() { runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard"))) } }
    /** The Client ID in [text] is the one from now on; false: there is none in it. */
    fun take(text: String): Boolean {
        val id = clientIdIn(text) ?: run { say(R.string.guide_id_invalid); return false }
        if (app.auth.switchClient(id)) m.logout(actions)
        say(R.string.guide_id_saved)
        tick++
        return true
    }
    Caption(stringResource(R.string.guide_intro))
    Group(stringResource(R.string.guide_step1)) { GroupRow(stringResource(R.string.open_dashboard), BIcon.GLOBE, "developer.spotify.com", { dashboard() }) }
    Caption(stringResource(R.string.guide_step1_note))
    Group(stringResource(R.string.guide_step2)) { GroupRow("Redirect URI", BIcon.LINK, SpotifyAuth.REDIRECT, { copy(SpotifyAuth.REDIRECT); say(R.string.copied) }) }
    Caption(stringResource(R.string.guide_step2_note, SpotifyAuth.REDIRECT))
    Group(stringResource(R.string.guide_step3)) {
        val id = if (tick >= 0) app.auth.clientId else ""
        GroupRow("Client ID", BIcon.KEY, if (id.isEmpty()) stringResource(R.string.not_set) else if (id.length <= 8) id else id.take(4) + "…" + id.takeLast(4))
        GroupSeparator()
        GroupRow(stringResource(R.string.guide_paste), BIcon.DOWNLOAD, onClick = {
            val clip = runCatching { Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as? String }.getOrNull()?.trim()
            if (clip.isNullOrEmpty()) say(R.string.guide_clip_empty) else take(clip)
        })
        GroupSeparator()
        if (!typing) GroupRow(stringResource(R.string.guide_type), BIcon.KEY, onClick = { typing = true })
        else {
            var text by remember { mutableStateOf("") }
            Field(text, { text = it }, stringResource(R.string.save)) { if (text.isBlank() || take(text)) typing = false }
        }
    }
    Caption(stringResource(R.string.guide_step3_note))
    Group(stringResource(R.string.guide_step4)) {
        if (tick + m.refresh >= 0 && m.loggedIn()) GroupRow(stringResource(R.string.connected), BIcon.CHECK)
        else GroupRow(stringResource(R.string.connect_spotify), BIcon.LINK, if (app.auth.configured) null else stringResource(R.string.guide_need_id), {
            if (!app.auth.configured) say(R.string.guide_need_id) else actions.login()
        })
    }
    Caption(stringResource(R.string.guide_step4_note))
    Group(stringResource(R.string.guide_trouble)) { GroupRow(stringResource(R.string.open_dashboard), BIcon.GLOBE, onClick = { dashboard() }) }
    Caption(stringResource(R.string.guide_trouble_note, SpotifyAuth.REDIRECT))
}

/** A text to type in, with [done] beside it. */
@Composable
private fun Field(value: String, onChange: (String) -> Unit, done: String, onDone: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).background(look.chip, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = look.text), cursorBrush = SolidColor(look.accent))
        }
        BasicText(done, Modifier.padding(start = 8.dp).pressable(Press.BUTTON, onDone).padding(12.dp),
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}

// ---- how songs follow and sound

/** The phone's rows for it (SettingsPages.Playback, ListeningSoundRows), heard at once. */
@Composable
private fun Playback(app: PcApp) {
    val m = app.browse
    fun changed() { app.local.soundChanged(); app.local.queueChanged() }
    @Composable fun Switch(name: Int, icon: BIcon, key: String, default: Boolean, value: String? = null, then: () -> Unit = {}) {
        var on by remember { mutableStateOf(m.prefs.getBoolean(key, default)) }
        GroupRow(stringResource(name), icon, value) { OneUiSwitch(on) { on = it; m.prefs.edit().putBoolean(key, it).apply(); changed(); then() } }
    }
    Group(stringResource(R.string.play_order)) {
        DragOrder(PlayOrder.of(m.prefs).map { it.prefix }, name = { stringResource(sourceName(Source.ofPrefix(it)!!)) }, moved = { l -> PlayOrder.set(m.prefs, l.mapNotNull(Source::ofPrefix)) })
    }
    Caption(stringResource(R.string.play_order_note))
    Group(null) {
        Switch(R.string.fallback_mode, BIcon.REPEAT, YtmFallback.PREF, true, stringResource(if (YtmAuth.signedIn) R.string.fallback_mode_note else R.string.fallback_needs_ytm))
    }
    Group(stringResource(R.string.grp_listening)) {
        var seconds by remember { mutableIntStateOf(LocalSound.crossfadeMs(m.prefs) / 1000) }
        GroupRow(stringResource(R.string.crossfade), BIcon.WAVE, if (seconds <= 0) stringResource(R.string.eq_state_off) else stringResource(R.string.crossfade_s, seconds))
        OneUiSlider(seconds / LocalSound.XFADE_MAX_S.toFloat(), LocalSound.XFADE_MAX_S, Modifier.padding(horizontal = 4.dp)) { v ->
            seconds = Math.round(v * LocalSound.XFADE_MAX_S)
            m.prefs.edit().putInt(LocalSound.PREF_XFADE, seconds).apply()
            changed()
        }
        GroupSeparator()
        Switch(R.string.gapless, BIcon.INFINITY, LocalSound.PREF_GAPLESS, true)
        GroupSeparator()
        Switch(R.string.fade_pause, BIcon.PLAY, LocalSound.PREF_FADE_PAUSE, false)
        GroupSeparator()
        var even by remember { mutableStateOf(ReplayGain.on(m.prefs)) }
        Switch(R.string.bpa_replaygain, BIcon.SLIDERS, ReplayGain.PREF, even) { even = ReplayGain.on(m.prefs) }
        if (even) {
            var mode by remember { mutableStateOf(ReplayGain.mode(m.prefs)) }
            for ((k, name) in listOf(ReplayGain.MODE_TRACK to R.string.rg_mode_track, ReplayGain.MODE_ALBUM to R.string.rg_mode_album)) {
                GroupSeparator()
                GroupRow(stringResource(name), onClick = { mode = k; m.prefs.edit().putString(ReplayGain.PREF_MODE, k).apply(); changed() }) {
                    if (mode == k) Icon(BIcon.CHECK, LocalLook.current.accent, Modifier.size(20.dp), size = 18f)
                }
            }
        }
    }
    Caption(stringResource(R.string.crossfade_note))
}

/** What the sound itself comes from and goes through. */
@Composable
private fun Sound(app: PcApp) {
    Group(null) {
        GroupRow(stringResource(R.string.sol_title), BIcon.WAVE, if (app.soloist.on) "Soloist" else stringResource(R.string.eq_state_off), { app.browse.open(Route.Settings("soloist")) })
    }
}

// ---- how it looks, lyrics, this version

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Appearance(app: PcApp) {
    val m = app.browse
    val look = LocalLook.current
    val theme by m.app.theme.collectAsState()
    val key by m.app.accentKey.collectAsState()
    Group(stringResource(R.string.pc_layout)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.pc_layout_1, R.string.pc_layout_2, R.string.pc_layout_3).forEachIndexed { i, name -> LayoutTile(i + 1, stringResource(name), app.layout.kind == i + 1) { app.layout.choose(i + 1) } }
        }
    }
    Caption(stringResource(R.string.pc_layout_note))
    Group(stringResource(R.string.set_theme)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).forEachIndexed { i, name ->
                val t = AppPrefs.THEMES[i]
                Chip(stringResource(name), t == theme) { m.app.setTheme(t) }
            }
        }
    }
    Group(stringResource(R.string.set_accent)) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // (a PC has no colour of the system's, and the wheel for one of one's own has not come over)
            for (k in AppPrefs.KEYS) if (k != "dynamic" && k != "custom") {
                val c = m.app.accent(app, look.dark, k, m.coverAccent)
                Column(Modifier.pressable(Press.ICON, { m.app.setAccent(k) }).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(44.dp).then(if (k == key) Modifier.border(2.2.dp, c, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(36.dp).background(c, CircleShape), contentAlignment = Alignment.Center) {
                            if (k == key) Icon(BIcon.CHECK, Color.White, Modifier.size(20.dp), size = 18f)
                        }
                    }
                    BasicText(stringResource(AppPrefs.LABELS[AppPrefs.KEYS.indexOf(k)]), Modifier.padding(top = 4.dp), style = TextStyle(fontSize = 11.5.sp, color = if (k == key) look.text else look.text2))
                }
            }
        }
    }
    Caption(stringResource(R.string.accent_note))
}

@Composable
private fun Lyrics(app: PcApp) {
    val lp = app.browse.lyrics
    var online by remember { mutableStateOf(lp.online()) }
    var ko by remember { mutableStateOf(lp.koTrans()) }
    Group(null) {
        GroupRow(stringResource(R.string.lyrics_online), BIcon.LYRICS) { OneUiSwitch(online) { online = it; lp.setOnline(it) } }
        GroupSeparator()
        GroupRow(stringResource(R.string.lyrics_ko_trans), BIcon.GLOBE) { OneUiSwitch(ko) { ko = it; lp.setKoTrans(it); app.lyrics.reset(app.store.value, true) } }
    }
    Caption(stringResource(R.string.lyrics_ko_trans_note))
}

@Composable
private fun About(app: PcApp) {
    app.missing.takeIf { it.isNotEmpty() }?.let { Caption(app.missingLine(it)) }
    app.notPlaced?.let { Caption(it) }
    Group(null) {
        GroupRow(stringResource(R.string.version), BIcon.INFO, "Siren PC $VERSION · core " + remember { runCatching { coreVersion() }.getOrDefault("?") })
        GroupSeparator()
        GroupRow(stringResource(R.string.pc_report), BIcon.LIST, onClick = { copy(app.report()); Toast.makeText(app, R.string.copied, Toast.LENGTH_SHORT).show() })
    }
    Caption(stringResource(R.string.pc_report_note))
    Group(stringResource(R.string.upd_group)) { Update(app) }
    if (app.home.installed) Caption(stringResource(R.string.pc_update_note))
    Home(app)
}

/** What is known of newer versions, and what a press does about it. Nothing is fetched or replaced without one. */
@Composable
private fun Update(app: PcApp) {
    val step by app.update.step.collectAsState()
    val installed = app.home.installed
    fun page(r: PcUpdate.Release) { runCatching { app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.page))) } }
    when (val s = step) {
        PcUpdate.Step.Idle -> GroupRow(stringResource(R.string.upd_check), BIcon.DOWNLOAD, onClick = { app.update.look() })
        PcUpdate.Step.Asking -> GroupRow(stringResource(R.string.upd_check), BIcon.DOWNLOAD, "…")
        PcUpdate.Step.Latest -> GroupRow(stringResource(R.string.upd_check), BIcon.CHECK, stringResource(R.string.upd_latest), { app.update.look() })
        is PcUpdate.Step.Found -> GroupRow(stringResource(R.string.upd_available, s.release.version), BIcon.DOWNLOAD,
            if (installed) stringResource(R.string.pc_update_fetch, (s.release.bytes / 1_000_000).toInt()) else stringResource(R.string.pc_update_page),
            { if (installed) app.update.fetch(s.release) else page(s.release) })
        is PcUpdate.Step.Fetching -> GroupRow(stringResource(R.string.upd_downloading), BIcon.DOWNLOAD, "${(s.done * 100).toInt()}%")
        is PcUpdate.Step.Ready -> GroupRow(stringResource(R.string.pc_update_ready, s.version), BIcon.CHECK, stringResource(R.string.pc_update_restart),
            { if (!app.update.replace(app.tray.quit)) app.say(app.getString(R.string.pc_fell_back)) })
        is PcUpdate.Step.Failed -> GroupRow(s.release?.let { stringResource(R.string.upd_available, it.version) } ?: stringResource(R.string.upd_check), BIcon.DOWNLOAD, stringResource(when (s.why) {
            PcUpdate.Why.REACH -> if (s.release == null) R.string.upd_failed else R.string.pc_update_broken
            PcUpdate.Why.WRONG -> R.string.pc_update_wrong
            PcUpdate.Why.ROOM -> R.string.pc_no_room
        }), { s.release?.let { app.update.fetch(it) } ?: app.update.look() })
    }
    if (!installed) return
    var auto by remember { mutableStateOf(app.prefs.getBoolean(PcUpdate.AUTO, true)) }
    GroupSeparator()
    GroupRow(stringResource(R.string.upd_auto), BIcon.INFO) { OneUiSwitch(auto) { auto = it; app.prefs.edit().putBoolean(PcUpdate.AUTO, it).apply() } }
}

/** Onto this PC, or away from it. */
@Composable
private fun Home(app: PcApp) {
    val home = app.home
    if (home.here == null) return
    if (home.installed) {
        Group(null) { GroupRow(stringResource(R.string.pc_leave_row), BIcon.CLOSE, onClick = { runCatching { home.askToLeave() } }) }
        Caption(stringResource(R.string.pc_leave_row_note))
        return
    }
    val there = remember { home.version() }
    Group(null) {
        GroupRow(stringResource(R.string.pc_place), BIcon.DEVICE, there?.let { stringResource(R.string.pc_place_over, it, VERSION) }, {
            if (!home.speakable()) app.say(app.getString(R.string.pc_place_name))
            else if (app.missing.isNotEmpty()) app.say(app.missingLine(app.missing))
            else if (home.root.apply { mkdirs() }.usableSpace < 1_500_000_000) app.say(app.getString(R.string.pc_no_room))
            else if (runCatching { home.start(home.here, "--place", "${ProcessHandle.current().pid()}") }.isSuccess) app.tray.quit()
        })
    }
    Caption(stringResource(R.string.pc_place_note))
}
