import groovy.json.JsonSlurper
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.GPathResult
import java.util.zip.ZipFile

/*
 * The licences the app's folder carries (build/licenses, `licenses` in what is handed over): Siren's own, the whole GPL-3.0, which the
 * app as it is handed out is under because InnerTubeX is, and NOTICES.txt: every library in it by name, version and licence, with the
 * notices its makers ask to be kept. The lists come from the build itself (each jar's POM, `cargo metadata`), so a library added later
 * is in them by itself; one whose licence nobody states stops the build. What is hidden inside a library (Skia in Skiko, ...) is in
 * licenses/inside.txt, written by hand.
 */

interface CargoRuns { @get:Inject val exec: ExecOperations }
val cargoRuns = objects.newInstance<CargoRuns>()

class Part(val name: String, val version: String, val licence: String, val home: String, val texts: List<String>)

val NOTICE_FILE = Regex("""(?i)(LICEN[SC]E|COPYING|COPYRIGHT|NOTICE|UNLICENSE)[^/]*""")
val WHOLE = mapOf("Apache License" to "Version 2.0, January 2004", "Mozilla Public License" to "Version 2.0", "GNU GENERAL PUBLIC LICENSE" to "Version 3")

/** Not the licences that lie beside the list in full. */
fun own(text: String) = text.isNotBlank() && WHOLE.none { (name, version) -> text.trim().take(400).let { name.lowercase() in it.lowercase() && version in it } }

fun jars(): List<Part> = configurations["runtimeClasspath"].resolvedConfiguration.resolvedArtifacts.map { a ->
    val id = a.moduleVersion.id
    fun pom(group: String, name: String, version: String): GPathResult =
        XmlSlurper(false, false).parse(configurations.detachedConfiguration(dependencies.create("$group:$name:$version@pom")).apply { isTransitive = false }.singleFile)
    fun GPathResult.at(vararg path: String) = path.fold(this) { g, p -> g.getProperty(p) as GPathResult }
    var said = pom(id.group, id.name, id.version)
    val home = said.at("url").text().trim()
    var licences = said.at("licenses", "license", "name").map { "$it".trim() }
    while (licences.isEmpty() && said.at("parent", "artifactId").text().isNotEmpty()) {
        said = pom(said.at("parent", "groupId").text(), said.at("parent", "artifactId").text(), said.at("parent", "version").text())
        licences = said.at("licenses", "license", "name").map { "$it".trim() }
    }
    val texts = ZipFile(a.file).use { z ->
        z.entries().asSequence().filter { !it.isDirectory && !it.name.endsWith(".class") && NOTICE_FILE.matches(it.name.substringAfterLast('/')) }
            .map { e -> z.getInputStream(e).readBytes().decodeToString() }.toList()
    }
    Part("${id.group}:${id.name}", id.version, licences.joinToString(" or ").ifEmpty { error("no licence stated: $id") }, home, texts)
}

/** The crates that end up inside [root]'s library on Windows: not what only builds them. */
@Suppress("UNCHECKED_CAST")
fun crates(workspace: File, root: String): List<Part> {
    val out = java.io.ByteArrayOutputStream()
    cargoRuns.exec.exec {
        workingDir = workspace
        commandLine("cargo", "metadata", "--format-version", "1", "--locked", "--filter-platform", "x86_64-pc-windows-msvc")
        standardOutput = out
    }
    val all = JsonSlurper().parseText(out.toString("UTF-8")) as Map<String, Any?>
    val packages = (all["packages"] as List<Map<String, Any?>>).associateBy { it["id"] as String }
    val nodes = ((all["resolve"] as Map<String, Any?>)["nodes"] as List<Map<String, Any?>>).associateBy { it["id"] as String }
    fun macro(id: String) = (packages.getValue(id)["targets"] as List<Map<String, Any?>>).any { "proc-macro" in it["kind"] as List<String> }
    val seen = LinkedHashSet<String>()
    fun walk(id: String) {
        if (macro(id) || !seen.add(id)) return
        for (d in nodes.getValue(id)["deps"] as List<Map<String, Any?>>)
            if ((d["dep_kinds"] as List<Map<String, Any?>>).any { it["kind"] == null }) walk(d["pkg"] as String)
    }
    walk(packages.values.single { it["name"] == root }["id"] as String)
    return seen.map(packages::getValue).filter { it["source"] != null }.map { p ->
        val dir = File(p["manifest_path"] as String).parentFile
        // (what a crate brings of others lies in a folder of its own: libopus)
        val texts = dir.walk().maxDepth(2).filter { it.isFile && NOTICE_FILE.matches(it.name) && it.extension != "rs" }.map { it.readText() }.toList()
        Part(p["name"] as String, p["version"] as String, p["license"] as String? ?: error("no licence stated: ${p["name"]}"), p["repository"] as String? ?: "",
            texts.ifEmpty { listOf("Copyright (c) " + (p["authors"] as List<String>).map { it.substringBefore(" <") }.ifEmpty { listOf("the ${p["name"]} authors") }.joinToString(", ") + " (${p["license"]})") })
    }
}

