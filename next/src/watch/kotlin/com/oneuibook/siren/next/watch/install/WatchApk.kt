package com.oneuibook.siren.next.watch.install

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.settings.Updater
import java.io.File
import java.security.MessageDigest

/**
 * The watch app of this very build, which came inside this phone app (next/build.gradle.kts, "the watch app"), looked through
 * before it goes anywhere (docs/WATCH_INSTALL_PLAN.md 5): [bytes] are what was looked at, and what is sent.
 */
internal class WatchApk(val bytes: ByteArray, val pkg: String, val build: Long) {
    /** The SHA-256 of [bytes]. */
    val sum: String by lazy { sum(bytes) }

    /** Why it is not sent. */
    enum class Wrong { NOT_INSIDE, CHANGED, UNREADABLE, OLD_PHONE, PACKAGE, KEY, BUILD }

    /** What an app says of itself: its package, the SHA-256 of its signing certificates, its versionCode. */
    data class Of(val pkg: String, val keys: Set<String>, val build: Long)

    companion object {
        private const val APK = "watch/siren-watch.apk"
        private const val SUM = "watch/siren-watch.apk.sha256"
        /** The watch app's own minSdk (wear/build.gradle.kts): an older phone cannot read it. */
        private const val READABLE_SDK = 33

        /** Test builds of a PC (debug) have none inside. */
        fun inside(c: Context): Boolean = runCatching { c.assets.list("watch").orEmpty().contains(APK.substringAfter('/')) }.getOrDefault(false)

        /** The watch app and null, or null and why not. Reads files: not for the main thread. */
        fun take(c: Context): Pair<WatchApk?, Wrong?> {
            if (!inside(c)) return null to Wrong.NOT_INSIDE
            val (bytes, sum) = runCatching { c.assets.open(APK).use { it.readBytes() } to c.assets.open(SUM).use { it.readBytes() }.decodeToString() }
                .getOrElse { return null to Wrong.UNREADABLE }
            // (the system reads an APK from a file only: these bytes written out, read, and away again)
            val pm = c.packageManager
            val f = File(c.cacheDir, "siren-watch-check.apk")
            val it = try { f.writeBytes(bytes); pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES)?.let(::of) } catch (_: Exception) { null } finally { f.delete() }
            val me = runCatching { of(pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES)) }.getOrNull()
            val w = wrong(bytes, sum, it, me, BuildConfig.VERSION_CODE.toLong())
            return if (w != null || it == null) null to (if (w == Wrong.UNREADABLE && Build.VERSION.SDK_INT < READABLE_SDK) Wrong.OLD_PHONE else w) else WatchApk(bytes, it.pkg, it.build) to null
        }

        private fun sum(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { b -> "%02x".format(b) }

        private fun of(p: PackageInfo) = Of(p.packageName, Updater.signers(p), p.longVersionCode)

        /** What is wrong with [bytes], which say [it] of themselves, for the phone app [me] of build [build]; null: nothing. */
        fun wrong(bytes: ByteArray, sum: String, it: Of?, me: Of?, build: Long): Wrong? = when {
            sum(bytes) != sum.trim() -> Wrong.CHANGED
            it == null || me == null -> Wrong.UNREADABLE
            it.pkg != me.pkg -> Wrong.PACKAGE
            it.keys.none { k -> k in me.keys } -> Wrong.KEY
            it.build != build -> Wrong.BUILD
            else -> null
        }
    }
}
