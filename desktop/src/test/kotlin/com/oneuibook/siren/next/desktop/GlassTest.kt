package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.desktop.design.behind
import com.oneuibook.siren.next.desktop.design.glass
import com.oneuibook.siren.next.desktop.design.rememberBehind
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** White words over a moving picture are read on glass: what lies behind is blurred there and dark, and nowhere else. */
class GlassTest {
    private fun Image.at(x: Int, y: Int): Int = Bitmap.makeFromImage(this).getColor(x, y) and 0xFF

    /** Black and white stripes of 8 dp, which move by [moved]; glass over the middle of them, as much of it as [much]. */
    @Test fun blursAndDarkensWhatMovesBehind() {
        var moved by mutableStateOf(0f)
        var much by mutableStateOf(0f)
        var on by mutableStateOf(false)
        val scene = ImageComposeScene(400, 200, Density(1f)) {
            val b = rememberBehind()
            b.on = on
            Box(Modifier.fillMaxSize().behind(b)) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color.Black)
                    for (i in 0..30) drawRect(Color.White, Offset(i * 16f + moved, 0f), Size(8f, size.height))
                }
            }
            Box(Modifier.offset(100.dp, 50.dp).size(200.dp, 100.dp).glass(b, RoundedCornerShape(10.dp), { much }) { moved })
        }
        try {
            val off = scene.render(0)
            assertEquals(255, off.at(196, 100)); assertEquals(0, off.at(204, 100))
            on = true; much = 1f
            val glass = scene.render(16_000_000)
            // (half of white, a third of it taken away)
            for (x in 150..250) assertTrue("$x: ${glass.at(x, 100)}", glass.at(x, 100) in 60..110)
            assertEquals(255, glass.at(20, 100)); assertEquals(0, glass.at(28, 100))
        } finally { scene.close() }
    }
}
