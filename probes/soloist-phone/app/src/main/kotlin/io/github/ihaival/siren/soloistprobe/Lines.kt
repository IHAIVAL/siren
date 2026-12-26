package io.github.ihaival.siren.soloistprobe

/** What the programs write, read line by line: what the app needs, and the little that may go into the report (10.2, 10.4). */
object Lines {
    private val COLOUR = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    private val ZEROCONF = Regex("ZeroConf service on port (\\d{1,5}) path (/\\S+)")
    private val LISTENS = Regex("^slr: listens (\\d{1,5})$")
    private val EXPIRES = Regex("expires in (\\d{1,4}) days")
    private val SYMBOL = Regex("symbol=((?:pa|pw)_[a-z0-9_]+)[;\\s]")

    fun plain(line: String) = COLOUR.replace(line, "").trimEnd()

    /** Where Soloist waits for the Spotify app: the port and the path (never reported). */
    fun zeroConf(plain: String): Pair<Int, String>? = ZEROCONF.find(plain)?.let { it.groupValues[1].toInt() to it.groupValues[2] }
    /** A socket that is open to other devices, told by our guard (never reported). */
    fun listens(plain: String): Int? = LISTENS.find(plain)?.groupValues?.get(1)?.toInt()
    fun daysLeft(plain: String): Int? = EXPIRES.find(plain)?.groupValues?.get(1)?.toInt()
    /** A sound library's name that glibc's loader looked for (LD_DEBUG=symbols). */
    fun soundName(plain: String): String? = SYMBOL.find(plain)?.groupValues?.get(1)

    /** Our own natives' lines, and glibc's loader when it cannot start a program: these hold nothing of the user's. */
    fun ours(plain: String): String? = when {
        plain.startsWith("slr: listens") -> null
        plain.startsWith("slr: ") -> plain
        plain.startsWith("check ") -> plain
        "error while loading shared libraries" in plain || "symbol lookup error" in plain || Regex("version `\\S+' not found").containsMatchIn(plain) ->
            Regex("/\\S+/").replace(plain.substringAfter(": "), "")
        else -> null
    }

    private val TELLING = Regex("discovery|zeroconf|expire", RegexOption.IGNORE_CASE)
    private val PRIVATE = Regex("log(ged|in|ging)?[ _-]?(in|out|as)|user|account|track|title|artist|album|token|secret|credential|ssid|api.?key", RegexOption.IGNORE_CASE)
    /** The only lines of Soloist's own that are reported: about being found and running out, with everything specific covered. */
    fun soloists(plain: String): String? {
        if (!TELLING.containsMatchIn(plain) || plain.startsWith("slr: ")) return null
        if (PRIVATE.containsMatchIn(plain)) return null
        return cover(plain)
    }

    private val COVERS = listOf(
        Regex("^\\d{4}-\\d\\d-\\d\\d[T ][0-9:.]+Z?\\s*") to "",
        Regex("[a-z][a-z0-9+.-]*:(//)?[^\\s,;)]*[A-Za-z0-9_-]{6,}[^\\s,;)]*", RegexOption.IGNORE_CASE) to "…",
        Regex("\"[^\"]*\"|'[^']*'|`[^`]*`") to "\"…\"",
        Regex("(?<![A-Za-z0-9])(?=[0-9a-f:]*:[0-9a-f:]*:)[0-9a-f:]{3,}(%\\w+)?", RegexOption.IGNORE_CASE) to "…", // IPv6, hardware addresses
        Regex("(?<![A-Za-z0-9])[0-9a-f]{12,}(?![A-Za-z0-9])", RegexOption.IGNORE_CASE) to "…",
        Regex("(?<![A-Za-z0-9])/[^\\s,;)]+") to "/…",
        Regex("[^\\s@]+@[^\\s@]+") to "…",
        Regex("[A-Za-z0-9_+/=-]{24,}") to "…",
        Regex("\\d+(\\.\\d+)*") to "#",
    )
    fun cover(s: String): String = COVERS.fold(s) { t, (what, by) -> what.replace(t, Regex.escapeReplacement(by)) }.trim().take(300)

    private val SHAPES = Regex("spotify:[a-z]+:|\\b(10|127|192\\.168|172\\.(1[6-9]|2\\d|3[01])|169\\.254)(\\.\\d{1,3}){2,3}\\b|(?i)\\bfe80:")
    /** The last look before anything leaves the app: a line that holds one of [names] or an address goes out covered. */
    fun sealed(report: String, names: Set<String>): String = report.lines().joinToString("\n") { l ->
        if (SHAPES.containsMatchIn(l) || names.any { it.length > 1 && l.contains(it, ignoreCase = true) }) "(가린 줄)" else l
    }
}
