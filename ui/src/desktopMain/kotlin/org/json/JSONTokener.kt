package org.json

/** Reads JSON text as Android's reader does, its leniency included (bare words, single quotes, comments, "=" and ";"). */
class JSONTokener(text: String) {
    private val s = text.removePrefix("\uFEFF")
    private var pos = 0

    fun nextValue(): Any = when (val c = nextClean()) {
        -1 -> throw error("End of input")
        '{'.code -> readObject()
        '['.code -> readArray()
        '\''.code, '"'.code -> nextString(c.toChar())
        else -> { pos--; readLiteral() }
    }

    private fun error(m: String) = JSONException("$m at character $pos of $s")

    private fun nextClean(): Int {
        while (pos < s.length) {
            when (val c = s[pos++]) {
                '\t', ' ', '\n', '\r' -> {}
                '/' -> {
                    when (s.getOrNull(pos)) {
                        '*' -> {
                            val end = s.indexOf("*/", ++pos)
                            if (end < 0) throw error("Unterminated comment")
                            pos = end + 2
                        }
                        '/' -> { pos++; skipLine() }
                        else -> return c.code
                    }
                }
                '#' -> skipLine()
                else -> return c.code
            }
        }
        return -1
    }

    private fun skipLine() { while (pos < s.length) { val c = s[pos++]; if (c == '\r' || c == '\n') return } }

    fun nextString(quote: Char): String {
        val out = StringBuilder()
        while (pos < s.length) {
            val c = s[pos++]
            if (c == quote) return out.toString()
            if (c != '\\') { out.append(c); continue }
            if (pos >= s.length) throw error("Unterminated escape sequence")
            when (val e = s[pos++]) {
                'u' -> {
                    if (pos + 4 > s.length) throw error("Unterminated escape sequence")
                    val h = s.substring(pos, pos + 4)
                    pos += 4
                    out.append((h.toIntOrNull(16) ?: throw JSONException("Invalid escape sequence: $h")).toChar())
                }
                't' -> out.append('\t')
                'b' -> out.append('\b')
                'n' -> out.append('\n')
                'r' -> out.append('\r')
                'f' -> out.append('\u000C')
                else -> out.append(e)
            }
        }
        throw error("Unterminated string")
    }

    private fun readLiteral(): Any {
        val from = pos
        while (pos < s.length && s[pos] !in "{}[]/\\:,=;# \t\u000C\r\n") pos++
        val w = s.substring(from, pos)
        if (w.isEmpty()) throw error("Expected literal value")
        if (w.equals("null", true)) return JSONObject.NULL
        if (w.equals("true", true)) return true
        if (w.equals("false", true)) return false
        if ('.' !in w) {
            val (digits, base) = when {
                w.startsWith("0x") || w.startsWith("0X") -> w.substring(2) to 16
                w.startsWith("0") && w.length > 1 -> w.substring(1) to 8
                else -> w to 10
            }
            digits.toLongOrNull(base)?.let { return if (it in Int.MIN_VALUE..Int.MAX_VALUE) it.toInt() else it }
        }
        return w.toDoubleOrNull() ?: w
    }

    private fun readObject(): JSONObject {
        val o = JSONObject()
        val first = nextClean()
        if (first == '}'.code) return o
        if (first != -1) pos--
        while (true) {
            val name = nextValue()
            if (name !is String) throw error(if (name === JSONObject.NULL) "Names cannot be null" else "Names must be strings, but $name is of type ${name.javaClass.name}")
            val sep = nextClean()
            if (sep != ':'.code && sep != '='.code) throw error("Expected ':' after $name")
            if (pos < s.length && s[pos] == '>') pos++
            o.put(name, nextValue())
            when (nextClean()) {
                '}'.code -> return o
                ';'.code, ','.code -> {}
                else -> throw error("Unterminated object")
            }
        }
    }

    private fun readArray(): JSONArray {
        val a = JSONArray()
        var comma = false
        while (true) {
            when (nextClean()) {
                -1 -> throw error("Unterminated array")
                ']'.code -> { if (comma) a.put(null as Any?); return a }
                ','.code, ';'.code -> { a.put(null as Any?); comma = true; continue }
                else -> pos--
            }
            a.put(nextValue())
            when (nextClean()) {
                ']'.code -> return a
                ','.code, ';'.code -> comma = true
                else -> throw error("Unterminated array")
            }
        }
    }
}
