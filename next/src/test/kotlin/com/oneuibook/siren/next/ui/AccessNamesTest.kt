package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Everything that can be pressed has a name for a screen reader, in the app's language, on a phone and on a tablet on its side. What is smaller than a finger is listed in build/outputs/access. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-mdpi")
class AccessNamesTest : AccessRig() {
    private fun names(what: String) {
        write(what)
        val bad = found.filter { it.fault != null }
        assertTrue("$what: ${bad.size} without a name\n" + bad.joinToString("\n") { "${it.fault} | ${it.place} | ${it.name} | ${it.tag} | ${it.w.toInt()}x${it.h.toInt()}" }, bad.isEmpty())
    }

    private fun named(name: String) = merged().first { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { c -> c == name } == true }

    /** The account card's places, drawn and pressed as one strip, each answer by themselves. */
    @Test fun eachSourceIsOffered() {
        boot(411f, 891f); device("phone", 891f, 411f); at(0f)
        val m = app.browse
        m.accountOpen = true; settle(900)
        val to = merged().first { n -> n.config.getOrNull(SemanticsProperties.Selected) == false && n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str(R.string.source_local) } == true }
        to.config[SemanticsActions.OnClick].action!!(); settle(900)
        assertEquals("this device's card", com.oneuibook.siren.next.state.Source.LOCAL, m.modes[m.accountSwipe.to].source)
        m.accountOpen = false; settle(500)
    }

    /** The names are of things that answer: pressed and moved as a screen reader does, with no finger on the screen. */
    @Test fun theyDoWhatTheySay() {
        boot(411f, 891f); device("phone", 891f, 411f); at(0f)
        val m = app.browse
        fun press(name: String) { assertTrue(name, named(name).config[SemanticsActions.OnClick].action!!()); settle(900) }
        for ((name, t) in listOf(R.string.tab_library to Tab.LIBRARY, R.string.search to Tab.SEARCH)) { press(str(name)); assertEquals(t, m.tab) }
        press(str(R.string.close)); assertEquals("out of search", Tab.LIBRARY, m.tab)
        // the music bar: its ⏯, and the rest of it
        press(str(R.string.a11y_pause)); assertFalse(app.store.value.playback.playing)
        press("Supernova Love, IVE, " + str(R.string.a11y_open_player)); assertEquals("the player is open", 1f, motion.open.value, 0.01f)
        // the song's bar
        val bar = named(str(R.string.a11y_seek))
        assertTrue("it says how far it is", bar.config[SemanticsProperties.ProgressBarRangeInfo].current in 0.01f..0.5f)
        assertTrue(bar.config[SemanticsActions.SetProgress].action!!(0.5f)); settle(300)
        assertEquals("half way", app.store.value.playback.durationMs / 2f, app.store.value.playback.positionAt(android.os.SystemClock.elapsedRealtime()).toFloat(), 3000f)
        at(0f)
        // a switch and a slider of the settings
        m.open(Route.Settings("sound_dsp")); settle(1300)
        fun turned() = com.oneuibook.siren.next.local.ReplayGain.on(m.prefs)
        val was = turned(); press(str(R.string.bpa_replaygain)); assertEquals("turned", !was, turned())
        assertTrue(named(str(R.string.bpa_balance)).config[SemanticsActions.SetProgress].action!!(1f)); settle(300)
        assertEquals("to its end", 100, com.oneuibook.siren.next.local.LocalSound.balance(m.prefs))
    }

    @Test fun onAPhone() { boot(411f, 891f); device("phone", 891f, 411f); pages(::readAll); player(::read); names("phone") }

    @Test fun onATabletOnItsSide() { boot(1400f, 876f); device("tablet", 1400f, 876f); pages(::readAll); player(::read); names("tablet") }
}
