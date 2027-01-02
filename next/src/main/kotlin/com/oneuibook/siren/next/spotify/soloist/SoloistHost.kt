package com.oneuibook.siren.next.spotify.soloist

import java.io.IOException

/**
 * What [SpotifySoloist] asks of the machine that Siren runs on: the program from Spotify and what it keeps there, the player
 * it runs as, the way to it, and how loud it is. Its rules and its words are the same everywhere; a PC and a phone differ in
 * here. What waits for programs or the network is called on [SpotifySoloist]'s own threads, one thing at a time but for
 * [Fetching.run]; on the window's thread only [connectName], [hasProgram], [fetch], [Player.account] and [Player.volume] are.
 */
interface SoloistHost {
    /** This device's name on Spotify Connect: Siren's web player here has the same one. */
    val connectName: String

    // ---- what is here

    val hasProgram: Boolean
    /** A newer program was looked at and waits for [swap]. */
    val hasNew: Boolean
    val hasKey: Boolean

    /** The app starts: what earlier runs left behind is put in order. */
    fun begin()

    /** The newest program from Spotify's server, on its way once it is [Fetching.run]; for a press of the user's only. */
    fun fetch(): Fetching

    interface Fetching {
        /** Waits until all of it is here, for [takeFetched] (null), or says what went wrong. [said] gets the part that is here, 0–1. */
        fun run(said: (Float) -> Unit): SoloistTrouble?
        /** From any thread: nobody wants it any more. */
        fun stop()
    }

    /** Looks at what was fetched, which is gone then; null: all is well, and it waits for [swap]. What is there runs on. */
    fun takeFetched(): SoloistTrouble?
    fun dropFetched()

    /** The program taken last is the one from now on; none may run. */
    fun swap(): Boolean

    /** What the program says it is; null: there is none, or it says nothing. */
    fun version(): SoloistText.Version?

    /** [key] ([SoloistText.keyLine]) into Soloist's own store, once: nothing of it stays here. The caller wipes it. No program may run. */
    fun saveKey(key: ByteArray): SoloistTrouble?

    /** Takes away all that is here: the program, the key, the account's session, the cache. No program may run. */
    fun erase(): Boolean

    // ---- running it

    /** Whether the next [play] has Spotify even out how loud its songs are ([SoloistText.leveling]); false: as they come. */
    var leveled: Boolean

    /**
     * The player, named [connectName] on Spotify Connect; the one before has ended. Throws [IOException] when the system does not
     * start it. One that ended at once, for something it was started with, is started without that the next time.
     */
    fun play(): Player

    /**
     * Forgets the account it has for the one that picks [connectName] in Spotify's app next. A program that waits for that and
     * ends then; or null where the player itself does it: it is started as ever, and is told by [Player.account] that it has
     * none. Throws like [play].
     */
    fun pair(): Program?

    /** A program of Soloist's that was started. It ends with Siren, in whatever way that ends; closing it waits until it has. */
    interface Program : AutoCloseable {
        /** What it ended with; null: it runs. */
        val exit: Int?
        /** Reads what it writes until it ends, so that it can go on, and keeps none of it. Then [exit], -1 when that is not known. */
        fun drain(): Int
        /** Asks it to end and does not wait, from any thread. */
        fun stop()
    }

    /** The one that plays. */
    interface Player : Program {
        /** Its socket; null: nobody answers there yet. [said] gets each message, [gone] is called when no more can come; both on a thread of the socket's. */
        fun socket(said: (String) -> Unit, gone: () -> Unit): Socket?
        /** How loud it is, 0–1, on any thread; what comes a moment after its end does nothing. */
        fun level(k: Float)
        /** While it plays: a sound it begins is as loud as the last [level]. */
        fun watch(on: Boolean) {}
        /** It has an account now, or has none and waits for one: told as it says so, on the window's thread. */
        fun account(there: Boolean) {}
        /** Its own level, 0–100, as Spotify's apps show it for this device: told when it says another one, on the window's thread. */
        fun volume(n: Int) {}
    }

    /** The way to the player, on this device only. */
    interface Socket : AutoCloseable {
        /** False: it is gone. Waits until [text] is on its way. */
        fun send(text: String): Boolean
    }
}
