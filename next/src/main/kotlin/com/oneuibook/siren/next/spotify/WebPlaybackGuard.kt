package com.oneuibook.siren.next.spotify

import android.net.Uri
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale

/**
 * Security of the hidden Web Playback page (CLAUDE.md "WebView 오리진 허용 목록과 브리지 nonce", same level as the old app):
 * the page's own origin is a local name that is never fetched; frames may come from Spotify's hosts only; every bridge
 * call carries a nonce made fresh for each page.
 */
object WebPlaybackGuard {
    const val LOCAL_HOST = "siren.local"
    const val BASE_URL = "https://$LOCAL_HOST/"

    fun newNonce(): String {
        val b = ByteArray(16)
        SecureRandom().nextBytes(b)
        return android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE or android.util.Base64.NO_PADDING)
    }

    fun nonceMatches(expected: String?, candidate: String?): Boolean =
        expected != null && candidate != null && MessageDigest.isEqual(expected.toByteArray(), candidate.toByteArray())

    private fun host(u: Uri?): String? =
        if (u == null || !"https".equals(u.scheme, ignoreCase = true)) null else u.host?.lowercase(Locale.ROOT)

    /** Spotify's SDK and playback hosts (https only). */
    fun trustedOrigin(u: Uri?): Boolean {
        val h = host(u) ?: return false
        return h == LOCAL_HOST || listOf("scdn.co", "spotify.com", "spotifycdn.com").any { h == it || h.endsWith(".$it") }
    }

    /** The main frame never leaves the local page; frames only to [trustedOrigin]. */
    fun allowNavigation(mainFrame: Boolean, u: Uri?): Boolean {
        val h = host(u) ?: return false
        return if (mainFrame) h == LOCAL_HOST else trustedOrigin(u)
    }

    /** "Siren Next (갤럭시 Z 폴드6)": the Connect name, cut to 36 characters, no line breaks. */
    fun deviceName(label: String?, prefix: String): String {
        val clean = label?.replace(Regex("[\\r\\n\\t]+"), " ")?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("unknown", ignoreCase = true)) return prefix
        return "$prefix (${clean.take(36).trim()})"
    }

    /** The name inside the page's script string: no quote, backslash, tag or line break can get out of it. */
    fun jsSafe(s: String): String =
        s.replace("\\", "\\\\").replace("'", "\\'").replace("\r", "").replace("\n", "").replace("<", "").replace(">", "")
}
