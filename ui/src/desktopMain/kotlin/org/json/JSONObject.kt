package org.json

/*
 * Android's org.json for the PC: the same names and the same answers to the calls the shared screens and rules make, so
 * they read JSON one way on both. Written for Siren from Android's documentation; not the org.json library.
 */

class JSONException(message: String, cause: Throwable? = null) : Exception(message, cause)

class JSONObject() {
    private val map = LinkedHashMap<String, Any>()

    constructor(json: String) : this() {
        val v = JSONTokener(json).nextValue()
        if (v !is JSONObject) throw JSONException("Value $v of type ${v.javaClass.name} cannot be converted to JSONObject")
        map.putAll(v.map)
    }

    constructor(copyFrom: Map<*, *>) : this() {
        for ((k, v) in copyFrom) map[k as? String ?: throw NullPointerException("key == null")] = Json.wrap(v)
    }

    fun length(): Int = map.size
    fun keys(): Iterator<String> = map.keys.iterator()
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray(map.keys)
    fun has(name: String): Boolean = map.containsKey(name)
    fun isNull(name: String): Boolean = map[name].let { it == null || it === NULL }

    /** A null [value] takes [name] away, as Android's does. */
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) { map.remove(name); return this }
        Json.check(value); map[name] = value; return this
    }
    fun put(name: String, value: Boolean): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Int): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Long): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Double): JSONObject { map[name] = Json.check(value); return this }
    fun putOpt(name: String?, value: Any?): JSONObject = if (name == null || value == null) this else put(name, value)
    fun remove(name: String): Any? = map.remove(name)

    fun opt(name: String?): Any? = map[name]
    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")

    fun optBoolean(name: String?, fallback: Boolean = false): Boolean = Json.toBoolean(opt(name)) ?: fallback
    fun optInt(name: String?, fallback: Int = 0): Int = Json.toInt(opt(name)) ?: fallback
    fun optLong(name: String?, fallback: Long = 0L): Long = Json.toLong(opt(name)) ?: fallback
    fun optDouble(name: String?, fallback: Double = Double.NaN): Double = Json.toDouble(opt(name)) ?: fallback
    fun optString(name: String?, fallback: String = ""): String = Json.toText(opt(name)) ?: fallback
    fun optJSONObject(name: String?): JSONObject? = opt(name) as? JSONObject
    fun optJSONArray(name: String?): JSONArray? = opt(name) as? JSONArray

    fun getBoolean(name: String): Boolean = Json.toBoolean(get(name)) ?: throw Json.mismatch(name, get(name), "boolean")
    fun getInt(name: String): Int = Json.toInt(get(name)) ?: throw Json.mismatch(name, get(name), "int")
    fun getLong(name: String): Long = Json.toLong(get(name)) ?: throw Json.mismatch(name, get(name), "long")
    fun getDouble(name: String): Double = Json.toDouble(get(name)) ?: throw Json.mismatch(name, get(name), "double")
    fun getString(name: String): String = Json.toText(get(name))!!
    fun getJSONObject(name: String): JSONObject = get(name) as? JSONObject ?: throw Json.mismatch(name, get(name), "JSONObject")
    fun getJSONArray(name: String): JSONArray = get(name) as? JSONArray ?: throw Json.mismatch(name, get(name), "JSONArray")

    override fun toString(): String = StringBuilder().also { Json.write(it, this, 0, 0) }.toString()
    fun toString(indentSpaces: Int): String = StringBuilder().also { Json.write(it, this, indentSpaces, 0) }.toString()

    companion object {
        /** An explicit null in the text. */
        @JvmField val NULL: Any = object {
            override fun equals(other: Any?) = other === this || other == null
            override fun hashCode() = 0
            override fun toString() = "null"
        }

        fun quote(data: String?): String = if (data == null) "\"\"" else StringBuilder().also { Json.string(it, data) }.toString()
        fun wrap(o: Any?): Any? = Json.wrap(o)
        fun numberToString(number: Number): String = Json.number(number)
    }
}

class JSONArray() {
    private val list = ArrayList<Any?>()

    constructor(json: String) : this() {
        val v = JSONTokener(json).nextValue()
        if (v !is JSONArray) throw JSONException("Value $v of type ${v.javaClass.name} cannot be converted to JSONArray")
        list.addAll(v.list)
    }

    constructor(copyFrom: Collection<*>?) : this() { copyFrom?.forEach { list += Json.wrap(it) } }

    fun length(): Int = list.size
    fun put(value: Any?): JSONArray { if (value != null) Json.check(value); list += value; return this }
    fun put(value: Boolean): JSONArray { list += value; return this }
    fun put(value: Int): JSONArray { list += value; return this }
    fun put(value: Long): JSONArray { list += value; return this }
    fun put(value: Double): JSONArray { list += Json.check(value); return this }
    fun put(index: Int, value: Any?): JSONArray {
        if (value != null) Json.check(value)
        while (list.size <= index) list += null
        list[index] = value; return this
    }
    fun remove(index: Int): Any? = if (index in list.indices) list.removeAt(index) else null
    fun isNull(index: Int): Boolean = opt(index).let { it == null || it === JSONObject.NULL }

