package com.oneuibook.siren.next.link

import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Siren 링크 (docs/SIREN_LINK_PLAN.md §3): one person's Sirens are tied together by a 연결 코드 made on the first device
 * and typed once on each other one. 20 characters from 32 that are not confused with each other (no 0/O, 1/I): 100 random
 * bits. Everything else comes from it by HKDF-SHA256, on the device: the group's public tag (how the devices find each
 * other on the Wi-Fi, [group]) and the AES-256 key every message is sealed with ([key]). No account, no server.
 */
object LinkCode {
    const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val LENGTH = 20

    fun make(random: SecureRandom = SecureRandom()): String = buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** What the user typed, as a code: case and the dashes and spaces between groups ignored; null when it is not one. */
    fun normalize(typed: String): String? {
        val c = typed.uppercase().filter { !it.isWhitespace() && it != '-' }
        return c.takeIf { it.length == LENGTH && it.all { ch -> ch in ALPHABET } }
    }

    /** "ABCD-EFGH-JKLM-NPQR-STUV": five groups of four, as it is shown and read out. */
    fun format(code: String): String = code.chunked(4).joinToString("-")

    /** The key that seals every message of the group (AES-256-GCM, [LinkCrypto]). */
    fun key(code: String): ByteArray = hkdf(code, "siren-link-v1 key", 32)

    /** The group's tag, 12 hex characters, in each device's Wi-Fi service name; tells nothing about the key. */
    fun group(code: String): String = hkdf(code, "siren-link-v1 group", 6).joinToString("") { "%02x".format(it) }

    /** RFC 5869 with HMAC-SHA256: the code is the input key, a fixed salt, [info] names what is made. */
    fun hkdf(code: String, info: String, length: Int): ByteArray {
        val prk = hmac("siren-link-v1 salt".toByteArray(), code.toByteArray())
        val out = java.io.ByteArrayOutputStream()
        var t = ByteArray(0)
        var i = 1
        while (out.size() < length) {
            t = hmac(prk, t + info.toByteArray() + byteArrayOf(i.toByte()))
            out.write(t)
            i++
        }
        return out.toByteArray().copyOf(length)
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
}
