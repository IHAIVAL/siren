package com.oneuibook.siren.next.golden

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType

/**
 * One file of `golden/<area>/<topic>.json` at the repository root: what the Kotlin code answers today, written down so
 * that the Rust core (docs/RUST_PC_PLAN.md §5) can be held to the same answers. The format is in `golden/README.md`.
 *
 * [kotlin]: the function pinned, for a reader of the file. [tolerance]: how far a number may be off (null: equal).
 */
internal sealed class Topic(val path: String, val kotlin: String, val tolerance: Double?)

/** Every case is one call: its `in` goes in, its `out` must come out. */
internal class Calls(path: String, kotlin: String, tolerance: Double? = null, val run: (JSONObject) -> Any?) : Topic(path, kotlin, tolerance)

/** Every case is a life of one object: `in` makes it, then each of `steps` is done in order, and `then` must follow it. */
internal class Steps(path: String, kotlin: String, tolerance: Double? = null, val start: (JSONObject) -> Player) : Topic(path, kotlin, tolerance) {
    /** Does one step and says what followed: the answer, the object's state, what it called. */
    fun interface Player { fun step(s: JSONObject): Map<String, Any?> }
}

internal object Golden {
    /** `golden/` at the repository root (Gradle runs the tests in `next/`). */
    val dir: File = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "golden") }.first { File(it, "README.md").isFile }

    /** GOLDEN_RECORD=1: the files' answers are written anew from the code instead of being compared with it. */
    val recording: Boolean get() = System.getenv("GOLDEN_RECORD") == "1"

    /** Runs [t]'s file; the differences found, each with its case (none: the code still answers as written down). */
    fun check(t: Topic): List<String> {
        val file = File(dir, t.path + ".json")
        val root = JSONObject(file.readText())
        val cases = root.getJSONArray("cases").objects()
        val wrong = ArrayList<String>()
        if (root.optInt("format") != 1) wrong += "format is not 1"
        if (cases.isEmpty()) wrong += "no cases"
        cases.groupBy { it.getString("name") }.filter { it.value.size > 1 }.keys.forEach { wrong += "two cases are named \"$it\"" }
        for (c in cases) {
            val name = c.getString("name")
            when (t) {
                is Calls -> answer(wrong, name, c, "out", t.tolerance) { t.run(c.getJSONObject("in")) }
                is Steps -> {
                    val p = t.start(c.getJSONObject("in"))
                    for ((i, s) in c.getJSONArray("steps").objects().withIndex())
                        if (!answer(wrong, "$name, step ${i + 1} (${s.optString("do")})", s, "then", t.tolerance) { p.step(s) }) break
                }
            }
        }
        if (recording) { file.writeText(GoldenJson.file(t, cases)); return emptyList() }
        return wrong
    }

    /** One answer: written down when recording, else compared; false when it differs (the steps after it mean nothing). */
    private fun answer(wrong: MutableList<String>, name: String, at: JSONObject, key: String, tolerance: Double?, run: () -> Any?): Boolean {
        val got = GoldenJson.encode(run())
        if (recording) { at.put(key, got); return true }
        if (!at.has(key)) { wrong += "$name: no \"$key\" yet (GOLDEN_RECORD=1 writes it)"; return false }
        val want = at.get(key)
        if (GoldenJson.same(want, got, tolerance)) return true
        wrong += "$name\n    written down: ${GoldenJson.line(want).take(600)}\n    now:          ${GoldenJson.line(got).take(600)}"
        return false
    }
}

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
internal fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

/** A text of a case's input; null when it is missing or null. */
internal fun JSONObject.text(k: String): String? = if (isNull(k)) null else getString(k)
internal fun JSONObject.texts(k: String): List<String> = optJSONArray(k)?.strings().orEmpty()
internal inline fun <reified T> JSONObject.one(k: String): T = GoldenJson.decode(opt(k), T::class.java) as T
internal inline fun <reified T> JSONObject.list(k: String): List<T> =
    optJSONArray(k).let { a -> (0 until (a?.length() ?: 0)).map { GoldenJson.decode(a!!.get(it), T::class.java) as T } }

/**
 * The app's data classes as plain JSON and back, by their properties' names. A property that is null, false, 0 or, where
 * it can't be null, empty is left out; reading fills it in again (serde's `default` in Rust).
 */
internal object GoldenJson {
    // ------------------------------------------------------------------------------------------------ writing

