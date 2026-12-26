package com.oneuibook.siren.next.spotify

import android.content.Context
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.scrobble.Listens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** N2: the Connect rules from the old app, each as a regression test. */
@RunWith(RobolectricTestRunner::class)
class SpotifyPlaybackTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("pb_test", Context.MODE_PRIVATE)
    private var clock = 10_000L
    private val sent = mutableListOf<String>()
    private val routes = mutableMapOf<String, () -> HttpResponse>()
    private val http = Http { method, url, _, body ->
        if (url.startsWith("https://accounts")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":3600}""")
        val path = url.removePrefix(SpotifyApi.API)
        sent += "$method $path${if (body != null) " $body" else ""}"
        (routes.entries.firstOrNull { "$method $path".startsWith(it.key) }?.value?.invoke()) ?: HttpResponse(204, "")
    }
    private val timers = mutableListOf<Pair<Long, () -> Unit>>()

    private class FakeDevice : InAppDevice {
        override var ready = false
        override var deviceId: String? = null
        override var failed = false
        override var connectName = ""
        override var running = true
        override var lastError: String? = null
        val calls = mutableListOf<String>()
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) { calls += "toggle"; lastFadeMs = fadeMs }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seek(ms: Long) { calls += "seek $ms" }
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) { calls += "switch"; send() }
        override fun wake() { calls += "wake" }
        var lastFadeMs = -1
        val fades = mutableListOf<String>()
        override fun fade(to: Float, ms: Int, tag: String) { fades += "$tag $to $ms" }
        override fun restoreVolume() { fades += "restore" }
        override fun restart() { calls += "restart"; ready = false; deviceId = null }
        var asks = 0
        override fun askState() { asks++ }
    }

    private class FakeSession : AppSession {
        override var live = false
        override var title: String? = null
        override var playing = false
        var pos = -1L
        val calls = mutableListOf<String>()
        override fun position() = pos
        override fun play() = live.also { calls += "play" }
        override fun pause() = live.also { calls += "pause" }
        override fun next() = live.also { calls += "next" }
        override fun previous() = live.also { calls += "previous" }
        override fun seek(ms: Long) = live.also { calls += "seek $ms" }
    }

    private val dev = FakeDevice()
    private val session = FakeSession()
    private val store = PlayerStore()
    private lateinit var pb: SpotifyPlayback

    @Before fun setUp() {
        prefs.edit().clear().apply()
        val auth = SpotifyAuth(prefs, http) { System.currentTimeMillis() }
        prefs.edit().putString("client_id", "c").apply()
        com.oneuibook.siren.next.SecureVault.put(prefs, "refresh_token", "RT")
        val api = SpotifyApi(auth, prefs, http, { System.currentTimeMillis() }, {})
        pb = SpotifyPlayback(store, api, prefs, dev, io = { it() }, later = { ms, f -> timers += (clock + ms) to f }, clock = { clock }, session = session)
    }

    private fun runTimers(untilMs: Long) {
        clock = untilMs
        while (true) {
            val due = timers.filter { it.first <= clock }
            if (due.isEmpty()) return
            timers.removeAll(due)
            due.forEach { it.second() }
        }
    }

    private fun player(track: String, deviceId: String, deviceName: String, playing: Boolean = true, repeat: String = "off") =
        """{"is_playing":$playing,"progress_ms":5000,"shuffle_state":false,"repeat_state":"$repeat",
           "item":{"id":"$track","name":"Song $track","duration_ms":200000,"artists":[{"name":"A"}],"album":{"name":"Al","images":[]}},
           "device":{"id":"$deviceId","name":"$deviceName","type":"Tablet","is_active":true}}"""

    /**
     * b84 (user 12-12 "테스트앱 쓸때 자꾸 본앱 잡혀서 불편함 / 커넥트"): the other Siren app on this phone (release ↔ test
     * build, the same phone name) is not where this app's play goes while it is not playing; while it plays, commands go
     * to it (nothing moved). It is left out of the picker unless it is the one playing.
     */
    @Test fun theOtherSirenOnThisPhoneIsNotTheTarget() {
        val me = "Siren Next (Galaxy Z Fold6)"
        val rel = Device("rel", "Siren (Galaxy Z Fold6)", "Smartphone", active = true)
        assertEquals("mine", SpotifyPlayback.target(rel, "mine", playing = false, ownName = me))
        assertEquals("while it plays, it is where the sound is", "rel", SpotifyPlayback.target(rel, "mine", playing = true, ownName = me))
        // (2.6.0's release app called itself the same as the test build)
        assertEquals("mine", SpotifyPlayback.target(rel.copy(name = me), "mine", playing = false, ownName = me))
        // another tablet's Siren stays the target; no own player ready: the one reported
        assertEquals("tab", SpotifyPlayback.target(Device("tab", "Siren Next (Galaxy Tab S10+)", "Tablet", active = true), "mine", false, me))
        assertEquals("rel", SpotifyPlayback.target(rel, null, false, me))
        val list = listOf(Device("rel", "Siren (Galaxy Z Fold6)", "Smartphone"), Device("tab", "Siren (Galaxy Tab S10+)", "Tablet"), Device("mine", "Siren Next (Galaxy Z Fold6)", "Smartphone"))
        assertEquals(listOf("tab", "mine"), SpotifyMapping.visibleDevices(list, "mine", "Siren Next (Galaxy Z Fold6)").map { it.id })
        assertEquals(listOf("rel", "tab", "mine"), SpotifyMapping.visibleDevices(list.map { if (it.id == "rel") it.copy(active = true) else it }, "mine", "Siren Next (Galaxy Z Fold6)").map { it.id })
        assertEquals("Siren", DeviceNames.sirenPrefix("io.github.ihaival.siren"))
        assertEquals("Siren 테스트", DeviceNames.sirenPrefix("io.github.ihaival.siren.next"))
        // (3.11.0: the test app's name changed; the release app, and a list still holding the old name, know it as the same phone's)
        val test = Device("test", "Siren 테스트 (Galaxy Z Fold6)", "Computer", active = true)
        assertEquals("mine", SpotifyPlayback.target(test, "mine", playing = false, ownName = "Siren (Galaxy Z Fold6)"))
        assertEquals("mine", SpotifyPlayback.target(rel.copy(name = me), "mine", playing = false, ownName = test.name))
        assertEquals(emptyList<String>(), SpotifyMapping.visibleDevices(listOf(test.copy(active = false)), "mine", "Siren (Galaxy Z Fold6)").map { it.id })
        assertEquals("never renamed", test.name, SpotifyMapping.devices(org.json.JSONObject("""{"devices":[{"id":"test","name":"${test.name}","type":"Computer"}]}""")).single().name)
    }

    /** The in-app device says its own name, whichever player it is (only the web player's was known: docs/SOLOIST_PHONE_SIREN_PLAN.md 8.3). */
    @Test fun theOwnNameIsWhatTheDeviceSays() {
        dev.ready = true; dev.deviceId = "mine"; dev.connectName = "Siren 테스트 (Galaxy Z Fold6)"
        routes["GET /me/player/devices"] = { HttpResponse(200, """{"devices":[{"id":"rel","name":"Siren (Galaxy Z Fold6)","type":"Computer","is_active":false},
            {"id":"tab","name":"Siren (Galaxy Tab S10+)","type":"Computer","is_active":false},{"id":"mine","name":"Siren 테스트 (Galaxy Z Fold6)","type":"Speaker","is_active":false}]}""") }
        fun shown(): List<String> { var ids = emptyList<String>(); pb.devices({ l -> ids = l.map { it.id } }, { throw it }); return ids }
        assertEquals("the other Siren on this phone is left out", listOf("tab", "mine"), shown())
        pb.applyApi(org.json.JSONObject(player("T1", "rel", "Siren (Galaxy Z Fold6)", playing = false)), clock)
        sent.clear()
        pb.playUris(listOf("spotify:track:T2"), 0)
        assertTrue("and is not where a play goes: $sent", sent.any { "/me/player/play" in it && "device_id=mine" in it })
        dev.connectName = ""
        assertEquals("before it has a name", listOf("rel", "tab", "mine"), shown())
    }

    @Test fun commandsGoToTheReportedDeviceNeverOurOwn() {
        // phone ↔ tablet bug (12-03): the session plays on the tablet; this phone's in-app device is ready
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab", repeat = "context")), clock)
        assertEquals("Tab", store.value.output.name)
        pb.toggleShuffle()
        assertTrue(sent.last(), sent.last().contains("device_id=TAB"))
        assertFalse(sent.any { it.contains("device_id=PHONE") })
        assertTrue("remote: no SDK call", dev.calls.isEmpty())
    }

    @Test fun inAppDeviceIsDrivenDirectly() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(SdkState(false, 1000, 200000, false, 0, "", "T1", "spotify:track:T1", "S", "Al", "", listOf("A"), emptyList(), emptyList()))
        assertEquals(OutputDevice.THIS_PHONE, store.value.output)
        sent.clear()
        pb.toggle(); pb.next(); pb.seek(42)
        assertEquals(listOf("toggle", "switch", "next", "seek 42"), dev.calls)
        assertTrue("no Web API call for in-app controls: $sent", sent.isEmpty())
    }

    @Test fun inAppDeviceTakesOnlyAnEmptySession() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "TV", "TV", playing = false)) }
        pb.onDeviceReady("PHONE")
        assertFalse("a paused session elsewhere stays there", sent.any { it.startsWith("PUT /me/player ") })
        assertEquals("TV", store.value.output.name)

        val store2 = PlayerStore(); sent.clear()
        val pb2 = SpotifyPlayback(store2, SpotifyApi(SpotifyAuth(prefs, http), prefs, http, sleep = {}), prefs, dev, { it() }, { _, _ -> }, { clock })
        routes["GET /me/player"] = { HttpResponse(204, "") }
        pb2.onDeviceReady("PHONE")
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player ") && it.contains("PHONE") && it.contains("\"play\":false") })
    }

    /**
     * API_MIN_PLAN C8: coming on screen while the in-app device plays and spoke lately asks nothing; otherwise once. The
     * in-app device registering right after an empty answer takes the session without asking `/me/player` again.
     */
    @Test fun foregroundAndDeviceReadyAskOnlyWhenNeeded() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 10_000))
        pb.onForeground()
        assertEquals(0, sent.count { it.startsWith("GET /me/player") })
        clock += FOREGROUND_FRESH_MS + 1
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PHONE", "Siren Next")) }
        pb.onForeground()
        assertEquals("its last state is old: asked once", 1, sent.count { it.startsWith("GET /me/player") })

        val store2 = PlayerStore(); sent.clear()
        val pb2 = SpotifyPlayback(store2, SpotifyApi(SpotifyAuth(prefs, http), prefs, http, sleep = {}), prefs, dev, { it() }, { _, _ -> }, { clock })
        routes["GET /me/player"] = { HttpResponse(204, "") }
        pb2.onForeground()
        clock += 3000
        pb2.onDeviceReady("PHONE")
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player ") && it.contains("PHONE") })
    }

    @Test fun staleAnswersAndTheSongJustLeftAreIgnored() {
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV")), clock)
        clock += 100
        val askedBefore = clock - 50
        pb.toggle()
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV", playing = true)), askedBefore)
        assertFalse("an answer asked before the pause does not undo it", store.value.playback.playing)
        clock += 10
        pb.next()
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV")), clock + 1)
        assertEquals("T1 still shown, no flash back", "T1", store.value.track!!.id.local)
        pb.applyApi(org.json.JSONObject(player("T2", "TV", "TV")), clock + 2)
        assertEquals("T2", store.value.track!!.id.local)
    }

    /**
     * API_MIN_PLAN C11: ⏭ on another device is checked once (was twice, 1.2 and 3 s); again once only when that answer
     * still names the song left.
     */
    @Test fun aRemoteSkipIsCheckedOnce() {
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV")), clock)
        routes["GET /me/player"] = { HttpResponse(200, player("T2", "TV", "TV")) }
        pb.next()
        runTimers(clock + 5000)
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        assertEquals("T2", store.value.track!!.id.local)
        sent.clear()
        routes["GET /me/player"] = { HttpResponse(200, player("T2", "TV", "TV")) }
        clock += 10_000
        var n = 0
        routes["GET /me/player"] = { if (n++ == 0) HttpResponse(200, player("T2", "TV", "TV")) else HttpResponse(200, player("T3", "TV", "TV")) }
        pb.next()
        runTimers(clock + 1500)
        runTimers(clock + 1500)
        runTimers(clock + 5000)
        assertEquals("the song left named: once more, then no more", 2, sent.count { it.startsWith("GET /me/player") })
        assertEquals("T3", store.value.track!!.id.local)
    }

    @Test fun repeatIsPutBackAtMostTwicePerSong() {
        prefs.edit().putString("repeat", "track").apply()
        for (i in 0 until 4) pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV", repeat = "off")), clock + i)
        assertEquals(2, sent.count { it.startsWith("PUT /me/player/repeat?state=track") })
        assertEquals(RepeatMode.ONE, store.value.repeat)
    }

    @Test fun playWaitsForTheInAppDeviceWhenNothingPlays() {
        pb.playUris(listOf("spotify:track:A", "spotify:track:B"), 1)
        assertTrue("nothing sent before a device exists", sent.none { it.startsWith("PUT /me/player/play") })
        dev.ready = true; dev.deviceId = "PHONE"
        runTimers(clock + 500)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play?device_id=PHONE") && it.contains("\"position\":1") })
    }

    @Test fun aPickedSongPlaysOnThisPhoneNotTheLastReportedDevice() {
        // b27 (user "재생은 시바 아직도 안되네"): Spotify still named the Spotify app (closed) as its device; the play went
        // there, was taken, and nothing sounded. The old Player.play always named the in-app device.
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "SPAPP", "Galaxy", playing = false)), clock)
        sent.clear()
        pb.playUris(listOf("spotify:track:A"), 0)
        val play = sent.first { it.startsWith("PUT /me/player/play") }
        assertTrue(play, play.startsWith("PUT /me/player/play?device_id=PHONE"))
        assertTrue("then ⏯ drives the in-app device", pb.inAppActive)
    }

    @Test fun aPlayThatNeverSoundsSaysWhy() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        dev.ready = true; dev.deviceId = "PHONE"; dev.lastError = "playback_error: no EME"
        pb.playUris(listOf("spotify:track:A"), 0)
        runTimers(clock + SOUND_WAIT_MS + 10)
        assertEquals(listOf(SpotifyPlayback.NO_SOUND), problems.map { it.code })
        assertTrue(problems[0].detail.contains("EME"))
        // when it does sound, nothing is said
        problems.clear()
        pb.playUris(listOf("spotify:track:B"), 0)
        clock += 300
        pb.onSdkState(SdkState(false, 300, 200000, false, 0, "", "B", "spotify:track:B", "S", "Al", "", listOf("A"), emptyList(), emptyList()))
        runTimers(clock + SOUND_WAIT_MS + 10)
        assertTrue(problems.toString(), problems.isEmpty())
    }

    @Test fun aCommandSpotifyTookIsNotAFailedPlay() {
        // b32 (user "재생요청 실패 토스트 발생", "재생 요청 실패 (-1 JSONException)" over a playing song): Spotify answers a
        // player command 2xx with a body that is no JSON; nothing failed, nothing is said. Old Player.command says
        // nothing for a refused skip, seek, shuffle or repeat either: it reads the state again
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        pb.applyApi(org.json.JSONObject(player("T1", "SPAPP", "Galaxy", playing = true)), clock)
        for (path in listOf("PUT /me/player/repeat", "PUT /me/player/shuffle", "POST /me/player/next", "PUT /me/player/seek"))
            routes[path] = { HttpResponse(200, "Aq3x9") }
        pb.cycleRepeat(); pb.toggleShuffle(); pb.next(); pb.seek(1000)
        assertTrue(problems.toString(), problems.isEmpty())
        routes["PUT /me/player/play"] = { HttpResponse(202, "ok") }
        dev.ready = true; dev.deviceId = "PHONE"
        pb.playUris(listOf("spotify:track:A"), 0)
        assertTrue(problems.toString(), problems.isEmpty())
        // a refused shuffle (a 502, a 400) reads the state again and says nothing; no Premium is still said
        sent.clear()
        routes["PUT /me/player/shuffle"] = { HttpResponse(502, "") }
        pb.toggleShuffle()
        assertTrue(problems.toString(), problems.isEmpty())
        assertTrue(sent.toString(), sent.any { it.startsWith("GET /me/player") })
        routes["PUT /me/player/shuffle"] = { HttpResponse(403, """{"error":{"status":403,"message":"Premium required","reason":"PREMIUM_REQUIRED"}}""") }
        pb.toggleShuffle()
        assertEquals(listOf(403), problems.map { it.code })
    }

    @Test fun noPageNoWait() {
        // the in-app device could not start (no "streaming" sign-in): the play goes out at once, to Spotify's active device
        dev.running = false
        pb.playUris(listOf("spotify:track:A"), 0)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play {") })
    }

    @Test fun refusedContextFallsBackToTheTrackList() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["PUT /me/player/play"] = { if (sent.count { it.startsWith("PUT /me/player/play") } == 1) HttpResponse(403, "{}") else HttpResponse(204, "") }
        pb.playContext("spotify:playlist:P", "spotify:track:B", listOf("spotify:track:A", "spotify:track:B"), 1)
        val plays = sent.filter { it.startsWith("PUT /me/player/play") }
        assertEquals(2, plays.size)
        assertTrue(plays[1].contains("\"uris\""))
    }

    @Test fun aPlayThatGoesNowhereSaysWhy() {
        // b25 (user "스트리밍 노래가 안나와"): no device and the request died silently; now the app is told why
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        // a play first wakes the in-app device (the old Player restarted a missing or failed one on every play)
        pb.playUris(listOf("spotify:track:A"), 0); assertTrue(dev.calls.toString(), "wake" in dev.calls); problems.clear()
        dev.failed = true
        routes["PUT /me/player/play"] = { HttpResponse(404, """{"error":{"status":404,"message":"No active device found","reason":"NO_ACTIVE_DEVICE"}}""") }
        routes["GET /me/player/devices"] = { HttpResponse(200, """{"devices":[]}""") }
        pb.playUris(listOf("spotify:track:A"), 0)
        assertEquals(listOf(0), problems.map { it.code })

        problems.clear()
        routes["PUT /me/player/play"] = { HttpResponse(403, """{"error":{"status":403,"message":"Premium required","reason":"PREMIUM_REQUIRED"}}""") }
        pb.playUris(listOf("spotify:track:A"), 0)
        assertEquals(listOf(403), problems.map { it.code })
        assertTrue(problems[0].detail, problems[0].detail.contains("PREMIUM"))
    }

    @Test fun officialSpotifyAppHiddenFromTheList() {
        val all = listOf(
            Device("1", "Galaxy S25", "Smartphone"), Device("2", "Siren (Fold)", "Smartphone"),
            Device("3", "Living room TV", "TV"), Device("4", "Tab S10+", "Tablet", active = true), Device("5", "PC", "Computer"),
        )
        assertEquals(listOf("2", "3", "4", "5"), SpotifyMapping.visibleDevices(all).map { it.id })
    }

    @Test fun transferOnlyWhenAskedAndNamedAtOnce() {
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "TV")), clock)
        assertTrue(sent.none { it.startsWith("PUT /me/player ") })
        pb.transfer(Device("PC", "PC", "Computer"))
        assertEquals("PC", store.value.output.name)
        assertTrue(sent.last().startsWith("PUT /me/player ") && sent.last().contains("\"play\":true"))
    }

    @Test fun refreshIsThrottled() {
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "TV", "TV")) }
        pb.refresh(); pb.refresh(); clock += 1000; pb.refresh()
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        clock += 4000; pb.refresh()
        assertEquals(2, sent.count { it.startsWith("GET /me/player") })
    }

    /** N4 (old SpotifySession, user 12-02): a song on another device is driven through the Spotify app's session, no requests. */
    @Test fun appSessionTakesCommandsForASongElsewhere() {
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab")), clock)
        session.live = true; session.title = "Song T1"; session.playing = true
        sent.clear()
        pb.toggle()
        assertEquals(listOf("pause"), session.calls)
        assertTrue(sent.toString(), sent.none { it.startsWith("PUT /me/player/pause") })
        pb.seek(30_000)
        assertEquals("seek 30000", session.calls.last())
        pb.next()
        assertEquals("next", session.calls.last())
        assertTrue(sent.toString(), sent.none { it.startsWith("POST") })
        // 2.5 s on, the session names another song than the one shown (its change was missed): asked once
        session.title = "Song T2"
        runTimers(clock + SESSION_SKIP_CHECK_MS)
        assertTrue(sent.toString(), sent.any { it.startsWith("GET /me/player") })
    }

    @Test fun appSessionStateNeedsNoRequestUntilTheSongChanges() {
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab", playing = false)), clock)
        session.live = true; session.title = "Song T1"; session.playing = true; session.pos = 42_000
        sent.clear()
        pb.onAppSession(false)
        assertTrue(store.value.playback.playing)
        assertEquals(42_000L, store.value.playback.positionAt(clock))
        assertTrue(sent.isEmpty())
        session.title = "Song T2"
        pb.onAppSession(true)
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
    }

    @Test fun pollOnlyWhenNeeded() {
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab")), clock)
        assertEquals("195 s left: at most 90 s apart", SpotifyPlayback.POLL_MAX_MS, pb.pollMs())
        clock += 180_000
        assertEquals("15 s left: asked just after the song's end", 15_000L + POLL_END_MARGIN_MS, pb.pollMs())
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab", playing = false)), clock)
        assertEquals("paused: 90 s", SpotifyPlayback.POLL_MAX_MS, pb.pollMs())
        session.live = true; session.title = "Song T1"
        assertEquals(POLL_SESSION_MS, pb.pollMs())
        // our own device plays: it reports by itself, and the session is not used for it
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "PHONE", "Siren Next")), clock + 10_000)
        assertEquals(0L, pb.pollMs())
        session.calls.clear()
        pb.toggle()
        assertTrue(session.calls.isEmpty())
        assertEquals("toggle", dev.calls.last())
    }

    /** 12-25: the in-app player says nothing between a song's start and the next one's. */
    @Test fun songsHeardThroughAreScrobbledOnlyWhenSpotifyIsIncluded() {
        dev.ready = true; dev.deviceId = "PHONE"
        for (included in listOf(true, false)) {
            val listens = Listens(store, spotify = included) { clock }
            for (id in listOf("T1", "T2", "T3")) { pb.onSdkState(sdk(id, 0)); clock += 200_000 }
            pb.onSdkState(sdk("T3", 200_000, paused = true))
            assertEquals(if (included) 3 else 0, listens.heard.size)
        }
    }

    private fun sdk(id: String, pos: Long, paused: Boolean = false, repeat: Int = 0) = SdkState(paused, pos, 200_000, false, repeat, "",
        id, "spotify:track:$id", "Song $id", "Al", "", listOf("A"), emptyList(), emptyList())

    /** Repeat-one safety net (old SpotifyWeb): Spotify drops repeat-one and moves on / stops; the same song starts again. */
    @Test fun repeatOneSafetyNet() {
        dev.ready = true; dev.deviceId = "PHONE"
        prefs.edit().putString("repeat", "track").apply()
        clock += 10_000
        // the song ran to its end and Spotify moved on to the next one
        pb.onSdkState(sdk("T1", 198_000))
        sent.clear()
        pb.onSdkState(sdk("T2", 0))
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play") && it.contains("spotify:track:T1") })
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/repeat?state=track") })
        // the song ended here (paused at 0): back to its start
        pb.onSdkState(sdk("T1", 197_500))
        dev.calls.clear()
        pb.onSdkState(sdk("T1", 0, paused = true))
        assertEquals(listOf("seek 0", "toggle"), dev.calls)
        // the user skipped: left alone
        pb.onSdkState(sdk("T1", 199_000))
        pb.next()
        sent.clear()
        pb.onSdkState(sdk("T3", 0))
        assertTrue(sent.toString(), sent.none { it.contains("spotify:track:T1") })
    }

    /**
     * User 12-24 "한곡반복 걸어놨는데 다음곡?이 넘어가질때 있네 / 곡 하나짜리 ep 재생할때인득": Spotify turns its repeat off at every
     * new play, and it was put back for the first two plays of the same song in a row only.
     */
    @Test fun repeatOneIsPutBackAtEveryPlayOfTheSameSong() {
        dev.ready = true; dev.deviceId = "PHONE"
        prefs.edit().putString("repeat", "track").apply()
        for (i in 1..4) {
            sent.clear()
            pb.playContext("spotify:album:EP", "spotify:track:T1", listOf("spotify:track:T1"), 0)
            clock += 400
            pb.onSdkState(sdk("T1", 0))
            assertEquals("play $i: $sent", 1, sent.count { it.startsWith("PUT /me/player/repeat?state=track") })
            clock += 5_000
        }
    }

    /**
     * The same report: the page speaks only when something changes, so the safety net has no word of it near the song's end.
     * It goes by the clock, asks the page just before the end, and the song Spotify went on to is never shown.
     */
    @Test fun repeatOneNeedsNoWordNearTheEnd() {
        dev.ready = true; dev.deviceId = "PHONE"
        prefs.edit().putString("repeat", "track").apply()
        clock += 10_000
        pb.onSdkState(sdk("T1", 100))
        runTimers(clock + 100_000)
        assertEquals(0, dev.asks)
        runTimers(clock + 95_500)
        runTimers(clock + 1_000)
        assertEquals("asked once where it is", 1, dev.asks)
        clock += 3_300
        sent.clear()
        pb.onSdkState(sdk("T2", 0))
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play?device_id=PHONE") && it.contains("spotify:track:T1") })
        assertEquals("T1", store.value.track!!.id.local)
        clock += 300
        pb.onSdkState(sdk("T2", 300))
        assertEquals("T1", store.value.track!!.id.local)
        clock += 200
        pb.onSdkState(sdk("T1", 0))
        assertEquals("T1", store.value.track!!.id.local)
        assertTrue(store.value.playback.playing)
        // in the middle of a song another one is somebody's wish
        clock += 100_000
        pb.onSdkState(sdk("T3", 0))
        assertEquals("T3", store.value.track!!.id.local)
    }

    // ---- the sound on the in-app player (PORT_PLAN P2, old SpotifyWeb F1)

    private fun sdk(id: String, pos: Long, paused: Boolean = false) =
        SdkState(paused, pos, 200000, false, 0, "", id, "spotify:track:$id", "S", "Al", "", listOf("A"), emptyList(), emptyList())

    @Test fun pauseFadeFollowsTheSetting() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 1000))
        pb.toggle()
        assertEquals("off: the SDK's own toggle", 0, dev.lastFadeMs)
        prefs.edit().putBoolean("fade_pause", true).commit()
        pb.toggle()
        assertEquals(280, dev.lastFadeMs)
    }

    @Test fun crossfadeFadesTheEndOutAndTheNextSongIn() {
        prefs.edit().putInt("crossfade_s", 6).commit()
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 180_000))
        runTimers(clock + 250)
        assertTrue("20 s left: nothing yet ${dev.fades}", dev.fades.isEmpty())
        pb.onSdkState(sdk("T1", 195_000))
        runTimers(clock + 250)
        assertEquals(1, dev.fades.size)
        assertTrue(dev.fades[0], dev.fades[0].startsWith("end 0.0 "))
        val ms = dev.fades[0].substringAfterLast(' ').toInt()
        assertTrue("faded over what is left less 250 ms: $ms", ms in 4400..4800)
        // the next song starts: it comes in over half the crossfade (3 s)
        pb.onSdkState(sdk("T2", 300))
        assertEquals("in 1.0 3000", dev.fades.last())
        runTimers(clock + 1000)
        assertEquals(2, dev.fades.size)
    }

    @Test fun seekingBackOutOfTheEndFadeOrStoppingBringsTheLevelBack() {
        prefs.edit().putInt("crossfade_s", 6).commit()
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 196_000))
        runTimers(clock + 250)
        assertTrue(dev.fades.last().startsWith("end"))
        pb.onSdkState(sdk("T1", 100_000))
        runTimers(clock + 250)
        assertEquals("in 1.0 300", dev.fades.last())
        pb.onSdkState(sdk("T1", 197_000))
        runTimers(clock + 250)
        assertTrue(dev.fades.last().startsWith("end"))
        // nothing after it: stopped at the end, the level back silently for the next play
        pb.onSdkState(sdk("T1", 0, paused = true))
        assertEquals("restore", dev.fades.last())
        // crossfade off: never
        prefs.edit().putInt("crossfade_s", 0).commit()
        dev.fades.clear()
        pb.onSdkState(sdk("T2", 198_000))
        runTimers(clock + 1000)
        assertTrue(dev.fades.isEmpty())
    }

    // ---- Connect (docs/CONNECT_PLAN.md): one regression test per item

    private val notFound = """{"error":{"status":404,"message":"Device not found","reason":"NO_ACTIVE_DEVICE"}}"""
    private val twoOthers = """{"devices":[{"id":"TV","name":"TV","type":"TV","is_active":true},{"id":"S25","name":"Galaxy S25","type":"Smartphone"}]}"""

    /** S1: a play that found no device never goes to a device the user did not pick (Prism's pickFallbackOtherDevice). */
    @Test fun connectS1NoFallbackToAnotherDevice() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        dev.failed = true
        routes["PUT /me/player/play"] = { HttpResponse(404, notFound) }
        routes["GET /me/player/devices"] = { HttpResponse(200, twoOthers) }
        pb.playUris(listOf("spotify:track:A"), 0)
        runTimers(clock + 20_000)
        assertTrue(sent.toString(), sent.none { it.contains("device_id=TV") || it.contains("device_id=S25") || it.contains("\"TV\"") })
        assertEquals(listOf(0), problems.map { it.code })
    }

    /** S2: ▶ while the player names a TV that is gone: said, state read again, nothing moved to this phone or elsewhere. */
    @Test fun connectS2VanishedRemoteIsSaidNotMoved() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "Living room TV", playing = false)), clock)
        routes["PUT /me/player/play"] = { HttpResponse(404, notFound) }
        routes["GET /me/player/devices"] = { HttpResponse(200, twoOthers) }
        sent.clear()
        pb.toggle()
        assertEquals(listOf(SpotifyPlayback.REMOTE_GONE), problems.map { it.code })
        assertEquals("Living room TV", problems[0].detail)
        assertTrue(sent.toString(), sent.none { it.contains("PHONE") || it.contains("S25") || it.startsWith("PUT /me/player ") })
        assertTrue("the real state is read again", sent.any { it.startsWith("GET /me/player?") })
        assertTrue("no SDK call either", dev.calls.none { it == "toggle" })
        // the app's own repeat fix to the gone device says nothing
        problems.clear()
        routes["PUT /me/player/repeat"] = { HttpResponse(404, notFound) }
        prefs.edit().putString("repeat", "track").apply()
        pb.applyApi(org.json.JSONObject(player("T1", "TV", "Living room TV", playing = false, repeat = "off")), clock + 10_000)
        assertTrue(problems.toString(), problems.isEmpty())
    }

    /**
     * C3 (Prism A1C4 "404 after VPN off"): Spotify forgot the in-app device's id. Next sent the play to the dead id once
     * more and failed; now a new page is made, the play goes to its new id, and on another 404 a transfer (play=false)
     * and the play again 350 ms later. Never another device.
     */
    @Test fun connectC3StaleDeviceIsMadeAgain() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        dev.ready = true; dev.deviceId = "OLD"
        var newPlays = 0
        routes["PUT /me/player/play?device_id=OLD"] = { HttpResponse(404, notFound) }
        routes["PUT /me/player/play?device_id=NEW"] = { if (newPlays++ == 0) HttpResponse(404, notFound) else HttpResponse(204, "") }
        routes["GET /me/player/devices"] = { HttpResponse(200, twoOthers) }
        pb.playUris(listOf("spotify:track:A"), 0)
        runTimers(clock + 300)
        assertTrue(dev.calls.toString(), "restart" in dev.calls)
        assertEquals(listOf(SpotifyPlayback.STARTING), problems.map { it.code })
        dev.ready = true; dev.deviceId = "NEW"
        runTimers(clock + 300)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player ") && it.contains("NEW") && it.contains("\"play\":false") })
        runTimers(clock + RETRY_AFTER_TRANSFER_MS)
        assertEquals(2, sent.count { it.startsWith("PUT /me/player/play?device_id=NEW") })
        assertEquals("restarted+transfer", pb.lastRecovery)
        assertTrue(sent.toString(), sent.none { it.contains("TV") || it.contains("S25") })
        assertEquals(listOf(SpotifyPlayback.STARTING), problems.map { it.code })

        // a page that never registers within 8 s is made again too; the play does not go out with no device
        sent.clear(); dev.calls.clear(); problems.clear()
        dev.ready = false; dev.deviceId = null
        pb.playUris(listOf("spotify:track:B"), 0)
        runTimers(clock + READY_WAIT_MS + 500)
        assertTrue(dev.calls.toString(), "restart" in dev.calls)
        assertTrue(sent.toString(), sent.none { it.startsWith("PUT /me/player/play {") })
        runTimers(clock + READY_WAIT_MS + 500)
        assertEquals("still nothing: said", 0, problems.last().code)
    }

    /**
     * C4 (Prism commandPlay): a 404 for the in-app device is tried again 250 ms later before any recovery (Next went
     * straight to the device list); a refused track list falls back to the song tapped; the user's repeat is sent again
     * when the in-app device's state shows Spotify dropped it on the new play (C9).
     */
    @Test fun connectC4PlayRetryOrder() {
        dev.ready = true; dev.deviceId = "PHONE"
        prefs.edit().putString("repeat", "context").apply()
        var n = 0
        routes["PUT /me/player/play"] = { if (n++ == 0) HttpResponse(404, notFound) else HttpResponse(204, "") }
        pb.playUris(listOf("spotify:track:A", "spotify:track:B"), 1)
        assertEquals(1, sent.count { it.startsWith("PUT /me/player/play?device_id=PHONE") })
        runTimers(clock + 250)
        assertEquals(2, sent.count { it.startsWith("PUT /me/player/play?device_id=PHONE") })
        assertTrue("no device list asked: $sent", sent.none { it.startsWith("GET /me/player/devices") })
        assertTrue(sent.none { it.startsWith("PUT /me/player/repeat") })
        runTimers(clock + 250)
        // (API_MIN_PLAN C9, was "sent again 250 ms after the play": only when the in-app device's state shows another)
        assertTrue(sent.toString(), sent.none { it.startsWith("PUT /me/player/repeat") })
        pb.onSdkState(sdk("B", 0, repeat = 1))
        assertTrue("the same repeat: not sent", sent.none { it.startsWith("PUT /me/player/repeat") })
        pb.onSdkState(sdk("B", 1000, repeat = 0))
        assertTrue(sent.toString(), sent.last().startsWith("PUT /me/player/repeat?state=context&device_id=PHONE"))

        // a refused list (400): the tapped song alone
        sent.clear(); n = 0
        routes["PUT /me/player/play"] = { if (n++ == 0) HttpResponse(400, "{}") else HttpResponse(204, "") }
        pb.playUris(listOf("spotify:track:A", "spotify:track:B"), 1)
        val plays = sent.filter { it.startsWith("PUT /me/player/play") }
        assertEquals(2, plays.size)
        assertTrue(plays[1], plays[1].contains("[\"spotify:track:B\"]"))
    }

    /**
     * N1: the PC's Spotify took playback from the in-app device. Next asked `/me/player` never while the in-app device was
     * active, so the player stayed on "이 휴대폰" and ⏯ did nothing. Now (a) the page's empty state, (b) a command with no
     * state back in 1.5 s, each ask once, and the player names the PC.
     */
    @Test fun connectN1PlaybackTakenAwayIsNoticed() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 10_000))
        assertEquals(OutputDevice.THIS_PHONE, store.value.output)
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PC", "Desk PC")) }
        sent.clear()
        // (b) ⏯ goes to the page, nothing comes back
        pb.toggle()
        assertTrue(sent.toString(), sent.none { it.startsWith("GET /me/player") })
        runTimers(clock + STATE_WAIT_MS)
        assertEquals(1, sent.count { it.startsWith("GET /me/player?") })
        assertEquals("Desk PC", store.value.output.name)
        // back on this phone: a command that does bring a state back asks nothing
        pb.applyApi(org.json.JSONObject(player("T1", "PHONE", "Siren Next")), clock + 1)
        assertTrue(pb.inAppActive)
        sent.clear()
        clock += 5000
        pb.seek(20_000)
        clock += 100
        pb.onSdkState(sdk("T1", 20_000))
        runTimers(clock + STATE_WAIT_MS)
        assertTrue(sent.toString(), sent.none { it.startsWith("GET /me/player") })
        // (a) the page's empty state
        clock += 5000
        pb.onSdkLost()
        assertEquals(1, sent.count { it.startsWith("GET /me/player?") })
        assertEquals("Desk PC", store.value.output.name)
    }

    /** N2: the PC handed playback to this phone; the in-app device's playing state asks once, the player says this phone. */
    @Test fun connectN2PlaybackHandedHereIsNoticed() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PC", "Desk PC")) }
        pb.refresh(force = true)
        assertEquals("Desk PC", store.value.output.name)
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PHONE", "Siren Next")) }
        sent.clear()
        clock += 1000
        pb.onSdkState(sdk("T1", 6000))
        pb.onSdkState(sdk("T1", 6100))
        assertTrue("the 4 s limit holds: $sent", sent.none { it.startsWith("GET /me/player") })
        runTimers(clock + REFRESH_MIN_MS)
        assertEquals("asked once", 1, sent.count { it.startsWith("GET /me/player?") })
        assertEquals(OutputDevice.THIS_PHONE, store.value.output)
        assertTrue(pb.inAppActive)
        // a paused state from the page while the PC plays asks nothing
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PC", "Desk PC")) }
        clock += 10_000; pb.refresh(force = true); sent.clear()
        clock += 10_000
        pb.onSdkState(sdk("T1", 6000, paused = true))
        runTimers(clock + 10_000)
        assertTrue(sent.toString(), sent.none { it.startsWith("GET /me/player") })
    }

    /**
     * N3: Spotify took longer than 1.5 s to move playback to the PC; its answer named the tablet still, and the name
     * flipped back. Now answers naming another device are ignored until the PC is named (asked at 1.5, 4, 8 s); after 8 s
     * the real state is shown and said; a refused transfer is said and recovers nothing.
     */
    @Test fun connectN3TransferIsConfirmed() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        var where = "TAB"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", where, if (where == "PC") "Desk PC" else "Tab")) }
        pb.refresh(force = true)
        assertEquals("Tab", store.value.output.name)
        pb.transfer(Device("PC", "Desk PC", "Computer"))
        assertEquals("Desk PC", store.value.output.name)
        runTimers(clock + 1500)
        assertEquals("not flipped back", "Desk PC", store.value.output.name)
        where = "PC"
        runTimers(clock + 2500)
        assertEquals("Desk PC", store.value.output.name)
        sent.clear()
        runTimers(clock + 5000)
        assertTrue("confirmed: no 8 s check: $sent", sent.none { it.startsWith("GET /me/player") })
        assertTrue(problems.isEmpty())

        // never moves: after 15 s (item 24 E2, was 8 s) the real device is shown and the user told
        where = "PC"
        val asked = clock
        pb.transfer(Device("TV", "Living room TV", "TV"))
        runTimers(clock + 4000)
        assertEquals("Living room TV", store.value.output.name)
        runTimers(asked + 8000)
        assertEquals("still waited for at 8 s", "Living room TV", store.value.output.name)
        assertTrue(problems.isEmpty())
        runTimers(asked + TRANSFER_CONFIRM_MS)
        assertEquals("Desk PC", store.value.output.name)
        assertEquals(listOf(SpotifyPlayback.TRANSFER_FAILED), problems.map { it.code })
        assertEquals("Living room TV", problems[0].detail)
        // E2: it arrived late after all: looked for once more at 30 s and simply taken
        where = "TV"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "TV", "Living room TV")) }
        runTimers(asked + TRANSFER_LATE_MS)
        assertEquals("Living room TV", store.value.output.name)
        assertEquals(1, problems.size)
        routes["GET /me/player"] = { HttpResponse(200, player("T1", where, if (where == "PC") "Desk PC" else "Tab")) }
        where = "PC"; clock += 5000; pb.refresh(force = true)

        // refused at once: said, no recovery (no device list, no play)
        problems.clear(); sent.clear()
        routes["PUT /me/player"] = { HttpResponse(404, notFound) }
        pb.transfer(Device("TV", "Living room TV", "TV"))
        assertEquals(listOf(SpotifyPlayback.TRANSFER_FAILED), problems.map { it.code })
        assertEquals("Desk PC", store.value.output.name)
        assertTrue(sent.toString(), sent.none { it.startsWith("GET /me/player/devices") || it.startsWith("PUT /me/player/play") })
    }

    /**
     * API_MIN_PLAN C7 (replaces Connect C5's 90 s safety check, 40 requests an hour): while the in-app device plays,
     * nothing is asked over time; the page's own "no state" asks once (N1 a).
     */
    @Test fun noPeriodicCheckWhileTheInAppDevicePlays() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 10_000))
        assertEquals(0L, pb.pollMs())
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PC", "Desk PC")) }
        clock += 10 * SpotifyPlayback.POLL_MAX_MS
        runTimers(clock)
        assertEquals(0, sent.count { it.startsWith("GET /me/player") })
        pb.onSdkLost()
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        assertEquals("Desk PC", store.value.output.name)
    }

    /** C7: a check's position within 1.2 s of the player's clock keeps the clock (the bar and lyrics jumped every check). */
    @Test fun connectC7PositionKeepsItsClock() {
        var pos = 5000
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "TV", "TV").replace("\"progress_ms\":5000", "\"progress_ms\":$pos")) }
        pb.refresh(force = true)
        assertEquals(5000L, store.value.playback.positionAt(clock))
        clock += 10_000
        pos = 15_700
        pb.refresh(force = true)
        assertEquals("kept", 15_000L, store.value.playback.positionAt(clock))
        clock += 10_000
        pos = 27_000
        pb.refresh(force = true)
        assertEquals("a real jump is taken", 27_000L, store.value.playback.positionAt(clock))
    }

    /**
     * 2.0.0 item 23 (user "커넥트로 타 기기에 보내놓고 … 다른 앨범, 플리 등을 틀면 조작 기기로 사운드 나옴"): a song or album
     * picked while another device plays goes to that device; this phone's player is not woken and the output stays.
     */
    @Test fun item23NewPlayFollowsTheDeviceShown() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "Living room TV")) }
        pb.refresh(force = true)
        sent.clear(); dev.calls.clear()
        pb.playContext("spotify:album:AL", null)
        assertTrue("the answer was fresh: not asked again: $sent", sent.none { it.startsWith("GET /me/player") })
        val play = sent.first { it.startsWith("PUT /me/player/play") }
        assertTrue(play, play.startsWith("PUT /me/player/play?device_id=TV"))
        assertTrue("this phone's player left alone: ${dev.calls}", dev.calls.isEmpty())
        assertEquals("Living room TV", store.value.output.name)
        assertFalse(pb.inAppActive)
        // found there at 1.5 s: one check, nothing said
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        sent.clear()
        routes["GET /me/player?"] = { HttpResponse(200, player("T2", "TV", "Living room TV")) }
        runTimers(clock + REMOTE_LAST_CHECK_MS + 10)
        assertEquals(sent.toString(), 1, sent.count { it.startsWith("GET /me/player") })
        assertTrue(problems.toString(), problems.isEmpty())
        assertEquals("T2", store.value.track?.id?.local)

        // the same from a queue row or a shared playlist (playUris)
        sent.clear()
        pb.playUris(listOf("spotify:track:A", "spotify:track:B"), 1)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play?device_id=TV") && it.contains("\"position\":1") })
        assertTrue(dev.calls.isEmpty())
    }

    /**
     * 2.10.3 (user 12-14, S20 → Tab → Fold "그 후론 재생기기 안넘겨지고 s20에서만 나옴", "처음부터 재생됨"; the Fold's self test
     * logged "new play to Computer/…"): a song handed over from another Siren plays on THIS phone's player even while
     * Spotify names another device playing, and starts where it was in the same request (no seek sent after it).
     */
    @Test fun handedOverSongPlaysHereFromItsPlace() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "S20", "Siren (Galaxy S20)")) }
        pb.refresh(force = true)
        assertTrue(store.value.playback.playing)
        sent.clear(); dev.calls.clear()
        pb.playContext("spotify:album:AL", "spotify:track:T1", listOf("spotify:track:T1", "spotify:track:T2"), 0, positionMs = 61_000, here = true)
        val play = sent.first { it.startsWith("PUT /me/player/play") }
        assertTrue(play, play.startsWith("PUT /me/player/play?device_id=PHONE"))
        assertTrue(play, play.contains("\"position_ms\":61000"))
        assertTrue(sent.toString(), sent.none { it.contains("/me/player/seek") })
        assertTrue(dev.calls.toString(), "wake" in dev.calls)
        // the list form carries it too
        sent.clear()
        pb.playUris(listOf("spotify:track:A", "spotify:track:B"), 1, positionMs = 5_000, here = true)
        val p2 = sent.first { it.startsWith("PUT /me/player/play") }
        assertTrue(p2, p2.startsWith("PUT /me/player/play?device_id=PHONE") && p2.contains("\"position_ms\":5000") && p2.contains("\"position\":1"))
        // an ordinary play keeps item 23 (goes to the device playing) and sends no position
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "TV")) }
        pb.refresh(force = true)
        sent.clear()
        pb.playUris(listOf("spotify:track:A"), 0)
        val p3 = sent.first { it.startsWith("PUT /me/player/play") }
        assertTrue(p3, p3.startsWith("PUT /me/player/play?device_id=TV") && !p3.contains("position_ms"))
    }

    /**
     * 2.10.3 (user 12-14 "이 기기가 한번 뜨면 안바뀌네"): this phone's player pausing with no command from here (another
     * Siren took the song) asks once where it went, and the player names that device; a pause pressed here asks nothing.
     */
    @Test fun aPauseNobodyAskedForAsksWhereItWent() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PHONE", "Siren (Galaxy S20)")) }
        pb.refresh(force = true)
        pb.onSdkState(sdk("T1", 10_000))
        assertTrue(pb.inAppActive)
        // pressed here: no question
        clock += 10_000
        pb.toggle()
        clock += 200
        sent.clear()
        pb.onSdkState(sdk("T1", 10_200, paused = true))
        runTimers(clock + REFRESH_MIN_MS)
        assertTrue(sent.toString(), sent.none { it.startsWith("GET /me/player?") })
        // playing again, then taken by the Fold's Siren: the page only says paused
        clock += 10_000
        pb.toggle()
        clock += 200
        pb.onSdkState(sdk("T1", 10_400))
        clock += 10_000
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "FOLD", "Siren (Galaxy Z Fold6)")) }
        sent.clear()
        pb.onSdkState(sdk("T1", 20_000, paused = true))
        runTimers(clock + REFRESH_MIN_MS)
        assertEquals(sent.toString(), 1, sent.count { it.startsWith("GET /me/player?") })
        assertEquals("Siren (Galaxy Z Fold6)", store.value.output.name)
        assertFalse(pb.inAppActive)
    }

    /**
     * 2.10.5 (user 12-14 "이거 뜨면서 처음으로 돌아감", S20 self test 23:19: states "playing 0.0s" ×6, then seek(8253), then
     * "playing 1.1s"): a handed-over song counts as playing here only once its place moves on; a seek the player refused
     * while the song still loaded goes once more a second later, further on by the time passed, and the error is not said.
     */
    @Test fun aSongStillLoadingIsNotPlayingYetAndARefusedSeekGoesAgainOnce() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PHONE", "Siren (Galaxy S20)")) }
        pb.refresh(force = true)
        val since = clock
        clock += 100
        pb.onSdkState(sdk("T1", 0))
        pb.onSdkState(sdk("T1", 0))
        assertFalse("loading: \"playing 0.0s\" is not playing yet", pb.playsHere("T1", since))
        clock += 1_000
        pb.onSdkState(sdk("T1", 1_100))
        assertTrue(pb.playsHere("T1", since))
        assertFalse("another song", pb.playsHere("T2", since))

        assertFalse("no seek of ours: the error is said", pb.retryRefusedSeek())
        dev.calls.clear()
        pb.seek(8_253)
        clock += 300
        assertTrue(pb.retryRefusedSeek())
        runTimers(clock + SEEK_RETRY_MS)
        assertEquals(dev.calls.toString(), listOf("seek 8253", "seek ${8_253 + 300 + SEEK_RETRY_MS}"), dev.calls.filter { it.startsWith("seek") })
        assertFalse("once: a second refusal is said", pb.retryRefusedSeek())
        // a seek refused long after it was sent is not ours to send again
        pb.seek(20_000)
        clock += SEEK_RETRY_WINDOW_MS + 1
        assertFalse(pb.retryRefusedSeek())
    }

    /**
     * 2.11.1 (user 12-15 "갑자기 소리 안나", toast "Cannot perform operation; no list was loaded." after leaving the Wi-Fi):
     * this phone's player lost its song while the player still shows it playing here: it is played there again, from
     * where the bar is; once in a while only, and never for a song paused or playing elsewhere.
     */
    @Test fun aSongThePlayerLostIsPlayedOnItAgainFromWhereItWas() {
        assertEquals(PlayReasons.Kind.LOST_LIST, PlayReasons.kind(0, "", "Cannot perform operation; no list was loaded."))
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", "PHONE", "Siren (Galaxy S20)")) }
        pb.refresh(force = true)
        sent.clear()
        clock += 2_000
        assertTrue(pb.relist())
        val play = sent.firstOrNull { it.startsWith("PUT /me/player/play") }
        assertTrue(sent.toString(), play != null && "device_id=PHONE" in play && "spotify:track:T1" in play && "\"position_ms\":" in play)
        val at = org.json.JSONObject(play!!.substringAfter(' ').substringAfter(' ')).getLong("position_ms")
        assertTrue("from where it was: $at", at >= 5_000)
        assertFalse("not again at once", pb.relist())
        // (on another device: nothing here to play again)
        clock += RELIST_MS + 1
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab")), clock)
        assertFalse(pb.relist())
    }

    /** 2.10.3: a hand-over transfer Spotify refuses at once goes back to the caller (no "couldn't move" note); play as asked. */
    @Test fun refusedTransferGoesToTheCaller() {
        dev.ready = true; dev.deviceId = "PHONE"
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        var refused = 0
        routes["PUT /me/player"] = { HttpResponse(404, """{"error":{"status":404,"message":"Device not found"}}""") }
        pb.transfer(Device("FOLD", "Siren (Galaxy Z Fold6)", "Computer"), play = true) { refused++ }
        assertEquals(1, refused)
        assertTrue(problems.toString(), problems.none { it.code == SpotifyPlayback.TRANSFER_FAILED })
        routes.remove("PUT /me/player")
        sent.clear()
        pb.transfer(Device("FOLD", "Siren (Galaxy Z Fold6)", "Computer"), play = false) { refused++ }
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player ") && it.contains("\"device_ids\":[\"FOLD\"]") && it.contains("\"play\":false") })
        assertEquals(1, refused)
    }

    /** Item 23 A2: an answer older than 10 s is checked first; nothing playing there any more → this phone (b27 kept). */
    @Test fun item23StaleRemoteIsCheckedFirst() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "TV")) }
        pb.refresh(force = true)
        clock += REMOTE_FRESH_MS + 1
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "TV", playing = false)) }
        sent.clear()
        pb.playUris(listOf("spotify:track:A"), 0)
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play?device_id=PHONE") })
        assertTrue(dev.calls.toString(), "wake" in dev.calls)

        // another device took over meanwhile (item 25): the play goes there and the output says so
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "TV")) }
        clock += 5000; pb.refresh(force = true)
        clock += REMOTE_FRESH_MS + 1
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "PC", "Desk PC")) }
        sent.clear(); dev.calls.clear()
        pb.playUris(listOf("spotify:track:A"), 0)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/play?device_id=PC") })
        assertEquals("Desk PC", store.value.output.name)
        assertTrue(dev.calls.isEmpty())
    }

    /** Item 23 A3: the device shown is gone (404) or never shows the play: said, never moved to this phone. */
    @Test fun item23RemoteThatDoesNotPlayIsSaidNotMoved() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "Living room TV")) }
        pb.refresh(force = true)
        routes["PUT /me/player/play"] = { HttpResponse(404, notFound) }
        routes["GET /me/player/devices"] = { HttpResponse(200, twoOthers) }
        sent.clear()
        pb.playContext("spotify:playlist:P", "spotify:track:B", listOf("spotify:track:A", "spotify:track:B"), 1)
        runTimers(clock + 10_000)
        assertEquals(listOf(SpotifyPlayback.REMOTE_GONE), problems.map { it.code })
        assertEquals("Living room TV", problems[0].detail)
        assertTrue(sent.toString(), sent.none { it.contains("PHONE") || it.startsWith("PUT /me/player ") })
        assertTrue(dev.calls.toString(), dev.calls.isEmpty())

        // Spotify took it but the TV never shows it by 4 s
        problems.clear()
        routes["PUT /me/player/play"] = { HttpResponse(204, "") }
        clock += 5000; pb.refresh(force = true)
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TV", "Living room TV", playing = false)) }
        sent.clear()
        pb.playUris(listOf("spotify:track:A"), 0)
        runTimers(clock + REMOTE_LAST_CHECK_MS + 10)
        assertEquals(listOf(SpotifyPlayback.REMOTE_GONE), problems.map { it.code })
        assertEquals(2, sent.count { it.startsWith("GET /me/player") })
        assertFalse("the real state is shown", store.value.playback.playing)
        assertTrue(sent.toString(), sent.none { it.contains("PHONE") })
    }

    /**
     * 2.0.0 item 25 (user: three devices; A sent it to B, then C took it; A still showed B): the output picker's device
     * list names the active device: taken at once and `/me/player` asked once. Opening the player while a song plays
     * elsewhere asks once (4 s limit); nothing is asked while this phone's player plays.
     */
    @Test fun item25AnotherDeviceThatTookOverIsNamed() {
        dev.ready = true; dev.deviceId = "PHONE"
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "B", "Tab B")) }
        pb.refresh(force = true)
        assertEquals("Tab B", store.value.output.name)
        clock += 30_000
        routes["GET /me/player/devices"] = { HttpResponse(200, """{"devices":[{"id":"B","name":"Tab B","type":"Tablet"},{"id":"C","name":"Desk PC","type":"Computer","is_active":true}]}""") }
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "C", "Desk PC")) }
        sent.clear()
        var listed: List<Device>? = null
        pb.devices({ listed = it }, {})
        assertEquals("Desk PC", store.value.output.name)
        assertTrue(store.value.output.remote)
        assertEquals(1, sent.count { it.startsWith("GET /me/player?") })
        assertTrue(listed.toString(), listed.orEmpty().any { it.id == "C" })
        // the same list again: nothing more asked
        sent.clear(); clock += 5000
        pb.devices({}, {})
        assertEquals(0, sent.count { it.startsWith("GET /me/player?") })

        // the player opened: once, then the 4 s limit
        sent.clear(); clock += 5000
        pb.onPlayerShown(); pb.onPlayerShown()
        assertEquals(1, sent.count { it.startsWith("GET /me/player?") })

        // while a transfer the user picked is on its way the list does not overrule it
        pb.transfer(Device("B", "Tab B", "Tablet"))
        pb.devices({}, {})
        assertEquals("Tab B", store.value.output.name)
    }

    @Test fun item25NothingAskedWhileThisPhonePlays() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.onSdkState(sdk("T1", 10_000))
        sent.clear()
        pb.onPlayerShown()
        assertTrue(sent.toString(), sent.isEmpty())
    }

    /**
     * 2.0.0 item 24 E3 (user "PC 스포티파이는 연결이 되서 넘겨주다가 갑자기 사용불가라 나옴"): the app's own follow-up
     * (the repeat put back) refused by a device just taken over says nothing; a pause of a song already paused neither.
     * The user's own refused command is still said.
     */
    @Test fun item24TheAppsOwnRefusedCommandsSayNothing() {
        val problems = mutableListOf<SpotifyPlayback.Problem>()
        pb.onProblem = { problems += it }
        prefs.edit().putString("repeat", "track").apply()
        routes["PUT /me/player/repeat"] = { HttpResponse(403, """{"error":{"status":403,"message":"Player command failed: Restriction violated","reason":"UNKNOWN"}}""") }
        pb.applyApi(org.json.JSONObject(player("T1", "PC", "Desk PC", repeat = "off")), clock)
        assertTrue(sent.toString(), sent.any { it.startsWith("PUT /me/player/repeat") })
        assertTrue(problems.toString(), problems.isEmpty())
        routes["PUT /me/player/pause"] = { HttpResponse(403, """{"error":{"status":403,"message":"Player command failed: Already paused","reason":"ALREADY_PAUSED"}}""") }
        pb.toggle()
        assertTrue(problems.toString(), problems.isEmpty())
        pb.cycleRepeat()
        assertEquals(listOf(403), problems.map { it.code })
        assertEquals("Player command failed: Restriction violated", problems[0].message)
    }

    /** Item 24 E3: no repeat fix is sent while a transfer the user picked is on its way. */
    @Test fun item24NoRepeatFixDuringATransfer() {
        prefs.edit().putString("repeat", "track").apply()
        pb.transfer(Device("PC", "Desk PC", "Computer"))
        sent.clear()
        pb.onSdkState(SdkState(false, 1000, 200000, false, 0, "", "T1", "spotify:track:T1", "S", "Al", "", listOf("A"), emptyList(), emptyList()))
        assertTrue(sent.toString(), sent.none { it.startsWith("PUT /me/player/repeat") })
    }

    /** Item 24 E1: the Connect log keeps transfers, their answers, changed `/me/player` answers and notes, without names. */
    @Test fun item24ConnectEventsAreLoggedWithoutNames() {
        val log = com.oneuibook.siren.next.playback.EventLogs.connect
        routes["GET /me/player?"] = { HttpResponse(200, player("T1", "TVTV1234", "Living room TV")) }
        pb.refresh(force = true)
        clock += 5000; pb.refresh(force = true)
        pb.transfer(Device("PC12345", "Desk PC", "Computer"))
        val lines = log.lines()
        assertTrue(lines.toString(), lines.any { it.endsWith("answer Tablet/TVTV playing=true") })
        assertEquals("an unchanged answer is logged once", 1, lines.count { it.endsWith("answer Tablet/TVTV playing=true") })
        assertTrue(lines.toString(), lines.any { it.endsWith("transfer to Computer/PC12 play=true") })
        assertTrue(lines.toString(), lines.any { it.endsWith("transfer answer ok") })
        assertTrue("no names: $lines", lines.none { it.contains("Living") || it.contains("Desk") })
    }

    /** b83 item 11: only a transfer or a play sent from here marks the session's "sent away" (finding one playing does not). */
    @Test fun sentAwayOnlyWhenThisPhoneSentIt() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab")), clock)
        assertFalse(pb.sentAway)
        pb.transfer(Device("TAB", "Tab", "Tablet"))
        assertTrue(pb.sentAway)
        pb.transfer(Device("PHONE", "Phone", "Smartphone"))
        assertFalse(pb.sentAway)
    }

    /**
     * 2.8.7 (user 12-13 "커넥트로 타기기에 보낸 후 곡 넘어갔을때 상단바에서 안바뀌는게 그대로네"): with the app off screen the
     * other device is asked on only when this phone sent the playback to it, by the rule the app on screen has.
     */
    @Test fun offScreenTheDeviceIsFollowedOnlyWhenThisPhoneSentThePlaybackThere() {
        dev.ready = true; dev.deviceId = "PHONE"
        pb.applyApi(org.json.JSONObject(player("T1", "TAB", "Tab")), clock)
        assertEquals("only found playing there: nothing is asked off screen", 0L, pb.awayPollMs())
        pb.transfer(Device("TAB", "Tab", "Tablet"))
        assertEquals("sent there: as on screen", pb.pollMs(), pb.awayPollMs())
        assertEquals(SpotifyPlayback.POLL_MAX_MS, pb.awayPollMs())
        clock += 180_000
        assertEquals("15 s left: just after the song's end", 15_000L + POLL_END_MARGIN_MS, pb.awayPollMs())
        pb.transfer(Device("PHONE", "Phone", "Smartphone"))
        assertEquals("taken back to this phone: nothing", 0L, pb.awayPollMs())
    }

    /** b83 item 10: a playing transfer found on the device but "not playing" yet is asked again until it plays. */
    @Test fun aPlayingTransferFoundPausedIsAskedAgain() {
        var playing = true
        var where = "PHONE"
        routes["GET /me/player"] = { HttpResponse(200, player("T1", where, if (where == "TAB") "Tab" else "Phone", playing = playing)) }
        pb.refresh(force = true)
        assertTrue(store.value.playback.playing)
        where = "TAB"; playing = false
        pb.transfer(Device("TAB", "Tab", "Tablet"))
        runTimers(clock + 1500)
        assertEquals("Tab", store.value.output.name)
        sent.clear()
        runTimers(clock + 2000)
        assertEquals(1, sent.count { it.startsWith("GET /me/player") })
        playing = true
        runTimers(clock + 3000)
        assertTrue(store.value.playback.playing)
        sent.clear()
        runTimers(clock + 20_000)
        assertEquals("playing: no more extra checks: $sent", 0, sent.count { it.startsWith("GET /me/player") && !it.contains("devices") })
    }

    /** The waits as they are to be (the core has its own, siren-play's spotify.rs). */
    private companion object {
        const val FOREGROUND_FRESH_MS = 5 * 60_000L
        const val POLL_END_MARGIN_MS = 1_500L
        const val POLL_SESSION_MS = 180_000L
        const val READY_WAIT_MS = 8000L
        const val REFRESH_MIN_MS = 4000L
        const val RELIST_MS = 20_000L
        const val REMOTE_FRESH_MS = 10_000L
        const val REMOTE_LAST_CHECK_MS = 4000L
        const val RETRY_AFTER_TRANSFER_MS = 350L
        const val SEEK_RETRY_MS = 1_000L
        const val SEEK_RETRY_WINDOW_MS = 3_000L
        const val SESSION_SKIP_CHECK_MS = 2500L
        const val SOUND_WAIT_MS = 6000L
        const val STATE_WAIT_MS = 1500L
        const val TRANSFER_CONFIRM_MS = 15_000L
        const val TRANSFER_LATE_MS = 30_000L
    }
}
