package com.oneuibook.siren.next.ci

import android.os.SystemClock
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.local.PipeVoice
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.soloist.Announce
import com.oneuibook.siren.next.spotify.soloist.LinuxRuntime
import com.oneuibook.siren.next.spotify.soloist.PhoneFetch
import com.oneuibook.siren.next.spotify.soloist.PhoneSoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist.Step
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.Socket
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream

/**
 * Spotify's lossless player on the emulator, from the press that fetches it to the sound at the output
 * (.github/soloist-runtime/device.sh). In Soloist's place runs our own program (soloist-runtime/native/test/fake_soloist.c), out of the APK:
 * only the emulator checks' build holds it, and in every other one there is nothing to run here. Spotify is asked for nothing.
 */
internal object CiSoloist {
    private const val NAME = "Siren CI"
    private const val KEY = "k3y-0f-the-emulator"

    /** Waits for each step; [say] gets a line for it, and "checked ok" when all of them went well. */
    fun run(app: SirenApp, say: (String) -> Unit) {
        val fake = File(app.applicationInfo.nativeLibraryDir, "libsoloistfake.so")
        if (!Ci.on || !fake.isFile) return say("checked nothing: no stand-in in this build")
        fun <T> main(f: () -> T): T = CompletableFuture<T>().also { r -> app.main.post { r.complete(f()) } }.get(10, TimeUnit.SECONDS)

        val linux = LinuxRuntime(app, "soloist-ci")
        val file = packed(fake.readBytes())
        val announce = Announce.on(app)
        var place: Announce.Place? = null
        val host = PhoneSoloist(app, { NAME }, linux, PhoneFetch { PhoneFetch.Answer(200, null, file.size.toLong(), file.inputStream()) }) { p ->
            place = p
            val told = announce(p)
            AutoCloseable { place = null; told.close() }
        }
        val soloist = SpotifySoloist(host, { listOf(Device("web", NAME, "Computer"), Device("fake", NAME, "Speaker")) }, { true }, { ms, f -> app.main.postDelayed(f, ms) })
        fun step(what: String, seconds: Int, there: () -> Boolean) {
            val from = SystemClock.elapsedRealtime()
            while (!main(there)) {
                if (SystemClock.elapsedRealtime() - from > seconds * 1000) throw IllegalStateException("$what: ${soloist.step} ${soloist.trouble ?: soloist.refused?.second}; ${host.report()}")
                Thread.sleep(50)
            }
            say("$what ok ${SystemClock.elapsedRealtime() - from} ms")
        }
        val well = runCatching {
            main { soloist.load(true) {} }
            step("begun", 10) { soloist.step == Step.NO_FILE }
            main { soloist.fetch() }
            step("fetched", 60) { soloist.step == Step.NO_KEY && soloist.job == null }
            main { soloist.saveKey(KEY) }
            step("started", 60) { soloist.step == Step.PAIRING }
            step("announced", 15) { place != null && "announced: yes" in host.report() }
            // (as Spotify's app does when this phone is picked there)
            val p = main { place!! }
            Socket(InetAddress.getByName("127.0.0.1"), p.port).use { s ->
                s.getOutputStream().write("GET ${p.path}?action=getInfo HTTP/1.1\r\nHost: phone\r\n\r\n".toByteArray())
                s.getInputStream().readBytes()
            }
            step("paired", 30) { soloist.step == Step.READY && place == null }
            step("heard", 30) { PipeVoice.plays.value && (host.heardMs ?: 0) > 2000 }
            step("its quality", 10) { soloist.quality?.lossless == true }
            say(host.report())
            main { soloist.turn(false) }
            step("ended", 20) { !File(linux.data, "soloist.pid").exists() && PipeVoice.now?.came() == null }
            main { soloist.erase() }
            step("erased", 20) { soloist.job == null && !linux.data.exists() && !host.hasProgram }
        }.onFailure { say("failed ${it.message}") }.isSuccess
        main { soloist.close() }
        linux.eraseAll()
        say("checked ${if (well) "ok" else "failed"}")
    }

    /** As Spotify packs its file. */
    private fun packed(program: ByteArray): ByteArray {
        val h = ByteArray(512)
        fun put(at: Int, s: String) = s.toByteArray().copyInto(h, at)
        put(0, "soloist"); put(100, "0000755\u0000"); put(124, "%011o\u0000".format(program.size)); put(156, "0"); put(257, "ustar\u000000"); put(148, "        ")
        put(148, "%06o\u0000 ".format(h.sumOf { it.toInt() and 255 }))
        return ByteArrayOutputStream().also { z -> GZIPOutputStream(z).use { it.write(h); it.write(program); it.write(ByteArray(1024 + (512 - program.size % 512) % 512)) } }.toByteArray()
    }
}
