package com.oneuibook.siren.next.browse

import android.content.Context
import android.net.ConnectivityManager

/** Whether this device has a network at all: what could not be loaded without one says so, and is asked for again when there is one. */
object Online {
    private val ASK: (Context) -> Boolean = { c -> runCatching { c.getSystemService(ConnectivityManager::class.java)?.activeNetwork != null }.getOrDefault(true) }

    /** (tests take the network away) */
    @Volatile internal var ask: (Context) -> Boolean = ASK
    fun there(c: Context): Boolean = ask(c)
    internal fun reset() { ask = ASK }

    /** How often a page that says there is no network looks for one, and how long a new one is given to answer. */
    const val LOOK_MS = 2_000L
    const val SETTLE_MS = 700L
}
