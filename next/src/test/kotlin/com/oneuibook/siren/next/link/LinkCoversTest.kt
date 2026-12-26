package com.oneuibook.siren.next.link

import android.graphics.Bitmap
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CropMath
import com.oneuibook.siren.next.art.MyMotionStore
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** C7: the whole app tells the other devices of a cover given here, and takes one from them ([LinkShare], no network). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LinkCoversTest {
    private val app get() = RuntimeEnvironment.getApplication() as SirenApp

    @Test fun aCoverGivenHereIsToldAndOneTakenOffThereGoes() {
        val a = app
        val t = Track(TrackId.of(Source.SPOTIFY, "abc"), "Lemon", "米津玄師", "STRAY SHEEP", 255_000)
        val others = OldSirens(a)
        val tab = others.device("bbbbbbbb2", "탭 S10+", "TABLET")
        val docs = HashMap<String, JSONObject>()
        tab.sync = { kind, o -> if (kind == "doc" && o.getString("n").startsWith("mc_")) JSONObject(LinkShare.unpack(o.getString("z"))!!).let { docs[it.getString("key")] = it } }
        fun until(what: String, is_: () -> Boolean) {
            val end = System.nanoTime() + 20_000_000_000
            while (!is_()) {
                assertTrue("never: $what", System.nanoTime() < end)
                a.link.core.work(); others.pump(); Thread.sleep(5)
            }
        }
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val st = a.myMotion.stagePhoto { png.inputStream() }
        assertEquals(MyMotionStore.Put.OK, a.myMotion.putPhotoSong(t, st.src!!, CropMath.fit(st.w, st.h, 1f)))
        until("both of the song's keys told") { docs.size == 2 }
        val key = "t:" + t.id.value
        assertEquals(st.src, docs.getValue(key).getJSONObject("given").getJSONObject("photo").getString("src"))
        assertEquals(setOf(key, MyMotionStore.Keys.name(t)), docs.keys)
        // taken off there, a little later
        for ((k, d) in docs) {
            val off = JSONObject().put("key", k).put("at", d.getLong("at") + 1).put("pictures", org.json.JSONArray())
            tab.hub.send(others.me, "doc", JSONObject().put("n", nameOf(k)).put("z", LinkShare.pack(off.toString())))
        }
        until("taken off here") { a.myMotion.coverKey(t) == null }
        until("both keys") { a.myMotion.list().isEmpty() }
        assertNull(a.myMotion.coverKey(t))
        assertEquals("탭 S10+", a.share.status.value.from)
    }

    private fun nameOf(key: String) = "mc_" + java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)
}