    fun opt(index: Int): Any? = list.getOrNull(index)
    fun get(index: Int): Any = (if (index in list.indices) list[index] else throw JSONException("Index $index out of range [0..${list.size})"))
        ?: throw JSONException("Value at $index is null.")

    fun optBoolean(index: Int, fallback: Boolean = false): Boolean = Json.toBoolean(opt(index)) ?: fallback
    fun optInt(index: Int, fallback: Int = 0): Int = Json.toInt(opt(index)) ?: fallback
    fun optLong(index: Int, fallback: Long = 0L): Long = Json.toLong(opt(index)) ?: fallback
    fun optDouble(index: Int, fallback: Double = Double.NaN): Double = Json.toDouble(opt(index)) ?: fallback
    fun optString(index: Int, fallback: String = ""): String = Json.toText(opt(index)) ?: fallback
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    fun getBoolean(index: Int): Boolean = Json.toBoolean(get(index)) ?: throw Json.mismatch(index, get(index), "boolean")
    fun getInt(index: Int): Int = Json.toInt(get(index)) ?: throw Json.mismatch(index, get(index), "int")
    fun getLong(index: Int): Long = Json.toLong(get(index)) ?: throw Json.mismatch(index, get(index), "long")
    fun getDouble(index: Int): Double = Json.toDouble(get(index)) ?: throw Json.mismatch(index, get(index), "double")
    fun getString(index: Int): String = Json.toText(get(index))!!
    fun getJSONObject(index: Int): JSONObject = get(index) as? JSONObject ?: throw Json.mismatch(index, get(index), "JSONObject")
    fun getJSONArray(index: Int): JSONArray = get(index) as? JSONArray ?: throw Json.mismatch(index, get(index), "JSONArray")

    override fun toString(): String = StringBuilder().also { Json.write(it, this, 0, 0) }.toString()
    fun toString(indentSpaces: Int): String = StringBuilder().also { Json.write(it, this, indentSpaces, 0) }.toString()
    override fun equals(other: Any?): Boolean = other is JSONArray && other.list == list
    override fun hashCode(): Int = list.hashCode()
}

/** What both read and write by. */
internal object Json {
    fun check(v: Any): Any {
        if ((v is Double && !v.isFinite()) || (v is Float && !v.isFinite())) throw JSONException("Forbidden numeric value: $v")
        return v
    }

    fun mismatch(where: Any, v: Any, type: String) = JSONException("Value $v at $where of type ${v.javaClass.name} cannot be converted to $type")

    fun toBoolean(v: Any?): Boolean? = when (v) {
        is Boolean -> v
        is String -> if (v.equals("true", true)) true else if (v.equals("false", true)) false else null
        else -> null
    }
    fun toDouble(v: Any?): Double? = when (v) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull(); else -> null }
    fun toInt(v: Any?): Int? = when (v) { is Number -> v.toInt(); is String -> v.toDoubleOrNull()?.toInt(); else -> null }
    fun toLong(v: Any?): Long? = when (v) { is Number -> v.toLong(); is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong(); else -> null }
    fun toText(v: Any?): String? = v?.toString()

    fun wrap(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is JSONObject, is JSONArray, is String, is Boolean, is Number -> v
        is Map<*, *> -> JSONObject(v)
        is Collection<*> -> JSONArray(v)
        is Array<*> -> JSONArray(v.asList())
        else -> v.toString()
    }

    fun number(n: Number): String {
        check(n)
        val d = n.toDouble()
        if (n is Double && n == 0.0 && 1.0 / n < 0) return "-0"
        val l = n.toLong()
        return if (d == l.toDouble()) l.toString() else n.toString()
    }

    fun string(out: StringBuilder, s: String) {
        out.append('"')
        for (c in s) when (c) {
            '"', '\\', '/' -> out.append('\\').append(c)
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\u000C' -> out.append("\\f")
            else -> if (c.code <= 0x1F) out.append("\\u%04x".format(c.code)) else out.append(c)
        }
        out.append('"')
    }

    fun write(out: StringBuilder, v: Any?, indent: Int, depth: Int) {
        fun line(d: Int) { if (indent > 0) { out.append('\n'); repeat(indent * d) { out.append(' ') } } }
        when (v) {
            null, JSONObject.NULL -> out.append("null")
            is JSONObject -> {
                if (v.length() == 0) { out.append("{}"); return }
                out.append('{')
                var first = true
                for (k in v.keys()) {
                    if (!first) out.append(','); first = false
                    line(depth + 1); string(out, k); out.append(if (indent > 0) ": " else ":")
                    write(out, v.opt(k), indent, depth + 1)
                }
                line(depth); out.append('}')
            }
            is JSONArray -> {
                if (v.length() == 0) { out.append("[]"); return }
                out.append('[')
                for (i in 0 until v.length()) {
                    if (i > 0) out.append(',')
                    line(depth + 1); write(out, v.opt(i), indent, depth + 1)
                }
                line(depth); out.append(']')
            }
            is Boolean -> out.append(v)
            is Number -> out.append(number(v))
            else -> string(out, v.toString())
        }
    }
}
