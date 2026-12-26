package com.oneuibook.siren.next.browse

import android.content.Context
import android.net.Uri

/** Reads every document picked on the phone (a ZIP or a JSON file; [SpotifyHistory]). Off the main thread. */
fun SpotifyHistory.read(c: Context, uris: List<Uri>): SpotifyHistory.Read {
    val parts = ArrayList<SpotifyHistory.Read>()
    for (u in uris) runCatching { c.contentResolver.openInputStream(u)?.let { parts += readFile(nameOf(c, u), it) } }
    return merge(parts)
}

private fun nameOf(c: Context, u: Uri): String = runCatching {
    c.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
        if (cur.moveToFirst()) cur.getString(0) else null
    }
}.getOrNull() ?: u.lastPathSegment.orEmpty()
