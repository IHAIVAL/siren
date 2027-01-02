package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Added
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.core.ffi.ListSong
import com.oneuibook.siren.next.core.ffi.Note
import com.oneuibook.siren.next.core.ffi.PhoneSong
import com.oneuibook.siren.next.core.ffi.PlayHost
import com.oneuibook.siren.next.core.ffi.Problem
import com.oneuibook.siren.next.core.ffi.Said
import com.oneuibook.siren.next.core.ffi.StandInList
import com.oneuibook.siren.next.core.ffi.unplugPausesSpotify as coreUnplugPausesSpotify
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.core.ffi.Entry as CoreEntry

/**
 * The one way to the player's commands, whichever source has the song: the core decides (siren-play's router.rs, with
 * 폴백 모드 in stand_in.rs, a shared playlist's queue in shared.rs and the sleep timer in sleep.rs) and asks the app for
 * what it needs ([Host]). Starting one source lets the other go, so two never sound together. Main thread.
 */
class PlayRouter(private val local: LocalPlayback, spotify: SpotifyPlayback, private val app: Host = object : Host {}) : PlayerControls {
    /** What the players' brain asks of the app around it. */
    interface Host {
        fun io(job: () -> Unit) {}
        fun main(job: () -> Unit) {}
        /** A short note on screen; [title]: the song it is about. */
        fun say(res: Int, title: String? = null) {}
        /** A song that is not Spotify's was picked while a speaker plays Spotify: said with the speaker's name. */
        fun onlySpotify() {}

        /** 재생 우선순위 as it is kept ([PlayOrder]). */
        fun order(): String = ""
        /** 폴백 모드 is on and YouTube Music signed in to. */
        fun fallbackOn(): Boolean = false
        /** The Spotify account's kind, as last read. */
        fun product(): String? = null
        /** Songs may be looked up before their turn. */
        fun looksAhead(): Boolean = false
        /** [w] on YouTube Music (a worker thread). */
        fun lookUp(w: YtmFallback.Want): YtmFallback.Found = YtmFallback.Found.Failed
        /** The stream of a song found before its turn is asked for (a worker thread). */
        fun prepare(videoId: String) {}
        /** The name and picture of a playlist or album (a worker thread). */
        fun place(uri: String): Pair<String, String?>? = null
        /** A row of 이어서 재생 is played from: the rows before it and itself go. */
        fun playedFrom(i: Int) {}
        /** A play that went nowhere, and nothing else plays the song instead: said on screen. */
        fun problem(p: SpotifyPlayback.Problem) {}

