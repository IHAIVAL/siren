package com.oneuibook.siren.next.net

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaDataSource
import android.media.MediaMetadataRetriever
import android.os.Build
import com.oneuibook.siren.next.link.Link

/** What [NetMusic] needs of the device it runs on: the phone's (the PC's: desktop/…/net/NetDevice.kt). */
internal object NetDevice {
    /** The kinds of server there can be here, the first being what a new one starts as. */
    val KINDS = NetServer.KINDS

    const val PERMISSION = Link.PERMISSION

    /** Android 17 (targetSdk 37): a server on the home network is behind the permission Siren 링크 uses too. */
    fun permitted(app: Context): Boolean = Build.VERSION.SDK_INT < 37 || app.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** A file's tags, read from its first bytes by the platform's reader. */
    fun tags(s: MediaDataSource): NetTags? = read(s) { mmr ->
        fun s(k: Int) = mmr.extractMetadata(k)?.trim().orEmpty()
        fun n(k: Int) = s(k).substringBefore('/').trim().toIntOrNull() ?: 0
        NetTags(s(MediaMetadataRetriever.METADATA_KEY_TITLE), s(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            s(MediaMetadataRetriever.METADATA_KEY_ALBUM), s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            n(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER), n(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
            s(MediaMetadataRetriever.METADATA_KEY_DURATION).toLongOrNull() ?: 0L)
    }

    /** The picture inside a song file, or null. */
    fun picture(s: MediaDataSource): ByteArray? = read(s) { it.embeddedPicture }

    private fun <T> read(s: MediaDataSource, f: (MediaMetadataRetriever) -> T): T {
        val mmr = MediaMetadataRetriever()
        return try { mmr.setDataSource(s); f(mmr) } finally { runCatching { mmr.release() } }
    }
}
