package com.oneuibook.siren.next.watch.install

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.oneuibook.siren.next.core.ffi.WatchKey
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import javax.security.auth.x500.X500Principal

/**
 * The key a watch knows this phone by (docs/WATCH_INSTALL_PLAN.md 4.2): made inside the Android Keystore, where it signs and
 * does nothing else, and from where it cannot be read. Neither it nor its certificate goes into a log or a report. The core
 * asks for it in the middle of a call: nothing here throws.
 */
internal object PhoneKey : WatchKey {
    private const val ALIAS = "siren_adb_v1"
    private const val STORE = "AndroidKeyStore"

    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    @Synchronized
    private fun kept(): Pair<PrivateKey, X509Certificate>? = runCatching {
        val ks = store()
        if (!ks.containsAlias(ALIAS)) KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, STORE).run {
            initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS, KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(X500Principal("CN=Siren"))
                .build())
            generateKeyPair()
        }
        (ks.getKey(ALIAS, null) as PrivateKey) to (ks.getCertificate(ALIAS) as X509Certificate)
    }.getOrNull()

    override fun certificate(): ByteArray = kept()?.second?.encoded ?: ByteArray(0)
    override fun line(): ByteArray = (kept()?.second?.publicKey as? RSAPublicKey)?.let { adbLine(it, "Siren").toByteArray() } ?: ByteArray(0)
    override fun sign(message: ByteArray): ByteArray? = runCatching {
        Signature.getInstance("SHA256withRSA/PSS").run { initSign(kept()!!.first); update(message); sign() }
    }.getOrNull()

    fun made(): Boolean = runCatching { store().containsAlias(ALIAS) }.getOrDefault(false)
    /** The next install makes a new one, which no watch knows yet. */
    @Synchronized
    fun forget() { runCatching { store().deleteEntry(ALIAS) } }
}

/**
 * A public key as adb writes it (its `android_pubkey` struct, Base64) with the [name] the watch lists it by. The struct, all
 * little-endian: the modulus' length in 32-bit words, -1/n mod 2^32, the modulus n, (2^2048)^2 mod n, the exponent.
 */
internal fun adbLine(key: RSAPublicKey, name: String): String {
    val n = key.modulus
    require(n.bitLength() == BITS) { "RSA-$BITS only" }
    val word = BigInteger.ONE.shiftLeft(32)
    val b = ByteBuffer.allocate(4 + 4 + BITS / 8 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN)
    fun number(v: BigInteger) = b.put(ByteArray(BITS / 8).also { out ->
        v.toByteArray().reversed().take(out.size).forEachIndexed { i, x -> out[i] = x }
    })
    b.putInt(BITS / 32)
    b.putInt(word.subtract(n.modInverse(word)).toInt())
    number(n)
    number(BigInteger.ONE.shiftLeft(BITS * 2).mod(n))
    b.putInt(key.publicExponent.toInt())
    return Base64.getEncoder().encodeToString(b.array()) + " " + name
}

private const val BITS = 2048
