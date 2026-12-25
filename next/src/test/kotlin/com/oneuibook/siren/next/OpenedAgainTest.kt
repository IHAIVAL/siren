package com.oneuibook.siren.next

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import com.oneuibook.siren.next.browse.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The audit's APPSHELL-2: a file or a "play …" that opened Siren once is not done again when Android makes the window anew or
 * it is opened from the recent apps, each of which brings the intent it was first opened with.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OpenedAgainTest {
    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private fun ask(words: String) = Intent(app, MainActivity::class.java).setAction(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).putExtra(SearchManager.QUERY, words)
    private val tab get() = app.browse.tab
    @After fun back() { app.browse.select(Tab.HOME) }

    @Test fun whatOpenedItIsDoneOnce() {
        app.browse.select(Tab.HOME)
        val first = Robolectric.buildActivity(MainActivity::class.java, ask("yoasobi idol")).create()
        assertEquals(Tab.SEARCH to "yoasobi idol", tab to app.browse.search.committed)
        app.browse.select(Tab.HOME)
        first.destroy()
        // (turned to another language, say, or put away for memory: the state comes along)
        val again = Robolectric.buildActivity(MainActivity::class.java, ask("yoasobi idol")).create(Bundle())
        assertEquals("made anew", Tab.HOME, tab)
        // (what is asked of it now is done)
        again.newIntent(ask("ado new genesis"))
        assertEquals(Tab.SEARCH to "ado new genesis", tab to app.browse.search.committed)
        again.destroy()
        app.browse.select(Tab.HOME)
        val recent = Robolectric.buildActivity(MainActivity::class.java, ask("yoasobi idol").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)).create()
        assertEquals("from the recent apps", Tab.HOME, tab)
        recent.destroy()
    }
}
