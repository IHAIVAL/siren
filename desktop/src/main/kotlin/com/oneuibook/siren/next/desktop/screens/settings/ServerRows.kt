package com.oneuibook.siren.next.desktop.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.Field
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.SettingHead
import com.oneuibook.siren.next.desktop.design.SettingRow
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Slider
import com.oneuibook.siren.next.desktop.design.Toggle
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.net.NetDevice
import com.oneuibook.siren.next.net.NetCache
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetKeep
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.net.NetText
import com.oneuibook.siren.next.settings.NEW
import com.oneuibook.siren.next.settings.ServerForm
import com.oneuibook.siren.next.settings.addressHint
import com.oneuibook.siren.next.settings.addressNote
import com.oneuibook.siren.next.settings.errorText
import com.oneuibook.siren.next.settings.fingerprint
import com.oneuibook.siren.next.settings.kindName
import com.oneuibook.siren.next.settings.statusText
import com.oneuibook.siren.next.settings.wholeOf
import com.oneuibook.siren.next.ui.SongInfoLoad
import com.oneuibook.siren.next.ui.onTyped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.roundToInt

internal const val TAG_SERVER = "pc_server"
/** What to know before going on, the certificate to compare, and a folder to open in the picker. */
internal const val TAG_WARNING = "pc_server_warning"
internal const val TAG_CERT = "pc_server_cert"
internal const val TAG_SUB = "pc_server_folder"

/** What there is to set of the music servers. */
internal fun serverRows(app: PcApp): List<Settings> = listOf(
    Settings(R.string.net_title, Setting.Own(R.string.net_title, R.string.net_add, R.string.net_note, *NetDevice.KINDS.map(::kindName).toIntArray()) { MusicServers(app) }),
    Settings(null, Setting.Own(R.string.net_keep, R.string.net_keep_note, R.string.net_cache, R.string.net_cache_note) { ServerRoom(app) }))

/** The user's music servers, each with its scan's state; a press on one opens its window ([ServerDialog]). */
@Composable
internal fun MusicServers(app: PcApp) {
    val look = LocalLook.current
    val status by app.net.status.collectAsState()
    val servers = remember(status) { app.net.sources.list() }
    for (s in servers) SettingRow(s.label(), listOfNotNull(stringResource(kindName(s.kind)), statusText(status[s.id])).joinToString(" · "), Modifier.testTag(TAG_SERVER), BIcon.STORAGE) {
        IconButton(BIcon.REPEAT, stringResource(R.string.net_rescan) + ": " + s.label(), ink = look.text2, size = 15, enabled = status[s.id]?.scanning != true) { app.net.scan(s.id) }
        WordButton(stringResource(R.string.pc_server_open), Modifier.padding(start = 8.dp)) { app.shell.server = s.id }
    }
    Row(Modifier.padding(top = 12.dp, bottom = 10.dp)) { WordButton(stringResource(R.string.net_add), icon = BIcon.PLUS, main = servers.isEmpty()) { app.shell.server = NEW } }
    Note(stringResource(R.string.net_note))
}

/** What of the servers' songs is on this PC: those the user keeps, and how much of what was played stays ([NetCache]). Nothing without a server. */
@Composable
internal fun ServerRoom(app: PcApp) {
    val net = app.net
    val look = LocalLook.current
    val status by net.status.collectAsState()
    if (remember(status) { net.sources.list() }.isEmpty()) return
    @Composable fun size(n: Long) = Words(SongInfoLoad.size(n), ink(Sizes.SMALL, look.text2), Modifier.padding(end = 12.dp))

    val kept by net.keep.state.collectAsState()
    val keptSize by produceState(0L, kept) { value = withContext(Dispatchers.IO) { net.keep.used() } }
    var sure by remember { mutableStateOf(false) }
    SettingHead(stringResource(R.string.net_keep))
    SettingRow(if (kept.saved < kept.wanted) stringResource(R.string.net_keep_of, kept.saved, kept.wanted) else stringResource(R.string.net_songs, kept.saved), stringResource(when (kept.stuck) {
        NetKeep.Stuck.FULL -> R.string.net_keep_full; NetKeep.Stuck.AWAY -> R.string.net_keep_away; null -> R.string.net_keep_note
    })) {
        if (kept.wanted > 0) { size(keptSize); WordButton(stringResource(if (sure) R.string.net_keep_clear_confirm else R.string.net_keep_clear)) { if (sure) net.keepClear(); sure = !sure } }
    }

    val prefs = app.browse.prefs
    var step by remember { mutableIntStateOf(NetCache.STEPS.indexOfLast { it <= prefs.getInt(NetCache.PREF, NetCache.DEFAULT_MB) }.coerceAtLeast(0)) }
    val changes by net.cache.changes.collectAsState()
    val cached by produceState(0L, changes) { value = withContext(Dispatchers.IO) { net.cache.used() } }
    val last = NetCache.STEPS.size - 1
    val name = stringResource(R.string.net_cache_size)
    SettingHead(stringResource(R.string.net_cache))
    SettingRow(name, stringResource(R.string.net_cache_note)) {
        val mb = NetCache.STEPS[step]
        Words(if (mb <= 0) stringResource(R.string.eq_state_off) else if (mb < 1024) "$mb MB" else "${mb / 1024} GB", ink(Sizes.SMALL, look.text2), Modifier.padding(end = 12.dp))
        fun of(k: Float) = (k * last).roundToInt()
        Slider({ step / last.toFloat() }, name, Modifier.width(200.dp), look.accent, look.soft, turn = 1f / last, moves = { step = of(it) }) {
            step = of(it)
            prefs.edit().putInt(NetCache.PREF, NetCache.STEPS[step]).apply()
            net.cache.limitChanged()
        }
    }
    SettingRow(stringResource(R.string.pc_server_cached)) { size(cached); WordButton(stringResource(R.string.net_cache_clear), enabled = cached > 0) { net.cache.clear() } }
}

