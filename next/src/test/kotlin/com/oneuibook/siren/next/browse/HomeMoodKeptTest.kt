package com.oneuibook.siren.next.browse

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
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The audit's SEARCH-3: a mood picked on YouTube Music's home is still that mood's page, with all the moods, after another tab. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-mdpi")
class HomeMoodKeptTest {
    private val f = Fixtures("mood_kept")
    private val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    init { Frames.fresh(); Frames.pace() }
    private val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    @After fun back() { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    // (frames follow the test's clock: the mark at home's end that more is coming asks for one after another)
    private fun settle() = repeat(4) { Frames.run(300); Frames.work(6); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun chips() = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_YTM_CHIPS }
        .flatMap { all(it) }.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tap(text: String) = nodes().filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null &&
        all(n).any { x -> x.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } } }
        .minBy { all(it).size }.config[SemanticsActions.OnClick].action!!.invoke()

    @Test fun theMoodAndItsRowAreThereAfterAnotherTab() {
        val feed = javaClass.classLoader!!.getResourceAsStream("ytm/feed_home_signedin.json")!!.use { it.readBytes().toString(Charsets.UTF_8) }
        // (a mood's own page, as YouTube Music sends it: other shelves, and no moods the app would take from it)
        YtmKeep.use(File(f.ctx.cacheDir, "mood")); YtmKeep.clear()
        Ytm.http = Http { _, _, _, body ->
            val o = JSONObject(body ?: "{}")
            if (o.optString("browseId") != "FEmusic_home") HttpResponse(404, """{"error":{"code":404}}""")
            else { asked += o.optString("params"); HttpResponse(200, feed) }
        }
        YtmAuth.init(f.ctx.getSharedPreferences("mood-ytm", 0))
        check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
        val m = f.model
        m.pickSource(Source.YTM)
        m.select(Tab.HOME)
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        settle()
        val row = listOf(f.ctx.getString(R.string.ytm_home_all), "운동", "휴식")
        assertEquals(row, chips())
        tap("운동"); settle()
        assertEquals("P_WORKOUT", asked.last())
        m.select(Tab.LIBRARY); settle()
        asked.clear()
        m.select(Tab.HOME); settle()
        assertEquals("the row of moods", row, chips())
        // (12-26: the mood's page stands for half an hour, [YtmAgainTest]; after that it is asked for)
        assertEquals(emptyList<String>(), asked.toList())
        val clock = YtmAges.clock
        m.select(Tab.LIBRARY); settle()
        YtmAges.clock = { clock() + YtmAges.AGAIN_MS }
        try {
            m.select(Tab.HOME); settle()
            assertEquals("the row of moods", row, chips())
            assertTrue("the mood's page, not all of home: $asked", asked.isNotEmpty() && asked.all { it == "P_WORKOUT" })
            // (and there is a way back to all of it)
            tap(row[0]); settle()
            assertEquals("", asked.last()); assertEquals(row, chips())
        } finally { YtmAges.clock = clock }
    }
}
