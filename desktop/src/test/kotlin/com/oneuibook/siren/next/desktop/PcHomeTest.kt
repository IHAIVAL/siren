package com.oneuibook.siren.next.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Route
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue
import java.io.File

/** Installing, updating and removing, as the user sees them in 설정 > 정보 and in Siren's own small window. */
@OptIn(ExperimentalComposeUiApi::class)
class PcHomeTest : PcWindowRig() {
    private object Quiet : PcMenu { override fun put(app: File, version: String, uninstall: File, bytes: Long) {}; override fun drop() {} }

    private fun siren(at: File, version: String) = at.also {
        for ((n, t) in listOf("Siren.cmd" to "", "app/siren.args" to "", "app/version.txt" to version, "runtime/bin/javaw.exe" to "")) File(it, n).run { parentFile.mkdirs(); writeText(t) }
    }
    private val root by lazy { File(dir, "Programs/Siren") }
    /** The one that runs lies at its place, and a newer one waits. */
    override val home by lazy { siren(File(root, "new"), "99.1.0"); PcPlace(siren(File(root, "current"), VERSION), root, Quiet) }

    @Test fun `the page about Siren has the update that waits and the way out`() {
        val started = ArrayList<String>()
        home.run = { at, line -> started += (listOf(at.name) + line.drop(2)).joinToString(" "); ProcessBuilder(File(System.getProperty("java.home"), "bin/java").path, "-version").start() }
        var quit = 0
        app.tray.quit = { quit++ }
        EventQueue.invokeAndWait { app.browse.open(Route.Settings("about")) }
        shot("9_about", 1f)
        assertEquals(PcUpdate.Step.Ready("99.1.0"), app.update.step.value)
        assertTrue(app.update.known)
        assertTrue("nothing goes on by itself", started.isEmpty() && quit == 0)
        assertTrue(app.update.replace(app.tray.quit))
        assertEquals(listOf("new --place ${ProcessHandle.current().pid()}"), started)
        assertEquals(1, quit)
    }

    @Test fun `the question before it goes keeps the user's own unless told`() {
        var said: Boolean? = null
        for (dark in listOf(false, true)) {
            EventQueue.invokeAndWait { scene.close() }
            scene = ImageComposeScene(440, 341, Density(1f), coroutineContext = Dispatchers.Main) {
                var all by remember { mutableStateOf(dark) }
                val look = Look(dark)
                CompositionLocalProvider(LocalContext provides app, LocalLook provides look) {
                    Box(Modifier.fillMaxSize().background(look.bg)) { Leaving(all, false, { all = it }, {}) { said = all } }
                }
            }
            shot(if (dark) "9_leave_dark" else "9_leave", 0.5f)
        }
        // (the button at the right of the foot)
        tap(330f, 341f - 20f - 24f)
        assertEquals(true, said)
    }
}
