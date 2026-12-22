package com.oneuibook.siren.next.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.net.NetServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Settings > General > 네트워크 폴더 (docs/NETWORK_SOURCES_PLAN.md 10, NS2): the row that opens it, the servers' list
 * with its add row, a server's page with its fields and the address check; pictures in build/outputs/ui-screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class NetSettingsPageTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    private val actions = object : com.oneuibook.siren.next.browse.BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private class Rig(val act: ComponentActivity, val m: com.oneuibook.siren.next.browse.BrowseModel, val root: () -> RootForTest)

    private fun rig(page: () -> String): Rig {
        val f = com.oneuibook.siren.next.browse.Fixtures("net_settings")
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.background(Color(0xFFF2F2F7))) {
                SettingsPage(f.model, actions, page(), androidx.compose.foundation.layout.PaddingValues(), root = false)
            }
        }
        return Rig(act, f.model) { root(act.window.decorView)!! }
    }

    @org.junit.Before fun frames() { com.oneuibook.siren.next.ui.Frames.pace(); com.oneuibook.siren.next.ui.Frames.fresh() }

    private fun Rig.settle() = repeat(20) { Thread.sleep(15); com.oneuibook.siren.next.ui.Frames.run(48); root().measureAndLayoutForTest() }
    private fun Rig.nodes() = all(root().semanticsOwner.unmergedRootSemanticsNode)
    private fun Rig.texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } +
        listOfNotNull(it.config.getOrNull(SemanticsProperties.EditableText)?.text) }
    private fun Rig.tap(text: String) {
        fun has(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || n.children.any { has(it) }
        nodes().last { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it) }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun Rig.shot(name: String) {
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "net_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val app = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun generalHasTheRowThatOpensIt() {
        val r = rig { "general" }
        r.settle()
        val title = r.act.getString(R.string.net_title)
        assertTrue(r.texts().toString(), title in r.texts())
        r.tap(title)
        assertEquals(listOf<Route>(Route.Settings("net")), r.m.stack())
    }

    @Test fun theListShowsTheServersAndTheAddRow() {
        app.net.sources.list().forEach { app.net.sources.remove(it.id) }
        app.net.sources.save(NetServer("0a1b2c3d", NetServer.SMB, "거실 PC", "desktop", 445, "Music", listOf("")), "pw")
        val r = rig { "net" }
        r.settle()
        val t = r.texts()
        assertTrue(t.toString(), "거실 PC" in t)
        r.shot("list")
        r.tap(r.act.getString(R.string.net_add))
        assertEquals(listOf<Route>(Route.Settings(EDIT + NEW)), r.m.stack())
        app.net.sources.remove("0a1b2c3d")
    }

    @Test fun aNewServersPageAsksForTheAddressAndSaysWhenItIsWrong() {
        val r = rig { EDIT + NEW }
        r.settle()
        val hint = r.act.getString(R.string.net_address_hint)
        assertTrue(r.texts().toString(), hint in r.texts())
        r.shot("new")
        // (typed without a share: said at once)
        val field = r.nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }
        field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("PC"))
        r.settle()
        assertTrue(r.texts().toString(), r.act.getString(R.string.net_bad_address) in r.texts())
        field.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("\\\\PC\\Music\\Albums"))
        r.settle()
        assertTrue(r.act.getString(R.string.net_bad_address) !in r.texts())
        // (the folder in the address is the one music folder until others are picked)
        assertTrue(r.texts().toString(), "Albums" in r.texts())
        r.shot("new_typed")
    }

    @Test fun aKeptServersPageShowsItsPlaceAndNotItsPassword() {
        app.net.sources.save(NetServer("0a1b2c3e", NetServer.SMB, "NAS", "nas.local", 445, "music", listOf("Albums", "Live")), "secret-pw")
        var page by mutableStateOf(EDIT + "0a1b2c3e")
        val r = rig { page }
        r.settle()
        val t = r.texts()
        assertTrue(t.toString(), "\\\\nas.local\\music" in t)
        assertTrue(t.toString(), "Albums" in t && "Live" in t)
        assertTrue(r.act.getString(R.string.net_password_kept) in t)
        assertTrue(t.none { it.contains("secret-pw") })
        assertTrue(r.act.getString(R.string.net_remove) in t)
        r.shot("kept")
        app.net.sources.remove("0a1b2c3e")
    }

    /** The pages in Korean, as the user sees them (the pictures shown before the first test build). */
    @Config(qualifiers = "ko-w411dp-h891dp-xxhdpi")
    @Test fun koreanPictures() {
        app.net.sources.list().forEach { app.net.sources.remove(it.id) }
        app.net.sources.save(NetServer("0a1b2c3f", NetServer.SMB, "거실 PC", "desktop", 445, "Music", listOf("앨범", "라이브")), "pw")
        val l = rig { "net" }
        l.settle()
        assertTrue(l.texts().toString(), "네트워크 폴더" in l.texts())
        l.shot("ko_list")
        val k = rig { EDIT + "0a1b2c3f" }
        k.settle()
        k.shot("ko_kept")
        val n = rig { EDIT + NEW }
        n.settle()
        n.shot("ko_new")
        app.net.sources.remove("0a1b2c3f")
    }

    /** NS3: how much the play cache may take, 1 GB until it is changed (user card 12-22); nothing of it without a server. */
    @Test fun thePlayCachesSizeIsSetHere() {
        app.net.sources.list().forEach { app.net.sources.remove(it.id) }
        val none = rig { "net" }
        none.settle()
        assertTrue(none.act.getString(R.string.net_cache) !in none.texts())
        app.net.sources.save(NetServer("0a1b2c40", NetServer.SMB, "NAS", "nas", 445, "Music", listOf("")), "pw")
        val r = rig { "net" }
        r.settle()
        assertTrue(r.texts().toString(), r.act.getString(R.string.net_cache) in r.texts() && "1 GB" in r.texts())
        app.net.sources.remove("0a1b2c40")
    }

    /** NS3: a server's song is drawn faint while its server is away, and full again when it is back. */
    @Test fun aSongOfAServerThatIsAwayIsFaint() {
        var away: Boolean? = null
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { away = com.oneuibook.siren.next.browse.isAway("local:net.0a1b2c41.0011223344556677") }
        fun settle() = repeat(10) { Thread.sleep(15); com.oneuibook.siren.next.ui.Frames.run(48) }
        settle(); assertEquals(false, away)
        app.net.reach.lost("0a1b2c41"); settle(); assertEquals(true, away)
        app.net.reach.forget("0a1b2c41"); settle(); assertEquals(false, away)
    }

    /** Android 17 keeps the home network behind a permission: asked for with the first check, and offered on the list while it is off. */
    @Config(sdk = [35])
    @Test fun android17sPermissionIsAskedForWithTheFirstCheck() {
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.VERSION::class.java, "SDK_INT", 37)
        try {
            assertTrue(!app.net.permitted())
            val r = rig { EDIT + NEW }
            r.settle()
            r.nodes().first { it.config.getOrNull(SemanticsActions.SetText) != null }.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString("\\\\PC\\Music"))
            r.settle()
            r.tap(r.act.getString(R.string.net_check))
            assertEquals(listOf(com.oneuibook.siren.next.net.NetMusic.PERMISSION),
                org.robolectric.Shadows.shadowOf(r.act).lastRequestedPermission?.requestedPermissions?.toList())
            app.net.sources.save(NetServer("0a1b2c42", NetServer.SMB, "NAS", "nas", 445, "Music", listOf("")), "pw")
            val l = rig { "net" }
            l.settle()
            assertTrue(l.texts().toString(), l.act.getString(R.string.link_permission) in l.texts())
        } finally {
            app.net.sources.remove("0a1b2c42")
            org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build.VERSION::class.java, "SDK_INT", 35)
        }
    }
}
