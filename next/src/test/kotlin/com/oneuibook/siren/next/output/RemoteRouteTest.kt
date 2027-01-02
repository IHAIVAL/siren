package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.output.RemoteRoute.Spot
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.OutputDevice.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * User 12-26: "스포티파이 원본은 재생 보내면 나우반에서도 재생기기가 그쪽으로 나오던데 사이렌은 이 휴대전화네". Which device the
 * system is told of, when, and what a pick in the phone's own list of outputs does. The system's side is played by [Sys]
 * by its rules (AOSP 16 and 17); the real one is in [RemoteRouteSystemTest].
 */
class RemoteRouteTest {
    private var now = 1_000_000L
    private val timers = ArrayList<Pair<Long, Runnable>>()
    private val picks = ArrayList<Spot?>()
    private var told = 0

    /** Binds the provider only while the app on the screen looks for routes or has a session, and answers a moment later. */
    private inner class Sys : RemoteRoute.Phone {
        override lateinit var heard: RemoteRoute.Heard
        var published = emptyList<Spot>()
        var looking: Boolean? = null
        /** The app is on the screen, as the system sees it. */
        var front = true
        var refuses = false
        /** The session there is: its id and its device. */
        var session: Pair<String, Spot>? = null
        var asked = 0
        private var known = emptyList<Spot>()
        private var n = 0
        val todo = ArrayDeque<() -> Unit>()

        fun turn() {
            val bound = session != null || (looking == true && front)
            val l = if (bound && looking != null) published else emptyList()
            if (l != known) { known = l; todo += { heard.listed() } }
        }
        fun run() { turn(); while (todo.isNotEmpty()) { todo.removeFirst()(); turn() } }

        override fun publish(spots: List<Spot>) { published = spots }
        override fun look(looking: Boolean?) { this.looking = looking }
        override fun go(route: String): Boolean {
            val to = known.firstOrNull { it.route == route } ?: return false
            asked++
            todo += { if (refuses) heard.refused() else on(to) }
            return true
        }
        override fun move(route: String) { val to = published.first { it.route == route }; if (!deaf) todo += { if (session != null) on(to) } }
        private fun on(to: Spot) { val id = "siren:" + ++n; session = id to to; heard.on(id, to.route) }
        override fun drop() { session = null }
        var deaf = false

        /** The phone's own list: its rows beside this phone, and a pick in it. */
        fun rows() = known.map { it.name }
        fun picks(name: String) { heard.picked(known.first { it.name == name }.route); run() }
        fun picksThisPhone() { session = null; heard.left(); run() }
        /** Android's own word for a change nobody asked for. */
        fun fallsBack() { session = null; heard.fellBack(); run() }
    }

    private val sys = Sys()
    private val route = RemoteRoute(sys, { now }, { ms, r -> timers += now + ms to r }, { r -> timers.removeAll { it.second === r } }, { picks += it }, { told++ }, { byItself })
    private var byItself = false

    private val tab = Spot(Kind.SIREN, "tabtabtab1", "Tab S10+", "TABLET")
    private val pc = Spot(Kind.SIREN, "pcpcpcpc01", "RogAlly", "PC")
    private val speaker = Spot(Kind.CONNECT, "c1", "거실 스피커", "Speaker")

    private fun plays(s: Spot?, vararg others: Spot) { route.follow(s, others.toList()); sys.run() }
    private fun screen(on: Boolean) { sys.front = on; route.app(on); sys.run() }
    private fun pass(ms: Long) {
        val until = now + ms
        while (true) {
            val t = timers.filter { it.first <= until }.minByOrNull { it.first } ?: break
            timers.remove(t); now = maxOf(now, t.first); t.second.run(); sys.run()
        }
        now = until
    }
    private fun assertNamed(name: String) {
        assertEquals(name, sys.session?.second?.name)
        assertEquals("the media session carries the id of the session with that name", sys.session?.first, route.id)
    }
    private fun assertNone() { assertNull(route.id); assertNull(sys.session); assertNull(sys.looking); assertTrue(sys.published.isEmpty()) }

    /** What the user reported, for both kinds of device. */
    @Test fun theDeviceThatPlaysIsNamed() {
        screen(true)
        for (s in listOf(tab, speaker)) {
            plays(s)
            assertNamed(s.name)
            plays(null)
            assertNone()
        }
    }

