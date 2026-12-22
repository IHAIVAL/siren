package android.text

/** Android's Html, for reading a short text with a few tags (an artist's own words) as plain words. */
object Html {
    private val BREAK = Regex("(?i)<br\\s*/?>|</p\\s*>")
    private val TAG = Regex("<[^>]*>")
    private val CODE = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00a0")

    fun fromHtml(source: String, @Suppress("UNUSED_PARAMETER") flags: Int): CharSequence =
        CODE.replace(TAG.replace(BREAK.replace(source.replace(Regex("\\s+"), " "), "\n"), "")) { m ->
            val c = m.groupValues[1]
            when {
                c.startsWith("#x") || c.startsWith("#X") -> c.drop(2).toIntOrNull(16)?.let(::point)
                c.startsWith("#") -> c.drop(1).toIntOrNull()?.let(::point)
                else -> NAMED[c]
            } ?: m.value
        }

    private fun point(c: Int): String? = if (Character.isValidCodePoint(c)) String(Character.toChars(c)) else null
}
