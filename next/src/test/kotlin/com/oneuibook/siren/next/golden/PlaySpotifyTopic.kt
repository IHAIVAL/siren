package com.oneuibook.siren.next.golden

import android.content.Context
import com.oneuibook.siren.next.spotify.AppSession
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment

/**
 * Spotify's player as the app drives it. `answers` (a case's, or a step's from then on): what the Web API says to a request,
 * by how it begins ("PUT /me/player/play"): `code` with `reason` / `message`, or `body`; none: taken, without a word. `device`:
 * the in-app player's side. A step first lets the time go on to its `at`, and what was put off runs when it is due. With `held`
 * what goes to a worker thread waits for a "run" step.
 */
private class SpotifyPlayer(start: JSONObject) : Steps.Player {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("golden_spotify", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private var now = 100_000L
    private var wall = 0L
    private val calls = ArrayList<Any>()
    private val due = ArrayList<Pair<Long, () -> Unit>>()
    private val jobs = ArrayList<() -> Unit>()
    private var held = false
    private val answers = LinkedHashMap<String, JSONObject>()
    private val store = PlayerStore()
    private val device = object : InAppDevice {
        override var ready = false
        override var deviceId: String? = null
        override var failed = false
        override var running = true
        override var lastError: String? = null
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) = call("toggle", wasPlaying, fadeMs)
        override fun next() = call("next")
        override fun previous() = call("previous")
        override fun seek(ms: Long) = call("seek", ms)
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) { call("switch", playingHere, currentId); send() }
        override fun fade(to: Float, ms: Int, tag: String) = call("fade", to, ms, tag)
        override fun restoreVolume() = call("restoreVolume")
        override fun wake() = call("wake")
        override fun restart() { call("restart"); ready = false; deviceId = null }
        override fun askState() = call("askState")
    }
    private val session = object : AppSession {
        override var live = false
        override var title: String? = null
        override var playing = false
        var pos = -1L
        private fun did(what: String) = live.also { call("session", what) }
        override fun position() = pos
        override fun play() = did("play")
        override fun pause() = did("pause")
        override fun next() = did("next")
        override fun previous() = did("previous")
        override fun seek(ms: Long) = did("seek $ms")
    }
    private val http = Http { method, url, _, body ->
        if (url.startsWith("https://accounts")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":36000000}""")
        val path = url.removePrefix(SpotifyApi.API)
        call("api", method, path, body?.ifEmpty { null }?.let(::JSONObject))
        val a = answers.entries.firstOrNull { "$method $path".startsWith(it.key) }?.value
        when {
            a == null -> HttpResponse(204, "")
            a.optString("fails").isNotEmpty() -> throw java.io.IOException(a.getString("fails"))
            a.has("code") -> HttpResponse(a.getInt("code"), JSONObject().put("error", JSONObject().put("reason", a.optString("reason")).put("message", a.optString("message"))).toString())
            else -> HttpResponse(200, a.getJSONObject("body").toString())
        }
    }
    private val p: SpotifyPlayback

    init {
        prefs.edit().putString("client_id", "c").apply()
        com.oneuibook.siren.next.SecureVault.put(prefs, "refresh_token", "RT")
        // (the requests' own waits are SpotifyApi's, not this: its clock goes on by a day at every look)
        val api = SpotifyApi(SpotifyAuth(prefs, http) { 0L }, prefs, http, { wall += 86_400_000L; wall }, {}, { "20261222" })
        p = SpotifyPlayback(store, api, prefs, device, io = { if (held) jobs += it else it() }, later = { ms, f -> due += now + ms to f }, clock = { now },
            inAppName = "Siren", session = session)
        p.onProblem = { call("problem", it.code, it.detail, it.message, it.reason) }
        world(start)
    }

    private fun call(vararg what: Any?) { calls.add(what.toList()) }

    private fun world(o: JSONObject) {
        o.optJSONObject("answers")?.let { a -> a.keys().forEach { k -> if (a.isNull(k)) answers.remove(k) else answers[k] = a.getJSONObject(k) } }
        if (o.has("held")) held = o.getBoolean("held")
        o.optJSONObject("device")?.let { d ->
            if (d.has("ready")) device.ready = d.getBoolean("ready")
            if (d.has("id")) device.deviceId = d.text("id")
            if (d.has("failed")) device.failed = d.getBoolean("failed")
            if (d.has("running")) device.running = d.getBoolean("running")
            if (d.has("error")) device.lastError = d.text("error")
        }
        o.optJSONObject("session")?.let { s ->
            if (s.has("live")) session.live = s.getBoolean("live")
            if (s.has("title")) session.title = s.text("title")
            if (s.has("playing")) session.playing = s.getBoolean("playing")
            if (s.has("pos")) session.pos = s.getLong("pos")
        }
        o.optJSONObject("prefs")?.let { s ->
            val e = prefs.edit()
            for (k in s.keys()) when (val v = s.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); else -> e.putString(k, v.toString()) }
            e.commit()
        }
        // (a song of this phone's own player shown meanwhile)
        o.text("shows")?.let { id -> store.update { it.withTrack(Track(TrackId(id), "Song $id", "A", durationMs = 200_000), it.palette).copy(playback = it.playback.copy(playing = o.optBoolean("playing"), reportedAtMs = now)) } }
    }

    private fun goOn(until: Long) {
        while (true) {
            val d = due.filter { it.first <= until }.minByOrNull { it.first } ?: break
            due.remove(d)
            now = maxOf(now, d.first)
            d.second()
        }
        now = until
    }

    override fun step(s: JSONObject): Map<String, Any?> {
        calls.clear()
        goOn(100_000L + s.getLong("at"))
        world(s)
        val out = LinkedHashMap<String, Any?>()
        when (val what = s.getString("do")) {
            "wait" -> {}
            "run" -> if (jobs.isNotEmpty()) jobs.removeAt(minOf(s.optInt("nth"), jobs.size - 1))()
            "refresh" -> p.refresh(s.optBoolean("force"))
            "state" -> p.onSdkState(s.one<SdkState>("state"))
            "lost" -> p.onSdkLost()
            "foreground" -> p.onForeground()
            "shown" -> p.onPlayerShown()
            "ready" -> p.onDeviceReady(s.getString("id"))
            "toggle" -> p.toggle()
            "pauseHere" -> p.pauseHere()
            "next" -> p.next()
            "previous" -> p.previous()
            "seek" -> p.seek(s.getLong("ms"))
            "shuffle" -> p.toggleShuffle()
            "repeat" -> out["answer"] = p.cycleRepeat()
            "playContext" -> p.playContext(s.getString("context"), s.text("uri"), s.texts("uris"), s.optInt("index"), s.optLong("ms"), s.optBoolean("here"))
            "playUris" -> p.playUris(s.texts("uris"), s.optInt("index"), s.optLong("ms"), s.optBoolean("here"))
            "playNextHere" -> p.playNextHere()
            "takeHere" -> p.takeHere(s.optBoolean("play"))
            "transfer" -> p.transfer(s.one<Device>("to"), s.optBoolean("play"), if (s.optBoolean("else")) { { call("refused") } } else null)
            "relist" -> out["answer"] = p.relist()
            "askState" -> p.askState()
            "yield" -> p.yieldToOther()
            "pauseOwn" -> p.pauseOwn()
            "refusedSeek" -> out["answer"] = p.retryRefusedSeek()
            "volume" -> p.setRemoteVolume(s.getInt("pct"), s.optBoolean("done"))
            "session" -> p.onAppSession(s.optBoolean("changed"))
            else -> error("no step \"$what\"")
        }
        if (calls.isNotEmpty()) out["calls"] = calls.toList()
        val st = store.value
        out["song"] = st.track?.id?.value
        out["playing"] = st.playback.playing
        out["positionMs"] = st.playback.positionAt(now)
        if (st.playback.heardAt(now) != st.playback.positionAt(now)) out["heardMs"] = st.playback.heardAt(now)
        if (st.playback.seekMark != 0) out["seekMark"] = st.playback.seekMark
        out["from"] = st.context
        if (st.shuffle) out["shuffle"] = true
        if (st.repeat != RepeatMode.OFF) out["repeat"] = st.repeat
        if (st.output != PlayerState().output) out["output"] = st.output
        out["device"] = p.reportedDevice?.id
        if (p.remoteVolume >= 0) out["volume"] = p.remoteVolume
        if (p.inAppActive) out["here"] = true
        if (p.yielded) out["yielded"] = true
        if (p.sentAway) out["sentAway"] = true
        if (p.quietErrors()) out["quiet"] = true
        if (p.lastRecovery != "-") out["recovery"] = p.lastRecovery
        out["pollMs"] = p.pollMs()
        if (p.awayPollMs() != 0L) out["awayPollMs"] = p.awayPollMs()
        st.track?.id?.takeIf { it.value.startsWith("spotify:") }?.local?.let { id ->
            if (p.heardMs(id) != 0L) out["heard"] = p.heardMs(id)
            if (p.playsHere(id, now - 5000)) out["playsHere"] = true
        }
        return out
    }
}

internal val spotifyTopic = Steps("play/spotify", "spotify.SpotifyPlayback (Spotify on this phone's in-app player and on other devices)", start = ::SpotifyPlayer)
