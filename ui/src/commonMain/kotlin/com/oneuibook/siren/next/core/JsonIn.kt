package com.oneuibook.siren.next.core

import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.io.Reader

/**
 * A long JSON text read piece by piece, so a file of a hundred megabytes is never whole in memory. The calls are those of
 * Android's own JsonReader, which the PC does not have, and it is as strict: what is no JSON is an [IOException].
 */
class JsonIn(private val from: Reader) : Closeable {
    enum class Kind { OBJECT, OBJECT_END, ARRAY, ARRAY_END, NAME, STRING, NUMBER, BOOLEAN, NULL, END }

    private enum class In { START, DONE, ARRAY_FIRST, ARRAY_MORE, OBJECT_FIRST, OBJECT_MORE, VALUE }

    private val buf = CharArray(8192)
    private var at = 0
    private var end = 0
    private val open = ArrayDeque<In>().apply { add(In.START) }
    private var kind: Kind? = null
    /** The number or word [peek] read already. */
    private var word = ""

    /** What comes next. */
    fun peek(): Kind = kind ?: next().also { kind = it }

    private fun next(): Kind {
        when (open.last()) {
            In.START -> {
                if (more() && buf[at] == '\uFEFF') at++
                open[open.lastIndex] = In.DONE
                return value(solid()).also { if (it != Kind.OBJECT && it != Kind.ARRAY) bad("neither a list nor an object") }
            }
            In.DONE -> { if (blank()) bad("more after the end"); return Kind.END }
            In.ARRAY_FIRST -> { open[open.lastIndex] = In.ARRAY_MORE; val c = solid(); return if (c == ']') Kind.ARRAY_END else value(c) }
            In.ARRAY_MORE -> return when (solid()) { ']' -> Kind.ARRAY_END; ',' -> value(solid()); else -> bad("a list not ended") }
            In.OBJECT_FIRST, In.OBJECT_MORE -> {
                val first = open.last() == In.OBJECT_FIRST
                var c = solid()
                if (c == '}') return Kind.OBJECT_END
                if (!first) { if (c != ',') bad("an object not ended"); c = solid() }
                if (c != '"') bad("no name")
                open[open.lastIndex] = In.VALUE
                return Kind.NAME
            }
            In.VALUE -> { if (solid() != ':') bad("no colon"); open[open.lastIndex] = In.OBJECT_MORE; return value(solid()) }
        }
    }

    private fun value(c: Char): Kind = when (c) {
        '{' -> Kind.OBJECT
        '[' -> Kind.ARRAY
        '"' -> Kind.STRING
        else -> {
            val b = StringBuilder().append(c)
            while (more() && (buf[at].isLetterOrDigit() || buf[at] in "+-.")) { if (b.length > 400) bad("a word too long"); b.append(buf[at++]) }
            word = b.toString()
            when {
                word == "true" || word == "false" -> Kind.BOOLEAN
                word == "null" -> Kind.NULL
                NUMBER.matches(word) -> Kind.NUMBER
                else -> bad("no value")
            }
        }
    }

    private fun take(k: Kind) { if (peek() != k) bad("$k expected, ${peek()} found"); kind = null }

    fun beginObject() { take(Kind.OBJECT); down(In.OBJECT_FIRST) }
    fun beginArray() { take(Kind.ARRAY); down(In.ARRAY_FIRST) }
    fun endObject() { take(Kind.OBJECT_END); open.removeLast() }
    fun endArray() { take(Kind.ARRAY_END); open.removeLast() }
    private fun down(s: In) { if (open.size > MOST_DEEP) bad("too deep"); open.add(s) }

    /** Whether the object or list being read has another entry. */
    fun hasNext(): Boolean = peek().let { it != Kind.OBJECT_END && it != Kind.ARRAY_END && it != Kind.END }

    fun nextName(): String { take(Kind.NAME); return text(true)!! }
    /** A text, or a number as it is written. */
    fun nextString(): String = if (peek() == Kind.NUMBER) { kind = null; word } else { take(Kind.STRING); text(true)!! }
    fun nextBoolean(): Boolean { take(Kind.BOOLEAN); return word == "true" }
    fun nextNull() = take(Kind.NULL)
    /** A whole number, or a text that is one; what is neither is passed over, and null. */
    fun longOrSkip(): Long? = when (peek()) {
        Kind.NUMBER, Kind.STRING -> nextString().let { s -> s.toLongOrNull() ?: s.toDoubleOrNull()?.let { d -> d.toLong().takeIf { it.toDouble() == d } } }
        else -> { skipValue(); null }
    }

    /** Past the next entry, whatever it holds. */
    fun skipValue() {
        var deep = 0
        do {
            when (val k = peek()) {
                Kind.OBJECT -> { beginObject(); deep++ }
                Kind.ARRAY -> { beginArray(); deep++ }
                Kind.OBJECT_END -> { endObject(); deep-- }
                Kind.ARRAY_END -> { endArray(); deep-- }
                Kind.NAME, Kind.STRING -> { take(k); text(false) }
                Kind.END -> bad("nothing left")
                else -> kind = null
            }
        } while (deep > 0)
    }

    /** The text up to its closing quote (the opening one is read); null when it is not to be [kept]. */
    private fun text(kept: Boolean): String? {
        val b = if (kept) StringBuilder() else null
        while (true) {
            if (!more()) throw EOFException("a text not ended")
            var i = at
            while (i < end && buf[i] != '"' && buf[i] != '\\') i++
            b?.append(buf, at, i - at)
            at = i
            if (i == end) continue
            if (buf[at++] == '"') return b?.toString()
            val c = read()
            val to = when (c) {
                'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; 'b' -> '\b'; 'f' -> '\u000C'
                'u' -> { var n = 0; repeat(4) { n = n * 16 + read().digitToIntOrNull(16).let { d -> d ?: bad("no letter") } }; n.toChar() }
                // (as Android: what needed no sign before it is itself)
                else -> c
            }
            b?.append(to)
        }
    }

    private fun more(): Boolean {
        while (at >= end) { val n = from.read(buf); if (n < 0) return false; at = 0; end = n }
        return true
    }
    private fun read(): Char { if (!more()) throw EOFException("ended in the middle"); return buf[at++] }
    /** Past the white space; whether something is left. */
    private fun blank(): Boolean { while (more()) { if (buf[at] !in " \t\r\n") return true; at++ }; return false }
    private fun solid(): Char { if (!blank()) throw EOFException("ended in the middle"); return buf[at++] }
    private fun bad(why: String): Nothing = throw IOException("not JSON: $why")

    override fun close() = from.close()

    private companion object {
        const val MOST_DEEP = 200
        val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
    }
}
