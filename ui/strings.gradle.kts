// The app's texts for the PC: the phone's string files (next/src/main/res/values, values-ko, values-ja) as they are, turned
// into the PC's own R (ids as on Android) and one table of texts, read by android/content/res/Resources.kt. Applied by
// ui/ and desktop/ (ui/README.md); the two take build/strings/kotlin and build/strings/resources in.
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

abstract class PcStrings : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val res: ConfigurableFileCollection
    @get:OutputDirectory abstract val kotlinOut: DirectoryProperty
    @get:OutputDirectory abstract val textsOut: DirectoryProperty

    /** Android's rules for a text in a resource file: spaces run together outside quotes, \ before ' " n t u @ ?. */
    private fun text(raw: String): String {
        val out = StringBuilder()
        var quoted = false; var space = false; var i = 0
        fun put(s: String) { if (space && out.isNotEmpty()) out.append(' '); space = false; out.append(s) }
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\\' && i + 1 < raw.length -> {
                    i++
                    when (val e = raw[i]) {
                        'n' -> put("\n"); 't' -> put("\t")
                        'u' -> { put(raw.substring(i + 1, i + 5).toInt(16).toChar().toString()); i += 4 }
                        else -> put(e.toString())
                    }
                }
                c == '"' -> { quoted = !quoted; if (space && out.isNotEmpty()) { out.append(' ') }; space = false }
                !quoted && c.isWhitespace() -> space = true
                else -> put(c.toString())
            }
            i++
        }
        return out.toString()
    }

    @TaskAction fun run() {
        val texts = LinkedHashMap<String, LinkedHashMap<String, List<String>>>()   // language -> name -> text (or a list's)
        val lists = sortedSetOf<String>(); val names = sortedSetOf<String>()
        // (an app's own files after the phone's: where both name a text, the app's is used)
        res.files.sortedWith(compareBy({ "/next/src/main/res/" !in it.invariantSeparatorsPath }, { it })).forEach { f ->
            val lang = f.parentFile.name.removePrefix("values").removePrefix("-").ifEmpty { "en" }
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).documentElement
            val into = texts.getOrPut(lang) { LinkedHashMap() }
            for (k in 0 until root.childNodes.length) {
                val e = root.childNodes.item(k) as? Element ?: continue
                val name = e.getAttribute("name").replace('.', '_')
                when (e.tagName) {
                    "string" -> { names += name; into[name] = listOf(text(e.textContent)) }
                    "string-array" -> {
                        lists += name
                        val items = e.getElementsByTagName("item")
                        into["[]$name"] = (0 until items.length).map { text(items.item(it).textContent) }
                    }
                }
            }
        }
        val all = names.toList() + lists.map { "[]$it" }
        val code = StringBuilder("package com.oneuibook.siren.next\n\n/** Made from the phone's string files (ui/strings.gradle.kts). */\nobject R {\n    object string {\n")
        names.forEachIndexed { i, n -> code.append("        const val `$n` = ${i + 1}\n") }
        code.append("    }\n    object array {\n")
        lists.forEachIndexed { i, n -> code.append("        const val `$n` = ${names.size + i + 1}\n") }
        code.append("    }\n}\n")
        val k = kotlinOut.get().asFile; k.deleteRecursively(); k.mkdirs()
        k.resolve("R.kt").writeText(code.toString())
        val t = textsOut.get().asFile; t.deleteRecursively(); t.resolve("siren").mkdirs()
        fun line(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t")
        // one line per id, a list's items apart by tabs; a text missing in a language is the English one
        texts.forEach { (lang, m) ->
            t.resolve("siren/strings-$lang.txt").writeText(all.joinToString("\n") { n -> (m[n] ?: texts.getValue("en")[n] ?: listOf("")).joinToString("\t", transform = ::line) })
        }
    }
}

tasks.register<PcStrings>("pcStrings") {
    val here = file(rootDir.resolve("../ui/strings.gradle.kts")).parentFile
    res.from(fileTree(here.resolve("../next/src/main/res")) { include("values/*.xml", "values-ko/*.xml", "values-ja/*.xml"); exclude("**/colors*.xml", "**/dimens*.xml", "**/styles.xml", "**/wear.xml") })
    kotlinOut.set(layout.buildDirectory.dir("strings/kotlin"))
    textsOut.set(layout.buildDirectory.dir("strings/resources"))
}
