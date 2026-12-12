package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * b83 item 9: a shared playlist's "커버 변경" sheet: a photo from the system picker, one of its songs' pictures (each once),
 * and "기본 커버로 되돌리기" only while one is chosen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SharedCoverSheetTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode): List<String> = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun sp(id: String, art: String) = UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, id, "spotify:track:$id", "T$id", "A", art = art)

    @Test fun photoSongCoversAndBackToTheAutoCover() {
        val f = Fixtures("upl_cover_sheet")
        val fetch = Images.fetch
        Images.fetch = { Fixtures.fakeImage(it) }
        try { run(f) } finally { Images.fetch = fetch }
    }

    private fun run(f: Fixtures) {
        val pls = UnifiedPlaylists(File(f.ctx.filesDir, "upl_cover_sheet").also { it.deleteRecursively(); it.mkdirs() }, { "Liked" })
        f.model.playlists = pls
        val id = pls.create("Mix", "")!!.id
        pls.addEntries(id, listOf(sp("1", "https://i.scdn.co/image/a"), sp("2", "https://i.scdn.co/image/b"), sp("3", "https://i.scdn.co/image/a")))
        var photos = 0
        var closed = 0
        var shown by mutableIntStateOf(0)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val p = pls.get(id)!!
            androidx.compose.runtime.key(shown) { CoverSheet(f.model, p, { photos++ }) { closed++ } }
        }
        fun nodes(): List<SemanticsNode> {
            repeat(20) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            return all(r.semanticsOwner.unmergedRootSemanticsNode)
        }
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun tap(n: SemanticsNode) { n.config[SemanticsActions.OnClick].action!!.invoke(); nodes() }
        fun tapText(t: String) = tap(nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) }.minByOrNull { all(it).size }!!)
        fun tiles() = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == SharedPages.TAG_COVER_SONG }
        fun str(r: Int) = f.ctx.getString(r)

        assertTrue("the photo row: ${texts()}", str(R.string.upl_cover_photo) in texts())
        assertEquals("each song picture once", 2, tiles().size)
        assertFalse("nothing chosen yet: no way back", str(R.string.upl_cover_auto) in texts())

        tapText(str(R.string.upl_cover_photo))
        assertEquals("the system picker is asked for", 1, photos)

        tap(tiles()[1])
        assertEquals("https://i.scdn.co/image/b", pls.get(id)!!.coverArt())
        assertEquals(R.string.upl_cover_done, f.model.menu.notice)

        shown++
        assertTrue("chosen: the way back is there", str(R.string.upl_cover_auto) in texts())
        tapText(str(R.string.upl_cover_auto))
        assertEquals("", pls.get(id)!!.cover)
        assertEquals("the first song's picture again", "https://i.scdn.co/image/a", pls.get(id)!!.coverArt())
    }
}
