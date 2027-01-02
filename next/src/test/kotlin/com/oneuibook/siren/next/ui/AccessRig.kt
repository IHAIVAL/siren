package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import java.io.File

/**
 * What a screen reader finds on the app's screens (the user's spec of 2027-01-02, 33.1): everything that can be pressed
 * is read from the merged tree, as TalkBack reads it, page after page and each page to its foot.
 */
abstract class AccessRig : SmallMotionRig() {
    // (each case has the frame clock of its own)
    @org.junit.Before fun fresh() = Frames.fresh()

    /** One thing that can be pressed. [w], [h]: as laid out; [wide], [high]: with what of 48 dp is free round it (a press near it is its own, unless it is another's). */
    data class Thing(val place: String, val name: String, val tag: String, val w: Float, val h: Float, val wide: Float, val high: Float, val fault: String?)

    protected val found = ArrayList<Thing>()
    private val seen = HashSet<String>()

    protected fun merged(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) { if (!n.layoutInfo.isPlaced) return; out += n; n.children.forEach(::walk) }
        root(act.window.decorView)?.let { it.measureAndLayoutForTest(); it.updateSemanticsForTest(); walk(it.semanticsOwner.rootSemanticsNode) }
        return out
    }

    protected fun words(n: SemanticsNode): String = listOfNotNull(
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
        n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text },
        n.config.getOrNull(SemanticsProperties.EditableText)?.text).joinToString(" ").trim()

    protected fun tags(n: SemanticsNode): String {
        var at: SemanticsNode? = n; var up = 0
        while (at != null && up < 6) { at.config.getOrNull(SemanticsProperties.TestTag)?.let { return if (up == 0) it else "in $it" }; at = at.parent; up++ }
        return ""
    }

    /** Words meant for the code or a test, not for a person: "accent:album", "feedback_box"; and English left in the code. */
    private fun code(s: String) = Regex("[a-z0-9]+([_:][a-z0-9_:]+)+.*").matches(s) || s in listOf("back", "liked", "account", "more", "menu", "close")

    /** Reads the window as it stands now, for [place]. */
    protected fun read(place: String) {
        val all = merged().filter { n -> n.boundsInRoot.let { it.width > 1f && it.height > 1f && it.center.x in 0f..w * dd && it.center.y in 0f..h * dd } }
        val presses = all.filter { it.config.getOrNull(SemanticsActions.OnClick) != null || it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
        val boxes = presses.map { it.boundsInRoot }
        for ((i, n) in presses.withIndex()) {
            val b = boxes[i]
            val pw = n.size.width / dd; val ph = n.size.height / dd
            val whole = b.width >= n.size.width - 2 && b.height >= n.size.height - 2
            // how far to each side a press is still this one's: to 24 dp from its middle, and not into another's place
            fun free(need: Float, gap: (Int) -> Float?): Float { var g = need; for (j in boxes.indices) if (j != i) gap(j)?.let { g = minOf(g, maxOf(0f, it)) }; return g }
            val nx = maxOf(0f, (48f - pw) / 2 * dd); val ny = maxOf(0f, (48f - ph) / 2 * dd)
            fun rows(o: androidx.compose.ui.geometry.Rect) = o.top < b.bottom && o.bottom > b.top && !(o.left <= b.left && o.right >= b.right)
            fun cols(o: androidx.compose.ui.geometry.Rect) = o.left < b.right && o.right > b.left && !(o.top <= b.top && o.bottom >= b.bottom)
            val wide = pw + (free(nx) { j -> boxes[j].let { if (rows(it) && it.center.x < b.center.x) b.left - it.right else null } } + free(nx) { j -> boxes[j].let { if (rows(it) && it.center.x > b.center.x) it.left - b.right else null } }) / dd
            val high = ph + (free(ny) { j -> boxes[j].let { if (cols(it) && it.center.y < b.center.y) b.top - it.bottom else null } } + free(ny) { j -> boxes[j].let { if (cols(it) && it.center.y > b.center.y) it.top - b.bottom else null } }) / dd
            val name = words(n)
            val fault = when {
                name.isEmpty() && n.config.getOrNull(SemanticsProperties.ToggleableState) != null -> "switch without a name"
                name.isEmpty() -> "no name"
                code(name) -> "code for a name"
                n.config.getOrNull(SemanticsActions.OnClick) == null -> "cannot be pressed"
                else -> null
            }
            val key = "$place|$name|${tags(n)}|${pw.toInt()}x${ph.toInt()}|$fault" + if (name.isEmpty()) "|${b.left.toInt()}" else ""
            if (whole && seen.add(key)) found += Thing(place, name + if (name.isEmpty()) "@${(b.left / dd).toInt()},${(b.top / dd).toInt()}" else "", tags(n), pw, ph, wide, high, fault)
        }
    }

    /** [read], and again a little further down until the page's foot. */
    protected fun readAll(place: String, most: Int = 14) {
        repeat(most) {
            read(place)
            val s = merged().filter { n -> n.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { it.value() < it.maxValue() } == true && n.boundsInRoot.height > 200 * dd }.maxByOrNull { it.boundsInRoot.let { b -> b.width * b.height } } ?: return
            s.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, s.boundsInRoot.height * 0.6f) ?: return
            settle(300)
        }
    }

    protected fun shoot(name: String) {
        val f = File("build/outputs/access").apply { mkdirs() }
        File(f, "$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    protected fun write(name: String) {
        val f = File("build/outputs/access").apply { mkdirs() }
        File(f, "$name.tsv").writeText(found.joinToString("\n") { t -> listOf(t.fault ?: "", t.place, t.name.take(80).replace('\n', ' ').replace('\t', ' '), t.tag, "%.0f".format(t.w), "%.0f".format(t.h), "%.0f".format(t.wide), "%.0f".format(t.high)).joinToString("\t") } + "\n")
    }

    /** Each page with its name; [each] with the page shown, at its top. */
    protected fun pages(each: (String) -> Unit) {
        val m = app.browse
        at(0f)
        for (t in listOf(Tab.HOME, Tab.LIBRARY, Tab.EXPLORE, Tab.SEARCH)) { m.select(t); settle(1200); each(t.name.lowercase()) }
        m.select(Tab.HOME); settle(600)
        fun page(name: String, r: Route) { m.open(r); settle(1300); each(name); m.back(); settle(500) }
        for (p in SETTINGS) page("settings/$p", Route.Settings(p))
        page("album", Route.Detail(Items.item(org.json.JSONObject(ALBUM))!!))
        page("artist", Route.Artist(Items.item(org.json.JSONObject(ARTIST))!!))
        page("liked", Route.Listing("좋아요 표시한 곡", "liked"))
        page("recap", Route.Recap(false))
        page("recent", Route.Recent)
        page("shared", Route.Shared(null))
        m.select(Tab.LIBRARY); settle(600)
        m.menu.open(Items.item(org.json.JSONObject(ALBUM))!!); settle(1200); each("item menu"); m.menu.close(); settle(700)
        m.accountOpen = true; settle(900); each("account"); m.accountOpen = false; settle(500)
    }

    /** The player and what opens on it. */
    protected fun player(each: (String) -> Unit) {
        at(1f); each("player")
        at(1f, lyrics = 1f); settle(600); each("lyrics")
        at(1f); motion.openQueue(); settle(1200); each("queue")
        at(1f); motion.openInfo(); settle(1200); each("song info")
        at(1f); lay().cover.let { hold(it.cx, it.t + it.h * 0.4f) }; settle(1500); each("album side")
        at(1f); at(0f)
    }

    companion object {
        val SETTINGS = listOf("main", "accounts", "account", "ytm_account", "general", "appearance", "look_player", "look_cover", "look_text", "navbar", "content", "playback", "sound", "sound_dsp",
            "signal_path", "storage", "lyrics", "scrobble", "about", "licenses", "selftest", "search_speed", "guide", "tour", "decor", "feedback", "pregen_gaps", "pregen_made", "art_change", "link", "widget", "net", "output_test")
        const val ALBUM = """{"id":"al_t1","uri":"spotify:album:al_t1","type":"album","name":"Album Supernova Love","artists":[{"name":"IVE","id":"a1","uri":"spotify:artist:a1"}],"images":[]}"""
        const val ARTIST = """{"id":"a1","uri":"spotify:artist:a1","type":"artist","name":"IVE","images":[]}"""
    }
}