        /** The phone's songs have been read. */
        fun libraryRead(): Boolean = false
        /** The file of a shared playlist's song, when it is still on the phone. */
        fun file(e: Entry): LocalSong? = null
        /** [s], whose file is on another of the user's devices, about to be played from there: as the app knows it from now on. */
        fun borrowed(s: LocalSong): LocalSong = s
        fun loggedIn(): Boolean = true
        /** The same song among the phone's music, or null. */
        fun findLocal(e: Entry): Entry? = null
        /** The same song on Spotify, or null; [done] on the main thread. */
        fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) {}
        /**
         * Only the name matched (no same ISRC): asks before [same] plays in [e]'s place (roadmap P3, user "이름만 같은 곡은
         * 확인 후 재생"); [answer] on the main thread, true to play it.
         */
        fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) {}

        /** The sleep timer's fade: the level of Spotify's sound on this phone. */
        fun pageLevel(k: Float) {}
    }

    /**
     * Siren 링크 (plan §5, the third way): while this device is another Siren's remote, the buttons go to that device
     * and a new play is played over there.
     */
    interface Remote {
        val on: Boolean
        fun far(what: Far)
    }
    var remote: Remote? = null
    private val far: Remote? get() = remote?.takeIf { it.on }

    private val brain = local.brain
    /** The app's own queue: a shared playlist, or a list a song of another source was put into. */
    val mixed = MixedQueue(brain)
    val sleep = SleepTimer(brain)

    init { brain.join(spotify.player, YtmFallback.songs, Asked()) }

    val localOwns: Boolean get() = local.owns

    override fun toggle() = brain.toggle()
    override fun next() = brain.next()
    override fun previous() = brain.previous()
    /** The song before from anywhere in this one, where [previous] goes to its start first (a swipe on the cover). */
    fun previousSong() = brain.previousSong()
    override fun seek(ms: Long) = brain.seek(ms)
    override fun toggleShuffle() = brain.toggleShuffle()
    override fun cycleRepeat() = brain.cycleRepeat()

    /** Off → all → one; the mode it is now. */
    fun repeat(): RepeatMode {
        val was = if (far != null || local.owns) local.shownRepeat else local.wantedRepeat
        brain.cycleRepeat()
        return nextRepeat(was)
    }

    /** [positionMs], [here]: a song handed over from another Siren (2.10.3, [SpotifyPlayback.playContext]). */
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long = 0, here: Boolean = false) =
        brain.playContext(contextUri.wire(), offsetUri?.wire(), fallbackUris.wire(), fallbackIndex, positionMs, here)

    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false) = brain.playUris(uris.wire(), index, positionMs, here)

    /** On-device songs from the [index]-th; [sourceKey] / [sourceTitle]: the album or artist they are played from. */
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false) =
        brain.playPhone(list.map { it.core() }, index, sourceKey?.wire(), sourceTitle?.wire(), shuffle)

    /**
     * [e] right after the playing song, or (not [next]) after those put there before: in the list that plays when its player
     * has [e] too, else what plays becomes the app's queue, the playing song not cut. [Added.BY_SPOTIFY]: Spotify is asked.
     */
    fun enqueue(e: Entry, next: Boolean): Added = brain.enqueue(e.wire(), next)
    /** The same with several, in their order. */
    fun enqueueAll(l: List<Entry>, next: Boolean): Added = brain.enqueueAll(l.map { it.wire() }, next)

    /** A YouTube Music song's radio (user 12-12): [seed] plays, its radio follows, named [name]. */
    fun playYtmRadio(seed: LocalSong, name: String) = brain.playRadio(seed.core(), name.wire())

    /** A row of 이어서 재생 tapped (old Player.playFromActiveQueue, diff item 29): that song plays, with the list after it. */
    fun playFromQueue(i: Int) = brain.jump(i)

    /** The Spotify list playing, as 폴백 모드 follows it, and the song a stand-in plays for (for the tests). */
    internal fun standInFor(): StandInList = brain.standInList()

    /** The playing song plays in another's place. */
    val standingIn: Boolean get() = brain.standingIn()

    /** "이 곡이 아니에요": the song playing in another's place is not it; another is looked for. */
    fun notThis() = brain.notThis()

    /** 폴백 모드's list is put away: nothing of it goes on here. */
    fun clearStandIn() = brain.clearStandIn()

    /** [e] plays now, from its start, with what was to come after it; false: nothing plays here that it could be put into. */
    fun playNow(e: Entry): Boolean = brain.playNow(e.wire())

    // (the preview feed, preview/PreviewFeed.kt: it sounds beside the player, whose song waits for it)
    fun stepAside() = brain.stepAside()
    fun stepBack() = brain.stepBack()
    fun stayAside() = brain.stayAside()

    /**
     * Headphones unplugged (or a Bluetooth headset gone) while Spotify plays in Siren's own player (this device): pause,
     * as for on-device songs (old PlaybackGuard: Settings > 재생 > 이어폰을 빼면 일시정지). On-device songs are paused by
     * [LocalPlayback.onNoisy].
     */
    fun onNoisy(on: Boolean) = brain.unplugged(on)

    /** A play of Spotify's that went nowhere: 폴백 모드 plays the song, or [Host.problem] says so. */
    fun problem(p: SpotifyPlayback.Problem) = brain.problem(Problem(p.code, p.detail.wire(), p.message.wire(), p.reason.wire()))

    /** On every state, and once a second: 폴백 모드's watch over Spotify's song. */
    fun watch() = brain.watchSpotify()

    /** On every state: the queue that plays lays where it plays from and its next songs over it. */
    fun follow() = brain.follow()

    /** What the core asks, in its own types. */
    private inner class Asked : PlayHost {
        override fun remote() = far != null
        override fun far(what: Far) { remote?.far(what) }

        override fun order() = app.order()
        override fun fallbackOn() = app.fallbackOn()
        override fun product() = app.product()?.wire()
        override fun looksAhead() = app.looksAhead()
        override fun lookUp(w: ListSong, ticket: ULong?, prepare: Boolean) = app.io {
            val f = app.lookUp(YtmFallback.Want.of(w))
            val y = (f as? YtmFallback.Found.Song)?.item
            if (prepare) {
                YtmFallback.log.add("looked up ahead '${w.title.take(40)}': " + (if (y != null) "found" else if (f is YtmFallback.Found.None) "not there" else "no answer"))
                if (y != null) app.prepare(y.id)
            }
            if (ticket != null) {
                // (b97: what YouTube Music says the row is, for the self test: a song's audio, a music video or an upload)
                if (y != null) YtmStream.noteType(y.id, y.videoType)
                app.main { brain.lookedUp(ticket, f.core()) }
            }
        }
        override fun namePlace(uri: String, ticket: ULong) = app.io {
            app.place(uri)?.let { (name, art) -> app.main { brain.placeNamed(ticket, name.wire(), art?.wire()) } }
        }
        override fun say(what: Said, title: String) = app.say(when (what) {
            Said.LOOKING -> R.string.fallback_looking
            Said.NOT_THERE -> R.string.fallback_none
            Said.NO_ANSWER -> R.string.fallback_failed
        }, title)
        override fun playedFrom(row: Int) = app.playedFrom(row)
        override fun problem(p: Problem) = app.problem(SpotifyPlayback.Problem(p.code, p.detail, p.message, p.reason))

        override fun note(n: Note) = if (n == Note.OnlySpotify) app.onlySpotify() else app.say(when (n) {
            Note.LoginNeeded -> R.string.login_needed
            Note.NotFound -> R.string.upl_not_found
            Note.FromYtm -> R.string.upl_fallback_ytm
            Note.OnlySpotify -> R.string.queue_only_spotify
            is Note.FromPhone -> if (n.named) R.string.upl_fallback_local_name else R.string.upl_fallback_local
            is Note.FromSpotify -> if (n.named) R.string.upl_fallback_spotify_name else R.string.upl_fallback_spotify
        })
        override fun libraryRead() = app.libraryRead()
        override fun file(e: CoreEntry): PhoneSong? =
            (app.file(Entry.of(e)) ?: LocalSong.lent(e.id, e.title, e.artist, e.album, e.durationMs, "")?.let(app::borrowed))?.core()
        override fun loggedIn() = app.loggedIn()
        override fun findLocal(e: CoreEntry): CoreEntry? = app.findLocal(Entry.of(e)).also { looked(e, "local", it) }?.wire()
        override fun findOnSpotify(e: CoreEntry, ticket: ULong) = app.findOnSpotify(Entry.of(e)) { looked(e, "spotify", it); brain.foundOnSpotify(ticket, it?.wire()) }
        private fun looked(e: CoreEntry, on: String, found: Entry?) = EventLogs.looked(e.title, e.source, on, found?.trackId()?.value)
        override fun confirm(e: CoreEntry, same: CoreEntry, ticket: ULong) = app.confirm(Entry.of(e), Entry.of(same)) { brain.answered(ticket, it) }

        override fun pageLevel(k: Float) = app.pageLevel(k)
    }

    companion object {
        fun nextRepeat(r: RepeatMode) = when (r) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }

        fun unplugPausesSpotify(on: Boolean, localOwns: Boolean, inApp: Boolean, playing: Boolean) = coreUnplugPausesSpotify(on, localOwns, inApp, playing)
    }
}