val licenses = tasks.register("licenses") {
    val texts = file("licenses")
    val own = file("../LICENSE")
    val to = layout.buildDirectory.dir("licenses")
    inputs.files(configurations["runtimeClasspath"], texts, own, "native/Cargo.lock", "../core/Cargo.lock", "notices.gradle.kts")
    outputs.dir(to)
    doLast {
        val out = to.get().asFile
        delete(out)
        out.mkdirs()
        own.copyTo(out.resolve("Siren-MIT.txt"))
        for (n in listOf("GPL-3.0.txt", "Apache-2.0.txt", "MPL-2.0.txt")) texts.resolve(n).copyTo(out.resolve(n))
        val java = jars()
        val rust = (crates(file("native"), "siren-desktop") + crates(file("../core"), "siren-ffi"))
        val parts = (java + rust).distinctBy { it.name to it.version }.sortedBy { it.name.lowercase() }
        val notices = LinkedHashMap<String, Pair<String, MutableList<String>>>()
        for (p in parts) for (t in p.texts.filter(::own)) {
            val clean = t.replace("\r", "").lines().joinToString("\n") { it.trimEnd() }.trim()
            notices.getOrPut(clean.filterNot { it.isWhitespace() }) { clean to ArrayList() }.second.let { if (p.name !in it) it += p.name }
        }
        val line = "\n\n" + "-".repeat(100) + "\n\n"
        out.resolve("NOTICES.txt").writeText(buildString {
            append("Siren for Windows is free software. Its own source is under the MIT licence (Siren-MIT.txt); the app in this folder also\n")
            append("holds InnerTubeX, which is under the GNU General Public License 3.0, so as a whole it is under that licence (GPL-3.0.txt)\n")
            append("and comes WITHOUT ANY WARRANTY. Its whole source, with what builds it: https://github.com/IHAIVAL/siren\n\n")
            append("Java (the folder runtime) is Eclipse Temurin, under the GPL 2.0 with the Classpath Exception; its notices are in runtime/legal,\n")
            append("its source is at https://github.com/adoptium/jdk21u\n\n")
            append("Rust's standard library, inside siren_ffi.dll and siren_desktop.dll, is under the MIT licence or the Apache License 2.0,\n")
            append("https://github.com/rust-lang/rust\n\n")
            append("The libraries in it. The Apache License 2.0 and the Mozilla Public License 2.0 are beside this file; the source of each is at its address.\n\n")
            for (p in parts) append("${p.name} ${p.version}: ${p.licence}" + (if (p.home.isEmpty()) "" else ", ${p.home}") + "\n")
            append(line).append("What lies inside some of them:\n\n").append(texts.resolve("inside.txt").readText().trim())
            for ((t, of) in notices.values) append(line).append(of.joinToString(", ")).append("\n\n").append(t)
            append("\n")
        })
        logger.lifecycle("${parts.size} libraries, ${notices.size} notices of their own")
    }
}
