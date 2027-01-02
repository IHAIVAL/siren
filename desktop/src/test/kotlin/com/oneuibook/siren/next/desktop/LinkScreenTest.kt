package com.oneuibook.siren.next.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SecureVault
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.core.ffi.NotSynced
import com.oneuibook.siren.next.core.ffi.Pairing
import com.oneuibook.siren.next.core.ffi.SyncTrouble
import com.oneuibook.siren.next.core.ffi.Syncing
import com.oneuibook.siren.next.core.ffi.Typed
import com.oneuibook.siren.next.core.ffi.pairCodeShown
import com.oneuibook.siren.next.desktop.design.TAG_DIALOG
import com.oneuibook.siren.next.desktop.design.TAG_MENU
import com.oneuibook.siren.next.desktop.design.TAG_SWITCH
import com.oneuibook.siren.next.desktop.link.PcLink
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_DEVICE
import com.oneuibook.siren.next.link.Reach
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.settings.Ground
import java.awt.EventQueue
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siren 링크 where the user looks for it (12-24 "사이렌 커넥트 어디"): the device button in the play bar, and 설정 > 내 Siren 기기. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class LinkScreenTest : PcWindowRig() {
    private val wifi = Wifi()
    override val net get() = wifi.net
    private lateinit var other: PcApp

    /** (a machine without a sound card plays nothing, and a song that does not sound is not one that plays) */
    override fun output() = SongOut { rate, ahead, _ -> FakeOutput("this PC", rate, ahead) }

    /** (the rig's songs are 8 s long: on a slow machine the one looked for has given way to the next, or the last has ended) */
    override fun before() { for (n in 1..2) File(dir, "music/가수 1/새벽 산책/0$n - 노래 $n.wav").apply { check(isFile) }.writeBytes(silence(n)) }

    @After fun closeOther() { if (::other.isInitialized) other.close(); wifi.cut() }

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)

    /** Another Siren of the user's with the same songs, which can be dialled as a phone can. */
    private fun another() {
        ui {
            other = PcApp(File(dir, "other"), Http { _, _, _, _ -> error("no network") }, names = wifi.net, out = SongOut { rate, ahead, _ -> FakeOutput("other", rate, ahead) })
            other.prefs.edit().putBoolean(PcLink.LISTEN, true).apply()
            other.folders.load()
            other.folders.useFolders(listOf(File(dir, "music").path))
            // (each app that is made sets Windows' own)
            SecureVault.seal = object : SecureVault.Seal { override fun seal(plain: String) = plain; override fun open(sealed: String) = sealed }
            for (a in listOf(app, other)) { a.share.install(); a.link.install() }
            other.link.setName("거실 태블릿")
        }
        // (a slow machine has not read them by the time the first is to play)
        val until = System.nanoTime() + 20_000_000_000
        while (other.library.songs.size < app.library.songs.size || other.folders.scan.value.unread != null) { check(System.nanoTime() < until) { "no songs there" }; Thread.sleep(20) }
    }

    /** The page is turned down until that shows. */
    private fun down(there: () -> Boolean) {
        mouse(PointerEventType.Move, 870f, 400f)
        var n = 0
        while (!there() && n++ < 20) { mouse(PointerEventType.Scroll, 870f, 400f, wheel = 1f); shot("link_down", 0.5f) }
    }
    private fun inMenu(words: String) = findAll(words = words).filter { r -> findAll(TAG_MENU).any { it.contains(r.center) } }
    private fun pick(words: String) = inMenu(words).first().center.let { click(it.x, it.y) }

    @Test fun `from the device button to a paired device, and the song there and back`() {
        songs()
        another()
        ui { app.play.playLocal(app.library.songs.sortedBy { it.title }, 0) }
        shot("link_bar", 0.6f)
        press(TAG_DEVICE)
        shot("link_menu_none", 0.6f)
        pick(app.getString(R.string.pc_link_connect))
        shot("link_page_off", 0.8f)
        assertEquals(Route.Settings("link"), app.browse.stack().last())

        find(TAG_SWITCH, app.getString(R.string.link_on)).center.let { click(it.x, it.y) }
        shot("link_page_on", 0.8f)
        assertTrue("the firewall is told of before anything is opened", findAll(words = app.getString(R.string.pc_link_show_note)).isNotEmpty())
        assertTrue(wifi.announced(com.oneuibook.siren.next.core.ffi.Service.PAIRING).isEmpty())
        ui { other.link.startPairing() }
        val code = pairCodeShown((other.link.core.now().pairing as Pairing.Showing).code)
        press(words = app.getString(R.string.link_code_digits))
        write("a" + code)
        shot("link_page_typed", 0.4f)
        press(words = app.getString(R.string.link_connect))
        shotUntil("link_page_paired") { findAll(words = "거실 태블릿").isNotEmpty() }
        assertTrue(app.link.paired())

        press(TAG_DEVICE)
        shotUntil("link_menu") { inMenu("거실 태블릿").isNotEmpty() }
        pick("거실 태블릿")
        shotUntil("link_remote") { app.link.remote.on && parts(TAG_BAR).any { it.first == "거실 태블릿" } }
        assertTrue(parts(TAG_BAR).toString(), app.link.remote.on)
        assertEquals("노래 1", app.store.value.track!!.title)

        press(TAG_DEVICE)
        shot("link_menu_remote", 0.6f)
        pick(app.getString(R.string.pc_this))
        shotUntil("link_back") { !app.link.remote.on && parts(TAG_BAR).none { it.first == "거실 태블릿" } }
        assertFalse(app.store.value.output.remote)
        assertTrue(app.local.owns)
    }

    @Test fun `how one device looks is how the other does, once both are switched to it`() {
        songs()
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        shotUntil("link_looks_met") { app.link.peers.value.isNotEmpty() && other.link.peers.value.isNotEmpty() }
        val row = app.getString(R.string.link_looks)
        ui { other.browse.app.setTheme("dark"); other.share.looks.setOn(true); app.browse.open(Route.Settings("link")) }
        shot("link_looks_off", 3f)
        assertEquals("off here", "system", app.browse.app.theme.value)
        down { findAll(TAG_SWITCH, row).isNotEmpty() }
        find(TAG_SWITCH, row).center.let { click(it.x, it.y) }
        shotUntil("link_looks_on") { app.browse.app.theme.value == "dark" }
        assertEquals("dark", app.browse.app.theme.value)

        // at once from then on, both ways, on the page that shows it too
        ui { app.browse.open(Route.Settings("look_home")) }
        shot("link_looks_home", 0.6f)
        val was = app.browse.refresh
        // (both are in this one process: what is shown is this one's again)
        ui { other.browse.homePrefs.set("recap", false); Ground.set(other.prefs, Ground.COLOUR); Ground.load(app.prefs) }
        shotUntil("link_looks_home_other") { app.browse.refresh > was && Ground.now == Ground.COLOUR }
        assertFalse(app.browse.homePrefs.on("recap"))
        assertEquals("colour", app.prefs.getString(Ground.PREF, null))
        ui { app.browse.app.setAccent("teal") }
        shotUntil("link_looks_back") { other.browse.app.accentKey.value == "teal" }
        assertEquals("teal", other.browse.app.accentKey.value)
    }

    /** User's spec 01-02 §9.2, §12.3: a device that was away was not on the page at all, and a sync that stopped looked like one that was done. */
    @Test fun `the page says how each device stands, and how far what they keep the same is`() {
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        fun says(id: Int, vararg of: Any) = findAll(words = app.getString(id, *of)).isNotEmpty()
        shotUntil("link_state_met") { app.link.peers.value.isNotEmpty() }
        ui { app.browse.open(Route.Settings("link")) }
        shot("link_state_top", 0.6f)
        down { says(R.string.link_sync_group) && says(R.string.link_looks) }
        shotUntil("link_state_here") { says(R.string.link_at_here, app.getString(R.string.link_idle)) && says(R.string.link_sync_done) }
        assertTrue(says(R.string.link_at_here, app.getString(R.string.link_idle)) && says(R.string.link_sync_done))
        ui { other.link.setOn(false) }
        shotUntil("link_state_again") { says(R.string.link_at_again) }
        assertTrue("its row stays", findAll(words = "거실 태블릿").isNotEmpty() && says(R.string.link_at_again))

        // (what half a minute or a full disk would bring)
        fun now(reach: Reach, sync: Syncing = app.share.status.value) = ui { app.link.reachFlow.value = reach; app.share.flow.value = sync }
        val none = Syncing(0u, 0u, 0L, "", null, 0u)
        now(Reach(running = true, looked = true), none.copy(trouble = SyncTrouble("거실 태블릿", NotSynced.CUT, 3u)))
        shot("link_state_not_found", 0.6f)
        assertTrue(says(R.string.link_at_not_found) && says(R.string.link_not_found_note))
        assertTrue(says(R.string.link_sync_failed) && says(R.string.link_sync_cut, "거실 태블릿", 3) && says(R.string.link_sync_later))
        assertFalse("nobody is there to ask", says(R.string.link_sync_again))
        now(Reach(running = true, otherTime = app.link.met.value.map { it.id }.toSet()), none.copy(done = 4u, of = 12u))
        shot("link_state_clock", 0.6f)
        assertTrue(says(R.string.link_at_clock) && says(R.string.link_sync_going) && says(R.string.link_sync_count, 4, 12))

        // it is there again: by itself, and the button looks through everything once more
        ui { other.link.setOn(true) }
        shotUntil("link_state_there") { says(R.string.link_at_here, app.getString(R.string.link_idle)) }
        // (the two look through everything again by themselves, and say so in between)
        shotUntil("link_state_full") { now(app.link.reach.value, none.copy(trouble = SyncTrouble("거실 태블릿", NotSynced.NO_ROOM, 2u), joined = 2u)); says(R.string.link_sync_full, "거실 태블릿", 2) }
        assertTrue(says(R.string.link_sync_full, "거실 태블릿", 2) && says(R.string.link_sync_joined, 2))
        val before = System.currentTimeMillis()
        press(words = app.getString(R.string.link_sync_again))
        shotUntil("link_state_done") { says(R.string.link_sync_done) }
        assertTrue("${app.share.status.value}", app.share.status.value.at >= before)
    }

    /** User's spec 01-02 §9.1: a Wi-Fi that hides the names. */
    @Test fun `the address the other device shows is typed here, and is known from then on`() {
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        shotUntil("link_address_met") { app.link.peers.value.isNotEmpty() }
        wifi.hides = true
        ui { for (a in listOf(app, other)) { a.link.setOn(false); a.prefs.edit().remove("link_places").apply() }; for (a in listOf(other, app)) a.link.setOn(true) }
        fun says(id: Int, vararg of: Any) = findAll(words = app.getString(id, *of)).isNotEmpty()
        ui { app.browse.open(Route.Settings("link")) }
        shot("link_address_top", 0.6f)
        down { says(R.string.link_by_address) && says(R.string.link_sync_group) }
        shot("link_address_none", 0.6f)
        assertTrue("nobody is found", app.link.peers.value.isEmpty() && app.link.address == null)

        val port = other.link.reach.value.port
        assertTrue("$port", port > 0)
        fun type(words: String) { press(words = app.getString(R.string.link_address_hint)); write(words); shot("link_address_typed", 0.4f); key(Key.Enter) }
        type("192.168.0.300:1")
        assertEquals("no address: nothing is tried", Typed.Idle, app.link.typed.value)
        // (it stays there, to be put right)
        repeat(20) { key(Key.Backspace) }
        shot("link_address_cleared", 0.4f)
        type("127.0.0.1:$port")
        shotUntil("link_address_reached") { says(R.string.link_address_reached, "거실 태블릿") && says(R.string.link_at_here, app.getString(R.string.link_idle)) }
        assertTrue(says(R.string.link_address_reached, "거실 태블릿") && app.link.peers.value.size == 1)

        // both are opened again: by itself, and the other is where it was
        ui { for (a in listOf(app, other)) a.link.setOn(false); for (a in listOf(other, app)) a.link.setOn(true) }
        shotUntil("link_address_again") { app.link.peers.value.isNotEmpty() }
        assertEquals(port, other.link.reach.value.port)
        assertEquals(1, app.link.peers.value.size)

        // a PC shows its own where others may come to it
        down { says(R.string.pc_link_listen) && says(R.string.link_name) }
        find(TAG_SWITCH, app.getString(R.string.pc_link_listen)).center.let { click(it.x, it.y) }
        shotUntil("link_address_own") { app.link.reach.value.port > 0 }
        // (a machine without a network has none)
        app.link.address?.let { a ->
            down { findAll(words = a).isNotEmpty() }
            shot("link_address_own", 0.6f)
            assertTrue(a, findAll(words = a).isNotEmpty() && a.endsWith(":${app.link.reach.value.port}"))
        }
    }

    @Test fun `a code is shown here, and goes with the page`() {
        ui { app.link.setOn(true); app.browse.open(Route.Settings("link")) }
        shot("link_code_before", 0.6f)
        press(words = app.getString(R.string.pc_link_show_do))
        shot("link_code", 0.6f)
        val code = (app.link.pairing.value as Pairing.Showing).code
        assertTrue(findAll(words = pairCodeShown(code)).isNotEmpty())
        ui { app.browse.back() }
        shot("link_code_left", 0.6f)
        assertEquals(Pairing.Idle, app.link.pairing.value)
    }

    @Test fun `with nothing here a device that plays is only driven, and the list says when it leaves`() {
        songs()
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        ui { other.play.playLocal(other.library.songs.filter { it.title == "노래 2" }, 0) }
        val row = "거실 태블릿"
        val plays = app.getString(R.string.pc_link_plays, "노래 2")
        // (with nothing here it is that one's remote by itself, and the bar names the song: its row says what it plays once it is not followed)
        shotUntil("link_playing") { app.link.remote.byItself && app.store.value.track?.title == "노래 2" }
        assertTrue(app.link.remote.byItself)
        ui { app.link.remote.end(true); app.store.update { it.copy(track = null) } }
        shotUntil("link_playing_alone") { !app.link.remote.on && app.link.peers.value.any { it.title == "노래 2" && it.playing } }
        press(TAG_DEVICE)
        // (its name alone, and what it plays in a line of its own)
        shotUntil("link_playing_menu") { inMenu(row).isNotEmpty() && inMenu(plays).isNotEmpty() }
        assertTrue(inMenu(plays).isNotEmpty())
        // (one that stands still says nothing of its song)
        ui { other.toggle() }
        shotUntil("link_paused_menu") { inMenu(row).isNotEmpty() && inMenu(plays).isEmpty() }
        ui { other.toggle() }
        shotUntil("link_plays_menu") { app.link.peers.value.any { it.title == "노래 2" && it.playing } }
        ui { other.link.setOn(false) }
        shotUntil("link_gone_menu") { inMenu(row).isEmpty() }
        assertTrue(inMenu(app.getString(R.string.link_searching)).isNotEmpty())
        ui { other.link.setOn(true) }
        shotUntil("link_again_menu") { inMenu(row).isNotEmpty() }
        pick(row)
        shotUntil("link_driven") { app.link.remote.on && app.store.value.track?.title == "노래 2" }
        assertTrue(other.local.owns && other.store.value.playback.playing)
    }

    /** 01-02: a paused song here took the place of the music on the device picked to be controlled. */
    @Test fun `a device that plays is only driven, though a paused song is here`() {
        songs()
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        ui { app.play.playLocal(app.library.songs.filter { it.title == "노래 1" }, 0) }
        shotUntil("link_mine") { app.store.value.playback.playing }
        assertTrue(app.store.value.playback.playing)
        ui { app.toggle(); other.play.playLocal(other.library.songs.filter { it.title == "노래 2" }, 0) }
        // (the PC follows by itself what plays there, and the paused song waits: picking the device then changes nothing of that)
        shotUntil("link_mine_follows") { app.link.remote.byItself && app.store.value.track?.title == "노래 2" }
        assertTrue(app.link.remote.byItself && app.link.kept == "노래 1")
        press(TAG_DEVICE)
        shotUntil("link_mine_menu") { inMenu("거실 태블릿").isNotEmpty() }
        pick("거실 태블릿")
        shotUntil("link_mine_driven") { app.link.remote.on && app.store.value.track?.title == "노래 2" }
        assertEquals("노래 2", other.store.value.track?.title)
        assertTrue(other.local.owns && other.store.value.playback.playing)
    }

    /** User 01-02 "같이 따라올것이지": what plays moves by itself now, also while the list of devices stands open. */
    @Test fun `the open list follows what begins on the other device`() {
        songs()
        another()
        ui { other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        ui { app.play.playLocal(app.library.songs.filter { it.title == "노래 1" }, 0) }
        shotUntil("link_open_mine") { app.store.value.playback.playing && app.link.peers.value.isNotEmpty() }
        press(TAG_DEVICE)
        val back = app.getString(R.string.link_own_again, "노래 1")
        shotUntil("link_open_menu") { inMenu("거실 태블릿").isNotEmpty() }
        assertTrue(inMenu(back).isEmpty())
        ui { other.play.playLocal(other.library.songs.filter { it.title == "노래 2" }, 0) }
        shotUntil("link_open_followed") { inMenu(back).isNotEmpty() }
        assertTrue("the way back to the own song", app.link.remote.byItself && inMenu(back).isNotEmpty())
        pick(back)
        shotUntil("link_open_back") { !app.link.remote.on && app.store.value.run { track?.title == "노래 1" && playback.playing } }
        assertTrue(app.store.value.run { track?.title == "노래 1" && playback.playing })
    }

    /** User 12-26 "로컬곡 사이렌 링크로 보내는건": from an album's menu to the other device, and how far it is. */
    @Test fun `an album is sent to a paired device from its menu`() {
        songs()
        another()
        ui { other.link.setName("거실 PC") }
        val album = LocalLibrary.groupItem(app.library.songs.first().albumKey, app.library.songs, true)
        ui { app.browse.open(Route.Detail(album)) }
        shot("give_album", 0.8f)
        ui { app.browse.menu.open(LocalLibrary.item(app.library.songs.first())) }
        shot("give_menu_unpaired", 0.6f)
        val send = app.getString(R.string.give_title)
        assertTrue("nobody to send it to", inMenu(send).isEmpty())
        ui { app.browse.menu.close(); other.link.startPairing(); app.link.join((other.link.core.now().pairing as Pairing.Showing).code) }
        shotUntil("give_paired") { app.link.peers.value.any { it.files } }
        ui { app.browse.menu.open(LocalLibrary.item(app.library.songs.first())) }
        shot("give_menu", 0.6f)
        pick(send)
        shotUntil("give_sheet") { findAll(TAG_DIALOG).isNotEmpty() && findAll(words = "거실 PC").isNotEmpty() }
        findAll(words = "거실 PC").last().center.let { click(it.x, it.y) }
        shotUntil("give_done") { findAll(words = app.getString(R.string.give_sent_had, "거실 PC")).isNotEmpty() }
        assertEquals("the same songs are there", app.library.songs.size, other.library.songs.size)
    }
}
