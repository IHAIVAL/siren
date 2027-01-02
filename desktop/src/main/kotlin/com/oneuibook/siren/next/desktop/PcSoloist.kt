package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.soloist.SoloistHost
import com.oneuibook.siren.next.spotify.soloist.SoloistText
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import java.io.File

/** [SpotifySoloist] on this PC (docs/SOLOIST_PLAN.md): the rules are the phone's too, the program is [files]'. */
class PcSoloist private constructor(
    private val files: SoloistFiles,
    private val host: PcSoloistHost,
    devices: () -> List<Device>,
    signedIn: () -> Boolean,
    later: (ms: Long, () -> Unit) -> Unit,
    times: SoloistTimes,
    lastId: Kept,
) : SpotifySoloist(host, devices, signedIn, later, times, lastId) {
    /** [old]: what the check of 0.6.1 to 0.7.1 left. */
    constructor(files: SoloistFiles, devices: () -> List<Device>, signedIn: () -> Boolean, later: (ms: Long, () -> Unit) -> Unit, times: SoloistTimes = SoloistTimes(),
                lastId: Kept = object : Kept { override var id = "" }, old: File? = null) : this(files, PcSoloistHost(files, old), devices, signedIn, later, times, lastId)

    /** Soloist did not start with [output] and sounds where Windows plays. */
    val outputRefused: Boolean get() = host.output != null && host.output == host.refused

    /**
     * It sounds on [output] (Windows' endpoint ID; null: where Windows plays) from here on. Soloist takes that only as it starts, so
     * one that runs begins anew: true. [again]: the user picked it just now, also one it did not start with before.
     */
    fun output(output: String?, again: Boolean = false): Boolean {
        if (output == host.output && !(again && outputRefused)) return false
        // (refused, it sounds where Windows plays already)
        val now = if (outputRefused) null else host.output
        host.output = output
        host.refused = null
        return output != now && anew()
    }

    /** Spotify evens out the loudness of what it plays ([even]). */
    val evened: Boolean get() = host.leveled

    /** The zip that the user picked: looked at while the player plays on, and taken as soon as that is quiet. */
    fun take(zip: File) = take(Job.FILE) { files.take(zip) }

    /** For the report. */
    val programs: SoloistFiles.Programs? get() = files.programs
}

/** This PC's side of it: the user's program under [files], its socket on this computer, and its level in Windows' mixer. Its sound is not touched. */
private class PcSoloistHost(private val files: SoloistFiles, private val old: File?) : SoloistHost {
    @Volatile var output: String? = null
    @Volatile override var leveled = false
    /** The output it was started with and ended at once: what Soloist does with one it cannot open is not documented. The next start is without it. */
    var refused by mutableStateOf<String?>(null)

    override val connectName: String get() = Pc.connectName
    override val hasProgram: Boolean get() = files.program != null
    override val hasNew: Boolean get() = files.hasNew
    override val hasKey: Boolean get() = files.hasKey

    override fun begin() { old?.let(files::takeOver); files.dropFetched() }

    override fun fetch() = object : SoloistHost.Fetching {
        private val going = files.fetch.Going()
        override fun run(said: (Float) -> Unit) = files.fetch(going, said)
        override fun stop() = going.stop()
    }

    override fun takeFetched(): SoloistTrouble? = files.takeFetched()
    override fun dropFetched() = files.dropFetched()
    override fun swap(): Boolean = files.swap()
    override fun version(): SoloistText.Version? = files.version()
    override fun saveKey(key: ByteArray): SoloistTrouble? = files.saveKey(key)
    override fun erase(): Boolean = files.erase()

    override fun play(): SoloistHost.Player {
        files.count()
        val to = output?.takeIf { it != refused }
        val p = files.play(connectName, to, leveled)
        return Player(p, to, files.windows.volume((listOf(p.process.toHandle()) + p.process.descendants().toList()).map { it.pid() }))
    }

    override fun pair(): SoloistHost.Program = files.pair(connectName)

    private inner class Player(private val program: SoloistFiles.Program, private val to: String?, private val volume: SoloistWindows.Volume) : SoloistHost.Player, SoloistHost.Program by program {
        private val began = System.nanoTime()
        /** Siren ends it. */
        @Volatile private var ending = false

        override fun drain(): Int {
            val exit = program.drain()
            // (without one too: it was not the output's doing, and that is tried once more)
            if (!ending && exit != SoloistText.OLD && System.nanoTime() - began < AT_ONCE_NS) refused = to
            return exit
        }
        override fun stop() { ending = true; program.stop() }
        override fun socket(said: (String) -> Unit, gone: () -> Unit): SoloistHost.Socket? = files.port()?.let { SoloistSocket.open(it, said, gone) }
        override fun level(k: Float) = volume.set(k)
        override fun watch(on: Boolean) = volume.watch(on)
        override fun close() { ending = true; program.close(); volume.close() }
    }

    private companion object { const val AT_ONCE_NS = 10_000_000_000 }
}
