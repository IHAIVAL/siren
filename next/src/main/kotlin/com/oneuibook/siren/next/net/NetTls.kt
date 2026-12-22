package com.oneuibook.siren.next.net

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

/**
 * The encrypted connections to one server (plan 7). Without a [pin] its certificate must be one the phone trusts and be
 * made out to [host], as everywhere else in the app. A home server usually has a certificate of its own making: it is
 * refused ([NetError.CERT], with its fingerprint), and the user may then say "이 서버만 신뢰". The fingerprint is
 * the [pin], and from then on this server, and no other connection of the app, must show exactly that certificate
 * ([NetError.CERT_CHANGED] when it shows another).
 *
 * TLS 1.2 or newer. One [SSLContext], so later connections go on with an earlier one's session.
 */
class NetTls(private val host: String, private val port: Int, private val pin: String = "", private val system: X509ExtendedTrustManager = SYSTEM) {
    /** The same, with no session of an earlier connection to go on with. */
    fun afresh() = NetTls(host, port, pin, system)

    private class Refused(val fingerprint: String, val changed: Boolean, cause: Throwable?) : CertificateException("certificate refused", cause)

    private val trust = object : X509ExtendedTrustManager() {
        private fun check(chain: Array<X509Certificate>, normal: () -> Unit) {
            val f = fingerprint(chain.firstOrNull() ?: throw CertificateException("no certificate"))
            if (pin.isNotEmpty()) {
                if (!f.equals(pin, true)) throw Refused(f, true, null)
                return
            }
            try { normal() } catch (e: CertificateException) { throw Refused(f, false, e) }
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) =
            check(chain) { system.checkServerTrusted(chain, authType, socket) }
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) =
            check(chain) { system.checkServerTrusted(chain, authType, engine) }
        // (without the connection the name can't be checked: only the exact certificate would do)
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) =
            check(chain) { throw CertificateException("no host to check") }
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, socket: Socket) = throw CertificateException("client")
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String, engine: SSLEngine) = throw CertificateException("client")
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = throw CertificateException("client")
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val factory by lazy { SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), null) }.socketFactory }

    /** [plain] with TLS on it, the handshake done; it closes with it. [protocols]: the versions offered. */
    fun wrap(plain: Socket, protocols: List<String> = VERSIONS): SSLSocket {
        // (host and port are what a session is kept and found by; the phone's TLS asks [plain] for the port, see [connect])
        val s = factory.createSocket(plain, host.trim('[', ']'), port, true) as SSLSocket
        try {
            s.enabledProtocols = protocols.filter { it in s.supportedProtocols }.toTypedArray()
            // (the name is only checked for a certificate the phone trusts: a pinned one is known by itself)
            if (pin.isEmpty()) s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
            s.startHandshake()
            return s
        } catch (e: IOException) {
            runCatching { s.close() }
            val r = generateSequence<Throwable>(e) { it.cause }.take(8).filterIsInstance<Refused>().firstOrNull() ?: throw e
            throw NetError(if (r.changed) NetError.CERT_CHANGED else NetError.CERT, "the server's certificate is not trusted", e, r.fingerprint)
        }
    }

    companion object {
        val VERSIONS = listOf("TLSv1.3", "TLSv1.2")

        /** SHA-256 of the whole certificate, lower-case hex. */
        fun fingerprint(c: X509Certificate): String =
            MessageDigest.getInstance("SHA-256").digest(c.encoded).joinToString("") { "%02x".format(it) }

        /** The phone's own (it follows network_security_config.xml: the system's certificates only). */
        private val SYSTEM: X509ExtendedTrustManager by lazy { trustOf(null) }

        /** Trusts what [store] holds (null: the phone's own). */
        internal fun trustOf(store: KeyStore?): X509ExtendedTrustManager =
            TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
                .trustManagers.filterIsInstance<X509ExtendedTrustManager>().first()

        const val CONNECT_MS = 8_000
        const val READ_MS = 30_000

        /**
         * A connection to [host]:[port]; [NetError.UNREACHABLE] when there is none to be had. [partOf]: the port of the
         * connection it belongs to, for an FTP data connection, which must go on with that one's TLS session: Conscrypt
         * looks for a session under the port the socket gives as its own.
         */
        fun connect(host: String, port: Int, partOf: Int = port): Socket {
            val s = object : Socket() { override fun getPort(): Int = if (isConnected) partOf else super.getPort() }
            try {
                s.connect(InetSocketAddress(host.trim('[', ']'), port), CONNECT_MS)
                s.soTimeout = READ_MS
                s.tcpNoDelay = true
                s.keepAlive = true
                return s
            } catch (e: IOException) {
                runCatching { s.close() }
                throw NetError(NetError.UNREACHABLE, "cannot reach the server", e)
            }
        }

        /** Whether [e] says the server doesn't speak TLS the way it was asked to (not that its certificate is refused). */
        fun noTls(e: Throwable): Boolean = e is SSLException && e !is javax.net.ssl.SSLPeerUnverifiedException
    }
}
