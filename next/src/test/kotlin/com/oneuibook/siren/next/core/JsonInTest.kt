package com.oneuibook.siren.next.core

import android.util.JsonReader
import android.util.JsonToken
import com.oneuibook.siren.next.core.JsonIn.Kind
import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** [JsonIn] stands where Android's JsonReader did (12-25, for the PC): the same answers, and the same refusals. */
@RunWith(RobolectricTestRunner::class)
class JsonInTest {
    private fun android(s: String): List<String>? = runCatching {
        val r = JsonReader(StringReader(s))
        val out = ArrayList<String>()
        while (true) when (r.peek()) {
            JsonToken.BEGIN_OBJECT -> { r.beginObject(); out += "{" }
            JsonToken.END_OBJECT -> { r.endObject(); out += "}" }
            JsonToken.BEGIN_ARRAY -> { r.beginArray(); out += "[" }
            JsonToken.END_ARRAY -> { r.endArray(); out += "]" }
            JsonToken.NAME -> out += "name " + r.nextName()
            JsonToken.STRING -> out += "text " + r.nextString()
            JsonToken.NUMBER -> out += "number " + r.nextString()
            JsonToken.BOOLEAN -> out += "is " + r.nextBoolean()
            JsonToken.NULL -> { r.nextNull(); out += "null" }
            JsonToken.END_DOCUMENT -> return out
            else -> error("?")
        }
        @Suppress("UNREACHABLE_CODE") out
    }.getOrNull()

    private fun own(s: String): List<String>? = runCatching {
        val r = JsonIn(StringReader(s))
        val out = ArrayList<String>()
        while (true) when (r.peek()) {
            Kind.OBJECT -> { r.beginObject(); out += "{" }
            Kind.OBJECT_END -> { r.endObject(); out += "}" }
            Kind.ARRAY -> { r.beginArray(); out += "[" }
            Kind.ARRAY_END -> { r.endArray(); out += "]" }
            Kind.NAME -> out += "name " + r.nextName()
            Kind.STRING -> out += "text " + r.nextString()
            Kind.NUMBER -> out += "number " + r.nextString()
            Kind.BOOLEAN -> out += "is " + r.nextBoolean()
            Kind.NULL -> { r.nextNull(); out += "null" }
            Kind.END -> return out
        }
        @Suppress("UNREACHABLE_CODE") out
    }.getOrNull()

    @Test fun itAnswersAsAndroidsOwn() {
        val long = "가\\n\"\\\\ 𝄞".let { org.json.JSONObject.quote(it.repeat(5000)) }
        for (s in listOf("{}", "[]", " [ ] ", "\uFEFF{\"a\":1}", """{"a":{"b":[1,-2.5e3,0,"x"],"c":null},"d":true,"e":false}""", """["\u0041\ud83d\ude00\/\"\\\b\f\n\r\t"]""",
            "[1, 2 ,\n3]", "[$long,$long]", """{"":""}""", "[9223372036854775807,12345678901234567890]", """["\x"]""")) {
            val a = android(s)
            assertTrue(s.take(60), a != null)
            assertEquals(s.take(60), a, own(s))
        }
    }

    @Test fun whatIsNoJsonIsRefused() {
        for (s in listOf("", "hello", "[1,2", """{"a"}""", """{"a":}""", """{"a":1,}""", "[1]]", """{"a":"b""", """{a:1}""", "{'a':1}", "[1 2]", """{"a":1 "b":2}""", "[tru]")) {
            assertNull(s, android(s))
            assertNull(s, own(s))
        }
    }

    @Test fun whatIsPassedOverLeavesTheNextOneInPlace() {
        val r = JsonIn(StringReader("""{"a":{"x":[1,{"y":"]}"}]},"b":"text","n":"12","m":3.0,"k":[7],"z":5}"""))
        r.beginObject()
        r.nextName(); r.skipValue()
        assertEquals("b", r.nextName()); assertNull(r.longOrSkip())
        assertEquals("n", r.nextName()); assertEquals(12L, r.longOrSkip())
        assertEquals("m", r.nextName()); assertEquals(3L, r.longOrSkip())
        assertEquals("k", r.nextName()); assertNull(r.longOrSkip())
        assertEquals("z", r.nextName()); assertEquals(5L, r.longOrSkip())
        r.endObject()
        assertEquals(Kind.END, r.peek())
    }
}
