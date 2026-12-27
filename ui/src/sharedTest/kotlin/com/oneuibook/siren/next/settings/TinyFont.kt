package com.oneuibook.siren.next.settings

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

/** A font file made here for the tests of both apps: every letter it has is one filled box, and no more is in it. */
object TinyFont {
    private const val EM = 1000

    /** [has] as boxes [wide] of a letter size wide; its line goes [up] above the ground line and [down] below it. */
    fun of(has: String, wide: Float = 0.5f, up: Float = 0.9f, down: Float = 0.25f, weight: Int = 400, name: String = "Tiny"): ByteArray {
        val letters = has.toSortedSet().toList()
        val advance = (wide * EM).toInt()
        val a = (up * EM).toInt(); val d = (down * EM).toInt()
        val n = letters.size + 2   // (.notdef and a space first)
        val x = 40; val x2 = advance - 40; val top = 700
        val box = bytes { short(1); short(x); short(0); short(x2); short(top); short(3); short(0)
            repeat(4) { byte(1) }
            short(x); short(0); short(x2 - x); short(0)
            short(0); short(top); short(0); short(-top) }
        val size = (box.size + 3) / 4 * 4
        val tables = sortedMapOf(
            "head" to bytes { int(0x10000); int(0x10000); int(0); int(0x5F0F3CF5); short(3); short(EM); repeat(4) { int(0) }
                short(0); short(0); short(advance); short(top); short(if (weight >= 700) 1 else 0); short(8); short(2); short(1); short(0) },
            "hhea" to bytes { int(0x10000); short(a); short(-d); short(0); short(advance); short(0); short(0); short(advance)
                short(1); repeat(6) { short(0) }; short(0); short(1) },
            "maxp" to bytes { int(0x10000); short(n); short(4); short(1); short(0); short(0); short(1); repeat(8) { short(0) } },
            "OS/2" to bytes { short(3); short(advance); short(weight); short(5); short(0); repeat(10) { short(0) }; short(0); repeat(10) { byte(0) }
                repeat(4) { int(0) }; "TINY".forEach { byte(it.code) }; short(if (weight >= 700) 0x20 else 0x40); short(letters.first().code); short(letters.last().code)
                short(a); short(-d); short(0); short(a); short(d); int(1); int(0); short(500); short(700); short(0); short(32); short(1) },
            "hmtx" to bytes { short(advance); short(x); repeat(n - 1) { short(if (it == 0) 0 else x) } },
            "cmap" to cmap(letters),
            "loca" to bytes { int(0); int(0); for (i in 0..n - 2) int(i * size) },
            "glyf" to bytes { repeat(n - 2) { box.forEach { byte(it.toInt()) }; repeat(size - box.size) { byte(0) } } },
            "name" to bytes { val t = name.toByteArray(Charsets.UTF_16BE); val r = "Regular".toByteArray(Charsets.UTF_16BE)
                val all = listOf(1 to t, 2 to r, 4 to t, 6 to t)
                short(0); short(all.size); short(6 + 12 * all.size)
                var at = 0
                for ((id, s) in all) { short(3); short(1); short(0x409); short(id); short(s.size); short(at); at += s.size }
                for ((_, s) in all) write(s) },
            "post" to bytes { int(0x30000); repeat(7) { int(0) } },
        )
        return bytes {
            int(0x10000); short(tables.size); short(128); short(3); short(tables.size * 16 - 128)
            var at = 12 + 16 * tables.size
            for ((tag, t) in tables) {
                tag.forEach { byte(it.code) }; int(sum(t)); int(at); int(t.size)
                at += (t.size + 3) / 4 * 4
            }
            for (t in tables.values) { write(t); repeat((4 - t.size % 4) % 4) { byte(0) } }
        }
    }

    /** Format 4: a part for each letter, and the space's before them all. */
    private fun cmap(letters: List<Char>): ByteArray {
        val all = listOf(' ' to 1) + letters.mapIndexed { i, c -> c to i + 2 }
        val parts = all.size + 1
        return bytes {
            short(0); short(1); short(3); short(1); int(12)
            val high = Integer.highestOneBit(parts)
            short(4); short(16 + 8 * parts); short(0); short(parts * 2); short(high * 2); short(Integer.numberOfTrailingZeros(high)); short((parts - high) * 2)
            all.forEach { short(it.first.code) }; short(0xFFFF); short(0)
            all.forEach { short(it.first.code) }; short(0xFFFF)
            all.forEach { short(it.second - it.first.code) }; short(1)
            repeat(parts) { short(0) }
        }
    }

    private fun sum(t: ByteArray): Int {
        var s = 0
        for (i in 0 until (t.size + 3) / 4) for (b in 0..3) s += (t.getOrElse(i * 4 + b) { 0 }.toInt() and 0xFF) shl (24 - 8 * b)
        return s
    }

    private fun bytes(of: DataOutputStream.() -> Unit) = ByteArrayOutputStream().also { DataOutputStream(it).of() }.toByteArray()
    private fun DataOutputStream.short(v: Int) = writeShort(v)
    private fun DataOutputStream.int(v: Int) = writeInt(v)
    private fun DataOutputStream.byte(v: Int) = writeByte(v)
}
