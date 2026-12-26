package com.oneuibook.siren.next.ui

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.share.TAG_SHARE
import com.oneuibook.siren.next.share.TAG_SHARE_GO
import com.oneuibook.siren.next.share.TAG_SHARE_LINE
import com.oneuibook.siren.next.share.TAG_SHARE_SHOT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf

/** The share sheet in the whole app: what is on it, and a finger's way over it. */
abstract class ShareRig : SmallMotionRig() {
    protected fun tagged(p: String) = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.startsWith("$p:") }?.let { it.substringAfter(':') to n } }
    protected fun on(p: String) = tagged(p).filter { (_, n) -> n.config.getOrNull(SemanticsProperties.Selected) == true }.map { it.first }
    protected fun off(tag: String) = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == tag }.config.getOrNull(SemanticsProperties.Disabled) != null
    protected fun hit(tag: String, ms: Long = 700) { press(placeOf(tag)!!.let { it.cx to it.cy }); settle(ms) }
    protected val up get() = placeOf(TAG_SHARE) != null
    protected fun until(what: String, is_: () -> Boolean) { var n = 0; while (!is_()) { assertTrue(what, n++ < 300); Thread.sleep(30); settle(100) } }

    /** The pictures are there to be shared. */
    protected fun drawn() = until("no pictures") { placeOf(TAG_SHARE_GO) != null && !off(TAG_SHARE_GO) }

    /** What the button says: "공유" again once nothing is being made (the sheet's head says it all the time). */
    protected fun goSays(): String {
        fun text(n: SemanticsNode): String? = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: n.children.firstNotNullOfOrNull(::text)
        return text(nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHARE_GO })!!
    }
    protected fun made() = until("still making") { goSays() == str(com.oneuibook.siren.next.R.string.share) }

    /** What was handed to the phone's share sheet. */
    protected fun sent(): Intent {
        var i: Intent? = null
        until("nothing sent") { i = shadowOf(app).nextStartedActivity; i != null }
        assertEquals(Intent.ACTION_CHOOSER, i!!.action)
        return i!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
    }

    /** The looks there are, as they stand in the row. */
    protected fun shots() = tagged(TAG_SHARE_SHOT).map { it.first }

    /** The neighbours are tapped until [look] is in the middle. */
    protected fun choose(look: String) {
        while (true) {
            val all = shots()
            val now = all.indexOf(on(TAG_SHARE_SHOT).single())
            val to = all.indexOf(look); assertTrue("$look of $all", to >= 0)
            if (now == to) return
            hit("$TAG_SHARE_SHOT:${all[now + if (to > now) 1 else -1]}")
            assertTrue("a tap brings the neighbour", on(TAG_SHARE_SHOT).single() != all[now])
        }
    }

    /** The list of lines, and how it is scrolled to one of them. */
    private fun list(): SemanticsNode {
        var n: SemanticsNode? = tagged(TAG_SHARE_LINE).first().second
        while (n != null && n.config.getOrNull(SemanticsActions.ScrollToIndex) == null) n = n.parent
        return n!!
    }
    protected fun scrollTo(i: Int) { list().config[SemanticsActions.ScrollToIndex].action!!(i); settle(200) }
    protected fun hitLine(i: Int) { scrollTo((i - 1).coerceAtLeast(0)); hit("$TAG_SHARE_LINE:$i", 300) }

    /** The lines on the picture, of all [n]: the list is gone through. */
    protected fun chosen(n: Int): List<Int> {
        val out = sortedSetOf<Int>()
        for (i in 0 until n) { scrollTo(i); out += on(TAG_SHARE_LINE).map(String::toInt) }
        return out.toList()
    }
}
