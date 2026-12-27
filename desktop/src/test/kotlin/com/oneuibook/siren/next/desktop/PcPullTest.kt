package com.oneuibook.siren.next.desktop

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class PcPullTest {
    @Test fun thePictureGoesAlongWithTheWindow() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val all = StringBuilder()
        val said = File("build/outputs/pc-said").apply { mkdirs() }.resolve("pull.txt")
        val java = File(System.getProperty("java.home"), "bin")
        for (how in listOf("noguard", "guard", "check")) {
            val out = Files.createTempDirectory("siren-pull").toFile()
            val args = File(out, "java.args").apply { writeText("-cp \"${System.getProperty("java.class.path").replace("\\", "\\\\")}\"\n") }
            if (how == "check") for ((a, b) in listOf("square_own" to "clip", "words" to "words", "wide_pieces" to "film", "tall_own" to "clip_tall")) File("src/test/resources/clips/$a.mp4").copyTo(File(out, "$b.mp4"))
            val end = if (how == "check") listOf("--check", out.path) else listOf("--shots", out.path, "1000x700", "pull")
            val app = ProcessBuilder(listOf(File(java, "java.exe").path, "@$args", "-Xmx1g",
                "-Dcompose.application.resources.dir=${System.getProperty("compose.application.resources.dir")}",
                "com.oneuibook.siren.next.desktop.MainKt") + end).apply { if (how == "noguard") environment()["SIREN_NOGUARD"] = "1" }
                .redirectErrorStream(true).redirectOutput(File(out, "out.txt")).start()
            val from = System.nanoTime()
            all.append("HOW $how\n")
            var done = false
            for (i in 1..(if (how == "check") 5 else 1)) {
                done = app.waitFor(if (how == "check") 100 else 150, TimeUnit.SECONDS)
                if (done) break
                val dump = File(out, "dump.log")
                ProcessBuilder(File(java, "jstack.exe").path, "${app.pid()}").redirectErrorStream(true).redirectOutput(dump).start().waitFor(30, TimeUnit.SECONDS)
                all.append("ALIVE after ${(System.nanoTime() - from) / 1_000_000_000} s, files: ${out.listFiles().orEmpty().sortedBy { it.lastModified() }.takeLast(6).map { it.name }}\n")
                all.append(dump.readText().split("\n\n").filter { "AWT-" in it || "deadlock" in it || "DefaultDispatcher" in it && "siren" in it }.joinToString("\n\n").take(9000)).append("\n")
            }
            if (!done) app.destroyForcibly()
            all.append("ENDED ${if (done) app.exitValue() else "by force"} after ${(System.nanoTime() - from) / 1_000_000_000} s\n")
            out.listFiles { f -> f.extension == "txt" }.orEmpty().sortedBy { it.lastModified() }.forEach { f -> all.append("FILE ${f.name}\n").append(f.readText().take(6000)).append("\n") }
            said.writeText("$all")
        }
    }
}
