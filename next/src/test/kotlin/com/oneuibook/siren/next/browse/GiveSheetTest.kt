package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.Parcel
import com.oneuibook.siren.next.core.ffi.ParcelState
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.link.Giving
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.settings.Parcels
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.SongInfoRig
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** User 12-26 "로컬곡 사이렌 링크로 보내는건": "다른 기기로 보내기" of a song and of an album, and the sheet it opens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
class GiveSheetTest {
    private lateinit var act: ComponentActivity
    private val originalFetch = Images.fetch
    private val rig = SongInfoRig("give_sheet")
    private val m get() = rig.m

    /** The user's other devices, without a network. */
    private val giving = object : Giving {
        override var givable = true
        override val peers = MutableStateFlow(listOf(Peer("t", "탭 S10+", "TABLET", files = true), Peer("p", "서재 PC", "PC", files = true), Peer("o", "와이드 폴드", "FOLDABLE")))
        override fun glyph(peer: Peer) = Outputs.sirenGlyph(peer.form)
        override val parcels = MutableStateFlow(emptyList<Parcel>())
        val given = ArrayList<Pair<String, List<String>>>()
        val stopped = ArrayList<String>()
        override fun give(to: Peer, songs: List<LocalSong>) { given += to.id to songs.map { it.title } }
        override fun stopParcel(id: String) { stopped += id }
        override fun parcelsSeen() { parcels.value = parcels.value.filter { it.state == ParcelState.GOING } }
    }

    /** (an earlier test's screen, taken down after its end, leaves the dispatcher waiting: [Frames.fresh]) */
    @Before fun fresh() = Frames.fresh()

