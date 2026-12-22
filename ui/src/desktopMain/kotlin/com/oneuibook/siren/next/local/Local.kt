package com.oneuibook.siren.next.local

/** Which pictures are files of this computer's own (the phone's has its media store's too). */
object LocalArt { fun isLocal(key: String?): Boolean = key != null && key.startsWith("file://") }

/** The player of the user's own files, for the one thing the lists ask of it. */
class LocalPlayback internal constructor() {
    /** Whether a song's file is there to play now; set by the PC app. */
    @Volatile var playable: (LocalSong) -> Boolean = { true }
}
