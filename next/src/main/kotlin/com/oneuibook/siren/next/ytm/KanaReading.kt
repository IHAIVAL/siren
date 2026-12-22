package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.kanaSame
import com.oneuibook.siren.next.core.wire

/** Whether a title in Latin letters can be the reading of a title in Japanese (core/siren-match, kana.rs). */
object KanaReading {
    fun same(a: String, b: String): Boolean = kanaSame(a.wire(), b.wire())
}
