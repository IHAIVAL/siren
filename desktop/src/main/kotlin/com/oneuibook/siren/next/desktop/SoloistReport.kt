package com.oneuibook.siren.next.desktop

import java.util.Locale

/** A tap of the user's on what they saw or heard. */
enum class SoloistAnswer { SHOWN, NOT_SHOWN, SMOOTH, STEPS, NO_CHANGE, SOUNDS, SILENT, SAME_LOUDNESS, LOUDNESS_MOVED }

/** How Soloist was started: as Siren would, with the output for itself, or leaving its loudness to Siren. */
enum class SoloistWay(val argument: String?) { NORMAL(null), EXCLUSIVE("--exclusive"), PASSTHROUGH("--volume-passthrough") }

/** One of Soloist's commands without a key: [exit] its code, or [refused] Windows' number for not starting it. */
data class SoloistSaid(val exit: Int? = null, val refused: Int? = null, val text: String = "")

/** One start of Soloist; times in ms from its start. */
data class SoloistStart(val way: SoloistWay, val refused: Int? = null, val exit: Int? = null, val lines: Int = 0, val portMs: Long? = null, val answeredMs: Long? = null,
    /** It was signed in by itself when it first answered. */
    val signedInAtOnce: Boolean = false, val pairedMs: Long? = null, val unheld: Boolean = false, val formats: List<String> = emptyList())

data class SoloistQuality(val atMs: Long, val tier: String?, val bits: Int?)

enum class SoloistEnd { STOPPED, WENT_ON, STILL_PLAYING }

data class SoloistWebApi(val listCode: Int? = null, val found: Boolean = false, val type: String? = null, val volume: Boolean? = null, val playCode: Int? = null, val soundedMs: Long? = null, val end: SoloistEnd? = null)

/** Windows' mixer or Soloist's own volume taken down and up. [sounds]: what Windows knew of it. [sent], [steps], [from]: volumes sent, different ones that came back, where it started. */
data class SoloistFade(val sounds: Int? = null, val failed: Boolean = false, val from: Int? = null, val sent: Int = 0, val steps: Int = 0, val answer: SoloistAnswer? = null)

data class SoloistAlive(val socket: Boolean, val signedIn: Boolean, val status: String?)

/**
 * What the check found, and all there is of it to tell: figures, yes and no, and names from lists of this app's own. The few
 * texts that come from outside ([version], [help], [signer], [windows]) are from before there is a key or an account and go
 * through [mask]. There is no place in here for a key, an account, a song, a device id, a port or an output line of
 * Soloist's: what is not here cannot be told.
 */
