package com.oneuibook.siren.next.settings

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** The licences the APK has to carry are in it and can be read under Settings > 정보 (settings/Licenses.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LicensesTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun whole(file: String) = Licenses.pieces(app, file).joinToString("\n")

    @Test fun theAppCarriesTheLicencesOfWhatIsInIt() {
        val files = Licenses.files(app)
        assertEquals(listOf("Siren-MIT.txt", "NOTICES.txt", "GPL-3.0.txt", "Apache-2.0.txt", "MPL-2.0.txt"), files.take(5))
        assertTrue("ONNX Runtime's own notices: $files", files.any { it.startsWith("onnxruntime") })
        // (Siren's own, with Prism's line kept)
        whole("Siren-MIT.txt").let { assertTrue(it, "MIT License" in it && Regex("Copyright").findAll(it).count() >= 2) }
        assertTrue("END OF TERMS AND CONDITIONS" in whole("GPL-3.0.txt"))
        val list = whole("NOTICES.txt")
        // (libraries from Gradle, crates from the core, source taken in by hand)
        for (s in listOf("innertubex", "androidx.compose.ui", "com.hierynomus:smbj", "net.java.dev.jna", "play-services-wearable", "symphonia", "rustls", "Accompanist Lyrics UI", "QuickJS"))
            assertTrue(s, s in list)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    private fun texts(page: String): List<String> {
        val m = Fixtures("licenses").model
        val actions = object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { SettingsPage(m, actions, page, PaddingValues()) }
        repeat(20) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        return all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            .also { act.finish(); ShadowLooper.idleMainLooper() }
    }

    @Test fun thePagesShowThem() {
        assertTrue(app.getString(R.string.licenses) in texts("about"))
        val list = texts("licenses")
        for (f in Licenses.files(app)) assertTrue("$f in $list", Licenses.title(app, f) in list)
        val gpl = texts(Licenses.PAGE + "GPL-3.0.txt")
        assertTrue("$gpl", "GNU General Public License 3.0" in gpl)
        assertTrue("its first lines", gpl.any { "GNU GENERAL PUBLIC LICENSE" in it })
        assertTrue("only what is in sight is laid out", gpl.size < Licenses.pieces(app, "GPL-3.0.txt").size)
    }
}
