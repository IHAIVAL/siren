package com.oneuibook.siren.next.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Caption
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.spotify.SpotifyAuth

/**
 * Spotify first-time setup, step by step (old Settings.SetupGuidePage + SettingsCompose.SetupGuide, user 12-02 "ㅇㅇ" to
 * the first-run guide before the alpha): every friend makes their own Spotify developer app (the daily request limit is
 * per Client ID), copies the redirect URI, pastes the Client ID (checked: 32 hex digits), and signs in. Below: what to do
 * when the limit runs out, and when it does not work. Without a Client ID the sign-in buttons and the tour's end lead here.
 */
object SetupGuide {
    const val DASHBOARD = "https://developer.spotify.com/dashboard"

    /** A Client ID in pasted text (the label or the dashboard's address around it is fine), lower case, or null (old findClientId). */
    fun findClientId(text: CharSequence?): String? {
        if (text == null) return null
        val m = Regex("(?<![0-9A-Fa-f])[0-9A-Fa-f]{32}(?![0-9A-Fa-f])").find(text) ?: return null
        return m.value.lowercase(java.util.Locale.ROOT)
    }

    enum class Paste { EMPTY, INVALID, SAVED }

    /**
     * The clipboard's text as the Client ID (old saveClientId with loginAfter = false): nothing there, not an ID, or saved.
     * [signedOut] runs when the new ID dropped a sign-in (another developer app's token is refused).
     */
    fun paste(auth: SpotifyAuth, clip: CharSequence?, signedOut: () -> Unit): Paste {
        val raw = clip?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return Paste.EMPTY
        val id = findClientId(raw) ?: return Paste.INVALID
        if (auth.switchClient(id)) signedOut()
        return Paste.SAVED
    }

    fun openDashboard(c: Context) {
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DASHBOARD)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
internal fun SetupGuidePage(m: BrowseModel, a: BrowseActions) {
    val ctx = LocalContext.current
    val auth = m.auth
    val clipboard = ctx.getSystemService(ClipboardManager::class.java)
    val profile by m.profile.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Caption(stringResource(R.string.guide_intro))
        // (another Siren of the user's has all this already)
        if (!m.loggedIn()) Group(null) { TakeRow(m) }
        Group(stringResource(R.string.guide_step1)) {
            GroupRow(stringResource(R.string.open_dashboard), BIcon.GLOBE, "developer.spotify.com", { SetupGuide.openDashboard(ctx) })
        }
        Caption(stringResource(R.string.guide_step1_note))
        val copied = stringResource(R.string.copied)
        Group(stringResource(R.string.guide_step2)) {
            GroupRow("Redirect URI", BIcon.LINK, SpotifyAuth.REDIRECT, {
                clipboard?.setPrimaryClip(ClipData.newPlainText("Redirect URI", SpotifyAuth.REDIRECT))
                Toast.makeText(ctx, copied, Toast.LENGTH_SHORT).show()
            })
        }
        Caption(stringResource(R.string.guide_step2_note, SpotifyAuth.REDIRECT))
        Group(stringResource(R.string.guide_step3)) {
            val id = if (tick >= 0) auth?.clientId.orEmpty() else ""
            GroupRow("Client ID", BIcon.KEY, if (id.isEmpty()) stringResource(R.string.not_set) else maskId(id))
            GroupRow(stringResource(R.string.guide_paste), BIcon.DOWNLOAD, onClick = {
                if (auth == null) return@GroupRow
                val clip = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)
                when (SetupGuide.paste(auth, clip) { m.logout(a) }) {
                    SetupGuide.Paste.EMPTY -> Toast.makeText(ctx, R.string.guide_clip_empty, Toast.LENGTH_LONG).show()
                    SetupGuide.Paste.INVALID -> Toast.makeText(ctx, R.string.guide_id_invalid, Toast.LENGTH_LONG).show()
                    SetupGuide.Paste.SAVED -> { Toast.makeText(ctx, R.string.guide_id_saved, Toast.LENGTH_LONG).show(); tick++ }
                }
            })
            // (old clientIdDialog: typed in; the account page's field, checked the same way)
            if (!typing) GroupRow(stringResource(R.string.guide_type), BIcon.KEY, onClick = { typing = true })
            else {
                val text = remember { TextFieldState(auth?.clientId.orEmpty()) }
                Field(text, "Client ID", stringResource(R.string.save)) {
                    if (auth == null) return@Field
                    val v = text.text.trim().toString()
                    if (v.isEmpty()) { if (auth.switchClient("")) m.logout(a); typing = false; tick++; return@Field }
                    val id = SetupGuide.findClientId(v)
                    if (id == null) { Toast.makeText(ctx, R.string.guide_id_invalid, Toast.LENGTH_LONG).show(); return@Field }
                    if (auth.switchClient(id)) { m.logout(a); Toast.makeText(ctx, R.string.client_id_relogin, Toast.LENGTH_LONG).show() }
                    typing = false; tick++
                }
            }
        }
        Caption(stringResource(R.string.guide_step3_note))
        Group(stringResource(R.string.guide_step4)) {
            if (tick >= 0 && m.loggedIn()) {
                GroupRow(profile?.name?.ifEmpty { null } ?: stringResource(R.string.connected), BIcon.CHECK)
            } else {
                val configured = auth?.configured == true
                val need = stringResource(R.string.guide_need_id)
                GroupRow(stringResource(R.string.connect_spotify), BIcon.LINK, if (configured) null else need, {
                    if (!configured) Toast.makeText(ctx, need, Toast.LENGTH_LONG).show() else a.login()
                })
            }
        }
        Caption(stringResource(R.string.guide_step4_note))
        // (API_MIN_PLAN B4: the web player's sign-in is step 5 of the first-run guide: without it every library list goes to
        // the developer API; old SetupGuide had it under the request limit's group, PORT_PLAN P6)
        Group(stringResource(R.string.guide_quota)) { WebSignInRow(ctx, tick) { tick++ } }
        Caption(stringResource(R.string.guide_quota_note))
        Group(stringResource(R.string.guide_trouble)) {
            GroupRow(stringResource(R.string.open_dashboard), BIcon.GLOBE, onClick = { SetupGuide.openDashboard(ctx) })
        }
        Caption(stringResource(R.string.guide_trouble_note, SpotifyAuth.REDIRECT))
    }
}

internal fun maskId(id: String) = if (id.length <= 8) id else id.take(4) + "…" + id.takeLast(4)
