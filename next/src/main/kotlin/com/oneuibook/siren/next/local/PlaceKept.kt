package com.oneuibook.siren.next.local

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.Setting
import com.oneuibook.siren.next.state.keep

/**
 * Where the on-device song is, kept every 3 to 4 s while it plays (siren-play's phone.rs). 12-25 (battery): it was kept
 * among all the settings ([all]), and Android writes that whole file anew each time anything in it changes: the queue's
 * songs, the liked ones and all. It is in a file of its own now ([place]), with which queue it belongs to; the settings
 * have it too, as of the last time the queue itself was kept (a queue from a backup, or from an app before this one).
 */
internal class PlaceKept(private val all: SharedPreferences, private val place: SharedPreferences) {
    fun keep(settings: List<Setting>) {
        val pos = settings.firstNotNullOfOrNull { (it as? Setting.Long)?.takeIf { s -> s.name == POS } }
        all.keep(if (pos == null || settings.any { it.name() == IDS }) settings else settings - pos)
        if (pos != null) place.edit().putLong(POS, pos.v).putInt(OF, queue()).apply()
    }

    fun pos(or: Long): Long = if (place.contains(OF) && place.getInt(OF, 0) == queue()) place.getLong(POS, or) else all.getLong(POS, or)

    /** The kept queue and the song in it, as a number. (The text is the settings' own, its hash worked out once.) */
    private fun queue(): Int = (all.getString(IDS, null)?.hashCode() ?: 0) * 31 + all.getInt(INDEX, 0)

    private fun Setting.name(): String = when (this) {
        is Setting.Text -> name
        is Setting.Flag -> name
        is Setting.Number -> name
        is Setting.Long -> name
    }

    companion object {
        /** siren-play's names (phone.rs). */
        const val POS = "lq_pos"
        private const val IDS = "lq_ids"
        private const val INDEX = "lq_index"
        /** The queue [POS] belongs to. */
        private const val OF = "lq_pos_of"
        const val FILE = "siren_place"
    }
}