/**
 * One music server ([id]) or a new one ([NEW]), over whatever page it was asked for on: its kind, address and account, whether it
 * answers, its music folders, and keeping it ([ServerForm], which the phone's page shows too).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ServerDialog(app: PcApp, id: String) {
    val net = app.net
    val look = LocalLook.current
    val io = remember(id) { Executors.newSingleThreadExecutor { r -> Thread(r, "siren-server-page").apply { isDaemon = true } } }
    DisposableEffect(io) { onDispose { io.shutdown() } }
    val form = remember(id) { ServerForm(net, id, io) { app.main.post(it) } }
    val old = form.old
    val kind = form.kind
    val status by net.status.collectAsState()
    form.address.onTyped { form.addressTyped() }
    form.user.onTyped { form.accountTyped() }
    form.password.onTyped { form.accountTyped() }

    Dialog("server:$id", old?.label() ?: stringResource(R.string.pc_server_add), old?.let { stringResource(kindName(it.kind)) }.orEmpty(), null, { app.shell.server = null }, width = 560) { dismiss ->
        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
            if (old == null) FlowRow(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in NetDevice.KINDS) Chip(stringResource(kindName(k)), k == kind) { form.pick(k) }
            }
            Typed(stringResource(R.string.pc_server_address), form.address, stringResource(addressHint(kind)), form::check)
            Typed(stringResource(R.string.username), form.user, stringResource(R.string.net_user_hint), form::check)
            Typed(stringResource(R.string.password), form.password, stringResource(if (form.hasPassword) R.string.net_password_kept else R.string.net_password_hint), form::check, secret = true)
            Typed(stringResource(R.string.link_name), form.name, stringResource(R.string.net_name_hint), form::check)
            if (kind == NetServer.FTP) {
                val name = stringResource(R.string.net_plain)
                SettingRow(name, line = false) { Toggle(form.plain, name) { form.turnPlain(it) } }
                if (form.plain) Warned(stringResource(R.string.net_plain_note))
            }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton(stringResource(if (form.checking) R.string.net_checking else R.string.net_check), main = old == null && form.checked != "", enabled = !form.checking, onClick = form::check)
                val bad = form.badAddress
                val said = form.checked
                if (bad != null) Words(stringResource(bad), ink(13f, look.accent, line = 1.4f), Modifier.padding(start = 14.dp), lines = 3)
                else if (said == "") {
                    Icon(BIcon.CHECK, look.accent, Modifier.padding(start = 14.dp).size(13.dp))
                    Words(stringResource(R.string.net_ok), ink(13f, look.text), Modifier.padding(start = 7.dp))
                } else if (said != null) Words(errorText(said), ink(13f, look.accent, line = 1.4f), Modifier.padding(start = 14.dp), lines = 3)
            }
            form.cert?.let { Certificate(form, it) }
            Note(stringResource(addressNote(kind)), Modifier.padding(top = 12.dp), lines = 12)
            if (form.folders.isNotEmpty()) Folders(form)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                WordButton(stringResource(R.string.save), main = old != null || form.checked == "", enabled = form.parsed != null) {
                    when (form.save()) {
                        true -> {
                            dismiss()
                            // (a new one's songs come up on the PC's own music page, which says how far it is; the settings say it too)
                            if (old == null && app.browse.stack().lastOrNull() !is Route.Settings) { app.shell.leave(); app.browse.show(Tab.LIBRARY, listOf(ThisPc.route(app))) }
                        }
                        false -> app.say(app.getString(R.string.action_failed))
                        null -> {}
                    }
                }
                if (old != null) {
                    var sure by remember { mutableStateOf(false) }
                    WordButton(stringResource(R.string.net_rescan), Modifier.padding(start = 8.dp), enabled = status[old.id]?.scanning != true) { net.scan(old.id) }
                    WordButton(stringResource(if (sure) R.string.net_remove_confirm else R.string.net_remove), Modifier.padding(start = 8.dp)) { if (!sure) sure = true else { net.remove(old.id); dismiss() } }
                    statusText(status[old.id])?.let { Words(it, ink(12.5f, look.text2), Modifier.padding(start = 12.dp), lines = 2) }
                }
            }
        }
    }
}

/** What to type, its name at the left. */
@Composable
private fun Typed(name: String, state: TextFieldState, hint: String, enter: () -> Unit, secret: Boolean = false) =
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(name, ink(13f, LocalLook.current.text2), Modifier.width(104.dp).padding(end = 10.dp), lines = 2)
        Field(state, hint, Modifier.weight(1f), enter = enter, secret = secret)
    }

