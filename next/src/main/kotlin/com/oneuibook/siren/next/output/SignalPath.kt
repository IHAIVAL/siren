package com.oneuibook.siren.next.output

import android.media.AudioFormat
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.state.Quality
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * What was found of the sound on its way out of this phone (docs/WIRED_LOSSLESS_PLAN.md W1), read by [SignalProbe] and
 * never set. 0, "" and null: not known.
 */
data class SignalFacts(
    val song: Song = Song.NONE,
    /** The device that plays instead of this phone ([Song.AWAY]). */
    val away: String = "",
    val quality: Quality? = null,
    val engine: Engine = Engine.NONE,
    /** What Spotify's sound came in as, where Siren plays it itself (32-bit floats). */
    val came: Opened? = null,
    /** Frames a second Siren hands to Android ([Engine.CORE]). */
    val trackHz: Int = 0,
    val set: Settings = Settings(),
    val volume: Volume? = null,
    /** Frames a second of the phone's general output, as Android tells it: not a USB device's nor a Bluetooth link's. */
    val mixerHz: Int = 0,
    /** What Android opened the output of the song playing with, measured ([HardwareOut]). */
    val opened: Opened? = null,
    /** Siren's own part, measured: the song goes on as it was decoded. Null: no song of the core's sounds. */
    val untouched: Boolean? = null,
    /** 유선 무손실 as it stands. */
    val lossless: WiredLossless.State = WiredLossless.State(),
    val out: Out = Out(),
    val wired: List<Wired> = emptyList(),
    /** The USB audio devices plugged in, by the ids and names they carry themselves (no serial number). */
    val usb: List<String> = emptyList(),
    /** What came of the bit-perfect test, by device ([ExactTest]). */
    val exact: List<ExactTest.Result> = emptyList(),
    /** What Android says apps may play without its mixer, on the output the sound goes to. Null: not asked. */
    val direct: List<String>? = null,
    val sdk: Int = 0,
    /** Android's version as people know it ("16"). */
    val android: String = "",
    val tablet: Boolean = false,
) {
    enum class Song { NONE, FILE, YTM, SPOTIFY, AWAY }

    /** Who plays it: the Rust core (Spotify's songs too, where they come through the pipe), Android's own player, Spotify's web player; [NONE]: nothing sounds now. */
    enum class Engine { NONE, CORE, PHONE, WEB }

    /** Siren's settings that change the sound. [gain]: ReplayGain's factor for this song (a YouTube Music one: what it is lowered by), 1 for none. [spotify]: that of Spotify's own volume bar. [evened]: Spotify itself evens out the songs' loudness before Siren gets them. */
    data class Settings(val crossfadeS: Int = 0, val gain: Float = 1f, val balance: Int = 0, val pauseFade: Boolean = false, val spotify: Float = 1f, val evened: Boolean = false)

    data class Volume(val index: Int, val max: Int, val db: Float? = null, val fixed: Boolean = false) {
        val percent: Int get() = if (max <= 0) 0 else (index * 100f / max).roundToInt()
        /** Nothing is taken off: Android's own figure where it gives one. */
        val full: Boolean get() = fixed || if (db != null) abs(db) < 0.05f else index >= max
    }

    /** An output as it runs. [encoding]: 0 for one without a name here. [device]: the output device it is on, 0 when not told. */
    data class Opened(val hz: Int, val encoding: Int, val channels: Int, val device: Int = 0)

    /** Where the sound goes. [format]: a Bluetooth link's codec. [id]: its [Wired]. */
    data class Out(val kind: Kind = Kind.THIS_PHONE, val name: String = "", val format: String = "", val id: Int = 0)

    /** A connected wired output. */
    data class Wired(
        val id: Int,
        val name: String,
        val usb: Boolean,
        /** What it takes, as the phone read it from the device; empty: the phone does not say. */
        val rates: List<Int> = emptyList(),
        val encodings: List<Int> = emptyList(),
        val channels: List<Int> = emptyList(),
        /** The same by format, where the phone tells it so. */
        val profiles: List<Profile> = emptyList(),
        /** The outputs the phone lets an app choose for it; null: not asked (before Android 14, or not USB). */
        val offers: List<Offer>? = null,
        /** Asking failed. */
        val trouble: String = "",
        /** An output some app chose for it already. */
        val chosen: Offer? = null,
    )

    data class Profile(val encoding: Int, val rates: List<Int>)

    /** One output format. [exact]: Android's BIT_PERFECT, nothing mixed in and nothing changed. */
    data class Offer(val hz: Int, val encoding: Int, val channels: Int, val exact: Boolean)
}

