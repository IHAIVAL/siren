package com.oneuibook.siren.next.desktop.app

import android.content.SharedPreferences
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.desktop.PcLibrary
import com.oneuibook.siren.next.desktop.PcSettings
import com.oneuibook.siren.next.desktop.PcVault
import com.oneuibook.siren.next.spotify.SpotifyAuth
import java.util.Base64

/** What 0.1.x kept its own way, its sign-in and folders, is where the shared screens look for it from now on. */
internal fun takeOver(vault: PcVault, settings: PcSettings, prefs: SharedPreferences) {
    val id = vault["spotify_client"]
    val token = vault["spotify_refresh"]
    if (id != null && !prefs.contains("client_id")) {
        prefs.edit().putString("client_id", id).apply()
        if (token != null && SecureVault.put(prefs, "refresh_token", token)) prefs.edit().putString("granted_scope", SpotifyAuth.SCOPES).apply()
    }
    if (id != null) { vault.set("spotify_client", null); vault.set("spotify_refresh", null) }
    settings["music_folders"]?.let { l ->
        if (!prefs.contains(PcLibrary.FOLDERS)) prefs.edit().putString(PcLibrary.FOLDERS, l).apply()
        settings["music_folders"] = null
    }
}

/** The user's secrets, sealed by Windows for this Windows user (DPAPI); on another computer or as another user they do not open. */
internal object Dpapi : SecureVault.Seal {
    override fun seal(plain: String): String? = runCatching { Base64.getEncoder().encodeToString(com.oneuibook.siren.next.desktop.ffi.seal(plain.encodeToByteArray())) }.getOrNull()
    override fun open(sealed: String): String? = runCatching { com.oneuibook.siren.next.desktop.ffi.unseal(Base64.getDecoder().decode(sealed)).decodeToString() }.getOrNull()
}

/** [said] without which song it was about: the report's own promise (pc_report_note). */
internal fun songless(said: String): String = said.replace(Regex("\\bvideo [\\w-]{11}(?![\\w-])"), "a song")
