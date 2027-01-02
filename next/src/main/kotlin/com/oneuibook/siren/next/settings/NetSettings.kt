package com.oneuibook.siren.next.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.GroupSeparator
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.net.NetCache
import com.oneuibook.siren.next.net.NetDevice
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.net.NetText
import com.oneuibook.siren.next.ui.SirenField
import com.oneuibook.siren.next.ui.onTyped
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** The settings' first page: the servers' names, or what kinds there can be while there is none. */
@Composable
internal fun netValue(): String {
    val net = netMusic()
    val status = net?.status?.collectAsState()?.value
    val names = remember(net, status) { net?.sources?.list().orEmpty().joinToString(", ") { it.label() } }
    return names.ifEmpty { stringResource(R.string.net_value_none) }
}

/** Settings > 음악 서버 (docs/NETWORK_SOURCES_PLAN.md 10): the servers, each with its scan's state. */
@Composable
internal fun NetSettings(m: BrowseModel) {
    val net = netMusic() ?: return
    val status by net.status.collectAsState()
    val servers = remember(status) { net.sources.list() }
    // (Android 17: taken back, or a phone whose servers came with a backup)
    var allowed by remember { mutableStateOf(net.permitted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> allowed = ok; if (ok) servers.forEach { net.scan(it.id) } }
    if (servers.isNotEmpty() && !allowed) Group(null) {
        GroupRow(stringResource(R.string.link_permission), BIcon.KEY, stringResource(R.string.net_permission_note), { ask.launch(NetDevice.PERMISSION) })
    }
    if (servers.isNotEmpty()) Group(null) {
        servers.forEachIndexed { i, s ->
            if (i > 0) GroupSeparator()
            GroupRow(s.label(), BIcon.STORAGE, statusText(status[s.id]), { m.open(Route.Settings(EDIT + s.id)) })
        }
    }
    Group(null) { GroupRow(stringResource(R.string.net_add), BIcon.PLUS, onClick = { m.open(Route.Settings(EDIT + NEW)) }) }
    Caption(stringResource(R.string.net_note))
    if (servers.isNotEmpty()) {
        // (with another Siren of the user's paired: the list is kept the same on both)
        val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp
        if (app != null && remember { runCatching { app.link.on && app.link.paired() }.getOrDefault(false) }) Caption(stringResource(R.string.net_shared_note))
        Group(null) {
            var mobile by remember { mutableStateOf(net.mobile) }
            Toggle(BIcon.WAVE, stringResource(R.string.net_mobile), mobile) { mobile = it; net.mobile = it }
        }
        Caption(stringResource(R.string.net_mobile_note))
        NetKeepRows(net)
        NetCacheRows(m, net)
    }
}

/** "기기에 저장": how many songs stay on the phone and what they take, why it waits, and taking all of them off. */
@Composable
private fun NetKeepRows(net: NetMusic) {
    val st by net.keep.state.collectAsState()
    val used by produceState(0L, st) { value = withContext(Dispatchers.IO) { net.keep.used() } }
    var sure by remember { mutableStateOf(false) }
    Group(stringResource(R.string.net_keep)) {
        GroupRow(stringResource(R.string.net_keep_songs), BIcon.DOWNLOAD, when {
            st.saved < st.wanted -> stringResource(R.string.net_keep_of, st.saved, st.wanted)
            else -> stringResource(R.string.net_songs, st.saved)
        })
        if (st.wanted > 0) GroupRow(stringResource(if (sure) R.string.net_keep_clear_confirm else R.string.net_keep_clear), BIcon.CLOSE,
            android.text.format.Formatter.formatShortFileSize(LocalContext.current, used), { if (!sure) sure = true else { sure = false; net.keepClear() } })
    }
    Caption(stringResource(when (st.stuck) {
        com.oneuibook.siren.next.net.NetKeep.Stuck.FULL -> R.string.net_keep_full
        com.oneuibook.siren.next.net.NetKeep.Stuck.AWAY -> R.string.net_keep_away
        null -> R.string.net_keep_note
    }))
}

/** The play cache: how much it may take (off to 8 GB, [NetCache.STEPS]), what it takes now, and emptying it. */
@Composable
private fun NetCacheRows(m: BrowseModel, net: NetMusic) {
    var mb by remember { mutableIntStateOf(m.prefs.getInt(NetCache.PREF, NetCache.DEFAULT_MB)) }
    val changes by net.cache.changes.collectAsState()
    val used by produceState(0L, changes) { value = withContext(Dispatchers.IO) { net.cache.used() } }
    val last = NetCache.STEPS.size - 1
    val step = NetCache.STEPS.indexOfLast { it <= mb }.coerceAtLeast(0)
    Group(stringResource(R.string.net_cache)) {
        GroupRow(stringResource(R.string.net_cache_size), BIcon.DOWNLOAD, when {
            mb <= 0 -> stringResource(R.string.eq_state_off)
            mb < 1024 -> "$mb MB"
            else -> "${mb / 1024} GB"
        })
        OneUiSlider(step / last.toFloat(), last, Modifier.padding(horizontal = 4.dp).testTag("net_cache"), name = stringResource(R.string.net_cache_size)) { v ->
            val to = NetCache.STEPS[Math.round(v * last)]
            if (to != mb) {
                mb = to
                m.prefs.edit().putInt(NetCache.PREF, to).apply()
                net.cache.limitChanged()
            }
        }
        GroupRow(stringResource(R.string.net_cache_clear), BIcon.CLOSE, android.text.format.Formatter.formatShortFileSize(LocalContext.current, used), { net.cache.clear() })
    }
    Caption(stringResource(R.string.net_cache_note))
}


/** The page of one server ([id]) or of a new one ([NEW]): its kind, address, account, music folders; check, save, scan, remove ([ServerForm]). */
@Composable
internal fun NetServerPage(m: BrowseModel, id: String) {
    val net = netMusic() ?: return
    val ctx = LocalContext.current
    val look = LocalLook.current
    val form = remember(id) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        ServerForm(net, id, Executors.newSingleThreadExecutor()) { main.post(it) }
    }
    val old = form.old
    val kind = form.kind
    var removing by remember { mutableStateOf(false) }
    val status by net.status.collectAsState()

    // (Android 17: asked for with the first check or save, which goes on once it is answered)
    var then by remember { mutableStateOf<() -> Unit>({}) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then() }
    fun allowed(f: () -> Unit) { if (form.parsed == null || net.permitted()) f() else { then = f; ask.launch(NetDevice.PERMISSION) } }

    form.address.onTyped { form.addressTyped() }
    form.user.onTyped { form.accountTyped() }
    form.password.onTyped { form.accountTyped() }

    if (old == null) Group(stringResource(R.string.net_kind)) {
        for ((i, k) in NetDevice.KINDS.withIndex()) {
            if (i > 0) GroupSeparator()
            Option(stringResource(kindName(k)), k == kind) { form.pick(k) }
        }
    }
    Group(if (old == null) null else stringResource(kindName(kind))) {
        Input(form.address, stringResource(addressHint(kind)))
        Input(form.name, stringResource(R.string.net_name_hint))
        Input(form.user, stringResource(R.string.net_user_hint))
        Input(form.password, stringResource(if (form.hasPassword) R.string.net_password_kept else R.string.net_password_hint), secret = true)
        if (kind == NetServer.FTP) Toggle(BIcon.KEY, stringResource(R.string.net_plain), form.plain) { form.turnPlain(it) }
        val bad = form.badAddress
        val checked = form.checked
        GroupRow(stringResource(if (form.checking) R.string.net_checking else R.string.net_check), BIcon.LINK,
            if (bad != null) stringResource(bad) else if (checked == "") stringResource(R.string.net_ok) else checked?.let { errorText(it) },
            onClick = { allowed(form::check) })
        if (form.canTrust) {
            GroupSeparator()
            GroupRow(stringResource(R.string.net_trust), BIcon.KEY, onClick = form::trust)
        } else if (form.pin.isNotEmpty()) {
            GroupSeparator()
            GroupRow(stringResource(R.string.net_untrust), BIcon.CLOSE, onClick = form::untrust)
        }
    }
    if (kind == NetServer.FTP && form.plain) Warning(stringResource(R.string.net_plain_note))
    form.cert?.let { cert ->
        if (form.checked == NetError.CERT_CHANGED) Warning(stringResource(R.string.net_cert_changed_note)) else if (form.refused != null) Caption(stringResource(R.string.net_cert_note))
        BasicText(stringResource(R.string.net_fingerprint) + "\n" + fingerprint(cert),
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp).testTag("net_cert"),
            style = TextStyle(fontSize = 12.sp, color = look.text2, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace))
    }
    Caption(stringResource(addressNote(kind)))

    // (the music folders: picked in the server's own folders once the check worked; nothing to show before an address is typed)
    val shown = form.folders
    val whole = stringResource(wholeOf(kind))
    if (shown.isNotEmpty()) Group(stringResource(R.string.net_folders)) {
        shown.forEachIndexed { i, f ->
            if (i > 0) GroupSeparator()
            GroupRow(f.ifEmpty { whole }, BIcon.CHECK, onClick = if (form.folderPicked) ({ form.dropFolder(f) }) else null)
        }
        val here = form.at
        if (here != null && form.checked == "") {
            GroupSeparator()
            GroupRow(stringResource(R.string.net_folder_add), BIcon.PLUS, here.ifEmpty { whole }, form::addFolder)
            if (here.isNotEmpty()) GroupRow(stringResource(R.string.net_up), BIcon.BACK, onClick = { form.open(here.substringBeforeLast('/', "")) })
            for (d in form.subs) GroupRow(NetText.shown(d.substringAfterLast('/')), BIcon.ALBUM, onClick = { form.open(d) })
        }
    }
    if (shown.isNotEmpty()) Caption(stringResource(R.string.net_folders_note))

    Group(null) {
        GroupRow(stringResource(R.string.save), BIcon.DOWNLOAD, onClick = {
            allowed { when (form.save()) { true -> m.back(); false -> android.widget.Toast.makeText(ctx, R.string.action_failed, android.widget.Toast.LENGTH_SHORT).show(); null -> {} } }
        })
        if (old != null) {
            GroupRow(stringResource(R.string.net_rescan), BIcon.REPEAT, statusText(status[old.id]), { net.scan(old.id) })
            GroupRow(stringResource(if (removing) R.string.net_remove_confirm else R.string.net_remove), BIcon.CLOSE, onClick = {
                if (!removing) removing = true else { net.remove(old.id); m.back() }
            })
        }
    }
}

/** What the user should know before going on, in a box of its own. */
@Composable
private fun Warning(text: String) {
    BasicText(text, Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 6.dp).testTag("net_warning")
        .background(WARN.copy(alpha = 0.14f), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        style = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp, color = LocalLook.current.text))
}

private val WARN = androidx.compose.ui.graphics.Color(0xFFE5484D)

@Composable
private fun Input(state: TextFieldState, label: String, secret: Boolean = false) =
    SirenField(state, label, Modifier.padding(horizontal = 14.dp, vertical = 5.dp), secret = secret, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
