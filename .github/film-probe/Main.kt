import android.graphics.*
import com.oneuibook.siren.next.art.*
import com.oneuibook.siren.next.share.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

/** A quiet 440 Hz, a loud 2 kHz from 1.0 s to 1.2 s, soft at both ends. */
internal fun tone(rate: Int, s: Double): FilmSound {
    val n = (rate * s).toInt(); val b = ByteBuffer.allocate(n * 4).order(ByteOrder.LITTLE_ENDIAN)
    for (i in 0 until n) {
        val t = i / rate.toDouble()
        val v = (sin(2 * PI * 440 * t) * 3000 + if (t in 1.0..1.2) sin(2 * PI * 2000 * t) * 20000 else 0.0) * min(1.0, min(t / 0.3, (s - t) / 1.0))
        b.putShort(v.toInt().toShort()); b.putShort(v.toInt().toShort())
    }
    return FilmSound(Stretch(0, (s * 1000).toLong()), rate, b.array())
}

fun main() {
    try { @Suppress("DEPRECATION") android.os.Looper.prepareMainLooper() } catch (_: Throwable) {}
    val d = "/data/local/tmp/"
    fun run(name: String, go: (File) -> ShareVideo.Made) = try {
        val f = File(d + "p_$name.mp4"); val t = System.nanoTime(); val m = go(f)
        println("FILM $name -> ${m.w} x ${m.h} ${m.codec} ${(System.nanoTime() - t) / 1000000} ms ${f.length()} bytes")
    } catch (e: Throwable) { println("FILM $name FAILED"); e.printStackTrace(System.out) }
    val tall = Clip(File(d + "tall.mp4"), 720, 1280, null)
    val place = RectF(0f, 0f, 1080f, 1920f)
    run("drawn48") { ShareVideo.write(it, ShareMotion(ShareCard.Plan(1398), 6.2f), tone(48_000, 6.2)) { } }
    run("drawn44") { ShareVideo.write(it, ShareMotion(ShareCard.Plan(1398), 30f), tone(44_100, 30.0)) { } }
    run("drawn22") { ShareVideo.write(it, ShareMotion(ShareCard.Plan(1398), 4f), tone(22_050, 4.0)) { } }
    run("silent") { ShareVideo.write(it, ShareMotion(ShareCard.Plan(1398), 4f)) { } }
    run("lines") { ShareVideo.write(it, tall, ShareMotion(ShareCard.Plan(1920), 14f, place), tone(48_000, 14.0)) { } }
    run("linessilent") { ShareVideo.write(it, tall, ShareMotion(ShareCard.Plan(1350), 9f, RectF(0f, -285f, 1080f, 1635f))) { } }
    run("song") { val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); Canvas(b).drawRect(0f, 1500f, 1080f, 1920f, Paint().apply { color = 0xB0000000.toInt() }); ShareVideo.write(it, tall, ShareCard.Over(b, place), tone(48_000, 30.0)) { } }
    run("minute") { ShareVideo.write(it, tall, ShareMotion(ShareCard.Plan(1920), 60f, place), tone(48_000, 60.0)) { } }
    try { ShareVideo.write(File(d + "stop.mp4"), tall, ShareMotion(ShareCard.Plan(1920), 14f, place), tone(48_000, 14.0)) { if (it > 0.3f) throw java.util.concurrent.CancellationException("stop") }; println("FILM not stopped") } catch (e: Throwable) { println("FILM stop: $e") }
    System.exit(0)
}
// round 2: the sound without what the encoder begins with
