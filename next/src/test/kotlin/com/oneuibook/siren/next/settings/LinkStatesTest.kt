package com.oneuibook.siren.next.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.NetworkInfo
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.core.ffi.NotSynced
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.SyncTrouble
import com.oneuibook.siren.next.core.ffi.Syncing
import com.oneuibook.siren.next.core.ffi.Typed
import com.oneuibook.siren.next.link.Reach
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import org.robolectric.shadows.ShadowNetworkInfo
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 설정 > 내 Siren 기기 in each state (user's spec 01-02 §9.2 and §12.3): how every device stands to this one, and how far what they keep
 * the same is. Before, a device that was away was not there at all, and a sync that stopped looked like one that was done. Each is drawn
 * too, to next/build/outputs/ui-screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h1500dp-xxhdpi")
class LinkStatesTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val link get() = app.link
    private lateinit var act: ComponentActivity
    private val tab = Peer("tabtabtab1", "탭 S10+", "TABLET", title = "밤편지", artist = "아이유", playing = true)
    private val pc = Peer("pcpcpcpcp1", "ROG Ally", "PC")
    private val fold = Peer("foldfold01", "와이드 폴드", "FOLD")

    @Before fun paired() { Frames.firstPicture(); Frames.fresh(); link.newGroup(); link.known.hear(listOf(tab, pc, fold), link.myId) }
    @After fun off() { link.setOn(false); link.known.forget(); app.getSharedPreferences("siren", Context.MODE_PRIVATE).edit().remove("link_synced").commit() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun texts() = nodes().flatMap(::words)
    private fun settle(times: Int = 8) = repeat(times) { Snapshot.sendApplyNotifications(); Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }

    /** The page as it is with these, drawn as [name]. */
    private fun page(name: String, peers: List<Peer>, reach: Reach, sync: Syncing, typed: Typed = Typed.Idle): List<String> {
        link.peerFlow.value = peers; link.reachFlow.value = reach; link.typedFlow.value = typed; app.share.flow.value = sync
        if (!::act.isInitialized) {
            act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            act.setContent { Column(Modifier.fillMaxSize().background(LocalLook.current.bg).verticalScroll(rememberScrollState())) { LinkSettings(app.browse) } }
        }
        settle()
        // (the real link of this app speaks up too: what the test shows is what stays)
        link.peerFlow.value = peers; link.reachFlow.value = reach; link.typedFlow.value = typed; app.share.flow.value = sync
        settle()
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "link_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return texts()
    }
    private fun str(id: Int, vararg of: Any) = app.getString(id, *of)
    private fun says(t: List<String>, vararg want: String) = want.forEach { assertTrue("\"$it\" in $t", it in t) }
    private val none = Syncing(0u, 0u, 0L, "", null, 0u)
    private fun stopped(why: NotSynced) = none.copy(trouble = SyncTrouble("탭 S10+", why, 3u))

    @Test fun eachDeviceSaysHowItStands() {
        val looking = Reach(running = true)
        says(page("looking", emptyList(), looking, none), "탭 S10+", "ROG Ally", "와이드 폴드", str(R.string.link_at_looking))
        val t = page("mixed", listOf(tab), Reach(running = true, coming = setOf(fold.id), otherTime = setOf(pc.id), looked = true), none)
        says(t, str(R.string.link_at_here, "밤편지 · 아이유"), str(R.string.link_at_again), str(R.string.link_at_clock))
        assertFalse("nobody is missing without a reason", str(R.string.link_not_found_note) in t)
        says(page("not_found", listOf(tab.copy(title = "", artist = "", playing = false)), Reach(running = true, looked = true), none),
            str(R.string.link_at_here, str(R.string.link_idle)), str(R.string.link_at_not_found), str(R.string.link_not_found_note))
        says(page("no_wifi", emptyList(), Reach(running = true, wifi = false), none), str(R.string.link_at_no_wifi))
        says(page("off", emptyList(), Reach(running = false), none), str(R.string.link_at_off))
        // in a group with nobody met yet
        link.known.forget()
        says(page("alone_looking", emptyList(), looking, none), str(R.string.link_searching))
        says(page("alone", emptyList(), looking.copy(looked = true), none), str(R.string.link_none_found))
    }

    @Test fun theSyncSaysWhereItIsAndGoesOnWhenAsked() {
        val with = Reach(running = true, looked = true)
        val t = page("sync_none", listOf(tab, pc, fold), with, none)
        assertFalse("nothing was the same yet, and nothing is wrong", str(R.string.link_sync_group) in t)
        says(page("sync_going", listOf(tab, pc, fold), with, none.copy(done = 4u, of = 12u)), str(R.string.link_sync_going), str(R.string.link_sync_count, 4, 12))
        val now = System.currentTimeMillis()
        val done = page("sync_done", listOf(tab, pc, fold), with, none.copy(at = now, with = "탭 S10+", joined = 2u))
        says(done, str(R.string.link_sync_done), str(R.string.link_sync_joined, 2))
        assertTrue("$done", done.any { it.startsWith("탭 S10+ · ") })
        for ((why, line) in listOf(NotSynced.CUT to R.string.link_sync_cut, NotSynced.NO_ROOM to R.string.link_sync_full, NotSynced.UNREADABLE to R.string.link_sync_unreadable))
            says(page("sync_${why.name.lowercase()}", listOf(tab, pc, fold), with, stopped(why)), str(R.string.link_sync_failed), str(line, "탭 S10+", 3), str(R.string.link_sync_again))
        // nobody is there to ask: no button that does nothing
        val away = page("sync_away", emptyList(), with, stopped(NotSynced.CUT))
        says(away, str(R.string.link_sync_failed), str(R.string.link_sync_later))
        assertFalse("$away", str(R.string.link_sync_again) in away)
    }

    private fun tap(words: String) {
        val n = nodes().first { words in words(it) }
        assertTrue(generateSequence(n) { it.parent }.firstNotNullOf { it.config.getOrNull(SemanticsActions.OnClick)?.action }())
        settle()
    }

    /** 주소로 연결 (user's spec 01-02 §9.1): where others can dial this device, and what becomes of an address typed here. */
    @Test fun anAddressIsShownAndOneIsTyped() {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val wifi = ShadowNetwork.newInstance(7)
        val props = LinkProperties().apply { setLinkAddresses(listOf("fe80::1/64", "192.168.0.12/24").map { ReflectionHelpers.callConstructor(LinkAddress::class.java, ReflectionHelpers.ClassParameter.from(String::class.java, it)) }) }
        shadowOf(cm).apply {
            addNetwork(wifi, ShadowNetworkInfo.newInstance(NetworkInfo.DetailedState.CONNECTED, ConnectivityManager.TYPE_WIFI, 0, true, NetworkInfo.State.CONNECTED))
            setNetworkCapabilities(wifi, ShadowNetworkCapabilities.newInstance().also { shadowOf(it).addTransportType(NetworkCapabilities.TRANSPORT_WIFI) })
            setLinkProperties(wifi, props)
        }
        val off = page("address_off", emptyList(), Reach(running = false), none)
        assertFalse("nobody can dial it", str(R.string.link_address) in off)
        val gone = Reach(running = true, looked = true, port = 41_234)
        says(page("address", emptyList(), gone, none), str(R.string.link_address), "192.168.0.12:41234", str(R.string.link_by_address), str(R.string.link_not_found_note))

        tap(str(R.string.link_by_address))
        says(page("address_typing", emptyList(), gone, none), str(R.string.link_by_address_note), str(R.string.link_address_hint))
        tap(str(R.string.link_connect))
        assertTrue("no address: nothing is tried", link.typed.value == Typed.Idle && ShadowToast.getTextOfLatestToast() == str(R.string.link_address_bad))
        nodes().firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText)?.action }(AnnotatedString("192.168.0.30:5000 이에요"))
        settle()
        tap(str(R.string.link_connect))
        assertTrue("its signs alone, and it is tried", link.typed.value != Typed.Idle)
        says(page("address_trying", emptyList(), gone, none, Typed.Trying), str(R.string.link_address_trying), str(R.string.link_by_address))
        val failed = page("address_failed", emptyList(), gone, none, Typed.Failed)
        says(failed, str(R.string.link_address_failed))
        assertFalse("the note that names this way is no help now", str(R.string.link_not_found_note) in failed)
        says(page("address_reached", listOf(pc), gone, none, Typed.Reached("ROG Ally")), str(R.string.link_address_reached, "ROG Ally"))
    }

    @Test fun theLastTimeItWasTheSameIsKept() {
        val share = app.share
        fun told(s: Syncing) = with(share) { s.withLast() }
        assertTrue(told(none).at == 0L)
        told(none.copy(at = 1_234L, with = "탭 S10+ 둘째"))
        val again = told(none)
        assertTrue("$again", again.at == 1_234L && again.with == "탭 S10+ 둘째")
    }
}
