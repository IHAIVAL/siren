package com.oneuibook.siren.next.link.old

import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Siren 링크 (docs/SIREN_LINK_PLAN.md §3): one person's Sirens share a group secret. Everything comes from it by
 * HKDF-SHA256, on the device: the group's public tag (how the devices find each other on the Wi-Fi, [group]) and the
 * AES-256 key every message is sealed with ([key]). No account, no server.
 *
 * 2.9.5 (user 12-14 "코드 6자리까지 줄여도"): the secret is 32 random bytes made on the first device and handed to each
 * other one when it is paired with a one-time 6-digit code ([LinkPair]). Was 2.9.0: the secret was a 20-character 연결
 * 코드 typed on every device; a group made so keeps working, its code's characters being its secret ([normalize] reads
 * the kept code).
 */
object LinkCode {
    const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
    const val LENGTH = 20

    /** What the user typed, as a code: case and the dashes and spaces between groups ignored; null when it is not one. */
    fun normalize(typed: String): String? {
        val c = typed.uppercase().filter { !it.isWhitespace() && it != '-' }
        return c.takeIf { it.length == LENGTH && it.all { ch -> ch in ALPHABET } }
    }

    /** The key that seals every message of the group (AES-256-GCM, [LinkCrypto]). */
    fun key(code: String): ByteArray = key(code.toByteArray())
    fun key(secret: ByteArray): ByteArray = hkdf(secret, "siren-link-v1 key", 32)

    /** The group's tag, 12 hex characters, in each device's Wi-Fi service name; tells nothing about the key. */
    fun group(code: String): String = group(code.toByteArray())
    fun group(secret: ByteArray): String = hkdf(secret, "siren-link-v1 group", 6).joinToString("") { "%02x".format(it) }

    /** A new group secret (2.9.5): 32 random bytes. */
    fun newSecret(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(SECRET).also(random::nextBytes)
    const val SECRET = 32

    fun hkdf(code: String, info: String, length: Int): ByteArray = hkdf(code.toByteArray(), info, length)

    /** RFC 5869 with HMAC-SHA256: the secret is the input key, a fixed salt, [info] names what is made. */
    fun hkdf(secret: ByteArray, info: String, length: Int, salt: ByteArray = "siren-link-v1 salt".toByteArray()): ByteArray {
        val prk = hmac(salt, secret)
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

    fun hmac(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)
}
