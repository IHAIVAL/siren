package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.oneuibook.siren.next.browse.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The playing cover's pictures behind the pages as the phone makes them ([GroundPixels]); the PC's own test is desktop/…/CoverGroundTest. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CoverGroundTest {
    private fun picture(side: Int = 300, at: (Int, Int) -> Int): Bitmap =
        Bitmap.createBitmap(IntArray(side * side) { 0xFF000000.toInt() or at(it % side, it / side) }, side, side, Bitmap.Config.ARGB_8888)

    @Test fun theQuieterLettersAreReadOnItAndOnItsCardsWhateverTheCover() {
        val covers = mapOf("white" to picture { _, _ -> 0xFFFFFF }, "black" to picture { _, _ -> 0 }, "yellow" to picture { _, _ -> 0xFFEE00 }, "red" to picture { _, _ -> 0xE00020 },
            "blue" to picture { _, _ -> 0x0020FF }, "halves" to picture { x, _ -> if (x < 150) 0xFFFFFF else 0 }, "a light in the dark" to picture { x, y -> if (x in 200..260 && y in 20..90) 0xFFFFFF else 0x050508 })
        for ((name, cover) in covers) {
            val g = CoverGround.of(cover, listOf(Through.NOTHING))
            for (dark in listOf(true, false)) {
                val look = Look(dark, page = Color.Transparent, sheer = true).overCover(0.4f)
                val p = g.picture(Through.NOTHING, dark).asAndroidBitmap()
                fun least(on: List<Color>) = (0 until p.width step 6).minOf { x -> (0 until p.height step 6).minOf { y ->
                    val l = on.fold(Color(p.getPixel(x, y))) { under, c -> c.compositeOver(under) }.luminance()
                    val t = look.text2.luminance()
                    (maxOf(l, t) + 0.05f) / (minOf(l, t) + 0.05f)
                } }
                for ((where, on) in listOf("the page" to emptyList(), "a card" to listOf(look.block)))
                    least(on).let { assertTrue("$name ${if (dark) "dark" else "light"} $where: $it", it >= 4.5f) }
            }
        }
    }

    /** What the PC draws of the same covers (its test has these numbers): the two systems blur each in their own way, and nobody sees which. */
    @Test fun itIsThePcsPicture() {
        val spots = listOf(0 to 0, 60 to 60, 120 to 120, 180 to 60, 60 to 180, 200 to 220, 239 to 239)
        val covers = mapOf("quarters" to picture { x, y -> if (x < 150) (if (y < 150) 0xE02040 else 0x2060D0) else if (y < 150) 0xF0D040 else 0x101418 },
            "slope" to picture(640) { x, y -> (x * 255 / 639).let { r -> (r shl 16) or (y * 255 / 639 shl 8) or (255 - r) } })
        val pc = mapOf("quarters true" to "4f0713 4f0713 281b1b 4d410b 061e48 040607 040607", "quarters false" to "ffbeca ffbeca ddd1d1 fef3be bdd4fe bebfc1 bebfc1",
            "slope true" to "000045 10103a 222322 390f0f 0c3535 394102 444400", "slope false" to "babaff cacaf9 dddddc f7c8c8 c1f0f0 f3fbba ffffba")
        for ((name, cover) in covers) {
            val g = CoverGround.of(cover, listOf(Through.NOTHING))
            for (dark in listOf(true, false)) {
                val p = g.picture(Through.NOTHING, dark).asAndroidBitmap()
                assertEquals(CoverGround.SIDE, p.width); assertEquals(CoverGround.SIDE, p.height)
                val then = pc.getValue("$name $dark").split(' ').map { it.toInt(16) }
                for ((i, s) in spots.withIndex()) p.getPixel(s.first, s.second).let { c ->
                    assertTrue("$name $dark at $s: ${Integer.toHexString(c)}, the PC's ${Integer.toHexString(then[i])}", (0..16 step 8).all { k -> abs((c shr k and 255) - (then[i] shr k and 255)) <= 5 })
                }
            }
        }
    }
}
