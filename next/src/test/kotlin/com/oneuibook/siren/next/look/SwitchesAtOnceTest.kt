package com.oneuibook.siren.next.look

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.stateForAll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 12-27, seen once in a test: a worker was the first to ask [Without] (look/Moving does) while the player was being composed, and the
 * composition then read a number made after it had begun: "Reading a state that was created after the snapshot was taken", which
 * ends the app. What workers ask too is there for a composition under way as well. (Not under Robolectric: these are asked
 * for the first time here.)
 */
class SwitchesAtOnceTest {
    @Test fun askedFirstByAWorkerWhileSomethingIsComposed() {
        val composing = Snapshot.takeMutableSnapshot()
        try {
            val worker = Thread { Without.REST.now; Trial.NO_CANVAS.now; LyricsHooks.out(LyricsHooks.OFF_LINES) }.apply { start(); join() }
            assertFalse(worker.isAlive)
            composing.enter { assertFalse(Without.BLUR.now || Trial.NO_CANVAS.now || LyricsHooks.out(LyricsHooks.OFF_LINES) || !LyricsHooks.blurs) }
            // (and what this is about, with a number of the usual make)
            val plain = mutableIntStateOf(7); val all = stateForAll { mutableIntStateOf(7) }
            assertThrows(IllegalStateException::class.java) { composing.enter { plain.intValue } }
            assertEquals(7, composing.enter { all.intValue })
            all.intValue = 8
            assertEquals("a later one is seen from the next composition on", 7, composing.enter { all.intValue })
        } finally { composing.dispose() }
        assertEquals(true, Snapshot.takeSnapshot().let { s -> try { s.enter { LyricsHooks.off == 0 } } finally { s.dispose() } })
    }
}
