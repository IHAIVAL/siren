package com.oneuibook.siren.next.car

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession.ControllerInfo
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.ListenableFuture
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playback.PlaybackService
import com.oneuibook.siren.next.playback.PlayerControls
import com.oneuibook.siren.next.playback.StorePlayer
import com.oneuibook.siren.next.rest.Dormant
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContentResolver
import java.time.Duration

/** Android Auto and every other app at the door of the playback service (docs/ANDROID_AUTO_PLAN.md 5). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CarSessionTest {
    companion object {
        @BeforeClass @JvmStatic fun on() { Dormant.forTests = true }
        @AfterClass @JvmStatic fun off() { Dormant.forTests = false }
        const val UID = 10_777
    }

    private val app get() = RuntimeEnvironment.getApplication() as SirenApp
    private var ended = 0
    private val cert = byteArrayOf(1, 2, 3)

    @Before fun ready() {
        app.noSession = true // (Robolectric has no service to bind)
        app.dormant.exit = { ended++ }
        app.car.callers = CarCallers(app, mapOf(CarCallers.AUTO to setOf(CarCallers.print(cert))))
        install(CarCallers.AUTO, UID, cert)
    }

    private fun install(pkg: String, uid: Int, vararg signed: ByteArray) {
        val pm = shadowOf(app.packageManager)
        pm.installPackage(PackageInfo().apply {
            packageName = pkg
            applicationInfo = ApplicationInfo().also { it.packageName = pkg; it.uid = uid }
            signingInfo = Shadow.newInstanceOf(SigningInfo::class.java).also { shadowOf(it).setSignatures(signed.map { b -> Signature(b) }.toTypedArray()) }
        })
        pm.setPackagesForUid(uid, pkg)
    }

    private fun caller(pkg: String, uid: Int = UID) = ControllerInfo.createTestOnlyControllerInfo(pkg, 1, uid, 0, 0, false, Bundle.EMPTY, false)
    private fun pass(ms: Long = 1) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun <T> ListenableFuture<T>.now(): T { val t0 = System.currentTimeMillis(); while (!isDone && System.currentTimeMillis() - t0 < 5_000) { pass(); Thread.sleep(5) }; return get() }
    private val library get() = CarLibrary(app.car)
    private fun session(): MediaLibrarySession {
        app.dormant.wake("test")
        val s = org.robolectric.Robolectric.buildService(PlaybackService::class.java).create().get()
        return s.onGetSession(caller("any"))!!
    }

    @Test fun nameAndSignatureTogether() {
        assertTrue(app.car.callers.check(CarCallers.AUTO, UID).ok)
        // the right name, another's signature
        install(CarCallers.AUTO, UID + 1, byteArrayOf(9)); assertFalse(app.car.callers.check(CarCallers.AUTO, UID + 1).ok)
        // the right name, said by another app
        assertFalse(app.car.callers.check(CarCallers.AUTO, UID + 2).ok)
        assertFalse(app.car.callers.check("org.kustom.widget", UID).ok)
        // the real list: Google's two apps, no debug certificate
        assertEquals(setOf(CarCallers.AUTO, CarCallers.GOOGLE), CarCallers.KNOWN.keys)
        assertTrue(CarCallers.KNOWN.values.flatten().all { it.matches(Regex("[0-9a-f]{64}")) && !it.startsWith("1975b2") && !it.startsWith("70811a") })
    }

    @Test fun onlyTheCheckedCallerSeesTheLibrary() {
        val s = session(); val l = library
        val other = caller("org.kustom.widget", 10_500)
        val o = l.onConnect(s, other)
        assertTrue(o.isAccepted); assertFalse(o.availablePlayerCommands.contains(Player.COMMAND_SET_MEDIA_ITEM))
        assertEquals("as before the car: a library, with nothing in it", LibraryResult.RESULT_SUCCESS, l.onGetLibraryRoot(s, other, null).now().resultCode)
        for (id in listOf(CarLibrary.NOTHING, CarShelf.ROOT) + CarShelf.TABS) assertTrue(l.onGetChildren(s, other, id, 0, 100, null).now().value!!.isEmpty())
        assertFalse(o.availableSessionCommands.contains(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH)); assertTrue(CarButtons.COMMANDS.none { o.availableSessionCommands.contains(it) })
        assertTrue(l.onSearch(s, other, "Lemon", null).now().resultCode != LibraryResult.RESULT_SUCCESS)
        assertTrue(l.onGetSearchResult(s, other, "Lemon", 0, 100, null).now().value!!.isEmpty())
        assertFalse(app.car.heard)

        val car = caller(CarCallers.AUTO)
        val c = l.onConnect(s, car)
        assertTrue(c.availablePlayerCommands.contains(Player.COMMAND_SET_MEDIA_ITEM)); assertTrue(c.availableSessionCommands.contains(SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN))
        assertTrue(app.car.heard)
        assertTrue(c.availableSessionCommands.contains(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH)); assertTrue(CarButtons.COMMANDS.all { c.availableSessionCommands.contains(it) })
        assertEquals(LibraryResult.RESULT_SUCCESS, l.onSearch(s, car, "Lemon", null).now().resultCode)
        assertNotNull(l.onGetSearchResult(s, car, "Lemon", 0, 1, null).now().value)
        val root = l.onGetLibraryRoot(s, car, null).now().value!!
        val tabs = l.onGetChildren(s, car, root.mediaId, 0, 100, null).now().value!!
        assertEquals(4, tabs.size); assertTrue(tabs.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.artworkUri!!.scheme == "content" })
        assertNotNull(l.onGetItem(s, car, tabs[0].mediaId).now().value)
        assertEquals(LibraryResult.RESULT_SUCCESS, l.onGetChildren(s, car, tabs[0].mediaId, 0, 100, null).now().resultCode)
        // connecting and looking around plays nothing
        pass(5_000); assertFalse(app.store.value.playback.playing); assertEquals(null, app.car.desk.waiting)
        s.release()
    }

    /** Siren has a receiver for the media keys: a library open to the system would put a "resume" card into the status bar. */
    @Test fun theSystemGetsNoLibrary() {
        val s = session()
        for (pkg in listOf(CarLibrary.SYSTEM_UI, app.packageName)) {
            val c = library.onConnect(s, caller(pkg, 10_001)).availableSessionCommands
            assertFalse(pkg, c.contains(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH))
            assertFalse(pkg, c.contains(SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT)); assertFalse(pkg, c.contains(SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN))
        }
        s.release()
    }

    /** 01-02, user "차량 추가": with Android Auto on, this phone's own sound is shown as the car's. */
    @Test fun theCarIsTheOutputWhileItIsOn() {
        fun icon() = com.oneuibook.siren.next.output.Outputs.label(com.oneuibook.siren.next.state.OutputDevice.THIS_PHONE, app.routes.now.value.current).glyph
        val s = session()
        library.onConnect(s, caller("org.other", 10_500)); assertEquals(com.oneuibook.siren.next.ui.Glyph.DEVICE_PHONE, icon())
        library.onConnect(s, caller(CarCallers.AUTO)); assertEquals(com.oneuibook.siren.next.ui.Glyph.CAR, icon())
        app.car.closed(); assertEquals(com.oneuibook.siren.next.ui.Glyph.DEVICE_PHONE, icon())
        s.release()
    }

    @Test fun aPickFromAnotherAppIsNothing() {
        val s = session()
        val id = CarShelf.GO_ON
        assertTrue(runCatching { library.onSetMediaItems(s, caller("org.other", 10_500), mutableListOf(MediaItem.Builder().setMediaId(id).build()), 0, 0).get() }.isFailure)
        assertEquals(null, app.car.desk.waiting)
        library.onConnect(s, caller(CarCallers.AUTO))
        library.onSetMediaItems(s, caller(CarCallers.AUTO), mutableListOf(MediaItem.Builder().setMediaId(id).build()), 0, 0)
        assertNotNull(app.car.desk.waiting)
        app.car.desk.left(); s.release()
    }

    /** "OO 틀어 줘" comes as an item with words and no id. */
    @Test fun wordsAreLookedForAndOnlyForACheckedCaller() {
        val s = session()
        fun said(words: String) = mutableListOf(MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(words).build()).build())
        library.onSetMediaItems(s, caller("org.other", 10_500), said("Lemon"), 0, 0); assertEquals(null, app.car.desk.waiting)
        library.onConnect(s, caller(CarCallers.AUTO))
        library.onSetMediaItems(s, caller(CarCallers.AUTO), said("Lemon"), 0, 0); assertEquals("Lemon", app.car.desk.waiting!!.title)
        app.car.desk.left(); s.release()
    }

    /** AA2: ♡, shuffle and repeat are the session's while a car is on, and nothing of them is left after it. */
    @Test fun theButtonsAreThereOnlyWithACar() {
        val s = session(); pass()
        app.store.update { state }; app.car.follow(); pass()
        assertTrue(s.mediaButtonPreferences.isEmpty())
        library.onConnect(s, caller(CarCallers.AUTO)); pass(); app.store.update { state }; app.car.follow(); pass()
        fun icons() = s.mediaButtonPreferences.map { it.icon }
        assertEquals(listOf(CommandButton.ICON_HEART_UNFILLED, CommandButton.ICON_SHUFFLE_OFF, CommandButton.ICON_REPEAT_OFF), icons())
        assertTrue("none in ⏮'s or ⏭'s place", s.mediaButtonPreferences.all { it.slots.asList() == listOf(CommandButton.SLOT_OVERFLOW) })
        app.store.update { it.copy(shuffle = true, repeat = RepeatMode.ONE) }; app.car.follow(); pass()
        assertEquals(listOf(CommandButton.ICON_HEART_UNFILLED, CommandButton.ICON_SHUFFLE_ON, CommandButton.ICON_REPEAT_ONE), icons())
        // a song on its way has no ♡ yet
        app.car.desk.say(Said("Lemon")); pass(0)
        if (app.car.desk.waiting != null) assertEquals(2, icons().size)
        // the car drives off: Android Auto stays connected, and says it has no car
        ShadowContentResolver.registerProviderInternal("androidx.car.app.connection", object : android.content.ContentProvider() {
            override fun onCreate() = true
            override fun query(u: android.net.Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = android.database.MatrixCursor(arrayOf("CarConnectionState")).apply { addRow(arrayOf(0)) }
            override fun getType(u: android.net.Uri): String? = null
            override fun insert(u: android.net.Uri, v: android.content.ContentValues?): android.net.Uri? = null
            override fun delete(u: android.net.Uri, s: String?, a: Array<out String>?) = 0
            override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<out String>?) = 0
        })
        app.sendBroadcast(Intent("androidx.car.app.connection.action.CAR_CONNECTION_UPDATED"))
        val t0 = System.currentTimeMillis(); while (app.car.on && System.currentTimeMillis() - t0 < 5_000) { pass(); Thread.sleep(5) }
        assertFalse(app.car.on); assertTrue(app.car.heard); pass()
        assertTrue(s.mediaButtonPreferences.isEmpty()); assertTrue(s.sessionExtras.isEmpty)
        s.release()
    }

    @Test fun aButtonNobodyWasGivenDoesNothing() {
        val s = session()
        assertTrue(library.onCustomCommand(s, caller(CarCallers.AUTO), SessionCommand("else", Bundle.EMPTY), Bundle.EMPTY).get().resultCode != SessionResult.RESULT_SUCCESS)
        // (no car: a press that comes late presses nothing)
        app.store.update { state }
        library.onCustomCommand(s, caller(CarCallers.AUTO), CarButtons.COMMANDS[1], Bundle.EMPTY).get(); pass()
        assertFalse(app.store.value.shuffle); s.release()
    }

    /** Plan 5.5: the test app stays awake through a drive, playing or not, and sleeps once the car is gone. */
    @Test fun aCarKeepsTheTestAppAwake() {
        app.dormant.wake("test")
        app.car.connected(CarCallers.AUTO)
        assertTrue(app.car.on)
        pass(4 * Dormant.GRACE_MS)
        assertTrue(app.dormant.awake); assertEquals(0, ended)
        app.car.closed()
        assertFalse(app.car.on)
        pass(2 * Dormant.GRACE_MS + Dormant.LINGER_MS)
        assertFalse(app.dormant.awake); assertEquals(1, ended)
    }

    /** Google's app alone is no car. */
    @Test fun theVoiceAppIsNoCar() {
        app.dormant.wake("test"); app.car.connected(CarCallers.GOOGLE)
        assertTrue(app.car.heard); assertFalse(app.car.on); app.car.closed()
    }

    // ---- what the session shows

    private var state = PlayerState(track = Track(TrackId.of(Source.SPOTIFY, "T"), "Song", "Artist", "", 200_000), playback = Playback(playing = true, durationMs = 200_000))
    private val calls = ArrayList<String>()
    private val controls = object : PlayerControls {
        override fun toggle() { calls += "toggle" }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seek(ms: Long) { calls += "seek" }
        override fun toggleShuffle() { calls += "shuffle" }
        override fun cycleRepeat() { calls += "repeat" }
    }

    /** Plan 5.1 (b83 item 11): while this phone is only another device's remote, the car sees no song and its keys press nothing there. */
    @Test fun asARemoteThereIsNoSong() {
        val p = StorePlayer({ state }, controls)
        p.shows = { !it.output.remote }
        pass(); assertEquals("Song", p.mediaMetadata.title.toString()); assertTrue(p.playWhenReady)
        state = state.copy(output = OutputDevice("id", "TV", OutputDevice.Kind.CONNECT)); p.changed(); pass()
        assertEquals(0, p.mediaItemCount); assertFalse(p.playWhenReady); assertEquals(Player.STATE_IDLE, p.playbackState)
        p.seekToNext(); p.pause(); p.play(); p.shuffleModeEnabled = true; p.repeatMode = Player.REPEAT_MODE_ONE; pass()
        assertTrue("$calls", calls.isEmpty())
    }

    /** The same rule in the app: a device only found playing is on the phone's media card (user 12-25), and never in the car. */
    @Test fun aDeviceFoundPlayingIsThePhonesToShowNotTheCars() {
        app.dormant.wake("test")
        app.store.update { it.copy(track = state.track, playback = Playback(playing = true, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 200_000), output = OutputDevice("id", "Tab", OutputDevice.Kind.CONNECT)) }
        assertEquals(1, app.sessionPlayer.mediaItemCount)
        app.car.connected(CarCallers.AUTO)
        assertFalse(app.shows(app.store.value))
        assertEquals(0, app.sessionPlayer.mediaItemCount); assertFalse(app.sessionPlayer.playWhenReady)
        app.car.closed(); pass()
        assertEquals("the car gone: the phone's card again", 1, app.sessionPlayer.mediaItemCount)
    }

    @Test fun aSongOnItsWayIsShownAndCanBeLetGo() {
        var waiting: CarDesk.Waiting? = null
        val p = StorePlayer({ state }, controls)
        p.waiting = { waiting }; p.letGo = { waiting = null }
        pass(); assertFalse("no picks from outside without the car", p.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM))
        p.picks = { true }; waiting = CarDesk.Waiting("row", "spotify:N", "Next", "A", null); p.changed(); pass()
        assertTrue(p.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM))
        assertEquals("Next", p.mediaMetadata.title.toString()); assertEquals(Player.STATE_BUFFERING, p.playbackState); assertTrue(p.playWhenReady)
        assertEquals("row", p.currentMediaItem!!.mediaId)
        p.pause(); pass(); assertEquals("Song", p.mediaMetadata.title.toString()); assertEquals(null, waiting)
        p.idOf = { "its row" }; p.changed(); pass(); assertEquals("its row", p.currentMediaItem!!.mediaId)
    }

    private fun song(id: String, title: String = id) = Track(TrackId.of(Source.SPOTIFY, id), title, "Artist", "", 200_000)

    /** AA2: the songs after this one, only for a car, and a tap plays that song wherever it stands by then. */
    @Test fun theQueueIsTheCarsAlone() {
        var car = false
        val went = ArrayList<Int>()
        state = state.copy(upNext = listOf(song("A"), song("B"), song("T"), song("A")), context = PlayContext(ContextKind.PLAYLIST, "드라이브"))
        val p = StorePlayer({ state }, controls)
        p.queued = { car }; p.jump = { went += it }
        pass(); assertEquals("without a car: as before", 1, p.mediaItemCount); assertFalse(p.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM))
        p.seekToDefaultPosition(1); pass(); assertTrue(went.isEmpty())
        car = true; p.changed(); pass()
        assertEquals(listOf("Song", "A", "B", "T", "A"), (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaMetadata.title.toString() })
        assertEquals(0, p.currentMediaItemIndex); assertEquals("드라이브", p.playlistMetadata.title.toString())
        p.seekToDefaultPosition(2); pass(); assertEquals(listOf(1), went)
        // the list went on by a song before the tap came
        state = state.copy(upNext = state.upNext.drop(1)); p.seekToDefaultPosition(2); pass(); assertEquals(listOf(1, 0), went)
        // a song no longer in it plays nothing
        p.changed(); pass(); state = state.copy(upNext = emptyList()); p.seekToDefaultPosition(1); pass(); assertEquals(2, went.size)
        assertTrue("$calls", calls.isEmpty())
        // ⏭ is still ⏭
        state = state.copy(upNext = listOf(song("A"))); p.changed(); pass(); p.seekToNext(); pass(); assertEquals(listOf("next"), calls); assertEquals(2, went.size)
    }

    @Test fun aLongQueueIsCut() {
        state = state.copy(upNext = (1..200).map { song("s$it") })
        val p = StorePlayer({ state }, controls); p.queued = { true }
        pass(); assertEquals(51, p.mediaItemCount)
    }

    @Test fun theCarFindsSiren() {
        val pm = app.packageManager
        val info = pm.getApplicationInfo(app.packageName, PackageManager.GET_META_DATA)
        val x = app.resources.getXml(info.metaData.getInt("com.google.android.gms.car.application"))
        val uses = generateSequence { x.next().takeIf { it != org.xmlpull.v1.XmlPullParser.END_DOCUMENT } }.filter { it == org.xmlpull.v1.XmlPullParser.START_TAG && x.name == "uses" }.map { x.getAttributeValue(null, "name") }.toList()
        assertEquals(listOf("media"), uses)
        val found = pm.queryIntentServices(Intent("androidx.media3.session.MediaLibraryService").setPackage(app.packageName), PackageManager.MATCH_DISABLED_COMPONENTS)
        assertTrue(found.any { it.serviceInfo.name == PlaybackService::class.java.name })
    }
}
