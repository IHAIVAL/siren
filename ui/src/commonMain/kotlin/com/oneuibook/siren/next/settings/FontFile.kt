package com.oneuibook.siren.next.settings

import java.io.File
import java.io.RandomAccessFile

/**
 * What a font file says of itself, read here byte by byte before any of the system's own code opens it: that is native, and a
 * broken file can end the app there. Null: this is no font, or one that is cut off.
 */
class FontFile private constructor(
    /** Its own weight (400 regular, 700 bold). */
    val weight: Int,
    /** The weights it can take, where it has an axis for them. */
    val weights: IntRange?,
    /** How high its line is, in letter sizes. */
    val line: Float,
) {
    companion object {
        /** The largest file taken. */
        const val MAX_BYTES = 40L * 1024 * 1024
        val KINDS = listOf("ttf", "otf", "ttc")
        /** From this line height on, letters may be cut off where a row's height is set. */
        const val TALL = 1.45f

        private const val COLLECTION = 0x74746366   // "ttcf"
        private val FONTS = setOf(0x00010000, 0x4F54544F, 0x74727565)   // TrueType, "OTTO", "true"
        private val NEEDED = listOf("head", "hhea", "maxp", "cmap", "hmtx")

        fun read(f: File): FontFile? = runCatching { RandomAccessFile(f, "r").use { read(it) } }.getOrNull()

        private fun read(r: RandomAccessFile): FontFile? {
            val size = r.length()
            if (size !in 12..MAX_BYTES) return null
            var kind = r.readInt()
            if (kind == COLLECTION) {
                r.readInt()
                if (r.readInt() < 1) return null
                r.seek(r.readInt().toLong() and 0xFFFFFFFFL)
                kind = r.readInt()
            }
            if (kind !in FONTS) return null
            val count = r.readUnsignedShort()
            r.skipBytes(6)
            val at = HashMap<String, Long>()
            repeat(count) {
                val tag = ByteArray(4).also(r::readFully).toString(Charsets.ISO_8859_1)
                r.readInt()
                val from = r.readInt().toLong() and 0xFFFFFFFFL
                val length = r.readInt().toLong() and 0xFFFFFFFFL
                // (a file cut off names parts that lie past its end)
                if (from + length > size) return null
                at[tag] = from
            }
            if (!at.keys.containsAll(NEEDED)) return null
            r.seek(at.getValue("head") + 18)
            val em = r.readUnsignedShort()
            if (em !in 16..16384) return null
            r.seek(at.getValue("maxp") + 4)
            if (r.readUnsignedShort() == 0) return null
            r.seek(at.getValue("hhea") + 4)
            val line = (r.readShort() - r.readShort() + maxOf(0, r.readShort().toInt())) / em.toFloat()
            val weight = at["OS/2"]?.let { r.seek(it + 4); r.readUnsignedShort() }?.takeIf { it in 1..1000 } ?: 400
            return FontFile(weight, at["fvar"]?.let { weights(r, it) }, line)
        }

        private fun weights(r: RandomAccessFile, at: Long): IntRange? {
            r.seek(at + 4)
            val axes = at + r.readUnsignedShort()
            r.skipBytes(2)
            val count = r.readUnsignedShort()
            val size = r.readUnsignedShort()
            for (i in 0 until count) {
                r.seek(axes + i.toLong() * size)
                if (ByteArray(4).also(r::readFully).toString(Charsets.ISO_8859_1) != "wght") continue
                val least = r.readInt() shr 16
                r.readInt()
                return (least..(r.readInt() shr 16)).takeIf { it.first < it.last }
            }
            return null
        }
    }
}
