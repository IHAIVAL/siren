package io.github.ihaival.siren.soloistprobe

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** One time of Soloist being on, from its start to its end (docs/SOLOIST_PHONE_PLAN.md 10.4, steps 4 to 6). */
class Device(private val probe: Probe) {
    private val linux = probe.linux
    private val began = Report.clock()
    private val sound: Sound
    private val process: Process
    private val stopping = AtomicBoolean()
    val playing = Playing()
    /** What the user sees of how far it is. */
    @Volatile var stage = "켜는 중"; private set

    @Volatile var over = false; private set

    // what the report says of step 4
    @Volatile private var announced: String? = null
    @Volatile private var zeroConf = false
    @Volatile private var portFile = false
    @Volatile private var socket: String? = null
    @Volatile private var days: Int? = null
    @Volatile private var ended: Ended? = null
    private val ours = linkedSetOf<String>()
    private val soloists = linkedMapOf<String, Int>()
    private val calls = linkedMapOf<String, String>()

    @Volatile private var announce: Announce? = null
    @Volatile private var ws: Ws? = null
    @Volatile private var measure: Measure? = null
    @Volatile private var fallbackPort: Int? = null
    val measuring get() = measure != null

    private val net = probe.app.getSystemService(ConnectivityManager::class.java)
    private val onNet = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(n: Network, l: LinkProperties) { quietly { linux.nameServers() } }
    }

    // as any player: other music stops when this one starts, and this one stops for a call
    private val audio = probe.app.getSystemService(AudioManager::class.java)
    @Volatile private var hasFocus = false
    @Volatile private var pausedForOther = false
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener { change ->
            thread {
                when (change) {
                    AudioManager.AUDIOFOCUS_GAIN -> if (pausedForOther) { pausedForOther = false; quietly { ws?.command("play") } }
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        pausedForOther = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && playing.status == "playing"
                        hasFocus = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                        quietly { ws?.command("pause") }
                    }
                }
            }
        }.build()

    init {
        linux.prepare()
        val left = linux.endLeftOver()
        if (left) ours += "앞서 켜 둔 것을 끔"
        sound = Sound(linux.pipe)
        process = try {
            linux.start(linux.soloist, listOf("-n", NAME, "-D", linux.data.path, "-C", linux.cache.path, "-z", "300", "-w", "127.0.0.1:0",
                "-i", "100", "--volume-passthrough", "--volume-normalization", "off", "-v"), more = Variant.more)
        } catch (e: Exception) {
            sound.close()
            throw e
        }
        probe.markOn(true)
        net.registerDefaultNetworkCallback(onNet)
        val reader = thread(name = "soloist-says") { quietly { process.inputStream.bufferedReader().forEachLine(::line) } }
        process.outputStream.close()
        thread(name = "soloist-control") { quietly { control() } }
        thread(name = "soloist-watch") {
            while (!process.waitFor(2, TimeUnit.SECONDS)) write()
            ended = Ended(process.exitValue())
            reader.join(1500)
            close()
        }
    }

    fun names() = synchronized(playing) { playing.names.toSet() }

    private fun line(raw: String) {
        val p = Lines.plain(raw)
        Lines.zeroConf(p)?.let { (port, path) ->
            zeroConf = true
            announce(port, path)
            return
        }
        Lines.listens(p)?.let { fallbackPort = it; return }
        Lines.daysLeft(p)?.let { days = it }
        synchronized(ours) {
            Lines.ours(p)?.let { l ->
                val call = l.removePrefix("slr: pulse ").takeIf { l.startsWith("slr: pulse pa_") }
                if (call != null) calls[call.substringBefore(' ')] = call.substringAfter(' ') else if (ours.size < 60) ours += l
                return
            }
            Lines.soloists(p)?.let { l -> if (l in soloists || soloists.size < 30) soloists.merge(l, 1, Int::plus) }
        }
    }

    private fun announce(port: Int, path: String) {
        if (announce != null || stopping.get()) return
        announced = "청함"
        announce = Announce(probe.app, NAME, port, path) {
            announced = it
            if (stage == "켜는 중") stage = "켜짐. Spotify 앱의 기기 목록에서 $NAME 을 고르세요"
            probe.changed()
        }
    }

    /** Soloist's control port, as long as it lives. */
    private fun control() {
        val f = File(linux.data, "ws.port")
        while (!stopping.get() && process.isAlive) {
            val port = runCatching { f.readText().trim().toInt() }.getOrNull()
            if (port == null) {
                Thread.sleep(300)
                continue
            }
            portFile = true
            try {
                Ws(port).use { w ->
                    ws = w
                    socket = "붙음"
                    w.command("get_state")
                    while (true) heard(w.read() ?: break)
                }
                if (!stopping.get()) socket = "끊김"
            } catch (e: Exception) {
                socket = "못 붙음: ${e.javaClass.simpleName}"
            }
            ws = null
            if (!stopping.get()) Thread.sleep(1000)
        }
    }

    private fun heard(json: String) {
        synchronized(playing) { quietly { playing.take(json) } }
        sound.quality(playing.quality)
        playing.volume?.let { sound.volume = (it / 100f).coerceIn(0f, 1f) }
        if (playing.status == "playing" && !hasFocus) hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        stage = when {
            !playing.loggedIn -> stage
            playing.status == "playing" -> "재생 중"
            else -> "이어짐. Spotify 앱에서 곡을 트세요"
        }
        probe.changed()
    }

    // --- measuring --------------------------------------------------------------------------------------------------

    private val pid get() = runCatching { File(linux.data, "soloist.pid").readText().trim().toInt() }.getOrNull()
        ?: Regex("pid=(\\d+)").find(process.toString())?.groupValues?.get(1)?.toInt() ?: -1

    fun startMeasuring() {
        val m = Measure(probe.app, pid, { sound.gaps }, { sound.milliseconds })
        measure = m
        thread(name = "measure") {
            while (measure === m) {
                m.sample()
                probe.report.set(Step.MEASURE, m.report())
                Thread.sleep(Variant.SAMPLE_MS)
            }
        }
        probe.changed()
    }
    fun stopMeasuring() {
        measure?.let { m ->
            measure = null
            m.sample()
            probe.report.set(Step.MEASURE, m.report())
        }
        probe.changed()
    }

    // --- the report, and the end ------------------------------------------------------------------------------------

    private fun write() {
        val l = mutableListOf("$began 켬")
        ended?.let { l += "${Report.clock()} ${if (stopping.get()) "끔" else "스스로 끝남"}, $it" }
        l += "ZeroConf 줄 ${if (zeroConf) "있음" else "없음"}, 알림 ${announced ?: "안 함"}, 다른 기기에 열린 소켓 ${if (fallbackPort != null) "있음" else "없음"}"
        l += "ws.port ${if (portFile) "생김" else "없음"}, 조종 소켓 ${socket ?: "아직"}"
        days?.let { l += "남은 날 ${it}일" }
        synchronized(ours) {
            l += ours.toList()
            soloists.forEach { (s, n) -> l += "Soloist: $s${if (n > 1) " (${n}번)" else ""}" }
        }
        probe.report.set(Step.DEVICE, l)
        val p = synchronized(playing) { playing.counts() } + sound.report() + listOfNotNull(sound.route()?.let { "나가는 곳: $it" }, Outputs.usb(probe.app)) +
            synchronized(ours) { if (calls.isEmpty()) emptyList() else listOf("소리 대역 호출: " + calls.entries.joinToString(", ") { "${it.key.removePrefix("pa_")} ${it.value}" }) }
        probe.report.set(Step.PLAY, p)
        probe.changed()
    }

    /** Asks Soloist to end, and makes it after a few seconds. The rest follows when it is gone. */
    fun stop() {
        if (!stopping.compareAndSet(false, true)) return
        stage = "끄는 중"
        probe.changed()
        thread(name = "soloist-stop") {
            process.destroy()
            if (!process.waitFor(6, TimeUnit.SECONDS)) process.destroyForcibly()
        }
    }

    private fun close() {
        stopMeasuring()
        quietly { net.unregisterNetworkCallback(onNet) }
        audio.abandonAudioFocusRequest(focus)
        announce?.close()
        quietly { ws?.close() }
        sound.close()
        write()
        stopping.set(true)
        probe.markOn(false)
        over = true
        probe.deviceEnded(this)
    }

    companion object { const val NAME = "Siren Test" }
}
