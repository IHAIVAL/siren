package com.oneuibook.siren.next.local

/** The player of the user's own files, for what the lists and a song's video ask of it. The PC app builds the phone's in its place. */
class LocalPlayback {
    /** Whether a song's file is there to play now; set by the PC app. */
    @Volatile var playable: (LocalSong) -> Boolean = { true }
    /** Nothing plays here. */
    fun sync() {}
}
