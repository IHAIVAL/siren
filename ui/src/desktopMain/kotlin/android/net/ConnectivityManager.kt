package android.net

/** The network, as far as the shared screens ask: there while a card other than the computer's own loop is up, never paid by the byte. */
object ConnectivityManager {
    val activeNetwork: Any? get() = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().asSequence().firstOrNull { it.isUp && !it.isLoopback }
    }.getOrNull()
    val isActiveNetworkMetered: Boolean get() = false
}
