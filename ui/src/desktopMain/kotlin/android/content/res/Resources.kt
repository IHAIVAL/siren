package android.content.res

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Android's Resources: the app's texts by id (com.oneuibook.siren.next.R, both made by ui/strings.gradle.kts), in the computer's language. */
class Resources {
    fun getString(id: Int): String = row(id).single()
    fun getString(id: Int, vararg args: Any?): String = String.format(Locale.getDefault(), getString(id), *args)
    fun getStringArray(id: Int): Array<String> = row(id).toTypedArray()

    class NotFoundException(what: String) : RuntimeException(what)

    private fun row(id: Int): List<String> = texts(Locale.getDefault().language)[id - 1]

    private companion object {
        val read = ConcurrentHashMap<String, List<List<String>>>()
        fun texts(language: String): List<List<String>> = read.getOrPut(language) {
            val s = Resources::class.java.getResourceAsStream("/siren/strings-$language.txt")
                ?: checkNotNull(Resources::class.java.getResourceAsStream("/siren/strings-en.txt")) { "the app's texts are not in it" }
            s.use { it.readBytes().toString(Charsets.UTF_8) }.split('\n').map { l -> l.split('\t').map(::plain) }
        }
        fun plain(s: String): String {
            if ('\\' !in s) return s
            val out = StringBuilder(); var i = 0
            while (i < s.length) {
                val c = s[i++]
                if (c != '\\' || i == s.length) { out.append(c); continue }
                when (val e = s[i++]) { 'n' -> out.append('\n'); 't' -> out.append('\t'); else -> out.append(e) }
            }
            return out.toString()
        }
    }
}

/** Android's Configuration: the language alone. */
class Configuration internal constructor() {
    val locales: List<Locale> get() = listOf(Locale.getDefault())
}