/** The page's words for [SignalFacts] (Settings > 소리 > 신호 경로 확인): only what was read is marked as seen. */
class SignalPath private constructor(val head: Step, val steps: List<Step>, val wired: List<Diagnosis>) {
    enum class Mark { OK, PART, CHANGED, UNSEEN, FAIL, YES, NO }

    data class Step(val mark: Mark, val tag: String, val value: String, val note: String)
    class Diagnosis(val name: String, val head: Step, val rows: List<Step>)

    companion object {
        const val CD_HZ = 44_100
        const val ANDROID_14 = 34

        fun of(f: SignalFacts, text: (Int, Array<out Any>) -> String): SignalPath = Words(f, text).run { SignalPath(head(), steps(), f.wired.map(::diagnosis)) }

        /** What is said of the bit-perfect test ([ExactTest]): the verdict first, then what it rests on. */
        fun exact(r: ExactTest.Result, text: (Int, Array<out Any>) -> String): List<Step> = Words(SignalFacts(), text).exact(r)

        fun hz(v: Int): String = figure(v) + "kHz"
        private fun figure(v: Int): String = BigDecimal(v).movePointLeft(3).stripTrailingZeros().toPlainString()
        fun rates(all: Collection<Int>): String = all.distinct().sorted().joinToString(" · ", postfix = "kHz", transform = ::figure)

        /** The bits of a sample a format carries whole (a 32-bit float: 24). */
        fun bits(encoding: Int): Int = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> 16
            AudioFormat.ENCODING_PCM_24BIT_PACKED, AudioFormat.ENCODING_PCM_FLOAT -> 24
            AudioFormat.ENCODING_PCM_32BIT -> 32
            else -> 0
        }

        /**
         * The volume in dB from what the phone answers for the step it is at ([now]) and for the loudest one ([top]). It is
         * meant to be dB, 0 at the loudest; some phones answer with the factor the samples are multiplied by, 1 there
         * (폴드 울트라: 0.0447 at 7 of 15, which is -27 dB). Null: it is neither.
         */
        fun db(now: Float?, top: Float?): Float? = when {
            now == null || now.isNaN() -> null
            now < 0f -> now
            top == null || top.isNaN() -> null
            top in 0.9f..1.1f -> 20 * log10(now)
            else -> now.takeIf { it == 0f }
        }

        /** "44.1kHz · 32bit". */
        fun opened(o: SignalFacts.Opened, between: String = " · "): String = format(o.hz, o.encoding, between)
        private fun format(hz: Int, encoding: Int, between: String = " · "): String =
            listOf(hz(hz), bits(encoding).let { if (it > 0) "${it}bit" else "" }).filter { it.isNotEmpty() }.joinToString(between)

        private fun formats(o: List<SignalFacts.Offer>): String = formats(o.map { it.hz }, o.map { it.encoding })
        /** "44.1 · 48kHz / 16 · 24bit", with what of it is known. */
        private fun formats(hz: List<Int>, encodings: List<Int>): String {
            val bits = encodings.map(::bits).filter { it > 0 }.distinct().sorted()
            return listOf(if (hz.isEmpty()) "" else rates(hz), if (bits.isEmpty()) "" else bits.joinToString(" · ", postfix = "bit")).filter { it.isNotEmpty() }.joinToString(" / ")
        }

