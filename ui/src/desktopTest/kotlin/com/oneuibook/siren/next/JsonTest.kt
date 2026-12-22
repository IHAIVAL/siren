package com.oneuibook.siren.next

import com.oneuibook.siren.next.browse.Items
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The PC's org.json answers as Android's does (src/desktopMain/kotlin/org/json). */
class JsonTest {
    @Test fun readsAndWritesWhatItRead() {
        val t = """{"a":1,"b":[true,null,"x\/y\n\u00e9"],"c":{"d":1.5,"e":10000000000}}"""
        val o = JSONObject(t)
        assertEquals(1, o.getInt("a"))
        assertEquals("x/y\né", o.getJSONArray("b").getString(2))
        assertTrue(o.getJSONArray("b").isNull(1))
        assertEquals(10000000000L, o.getJSONObject("c").getLong("e"))
        assertEquals("""{"a":1,"b":[true,null,"x\/y\né"],"c":{"d":1.5,"e":10000000000}}""", o.toString())
    }

    @Test fun missingAndNullAnswerAsAndroid() {
        val o = JSONObject("""{"n":null,"s":"12","t":"true","f":2.9}""")
        assertEquals("", o.optString("none"))
        assertEquals("null", o.optString("n"))
        assertTrue(o.isNull("n")); assertTrue(o.isNull("none")); assertTrue(o.has("n"))
        assertEquals(12, o.optInt("s")); assertTrue(o.optBoolean("t")); assertEquals(2, o.optInt("f"))
        assertNull(o.optJSONObject("s"))
        assertThrows(JSONException::class.java) { o.getInt("none") }
        assertFalse(JSONObject().put("a", 1).put("a", null as Any?).has("a"))
    }

    @Test fun wholeNumbersLoseTheirPoint() {
        assertEquals("""{"a":3,"b":0.5}""", JSONObject().put("a", 3.0).put("b", 0.5).toString())
        assertEquals("[1,2]", JSONArray(listOf(1, 2)).toString())
    }

    @Test fun brokenTextThrows() {
        for (t in listOf("", "{", "[1", """{"a" 1}""", "3")) assertThrows(t, JSONException::class.java) { JSONObject(t) }
        assertThrows(JSONException::class.java) { JSONArray("{}") }
    }

    @Test fun aSpotifyAlbumIsRead() {
        val it = Items.item(JSONObject("""{"type":"album","id":"x1","name":"再会","total_tracks":5,"release_date":"2024-05",
            "artists":[{"name":"Vaundy","uri":"spotify:artist:v"}],"images":[{"url":"https://i/640","width":640},{"url":"https://i/300","width":300}]}"""))!!
        assertEquals("再会", it.title); assertEquals("Vaundy", it.subtitle); assertEquals(5, it.count)
        assertEquals("https://i/300", it.image); assertEquals("https://i/640", it.bigImage); assertEquals("spotify:album:x1", it.uri)
    }
}
