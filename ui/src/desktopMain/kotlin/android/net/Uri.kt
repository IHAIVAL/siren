package android.net

import java.net.URLDecoder

/** Android's Uri, for reading an address apart. */
class Uri private constructor(private val text: String) {
    private val cut = text.indexOf(':').takeIf { i -> i > 0 && text.take(i).all { it.isLetterOrDigit() || it in "+-." } } ?: -1
    val scheme: String? = if (cut < 0) null else text.take(cut)
    private val rest = text.substring(cut + 1).substringBefore('#')
    private val authority: String? = if (rest.startsWith("//")) rest.drop(2).takeWhile { it != '/' && it != '?' } else null
    val host: String? = authority?.substringAfter('@')?.substringBefore(':')
    val path: String? = decode(rest.drop(if (authority == null) 0 else 2 + authority.length).substringBefore('?'), plus = false)
    val lastPathSegment: String? get() = path?.split('/')?.lastOrNull { it.isNotEmpty() }
    private val query: String? = rest.substringAfter('?', "\u0000").takeIf { it != "\u0000" }

    fun getQueryParameter(key: String): String? = query?.split('&')
        ?.firstOrNull { decode(it.substringBefore('='), plus = true) == key }?.let { decode(it.substringAfter('=', ""), plus = true) }

    override fun toString(): String = text
    override fun equals(other: Any?): Boolean = other is Uri && other.text == text
    override fun hashCode(): Int = text.hashCode()

    companion object {
        @JvmStatic fun parse(s: String): Uri = Uri(s)
        /** [s] fit to stand in an address: letters, digits and _-!.~'()* as they are, all else as %XX of its UTF-8. */
        @JvmStatic fun encode(s: String): String = buildString {
            for (b in s.toByteArray(Charsets.UTF_8)) {
                val c = (b.toInt() and 0xFF).toChar()
                if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "_-!.~'()*") append(c) else append('%').append("%02X".format(b.toInt() and 0xFF))
            }
        }
        private fun decode(s: String, plus: Boolean): String =
            runCatching { URLDecoder.decode(if (plus) s else s.replace("+", "%2B"), Charsets.UTF_8) }.getOrDefault(s)
    }
}
