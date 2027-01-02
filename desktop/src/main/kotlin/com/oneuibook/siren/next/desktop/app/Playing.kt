package com.oneuibook.siren.next.desktop.app

import android.content.Context
import android.os.SystemClock
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.ItemMenu
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.core.ffi.sharedSavedPlaylist
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcVoices
import com.oneuibook.siren.next.desktop.ffi.songQuality
import com.oneuibook.siren.next.desktop.main
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.PlaceKept
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.local.Voice
import com.oneuibook.siren.next.local.ofYtm
import com.oneuibook.siren.next.net.NetDevice
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.PlayReasons
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.soloist.OneSpotifyDevice
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmStream
import com.oneuibook.siren.next.ytm.quality
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap

/** The user's files, their music servers' songs and YouTube Music's, in the phone's player. */
internal fun PcApp.makeLocal() = LocalPlayback(store, folders, prefs,
    open = { t -> voiceOf(t, { way -> t.ytm?.let { google.coming.told(it, way) } }) { broken[t.trackId.value] = SystemClock.elapsedRealtime() } },
    // (Windows lets every app sound beside the others)
    focus = object : Focus { override fun request() = true; override fun abandon() {} },
    clock = SystemClock::elapsedRealtime,
    // (kept every few seconds: in a file of its own, as on the phone, and the one with the sign-ins and all settings is left alone)
    place = getSharedPreferences(PlaceKept.FILE, Context.MODE_PRIVATE),
    quality = { t, done -> io.execute { val q = qualityOf(t); main.post { done(q) } } },
    sound = LocalSound(prefs) { uri, done ->
        // (a file of this PC's is a "net:" song too, see PcLibrary)
        val id = "local:" + uri.replaceFirst(':', '.')
        LocalSong.farSong(id)?.let { n -> ReplayGain.loadNet(uri, net.size(n), { from, len -> net.part(n, from, len) }, io, { main.post(it) }, done) }
            ?: folders.file(id)?.let { File(it.file) }?.let { f -> ReplayGain.loadNet(uri, f.length(), { from, len -> part(f, from, len) }, io, { main.post(it) }, done) }
    },
    later = { ms, f -> main.postDelayed(f, ms) }).also { l ->
    l.playable = ::plays
    // (of a YouTube Music song the window says why, and keeps saying it: [SongNote])
    l.onFailed = {
        val id = store.value.track?.id
        if (id?.source == Source.YTM) noted(getString(R.string.playback_failed))
        else if (id == null || !link.sayFailed(id.value)) say(getString(if (id != null && LocalSong.farSong(id.value) != null) R.string.playback_failed else R.string.pc_file_failed))
    }
    l.onUnreachable = { t ->
        if (t?.server != null) { say(getString(R.string.net_away)); net.check(again = true) } else if (t?.lender == null || !link.sayAway(t)) say(getString(R.string.pc_file_failed))
    }
    // (of those later in the queue only the ones on another device are asked for, whatever stands with them)
    l.onAhead = { now, next, later -> net.playing(now.far, next?.far, later) }
    l.onStreamHeld = { if (store.value.track?.let { link.sayHeld(it.id.value) } != true) say(getString(R.string.stream_held)) }
    l.radio = { seed, page, done ->
        io.execute {
            val r = runCatching { if (page != null) ytmRadio.more(page) else ytmRadio.start(seed.ytm!!) }.getOrNull()
            val songs = r?.songs.orEmpty().map { LocalSong.ofYtm(it) }
            main.post { done(songs, r?.continuation) }
        }
    }
    l.onTakeOver = connect::yieldToOther
    // (the song stands where it was and goes on from there when asked)
    voices.onNoOutput = { previews.outputGone(); l.pauseNow(); l.sync(); say(getString(R.string.pc_no_output)) }
    // (독점 출력, Exclusive.kt)
    l.wired = out
    voices.onRules = { l.soundChanged(); l.queueChanged() }
    voices.onPulled = { picked ->
        previews.outputGone()
        l.onNoisy()
        if (picked) outputs.picked?.let { say(getString(R.string.pc_output_gone, nameOf(it))) }
    }
    voices.onShared = { why -> say(getString(R.string.pc_excl_shared, getString(wordsOf(why)))) }
}

/** What [t] sounds from, or null where it is not. [way]: how a stream of YouTube Music's comes, [bad]: the file could not be opened. */
internal fun PcApp.voiceOf(t: LocalSong, way: (PcVoices.Way) -> Unit = {}, bad: () -> Unit = {}): Voice? =
    t.ytm?.let { ytmVoice(it, way) }
        ?: t.far?.let { n -> voices.server(net.stream(n)) }
        ?: folders.file(t.trackId.value)?.let { f -> voices.file(f.file, bad) }

