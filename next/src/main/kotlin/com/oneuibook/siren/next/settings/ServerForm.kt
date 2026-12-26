package com.oneuibook.siren.next.settings

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.net.NetDevice
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.net.netCleanPath
import java.util.concurrent.Executor

/**
 * What is typed on the page of one music server ([id]) or of a new one ([NEW]), and what the server said to it. The phone's page
 * ([NetServerPage]) and the PC's (desktop/…/screens/settings/ServerRows.kt) both draw it. An FTP server is spoken to encrypted unless
 * the user turns that off; one with a certificate of its own making is trusted only when the user says so, that certificate and no
 * other. On the main thread; the servers are asked on [io], their answers come through [main].
 */
internal class ServerForm(private val net: NetMusic, id: String, private val io: Executor, private val main: (() -> Unit) -> Unit) {
    val old: NetServer? = net.sources.get(id)
    /** This device has the server's password. */
    val hasPassword: Boolean = old != null && net.sources.password(old.id) != null

    var kind by mutableStateOf(old?.kind ?: NetDevice.KINDS.first())
        private set
    val address = TextFieldState(old?.address().orEmpty())
    val name = TextFieldState(old?.name.orEmpty())
    val user = TextFieldState(old?.let { if (it.domain.isNotEmpty()) it.domain + "\\" + it.user else it.user }.orEmpty())
    val password = TextFieldState()
    /** FTP without encryption. */
    var plain by mutableStateOf(old?.plain ?: false)
        private set
    /** The certificate the user trusted ("" none), at the place [placed]. */
    var pin by mutableStateOf(old?.pin.orEmpty())
        private set
    /** The certificate the last check was refused for. */
    var refused by mutableStateOf<String?>(null)
        private set
    private val picked = mutableStateListOf<String>().apply { addAll(old?.folders.orEmpty()) }
    /** What the check said: null not asked, "" working, else a [NetError] kind. */
    var checked by mutableStateOf<String?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    /** The folder the picker stands in, null before the check worked; the folders in it. */
    var at by mutableStateOf<String?>(null)
        private set
    var subs by mutableStateOf<List<String>>(emptyList())
        private set

    private val typedAt by computedStateOf { address.text.toString() }
    val parsed: NetServer.Parsed? get() = NetServer.parse(kind, typedAt)
    private fun place() = parsed?.let { it.host to it.port }
    private var placed = place()

    /** Something is typed for an address that is none: what to say of it. */
    val badAddress: Int? get() = if (typedAt.isBlank() || parsed != null) null else badAddress(kind, typedAt)

    /** The certificate to show the fingerprint of. */
    val cert: String? get() = refused ?: pin.ifEmpty { null }

    /** The music folders: those picked, else the one in the address; none before there is an address. */
    val folders: List<String> get() = picked.toList().ifEmpty { listOfNotNull(parsed?.folder) }
    /** The user picked [folders] and may take one out. */
    val folderPicked: Boolean get() = picked.isNotEmpty()

    /** Another place, or another way there: what was found out does not hold for it. */
    private fun other() { checked = null; at = null; refused = null; placed = place() }

    fun pick(k: String) { if (k != kind) { kind = k; pin = ""; other() } }
    fun turnPlain(on: Boolean) { plain = on; pin = ""; other() }
    /** The trusted certificate is that of the place typed before: another host or port, and it is asked for again. */
    fun addressTyped() { if (place() != placed) pin = ""; other() }
    fun accountTyped() { checked = null }

    fun draft(): NetServer? {
        val p = parsed ?: return null
        val u = user.text.trim().toString()
        // (a Windows account of a domain: "DOMAIN\\name")
        val (dom, usr) = if (kind == NetServer.SMB && u.contains('\\')) u.substringBefore('\\') to u.substringAfter('\\') else "" to u
        return NetServer(old?.id ?: NetServer.newId(), kind, name.text.trim().toString(), p.host, p.port, p.share,
            picked.toList().ifEmpty { listOf(p.folder) }, usr, dom, plain = kind == NetServer.FTP && plain,
            pin = if (kind == NetServer.SMB || kind == NetServer.FTP && plain || (p.host to p.port) != placed) "" else pin)
    }

    // (typed: the new one; empty on a server that has one: the kept one; a new server without one: a guest)
    private fun password(): String? = password.text.toString().ifEmpty { if (old != null && hasPassword) net.sources.password(old.id) else "" }

    private fun list(s: NetServer, dir: String) {
        val pw = password()
        io.execute {
            val r = net.folders(s, pw, dir)
            main { subs = r.getOrDefault(emptyList()); at = dir; if (r.isFailure) checked = (r.exceptionOrNull() as? NetError)?.kind ?: NetError.OTHER }
        }
    }

    /** Opens [dir] of the server in the picker. */
    fun open(dir: String) { draft()?.let { list(it, dir) } }

    /** Asks the server whether it lets the app in; if so, its folders are there to pick. */
    fun check() {
        val s = draft() ?: run { checked = NetError.OTHER; return }
        checking = true; refused = null
        val dir = parsed?.folder.orEmpty()
        val pw = password()
        io.execute {
            val r = net.failure(s.copy(folders = listOf(dir)), pw)
            main {
                checking = false; checked = r?.kind ?: ""; refused = r?.cert
                if (r == null) list(s, dir)
            }
        }
    }

    /** Whether the certificate the server showed can be trusted from here. */
    val canTrust: Boolean get() = refused != null && (checked == NetError.CERT || checked == NetError.CERT_CHANGED)
    fun trust() { refused?.let { pin = it; check() } }
    fun untrust() { pin = ""; other() }

    /** The folder the picker stands in is one of the music folders from now on. */
    fun addFolder() {
        val s = netCleanPath(at ?: return)
        // (the folder in the address stays with it; an address without one means everything only as long as nothing is picked)
        if (picked.isEmpty()) parsed?.folder?.let { if (it.isNotEmpty() && it != s) picked.add(it) }
        // (a folder inside a chosen one, or around one: only the outer stays)
        picked.removeAll { it.startsWith("$s/") || s.isEmpty() }
        if (picked.none { it == s || it.isEmpty() || s.startsWith("$it/") }) picked.add(s)
    }

    fun dropFolder(f: String) { picked.remove(f) }

    /** Keeps the server, whose songs are then scanned; false: its password could not be kept, null: there is no address yet. */
    fun save(): Boolean? {
        val s = draft() ?: run { checked = NetError.OTHER; return null }
        return net.save(s, if (password.text.isNotEmpty()) password.text.toString() else if (old == null) "" else null)
    }
}