    @Test fun thisPhonesOwnSoundIsTheSystemsToName() {
        screen(true)
        plays(null, tab, pc)
        assertNone(); assertEquals(0, sys.asked); assertEquals(0, told); assertTrue(timers.isEmpty())
    }

    /** The store changes with every report of the song: the system is told of a device once. */
    @Test fun theSameDeviceIsAskedForOnce() {
        screen(true)
        repeat(5) { plays(tab, tab, pc) }
        assertEquals(1, sys.asked); assertEquals(1, told)
        assertFalse("listening is enough with a session", sys.looking!!)
        assertTrue(timers.isEmpty())
    }

    @Test fun anotherDeviceAndAnotherNameAreShownAnew() {
        screen(true)
        plays(tab)
        val first = route.id
        plays(pc)
        assertNamed("RogAlly"); assertTrue(route.id != first)
        plays(pc.copy(name = "책상 PC"))
        assertNamed("책상 PC")
        assertTrue("no pick of the user's", picks.isEmpty())
    }

    /** The system starts Siren's side only with the app on the screen; from then on a change needs it no more. */
    @Test fun withTheAppOffTheScreenItWaitsAndOnceThereItFollows() {
        plays(tab)
        assertNull(route.id); assertFalse("nothing is searched for", sys.looking!!)
        screen(true)
        assertNamed("Tab S10+")
        screen(false)
        plays(pc)
        assertNamed("RogAlly")
        plays(null)
        assertNone()
    }

    @Test fun routesAreLookedForAShortWhileOnly() {
        sys.front = false // (the system takes the app for not there: nothing ever comes)
        route.app(true)
        plays(tab)
        assertTrue(sys.looking!!)
        pass(RemoteRoute.LOOK_MS - 1)
        assertTrue(sys.looking!!)
        pass(1)
        assertFalse(sys.looking!!); assertTrue(timers.isEmpty())
        plays(tab, pc)
        assertFalse("another row in the list is no reason to look again", sys.looking!!)
        screen(false); screen(true)
        assertNamed("Tab S10+")
    }

    /** The name was pressed and this phone picked: the sound comes here, and no session begins again while it does. */
    @Test fun thisPhonePickedInThePhonesListBringsTheSoundHere() {
        screen(true)
        plays(tab, tab, pc)
        assertEquals(listOf("Tab S10+", "RogAlly"), sys.rows())
        sys.picksThisPhone()
        assertEquals(listOf<Spot?>(null), picks)
        plays(tab, tab, pc) // (the store still says the tablet)
        assertNone()
        plays(null)
        assertNone()
        plays(tab)
        assertNamed("Tab S10+")
        assertEquals(1, picks.size)
    }

    @Test fun anotherDevicePickedInThePhonesListGetsTheSong() {
        screen(true)
        plays(tab, tab, pc, speaker)
        sys.picks("RogAlly")
        assertEquals(listOf<Spot?>(pc), picks)
        assertNamed("RogAlly")
        plays(tab, tab, pc, speaker) // (the store still says the tablet)
        assertNamed("RogAlly")
        plays(pc, tab, pc, speaker)
        assertNamed("RogAlly")
        pass(RemoteRoute.MOVE_MS)
        assertNamed("RogAlly")
        assertEquals("one session goes from device to device", 1, sys.asked)
        assertEquals(1, picks.size)
    }

    /**
     * User 01-02, songs going from device to device with nobody's hand on them: what this device follows by itself is not brought here
     * when the phone's own output takes over and nobody asked for it. Where the user picked that device, it is as before.
     */
    @Test fun anOutputNobodyPickedDoesNotBringTheSoundHere() {
        screen(true)
        plays(tab, tab, pc)
        byItself = true
        sys.fallsBack()
        assertEquals(emptyList<Spot?>(), picks)
        assertNull(route.id); assertNull(sys.session)
        screen(false); screen(true)
        assertNamed("Tab S10+")
        byItself = false
        sys.fallsBack()
        assertEquals(listOf<Spot?>(null), picks)
    }

    /** The device never took the song: the card tells the truth again. */
    @Test fun aPickThatCameToNothingIsTakenBack() {
        screen(true)
        plays(tab, tab, pc)
        sys.picks("RogAlly")
        pass(RemoteRoute.MOVE_MS)
        assertNamed("Tab S10+")
        sys.picksThisPhone()
        pass(RemoteRoute.MOVE_MS)
        assertNamed("Tab S10+")
        screen(false)
        sys.picksThisPhone()
        pass(RemoteRoute.MOVE_MS)
        assertNull("nothing is looked for with the app off the screen", route.id)
        screen(true)
        assertNamed("Tab S10+")
        assertEquals(listOf(pc, null, null), picks)
    }