/** The YouTube Music song [video], from its stream. */
internal fun PcApp.ytmVoice(video: String, way: (PcVoices.Way) -> Unit = {}): Voice = voices.stream(way) { if (!YtmStream.ready(video)) google.ask(); YtmStream.open(video) }

/** Whether [t] can play now: a server's, or another device's, when its server is there or it was kept here, a file's when it is there and opened. */
private fun PcApp.plays(t: LocalSong): Boolean = t.far?.let(net::playable)
    ?: (t.net == null || folders.file(t.trackId.value) != null && broken[t.trackId.value].let { it == null || SystemClock.elapsedRealtime() - it > BROKEN_MS })

/** A list shows a song Spotify can't play: whether YouTube Music has it, one after the other, a few waiting at most (the phone's). */
internal fun PcApp.marker(): (YtmFallback.Want) -> Unit {
    val io = one("siren-marks")
    val marks: MutableSet<String> = ConcurrentHashMap.newKeySet()
    return { w -> if (YtmFallback.on(prefs) && marks.size < 6 && marks.add(w.uri)) io.execute { try { sameSong.onYtm(w) } catch (_: Exception) {} finally { marks.remove(w.uri) } } }
}

private fun part(f: File, from: Long, len: Int): ByteArray? = runCatching {
    RandomAccessFile(f, "r").use { r -> r.seek(from.coerceAtLeast(0)); ByteArray(minOf(len.toLong(), r.length() - r.filePointer).toInt()).also(r::readFully) }
}.getOrNull()

/** The app's own queue as it was when the app last closed, back without playing (the phone's SirenApp.restoreMixed). */
internal fun PcApp.restoreMixed() {
    val saved = prefs.getString(MixedQueue.PREF_SAVED, null) ?: return
    if (store.value.playback.playing || play.mixed.isActive) return
    val of = sharedSavedPlaylist(saved.wire())
    val pl = of?.let(playlists::get)
    if (of != null && pl == null || !play.mixed.restore(saved, pl)) prefs.edit().remove(MixedQueue.PREF_SAVED).apply()
}

// ---- what the players' rules ask of this app

internal fun PcApp.hostOfPlays() = object : PlayRouter.Host {
    override fun io(job: () -> Unit) = this@hostOfPlays.io.execute(job)
    override fun main(job: () -> Unit) { this@hostOfPlays.main.post(job) }
    override fun say(res: Int, title: String?) = this@hostOfPlays.say(if (title == null) getString(res) else getString(res, title)).let {}
    override fun onlySpotify() {
        val name = com.oneuibook.siren.next.output.Outputs.nameOf(store.value.output, link.peers.value, link.friends.value)
        this@hostOfPlays.say(if (name.isBlank()) getString(R.string.queue_only_spotify) else getString(R.string.queue_only_spotify_on, name))
    }
    override fun order() = PlayOrder.kept(prefs)
    override fun fallbackOn() = YtmFallback.on(prefs)
    override fun product() = browse.profile.value?.product
    override fun looksAhead() = true
    override fun lookUp(w: YtmFallback.Want) = sameSong.onYtm(w)
    override fun prepare(videoId: String) { runCatching { YtmStream.resolve(videoId) } }
    override fun place(uri: String): Pair<String, String?>? {
        val p = uri.split(":")
        return runCatching { Items.item(browse.spotify.get(if (p[1] == "playlist") "/playlists/${p[2]}" else "/albums/${p[2]}")) }.getOrNull()?.let { it.title to it.image }
    }
    override fun playedFrom(i: Int) = upNext.playedFrom(i)
    override fun problem(p: SpotifyPlayback.Problem) { this@hostOfPlays.say(wordsOf(p)) }
    override fun pageLevel(k: Float) = loud.fadeTo(k)
    override fun libraryRead() = library.state.value.loaded
    override fun file(e: Entry) = folders.song("local:" + e.id) ?: library.songs.firstOrNull { it.uri == e.uri }
    override fun borrowed(s: LocalSong) = link.borrowed(s)
    override fun loggedIn() = auth.loggedIn
    override fun findLocal(e: Entry) = sameSong.onPhone(e)
    override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) = this@hostOfPlays.io.execute { val found = sameSong.onSpotify(e); main { done(found) } }
    override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) = browse.menu.ask(ItemMenu.Ask(
        title = getString(R.string.upl_ask_title), subtitle = getString(R.string.upl_ask_subtitle, same.title, same.artist), art = same.art.ifEmpty { e.art }.ifEmpty { null },
        yes = getString(if (same.local) R.string.upl_ask_yes_local else R.string.upl_ask_yes_spotify), no = getString(R.string.upl_ask_no), answer = answer))
}

