package com.oneuibook.siren.next.settings

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.ui.ClipShow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * User 12-08: "캔버스 주변 앰비언트 강도/응답속도 조절 옵션 추가" (defaults = the glow as it was) and "플레이어에서 캔버스
 * 끄기 삼점매뉴 안에(일시적)" (this run of the app only, back on from the same menu, never saved).
 */
@RunWith(RobolectricTestRunner::class)
class CanvasLookTest {
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("canvas_look", Context.MODE_PRIVATE)

    @After fun end() {
        prefs.edit().clear().commit()
        CanvasLook.load(prefs)
        CanvasLook.offForNow = false
    }

    @Test fun defaultsAreTheGlowAsItWas() {
        CanvasLook.load(prefs)
        assertEquals(100, CanvasLook.glowPct)
        assertEquals(1f, CanvasLook.strength, 0f)
        assertEquals(ClipShow.GLOW_FADE_MS, CanvasLook.fadeMs)
        assertFalse(CanvasLook.offForNow)
    }

    @Test fun settingsAreSavedAndReadBack() {
        CanvasLook.setGlow(prefs, 140)
        CanvasLook.setFollow(prefs, 0)
        assertEquals(140, prefs.getInt(CanvasLook.PREF_GLOW, -1))
        assertEquals(0, prefs.getInt(CanvasLook.PREF_FOLLOW, -1))
        CanvasLook.load(prefs)
        assertEquals(1.4f, CanvasLook.strength, 1e-6f)
        assertEquals(CanvasLook.FADES[0], CanvasLook.fadeMs)
    }

    @Test fun valuesAreHeldToTheirRanges() {
        assertEquals(0, CanvasLook.glowOf(-30))
        assertEquals(200, CanvasLook.glowOf(999))
        assertEquals(70, CanvasLook.glowOf(68))
        assertEquals(0, CanvasLook.followOf(-1))
        assertEquals(CanvasLook.FADES.size - 1, CanvasLook.followOf(99))
        // (a stored value from elsewhere: held, not a crash)
        prefs.edit().putInt(CanvasLook.PREF_FOLLOW, 42).putInt(CanvasLook.PREF_GLOW, 1234).commit()
        CanvasLook.load(prefs)
        assertEquals(CanvasLook.FADES.last(), CanvasLook.fadeMs)
        assertEquals(200, CanvasLook.glowPct)
    }

    @Test fun speedsGoFromSlowToFast() {
        for (i in 1 until CanvasLook.FADES.size) assertTrue(CanvasLook.FADES[i] < CanvasLook.FADES[i - 1])
    }

    @Test fun offForNowHidesClipsAndTheMenuTurnsItBackOn() {
        assertTrue(CanvasLook.clipsOn(CanvasStore.Mode.WIFI, off = false))
        assertFalse(CanvasLook.clipsOn(CanvasStore.Mode.WIFI, off = true))
        assertFalse(CanvasLook.clipsOn(CanvasStore.Mode.OFF, off = false))
        assertEquals(R.string.canvas_off_now, CanvasLook.menuTitle(CanvasStore.Mode.ALWAYS, off = false))
        assertEquals(R.string.canvas_on_again, CanvasLook.menuTitle(CanvasStore.Mode.ALWAYS, off = true))
        // (Canvas off in Settings: nothing to turn off for now)
        assertNull(CanvasLook.menuTitle(CanvasStore.Mode.OFF, off = false))
        CanvasLook.offForNow = false
        CanvasLook.toggleForNow()
        assertTrue(CanvasLook.offForNow)
        CanvasLook.toggleForNow()
        assertFalse(CanvasLook.offForNow)
    }

    // (3.7.2, docs/CANVAS_ROUND_PLAN.md 5, user card 12-22 01:39 KST "⋮ 한 줄은 Canvas만": the ⋮ row stills the Canvas clips
    // only; a song with both shows its moving cover then, a song with only a moving cover keeps it moving)
    @Test fun offForNowStillsCanvasOnlyNotTheMovingCovers() {
        val canvas = mapOf("both" to "canvas_both", "canvasOnly" to "canvas_only")
        val apple = mapOf("both" to "apple_both", "appleOnly" to "apple_only")
        val mine = mapOf("mine" to "mine_clip")
        fun shown(off: Boolean, appleSwitch: Boolean = true): Map<String, String> {
            val (c, a, m) = CanvasLook.lists(canvas, apple, mine, appleSwitch, CanvasStore.Mode.WIFI, off)
            // (as com.oneuibook.siren.next.art.ClipOrder.shown picks: mine, then Canvas, then Apple's)
            return (a + c + m)
        }
        assertEquals("canvas_both", shown(off = false)["both"])
        assertEquals("apple_both", shown(off = true)["both"])
        assertEquals("apple_only", shown(off = true)["appleOnly"])
        assertNull(shown(off = true)["canvasOnly"])
        assertEquals("mine_clip", shown(off = true)["mine"])
        // (the moving covers' own switch in Settings is what turns them off)
        assertNull(shown(off = false, appleSwitch = false)["appleOnly"])
        assertEquals("mine_clip", shown(off = false, appleSwitch = false)["mine"])
        // (Canvas off in Settings: the moving covers still play)
        assertEquals("apple_both", CanvasLook.lists(canvas, apple, mine, true, CanvasStore.Mode.OFF, false).let { (c, a, _) -> (a + c)["both"] })
    }

    @Test fun offForNowIsNeverSaved() {
        CanvasLook.toggleForNow()
        assertTrue(CanvasLook.offForNow)
        CanvasLook.load(prefs)
        // (loading the settings again, as the app does at start, keeps no "off" of its own; nothing was written)
        assertTrue(prefs.all.keys.none { it.contains("off") })
    }
}
