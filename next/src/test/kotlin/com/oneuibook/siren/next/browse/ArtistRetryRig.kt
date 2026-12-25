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
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.spotify.HttpResponse
import org.json.JSONArray
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/** IVE's page over a Spotify that answers nothing of what [down] says (the audit's BROWSE1-4). One in a JVM, as [ListingRetryTest]. */
class ArtistRetryRig(name: String, down: (String) -> Boolean) {
    val f = Fixtures(name).also { it.library() }
    private val whole = HashMap(f.answers)
    private val photos = ArtistArt.net
    private val pictures = Images.fetch
    private val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    init {
        for (p in whole.keys) if (down(p)) f.answers[p] = { HttpResponse(500, "{}") }
        Images.fetch = Fixtures::fakeImage
        ArtistArt.net = ArtistArt.Net { _, _ -> ArtistArt.Got(404, null) }
        ArtistKeep.use(ArtistKeep(File(f.ctx.filesDir, "$name-keep").apply { deleteRecursively() }, File(f.ctx.cacheDir, "$name-keep").apply { deleteRecursively() }))
        val m = f.model
        m.select(Tab.HOME)
        m.open(Route.Artist(Items.of(JSONArray().put(Fixtures.artist("a1", "IVE"))).first()))
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        settle()
    }

    fun close() { ArtistArt.net = photos; Images.fetch = pictures; ArtistKeep.use(null) }

    /** Spotify answers all of it again. */
    fun up() { f.answers.putAll(whole) }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    private fun settle() = repeat(120) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }

    fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    fun said(id: Int) = texts().count { it.startsWith(f.ctx.getString(id)) }
    val failures get() = said(R.string.load_failed)
    fun retry() {
        fun clickable(n: SemanticsNode): SemanticsNode? =
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) n else n.children.firstNotNullOfOrNull { clickable(it) }
        clickable(nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RETRY })!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
}
