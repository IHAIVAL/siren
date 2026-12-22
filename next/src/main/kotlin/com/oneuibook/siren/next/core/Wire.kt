package com.oneuibook.siren.next.core

/**
 * This text as the core takes it. Kotlin's may hold half a surrogate pair (an emoji cut in two, by a server or by take()),
 * which the core's cannot and the bindings throw at: such a half goes as "\uFFFD".
 */
fun String?.wire(): String {
    val s = this ?: return ""
    fun half(i: Int) = s[i].isSurrogate() && !(if (s[i].isHighSurrogate()) i + 1 < s.length && s[i + 1].isLowSurrogate() else i > 0 && s[i - 1].isHighSurrogate())
    if (s.indices.none(::half)) return s
    return String(CharArray(s.length) { if (half(it)) '\uFFFD' else s[it] })
}

fun List<String>.wire(): List<String> = map { it.wire() }
