package com.oneuibook.siren.next.car

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.SearchState
import com.oneuibook.siren.next.browse.Shelves
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a pick in the car and its ▶ do to the player: nothing before one of them, and on this phone after. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "ko")
class CarDeskTest {
    private val did = ArrayList<String>()
    private var now = 1_000L
    private val due = ArrayList<Pair<Long, () -> Unit>>()
    private val reads = ArrayList<() -> Unit>()
    private var remote = false
    private val port = object : CarDesk.Port {
        override var state = PlayerState()
        override fun shows(s: PlayerState) = !remote
        override fun here() { did += "here"; remote = false }
        override fun toggle() { did += "toggle"; state = state.copy(playback = state.playback.copy(playing = !state.playback.playing)) }
        override fun play(l: LastHere.Last) { did += "last ${l.track} ${l.place}" }
        override fun clock() = now
        override fun later(ms: Long, f: () -> Unit) { due += now + ms to f }
        override fun <T> read(f: () -> T, then: (T) -> Unit) { reads += { then(f()) } }
        override fun changed() {}
        override fun tell(what: Int) { did += "told $what" }
        override fun tell(text: String) { did += "told $text" }
    }
    private val f = Fixtures("cardesk").also { it.library(); it.model.loadProfile(); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
    private val acts = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { did += "play $offsetUri" }
        override fun playUris(uris: List<String>, index: Int) { did += "shuffled" }
        override fun openPlayer() {}
        override fun login() {}
    }
    private val prefs = f.ctx.getSharedPreferences("car_test", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private val last = LastHere(prefs)
    private val search = CarSearch(f.model, { it.run() }, { false })
    private val shelf = CarShelf(f.ctx, f.model, Shelves(f.ctx, f.model, acts) { false }, search)
    private val desk = CarDesk(port, shelf, last)

    private fun pass(ms: Long) {
        val end = now + ms
        while (true) { val d = due.filter { it.first <= end }.minByOrNull { it.first } ?: break; due.remove(d); now = maxOf(now, d.first); d.second() }
        now = end
    }
    private fun track(id: String, title: String = id) = Track(TrackId(id), title, "가수", "", 200_000)
    private fun plays(id: String, playing: Boolean = true, place: String? = null, name: String = "") {
        port.state = PlayerState(track = track(id), context = PlayContext(ContextKind.PLAYLIST, name, uri = place), playback = Playback(playing = playing, durationMs = 200_000))
        desk.follow(port.state)
    }

    @Test fun aPickPlaysHereAndIsShownUntilItSounds() {
        val row = shelf.page(CarShelf.TABS[1]).rows[3]
        plays("spotify:old"); assertTrue(did.isEmpty()); assertNull(desk.waiting)
        remote = true
        desk.pick(row.id)
        assertEquals(listOf("here", "play spotify:track:t3"), did); assertEquals(row.title, desk.waiting!!.title); assertEquals("spotify:t3", desk.waiting!!.uid)
        // (the old song's last word is not the new song)
        plays("spotify:old"); assertEquals(row.title, desk.waiting?.title)
        plays("spotify:t3", playing = false); assertTrue(desk.waiting != null)
        plays("spotify:t3"); assertNull(desk.waiting)
        assertEquals(row.id, desk.idOf(track("spotify:t3"))); assertNull(desk.idOf(track("spotify:else")))
        desk.left(); assertNull(desk.idOf(track("spotify:t3")))
    }

    @Test fun aForgottenListIsReadFirstAndOnlyTheLastPickPlays() {
        val rows = shelf.page(CarShelf.TABS[1]).rows
        val fresh = CarDesk(port, CarShelf(f.ctx, f.model, Shelves(f.ctx, f.model, acts) { false }, search), last)
        fresh.pick(rows[1].id); fresh.pick(rows[2].id)
        assertTrue(did.isEmpty()); assertTrue(fresh.waiting != null)
        reads.forEach { it() }
        assertEquals(listOf("here", "play spotify:track:t2"), did)
    }

    @Test fun aPauseLetsTheSongOnItsWayGo() {
        val id = shelf.page(CarShelf.TABS[1]).rows[1].id
        val fresh = CarDesk(port, CarShelf(f.ctx, f.model, Shelves(f.ctx, f.model, acts) { false }, search), last)
        fresh.pick(id); fresh.pause(); reads.forEach { it() }
        assertNull(fresh.waiting); assertTrue(did.isEmpty())
    }

    @Test fun aRowThatIsGoneSaysSoAndNothingWaitsForever() {
        desk.pick(CarShelf.key("play", "no list", "0", "x")); reads.forEach { it() }
        assertEquals(listOf("told ${R.string.load_failed}"), did); assertNull(desk.waiting)
        did.clear()
        desk.pick(shelf.page(CarShelf.TABS[1]).rows[1].id); assertTrue(desk.asked())
        pass(50_000); assertNull(desk.waiting); pass(20_000); assertFalse(desk.asked())
    }

    /** "OO 틀어 줘": the words stand on the screen while they are looked for, and nothing plays before something is found. */
    @Test fun whatIsSaidIsFoundAndPlays() {
        f.ok(SearchState.PATH + SpotifyBrowse.enc("hype boy"), org.json.JSONObject().put("tracks", org.json.JSONObject(Fixtures.page(Fixtures.track("t5", "Hype Boy", "NewJeans"), Fixtures.track("t6", "Hype", "Else")))).toString())
        plays("spotify:old"); remote = true
        desk.say(Said("hype boy"))
        assertEquals("hype boy", desk.waiting!!.title); assertTrue(did.isEmpty())
        plays("spotify:old"); assertEquals("hype boy", desk.waiting!!.title)
        reads.forEach { it() }
        assertEquals(listOf("here", "shuffled"), did); assertEquals("Hype Boy", desk.waiting!!.title); assertEquals("spotify:t5", desk.waiting!!.uid)
        plays("spotify:t5"); assertNull(desk.waiting)
    }

    @Test fun whatIsNotFoundIsSaidInTheCar() {
        f.ok(SearchState.PATH + SpotifyBrowse.enc("없는 노래"), "{}")
        desk.say(Said("없는 노래")); reads.forEach { it() }
        assertEquals(listOf("told " + f.ctx.getString(R.string.car_not_found, "없는 노래")), did); assertNull(desk.waiting)
        // (a pause, or another pick, while it is looked for: it doesn't play after all)
        did.clear(); reads.clear()
        desk.say(Said("없는 노래")); desk.pause(); reads.forEach { it() }
        assertTrue(did.isEmpty()); assertNull(desk.waiting)
    }

    /** What the app says after a tap on the queue is for the car, for a while. */
    @Test fun aTapOnTheQueueIsAskedForInTheCar() {
        assertFalse(desk.asked()); pass(60_000); desk.touched(); assertTrue(desk.asked()); pass(60_000); assertFalse(desk.asked())
    }

    @Test fun playGoesOnWithTheSongShown() {
        plays("local:1", playing = false)
        desk.resume(); assertEquals(listOf("toggle"), did)
        desk.resume(); assertEquals("already playing", listOf("toggle"), did)
    }

    @Test fun playWithNothingShownGoesOnWithTheLastSpotifySong() {
        last.played(PlayerState(track = track("spotify:t9", "Lemon"), context = PlayContext(ContextKind.PLAYLIST, "드라이브", uri = "spotify:playlist:p1")))
        // (kept over the end of the app)
        val again = CarDesk(port, shelf, LastHere(prefs))
        assertEquals("드라이브", again.next()!!.title); assertEquals("Lemon", again.next()!!.song)
        again.pick(CarShelf.GO_ON)
        assertEquals(listOf("here", "last spotify:t9 spotify:playlist:p1"), did); assertEquals("Lemon", again.waiting!!.title)
    }

    @Test fun thePhonesOwnQueueIsWaitedForAMoment() {
        last.played(PlayerState(track = track("local:1")))
        desk.resume(); assertTrue(did.isEmpty()); pass(400); assertTrue(did.isEmpty())
        port.state = PlayerState(track = track("local:1"), playback = Playback(playing = false)); pass(200)
        assertEquals(listOf("toggle"), did)
    }

    @Test fun withNothingEverPlayedItSaysSo() {
        assertNull(desk.next())
        desk.resume(); pass(5_000)
        assertEquals(listOf("told ${R.string.car_nothing_yet}"), did); assertNull(desk.waiting)
    }

    /** Another device plays and this phone only shows it: ▶ in the car never presses that device's ▶. */
    @Test fun playAsARemoteIsNotTheOtherDevices() {
        plays("spotify:there"); port.state = port.state.copy(output = OutputDevice("id", "TV", OutputDevice.Kind.CONNECT)); remote = true
        assertNull(desk.next())
        last.played(PlayerState(track = track("spotify:mine")))
        assertEquals("spotify:mine", desk.next()!!.song)
        desk.resume(); assertEquals(listOf("here", "last spotify:mine "), did)
    }
}
