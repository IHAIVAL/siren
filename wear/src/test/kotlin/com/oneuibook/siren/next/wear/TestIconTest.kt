package com.oneuibook.siren.next.wear

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** User 12-23 "사이렌 테스트 아이콘 회색으로 만들자, 구분안가네": the test app's launcher icon is gray, the official one's is not. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TestIconTest {
    @Test fun theTestAppsIconIsGray() {
        val app = RuntimeEnvironment.getApplication()
        val icon = app.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888)
        for (layer in listOf(icon.background, icon.foreground)) { layer.setBounds(0, 0, 216, 216); layer.draw(Canvas(b)) }
        System.getenv("ICON_SHOT")?.let { f -> File(f).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val px = IntArray(216 * 216).also { b.getPixels(it, 0, 216, 0, 0, 216, 216) }
        assertTrue("drawn: a dark top, a white figure", px.minOf { Color.red(it) } < 0x70 && px.maxOf { Color.red(it) } > 0xF0)
        assertEquals("pixels with a colour", 0, px.count { maxOf(Color.red(it), Color.green(it), Color.blue(it)) - minOf(Color.red(it), Color.green(it), Color.blue(it)) > 2 })
    }

    @Test fun theOfficialIconKeepsItsColours() {
        val main = File("src/main/res/drawable/ic_launcher_siren_bg.xml").readText()
        assertTrue("#067C8E" in main && "#0FB0A6" in main)
        assertTrue("the release build has no gray files", !File("src/release/res/drawable").exists())
    }
}
