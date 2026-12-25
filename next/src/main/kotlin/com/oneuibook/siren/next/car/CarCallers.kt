package com.oneuibook.siren.next.car

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/**
 * The apps that may look through the library and start a song from outside (docs/ANDROID_AUTO_PLAN.md 5.7): Android Auto,
 * and the Google app, which speaks for it. An app is one of them by its package and its signing certificate together;
 * any other goes on getting an empty list.
 */
class CarCallers(private val c: Context, private val list: Map<String, Set<String>> = KNOWN) {
    /** [print]: the certificate the phone says it is signed with (SHA-256), for the self test. */
    data class Answer(val pkg: String, val ok: Boolean, val why: String, val print: String = "")

    private val asked = HashMap<Pair<String, Int>, Answer>()

    /** Every app that connected, and what it was told, for the self test. */
    fun answers(): List<Answer> = synchronized(asked) { asked.values.toList() }

    fun check(pkg: String, uid: Int): Answer = synchronized(asked) { asked.getOrPut(pkg to uid) { look(pkg, uid) } }

    private fun look(pkg: String, uid: Int): Answer {
        val known = list[pkg] ?: return Answer(pkg, false, "not on the list")
        val pm = c.packageManager
        // (the name is the caller's word, the uid the system's)
        if (pm.getPackagesForUid(uid)?.contains(pkg) != true) return Answer(pkg, false, "another app under this name")
        val signed = runCatching { pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo }.getOrNull()
            ?: return Answer(pkg, false, "signature not read")
        val by = signed.apkContentsSigners?.map { print(it.toByteArray()) }.orEmpty()
        val one = by.singleOrNull() ?: return Answer(pkg, false, by.size.toString() + " signers")
        return if (one in known) Answer(pkg, true, "known", one) else Answer(pkg, false, "another signature", one)
    }

    companion object {
        const val AUTO = "com.google.android.projection.gearhead"
        const val GOOGLE = "com.google.android.googlequicksearchbox"

        /**
         * The release certificates of the two, from Google's own sample (UAMP, `allowed_media_browser_callers.xml`,
         * Apache-2.0). Its debug certificates are left out: nobody's phone has those apps.
         */
        internal val KNOWN: Map<String, Set<String>> = mapOf(
            AUTO to setOf("fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf", "1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295"),
            GOOGLE to setOf("f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83"),
        )

        internal fun print(cert: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(cert).joinToString("") { "%02x".format(it) }
    }
}
