package com.oneuibook.siren.next.spotify

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The plateau ♡'s likes kept while Spotify asks to wait (old Player.queueLike / flushLikes). */
@RunWith(RobolectricTestRunner::class)
class LikeQueueTest {
    private val prefs get() = RuntimeEnvironment.getApplication().getSharedPreferences("like_queue_test", Context.MODE_PRIVATE)
    private var wait = 0L
    private val sent = ArrayList<Pair<String, Boolean>>()
    private var refuse: ((String) -> Int?) = { null }
    private val timers = ArrayList<Pair<Long, () -> Unit>>()
    private val told = ArrayList<Long?>()
    private var sentSome = 0

    private fun make() = LikeQueue(
        prefs,
        send = { id, on -> refuse(id)?.let { throw ApiError(it, "no") }; sent += id to on },
        waitMs = { wait },
        io = { it() },
        later = { ms, f -> timers += ms to f },
        tell = { told += it },
        sentSome = { sentSome++ },
    )

    private fun fire() { val t = ArrayList(timers); timers.clear(); t.forEach { it.second() } }

    @Before fun clean() { prefs.edit().clear().commit() }

    @Test fun keptWhileLimitedAndSentAfterTheWait() {
        wait = 30_000
        val q = make()
        q.add("a", true, say = true)
        q.add("b", false, say = false)
        assertEquals(listOf<Long?>(null), told)
        assertEquals(mapOf("a" to true, "b" to false), q.all())
        assertEquals("one timer, after the wait + 2 s", listOf(30_000L + LikeQueue.AFTER_MS), timers.map { it.first })
        assertTrue(sent.isEmpty())
        wait = 0
        fire()
        assertEquals(listOf("a" to true, "b" to false), sent)
        assertTrue(q.all().isEmpty())
        assertEquals(1, sentSome)
    }

    @Test fun aWaitOverAnHourIsSaidInHours() {
        wait = 3 * 3_600_000L
        make().add("a", true, say = true)
        assertEquals(listOf<Long?>(3L), told)
    }

    @Test fun keptAcrossARestart() {
        wait = 10_000
        make().add("a", true, say = false)
        val again = make()
        assertEquals(true, again.pending("a"))
        assertNull(again.pending("b"))
    }

    @Test fun anotherWaitKeepsTheRestAndTriesAgain() {
        wait = 0
        val q = make()
        prefs.edit().putString(LikeQueue.PREF, """{"a":true,"b":true,"c":false}""").commit()
        refuse = { if (it == "b") 429 else null }
        q.flush()
        assertEquals(listOf("a" to true), sent)
        assertEquals(mapOf("b" to true, "c" to false), q.all())
        assertEquals(1, timers.size)
        refuse = { null }
        fire()
        assertTrue(q.all().isEmpty())
    }

    @Test fun aLikeChangedWhileSendingStaysWaiting() {
        val q = make()
        prefs.edit().putString(LikeQueue.PREF, """{"a":true}""").commit()
        refuse = { prefs.edit().putString(LikeQueue.PREF, """{"a":false}""").commit(); null }
        q.flush()
        assertEquals(false, q.pending("a"))
    }

    @Test fun anotherRefusalDropsThatOneOnly() {
        // (old flushLikes: only 429 stops the round; a song refused otherwise (after the /me/tracks try, inside send) stays kept for the next round)
        val q = make()
        prefs.edit().putString(LikeQueue.PREF, """{"a":true,"b":true}""").commit()
        refuse = { if (it == "a") 400 else null }
        q.flush()
        assertEquals(listOf("b" to true), sent)
        assertEquals(mapOf("a" to true), q.all())
    }
}