data class SoloistResults(
    val siren: String = VERSION, val windows: String = "", val outRate: Int? = null, val outChannels: Int? = null, val outSample: String? = null,
    val zipRefused: SoloistZip.Why? = null, val zipSha: String? = null, val exeSha: String? = null, val signature: Long? = null, val signer: String? = null,
    val version: SoloistSaid? = null, val help: SoloistSaid? = null, val number: String? = null, val built: String? = null, val daysLeft: Long? = null, val exeGone: Boolean = false,
    val keyExit: Int? = null, val keyRefused: Int? = null, val keyLines: Int = 0, val keyInFiles: Boolean? = null,
    val starts: List<SoloistStart> = emptyList(), val firewall: SoloistAnswer? = null, val pairWaitedMs: Long? = null,
    val qualities: List<SoloistQuality>? = null, val playedMs: Long = 0, val web: SoloistWebApi? = null,
    val fadeWindows: SoloistFade? = null, val fadeSoloist: SoloistFade? = null,
    val exclusiveStatus: String? = null, val exclusiveHeard: SoloistAnswer? = null, val exclusiveFade: SoloistFade? = null,
    val passVolumes: Int? = null, val passHeard: SoloistAnswer? = null, val afterSleep: SoloistAlive? = null, val afterWifi: SoloistAlive? = null,
) {
    val last: SoloistStart? get() = starts.lastOrNull()
    val paired: Boolean get() = starts.any { it.signedInAtOnce || it.pairedMs != null }
    val lossless: Boolean get() = qualities.orEmpty().any { it.tier == "lossless" }

    /** In English: it goes back to whoever builds Siren. */
    fun text(): String = buildList {
        add("Soloist check, Siren PC ${mask(siren)}")
        add("windows: ${mask(windows)}")
        add("output: " + if (outRate == null) "none" else "$outRate Hz, $outChannels ch, ${word(outSample)}")
        add("1-3 file: " + when {
            zipRefused != null -> "refused, $zipRefused"
            exeSha == null -> NOT
            else -> if (exeGone) "unpacked, then the program was gone" else "unpacked"
        })
        if (exeSha != null) {
            add("  zip sha256 ${hash(zipSha)}")
            add("  exe sha256 ${hash(exeSha)}")
            add("  signature " + if (signature == null) NOT else "0x%08X".format(Locale.ROOT, signature) + ", signer ${signer?.let { mask(it).take(120) } ?: "none"}")
            add("  version ${mask(number ?: "unknown")}, built ${mask(built ?: "unknown")}, days left ${daysLeft ?: "unknown"}")
            for ((name, s) in listOf("--version" to version, "--help" to help)) if (s != null) {
                add("  $name: ${ended(s.exit, s.refused)}")
                mask(s.text).lines().take(MAX_LINES).forEach { add("    | ${it.take(300)}") }
            }
        }
        add("4 key: " + if (keyExit == null && keyRefused == null) NOT else "${ended(keyExit, keyRefused)}, $keyLines lines, plain in its files: ${keyInFiles?.let(::yes) ?: "unknown"}")
        if (starts.isEmpty()) add("5 start: $NOT")
        for (s in starts) {
            add("5 start ${s.way.name.lowercase(Locale.ROOT)}: " + when {
                s.unheld -> "stopped again, Windows did not tie it to Siren"
                s.refused != null -> ended(null, s.refused)
                else -> listOfNotNull("port ${ms(s.portMs)}", "answered ${ms(s.answeredMs)}", if (s.signedInAtOnce) "signed in by itself" else "signed in ${ms(s.pairedMs)}",
                    s.exit?.let { "${ended(it, null)} by itself" }, "${s.lines} lines").joinToString()
            })
            s.formats.forEach { add("  said: ${format(it)}") }
        }
        add("  firewall window: ${answer(firewall)}")
        add("6 pairing: " + if (paired) "yes" else pairWaitedMs?.let { "no, waited ${ms(it)}" } ?: NOT)
        add("7 lossless: " + (qualities?.let { q -> "${yes(lossless)}, playing ${ms(playedMs)} of it" + q.joinToString("") { "; ${ms(it.atMs)} ${word(it.tier)}${it.bits?.let { b -> " $b bit" } ?: ""}" } } ?: NOT))
        add("8 web api: " + (web?.let { w ->
            listOfNotNull("devices ${w.listCode ?: "no answer"}", "found ${yes(w.found)}", w.type?.let { "type ${word(it)}" }, w.volume?.let { "takes volume ${yes(it)}" }, w.playCode?.let { "play $it" },
                if (w.playCode != null) "sounded ${ms(w.soundedMs)}" else null, w.end?.let { "at the end $it" }).joinToString()
        } ?: NOT))
        add("9 fade by Windows: ${fade(fadeWindows)}")
        add("9 fade by Soloist: ${fade(fadeSoloist)}")
        add("10 exclusive: " + if (exclusiveStatus == null) NOT else "${word(exclusiveStatus)}, heard ${answer(exclusiveHeard)}, fade by Windows: ${fade(exclusiveFade)}")
        add("10 volume passthrough: " + (passVolumes?.let { "$it different volumes, ${answer(passHeard)}" } ?: NOT))
        add("10 after sleep: ${alive(afterSleep)}")
        add("10 after wi-fi off: ${alive(afterWifi)}")
    }.joinToString("\n")

    companion object {
        private const val NOT = "not tried"
        private const val MAX_LINES = 80

        private fun yes(b: Boolean) = if (b) "yes" else "no"
        private fun ms(v: Long?) = if (v == null) "never" else "%.1f s".format(Locale.ROOT, v / 1000.0)
        private fun word(s: String?) = s?.takeIf { WORD.matches(it) } ?: "unknown"
        private fun hash(s: String?) = s?.takeIf { HASH.matches(it) } ?: "unknown"
        private fun format(s: String) = s.split(' ').filter { WORD.matches(it) }.joinToString(" ").take(120)
        private fun answer(a: SoloistAnswer?) = a?.name?.lowercase(Locale.ROOT)?.replace('_', ' ') ?: "not said"
        private fun ended(exit: Int?, refused: Int?) = when {
            refused != null -> "not started, error $refused"
            exit == null -> "did not end"
            // (a crash is one of Windows' own numbers)
            exit in 0..255 -> "exit $exit"
            else -> "exit 0x%08X".format(Locale.ROOT, exit)
        }
        private fun fade(f: SoloistFade?) = when {
            f == null -> NOT
            f.failed -> "failed"
            f.sounds != null -> "${f.sounds} sounds found, ${answer(f.answer)}"
            else -> "from ${f.from ?: "unknown"}, ${f.sent} sent, ${f.steps} different came back, ${answer(f.answer)}"
        }
        private fun alive(a: SoloistAlive?) = if (a == null) NOT else "socket ${yes(a.socket)}, signed in ${yes(a.signedIn)}, ${word(a.status)}"

        private val WORD = Regex("[A-Za-z_0-9]{1,16}")
        private val HASH = Regex("[0-9a-f]{64}")
        private val PROFILE = Regex("""(?i)([a-z]:)?[\\/]+(users|home)[\\/]+[^\\/"'<>|\r\n]+""")
        private val ADDRESS = Regex("""(?<![\d.])\d{1,3}(?:\.\d{1,3}){3}:\d+|(?<![\d.])(?:10|127|172|192|169)(?:\.\d{1,3}){3}(?![\d.])|\blocalhost:\d+""")
        private val MAIL = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")
        private val URI = Regex("""\bspotify:[\w:%.-]+|https?://open\.spotify\.com/\S*""")

        /** [text] without the way to the user's files, their name in Windows, mail addresses, addresses in the network and Spotify's links. */
        fun mask(text: String, user: String = System.getProperty("user.name").orEmpty()): String {
            var t = PROFILE.replace(text, "<user>")
            t = URI.replace(t, "<link>")
            t = MAIL.replace(t, "<mail>")
            t = ADDRESS.replace(t, "<address>")
            if (user.length >= 2) t = Regex("(?i)(?<![\\p{L}\\d])" + Regex.escape(user) + "(?![\\p{L}\\d])").replace(t, "<user>")
            return t.filter { it == '\n' || it == '\t' || it >= ' ' }
        }
    }
}
