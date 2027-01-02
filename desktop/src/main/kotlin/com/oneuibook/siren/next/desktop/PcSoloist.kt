package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.soloist.SoloistHost
import com.oneuibook.siren.next.spotify.soloist.SoloistText
import com.oneuibook.siren.next.spotify.soloist.SoloistTimes
import com.oneuibook.siren.next.spotify.soloist.SoloistTrouble
import com.oneuibook.siren.next.spotify.soloist.SpotifySoloist
import java.io.File

/** [SpotifySoloist] on this PC (docs/SOLOIST_PLAN.md): the rules are the phone's too, the program is [files]'. */
class PcSoloist(
    private val files: SoloistFiles,
    devices: () -> List<Device>,
    signedIn: () -> Boolean,
    later: (ms: Long, () -> Unit) -> Unit,
    times: SoloistTimes = SoloistTimes(),
    lastId: Kept = object : Kept { override var id = "" },
    /** What the check of 0.6.1 to 0.7.1 left. */
    old: File? = null,
) : SpotifySoloist(PcSoloistHost(files, old), devices, signedIn, later, times, lastId) {
    /** The zip that the user picked: looked at while the player plays on, and taken as soon as that is quiet. */
    fun take(zip: File) = take(Job.FILE) { files.take(zip) }

    /** For the report. */
    val programs: SoloistFiles.Programs? get() = files.programs
}

/** This PC's side of it: the user's program under [files], its socket on this computer, and its level in Windows' mixer. Its sound is not touched. */
private class PcSoloistHost(private val files: SoloistFiles, private val old: File?) : SoloistHost {
    // (its switch is on the PC line, h2ucww; until that is merged nothing here turns it on)
    @Volatile override var leveled = false
    override val connectName: String get() = Pc.connectName
    override val hasProgram: Boolean get() = files.program != null
    override val hasNew: Boolean get() = files.hasNew
    override val hasKey: Boolean get() = files.hasKey
    @Volatile override var leveled = false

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
        val p = files.play(connectName, leveled)
        return Player(p, files.windows.volume((listOf(p.process.toHandle()) + p.process.descendants().toList()).map { it.pid() }))
    }

    override fun pair(): SoloistHost.Program = files.pair(connectName)

    private inner class Player(private val program: SoloistFiles.Program, private val volume: SoloistWindows.Volume) : SoloistHost.Player, SoloistHost.Program by program {
        override fun socket(said: (String) -> Unit, gone: () -> Unit): SoloistHost.Socket? = files.port()?.let { SoloistSocket.open(it, said, gone) }
        override fun level(k: Float) = volume.set(k)
        override fun watch(on: Boolean) = volume.watch(on)
        override fun close() { program.close(); volume.close() }
    }
}