    @After fun back() {
        act.setContent {}; ShadowLooper.idleMainLooper(); act.finish()
        rig.app.giving = null
        rig.close(); Images.fetch = originalFetch
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun settle() = repeat(40) { Thread.sleep(5); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tap(what: String) {
        var at: SemanticsNode? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == what } == true }
        while (at != null && at.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent
        assertTrue("no '$what' to tap in ${texts()}", at != null)
        at!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun shot(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "give_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun str(id: Int, vararg a: Any) = rig.f.ctx.getString(id, *a)

    private fun start() {
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        rig.app.giving = giving
        rig.app.library.run { this as PhoneLibrary; giveCover(songs.first().albumKey, Fixtures.fakeImage("strobo")) }
        m.local = rig.app.library
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        m.openItem(LocalPages.groups(rig.app.library.songs, true).single { it.title == "strobo" }, null)
        settle()
    }
    private val song get() = com.oneuibook.siren.next.local.LocalLibrary.item(rig.app.library.songs.first { it.title == "踊り子" })
    private fun parcel(done: Int, state: ParcelState, title: String = "怪獣の花唄", percent: Int = 40) =
        Parcel("1", "t", "탭 S10+", sent = true, total = 2u, done = done.toUInt(), had = 0u, failed = 0u, title = title, percent = percent.toUInt(), state = state)

    @Test fun `an album goes to the device that is tapped, once, and how far it is stands under it`() {
        start()
        shot("1_album")
        tap(str(R.string.give_title))
        shot("2_sheet")
        assertTrue("${texts()}", texts().containsAll(listOf("탭 S10+", "서재 PC", str(R.string.give_old, "와이드 폴드"), str(R.string.give_note), "strobo · " + str(R.string.n_tracks, 2))))
        tap(str(R.string.give_old, "와이드 폴드"))
        assertTrue("an older Siren takes none", giving.given.isEmpty())

        tap("탭 S10+")
        assertEquals(listOf("t" to listOf("踊り子", "怪獣の花唄")), giving.given.map { (to, l) -> to to l.sorted() }.map { it.first to it.second.sortedByDescending { t -> t == "踊り子" } })
        giving.parcels.value = listOf(parcel(1, ParcelState.GOING)); settle()
        shot("3_going")
        assertTrue("${texts()}", str(R.string.give_going, 2, 2, "怪獣の花唄", 40) in texts())
        tap("탭 S10+")
        assertEquals("not twice at once", 1, giving.given.size)
        tap(str(R.string.give_stop))
        assertEquals(listOf("1"), giving.stopped)

        // (its device goes out of reach: how far it is stays)
        giving.peers.value = emptyList()
        giving.parcels.value = listOf(parcel(1, ParcelState.WAITING)); settle()
        shot("4_waiting")
        assertTrue("${texts()}", texts().containsAll(listOf(str(R.string.give_nobody), str(R.string.give_waiting, "탭 S10+", 1, 2))))
        giving.parcels.value = listOf(parcel(2, ParcelState.DONE)); settle()
        shot("5_done")
        assertTrue("${texts()}", str(R.string.give_sent, "탭 S10+", 2, 0) in texts())
        assertFalse(str(R.string.give_stop) in texts())
    }

    @Test fun `the settings page shows what is on its way, and asks before it stops one`() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { androidx.compose.foundation.layout.Column { Parcels(giving) } }
        settle()
        assertTrue("nothing on its way, no words about it: ${texts()}", texts().isEmpty())
        giving.parcels.value = listOf(parcel(1, ParcelState.GOING), Parcel("2", "p", "서재 PC", sent = false, total = 3u, done = 2u, had = 1u, failed = 0u, title = "", percent = 0u, state = ParcelState.DONE)); settle()
        val to = str(R.string.give_to, "탭 S10+")
        assertTrue("${texts()}", texts().containsAll(listOf(str(R.string.give_group), to, str(R.string.give_from, "서재 PC"), str(R.string.give_came, "서재 PC", 2, 0) + " " + str(R.string.give_had, 1))))
        tap(to)
        assertTrue(giving.stopped.isEmpty())
        tap(str(R.string.give_stop))
        assertEquals(listOf("1"), giving.stopped)
        tap(str(R.string.give_from, "서재 PC"))
        assertEquals("one that ended goes at once", listOf("1", "2"), giving.stopped)
    }

    /** CN9c, 01-02: the likes deleted here go on the user's other devices too, and the question says so, where there are any. */
    @Test fun `the question before the likes are deleted says that they go on the paired devices too`() {
        start()
        val pls = rig.app.playlists
        pls.liked(true)
        pls.addEntries(UnifiedPlaylists.LIKED_ID, listOf(UnifiedPlaylists.Entry(id = "s1", uri = "spotify:track:s1", title = "Song", artist = "A")))
        val mix = pls.create("Mix", "")!!
        fun asked(id: String, paired: Boolean): List<String> {
            giving.givable = paired
            m.open(Route.Shared(id))
            settle()
            val more = nodes().last { it.config.getOrNull(SemanticsActions.OnClick)?.label == str(R.string.a11y_more) }
            more.config[SemanticsActions.OnClick].action!!.invoke(); settle()
            tap(str(R.string.upl_delete))
            return texts().also { if (paired && id != mix.id) shot("7_likes"); m.menu.answer(false); settle() }
        }
        val said = str(R.string.upl_delete_ask_linked)
        val likes = asked(UnifiedPlaylists.LIKED_ID, paired = true)
        assertTrue("$likes", said in likes && str(R.string.upl_delete_ask_liked) in likes)
        assertFalse("no other device", said in asked(UnifiedPlaylists.LIKED_ID, paired = false))
        assertFalse("the likes alone", said in asked(mix.id, paired = true))
        assertTrue("nothing is deleted without a yes", pls.get(UnifiedPlaylists.LIKED_ID) != null)
    }

    @Test fun `a song's menu has it, but only for a file here and only with devices paired`() {
        start()
        m.menu.open(song); settle()
        shot("6_menu")
        assertEquals("the page's and the menu's", 2, texts().count { it == str(R.string.give_title) })
        tap(str(R.string.give_title))
        assertTrue("踊り子" in texts())
        tap("서재 PC")
        assertEquals(listOf("p" to listOf("踊り子")), giving.given.toList())
        m.menu.giving = null; settle()

        val lent = LocalSong.lent("net.link.abcdefghij.5", "빌린 곡", "가수", "", 1000, "")!!
        assertTrue("a song that is elsewhere is not this device's to send", givable(rig.app, listOf(com.oneuibook.siren.next.local.LocalLibrary.item(lent))).isEmpty())
        assertEquals(1, givable(rig.app, listOf(song)).size)
        giving.givable = false
        m.menu.open(song); settle()
        assertEquals("the page's own only: ${texts()}", 1, texts().count { it == str(R.string.give_title) })
    }
}
