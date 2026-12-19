package com.oneuibook.siren.next.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * Plan H (12-19, user "모양도", the approved picture widget-plan/3_shapes.jpg): the widget's outline (the launcher's corner
 * as before, a larger corner, square a little inside), the cover's shape (rounded as before, squircle, circle, record)
 * and what is behind the buttons (nothing as before, a squircle or circle behind ▶/⏸ or every button).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetFrameTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val d get() = c.resources.displayMetrics.density
    private val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 100_000, from = "spotify", tint = Color.rgb(40, 120, 220))
    private fun art() = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    private fun look(s: WidgetStyle) = WidgetLook.of(s, song.tint, 0, CardLook.BASE)

    @Test fun theCoverIsRoundedSquircleCircleOrARecordWithTheCoverAsItsLabel() {
        val src = art()
        val r = CardLook.cover(src, WidgetStyle.CoverShape.ROUNDED)
        assertTrue(r.sameAs(CardLook.cover(src)))
        for (shape in listOf(WidgetStyle.CoverShape.SQUIRCLE, WidgetStyle.CoverShape.CIRCLE, WidgetStyle.CoverShape.RECORD)) {
            val b = CardLook.cover(src, shape)
            assertEquals(b.width, b.height)
            assertEquals("$shape: no corner", 0, Color.alpha(b.getPixel(1, 1)))
        }
        val sq = CardLook.cover(src, WidgetStyle.CoverShape.SQUIRCLE)
        assertEquals(Color.RED, sq.getPixel(sq.width / 2, sq.height / 2))
        // (a squircle reaches further into the corner than a circle)
        val k = (sq.width * 0.12f).toInt()
        assertEquals(Color.RED, sq.getPixel(k, k))
        assertEquals(0, Color.alpha(CardLook.cover(src, WidgetStyle.CoverShape.CIRCLE).getPixel(k, k)))
        val rec = CardLook.cover(src, WidgetStyle.CoverShape.RECORD)
        val m = rec.width / 2
        assertEquals("the hole", 0, Color.alpha(rec.getPixel(m, m)))
        assertEquals("the label is the cover", Color.RED, rec.getPixel(m + (m * 0.3f).toInt(), m))
        val disc = rec.getPixel(m + (m * 0.75f).toInt(), m)
        assertTrue("the black disc around it: ${Integer.toHexString(disc)}", Color.luminance(disc) < 0.08f && Color.alpha(disc) == 255)
    }

    @Test fun aButtonsBackingIsTheGlyphsInkFaintlyBehindItLargerThanTheGlyph() {
        val px = (28 * d).toInt()
        assertEquals(px, CardLook.glyph(Glyph.PLAY, px, Color.WHITE, 0).width)
        for (shape in listOf(1, 2)) {
            val b = CardLook.glyph(Glyph.PLAY, px, Color.WHITE, shape)
            assertEquals((px * CardLook.BACKING_SCALE).toInt(), b.width)
            assertEquals(0, Color.alpha(b.getPixel(0, 0)))
            val edge = b.getPixel(b.width / 2, 2)
            assertEquals(Math.round(CardLook.BACKING_SHOW * 255).toFloat(), Color.alpha(edge).toFloat(), 8f)
        }
        assertEquals(1, WidgetStyle.Backing.SQUIRCLE_TOGGLE.on(true)); assertEquals(0, WidgetStyle.Backing.SQUIRCLE_TOGGLE.on(false))
        assertEquals(2, WidgetStyle.Backing.CIRCLE_ALL.on(false)); assertEquals(0, WidgetStyle.Backing.NONE.on(true))
    }

    private fun every(look: WidgetLook, pos: Long = 0): List<RemoteViews> = listOf(
        CardLook.bar(c, song, art(), null, pos, look = look),
        CardLook.side(c, song, art(), null, CardLook.LineNow("가사", null), CardLook.lineFit(0, 20, false), positionMs = pos, look = look),
        CardLook.views(c, song, art(), pos, song.durationMs, 0, null, look = look),
        CardLook.square(c, song, art(), null, pos, look = look),
        CardLook.mini(c, song, art(), null, pos, look = look))

    @Test fun theOutlineIsTheRootsBackgroundEverythingIsClippedToAndAFrameChangedBackIsDrawnBack() {
        val square = look(WidgetStyle(frame = WidgetStyle.Frame.SQUARE, cover = WidgetStyle.CoverShape.RECORD, buttons = WidgetStyle.Backing.CIRCLE_ALL))
        val squircle = look(WidgetStyle(frame = WidgetStyle.Frame.SQUIRCLE))
        val before = every(WidgetLook.DEFAULT)
        every(square).forEachIndexed { i, rv ->
            val host = android.appwidget.AppWidgetHostView(c)
            val v = rv.apply(c, host)
            assertTrue(v.clipToOutline)
            assertTrue("square: inset ${v.background}", v.background is InsetDrawable)
            assertEquals(Math.round(CardLook.FRAME_INSET_DP * d), v.paddingLeft)
            assertEquals(Math.round(CardLook.FRAME_INSET_DP * d), v.paddingBottom)
            // (a squircle frame, then back to the launcher's own: no padding left behind)
            every(squircle)[i].reapply(c, v)
            assertEquals(0, v.paddingLeft)
            assertEquals(28 * d, (v.background as GradientDrawable).cornerRadius, 0.5f)
            before[i].reapply(c, v)
            assertEquals(0, v.paddingTop)
            assertEquals(c.resources.getDimension(android.R.dimen.system_app_widget_background_radius), (v.background as GradientDrawable).cornerRadius, 0.5f)
        }
    }

    /**
     * The rule of every widget: with any shape, a drawing applied again and again (every update is a whole drawing since
     * 12-20, plan 10.4 가; was: the last drawing with its played steps merged in) only says what the views are.
     */
    @Test fun everyShapeDrawnAgainOnlySaysWhatTheViewsAre() {
        val doing = setOf("setDisplayedChild", "showNext", "showPrevious", "ViewContentNavigation", "smoothScrollToPosition", "smoothScrollByOffset")
        val shapes = listOf(WidgetShape.BAR, WidgetShape.SIDE, WidgetShape.CARD, WidgetShape.SQUARE, WidgetShape.MINI)
        for (frame in WidgetStyle.Frame.entries) for (cover in WidgetStyle.CoverShape.entries) {
            val l = look(WidgetStyle(frame = frame, cover = cover, buttons = WidgetStyle.Backing.SQUIRCLE_ALL, opacity = 60))
            val later = every(l, song.durationMs * 310 / CardLook.PLAYED_MAX)
            every(l, song.durationMs * 300 / CardLook.PLAYED_MAX).forEachIndexed { i, first ->
                val kept = later[i]
                val actions = RemoteViews::class.java.getDeclaredField("mActions").apply { isAccessible = true }.get(kept) as List<*>
                val names = actions.filterNotNull().map { a ->
                    generateSequence<Class<*>>(a.javaClass) { it.superclass }.firstNotNullOfOrNull { k ->
                        listOf("mMethodName", "methodName").firstNotNullOfOrNull { n -> runCatching { k.getDeclaredField(n).apply { isAccessible = true }.get(a) as? String }.getOrNull() }
                    } ?: a.javaClass.simpleName
                }
                assertEquals("$frame $cover ${shapes[i]}", emptyList<String>(), names.filter { it in doing })
                val host = android.appwidget.AppWidgetHostView(c)
                val v = first.apply(c, host)
                kept.reapply(c, v); kept.reapply(c, v)
                val played = v.findViewById<android.widget.ProgressBar>(if (shapes[i] == WidgetShape.CARD) R.id.widget_card_played else R.id.widget_played)
                assertEquals(310, played.progress)
                assertTrue(v.clipToOutline)
                assertEquals(View.VISIBLE, v.visibility)
            }
        }
        // (the default look's drawing is what it was: no backing behind the glyphs)
        val bar = CardLook.bar(c, song, art(), null).apply(c, FrameLayout(c))
        assertEquals((CardLook.BAR_TOGGLE_DP * d).toInt(), ((bar.findViewById<ImageView>(R.id.widget_toggle)).drawable as android.graphics.drawable.BitmapDrawable).bitmap.width)
    }
}
