package com.oneuibook.siren.next.apple

import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Apple Music's answers kept (0.0.17 Apple home H3, as Spotify's lists are): a page draws what was kept at once and asks
 * Apple again behind it, so it is not empty while the web player comes up. In memory, and one file per address in the
 * app's cache folder ("apple_keep"); gone when Apple Music is signed out. Disk reads and writes off the main thread.
 */
object AppleKeep {
    private val mem = ConcurrentHashMap<String, JSONObject>()
    @Volatile private var dir: File? = null

    /** Where the files go (the app's cache folder); the first caller sets it. */
    fun use(cacheDir: File) {
        if (dir == null) dir = File(cacheDir, "apple_keep")
    }

    private fun file(path: String): File? = dir?.let { File(it, name(path)) }

    fun name(path: String): String = MessageDigest.getInstance("SHA-1").digest(path.toByteArray()).joinToString("") { "%02x".format(it) }.take(24) + ".json"

    /** What is kept in memory for [path] (main thread is fine). */
    fun memory(path: String): JSONObject? = mem[path]

    /** What is kept for [path], from memory or the disk (off the main thread). */
    fun saved(path: String): JSONObject? = mem[path] ?: file(path)?.takeIf { it.isFile }
        ?.let { f -> runCatching { JSONObject(f.readText()) }.getOrNull() }?.also { mem[path] = it }

    /** Keeps Apple's answer for [path] (off the main thread). */
    fun put(path: String, o: JSONObject) {
        mem[path] = o
        val f = file(path) ?: return
        runCatching { f.parentFile?.mkdirs(); f.writeText(o.toString()) }
    }

    /** Signed out: nothing of the account stays. */
    fun clear() {
        mem.clear()
        // (a few small files; at once, so nothing of the account is read back after this)
        dir?.listFiles()?.forEach { it.delete() }
    }
}
