package com.oneuibook.siren.next.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.net.netCleanPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/** Settings > General > 네트워크 폴더 (docs/NETWORK_SOURCES_PLAN.md 10): the servers, each with its scan's state. */
@Composable
internal fun NetSettings(m: BrowseModel) {
    val net = netMusic() ?: return
    val status by net.status.collectAsState()
    val servers = remember(status) { net.sources.list() }
    // (Android 17: taken back, or a phone whose servers came with a backup)
    var allowed by remember { mutableStateOf(net.permitted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> allowed = ok; if (ok) servers.forEach { net.scan(it.id) } }
    if (servers.isNotEmpty() && !allowed) Group(null) {
        GroupRow(stringResource(R.string.link_permission), BIcon.KEY, stringResource(R.string.net_permission_note), { ask.launch(NetMusic.PERMISSION) })
    }
    if (servers.isNotEmpty()) Group(null) {
        servers.forEachIndexed { i, s ->
            if (i > 0) GroupSeparator()
            GroupRow(s.label(), BIcon.STORAGE, statusText(status[s.id]), { m.open(Route.Settings(EDIT + s.id)) })
        }
    }
    Group(null) { GroupRow(stringResource(R.string.net_add), BIcon.PLUS, onClick = { m.open(Route.Settings(EDIT + NEW)) }) }
    Caption(stringResource(R.string.net_note))
    if (servers.isNotEmpty()) NetCacheRows(m, net)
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
        OneUiSlider(step / last.toFloat(), last, Modifier.padding(horizontal = 4.dp).testTag("net_cache")) { v ->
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


/** The page of one server ([id]) or of a new one ([NEW]): its address, account, music folders; check, save, scan, remove. */
@Composable
internal fun NetServerPage(m: BrowseModel, id: String) {
    val net = netMusic() ?: return
    val ctx = LocalContext.current
    val io = remember { Executors.newSingleThreadExecutor() }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val old = remember(id) { net.sources.get(id) }
    val hasPw = remember(id) { old != null && net.sources.password(id) != null }
    var address by remember { mutableStateOf(old?.let { "\\\\" + it.host + (if (it.port != NetServer.SMB_PORT) ":${it.port}" else "") + "\\" + it.share } ?: "") }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var user by remember { mutableStateOf(old?.let { if (it.domain.isNotEmpty()) it.domain + "\\" + it.user else it.user } ?: "") }
    var pw by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(old?.folders ?: emptyList()) } }
    // (what the check said: null not asked, "" working, else a NetError kind; the folder picker's place and its folders)
    var checked by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf<String?>(null) }
    var subs by remember { mutableStateOf<List<String>>(emptyList()) }
    var removing by remember { mutableStateOf(false) }
    val status by net.status.collectAsState()

    // (Android 17: asked for with the first check or save, which goes on once it is answered)
    var then by remember { mutableStateOf<() -> Unit>({}) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { then() }
    fun allowed(f: () -> Unit) { if (net.permitted()) f() else { then = f; ask.launch(NetMusic.PERMISSION) } }

    fun draft(): NetServer? {
        val p = NetServer.parseSmb(address) ?: return null
        val u = user.trim()
        val (dom, usr) = if (u.contains('\\')) u.substringBefore('\\') to u.substringAfter('\\') else "" to u
        return NetServer(old?.id ?: NetServer.newId(), NetServer.SMB, name.trim(), p.host, p.port, p.share,
            chosen.toList().ifEmpty { listOf(p.folder) }, usr, dom)
    }
    // (typed: the new one; empty on a server that has one: the kept one; a new server without one: a guest)
    fun password(): String? = pw.ifEmpty { if (old != null && hasPw) net.sources.password(old.id) else "" }

    fun list(s: NetServer, dir: String) {
        io.execute {
            val r = net.folders(s, password(), dir)
            main.post { subs = r.getOrDefault(emptyList()); at = dir; if (r.isFailure) checked = (r.exceptionOrNull() as? NetError)?.kind ?: NetError.OTHER }
        }
    }

    Group(stringResource(R.string.net_server_group)) {
        Input(address, { address = it; checked = null; at = null }, stringResource(R.string.net_address_hint))
        Input(name, { name = it }, stringResource(R.string.net_name_hint))
        Input(user, { user = it; checked = null }, stringResource(R.string.net_user_hint))
        Input(pw, { pw = it; checked = null }, stringResource(if (hasPw) R.string.net_password_kept else R.string.net_password_hint), secret = true)
        val bad = address.isNotBlank() && NetServer.parseSmb(address) == null
        GroupRow(stringResource(if (checking) R.string.net_checking else R.string.net_check), BIcon.LINK,
            when {
                bad -> stringResource(R.string.net_bad_address)
                checked == "" -> stringResource(R.string.net_ok)
                checked != null -> errorText(checked)
                else -> null
            }, onClick = onClick@{
                val s = draft() ?: run { checked = NetError.OTHER; return@onClick }
                allowed {
                    checking = true
                    io.execute {
                        val r = net.check(s.copy(folders = listOf(NetServer.parseSmb(address)?.folder ?: "")), password())
                        main.post {
                            checking = false; checked = r ?: ""
                            if (r == null) list(s, NetServer.parseSmb(address)?.folder ?: "")
                        }
                    }
                }
            })
    }
    Caption(stringResource(R.string.net_address_note))

    // (the music folders: picked in the server's own folders once the check worked)
    val shown = chosen.toList().ifEmpty { NetServer.parseSmb(address)?.let { listOf(it.folder) } ?: emptyList() }
    // (nothing to show before an address is typed)
    if (shown.isNotEmpty()) Group(stringResource(R.string.net_folders)) {
        shown.forEachIndexed { i, f ->
            if (i > 0) GroupSeparator()
            GroupRow(f.ifEmpty { stringResource(R.string.net_whole_share) }, BIcon.CHECK, onClick = if (chosen.isNotEmpty()) ({ chosen.remove(f) }) else null)
        }
        val here = at
        if (here != null && checked == "") {
            GroupSeparator()
            GroupRow(stringResource(R.string.net_folder_add), BIcon.PLUS, here.ifEmpty { stringResource(R.string.net_whole_share) }, {
                val s = netCleanPath(here)
                if (chosen.isEmpty()) NetServer.parseSmb(address)?.folder?.let { if (it != s) chosen.add(it) }
                // (a folder inside a chosen one, or around one: only the outer stays)
                chosen.removeAll { it.startsWith("$s/") || s.isEmpty() }
                if (chosen.none { it == s || it.isEmpty() || s.startsWith("$it/") }) chosen.add(s)
            })
            if (here.isNotEmpty()) GroupRow(stringResource(R.string.net_up), BIcon.BACK, onClick = { draft()?.let { list(it, here.substringBeforeLast('/', "")) } })
            for (d in subs) GroupRow(d.substringAfterLast('/'), BIcon.ALBUM, onClick = { draft()?.let { list(it, d) } })
        }
    }
    if (shown.isNotEmpty()) Caption(stringResource(R.string.net_folders_note))

    Group(null) {
        GroupRow(stringResource(R.string.save), BIcon.DOWNLOAD, onClick = onClick@{
            val s = draft() ?: run { checked = NetError.OTHER; return@onClick }
            val p = if (pw.isNotEmpty()) pw else if (old == null) "" else null
            allowed {
                if (!net.save(s, p)) android.widget.Toast.makeText(ctx, R.string.action_failed, android.widget.Toast.LENGTH_SHORT).show()
                else m.back()
            }
        })
        if (old != null) {
            GroupRow(stringResource(R.string.net_rescan), BIcon.REPEAT, statusText(status[old.id]), { net.scan(old.id) })
            GroupRow(stringResource(if (removing) R.string.net_remove_confirm else R.string.net_remove), BIcon.CLOSE, onClick = {
                if (!removing) removing = true else { net.remove(old.id); m.back() }
            })
        }
    }
}

@Composable
private fun statusText(s: NetMusic.Status?): String? = when {
    s == null -> null
    s.scanning && s.found == 0 -> stringResource(R.string.net_listing)
    s.scanning -> stringResource(R.string.net_scanning, s.tagged, s.found)
    s.error != null -> errorText(s.error)
    else -> stringResource(R.string.net_songs, s.found)
}

@Composable
private fun errorText(kind: String?): String = stringResource(when (kind) {
    NetError.UNREACHABLE -> R.string.net_err_unreachable
    NetError.SIGN_IN -> R.string.net_err_sign_in
    NetError.NO_SHARE -> R.string.net_err_no_share
    NetError.NO_FOLDER -> R.string.net_err_no_folder
    else -> R.string.net_err_other
})

@Composable
internal fun netMusic(): NetMusic? = (LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp)
    ?.takeIf { runCatching { it.net }.isSuccess }?.net

/** A field of the server's page (the key fields' look): [hint] while empty; [secret]: dots, no suggestions. */
@Composable
private fun Input(value: String, onChange: (String) -> Unit, hint: String, secret: Boolean = false) {
    val look = LocalLook.current
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp).background(look.chip, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
        if (value.isEmpty()) BasicText(hint, style = TextStyle(fontSize = 15.sp, color = look.text3))
        BasicTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = look.text),
            cursorBrush = SolidColor(look.accent), visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri))
    }
}

/** The server page's route: this and the server's id, or [NEW]. */
internal const val EDIT = "net_edit:"
internal const val NEW = "new"
