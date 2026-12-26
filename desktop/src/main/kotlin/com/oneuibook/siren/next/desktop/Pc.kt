package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.DeviceNames
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

/** What this computer is, for the report. */
object Pc {
    val windows: Boolean = System.getProperty("os.name").startsWith("Windows")

    /** Its name in Windows ("PSW-GALAXYBOOK"), by which Spotify's own app on it goes on Spotify Connect; "": it has none. */
    @Volatile var name: String = System.getenv("COMPUTERNAME").orEmpty().trim()
        internal set

    /**
     * This computer on Spotify Connect, whichever of Siren's players plays: with its own name, or two PCs of one account
     * could not be told apart. A name that is not plain letters (it goes on a command line and into a page) is a short code.
     */
    val connectName: String get() = connectName(name)
    fun connectName(of: String): String = when {
        of.isEmpty() -> "Siren PC"
        of.length <= 32 && of.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' } -> "Siren PC ($of)"
        else -> "Siren PC (%04X)".format(Locale.ROOT, of.hashCode() and 0xFFFF)
    }

    /** Whether the Connect device [name] of Spotify's kind [type] is an app on this very computer: Siren's own, or Spotify's. */
    fun isHere(name: String, type: String): Boolean =
        name == connectName || this.name.isNotEmpty() && type.equals("Computer", true) && name.equals(DeviceNames.resolve(this.name), true)

    /** "Windows 11 (10.0.26200.1234)"; the name Java has when Windows does not say. */
    fun system(): String {
        val name = System.getProperty("os.name")
        if (!windows) return "$name ${System.getProperty("os.version")}"
        val build = runCatching {
            val p = ProcessBuilder("cmd", "/c", "ver").redirectErrorStream(true).start()
            val said = p.inputStream.bufferedReader().readText()
            p.waitFor(5, TimeUnit.SECONDS)
            Regex("""\d+(\.\d+){2,3}""").find(said)?.value
        }.getOrNull()
        return "$name (${build ?: System.getProperty("os.version")}, ${System.getProperty("os.arch")})"
    }

    /** The jars Java was started with. */
    private val jars: List<File> get() = System.getProperty("java.class.path").split(File.pathSeparator).map(::File).filter { it.name.endsWith(".jar") }

    /**
     * Whether all of the app's own files are there and open: "78, all there", or which not. Java passes over a jar it cannot open
     * without a word, and only what needs something out of it fails, later (12-23: YouTube Music's songs on the user's PC). Names only.
     */
    fun files(of: List<File> = jars): String {
        val lost = of.mapNotNull { f ->
            val why = if (!f.isFile) "missing" else runCatching { FileInputStream(f).use { it.read() } }.fold({ null }, { "not to be opened" })
            why?.let { "${f.name} $it" }
        }
        return if (lost.isEmpty()) "${of.size}, all there" else "${of.size}, ${lost.joinToString()}"
    }

    /**
     * What went wrong with [e], down to its first cause, for the report: the errors' names, and of one that a class was not found or
     * did not get ready its text, which is that class's name. Other texts can hold anything and stay out; where it was says enough.
     */
    fun words(e: Throwable): String = generateSequence(e) { it.cause }.take(5).joinToString(" < ") { t ->
        val name = t.javaClass.simpleName
        // ("Exception java.lang.IllegalStateException: … [in thread …]", what Java keeps of the first time)
        val first = (t as? ExceptionInInitializerError)?.message?.let { Regex("^Exception ([\\w.$]+)").find(it)?.groupValues?.get(1) }
        val said = first ?: t.message.orEmpty().takeIf { t is LinkageError && t !is UnsatisfiedLinkError || t is ClassNotFoundException }
            ?.takeIf { m -> m.isNotEmpty() && m.all { it.isLetterOrDigit() || it in " ._$/-:,[;()<>" } }
        if (said != null) "$name: ${said.take(160)}" else name + (t.stackTrace.firstOrNull()?.let { " at ${it.className}.${it.methodName}" } ?: "")
    }

    /** The classes in the jars named like [names] that do not load, each with what it misses; for the check of a build. */
    fun unloadable(names: Regex): List<String> = jars.filter { names.containsMatchIn(it.name) }.flatMap { jar ->
        val classes = ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.filter { it.endsWith(".class") && !it.startsWith("META-INF/") && it != "module-info.class" }.toList() }
        check(classes.isNotEmpty()) { "nothing in ${jar.name}" }
        classes.mapNotNull { c ->
            runCatching { Class.forName(c.removeSuffix(".class").replace('/', '.'), false, javaClass.classLoader).run { declaredMethods; declaredFields; declaredConstructors } }
                .exceptionOrNull()?.let { "$c: ${words(it)}" }
        }
    }
}
