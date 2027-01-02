package com.oneuibook.siren.next.settings

import android.content.ClipboardManager
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.output.BudsTrial
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings > 디버그 > 버즈 진단: what it says while it is pressed through, and what the copy holds. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-xxhdpi")
class BudsTrialPageTest {
    private lateinit var act: ComponentActivity
    private val real = BudsTrial.give
    private fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun settle(frames: Int = 20) = repeat(frames) { Frames.run(48); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode)
    private fun assertSaid(s: String) = nodes().flatMap(::words).let { assertTrue("$s in $it", s in it) }
    private fun tap(s: String) { nodes().first { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && s in words(n) }.config[SemanticsActions.OnClick].action!!.invoke(); settle() }

    @Before fun pace() { Frames.pace(); Frames.fresh(); BudsTrial.reset() }
    @After fun end() { BudsTrial.give = real; BudsTrial.reset() }

    @Test fun pressedThroughAndCopied() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        app.noSession = true
        BudsTrial.give = { _, s -> if (s == BudsTrial.Sign.UNLOCK) null else BudsTrial.Giving {} }
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { SettingsPage(Fixtures("budstrial").model, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, "buds_trial", PaddingValues()) }
        settle()
        tap("누르기 (1/5)")
        assertSaid("이 기기에서는 건너뛰었어요")
        tap("누르기 (2/5)")
        assertSaid("진단 중 (2/5)")
        for (i in 3..5) { settle(220); tap("누르기 ($i/5)") }
        settle(220)
        assertSaid("끝났어요. 아래의 결과 복사를 눌러 보내 주세요")
        assertSaid("버즈가 그대로 있었어요")
        System.getenv("BUDS_SHOT")?.let { to ->
            val v = act.window.decorView
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
            java.io.File(to).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        }
        tap("결과 복사")
        val copied = app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertTrue(copied, "\n1 unlock: not given, no Spotify page\n2 muted clip: stayed\n" in copied && "buds: -" in copied)
    }
}