/** Spotify's player speaks (the phone's SpotifyWebDevice.listener). */
internal fun PcApp.hearsSpotify() = object : OneSpotifyDevice.Listener {
    override fun onReady(deviceId: String) { loud.tellPage(); connect.onDeviceReady(deviceId); tellAge(); link.tellOfMe() }
    override fun onMoved(from: String, id: String, going: Boolean) {
        loud.tellPage()
        link.tellOfMe()
        val at = connect.reportedDevice?.id
        when {
            // (what plays is another source's, or another device's of the account)
            connect.yielded || at != null && at != from && at != id -> {}
            going -> goOn()
            at == null -> connect.onDeviceReady(id)
            !store.value.playback.playing -> connect.transfer(Device(id, device.connectName, "Computer"), play = false) {}
        }
    }
    override fun onNothingLoaded() = goOn()
    override fun onQuality() = link.tellOfMe()
    override fun onVolume() = link.tellOfMe()
    override fun onOptionRefused(shuffle: Boolean) = connect.optionRefused(shuffle)
    // (as the web player's refusals below: a seek goes once more, and only then it is said)
    override fun onRefused(command: String) {
        val quiet = !connect.inAppActive || connect.quietErrors()
        if (!quiet && command == SpotifySoloist.SEEK && connect.retryRefusedSeek()) return
        // (the bar and the button go back to what it does)
        device.askState()
        if (!quiet) say(getString(R.string.pc_spotify_failed))
    }
    override fun onState(state: SdkState) {
        connect.onSdkState(state)
        if (connect.inAppActive && !play.mixed.isActive) SpotifyMapping.trackOf(state)?.let { now -> upNext.fromPlayer(now.id, state.next.mapNotNull(SpotifyMapping::trackOf)) }
        play.mixed.onSpotifyState(state.trackId, state.paused, state.positionMs, state.durationMs)
    }
    override fun onNoState() = connect.onSdkLost()
    override fun onError(kind: String, message: String) {
        if (PlayReasons.quietPlayerError(kind, connect.inAppActive) || kind == "playback_error" && connect.quietErrors()) return
        when (PlayReasons.kind(0, "", message)) {
            PlayReasons.Kind.REFUSED -> if (connect.retryRefusedSeek()) return
            PlayReasons.Kind.LOST_LIST -> if (connect.relist()) return
            else -> {}
        }
        // (an account that never signed in here has nothing to be told of its player)
        if (!auth.loggedIn && kind != "sign-in") return
        say(when (kind) {
            "offline" -> getString(R.string.pc_offline)
            "account_error" -> getString(R.string.why_premium)
            "token", "authentication_error" -> getString(R.string.why_signed_out)
            "sign-in" -> getString(R.string.pc_sign_in_host, message)
            else -> playWhy(0, "", message) ?: getString(R.string.pc_spotify_failed)
        })
    }
}

/**
 * The output picked for this PC ([PcOutputs]) was changed, went or came. The user's own songs hear by themselves that theirs is gone
 * ([PcVoices.onPulled]); Spotify's sound is Soloist's, which begins anew for each. Its web player always sounds where Windows plays.
 */
internal fun PcApp.hearsOutputs() = object : PcOutputs.Listener {
    override fun onPick() {
        out.goTo(outputs.picked?.id)
        val sounds = device.hifi && store.value.run { playback.playing && track?.id?.source == Source.SPOTIFY && !output.remote }
        if (soloist.output(outputs.here?.endpoint, again = true) && sounds) say(getString(R.string.pc_output_soloist_moves))
    }
    override fun onBack() { out.back(); soloist.output(outputs.here?.endpoint) }
    override fun onGone(name: String) {
        soloist.output(null)
        // (nobody expects the song out of another one)
        if (device.stand()) say(getString(R.string.pc_output_gone, name))
    }
}

/** The song Spotify's player here showed last, from where the bar stands: its player went away with it (the core's relist, for one that does not play). */
private fun PcApp.goOn() {
    val s = store.value
    val id = s.track?.id?.takeIf { it.source == Source.SPOTIFY }?.local ?: return
    val uri = "spotify:track:$id"
    val at = s.playback.positionAt(SystemClock.elapsedRealtime())
    val place = s.context.uri?.takeIf { it.startsWith("spotify:playlist:") || it.startsWith("spotify:album:") }
    if (place != null) connect.playContext(place, uri, listOf(uri), 0, at, here = true) else connect.playUris(listOf(uri), 0, at, here = true)
}

private fun PcApp.qualityOf(s: LocalSong): Quality? = s.ytm?.let { v -> runCatching { YtmStream.resolve(v)?.quality() }.getOrNull() }
    ?: s.far?.let { n -> runCatching { net.probe(n)?.use(NetDevice::quality) }.getOrNull() }
    ?: folders.file(s.trackId.value)?.let { runCatching { songQuality(it.file) }.getOrNull() }?.let { Quality(it.codec, it.kbps.toInt(), it.bits.toInt(), it.hz.toInt() / 1000f) }

/** How long a file that did not open is passed over. */
private const val BROKEN_MS = 60_000L
