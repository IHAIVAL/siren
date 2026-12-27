package com.oneuibook.siren.next.desktop

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

/**
 * The user, 12-27: the small window stutters while its size is changed. The app itself in a process of its own, on a real Windows alone:
 * [Shots] pulls at the corner of the large window and of the small one in each of its forms ([PullCheck]).
 */
class PcPullTest {
    @Test fun thePictureGoesAlongWithTheWindow() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val out = Files.createTempDirectory("siren-pull").toFile()
        val args = File(out, "java.args").apply { writeText("-cp \"${System.getProperty("java.class.path").replace("\\", "\\\\")}\"\n") }
        val app = ProcessBuilder(File(System.getProperty("java.home"), "bin/java.exe").path, "@$args", "-Xmx1g",
            "-Dcompose.application.resources.dir=${System.getProperty("compose.application.resources.dir")}",
            "com.oneuibook.siren.next.desktop.MainKt", "--shots", out.path, "1000x700", "pull").redirectErrorStream(true).redirectOutput(File(out, "out.txt")).start()
        val done = app.waitFor(150, TimeUnit.SECONDS).also { if (!it) app.destroyForcibly() }
        val said = ((out.listFiles { f -> f.name.startsWith("resize_") && f.extension == "txt" || f.name.startsWith("shot_failed") }.orEmpty().toList() + File(out, "out.txt"))
            .joinToString("\n") { it.readText() })
        // (pc-probe.yml shows it)
        File("build/outputs/pc-said").apply { mkdirs() }.resolve("pull.txt").writeText(said)
        assertEquals(said, 0, if (done) app.exitValue() else -1)
    }
}
