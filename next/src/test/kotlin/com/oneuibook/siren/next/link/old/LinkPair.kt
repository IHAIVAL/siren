package com.oneuibook.siren.next.link.old

import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pairing a Siren into the group with a one-time 6-digit code (2.9.5, user 12-14 "코드 6자리까지 줄여도"). Six digits
 * are too few to be a key (a recorded message would give them away in a second), so the code only proves, once, that
 * the two devices are the ones the person holds; the group secret ([LinkCode.newSecret]) then goes from the device
 * showing the code (host) to the one it was typed on (joiner) under a fresh key.
 *
 * The way is Bluetooth's "passkey entry" (Core spec, LE Secure Connections): a P-256 ECDH key agreement (on every
 * Android from minSdk 31; X25519 needs API 33), then the code's
 * 20 bits one at a time, each side committing to a bit with a random 16-byte nonce before either shows its nonce. A
 * device in the middle has to guess each bit before it learns it: it gets through with a chance of 1 in 2^20 and the
 * attempt shows as a failure, after which the host drops the code. A device only listening learns nothing (the key
 * agreement). The session key is HKDF of the shared secret salted with the hash of everything sent; the joiner proves
 * it holds it before the host sends the group secret, sealed with AES-256-GCM.
 *
 * Messages: 4 bytes of length and the bytes, at most [MAX_MESSAGE]. Runs on a background thread over a socket's
 * streams (or any pair, in tests); every failure is a [Failed].
 */
object LinkPair {
    const val DIGITS = 6
    const val BITS = 20
    const val NONCE = 16
    const val MAX_MESSAGE = 4096
    /** How long a code shown on the host can be used. */
    const val CODE_MS = 180_000L
    /** A group secret's size: 32 random bytes, or a 2.9.0 group's 20-character code. */
    const val MIN_SECRET = 16
    const val MAX_SECRET = 64
    private val MAGIC = "SLP1".toByteArray()

    class Failed(why: String) : Exception(why)

    fun makeCode(random: SecureRandom = SecureRandom()): String = "%06d".format(random.nextInt(1_000_000))

    /** What the user typed as a code (spaces and dashes ignored), or null. */
    fun normalize(typed: String): String? = typed.filter { !it.isWhitespace() && it != '-' }.takeIf { it.length == DIGITS && it.all { c -> c in '0'..'9' } }

    /** "123 456", as it is shown. */
    fun format(code: String): String = if (code.length == DIGITS) code.substring(0, 3) + " " + code.substring(3) else code

