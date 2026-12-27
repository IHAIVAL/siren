package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSession
import org.junit.After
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
 * The whole app where YouTube Music sends no music (docs/YTM_NO_MUSIC_PLAN.md §7), on the 폴드 울트라's inner screen and its
 * cover screen. The answers are made up. Pictures in build/outputs/ui-screens/ytm_nothing_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YtmNothingShotTest {
    @After fun back() { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmPages.clear() }

    private fun shot(name: String, known: Boolean, title: String, open: (BrowseModel) -> Unit = {}) {
        Frames.fresh(); Frames.pace()
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        YtmAges.clear()
        Images.fetch = Fixtures::fakeImage
        Ytm.http = YtmSession({ _, _, _, _ -> HttpResponse(200, """{"responseContext":{"p":[{"key":"logged_in","value":"${if (known) 1 else 0}"}]},"contents":{"sectionListRenderer":{"contents":[{"messageRenderer":{}}]}}}""") },
            renew = { null }, over = {})
        YtmAuth.init(app.getSharedPreferences("nothing-shot", 0))
        check(YtmAuth.save("SAPISID=test/ONLY"))
        app.browse.pickSource(Source.YTM); app.browse.select(Tab.HOME); open(app.browse)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { AppShell(app) }
        repeat(6) { Frames.run(400); Frames.work(6) }
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "ytm_nothing_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val said = texts(v)
        assertTrue("$said", title in said)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun texts(v: View) = all(root(v)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-400dpi")
    @Test fun homeOnTheInnerScreen() = shot("home_inner", true, "YouTube Music이 이 계정에 음악을 보내 주지 않아요")

    @Config(sdk = [35], qualifiers = "ko-w369dp-h905dp-night-400dpi")
    @Test fun aListOnTheCoverScreen() = shot("list_cover", true, "이 목록은 지금 계정으로 열 수 없어요") {
        it.open(Route.Detail(Ytm.item(YtmItem(YtmKind.PLAYLIST, "RDTMAK5uy_mix", "다시보기 믹스", thumb = "https://i.scdn.co/image/al_t1"))))
    }

    @Config(sdk = [35], qualifiers = "ko-w369dp-h905dp-night-400dpi")
    @Test fun aLostSignInOnTheCoverScreen() = shot("lost_cover", false, "YouTube Music 로그인이 풀렸어요")
}