/** What the user should know before going on, in a box of its own. */
@Composable
private fun Warned(text: String) = Words(text, ink(13f, LocalLook.current.text, line = 1.45f),
    Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag(TAG_WARNING).background(WARN.copy(alpha = 0.14f), RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 10.dp), lines = 12)

/** The certificate that Windows does not know: what it means, its fingerprint, and trusting it for this server alone or no longer. */
@Composable
private fun Certificate(form: ServerForm, cert: String) {
    val look = LocalLook.current
    if (form.checked == NetError.CERT_CHANGED) Column(Modifier.padding(top = 10.dp)) { Warned(stringResource(R.string.net_cert_changed_note)) }
    else if (form.refused != null) Note(stringResource(R.string.net_cert_note), Modifier.padding(top = 12.dp), lines = 12)
    Words(stringResource(R.string.net_fingerprint), ink(12.5f, look.text2), Modifier.padding(top = 10.dp))
    Words(fingerprint(cert), ink(12.5f, look.text, line = 1.45f).copy(fontFamily = FontFamily.Monospace), Modifier.padding(top = 2.dp).testTag(TAG_CERT), lines = 4)
    Row(Modifier.padding(top = 10.dp)) {
        if (form.canTrust) WordButton(stringResource(R.string.net_trust), onClick = form::trust)
        else if (form.pin.isNotEmpty()) WordButton(stringResource(R.string.net_untrust), onClick = form::untrust)
    }
}

/** The music folders, each with its ✕, and once the check worked the server's own folders to pick from. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Folders(form: ServerForm) {
    val look = LocalLook.current
    val whole = stringResource(wholeOf(form.kind))
    val out = stringResource(R.string.pc_folder_out)
    SettingHead(stringResource(R.string.net_folders))
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (f in form.folders) Row(Modifier.height(28.dp).background(look.soft, SquircleShape).padding(start = 10.dp, end = if (form.folderPicked) 3.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(f.ifEmpty { whole }, ink(12.5f, look.text), Modifier.widthIn(max = 320.dp))
            if (form.folderPicked) IconButton(BIcon.CLOSE, "$out: " + f.ifEmpty { whole }, ink = look.text2, size = 9, box = 22) { form.dropFolder(f) }
        }
    }
    val here = form.at?.takeIf { form.checked == "" }
    if (here != null) Column(Modifier.fillMaxWidth().padding(top = 10.dp).background(look.text.copy(alpha = 0.035f), RoundedCornerShape(10.dp)).padding(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(BIcon.BACK, stringResource(R.string.net_up), size = 14, enabled = here.isNotEmpty()) { form.open(here.substringBeforeLast('/', "")) }
            Words(here.ifEmpty { whole }, ink(13f, look.text), Modifier.weight(1f).padding(start = 4.dp, end = 10.dp))
            WordButton(stringResource(R.string.net_folder_add), icon = BIcon.PLUS, onClick = form::addFolder)
        }
        if (form.subs.isNotEmpty()) key(here) {
            val scroll = rememberScrollState()
            Column(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(max = 200.dp).softEdges(scroll).verticalScroll(scroll)) {
                for (d in form.subs) Row(Modifier.fillMaxWidth().height(30.dp).testTag(TAG_SUB).hit({ form.open(d) }, mark = Mark.TABLE).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(BIcon.STORAGE, look.text2, Modifier.size(14.dp))
                    Words(NetText.shown(d.substringAfterLast('/')), ink(13f, look.text), Modifier.padding(start = 10.dp))
                }
            }
        }
    }
    Note(stringResource(R.string.net_folders_note), Modifier.padding(top = 10.dp))
}

private val WARN = Color(0xFFE5484D)
