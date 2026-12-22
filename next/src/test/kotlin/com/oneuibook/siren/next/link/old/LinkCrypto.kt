package com.oneuibook.siren.next.link.old

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Every message between two Sirens is sealed with the group's key (AES-256-GCM, a random 12-byte nonce each, the
 * sender's device id in the authenticated data): a device without the 연결 코드 on the same Wi-Fi can neither read a
 * message nor make or change one. [Replay] drops a message seen before or older than a minute.
 */
class LinkCrypto(private val key: ByteArray, private val group: String, private val random: SecureRandom = SecureRandom()) {
    /** [plain] from device [from]: nonce + ciphertext and tag. */
    fun seal(from: String, plain: ByteArray): ByteArray {
        val nonce = ByteArray(NONCE).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD(aad(from))
        return nonce + c.doFinal(plain)
    }

    /** The message [box] says came from [from], or null when it was not sealed with this key by that device, or changed. */
    fun open(from: String, box: ByteArray): ByteArray? {
        if (box.size < NONCE + 16) return null
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, box, 0, NONCE))
            c.updateAAD(aad(from))
            c.doFinal(box, NONCE, box.size - NONCE)
        }.getOrNull()
    }

    private fun aad(from: String) = "siren-link-v1|$group|$from".toByteArray()

    /** Messages carry their wall-clock time and a random id: one seen already, or off by more than [WINDOW_MS], is dropped. */
    class Replay(private val clock: () -> Long) {
        private val seen = LinkedHashMap<Long, Long>()

        fun fresh(id: Long, ts: Long): Boolean {
            val now = clock()
            if (kotlin.math.abs(now - ts) > WINDOW_MS) return false
            val it = seen.entries.iterator()
            while (it.hasNext()) if (now - it.next().value > 2 * WINDOW_MS) it.remove() else break
            if (seen.containsKey(id)) return false
            seen[id] = now
            return true
        }
    }

    companion object {
        const val NONCE = 12
        const val WINDOW_MS = 60_000L
    }
}
