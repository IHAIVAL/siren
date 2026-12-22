package com.oneuibook.siren.next.core

import android.net.http.X509TrustManagerExtensions
import com.oneuibook.siren.next.core.ffi.NotTrusted
import com.oneuibook.siren.next.core.ffi.ServerTrust
import com.oneuibook.siren.next.core.ffi.netOpen
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * The phone's own judgement of a server's certificates for the core's connections (core/siren-net, trust.rs): the trust
 * manager every other connection of the app uses, so `network_security_config` holds for them too. That the certificate is
 * the server's own (its name, its key) the core checks.
 */
class PhoneTrust(private val judge: (chain: Array<X509Certificate>, host: String) -> Unit) : ServerTrust {
    override fun check(chain: List<ByteArray>, host: String) {
        try {
            val f = CertificateFactory.getInstance("X.509")
            judge(chain.map { f.generateCertificate(it.inputStream()) as X509Certificate }.toTypedArray(), host)
        } catch (e: Exception) {
            throw NotTrusted.Refused()
        }
    }

    companion object {
        /** Before the core's first request. */
        fun open() {
            val extensions by lazy {
                val all = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }.trustManagers
                X509TrustManagerExtensions(all.first { it is X509TrustManager } as X509TrustManager)
            }
            // (the key's kind is not looked at by the phone's check, but it must be there)
            netOpen(System.getProperty("http.agent").orEmpty().wire(), PhoneTrust { chain, host -> extensions.checkServerTrusted(chain, "RSA", host) })
        }
    }
}
