package com.oneuibook.siren.next.net

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Music servers as the lists see them, for ui/'s own build, which has none (settings.netMusic() gives null). The PC app takes the phone's (desktop/build.gradle.kts). */
class NetMusic internal constructor() {
    data class Status(val scanning: Boolean = false)
    class Source internal constructor(val id: String) { fun label(): String = id }
    class Sources internal constructor() { fun list(): List<Source> = emptyList() }
    class Reach internal constructor() { val down: StateFlow<Set<String>> = MutableStateFlow(emptySet()) }
    class Cache internal constructor() { val changes: StateFlow<Int> = MutableStateFlow(0) }
    class Keep internal constructor() {
        val state: StateFlow<Int> = MutableStateFlow(0)
        @Suppress("UNUSED_PARAMETER") fun has(net: String): Boolean = false
        @Suppress("UNUSED_PARAMETER") fun wanted(net: String): Boolean = false
    }

    val sources = Sources()
    val reach = Reach()
    val cache = Cache()
    val keep = Keep()
    val status: StateFlow<Map<String, Status>> = MutableStateFlow(emptyMap())
    val lenders: StateFlow<Int> = MutableStateFlow(0)
    fun check() {}
    fun lent(song: com.oneuibook.siren.next.core.ffi.PhoneSong) = song
    @Suppress("UNUSED_PARAMETER") fun playable(net: String): Boolean = false
    @Suppress("UNUSED_PARAMETER") fun keepSongs(nets: List<String>, on: Boolean) {}
}
