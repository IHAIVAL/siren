package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmKeep
import java.awt.EventQueue
import java.io.File
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The audit's SEARCH-3 in the PC's window: a mood picked on YouTube Music's home is still that mood's page, with all the moods, after another place. */
class PcMoodsTest : PcWindowRig() {
    private val moods = java.util.concurrent.CopyOnWriteArrayList<String>()
    private fun ui(job: () -> Unit) = EventQueue.invokeAndWait(job)
    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 15_000_000_000L
        while (!there()) { check(System.nanoTime() < end) { "no $what, asked $moods" }; shot("moods_waiting", 0.2f) }
    }

    @After fun signOut() { YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmHome.askAgain() }

    @Test fun `a mood picked is there again after another place, with a way back to all`() {
        songs()
        signIn()
        val home = File("../next/src/test/resources/ytm/feed_home_signedin.json").readText()
        Ytm.http = Http { _, _, _, body ->
            val o = JSONObject(body ?: "{}")
            if (o.optString("browseId") != "FEmusic_home") HttpResponse(404, """{"error":{"code":404}}""")
            else { moods += o.optString("params"); HttpResponse(200, home) }
        }
        YtmKeep.use(File(dir, "rig"))
        ui {
            check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
            app.browse.pickSource(Source.YTM)
            app.browse.select(Tab.HOME)
        }
        until("moods") { findAll(words = "운동").isNotEmpty() }
        press(words = "운동")
        until("page of the mood") { moods.lastOrNull() == "P_WORKOUT" }
        shot("moods_picked")
        ui { app.browse.select(Tab.LIBRARY) }
        shot("moods_library")
        moods.clear()
        ui { app.browse.select(Tab.HOME) }
        shot("moods_back", 2f)
        assertEquals("the row of moods", listOf(1, 1, 1), listOf("팟캐스트", "운동", "휴식").map { findAll(words = it).size })
        assertTrue("the mood's page, not all of home: $moods", moods.isNotEmpty() && moods.all { it == "P_WORKOUT" })
        press(words = "전체")
        until("page of all of home") { moods.last().isEmpty() }
    }
}