        /**
         * The same as plain lines for whoever reads what the user sends back (the copy button, the self test). No song,
         * no account, no Bluetooth device's name: people name those after themselves.
         */
        fun report(f: SignalFacts): String = buildString {
            append("song: ").append(f.song.name.lowercase(Locale.ROOT)).append(", ")
                .append(f.quality?.let { "${it.codec} ${it.khz} kHz ${it.bits} bit ${it.kbps} kbps" } ?: "format not known").append('\n')
            f.came?.let { append("came in: ${it.hz} Hz ${encoding(it.encoding)}, ${it.channels} ch\n") }
            append("played by: ").append(f.engine.name.lowercase(Locale.ROOT)).append(if (f.trackHz > 0) ", handed over at ${f.trackHz} Hz" else "").append('\n')
            append("settings: crossfade ${f.set.crossfadeS} s, ${if (f.song == SignalFacts.Song.YTM) "YouTube's loudness" else "ReplayGain"} x${f.set.gain}, balance ${f.set.balance}, pause fade ${f.set.pauseFade}")
                .append(if (f.set.spotify != 1f) ", Spotify's volume x${f.set.spotify}" else "").append(if (f.set.evened) ", loudness evened by Spotify" else "").append('\n')
            append("volume: ").append(f.volume?.let { "${it.index} of ${it.max}, ${it.db?.let { d -> "$d dB" } ?: "dB not known"}${if (it.fixed) ", fixed" else ""}" } ?: "not known").append('\n')
            append("Siren: ").append(when (f.untouched) { true -> "untouched"; false -> "changed"; null -> "not known" }).append('\n')
            val l = f.lossless
            append("wired lossless: ").append(when {
                !l.on -> "off"
                l.acting -> "on, acting"
                else -> "on, not acting: " + (l.why?.said ?: "no song yet")
            }).append(if (l.taken) ", another app chose its own output since" else "").append('\n')
            (l.failed?.want ?: l.want.takeIf { l.acting })?.takeIf { l.on }?.let { w ->
                append("asked: ${w.offer.hz} Hz ${encoding(w.offer.encoding)}, ")
                    .append(l.failed.let { b -> if (b == null) "accepted" else b.opened?.let { "accepted, but opened: ${it.hz} Hz ${encoding(it.encoding)}" } ?: "refused" }).append('\n')
            }
            append("Android opened: ").append(f.opened?.let { "${it.hz} Hz ${encoding(it.encoding)}, ${it.channels} ch" } ?: "not known").append('\n')
            append("phone's general output: ").append(if (f.mixerHz > 0) "${f.mixerHz} Hz" else "not known").append('\n')
            append("goes to: ").append(f.out.kind.name.lowercase(Locale.ROOT)).append(if (f.out.format.isEmpty()) "" else ", " + f.out.format).append('\n')
            append("without the mixer: ").append(f.direct?.joinToString("; ")?.ifEmpty { "nothing" } ?: "not asked").append('\n')
            if (f.wired.isEmpty()) append("wired: nothing connected\n")
            f.usb.forEach { append("USB audio device: ").append(it).append('\n') }
            for (w in f.wired) {
                append(if (w.usb) "USB: " else "wired, not USB: ").append(w.name.ifEmpty { "no name" }).append(if (w.id == f.out.id) " (plays there)" else "").append('\n')
                append("  takes: ").append(w.rates.ifEmpty { "rates not told" }).append(", ").append(w.encodings.map(::encoding).ifEmpty { "formats not told" })
                    .append(", channels ").append(w.channels.ifEmpty { "not told" }).append('\n')
                if (w.profiles.isNotEmpty()) append("  takes, by format: ").append(w.profiles.joinToString("; ") { encoding(it.encoding) + " " + it.rates.sorted() }).append('\n')
                fun offered(what: (SignalFacts.Offer) -> Boolean) = if (w.offers == null) "not known" else if (w.offers.any(what)) "yes" else "no"
                append("  44100 offered by the phone: ").append(offered { it.hz == CD_HZ }).append("\n  BIT_PERFECT offered by the phone: ").append(offered { it.exact }).append('\n')
                for (exact in listOf(true, false)) {
                    append(if (exact) "  offered, bit-perfect: " else "  offered, own rate, mixed: ")
                    append(when {
                        w.trouble.isNotEmpty() -> "asking failed, " + w.trouble
                        w.offers == null -> "not asked"
                        else -> w.offers.filter { it.exact == exact }.groupBy { it.encoding to it.channels }.entries
                            .joinToString("; ") { (k, v) -> encoding(k.first) + " " + k.second + " ch " + v.map { it.hz }.distinct().sorted() }.ifEmpty { "none" }
                    }).append('\n')
                }
                w.chosen?.let { append("  chosen now: ${it.hz} Hz ${encoding(it.encoding)}${if (it.exact) ", bit-perfect" else ""}\n") }
            }
            if (f.exact.isEmpty() && f.wired.any { ExactTest.formats(it).isNotEmpty() }) append("bit-perfect test: not run\n")
            f.exact.forEach { append(tested(it)) }
        }.trimEnd()

        private fun tested(r: ExactTest.Result): String = buildString {
            append("bit-perfect test: ").append(r.name.ifEmpty { "no name" }).append(", asked for whether offered or not\n")
            for (s in r.seen) {
                append("  ${s.want.hz} Hz ${encoding(s.want.encoding)}: ").append(if (s.accepted) "accepted" else "refused")
                if (s.accepted) append(when {
                    !s.ran -> ", no sound went through"
                    s.opened == null -> ", what Android opened is not known"
                    else -> ", Android opened ${s.opened.hz} Hz ${encoding(s.opened.encoding)}, ${s.opened.channels} ch"
                })
                append(if (s.trouble.isEmpty()) "" else ", ${s.trouble}").append('\n')
            }
            if (r.left.isNotEmpty()) append("  not asked about: ").append(r.left.joinToString(", ") { "${it.hz} Hz ${encoding(it.encoding)}" }).append('\n')
            val t = r.tone
            append("  tone: ").append(if (t == null) "not played" else "${t.offer.hz} Hz ${encoding(t.offer.encoding)}, ${(20 * log10(ExactTest.LEVEL)).roundToInt()} dB, ${t.ms} ms played" +
                (t.stopped?.let { ", stopped: ${it.said}" } ?: "") + ", volume ${t.volume.joinToString(" > ")} of ${t.max}").append('\n')
            if (t != null) append("  volume keys changed the tone: ").append(r.heard?.said ?: "not answered").append('\n')
            append("  ordinary output back: ").append(if (r.back) "yes" else "no").append('\n')
        }

        private fun encoding(e: Int): String = when (e) {
            AudioFormat.ENCODING_PCM_16BIT -> "16"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24"
            AudioFormat.ENCODING_PCM_32BIT -> "32"
            AudioFormat.ENCODING_PCM_FLOAT -> "float"
            0 -> "other format"
            else -> "encoding $e"
        }
    }

