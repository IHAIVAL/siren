package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.robolectric.Robolectric
import java.io.File

/**
 * A playlist's page whose songs are edited on the phone ([SongEdit]), worked as by a finger: its songs are "곡 n" ([order]). The
 * tests of each kind of playlist are its children. Pictures: the environment variable [shots].
 */
abstract class SongEditRig(private val shots: String, private val shotName: String) {
    protected lateinit var f: Fixtures
    protected var act: ComponentActivity? = null
    protected val played = ArrayList<Int>()
    protected val m get() = f.model

    @Before fun start() { Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null }
    @After fun end() { act?.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act?.finish() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += fallbackIndex }
        override fun playShared(id: String, index: Int, shuffle: Boolean) { played += index }
        override fun playUris(uris: List<String>, index: Int) { played += index }
        override fun openPlayer() {}
        override fun login() {}
    }

    /** The songs as the playlist has them, by their numbers. */
    protected abstract fun order(): List<Int>

    /** The page on top of [m]. */
    protected fun show() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act!!.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) }
        settle()
        until("the songs") { title(1) != null }
    }

    protected fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    protected fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    protected fun nodes() = all(root(act!!.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode)
    protected fun textsOf(l: List<SemanticsNode>) = l.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    protected fun texts() = textsOf(nodes())
    protected fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    protected fun one(tag: String) = tagged(tag).singleOrNull() ?: error("$tag: ${tagged(tag).size}; ${texts()}")
    protected fun title(n: Int) = nodes().firstOrNull { l -> l.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "곡 $n" } }
    /** The row of the song [n]. */
    protected fun row(n: Int) = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && "곡 $n" in textsOf(all(it)) }.minByOrNull { all(it).size } ?: error("no row $n in ${texts()}")
    protected fun grip(n: Int) = all(row(n)).first { it.config.getOrNull(SemanticsProperties.TestTag) == SongEdit.TAG_GRIP }
    protected fun picked() = m.songEdit!!.t.pickedPlaces().map { order()[it] }

    protected fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    protected fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2); Frames.run(32) }
        throw AssertionError("never: $what\n${texts()}")
    }
    protected fun tap(n: SemanticsNode) { n.config[SemanticsActions.OnClick].action!!.invoke(); settle() }
    protected fun hold(n: SemanticsNode) { n.config[SemanticsActions.OnLongClick].action!!.invoke(); settle() }
    /** What the ⋮ is called. */
    protected val more: String get() = org.robolectric.RuntimeEnvironment.getApplication().getString(com.oneuibook.siren.next.R.string.a11y_more)
    /** What can be tapped with the words [t] on it, or called so. */
    protected fun said(t: String): SemanticsNode {
        val l = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
        return l.filter { t in textsOf(all(it)) }.minByOrNull { all(it).size } ?: l.firstOrNull { it.config[SemanticsActions.OnClick].label == t } ?: error("no $t in ${texts()}")
    }
    protected fun does(n: SemanticsNode, what: String) { n.config[SemanticsActions.CustomActions].first { it.label == what }.action(); settle() }
    protected fun edit(first: Int? = null) {
        if (first == null) tap(said(more)) else hold(row(first))
        tap(said("여러 곡 선택"))
        assertNotNull("the songs are being edited", m.songEdit)
        toTop()
    }
    protected fun toTop() { m.songEdit!!.t.list.requestScrollToItem(1, 0); settle() }

    protected fun shot(name: String) {
        if (System.getenv(shots) == null) return
        val v = act!!.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("${shotName}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun touch(k: Int, p: Offset, t0: Long) { act!!.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, p.x, p.y, 0)) }
    /** The handle of the song [n] held and taken to [y]; the finger is still down. */
    protected fun carry(n: Int, y: Float): Pair<Offset, Long> {
        val from = grip(n).boundsInRoot.center
        val to = Offset(from.x, y)
        val t0 = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, t0); Frames.run(16)
        for (i in 1..12) { touch(MotionEvent.ACTION_MOVE, from + (to - from) * (i / 12f), t0); Frames.run(16) }
        return to to t0
    }
    protected fun drop(at: Pair<Offset, Long>) { touch(MotionEvent.ACTION_UP, at.first, at.second); frames(20); settle() }
    /** [n] frames, the page laid out in each as on a device (Robolectric lays it out only when it is asked). */
    protected fun frames(n: Int, seen: () -> Unit = {}) = repeat(n) { Frames.run(16); nodes(); seen() }
    /** Over the upper half of the song [n]'s row. */
    protected fun over(n: Int) = row(n).boundsInRoot.let { it.top + it.height * 0.25f }
}
