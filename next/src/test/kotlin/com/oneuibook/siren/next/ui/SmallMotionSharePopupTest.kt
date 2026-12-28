package com.oneuibook.siren.next.ui

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ProviderInfo
import android.content.res.AssetFileDescriptor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.share.ShareCard
import com.oneuibook.siren.next.share.TAG_SHARE
import com.oneuibook.siren.next.share.TAG_SHARE_FILE
import com.oneuibook.siren.next.share.TAG_SHARE_GO
import com.oneuibook.siren.next.share.TAG_SHARE_KIND
import com.oneuibook.siren.next.share.TAG_SHARE_LINE
import com.oneuibook.siren.next.share.TAG_SHARE_OTHER
import com.oneuibook.siren.next.share.TAG_SHARE_SHOT
import com.oneuibook.siren.next.share.TAG_SHARE_SIZE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.time.Duration
import java.util.concurrent.CountDownLatch

/**
 * Sharing as a sheet from below (user 12-26 "전체화면 말고 팝업식, 가로 슬라이드로 선택 그리고 가사 선택 Ui도 일신";
 * docs/SHARE_POPUP_PLAN.md 10): what it stands over, the pictures under the finger, the lines on them, and every window.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionSharePopupTest : ShareRig() {
    @Before fun alone() { Frames.fresh(); Frames.alone() }

    private val t get() = app.store.value.track!!
    private val lines = List(9) { i -> ShareLine("line $i of the song", "그 $i 번째 줄") }
    private fun lyrics(at: Int = 3) { app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, lines, at); settle(900) }
    private fun song() { app.sharing = ShareJob(t.title, t.artist, t.artUrl, t, link = "x"); settle(900); drawn() }
    private fun home() { start(); at(0f); app.browse.select(Tab.HOME); settle(900); shadowOf(app).clearNextStartedActivities() }
    private fun shot(l: String) = placeOf("$TAG_SHARE_SHOT:$l")!!
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    /** The picture that went is the look [l] of [on]. */
    private fun went(l: ShareCard.Look, on: List<ShareLine>) {
        val file = ShareProvider.fileFor(app, sent().getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!)!!
        val want = ShareCard.draw(ShareCard.plan(l, ShareCard.Size.CARD, ShareCard.Words(t.title, t.artist, on)), app.art.once(t, t.artUrl))
        val got = BitmapFactory.decodeFile(file.path)
        assertEquals("$l", want.width to want.height, got.width to got.height)
        assertTrue("$l: the picture in the middle", px(want).contentEquals(px(got)))
        settle(600); assertFalse(up)
    }

    @Test fun aLineHeldIsOnThePictureAndThePageStaysBehind() {
        start()
        app.store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = 12_600)) }
        at(1f, 0f, 1f); repeat(20) { Thread.sleep(40); settle(200) }
        val page = com.oneuibook.siren.next.layout.Box(0f, 0f, w, 200f)
        val title = textIn(t.title, page)!!
        val b = lay().lyrics
        var y = b.t + 16f
        while (app.sharing == null && y < b.b - 16f) { hold(b.l + 60f, y); y += 22f }
        val job = app.sharing!!
        // the lyrics' head is still there over the sheet, which leaves 72 dp of the page at least
        val sheet = placeOf(TAG_SHARE)!!
        assertTrue("$sheet under $title", sheet.t > 72f + 16f && title.second < sheet.t - 60f)
        assertEquals(title, textIn(t.title, page))
        // that line is on the picture without another tap
        drawn()
        assertEquals(listOf(job.at), chosen(job.lines.size))
        shadowOf(app).clearNextStartedActivities()
        hit(TAG_SHARE_GO); went(ShareCard.Look.COVER, listOf(job.lines[job.at]))
    }

    /** The pictures a drawing of the window takes, each once, and the largest place one has there, px. */
    private class Taken(b: Bitmap) : Canvas(b) {
        val all = java.util.IdentityHashMap<Bitmap, Float>()
        private fun one(b: Bitmap, w: Float) { val m = Matrix(); @Suppress("DEPRECATION") getMatrix(m); val r = RectF(0f, 0f, w, 1f).also { m.mapRect(it) }; all[b] = maxOf(all[b] ?: 0f, r.width()) }
        override fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) { one(bitmap, bitmap.width.toFloat()); super.drawBitmap(bitmap, left, top, paint) }
        override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) { one(bitmap, dst.width() * bitmap.width / (src?.width() ?: bitmap.width)); super.drawBitmap(bitmap, src, dst, paint) }
        override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) { one(bitmap, dst.width().toFloat() * bitmap.width / (src?.width() ?: bitmap.width)); super.drawBitmap(bitmap, src, dst, paint) }
    }

    /**
     * USER 12-28 "가사 공유 좀 버벅이는 듯" (폴드 울트라, folded): the sheet drew the files' own pictures, 1080 px wide for a place of 460, 16 to 40 MB more on
     * the phone's graphics side beside a lyrics page that nearly fills it; what does not fit there is sent anew with every frame. What the
     * sheet draws is no larger than it shows it; what is shared is as it was ([whatIsInTheMiddleIsShared]).
     */
    @Test fun nothingLargerThanItIsShownIsDrawn() {
        home()
        val page = act.window.decorView.let { Bitmap.createBitmap(it.width, it.height, Bitmap.Config.ARGB_8888) }
        fun drawnNow() = Taken(page).also { act.window.decorView.draw(it) }.all
        val under = drawnNow().keys.toList()
        lyrics(); drawn()
        for (size in listOf("card", "story")) for (kind in listOf("picture", "video")) {
            hit("$TAG_SHARE_KIND:$kind"); hit("$TAG_SHARE_SIZE:$size"); drawn(); settle(900)
            for (l in listOf("cover", "page", "glass")) {
                choose(l); drawn(); settle(900)
                val mine = drawnNow().filterKeys { b -> under.none { it === b } }
                assertTrue("$size $kind $l: only ${mine.size}", mine.size >= 2)
                // (a neighbour stands a tenth smaller than in the middle)
                for ((b, at) in mine) assertTrue("$size $kind $l: ${b.width}x${b.height} shown $at wide", b.width <= at / 0.9f + 2f && !b.hasMipMap())
                val bytes = mine.keys.sumOf { it.width * it.height * 4L }
                assertTrue("$size $kind $l: $bytes bytes", bytes < 6_000_000)
            }
        }
    }

    @Test fun thePicturesGoWithTheFinger() {
        home(); lyrics(); drawn()
        val all = listOf("cover", "page", "glass")
        assertEquals(all, shots()); assertEquals(listOf("cover"), on(TAG_SHARE_SHOT))
        fun on() = on(TAG_SHARE_SHOT).single()
        val y = shot("cover").cy
        val gap = shot("page").l - shot("cover").l
        // (from one's middle to the next one's)
        hit("$TAG_SHARE_SHOT:page"); val wide = shot("page").w; hit("$TAG_SHARE_SHOT:cover")
        val step = shot("cover").w / 2 + 12f + wide / 2
        // held, it is where the finger is
        down(200f to y); move(-60f, 0f, 20)
        val a = shot("page").l; move(-30f, 0f, 10)
        assertEquals("as far as the finger", 30f, a - shot("page").l, 3f)
        assertEquals("nothing is chosen before it is let go", "cover", on())
        // slowly and not half way: it comes back
        move(0.1f, 0f, 40); up(); settle(900)
        assertEquals("cover", on()); assertEquals(gap, shot("page").l - shot("cover").l, 0.5f)
        // past half: the next one, in the middle, and it never goes past there on its way
        down(300f to y); move(-step * 0.7f, 0f, 40); move(0.1f, 0f, 40); up()
        val mid = placeOf(TAG_SHARE)!!.cx
        val way = List(80) { frame(); shot("page").cx - mid }
        assertEquals("page", on()); assertEquals("in the middle", 0f, way.last(), 0.5f)
        assertTrue("without a bounce: $way", way.all { it > -0.5f } && way.zipWithNext().all { (p, q) -> q <= p + 0.5f })
        // a flick, however fast and far: one picture; and back
        settle(600)
        choose("cover")
        for (px in listOf(-90f, -330f)) {
            down(370f to y); move(px, 0f, 5); up()
            val w = List(120) { frame(); shot("page").cx - mid }
            assertEquals("$px", "page", on()); assertEquals(0f, w.last(), 0.5f)
            assertTrue("$px: not past its place: $w", w.drop(3).all { it > -1f } || px == -330f)
            settle(600); down(100f to y); move(90f, 0f, 5); up(); settle(900)
            assertEquals("back", "cover", on())
        }
        // the ends give, half a picture at the most, and come back
        val l = shot("cover").l
        down(60f to y); move(320f, 0f, 40)
        val given = shot("cover").l - l
        assertTrue("$given", given > 20f && given < shot("cover").w / 2 + 1f)
        up(); settle(900); assertEquals("cover", on()); assertEquals(l, shot("cover").l, 0.5f)
        // the touch taken away is no flick
        down(300f to y); move(-60f, 0f, 5); taken(); settle(900); assertEquals("cover", on())
        // the neighbour's tap
        hit("$TAG_SHARE_SHOT:page"); assertEquals("page", on())
        // up and down over the pictures is nothing
        down(200f to y); move(0f, 80f, 10); up(); settle(600); assertEquals("page", on()); assertTrue(up)
    }

    /** "공유" sends the picture in the middle; the one shared last is there next time. */
    @Test fun whatIsInTheMiddleIsShared() {
        home()
        for ((i, l) in ShareCard.Look.entries.withIndex()) {
            lyrics(i); drawn(); choose(l.name.lowercase()); drawn()
            hit(TAG_SHARE_GO); went(l, listOf(lines[i]))
            lyrics(i); drawn()
            assertEquals(listOf(l.name.lowercase()), on(TAG_SHARE_SHOT))
            assertEquals("in the middle", placeOf(TAG_SHARE)!!.cx, shot(l.name.lowercase()).cx, 1f)
            back(); assertFalse(up)
        }
    }

    @Test fun theLinesAndTheirBand() {
        home(); lyrics(3); drawn()
        fun row(i: Int) = placeOf("$TAG_SHARE_LINE:$i")!!
        /** How bright the row's ground is: left of its words, [y] down it. */
        fun ground(i: Int, y: Float) = row(i).let { b -> look(b).at(b.l + 1.5f, y).let { p -> (p shr 16 and 255) + (p shr 8 and 255) + (p and 255) } }
        assertEquals("one line before it is still there", 2, tagged(TAG_SHARE_LINE).first().first.toInt())
        val bare = ground(2, row(2).cy)
        assertTrue("on a band", ground(3, row(3).cy) > bare + 20)
        assertTrue("with round corners", ground(3, row(3).b - 1f) < bare + 15)
        hit("$TAG_SHARE_LINE:4", 500)
        // (two neighbours are one band: no corners between them)
        assertTrue(ground(3, row(3).b - 1f) > bare + 20); assertTrue(ground(4, row(4).t + 1f) > bare + 20)
        assertTrue(ground(3, row(3).t + 1f) < bare + 15)
        assertNotNull(textAt("2 / 8"))
        // off again; with none left there is nothing to share, and where to choose is said
        hit("$TAG_SHARE_LINE:4", 500); hit("$TAG_SHARE_LINE:3", 900)
        assertEquals(emptyList<Int>(), chosen(9)); assertNotNull(textAt("0 / 8"))
        assertNotNull(textAt(str(R.string.share_lines_none)))
        assertEquals(emptyList<String>(), shots()); assertTrue(off(TAG_SHARE_GO))
        hit(TAG_SHARE_GO); assertNull(shadowOf(app).nextStartedActivity); assertTrue(up)
        // the list goes up and down by itself: the sheet stays where it is
        val top = placeOf(TAG_SHARE)!!.t
        scrollTo(0)
        val at = row(1)
        drag(at.cx, at.cy + 20f, at.cx, at.cy - 70f, steps = 30); assertTrue(tagged(TAG_SHARE_LINE).first().first.toInt() > 0 || row(0).b - row(0).t < 40f)
        drag(at.cx, at.cy, at.cx, at.cy + 160f, steps = 30); assertEquals(top, placeOf(TAG_SHARE)!!.t, 0f); assertTrue(up)
        // chosen again, the pictures are back; the ninth is refused, and that is said over the sheet
        for (i in 0..7) hitLine(i)
        drawn(); assertEquals(listOf("cover", "page", "glass"), shots())
        scrollTo(8); press(placeOf("$TAG_SHARE_LINE:8")!!.let { it.cx to it.cy }); settle(500)
        val says = app.getString(R.string.share_lines_full, 8)
        val n = nodes().last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == says } == true }.boundsInRoot
        val box = com.oneuibook.siren.next.layout.Box(n.left / dd, n.top / dd, n.right / dd, n.bottom / dd)
        val with = look(box)
        // (its two seconds are the wall clock's)
        Thread.sleep(2_100); settle(900)
        val without = look(box)
        var words = 0
        with.each { x, y, p -> if (apart(p, without.at(x, y)) > 300) words++ }
        assertTrue("seen over the sheet: $words", words > 100)
        assertEquals((0..7).toList(), chosen(9))
    }

    @Test fun everyWayOut() {
        home()
        song(); back(); assertFalse(up); assertNull(app.sharing)
        song(); tap(200f, 120f); assertFalse("the scrim", up)
        // beside what is on it is not the scrim
        song(); placeOf(TAG_SHARE_GO)!!.let { tap(it.l - 8f, it.cy) }; assertTrue(up)
        placeOf(TAG_SHARE)!!.let { drag(it.cx, it.t - 40f, it.cx, it.t + 260f) }; assertFalse("pulled down", up)
        assertNull(app.sharing)
        assertNull("nothing went", shadowOf(app).nextStartedActivity)
    }

    /** Back while the file is being fetched stops that and leaves the sheet; the next one closes it. */
    @Test fun backStopsTheMakingFirst() {
        home()
        val f = File(app.cacheDir, "slow.wav").apply { writeBytes("RIFF____WAVEfmt ".toByteArray() + ByteArray(60_000)) }
        val gate = CountDownLatch(1)
        var slow = false
        ShadowContentResolver.registerProviderInternal("beh.songs", object : ContentProvider() {
            override fun onCreate() = true
            override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?) = null
            override fun getType(u: Uri) = "audio/wav"
            override fun insert(u: Uri, v: ContentValues?) = null
            override fun delete(u: Uri, s: String?, a: Array<out String>?) = 0
            override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
            override fun openAssetFile(u: Uri, mode: String): AssetFileDescriptor { if (slow) gate.await(); return AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, f.length()) }
        }.apply { attachInfo(app, ProviderInfo().also { it.authority = "beh.songs"; it.exported = true }) })
        val s = LocalSong(921, "content://beh.songs/1", "Paper Moon", "Made Up Band", "Garage Tapes", 1, 90_000, 9_921, 1, 1, "lalbum:900")
        app.sharing = ShareJob(s.title, s.artist, null, null, file = s); settle(900); drawn()
        hit(TAG_SHARE_FILE); until("the file is not read") { !off(TAG_SHARE_GO) }
        assertEquals(true, nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHARE_FILE }.config.getOrNull(SemanticsProperties.Selected))
        slow = true
        try {
            hit(TAG_SHARE_GO)
            until("not being made") { goSays() == app.getString(R.string.share_fetching, 0) }
            back(); assertTrue(up)
            made()
            hit(TAG_SHARE_GO); until("not being made again") { goSays() == app.getString(R.string.share_fetching, 0) }
            // (the scrim closes it, whatever is being made)
            tap(200f, 120f); assertFalse(up)
        } finally { gate.countDown() }
        settle(1_500)
        assertNull("nothing goes once it is closed", shadowOf(app).nextStartedActivity)
        app.sharing = ShareJob(s.title, s.artist, null, null, file = s); settle(900); drawn()
        back(); assertFalse(up)
    }

    // ---- every window, in each language

    private fun window(name: String, w: Float, h: Float, two: Boolean) {
        boot(w, h); device(name, maxOf(w, h), minOf(w, h))
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        at(1f, 0f, 0f); settle(900)
        val wide = minOf(w, 640f)
        fun check(what: String) {
            val s = placeOf(TAG_SHARE)!!
            assertTrue("$name $what: $s", s.t >= 72f && s.b <= h + 0.5f && s.l >= 0f && s.r <= w + 0.5f && s.w <= wide + 0.5f)
            // nothing on the sheet reaches out of it, or over another thing
            val all = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.startsWith("share_") && it != TAG_SHARE }?.let { it to n.boundsInRoot } }.filter { it.second.width > 0f && it.second.height > 0f }
            for ((g, b) in all) assertTrue("$name $what: $g $b in $s", b.left / dd >= s.l - 0.5f && b.right / dd <= s.r + 0.5f && b.top / dd >= s.t - 0.5f && b.bottom / dd <= s.b + 0.5f)
            for ((i, p) in all.withIndex()) for (q in all.drop(i + 1)) if (!(p.first.startsWith(TAG_SHARE_SHOT) && q.first.startsWith(TAG_SHARE_SHOT))) {
                val o = p.second.intersect(q.second)
                assertTrue("$name $what: ${p.first} ${p.second} over ${q.first} ${q.second}", o.width <= 1f || o.height <= 1f)
            }
            for (l in listOf(TAG_SHARE_GO, "$TAG_SHARE_SIZE:card", "$TAG_SHARE_SIZE:story")) assertTrue("$name $what: $l", placeOf(l)!!.let { it.h > 30f && it.w > 40f })
            // every word on it is whole
            for (n in nodes()) {
                if (generateSequence(n) { it.parent }.none { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHARE }) continue
                val r = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
                val m = r.multiParagraph
                assertFalse("$name $what: ${r.layoutInput.text} ${r.size}, ${m.maxIntrinsicWidth} wide", (0 until r.lineCount).any(r::isLineEllipsized) || r.layoutInput.maxLines == 1 && m.maxIntrinsicWidth > r.size.width + 1f || m.height > r.size.height + 1f)
            }
            val shot = placeOf("$TAG_SHARE_SHOT:${on(TAG_SHARE_SHOT).single()}")!!; val go = placeOf(TAG_SHARE_GO)!!
            assertEquals("$name $what: in two columns", two, shot.r < go.l)
        }
        lyrics(); drawn(); check("lyrics")
        assertTrue("two lines at the least", tagged(TAG_SHARE_LINE).size >= 2)
        hit("$TAG_SHARE_SIZE:story"); drawn(); check("a story")
        hit("$TAG_SHARE_KIND:video"); drawn(); check("a film")
        hit("$TAG_SHARE_KIND:picture"); hit("$TAG_SHARE_SIZE:card"); back(); assertFalse(up)
        song(); assertNotNull(placeOf(TAG_SHARE_OTHER)); check("a song"); back(); assertFalse(up)
    }

    @Test fun theOuterScreen() = window("fold_ultra_cover", 391f, 960f, false)
    @Config(sdk = [35], qualifiers = "en-w391dp-h960dp-night-400dpi") @Test fun theOuterScreenInEnglish() = window("fold_ultra_cover", 391f, 960f, false)
    @Config(sdk = [35], qualifiers = "ja-w391dp-h960dp-night-400dpi") @Test fun theOuterScreenInJapanese() = window("fold_ultra_cover", 391f, 960f, false)
    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-notnight-420dpi") @Test fun aPhone() = window("phone", 411f, 891f, false)
    @Config(sdk = [35], qualifiers = "ko-w411dp-h440dp-night-420dpi") @Test fun halfAPhone() = window("phone_half", 411f, 440f, true)
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-xhdpi") @Test fun theInnerScreen() = window("fold_ultra_main", 707f, 823f, false)
    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-xhdpi") @Test fun theTablet() = window("tab", 1400f, 876f, false)
    @Config(sdk = [35], qualifiers = "ko-w891dp-h411dp-night-420dpi") @Test fun onItsSide() = window("phone_side", 891f, 411f, true)
    @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-night-420dpi") @Test fun onItsSideInEnglish() = window("phone_side", 891f, 411f, true)
    @Config(sdk = [35], qualifiers = "ja-w891dp-h411dp-night-420dpi") @Test fun onItsSideInJapanese() = window("phone_side", 891f, 411f, true)
}
