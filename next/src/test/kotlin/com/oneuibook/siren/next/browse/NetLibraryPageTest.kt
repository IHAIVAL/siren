package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executor

/** The music servers' songs in 내 기기 음악 (docs/NETWORK_SOURCES_PLAN.md 10): the filter, the marks, "기기에 저장", no permission needed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-xxhdpi")
class NetLibraryPageTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private val now = Executor { it.run() }
    private val id = "0a1b2c50"
    private var allowed = true
    private val f = Fixtures("net_library")
    private val lib = PhoneLibrary(app, now, f.prefs, permitted = { allowed }, rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
        addRow(arrayOf<Any?>(1L, "봄날의 노래", "가온", "기기 앨범", 10L, 200_000L, 300L, 1, "가온"))
        addRow(arrayOf<Any?>(2L, "둘 다 있는 곡", "가온", "기기 앨범", 10L, 180_000L, 300L, 2, "가온"))
    } })

    @Before fun set() {
        com.oneuibook.siren.next.ui.Frames.pace(); com.oneuibook.siren.next.ui.Frames.fresh()
        app.net.sources.list().forEach { app.net.sources.remove(it.id) }
        f.model.local = lib
        lib.load()
    }
    @After fun away() { app.net.remove(id) }

    private fun serve() {
        val s = NetServer(id, NetServer.DAV, "거실 NAS", "nas.invalid", 443, "music", listOf(""))
        app.net.sources.save(s, "pw")
        fun file(n: Int, title: String, ms: Long) =
            """{"k":"${"%016x".format(n)}","p":"앨범/$n.flac","s":1000,"m":5,"a":1,"tg":true,"t":"$title","ar":"가온","al":"서버 앨범","aa":"가온","tr":$n,"dc":1,"d":$ms}"""
        val kept = File(app.filesDir, "net/$id/index.json").apply { parentFile!!.mkdirs() }
        kept.writeText("""{"v":1,"scanned":5,"covers":{},"files":[${file(1, "둘 다 있는 곡", 181_000)},${file(2, "서버에만 있는 곡", 210_000)},${file(3, "夜明けの歌", 230_000)}]}""")
        NetMusic(app, app.getSharedPreferences("siren", 0), lib, scanIo = { it.run() }, reachIo = {}, clock = { 5 }).start()
        kept.delete()
        // (the pages ask the app whether there is a server; its status says so)
        app.net.start(); Thread.sleep(300)
    }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private class Rig(val act: ComponentActivity, val root: () -> RootForTest)
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun rig(page: @androidx.compose.runtime.Composable () -> Unit): Rig {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.background(Color(0xFFF2F2F7))) { page() } }
        return Rig(act) { root(act.window.decorView)!! }.also { it.settle() }
    }
    private fun Rig.settle() = repeat(20) { Thread.sleep(15); com.oneuibook.siren.next.ui.Frames.run(48); root().measureAndLayoutForTest() }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun Rig.nodes() = all(root().semanticsOwner.unmergedRootSemanticsNode)
    private fun Rig.texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun Rig.tags(tag: String) = nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun Rig.tap(text: String) {
        fun has(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.children.any { has(it) }
        nodes().last { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it) }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun Rig.shot(name: String) {
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "netlib_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun songs() = rig { LocalPages.Listing(f.model, actions, Route.Listing("노래", LocalPages.SONGS), PaddingValues(), root = false) }

    @Test fun theFilterShowsOneSideOnly() {
        serve()
        val r = songs()
        r.shot("songs")
        assertEquals(r.texts().toString(), 1, r.texts().count { it == "둘 다 있는 곡" })
        assertEquals("the server's two are marked", 2, r.tags(TAG_NET))
        r.tap(app.getString(R.string.net_show_net))
        assertTrue(r.texts().toString(), "봄날의 노래" !in r.texts() && "둘 다 있는 곡" in r.texts() && "夜明けの歌" in r.texts())
        assertEquals(3, r.tags(TAG_NET))
        assertEquals("kept for the next start", LocalLibrary.SHOW_NET, BrowseModel(f.spotify, f.prefs, { true }, now).localShow)
        val al = rig { LocalPages.Listing(f.model, actions, Route.Listing("앨범", LocalPages.ALBUMS), PaddingValues(), root = false) }
        assertTrue(al.texts().toString(), "서버 앨범" in al.texts() && "기기 앨범" !in al.texts())
        al.tap(app.getString(R.string.net_show_phone))
        assertTrue(al.texts().toString(), "서버 앨범" !in al.texts() && "기기 앨범" in al.texts())
        assertEquals(LocalLibrary.SHOW_PHONE, f.model.localShow)
    }

    @Test fun withoutAServerThereIsNoFilter() {
        f.model.localShow = LocalLibrary.SHOW_NET
        val r = songs()
        assertTrue(r.texts().toString(), "봄날의 노래" in r.texts() && app.getString(R.string.net_show_net) !in r.texts())
    }

    /** The phone's own files not allowed: the server's songs show, and the library still offers to allow them. */
    @Test fun theServersSongsNeedNoPermission() {
        allowed = false
        lib.load()
        val none = songs()
        assertTrue(none.texts().toString(), app.getString(R.string.local_permission) in none.texts())
        serve()
        val r = songs()
        assertTrue(r.texts().toString(), "서버에만 있는 곡" in r.texts() && app.getString(R.string.local_permission) !in r.texts())
        val l = rig { LocalPages.Root(f.model, actions, Tab.LIBRARY, PaddingValues()) }
        l.shot("library_noperm")
        assertTrue(l.texts().toString(), app.getString(R.string.local_permission) in l.texts())
        val album = lib.songs.first { it.net != null }.albumKey
        assertEquals(album, f.model.localPlace(SeenPlace(album, "서버 앨범", null))?.uri)
    }

    @Test fun anAlbumIsKeptFromItsPage() {
        serve()
        val key = lib.songs.first { it.net != null }.albumKey
        val r = rig { LocalListPage(f.model, actions, LocalLibrary.groupItem(key, lib.tracksFor(key), true), PaddingValues()) }
        r.shot("album")
        assertTrue(r.texts().toString(), "둘 다 있는 곡" in r.texts() && app.getString(R.string.net_keep) in r.texts())
        assertFalse(app.net.keep.wanted("$id.%016x".format(1)))
        val p = rig { LocalListPage(f.model, actions, LocalLibrary.groupItem("lalbum:10", lib.tracksFor("lalbum:10"), true), PaddingValues()) }
        assertTrue("the phone's own album has nothing to keep", app.getString(R.string.net_keep) !in p.texts())
    }

    @Test fun anEmptyPhoneOffersANetworkFolder() {
        val empty = PhoneLibrary(app, now, f.prefs, permitted = { true }, rows = { MatrixCursor(PhoneLibrary.COLUMNS) })
        f.model.local = empty; empty.load()
        val r = songs()
        r.tap(app.getString(R.string.net_add_folder))
        assertEquals(Route.Settings("net"), f.model.stack().last())
    }
}
