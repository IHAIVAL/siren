package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.AppleWeb
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A networked probe, skipped unless SIREN_LIVE=1 (CI's apple-probe workflow only; the cloud sessions cannot reach
 * Apple): what the app's own look-up finds as an artist's moving photo (user 12-13 on b112 "아티스트 영상 아직도 안됨",
 * Imagine Dragons' page stood still), in the stores the phone asks, and what kind of stream the address is. Key names,
 * sizes and codecs only: no token, no address beyond its host and file type.
 */
@RunWith(RobolectricTestRunner::class)
class ArtistVideoLiveProbe {
    private fun out(s: String) = println("PROBE $s")

    @Test fun probe() {
        assumeTrue(System.getenv("SIREN_LIVE") == "1")
        val artists = listOf(
            Triple("Imagine Dragons", listOf("Believer", "Demons", "Thunder", "Radioactive"), "the user's example"),
            Triple("Taylor Swift", listOf("Anti-Hero", "Shake It Off", "Blank Space"), "another with one in Apple Music"),
            Triple("Vaundy", listOf("怪獣の花唄", "踊り子", "東京フラッシュ"), "the self test's artist"),
        )
        for (withWeb in listOf(false, true)) {
            ArtistArt.webMotion = if (withWeb) { id, cc -> AppleWeb.artistMotion(id, cc) } else null
            for ((name, songs, why) in artists) for (cc in listOf("kr", "us")) {
                val times = ArtistArt.Times()
                val o = runCatching { ArtistArt.find(name, cc, songs, times = times) }.getOrElse { out("$name $cc: error ${it.javaClass.simpleName}"); null } ?: continue
                out("$name ($why), store $cc, ${if (withWeb) "page + catalog" else "page only"}: ${o.line()} (${times.line()})")
                val m = o.found?.motion.orEmpty()
                if (m.isEmpty()) continue
                out("  address: host ${runCatching { java.net.URI(m).host }.getOrNull()}, file .${m.substringBefore('?').substringAfterLast('.')}, aspect ${o.found?.motionAspect}")
                val (shape, note) = AppleMotion.shape(m)
                out("  stream: ${shape?.line() ?: "-"} $note")
                shape?.variants?.take(12)?.forEach { v -> out("    variant $v") }
                val (one, whyNot) = AppleMotion.oneFile(m)
                out("  one file: " + (one?.let { "yes, ${it.w}x${it.h}, .${it.url.substringBefore('?').substringAfterLast('.')}" } ?: "no ($whyNot)"))
            }
            if (withWeb) out("web player token: " + (AppleWeb.lastFault?.let { "fault: $it" } ?: "no fault"))
        }
        ArtistArt.webMotion = null
    }
}
