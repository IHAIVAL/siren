package com.oneuibook.siren.next.preview

import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What is heard of a song. */
sealed interface PreviewClip {
    /** Spotify's own 30 seconds of it, whole: the public MP3 at [url], held in memory alone. */
    data class Public(val url: String) : PreviewClip
    /** 30 seconds of the YouTube Music song [videoId], from its stream. */
    data class Ytm(val videoId: String) : PreviewClip
    /** 30 seconds of a file of the user's own. */
    data class Mine(val song: LocalSong) : PreviewClip

    companion object {
        /**
         * Where [s] can be heard, the first that answers being taken (each may ask the network): a Spotify song from its
         * public 30 seconds, else from the same song on YouTube Music (user card 12-26 14:23 KST "Spotify 30초 클립 쓰기").
         */
        fun ways(m: BrowseModel, s: PreviewSong): List<() -> PreviewClip?> = when (s.source) {
            Source.SPOTIFY -> listOf(
                { m.spotify.web?.preview(s.item.id)?.url?.let(::Public) },
                { m.elsewhere?.find(s.item, Source.YTM)?.removePrefix("ytm:")?.let(::Ytm) },
            )
            Source.YTM -> listOf({ Ytm(s.item.id) })
            Source.LOCAL -> listOf({ m.local?.byId()?.get(s.item.id)?.let(::Mine) })
        }
    }
}

/** One preview being heard, beside the player and never by it: no queue, history or scrobble hears of it. Main thread, its answers too. */
interface PreviewVoice {
    /** Opens it to stand at [at] ms, silent; [ended]: it was heard to its end; [failed]: it can't be opened, or broke off. */
    fun prepare(at: Long, ready: () -> Unit, ended: () -> Unit, failed: () -> Unit)
    fun play(fadeMs: Int)
    fun pause(fadeMs: Int)
    fun seek(ms: Long)
    val position: Long
    /** ms; 0 before it is known. */
    val duration: Long
    /** Lets it go; one that sounds fades out first. */
    fun release(fadeMs: Int)
}

/** The device's sound for the previews (the phone's engine and audio focus, the PC's engine). */
interface PreviewSound {
    fun open(clip: PreviewClip): PreviewVoice?
    /** The sound is asked for as long as previews are heard; [lost]: another app has it, or the headphones went. */
    fun take(lost: (Lost) -> Unit): Boolean
    fun letGo()

    enum class Lost { FOR_NOW, FOR_GOOD }
}

/** What the feed asks of the player it stands beside. */
interface PreviewPlayer {
    /** The player sounds on this device now (another device's sound is none of the feed's). */
    val sounds: Boolean
    val sounding: Flow<Boolean>
    /** Its song fades out and pauses, to go on when the feed is left. */
    fun aside()
    /** The feed was left: the song that stopped for it goes on. */
    fun back()
    /** That song is not to go on by itself any more. */
    fun stay()
    /** [item] plays from its start, with what was to come after it; false: there is nothing it could be put into. */
    fun playNow(item: BrowseItem): Boolean

    class Of(private val app: SirenApp) : PreviewPlayer {
        override val sounds: Boolean get() = app.store.value.let { it.playback.playing && !it.output.remote }
        override val sounding: Flow<Boolean> = app.store.state.map { it.playback.playing && !it.output.remote }.distinctUntilChanged()
        override fun aside() = app.play.stepAside()
        override fun back() = app.play.stepBack()
        override fun stay() = app.play.stayAside()
        override fun playNow(item: BrowseItem): Boolean = Entry.fromItem(item)?.let { app.play.playNow(it) } ?: false
    }
}
