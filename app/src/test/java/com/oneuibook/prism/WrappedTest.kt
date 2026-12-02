package com.oneuibook.prism

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration
import java.util.Calendar

/** The Spotify Wrapped card on Home (user 2026-12-02 "랩드 보고싶어", "랩드 카드 리캡자리에 넣고 디자인 좀 꽉 채워서"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class WrappedTest {
    private fun day(y: Int, m: Int, d: Int): Calendar = Calendar.getInstance().apply { clear(); set(y, m, d, 12, 0) }

    @After fun reset() {
        Wrapped.today = { Calendar.getInstance() }
        Spotify.fixtures = null
    }

    @Test fun seasonIsDecemberAndTheFirstWeekOfJanuary() {
        assertTrue(Wrapped.inSeason(day(2026, Calendar.DECEMBER, 1)))
        assertTrue(Wrapped.inSeason(day(2026, Calendar.DECEMBER, 31)))
        assertTrue(Wrapped.inSeason(day(2027, Calendar.JANUARY, 7)))
        assertFalse(Wrapped.inSeason(day(2027, Calendar.JANUARY, 8)))
        assertFalse(Wrapped.inSeason(day(2026, Calendar.NOVEMBER, 30)))
        assertFalse(Wrapped.inSeason(day(2026, Calendar.JUNE, 15)))
        assertEquals(2026, Wrapped.year(day(2026, Calendar.DECEMBER, 2)))
        assertEquals(2026, Wrapped.year(day(2027, Calendar.JANUARY, 3)))
    }

    @Test fun onlySpotifysSitesOpenInside() {
        assertTrue(Wrapped.allowedInside(Uri.parse(Wrapped.URL)))
        assertTrue(Wrapped.allowedInside(Uri.parse("https://accounts.spotify.com/login")))
        assertFalse(Wrapped.allowedInside(Uri.parse("http://www.spotify.com/wrapped/")))
        assertFalse(Wrapped.allowedInside(Uri.parse("https://evil.example/spotify.com")))
        assertFalse(Wrapped.allowedInside(Uri.parse("spotify:wrapped")))
    }

    private fun idle(ms: Long) {
        var t = 0L
        while (t < ms) { Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)); t += 16 }
    }

    private fun texts(v: View, out: MutableList<String> = ArrayList()): List<String> {
        if (v is TextView && v.isShown) out.add(v.text.toString())
        if (v is ViewGroup) for (i in 0 until v.childCount) texts(v.getChildAt(i), out)
        return out
    }

    private fun home(cal: Calendar): Pair<MainActivity, List<String>> {
        Wrapped.today = { cal }
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().putString("refresh_token", "test").putString("client_id", "abc").commit()
        Spotify.fixtures = java.util.function.Function { req ->
            if (req.startsWith("GET /me/top/artists")) {
                val a = JSONArray()
                for (i in 0 until 3) a.put(JSONObject().put("type", "artist").put("id", "a$i").put("name", "Artist $i")
                    .put("images", JSONArray().put(JSONObject().put("url", "https://i.scdn.co/image/a$i").put("width", 300).put("height", 300))))
                JSONObject().put("items", a)
            } else null
        }
        RuntimeEnvironment.setQualifiers("en-w393dp-h852dp-xxhdpi")
        val a = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).setup().visible().get()
        repeat(30) { idle(50); Thread.sleep(15) }
        return Pair(a, texts(a.currentPage()))
    }

    @Test fun wrappedCardTakesTheRecapsPlaceInTheSeason() {
        val (a, t) = home(day(2026, Calendar.DECEMBER, 2))
        assertTrue(t.toString(), t.contains(a.getString(R.string.wrapped_label)))
        assertTrue(t.contains("2026"))
        // (user 2026-12-03 "랩드 맨 위에 홈이랑 계정사이에": a pill in the title's row, "Wrapped 2026", no subtitle)
        assertFalse(t.contains(a.getString(R.string.recap_spotify)))
        assertTrue(a.currentPage().findViewWithTag<View>("wrapped_card") != null)
    }

    @Test fun recapIsBackOutsideTheSeason() {
        val (a, t) = home(day(2026, Calendar.JUNE, 15))
        assertFalse(t.toString(), t.contains(a.getString(R.string.wrapped_label)))
        assertTrue(t.contains(a.getString(R.string.recap_spotify)))
    }
}
