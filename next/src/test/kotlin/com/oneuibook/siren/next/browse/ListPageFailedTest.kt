package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.keep.ColourKeep
import com.oneuibook.siren.next.spotify.HttpResponse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Seen 12-27 in the pictures of the tablet's 1:1: on an album page whose songs did not come, "다시 시도" stood on top of the
 * line that says so, and on a playlist Spotify does not hand out its sign-in stood on what it says. The words, then the button
 * under them, on every width the page has. Room at the button's ends too: its letters touched them.
 */
abstract class ListPageFailedShot : AlbumPageShot() {
    protected fun failed(form: String) {
        val problems = ArrayList<String>()
        val f = Fixtures("failed_$form")
        f.library()
        for (path in listOf("/albums/al_f", "/playlists/pf", "/playlists/pf/items?limit=50", "/playlists/pf/tracks?limit=50")) f.answers[path] = { HttpResponse(500, "{}") }
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        ColourKeep.use(ColourKeep(File(f.ctx.filesDir, "failed_$form.json").apply { delete() }))
        val m = f.model
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        // (where it is laid out, not what of it the window shows: on a phone the button lies at the bar)
        fun SemanticsNode.place() = Rect(positionInRoot, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))
        m.select(Tab.HOME)
        fun has(n: SemanticsNode, t: String): Boolean = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.children.any { has(it, t) }
        // (the third is refused, 404: Spotify's own, which only its web player reads)
        for ((item, words, button) in listOf(
            Triple(BrowseItem("album", "al_f", "spotify:album:al_f", "Album that failed", "IVE", "https://i.scdn.co/image/al_f"), R.string.load_failed, R.string.retry),
            Triple(BrowseItem("playlist", "pf", "spotify:playlist:pf", "List that failed", "Dana", "https://i.scdn.co/image/pf"), R.string.load_failed, R.string.retry),
            Triple(BrowseItem("playlist", "own", "spotify:playlist:own", "Spotify's own", "Spotify", "https://i.scdn.co/image/own"), R.string.playlist_not_readable, R.string.open_signin))) {
            val kind = "${item.type}_${item.id}"
            m.open(Route.Detail(item)); settle(160)
            // (the page's foot into sight: the cover fills a phone's first screen)
            nodes().filter { it.config.getOrNull(SemanticsActions.ScrollBy) != null && it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
                .maxByOrNull { it.size.height }?.config?.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 4000f)
            settle(20)
            val v = act.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "failed_${form}_$kind.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val says = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == f.ctx.getString(words) } == true }?.place()
            val does = nodes().firstOrNull { it.config.getOrNull(SemanticsActions.OnClick) != null && has(it, f.ctx.getString(button)) }?.place()
            if (says == null || does == null) problems += "$kind: words=$says button=$does"
            else if (does.top < says.bottom) problems += "$kind: the button $does on the words $says"
            val label = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == f.ctx.getString(button) } == true }?.place()
            val room = 20 * act.resources.displayMetrics.density
            if (does != null && (label == null || does.right - label.right < room || label.left - does.left < room)) problems += "$kind: the letters $label at the ends of the button $does"
            m.back(); settle(40)
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}

/** A phone, and the page beside the player at 1:2 on a tablet (465 wide). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xhdpi")
class ListPageFailedTest : ListPageFailedShot() {
    @Test fun phone() = failed("phone")
    @Config(sdk = [35], qualifiers = "w465dp-h876dp-night-xhdpi")
    @Test fun tabletBesideTwoThirds() = failed("tablet_465")
}

/** 폴드 울트라 and 와이드 폴드 open, the tablet's page at 1:1 (698 wide) and over the whole window. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w707dp-h823dp-night-xhdpi")
class ListPageFailedWideTest : ListPageFailedShot() {
    @Test fun foldUltra() = failed("fold_ultra")
    @Config(sdk = [35], qualifiers = "w933dp-h704dp-night-xhdpi")
    @Test fun wideFold() = failed("wide_fold")
    @Config(sdk = [35], qualifiers = "w698dp-h876dp-night-xhdpi")
    @Test fun tabletHalf() = failed("tablet_698")
    @Config(sdk = [35], qualifiers = "w1400dp-h876dp-night-xhdpi")
    @Test fun tablet() = failed("tablet")
}
