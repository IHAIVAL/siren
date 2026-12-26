package com.oneuibook.siren.next.local

import android.content.Context
import android.database.MatrixCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A device with thousands of songs (audit group 5): what is asked for song by song is not laid out anew each time. */
@RunWith(RobolectricTestRunner::class)
class ManySongsTest {
    private val app = RuntimeEnvironment.getApplication() as Context
    private var n = 0
    private val library = PhoneLibrary(app, { it.run() }, app.getSharedPreferences("many_songs_test", Context.MODE_PRIVATE), permitted = { true }, rows = {
        MatrixCursor(PhoneLibrary.COLUMNS).apply { for (i in 1..n) addRow(arrayOf<Any?>(i.toLong(), "Song $i", "Artist ${i % 300}", "Album ${i % 900}", (i % 900).toLong(), 200_000L, i.toLong(), 1, null)) }
    })

    /** The queue asks for some fifty songs at a tap, one by one, on the main thread (audit PLAY-3). */
    @Test fun theSongsAreLaidOutByIdOnceUntilTheyChange() {
        n = 3; library.load()
        val was = library.byId()
        assertEquals(setOf("local:1", "local:2", "local:3"), was.keys)
        assertSame("asked again, the same one", was, library.byId())
        n = 4; library.reload()
        assertNotSame("the songs changed", was, library.byId())
        assertEquals("Song 4", library.byId()["local:4"]?.title)
        assertEquals(library.songs.associateBy { it.trackId.value }, library.byId())
        for (many in listOf(5_000, 10_000)) {
            n = many; library.reload()
            val ms = (1..5).map { val t = System.nanoTime(); repeat(52) { library.byId()["local:$it"] }; (System.nanoTime() - t) / 1e6 }
            println("MEASURE PLAY-3 $many songs, 52 asked for at a tap: first %.2f ms, then %.2f ms".format(ms[0], ms.drop(1).average()))
        }
    }
}
