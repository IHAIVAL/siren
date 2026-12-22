package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Search speed plan R11: a picture whose row left before its turn is not fetched; the others come in the order asked. */
@RunWith(RobolectricTestRunner::class)
class ImagesQueueTest {
    private val fetch0 = Images.fetch
    private val hold = CountDownLatch(1)
    private val free = CountDownLatch(1)

    @After fun end() { hold.countDown(); free.countDown(); Images.fetch = fetch0; Images.clearMemory() }

    @Test fun aRowThatLeftIsNotFetched() {
        val png = ByteArrayOutputStream().also { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val busy = CountDownLatch(4)
        val fetched = Collections.synchronizedList(ArrayList<String>())
        fun url(n: String) = "https://i.scdn.co/image/queue_$n"
        Images.fetch = { u ->
            val n = u.substringAfter("queue_")
            // (the four at work: one is let go, so the rest are fetched by it alone, in their order)
            if (n.startsWith("busy")) { busy.countDown(); (if (n == "busy0") free else hold).await(20, TimeUnit.SECONDS) } else fetched += n
            png
        }
        val got = ArrayList<String>()
        fun ask(n: String, who: String = n) = Images.load(url(n), 160) { got += who }
        repeat(4) { ask("busy$it") }
        assertTrue(busy.await(10, TimeUnit.SECONDS))

        ask("a")
        val b = ask("b")
        val c1 = ask("c", "c1")
        ask("c", "c2")
        val d = ask("d")
        ask("e")
        listOf(b, c1, d).forEach { assertNotNull(it); Images.cancel(it!!) }
        // (scrolled back to: asked again, last in the queue)
        ask("b", "b2")
        free.countDown()
        val until = System.currentTimeMillis() + 10_000
        while ("b2" !in got && System.currentTimeMillis() < until) { Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
        assertEquals("fetched, in the order asked; not the one nobody waits for", listOf("a", "c", "e", "b"), fetched.toList())
        assertEquals(listOf("busy0", "a", "c2", "e", "b2"), got)
        // (one that has come: nothing to take back)
        Images.cancel(c1!!)
    }
}