    /** Siren's own list picked this phone: the route goes first, so that Android can move the phone's sound. */
    @Test fun pickedInSirensOwnListTheRouteGoesFirst() {
        screen(true)
        plays(tab)
        route.leave()
        assertNone()
        assertTrue("it is no pick of the system's list", picks.isEmpty())
        plays(tab)
        assertNone()
        plays(null)
        assertNone()
    }

    /** Asked for the tablet, then the PC plays, then the answer for the tablet comes. */
    @Test fun aLateAnswerGivesWayToTheDeviceThatPlays() {
        screen(true)
        route.follow(tab, listOf(pc)); sys.turn()
        while (sys.asked == 0) { sys.todo.removeFirst()(); sys.turn() }
        plays(pc, tab)
        assertNamed("RogAlly")
        assertTrue(picks.isEmpty())
    }

    /** Asked for, and then nothing plays elsewhere: what comes is let go. */
    @Test fun anAnswerThatComesTooLateIsLetGo() {
        screen(true)
        route.follow(tab, emptyList()); sys.turn()
        while (sys.asked == 0) { sys.todo.removeFirst()(); sys.turn() }
        plays(null)
        assertNone()
        assertTrue(picks.isEmpty())
    }

    @Test fun refusedItIsNotAskedForAgainUntilTheAppIsOpened() {
        screen(true)
        sys.refuses = true
        plays(tab)
        repeat(3) { plays(tab, pc.copy(name = "PC $it")) }
        assertEquals(1, sys.asked); assertNull(route.id)
        sys.refuses = false
        screen(false); screen(true)
        assertNamed("Tab S10+")
    }

    /** The next device's session does not come: the card names none rather than the last one. */
    @Test fun theLastDevicesNameDoesNotStay() {
        screen(true)
        plays(tab)
        sys.deaf = true
        plays(pc)
        assertNamed("Tab S10+")
        pass(RemoteRoute.ASK_MS)
        assertNull(route.id); assertNull(sys.session)
        screen(false); screen(true)
        assertNamed("RogAlly")
        assertTrue(picks.isEmpty())
    }

    /** Gone by itself (another user of the phone, say) it is no pick: the song stays where it is. */
    @Test fun aSessionLostMovesNoSong() {
        screen(true)
        plays(tab)
        sys.session = null
        sys.heard.lost(); sys.run()
        assertNull(route.id); assertTrue(picks.isEmpty())
        screen(false); screen(true)
        assertNamed("Tab S10+")
    }

    @Test fun onlyAnotherDeviceWithANameIsOne() {
        assertNotNull(RemoteRoute.spot(OutputDevice("t", "Tab S10+", Kind.CONNECT)))
        assertNotNull(RemoteRoute.spot(OutputDevice("t", "Tab S10+", Kind.SIREN)))
        assertNull(RemoteRoute.spot(OutputDevice.THIS_PHONE))
        assertNull(RemoteRoute.spot(OutputDevice("b", "Buds4 Pro", Kind.BLUETOOTH)))
        assertNull(RemoteRoute.spot(OutputDevice("t", "", Kind.CONNECT)))
    }

    /** A PC's own player on Spotify Connect and the PC are one device: the name of its row, and no second one to pick beside it. */
    @Test fun aSirensOwnPlayerIsThatSiren() {
        val ally = com.oneuibook.siren.next.core.ffi.Peer("pcpcpcpc01", "RogAlly", "PC", spotifyDevice = "c9")
        assertEquals(pc, RemoteRoute.spot(OutputDevice("c9", "Siren PC (6167)", Kind.CONNECT, "Computer"), listOf(ally)))
        assertEquals("Spotify's own app on it", pc, RemoteRoute.spot(OutputDevice("c7", "rogally", Kind.CONNECT, "Computer"), listOf(ally)))
        assertEquals("another device", speaker, RemoteRoute.spot(OutputDevice("c1", "거실 스피커", Kind.CONNECT, "Speaker"), listOf(ally)))
        screen(true)
        plays(RemoteRoute.spot(OutputDevice("c9", "Siren PC (6167)", Kind.CONNECT, "Computer"), listOf(ally)), pc, speaker)
        assertNamed("RogAlly"); assertEquals(listOf("RogAlly", "거실 스피커"), sys.rows())
    }
}