    private class Words(val f: SignalFacts, val text: (Int, Array<out Any>) -> String) {
        fun t(res: Int, vararg a: Any) = text(res, a)

        /** "This phone" or "This tablet". */
        val self = t(if (f.tablet) R.string.this_tablet else R.string.this_phone)
        val q = f.quality
        /** Spotify's web player has the song: nothing of it passes through Siren. */
        val web = f.song == SignalFacts.Song.SPOTIFY && f.engine == SignalFacts.Engine.WEB
        /** One of the songs 유선 무손실 is for. */
        val ours = f.song == SignalFacts.Song.FILE || (f.song == SignalFacts.Song.SPOTIFY && !web)
        val songHz = f.came?.hz ?: q?.let { (it.khz * 1000).roundToInt() } ?: 0
        val lossy = q != null && !q.lossless
        val wl = f.lossless
        /** 유선 무손실 has this song. */
        val acting = wl.on && wl.acting && ours && f.engine == SignalFacts.Engine.CORE
        val failed = wl.failed?.takeIf { wl.on && wl.why == WiredLossless.Why.FAILED && ours }
        // (Spotify's volume bar is moved by the user on purpose, and so is its evening out switched on: they count in that mode too)
        val set = if (acting) SignalFacts.Settings(spotify = f.set.spotify, evened = f.set.evened) else f.set
        /** What Siren hands on: what it opened, or would open for the song. */
        val handedHz = if (f.trackHz > 0) f.trackHz else songHz
        /** What Android sends on: measured, or else the general output's, which is the speaker's and the 3.5 mm plug's alone. */
        val outHz = f.opened?.hz ?: if (f.out.kind == Kind.THIS_PHONE || f.out.kind == Kind.WIRED) f.mixerHz else 0

        fun head(): Step {
            fun h(mark: Mark, title: Int, note: String) = Step(mark, "", t(title), note)
            return when {
                failed != null -> h(Mark.FAIL, R.string.sig_wl_failed, t(R.string.sig_wl_failed_note, hz(failed.want.offer.hz)))
                acting && f.untouched == true && !set.evened && WiredLossless.badge(wl, q) -> h(Mark.PART, R.string.wired_lossless, t(R.string.sig_wl_note, hz(songHz)))
                else -> plainly().let { s -> whyNot()?.let { s.copy(note = s.note + "\n" + it) } ?: s }
            }
        }

