package com.oneuibook.siren.next.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 2.5.0 round S1: ⋮ 스탠바이 모드 keeps the screen on while it is on, and leaving the player turns it off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StandbyTest {
    @After fun off() { Standby.on = false }

    @Test fun theScreenStaysOnWhileOnAndNotAfter() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        fun keptOn() = act.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        assertFalse(keptOn())
        Standby.applyTo(act.window, true)
        assertTrue(keptOn())
        Standby.applyTo(act.window, false)
        assertFalse(keptOn())
    }

    @Test fun leavingThePlayerTurnsItOff() {
        Standby.on = true
        Standby.follow(playerOpen = true)
        assertTrue(Standby.on)
        Standby.follow(playerOpen = false)
        assertFalse(Standby.on)
        // (not saved: nothing turns it on again by itself)
        Standby.follow(playerOpen = true)
        assertEquals(false, Standby.on)
    }
}
