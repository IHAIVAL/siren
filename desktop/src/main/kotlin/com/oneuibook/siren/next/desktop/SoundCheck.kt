package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.core.ffi.WavFile
import com.oneuibook.siren.next.core.ffi.writeTestWav
import com.oneuibook.siren.next.desktop.ffi.OutputStats
import com.oneuibook.siren.next.desktop.ffi.SoundOutput
import java.nio.file.Files
import kotlin.concurrent.thread

/**
 * PC0 ①: the core's sound out of this PC. The core makes the song and hands over its PCM (`WavFile.read`), Windows' output
 * takes it: the split the plan decided for Android too (docs/RUST_PC_PLAN.md §11, question 6).
 */
class SoundCheck {
    var stats by mutableStateOf<OutputStats?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    /** Outputs opened again after one went away or another became the default. */
    var reopened by mutableStateOf(0)
        private set
    /** Every output played on, in order. */
    val devices = java.util.concurrent.CopyOnWriteArrayList<String>()

    fun play() {
        if (playing) return
        playing = true
        error = null
        reopened = 0
        devices.clear()
        thread(name = "siren-sound", isDaemon = true) {
            runCatching(::feed).onFailure { error = it.message ?: it.toString() }
            playing = false
        }
    }

    fun stop() { playing = false }

    private fun feed() {
        val file = Files.createTempFile("siren", ".wav")
        val wav = try {
            writeTestWav(file.toString())
            WavFile.open(file.toString())
        } finally {
            Files.deleteIfExists(file)
        }
        wav.use {
            val info = wav.info()
            val frameBytes = info.channels.toInt() * 2
            val step = info.sampleRate / 50u
            // the song's frame the current output began with
            var from = 0uL
            while (playing) {
                val out = open(info.sampleRate, info.channels.toUShort()) ?: return
                out.use {
                    var at = from
                    var shown = 0L
                    while (playing) {
                        val took = out.write(wav.read(at, step)).toInt() / frameBytes
                        at += took.toULong()
                        if (took < step.toInt()) Thread.sleep(10)
                        val now = System.nanoTime()
                        if (now - shown > 100_000_000) {
                            shown = now
                            val s = out.stats()
                            stats = s
                            if (s.lost) {
                                from += s.framesPlayed
                                reopened++
                                break
                            }
                        }
                    }
                }
            }
        }
    }

    /** The default output; after one went away the next may take a moment to be there. */
    private fun open(rate: UInt, channels: UShort): SoundOutput? {
        var last: Throwable? = null
        repeat(if (reopened == 0) 1 else 20) {
            try {
                return SoundOutput.open(rate, channels).also { devices += it.stats().device }
            } catch (e: com.oneuibook.siren.next.desktop.ffi.DesktopException) {
                last = e
                Thread.sleep(250)
            }
            if (!playing) return null
        }
        error = last?.message
        return null
    }
}