        /** The switch is on and this song goes out as ever: why. */
        private fun whyNot(): String? = if (!wl.on || f.song == SignalFacts.Song.NONE || f.song == SignalFacts.Song.AWAY) null else when {
            wl.taken -> t(R.string.sig_wl_taken)
            wl.acting -> null
            wl.why == WiredLossless.Why.SONG -> t(if (wl.spotify) R.string.sig_wl_song_spotify else R.string.sig_wl_song)
            wl.why == WiredLossless.Why.OUTPUT -> t(R.string.sig_wl_output)
            wl.why == WiredLossless.Why.RATE && songHz > 0 -> t(R.string.sig_wl_rate, hz(songHz))
            else -> null
        }

        private fun plainly(): Step {
            fun h(mark: Mark, title: Int, note: String) = Step(mark, "", t(title), note)
            return when {
                f.song == SignalFacts.Song.NONE -> h(Mark.UNSEEN, R.string.sig_none, t(R.string.sig_none_note))
                f.song == SignalFacts.Song.AWAY -> h(Mark.UNSEEN, R.string.sig_away, t(R.string.sig_away_note, f.away.ifEmpty { t(R.string.sig_away_other) }))
                web -> h(Mark.UNSEEN, R.string.sig_spotify, t(R.string.sig_spotify_note))
                lossy -> h(Mark.CHANGED, R.string.sig_lossy, t(R.string.sig_lossy_note, q!!.codec))
                f.out.kind == Kind.BLUETOOTH -> h(Mark.CHANGED, R.string.sig_bt, t(R.string.sig_bt_note))
                songHz <= 0 || outHz <= 0 -> h(Mark.UNSEEN, R.string.sig_unknown, t(R.string.sig_unknown_note))
                handedHz != songHz || outHz != songHz ->
                    h(Mark.CHANGED, R.string.sig_converted, t(R.string.sig_converted_note, hz(songHz), hz(if (outHz != songHz) outHz else handedHz)))
                changes().isNotEmpty() -> h(Mark.CHANGED, R.string.sig_set, t(R.string.sig_set_note, hz(songHz)))
                else -> h(Mark.PART, R.string.sig_same, t(R.string.sig_same_note, hz(songHz)))
            }
        }

        fun steps(): List<Step> =
            if (f.song == SignalFacts.Song.NONE || f.song == SignalFacts.Song.AWAY) emptyList() else listOf(source(), siren(), volume(), android(), inside(), device())

        private fun source(): Step {
            val tag = t(R.string.sig_source)
            if (web) return Step(Mark.UNSEEN, tag, "Spotify", t(R.string.sig_source_spotify, Quality.SPOTIFY_WEB.run { "$codec ${kbps}kbps" }))
            // (what Spotify says of the song is its word; what came in was seen)
            val came = f.came?.let { t(R.string.sig_source_came, hz(it.hz) + " / 32bit float") }
            if (q == null) return if (came != null) Step(Mark.UNSEEN, tag, "Spotify", came) else Step(Mark.UNSEEN, tag, t(R.string.sig_source_unread), "")
            val own = (q.khz * 1000).roundToInt()
            val format = listOf(if (own > 0) hz(own) else "", if (q.bits > 0) "${q.bits}bit" else "").filter { it.isNotEmpty() }.joinToString(" / ")
            val value = listOf(q.codec, if (lossy && q.kbps > 0) "${q.kbps}kbps" else "", format).filter { it.isNotEmpty() }.joinToString(" · ")
            val read = t(when (f.song) { SignalFacts.Song.YTM -> R.string.sig_source_ytm; SignalFacts.Song.SPOTIFY -> R.string.sig_source_told; else -> R.string.sig_source_file })
            return Step(Mark.OK, tag, value, listOfNotNull(read, t(R.string.sig_lossy).takeIf { lossy }, came).joinToString(" · "))
        }

