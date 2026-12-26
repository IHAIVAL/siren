package com.oneuibook.siren.next.desktop

import org.json.JSONObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.time.Duration
import java.util.concurrent.CompletionStage
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Soloist's WebSocket on this computer; the port is known to nobody else. */
class SoloistSocket private constructor(private val client: HttpClient, private val socket: WebSocket) : AutoCloseable {
    /** False: it is gone. Waits until it is on its way: not for the window's thread. */
    @Synchronized fun send(command: String, name: String? = null, value: Long = 0): Boolean = try {
        val o = JSONObject().put("type", "command").put("command", command)
        if (name != null) o.put(name, value)
        socket.sendText(o.toString(), true).get(2, TimeUnit.SECONDS)
        true
    } catch (_: Exception) { false }

    override fun close() { socket.abort(); client.shutdownNow() }

    companion object {
        private const val MAX_MESSAGE = 4 shl 20

        /** null: nobody answers there (yet). [said] gets each message, [gone] is called when no more can come; both on a thread of the socket's. */
        fun open(port: Int, said: (String) -> Unit, gone: () -> Unit = {}): SoloistSocket? {
            // (never through the system's proxy: it is this computer)
            val client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).connectTimeout(Duration.ofSeconds(2)).build()
            return try {
                val s = client.newWebSocketBuilder().buildAsync(URI("ws://127.0.0.1:$port/"), object : WebSocket.Listener {
                    private val part = StringBuilder()
                    override fun onText(webSocket: WebSocket, text: CharSequence, last: Boolean): CompletionStage<*>? {
                        if (part.length + text.length <= MAX_MESSAGE) part.append(text)
                        if (last) { val all = part.toString(); part.setLength(0); runCatching { said(all) } }
                        webSocket.request(1)
                        return null
                    }
                    override fun onClose(webSocket: WebSocket, code: Int, reason: String): CompletionStage<*>? { gone(); return null }
                    override fun onError(webSocket: WebSocket, error: Throwable) = gone()
                }).get(3, TimeUnit.SECONDS)
                SoloistSocket(client, s)
            } catch (_: TimeoutException) { client.shutdownNow(); null } catch (_: ExecutionException) { client.shutdownNow(); null }
        }
    }
}
