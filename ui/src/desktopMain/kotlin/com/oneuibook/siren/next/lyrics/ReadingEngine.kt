package com.oneuibook.siren.next.lyrics

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import javax.net.ssl.HttpsURLConnection

/**
 * The ONNX Runtime's two Windows libraries, which run the phone's reading models on the PC (user's card 12-25 12:49 KST, "휴대폰과
 * 같은 방식": fetched at the first use, so that the app does not grow). They come out of Microsoft's own package on Maven Central,
 * whose Java half is in the app: only the two parts of it that hold them are asked for, about 7 MB, with nothing of the user in the
 * request. Both are pinned: what is not byte for byte the known file is neither kept nor loaded.
 */
internal object ReadingEngine {
    /** [from]: where its packed bytes begin in the package. */
    class Part(val name: String, val from: Long, val packed: Int, val size: Int, val sha256: String)

    const val VERSION = "1.32.0"
    private const val PACKAGE = "https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime/$VERSION/onnxruntime-$VERSION.jar"
    val PARTS = listOf(
        Part("onnxruntime.dll", 48_484_988, 7_019_381, 20_602_168, "10b98ae735916c7feafc6ffa72890c2d2f355addb7fb3746ff6c24de0a9d210e"),
        Part("onnxruntime4j_jni.dll", 55_504_450, 40_331, 100_152, "8b2f5cabb70983eb1e66d1faf7659c16b9d5a8d55c1bf3f095cb377927d8dbb9"))

    /** The bytes [from] on, [many] of them, of the package. */
    var ask: (from: Long, many: Int) -> InputStream = ::web

    /** The folder under [models] with both libraries in it, and the engine told of it; else what went wrong. */
    @Synchronized
    fun ready(models: File): String? {
        val dir = File(models, "onnxruntime-$VERSION")
        for (p in PARTS) try { have(dir, p) } catch (e: Exception) { return "${p.name}: ${e.message ?: e.javaClass.simpleName}" }
        // (read by ai.onnxruntime when its first class is used)
        System.setProperty("onnxruntime.native.path", dir.absolutePath)
        return null
    }

    internal fun have(dir: File, p: Part) {
        val file = File(dir, p.name)
        // (looked at before every start of the engine: it lies where any program of the user's can write)
        if (file.length() == p.size.toLong() && file.inputStream().use { sha256(it.readBytes()) } == p.sha256) return
        val bytes = ask(p.from, p.packed).use { InflaterInputStream(it, Inflater(true)).readNBytes(p.size + 1) }
        if (bytes.size != p.size || sha256(bytes) != p.sha256) throw IOException("not the known file")
        Files.createDirectories(dir.toPath())
        val part = File(dir, p.name + ".part")
        try {
            part.writeBytes(bytes)
            Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally { part.delete() }
    }

    private fun sha256(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    private fun web(from: Long, many: Int): InputStream {
        val c = URI(PACKAGE).toURL().openConnection() as HttpsURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.instanceFollowRedirects = false
        c.setRequestProperty("Range", "bytes=$from-${from + many - 1}")
        val code = try { c.responseCode } catch (e: IOException) { c.disconnect(); throw e }
        if (code != 206) { c.disconnect(); throw IOException("HTTP $code") }
        return c.inputStream
    }
}