        /** What Siren does to this song all along. */
        private fun always(): List<String> = listOfNotNull(
            if (handedHz != songHz && songHz > 0) t(R.string.sig_siren_rate, hz(handedHz)) else null,
            if (abs(set.gain - 1f) > 0.001f) t(R.string.sig_siren_gain, String.format(Locale.US, "%+.1f", 20 * log10(set.gain.coerceAtLeast(0.0001f)))) else null,
            if (set.balance != 0) t(R.string.sig_siren_balance, (if (set.balance < 0) "L " else "R ") + abs(set.balance)) else null,
            if (set.evened) t(R.string.sig_siren_evened) else null,
            if (set.spotify < 0.999f) t(R.string.sig_siren_spotify, String.format(Locale.US, "%.1f", 20 * log10(set.spotify.coerceAtLeast(0.0001f)))) else null)

        /** And only where a song starts, stops or gives way to the next. */
        private fun atEnds(): List<String> = listOfNotNull(
            if (set.crossfadeS > 0) t(R.string.sig_siren_crossfade, set.crossfadeS) else null,
            if (set.pauseFade) t(R.string.sig_siren_fade) else null)

        private fun changes() = always() + atEnds()

        private fun siren(): Step {
            val tag = t(R.string.sig_siren)
            return when {
                web -> Step(Mark.UNSEEN, tag, t(R.string.sig_siren_past), t(R.string.sig_siren_past_note))
                f.engine == SignalFacts.Engine.PHONE -> Step(Mark.UNSEEN, tag, t(R.string.sig_siren_phone), t(R.string.sig_siren_phone_note))
                acting && f.untouched == true && !set.evened -> Step(Mark.OK, tag, t(R.string.sig_wl_through), t(R.string.sig_wl_through_note))
                acting && changes().isEmpty() -> Step(Mark.CHANGED, tag, t(R.string.sig_wl_touched), t(R.string.sig_wl_touched_note))
                changes().isEmpty() -> Step(Mark.OK, tag, t(R.string.sig_siren_none), t(R.string.sig_siren_none_note))
                else -> Step(Mark.CHANGED, tag, changes().joinToString(" · "), t(if (always().isEmpty()) R.string.sig_siren_ends_note else R.string.sig_siren_on_note))
            }
        }

        private fun volume(): Step {
            val tag = t(R.string.sig_volume)
            val v = f.volume ?: return Step(Mark.UNSEEN, tag, t(R.string.sig_not_known), "")
            val value = if (v.fixed) t(R.string.sig_volume_fixed) else "${v.percent}%" + (v.db?.takeIf { it > -200f }?.let { String.format(Locale.US, " (%.1fdB)", it + 0f) } ?: "")
            return if (v.full) Step(Mark.OK, tag, value, t(R.string.sig_volume_full)) else Step(Mark.CHANGED, tag, value, t(R.string.sig_volume_less))
        }

        private fun android(): Step {
            val tag = t(R.string.sig_android)
            val asked = wl.want?.offer?.let { format(it.hz, it.encoding) }
            return when {
                failed != null -> failed.want.offer.let { format(it.hz, it.encoding) }.let { w ->
                    Step(Mark.FAIL, tag, failed.opened?.let { t(R.string.sig_wl_asked_opened, w, opened(it)) } ?: t(R.string.sig_wl_asked_refused, w), t(R.string.sig_wl_ordinary))
                }
                acting && f.opened == null && asked != null -> Step(Mark.UNSEEN, tag, t(R.string.sig_not_known), t(R.string.sig_wl_asked_unread, asked))
                outHz <= 0 -> Step(Mark.UNSEEN, tag, t(R.string.sig_not_known), t(R.string.sig_android_unread))
                web || handedHz <= 0 -> Step(Mark.OK, tag, hz(outHz), t(R.string.sig_android_told))
                handedHz != outHz -> Step(Mark.CHANGED, tag, t(R.string.sig_android_changed, hz(handedHz), hz(outHz)), t(R.string.sig_android_changed_note))
                f.opened == null -> Step(Mark.OK, tag, t(R.string.sig_android_same, hz(outHz)), t(R.string.sig_android_same_note))
                narrow(f.opened) -> Step(Mark.CHANGED, tag, t(R.string.sig_android_opened, opened(f.opened)), t(R.string.sig_android_bits_note))
                acting && asked != null -> Step(Mark.OK, tag, t(R.string.sig_android_opened, opened(f.opened)), t(R.string.sig_wl_asked_note, asked))
                else -> Step(Mark.OK, tag, t(R.string.sig_android_opened, opened(f.opened)), t(R.string.sig_android_same_note))
            }
        }