    /** [v] as org.json's values: an enum by its name, a pair as two items, a data class by its properties. */
    fun encode(v: Any?): Any = when (v) {
        null, JSONObject.NULL -> JSONObject.NULL
        is JSONObject -> v
        is JSONArray -> v
        is String, is Boolean, is Int, is Long -> v
        is CharSequence -> v.toString()
        // (a Float by its own shortest digits, not the longer ones of the Double nearest to it)
        is Float -> if (v.isFinite()) v.toString().toDouble() else v.toString()
        is Double -> if (v.isFinite()) v else v.toString()
        is Enum<*> -> v.name
        is Pair<*, *> -> JSONArray().put(encode(v.first)).put(encode(v.second))
        is IntRange -> JSONArray().put(v.first).put(v.last)
        is FloatArray -> JSONArray().also { a -> v.forEach { a.put(encode(it)) } }
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), encode(x)) } }
        is Iterable<*> -> JSONArray().also { a -> v.forEach { a.put(encode(it)) } }
        else -> properties(v)
    }

    private fun properties(v: Any): JSONObject {
        val o = JSONObject()
        val filled = filled(v.javaClass)
        for (f in fields(v.javaClass)) {
            val x = f.get(v)
            val empty = x == null || (f.type.isPrimitive && (x == false || (x is Number && x.toDouble() == 0.0))) ||
                (f.name in filled && ((x is String && x.isEmpty()) || (x is Collection<*> && x.isEmpty()) || (x is Map<*, *> && x.isEmpty())))
            if (!empty) o.put(f.name, encode(x))
        }
        return o
    }

    private fun fields(c: Class<*>) = c.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }.onEach { it.isAccessible = true }

    private const val WIDE = 110

    /** The file as it is kept: one case, or one step of it, a line, so that a changed answer is a changed line. */
    fun file(t: Topic, cases: List<JSONObject>): String = buildString {
        val (area, topic) = t.path.split('/')
        append("{\n\"format\": 1,\n\"area\": \"$area\",\n\"topic\": \"$topic\",\n\"kotlin\": ").append(line(t.kotlin)).append(",\n")
        t.tolerance?.let { append("\"tolerance\": $it,\n") }
        append("\"cases\": [\n")
        cases.forEachIndexed { i, c ->
            append("{\"name\": ").append(line(c.getString("name"))).append(", \"in\": ").append(line(c.getJSONObject("in")))
            if (t is Steps) {
                append(",\n \"steps\": [\n")
                c.getJSONArray("steps").objects().let { l -> l.forEachIndexed { j, s -> append("  ").append(line(s)).append(if (j < l.size - 1) ",\n" else "\n") } }
                append(" ]")
            } else {
                val out = line(c.get("out"))
                append(if (out.length + c.getJSONObject("in").toString().length > WIDE) ",\n \"out\": " else ", \"out\": ").append(out)
                // (kept as it is: not recorded by a test run, golden/README.md)
                if (c.has("onPhone")) append(",\n \"onPhone\": ").append(line(c.get("onPhone")))
            }
            append(if (i < cases.size - 1) "},\n" else "}\n")
        }
        append("]\n}\n")
    }

    fun line(v: Any?): String = StringBuilder().also { write(it, v) }.toString()

    private fun write(b: StringBuilder, v: Any?) {
        when (v) {
            null, JSONObject.NULL -> b.append("null")
            is JSONObject -> { b.append('{'); var n = 0; for (k in v.keys()) { if (n++ > 0) b.append(", "); quote(b, k); b.append(": "); write(b, v.get(k)) }; b.append('}') }
            is JSONArray -> { b.append('['); for (i in 0 until v.length()) { if (i > 0) b.append(", "); write(b, v.get(i)) }; b.append(']') }
            is String -> quote(b, v)
            else -> b.append(v)
        }
    }

    /** Letters of every script as they are; what an editor would not show (control, format and odd space characters) by its number. */
    private fun quote(b: StringBuilder, s: String) {
        b.append('"')
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val n = Character.charCount(cp)
            when {
                cp == '"'.code || cp == '\\'.code -> b.append('\\').append(cp.toChar())
                cp == '\n'.code -> b.append("\\n")
                cp == '\t'.code -> b.append("\\t")
                cp != ' '.code && Character.getType(cp).toByte() in HIDDEN -> for (c in s.substring(i, i + n)) b.append("\\u%04x".format(c.code))
                else -> b.append(s, i, i + n)
            }
            i += n
        }
        b.append('"')
    }
    private val HIDDEN = setOf(Character.CONTROL, Character.FORMAT, Character.SURROGATE, Character.PRIVATE_USE, Character.UNASSIGNED,
        Character.SPACE_SEPARATOR, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR)

    // ------------------------------------------------------------------------------------------------ comparing

    /** The same value: an object's properties in any order, a whole number like the same one with ".0", others within [tolerance]. */
    fun same(a: Any?, b: Any?, tolerance: Double?): Boolean = when {
        a is JSONObject && b is JSONObject -> a.length() == b.length() && a.keys().asSequence().all { b.has(it) && same(a.get(it), b.get(it), tolerance) }
        a is JSONArray && b is JSONArray -> a.length() == b.length() && (0 until a.length()).all { same(a.get(it), b.get(it), tolerance) }
        a is Number && b is Number -> if (a is Double || b is Double) kotlin.math.abs(a.toDouble() - b.toDouble()) <= (tolerance ?: 0.0) else a.toLong() == b.toLong()
        else -> a == b
    }

    // ------------------------------------------------------------------------------------------------ reading

    /** [v] as a [t]: what [encode] wrote. */
    fun decode(v: Any?, t: Type): Any? {
        if (t is WildcardType) return decode(v, t.upperBounds[0])
        val c = (if (t is ParameterizedType) t.rawType else t) as Class<*>
        if (v == null || v == JSONObject.NULL) return if (c.isPrimitive) decode(if (c == Boolean::class.javaPrimitiveType) false else 0, c) else null
        fun arg(i: Int) = (t as ParameterizedType).actualTypeArguments[i]
        return when {
            c == JSONObject::class.java || c == JSONArray::class.java -> v
            c == String::class.java -> v as String
            c == Boolean::class.javaPrimitiveType || c == Boolean::class.javaObjectType -> v as Boolean
            c == Int::class.javaPrimitiveType || c == Int::class.javaObjectType -> (v as Number).toInt()
            c == Long::class.javaPrimitiveType || c == Long::class.javaObjectType -> (v as Number).toLong()
            c == Float::class.javaPrimitiveType || c == Float::class.javaObjectType -> (v as Number).toFloat()
            c == Double::class.javaPrimitiveType || c == Double::class.javaObjectType -> (v as Number).toDouble()
            c.isEnum -> c.enumConstants!!.first { (it as Enum<*>).name == v }
            Map::class.java.isAssignableFrom(c) -> (v as JSONObject).keys().asSequence().associateWith { decode(v.get(it), arg(1)) }
            Collection::class.java.isAssignableFrom(c) -> (v as JSONArray).let { a -> (0 until a.length()).map { decode(a.get(it), arg(0)) } }
            c == Pair::class.java -> (v as JSONArray).let { decode(it.get(0), arg(0)) to decode(it.get(1), arg(1)) }
            else -> build(v as JSONObject, c)
        }
    }

    private fun build(o: JSONObject, c: Class<*>): Any {
        val f = fields(c)
        f.map { it.name }.toSet().let { known -> o.keys().forEach { require(it in known) { "${c.simpleName} has no \"$it\"" } } }
        val filled = filled(c)
        return maker(c).newInstance(*f.map { x -> decode(o.opt(x.name), x.genericType) ?: if (x.name in filled) emptyOf(x.type) else null }.toTypedArray())
    }

    /** The constructor that takes every property (a data class declares them in its order). */
    private fun maker(c: Class<*>): Constructor<*> = c.declaredConstructors.first { k ->
        !k.isSynthetic && k.parameterTypes.toList() == fields(c).map { it.type }
    }.also { it.isAccessible = true }

    private fun emptyOf(c: Class<*>): Any? = when {
        c == String::class.java -> ""
        c.isPrimitive -> decode(null, c)
        c.isEnum -> c.enumConstants!![0]
        Map::class.java.isAssignableFrom(c) -> emptyMap<String, Any>()
        Collection::class.java.isAssignableFrom(c) -> emptyList<Any>()
        else -> null
    }

    private val filledOf = HashMap<Class<*>, Set<String>>()

    /** The properties of [c] that can't be null: Kotlin's own check at the constructor names each. */
    private fun filled(c: Class<*>): Set<String> = filledOf.getOrPut(c) {
        val f = fields(c)
        val k = runCatching { maker(c) }.getOrNull() ?: return@getOrPut emptySet()
        val out = LinkedHashSet<String>()
        while (true) {
            val e = try {
                k.newInstance(*f.map { x -> if (x.name in out || x.type.isPrimitive) emptyOf(x.type) else null }.toTypedArray()); break
            } catch (e: InvocationTargetException) { e.targetException }
            val name = e.message?.substringAfterLast("parameter ", "")
            if (e !is NullPointerException || f.none { it.name == name } || !out.add(name!!)) break
        }
        out
    }
}
