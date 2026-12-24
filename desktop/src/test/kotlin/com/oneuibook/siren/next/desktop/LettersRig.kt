package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontHinting
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.FontSmoothing
import androidx.compose.ui.text.PlatformParagraphStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.SystemFont
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skiko.SkiaLayer
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.Rectangle
import java.awt.Robot
import java.io.File
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.system.exitProcess

/**
 * The ways to draw letters (docs/PC_FOUNDATION_PLAN.md, F2) in a real window, to be laid beside Windows' own
 * (desktop/letters.ps1). Draws only with `PC_LETTERS=<folder>`; each scale in a Java of its own, which knows only one.
 */
class LettersRig {
    @Test fun `the ways to draw letters, at each scale`() {
        val out = System.getenv("PC_LETTERS")
        assumeTrue("nothing asked for", out != null)
        for (scale in listOf("1.0", "1.25", "1.5")) for (order in listOf("grey", "colour")) {
            val p = ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-Dsun.java2d.uiScale=$scale", "-cp", System.getProperty("java.class.path"), Letters::class.java.name, out, scale, order)
                .redirectErrorStream(true).redirectOutput(File(out, "letters_$scale$order.log")).start()
            val done = p.waitFor(60, TimeUnit.SECONDS).also { if (!it) p.destroyForcibly() }
            assertEquals("$scale $order", true to 0, done to p.exitValue())
        }
    }
}

object Letters {
    private val LINES = listOf(
        Triple("Blinding Lights, After Hours, 3:20  Il1 rn 0O8", 14, false), Triple("밤편지 오늘부터 우리는 꽃갈피 둘", 14, false), Triple("夜に駆ける 遠い日の歌 きらり", 14, false),
        Triple("The Weeknd · 아이유 · 米津玄師 · 周杰倫", 12, false), Triple("Recently played 최근 재생한 음악", 18, true), Triple("Home 홈 ホーム", 28, true),
    )

    @JvmStatic fun main(args: Array<String>) {
        val (out, scale, order) = args
        var window: ComposeWindow? = null
        EventQueue.invokeAndWait {
            window = ComposeWindow().apply {
                isUndecorated = true
                setBounds(0, 0, (1900 / scale.toDouble()).toInt(), (1060 / scale.toDouble()).toInt())
                layer(this)!!.let { l -> if (order == "colour") SkiaLayer::class.java.getDeclaredField("pixelGeometry").apply { isAccessible = true }.set(l, PixelGeometry.RGB_H) }
                setContent { Sheet() }
                isVisible = true
                toFront()
            }
        }
        Thread.sleep(2500)
        val w = window!!
        // (the picture as the screen has it: by itself Java gives it in dp)
        val seen = Robot().createMultiResolutionScreenCapture(Rectangle(w.locationOnScreen, w.size)).resolutionVariants.last()
        ImageIO.write(seen as java.awt.image.BufferedImage, "png", File(out, "letters_${(scale.toDouble() * 100).toInt()}_$order.png"))
        exitProcess(0)
    }

    private fun layer(c: Component): SkiaLayer? = c as? SkiaLayer ?: (c as? Container)?.components?.firstNotNullOfOrNull(::layer)

    @OptIn(ExperimentalTextApi::class)
    @Composable private fun Sheet() {
        val smooth = listOf(FontSmoothing.AntiAlias, FontSmoothing.SubpixelAntiAlias)
        val ours = FontFamily(listOf("Segoe UI Variable Text", "Malgun Gothic", "Yu Gothic UI", "Microsoft YaHei UI", "Microsoft JhengHei UI").map { SystemFont(it) })
        // (rows: how; the first is what Compose does by itself)
        val ways = listOf(
            "Compose's own" to null, "whole pixels, normal" to (FontHinting.Normal to false), "whole pixels, full" to (FontHinting.Full to false), "parts of pixels, full" to (FontHinting.Full to true),
        )
        Row {
            for (dark in listOf(false, true)) for (s in smooth) Column(Modifier.background(if (dark) Color(0xFF17171A) else Color(0xFFF7F7F8)).fillMaxHeight().width(1900.dp / 4 / androidx.compose.ui.platform.LocalDensity.current.density)) {
                for ((name, how) in ways) Column(Modifier.padding(12.dp, 5.dp)) {
                    val settings = if (how == null) null else FontRasterizationSettings(s, how.first, how.second, false)
                    for ((text, size, bold) in listOf(Triple("$name, $s", 10, false)) + LINES) BasicText(text, maxLines = 1, style = TextStyle(
                        color = if (dark) Color(0xFFF2F2F4) else Color(0xFF17171A), fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = if (how == null) null else ours,
                        platformStyle = settings?.let { PlatformTextStyle(null, PlatformParagraphStyle(it)) },
                    ))
                }
            }
        }
    }
}