        /** It does not hold all of the song's bits (nothing holds more than 24 of them anyway). */
        private fun narrow(o: SignalFacts.Opened) = !lossy && bits(o.encoding) in 1 until (q?.bits ?: 0).coerceAtMost(24)

        private fun inside(): Step =
            Step(Mark.UNSEEN, t(if (f.out.kind == Kind.USB) R.string.sig_inside_usb else R.string.sig_inside, self), t(R.string.sig_inside_maker), t(R.string.sig_inside_note))

        private fun device(): Step {
            val tag = t(R.string.bpa_step_output)
            return when (f.out.kind) {
                Kind.USB -> {
                    val takes = f.wired.firstOrNull { it.id == f.out.id }?.let(::takes).orEmpty()
                    Step(Mark.OK, tag, listOf(f.out.name.ifEmpty { "USB" }, takes).filter { it.isNotEmpty() }.joinToString(" · "), t(R.string.sig_device_usb_note))
                }
                Kind.BLUETOOTH -> Step(Mark.CHANGED, tag, listOf(f.out.name.ifEmpty { "Bluetooth" }, f.out.format).filter { it.isNotEmpty() }.joinToString(" · "), t(R.string.sig_bt_note))
                Kind.WIRED -> Step(Mark.OK, tag, f.out.name.ifEmpty { t(R.string.sig_device_wired) }, t(R.string.sig_device_wired_note))
                else -> Step(Mark.OK, tag, t(R.string.sig_device_speaker, self), "")
            }
        }

        /** "Up to 384kHz / 32bit"; "" when the phone does not say. */
        private fun takes(w: SignalFacts.Wired): String {
            val top = listOf(w.rates.maxOrNull()?.let(::hz).orEmpty(), w.encodings.maxOfOrNull { bits(it) }?.takeIf { it > 0 }?.let { "${it}bit" }.orEmpty())
                .filter { it.isNotEmpty() }.joinToString(" / ")
            return if (top.isEmpty()) "" else t(R.string.sig_up_to, top)
        }