    /** The device showing [code] and holding [secret]: returns when the other side typed the same code and got the secret. */
    fun host(inp: DataInputStream, out: DataOutputStream, code: String, secret: ByteArray, random: SecureRandom = SecureRandom()) {
        if (secret.size !in MIN_SECRET..MAX_SECRET) throw Failed("secret")
        val t = Transcript()
        val mine = keyPair()
        val myPub = mine.public.encoded
        val theirPub = hello(t.got(read(inp)))
        send(out, t.sent(MAGIC + myPub))
        if (theirPub.contentEquals(myPub)) throw Failed("same key")
        val bits = bits(code)
        for (i in 0 until BITS) {
            val cj = t.got(read(inp))
            val nh = ByteArray(NONCE).also(random::nextBytes)
            send(out, t.sent(commit(nh, "H", myPub, theirPub, bits[i])))
            val nj = t.got(read(inp))
            if (!MessageDigest.isEqual(cj, commit(nj, "J", theirPub, myPub, bits[i]))) throw Failed("code")
            send(out, t.sent(nh))
        }
        val k = sessionKey(mine, theirPub, t.hash())
        val th = t.hash()
        val proof = read(inp)
        if (!MessageDigest.isEqual(proof, LinkCode.hmac(k, "siren-pair-v1 joiner".toByteArray() + th))) throw Failed("proof")
        val nonce = ByteArray(12).also(random::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, nonce))
        c.updateAAD("siren-pair-v1 secret".toByteArray() + th)
        send(out, nonce + c.doFinal(secret))
    }

    /** The device the user typed [code] on: the group secret, or [Failed]. */
    fun join(inp: DataInputStream, out: DataOutputStream, code: String, random: SecureRandom = SecureRandom()): ByteArray {
        val t = Transcript()
        val mine = keyPair()
        val myPub = mine.public.encoded
        send(out, t.sent(MAGIC + myPub))
        val theirPub = hello(t.got(read(inp)))
        if (theirPub.contentEquals(myPub)) throw Failed("same key")
        val bits = bits(code)
        for (i in 0 until BITS) {
            val nj = ByteArray(NONCE).also(random::nextBytes)
            send(out, t.sent(commit(nj, "J", myPub, theirPub, bits[i])))
            val ch = t.got(read(inp))
            send(out, t.sent(nj))
            val nh = t.got(read(inp))
            if (!MessageDigest.isEqual(ch, commit(nh, "H", theirPub, myPub, bits[i]))) throw Failed("code")
        }
        val k = sessionKey(mine, theirPub, t.hash())
        val th = t.hash()
        send(out, LinkCode.hmac(k, "siren-pair-v1 joiner".toByteArray() + th))
        val box = read(inp)
        if (box.size < 12 + 16) throw Failed("secret")
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, box, 0, 12))
            c.updateAAD("siren-pair-v1 secret".toByteArray() + th)
            c.doFinal(box, 12, box.size - 12)
        }.getOrElse { throw Failed("secret") }.also { if (it.size !in MIN_SECRET..MAX_SECRET) throw Failed("secret") }
    }

    /** The code's bits, lowest first. */
    fun bits(code: String): IntArray {
        val v = normalize(code)?.toInt() ?: throw Failed("not a code")
        return IntArray(BITS) { (v shr it) and 1 }
    }

    /** A commitment to [bit] by [role] with [nonce] over both public keys, the committer's first. */
    fun commit(nonce: ByteArray, role: String, own: ByteArray, other: ByteArray, bit: Int): ByteArray =
        LinkCode.hmac(nonce, "siren-pair-v1 commit $role".toByteArray() + own + other + byteArrayOf(bit.toByte()))

    private fun keyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun hello(m: ByteArray): ByteArray {
        if (m.size < MAGIC.size + 64 || !m.copyOf(MAGIC.size).contentEquals(MAGIC)) throw Failed("hello")
        return m.copyOfRange(MAGIC.size, m.size)
    }

    private fun sessionKey(mine: KeyPair, theirPub: ByteArray, th: ByteArray): ByteArray {
        val pub: PublicKey = runCatching { KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(theirPub)) }.getOrElse { throw Failed("key") }
        val z = runCatching { KeyAgreement.getInstance("ECDH").apply { init(mine.private); doPhase(pub, true) }.generateSecret() }.getOrElse { throw Failed("key") }
        if (z.all { it == 0.toByte() }) throw Failed("key")
        return LinkCode.hkdf(z, "siren-pair-v1 key", 32, salt = th)
    }

    private fun send(out: DataOutputStream, m: ByteArray) {
        runCatching { out.writeInt(m.size); out.write(m); out.flush() }.getOrElse { throw Failed("closed") }
    }

    private fun read(inp: DataInputStream): ByteArray {
        val n = runCatching { inp.readInt() }.getOrElse { throw Failed("closed") }
        if (n <= 0 || n > MAX_MESSAGE) throw Failed("size")
        return ByteArray(n).also { b -> runCatching { inp.readFully(b) }.getOrElse { throw Failed("closed") } }
    }

    /** Everything sent and received, in order, hashed: both sides see the same order. */
    private class Transcript {
        private val md = MessageDigest.getInstance("SHA-256")
        fun sent(m: ByteArray): ByteArray = m.also { add(it) }
        fun got(m: ByteArray): ByteArray = m.also { add(it) }
        private fun add(m: ByteArray) { md.update(byteArrayOf((m.size shr 8).toByte(), m.size.toByte())); md.update(m) }
        fun hash(): ByteArray = (md.clone() as MessageDigest).digest()
    }
}
