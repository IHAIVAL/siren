package com.oneuibook.siren.next.playback

import android.content.SharedPreferences
import com.oneuibook.siren.next.core.ffi.Usable
import com.oneuibook.siren.next.core.ffi.looksIn
import com.oneuibook.siren.next.core.ffi.playOrder
import com.oneuibook.siren.next.core.ffi.playOrderKept
import com.oneuibook.siren.next.core.ffi.playsFrom
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.core.ffi.Source as CoreSource

/**
 * 재생 우선순위 (docs/UNIFIED_MODE_PLAN.md §4.2, user 12-13 "스포티-유튭뮤-내기기"): the order the sources are asked in for a
 * song that several have, or that its own can't play. The user's to change, Settings > 재생; the rules are the core's
 * (siren-play's resolve.rs).
 */
object PlayOrder {
    const val PREF = "play_order"

    /** As it is kept ("" until changed). */
    fun kept(prefs: SharedPreferences): String = prefs.getString(PREF, null).wire()

    fun of(prefs: SharedPreferences): List<Source> = playOrder(kept(prefs)).map { it.app() }

    fun set(prefs: SharedPreferences, order: List<Source>) = prefs.edit().putString(PREF, playOrderKept(order.map { it.core() })).apply()

    /** Of the sources a row [has], the one it plays from; null when it has none. [now]: which can play. */
    fun from(has: List<Source>, prefs: SharedPreferences, now: Usable): Source? = playsFrom(has.map { it.core() }, kept(prefs), now)?.app()

    /** Where the same song is looked for when it can't play from [tried]. */
    fun others(tried: Source, prefs: SharedPreferences, now: Usable): List<Source> = looksIn(listOf(tried.core()), kept(prefs), now).map { it.app() }

    private fun Source.core() = CoreSource.entries[ordinal]
    private fun CoreSource.app() = Source.entries[ordinal]
}
