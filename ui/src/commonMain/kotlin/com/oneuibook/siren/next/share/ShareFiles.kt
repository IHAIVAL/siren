package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.core.ffi.SoundFile
import com.oneuibook.siren.next.local.LocalSong

/**
 * How this device gets at the user's own songs, for sharing (docs/SHARE_SOUND_PLAN.md 5, 6): the phone's
 * share/PhoneFiles, the PC's desktop/…/share/PcFiles. Only [barred] is for the main thread.
 */
interface ShareFiles {
    enum class Barred {
        /** Music servers are not asked on the network there is now. */
        WIFI,
        /** Its server can't be had. */
        AWAY,
    }

    /** Why [song] can't be read now; null: it can. */
    fun barred(song: LocalSong): Barred?

    /** [song] open for its sound. */
    fun sound(song: LocalSong): Sounding

    /** [song]'s bytes, to be sent on. */
    fun bytes(song: LocalSong): SongBytes

    /** [shut] ends whatever waits for its bytes. */
    class Sounding(val file: SoundFile, val shut: () -> Unit)
}

/** A song file as it is. */
interface SongBytes : AutoCloseable {
    val size: Long

    /** Up to [n] bytes from [at] on; none at the end. */
    fun read(at: Long, n: Int): ByteArray
}
