package com.oneuibook.siren.next.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.net.NetError
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer

// What the music servers and their states are called, on the phone's pages and the PC's.

@Composable
internal fun netMusic(): NetMusic? = (LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp)
    ?.takeIf { runCatching { it.net }.isSuccess }?.net

internal fun kindName(kind: String): Int = when (kind) {
    NetServer.DAV -> R.string.net_kind_dav; NetServer.FTP -> R.string.net_kind_ftp; else -> R.string.net_server_group
}

internal fun addressHint(kind: String): Int = when (kind) {
    NetServer.DAV -> R.string.net_address_hint_dav; NetServer.FTP -> R.string.net_address_hint_ftp; else -> R.string.net_address_hint
}

internal fun addressNote(kind: String): Int = when (kind) {
    NetServer.DAV -> R.string.net_address_note_dav; NetServer.FTP -> R.string.net_address_note_ftp; else -> R.string.net_address_note
}

internal fun badAddress(kind: String, typed: String): Int = when {
    kind == NetServer.DAV && typed.trim().startsWith("http://", true) -> R.string.net_bad_address_http
    kind == NetServer.DAV -> R.string.net_bad_address_dav
    kind == NetServer.FTP -> R.string.net_bad_address_ftp
    else -> R.string.net_bad_address
}

/** All that a server has: a share, or what the account sees. */
internal fun wholeOf(kind: String): Int = if (kind == NetServer.SMB) R.string.net_whole_share else R.string.net_whole

/** A certificate's SHA-256 as people compare it: four letters at a time, eight of those a line. */
internal fun fingerprint(cert: String): String = cert.uppercase().chunked(4).chunked(8).joinToString("\n") { it.joinToString(" ") }

@Composable
internal fun statusText(s: NetMusic.Status?): String? = when {
    s == null -> null
    s.scanning && s.found == 0 -> stringResource(R.string.net_listing)
    s.scanning -> stringResource(R.string.net_scanning, s.tagged, s.found)
    s.error != null -> errorText(s.error)
    else -> stringResource(R.string.net_songs, s.found)
}

@Composable
internal fun errorText(kind: String?): String = stringResource(when (kind) {
    NetError.UNREACHABLE -> R.string.net_err_unreachable
    NetError.SIGN_IN -> R.string.net_err_sign_in
    NetError.NO_SHARE -> R.string.net_err_no_share
    NetError.NO_FOLDER -> R.string.net_err_no_folder
    NetError.CERT -> R.string.net_err_cert
    NetError.CERT_CHANGED -> R.string.net_err_cert_changed
    NetError.NO_TLS -> R.string.net_err_no_tls
    NetError.NO_DAV -> R.string.net_err_no_dav
    NetError.NO_PASSWORD -> R.string.net_err_no_password
    NetError.EMPTIED -> R.string.net_err_emptied
    else -> R.string.net_err_other
})

/** The server page's route: this and the server's id, or [NEW]. */
internal const val EDIT = "net_edit:"
internal const val NEW = "new"