        /**
         * Only what is known: the request's answer and the output's rate and format are Android's word, whether the volume
         * still counts is the user's. Both together make it likely, no more; the way inside the phone is not seen.
         */
        fun exact(r: ExactTest.Result): List<Step> {
            fun h(mark: Mark, title: Int, note: Int) = Step(mark, "", t(title), t(note))
            val tone = r.tone
            val s = r.shown
            val moved = tone != null && tone.volume.distinct().size > 1
            val head = when {
                s == null -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_cut_note)
                !s.accepted -> h(Mark.NO, R.string.sig_xt_refused, R.string.sig_xt_refused_note)
                !s.ran -> h(Mark.NO, R.string.sig_xt_refused, R.string.sig_xt_silent_note)
                r.heard == ExactTest.Heard.CHANGED -> h(Mark.CHANGED, R.string.sig_xt_volume, R.string.sig_xt_volume_note)
                s.opened != null && !s.asAsked -> h(Mark.CHANGED, R.string.sig_xt_other, R.string.sig_xt_other_note)
                tone == null -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_cut_note)
                r.heard == null -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_answer_note)
                r.heard == ExactTest.Heard.NOTHING -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_nothing_note)
                !moved -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_still_note)
                s.opened == null -> h(Mark.UNSEEN, R.string.sig_xt_open, R.string.sig_xt_unread_note)
                else -> h(Mark.PART, R.string.sig_xt_likely, R.string.sig_xt_likely_note)
            }
            val taken = r.seen.filter { it.accepted }
            val rows = ArrayList<Step>()
            rows += head
            if (s != null) rows += Step(if (taken.isEmpty()) Mark.NO else Mark.OK, t(R.string.sig_xt_asked), t(R.string.sig_xt_taken, r.seen.size, taken.size), formats(taken.map { it.want }))
            if (s != null && s.ran) rows += s.want.let { format(it.hz, it.encoding) }.let { w ->
                Step(if (s.opened == null) Mark.UNSEEN else if (s.asAsked) Mark.OK else Mark.CHANGED, t(R.string.sig_android),
                    s.opened?.let { t(R.string.sig_android_opened, opened(it)) } ?: t(R.string.sig_not_known), t(R.string.sig_xt_want, w))
            }
            // (the word for a tone that did not get to its end; what the volume did is nobody's to guess)
            if (tone != null) rows += Step(if (tone.stopped == null) Mark.OK else Mark.CHANGED, t(R.string.sig_xt_tone),
                t(if (tone.stopped == null) R.string.sig_xt_tone_whole else R.string.sig_xt_tone_cut), t(R.string.sig_xt_steps, tone.volume.joinToString(" → "), tone.max))
            if (!r.back) rows += Step(Mark.FAIL, t(R.string.sig_xt_back), t(R.string.sig_xt_back_not), t(R.string.sig_xt_back_note))
            return rows
        }

        fun diagnosis(w: SignalFacts.Wired): Diagnosis {
            fun only(mark: Mark, title: Int, note: String) = Diagnosis(w.name, Step(mark, "", t(title), note), emptyList())
            if (!w.usb) return only(Mark.UNSEEN, R.string.sig_wired_analog, t(R.string.sig_wired_analog_note, self))
            if (w.trouble.isNotEmpty()) return only(Mark.UNSEEN, R.string.sig_wired_trouble, t(R.string.sig_wired_trouble_note))
            val offers = w.offers ?: return only(Mark.NO, R.string.sig_wired_old, t(R.string.sig_wired_old_note, self))
            val exact = offers.filter { it.exact }
            val own = offers.filter { !it.exact }
            fun opens(hz: Int, bits: Int = 0) = offers.any { it.hz == hz && bits(it.encoding) >= bits }
            val head = when {
                offers.isEmpty() -> Step(Mark.NO, "", t(R.string.sig_wired_nothing), t(R.string.sig_wired_nothing_note, self))
                exact.isNotEmpty() && exact.none { it.hz == CD_HZ } -> Step(Mark.PART, "", t(R.string.sig_wired_exact), t(R.string.sig_wired_exact_no_cd_note, self))
                exact.isNotEmpty() -> Step(Mark.OK, "", t(R.string.sig_wired_exact), t(R.string.sig_wired_exact_note, self))
                opens(CD_HZ) -> Step(Mark.PART, "", t(R.string.sig_wired_rates), t(when { !wl.on -> R.string.sig_wired_rates_note; wl.spotify -> R.string.sig_wired_rates_on_note_spotify; else -> R.string.sig_wired_rates_on_note }, self))
                // (often a single rate, the DAC's top one: nothing to choose)
                else -> Step(Mark.CHANGED, "", t(R.string.sig_wired_nothing), t(R.string.sig_wired_no_cd_note, self))
            }
            fun row(tag: Int, there: Boolean, value: String, note: Int) = Step(if (there) Mark.YES else Mark.NO, t(tag), value, t(note))
            val none = t(R.string.sig_no)
            val rows = ArrayList<Step>()
            rows += row(R.string.sig_row_exact, exact.isNotEmpty(), if (exact.isEmpty()) none else formats(exact), R.string.sig_row_exact_note)
            rows += row(R.string.sig_row_own, own.isNotEmpty(), if (own.isEmpty()) none else formats(own), R.string.sig_row_own_note)
            // (nothing to choose from: the phone may still send 44.1 out by itself, that is the Android step above)
            if (offers.isNotEmpty()) rows += row(R.string.sig_row_cd, opens(CD_HZ), t(if (opens(CD_HZ)) R.string.sig_opens else R.string.sig_opens_not), R.string.sig_row_cd_note)
            if (offers.isNotEmpty() && q != null && !lossy && songHz > 0 && (songHz != CD_HZ || q.bits > 16)) {
                val bits = q.bits.coerceAtMost(32)
                rows += Step(if (opens(songHz, bits)) Mark.YES else Mark.NO, t(R.string.sig_row_song), hz(songHz) + if (q.bits > 0) " / ${q.bits}bit" else "",
                    t(if (opens(songHz, bits)) R.string.sig_opens else R.string.sig_opens_not))
            }
            // (what it takes and what the phone offers for it are two lists: a phone may know of 44.1 and still not offer it)
            formats(w.rates, w.encodings).takeIf { it.isNotEmpty() }?.let { rows += Step(Mark.OK, t(R.string.sig_row_takes), it, t(R.string.sig_row_takes_note)) }
            if (f.android.isNotEmpty()) rows += Step(Mark.OK, self, "Android " + f.android, "")
            return Diagnosis(w.name, head, rows)
        }
    }
}
