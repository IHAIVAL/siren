import groovy.json.JsonSlurper
import groovy.xml.XmlSlurper
import groovy.xml.slurpersupport.GPathResult
import java.util.zip.ZipInputStream

/*
 * The licences an app of Siren carries, made into its build/licenses by the task `licenses`: Siren's own, the whole GPL-3.0, where the
 * app as it is handed out is under it because InnerTubeX in it is, and NOTICES.txt: every library in it by name, version and licence, with the
 * notices its makers ask to be kept. The lists come from the build itself (each library's POM, `cargo metadata`), so a library added
 * later is in them by itself; one whose licence nobody states stops the build.
 *
 * Used by a build script that says before, for its own app:
 *   extra["licenses.app"]       = its name                     "Siren for Windows"
 *   extra["licenses.classpath"] = what it is run with          "runtimeClasspath", or "releaseRuntimeClasspath" for the phone
 *   extra["licenses.rust"]      = its Rust, folder to crate    mapOf("../core" to "siren-ffi"); emptyMap<String, String>() for the watch
 *   extra["licenses.target"]    = what that is built for       "x86_64-pc-windows-msvc", or "aarch64-linux-android"
 *   extra["licenses.inside"]    = a text written by hand about what no list tells (Skia inside Skiko, source taken in and changed, ...);
 *                                 not needed where there is no such thing (the watch)
 *   extra["licenses.more"]      = further lists of the app,    not needed; for the phone mapOf("licensesFast" to "fastRuntimeClasspath"): a build
 *                                 for builds with other        of it with other libraries, made by a task of that name into a folder of that name
 *                                 libraries                    beside build/licenses
 *   extra["licenses.beside"]    = whole texts to lie beside    not needed; for the phone listOf("../licenses/texts/onnxruntime-1.32.0.txt"),
 *                                 which is ThirdPartyNotices.txt of Microsoft's own onnxruntime package of the version the app uses
 *   apply(from = "../licenses/notices.gradle.kts")
 */
fun told(name: String) = checkNotNull(extra["licenses.$name"]) { "say licenses.$name first" }
val app = told("app") as String
@Suppress("UNCHECKED_CAST") val lists = mapOf("licenses" to told("classpath") as String) + (if (extra.has("licenses.more")) extra["licenses.more"] as Map<String, String> else emptyMap())
@Suppress("UNCHECKED_CAST") val rust = told("rust") as Map<String, String>
val target = told("target") as String
val inside = if (extra.has("licenses.inside")) file(extra["licenses.inside"] as String) else null
@Suppress("UNCHECKED_CAST") val beside = (if (extra.has("licenses.beside")) extra["licenses.beside"] as List<String> else emptyList()).map { file(it) }
/** The folder this script lies in. */
val here: File = file("../licenses")

interface CargoRuns { @get:Inject val exec: ExecOperations }
val cargoRuns = objects.newInstance<CargoRuns>()

class Part(val name: String, val version: String, val licence: String, val home: String, val texts: List<String>)

val NOTICE_FILE = Regex("""(?i)(LICEN[SC]E|COPYING|COPYRIGHT|NOTICE|UNLICENSE)[^/]*""")
val WHOLE = mapOf("Apache License" to "Version 2.0, January 2004", "Mozilla Public License" to "Version 2.0", "GNU GENERAL PUBLIC LICENSE" to "Version 3")

/** Not the licences that lie beside the list in full. */
fun own(text: String) = text.isNotBlank() && WHOLE.none { (name, version) -> text.trim().take(400).let { name.lowercase() in it.lowercase() && version in it } }

fun texts(z: ZipInputStream, into: MutableList<String>) {
    while (true) {
        val e = z.nextEntry ?: return
        val name = e.name.substringAfterLast('/')
        when {
            e.isDirectory || name.endsWith(".class") -> {}
            // (the jar inside an Android library)
            name.endsWith(".jar") -> texts(ZipInputStream(z), into)
            NOTICE_FILE.matches(name) -> into += z.readBytes().decodeToString()
        }
    }
}

fun jars(classpath: String): List<Part> = configurations[classpath].resolvedConfiguration.resolvedArtifacts.map { a ->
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
    val texts = ArrayList<String>()
    ZipInputStream(a.file.inputStream().buffered()).use { texts(it, texts) }
    Part("${id.group}:${id.name}", id.version, licences.joinToString(" or ").ifEmpty { error("no licence stated: $id") }, home, texts)
}

/** The crates that end up inside [root]'s library: not what only builds them. */
@Suppress("UNCHECKED_CAST")
fun crates(workspace: File, root: String): List<Part> {
    val out = java.io.ByteArrayOutputStream()
    cargoRuns.exec.exec {
        workingDir = workspace
        commandLine("cargo", "metadata", "--format-version", "1", "--locked", "--filter-platform", target)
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

for ((task, classpath) in lists) tasks.register(task) {
    val texts = here.resolve("texts")
    val own = file("../LICENSE")
    val to = layout.buildDirectory.dir(task)
    inputs.files(configurations[classpath], here, listOfNotNull(inside), beside, own, rust.keys.map { "$it/Cargo.lock" })
    inputs.property("target", target)
    outputs.dir(to)
    doLast {
        val out = to.get().asFile
        delete(out)
        out.mkdirs()
        own.copyTo(out.resolve("Siren-MIT.txt"))
        for (f in beside) f.copyTo(out.resolve(f.name))
        val parts = (jars(classpath) + rust.flatMap { (folder, crate) -> crates(file(folder), crate) }).distinctBy { it.name to it.version }.sortedBy { it.name.lowercase() }
        val gpl = parts.any { "innertubex" in it.name }
        for (n in listOfNotNull("GPL-3.0.txt".takeIf { gpl }, "Apache-2.0.txt", "MPL-2.0.txt".takeIf { parts.any { p -> "MPL" in p.licence || "Mozilla" in p.licence } })) texts.resolve(n).copyTo(out.resolve(n))
        val notices = LinkedHashMap<String, Pair<String, MutableList<String>>>()
        for (p in parts) for (t in p.texts.filter(::own)) {
            val clean = t.replace("\r", "").lines().joinToString("\n") { it.trimEnd() }.trim()
            notices.getOrPut(clean.filterNot { it.isWhitespace() }) { clean to ArrayList() }.second.let { if (p.name !in it) it += p.name }
        }
        val line = "\n\n" + "-".repeat(100) + "\n\n"
        out.resolve("NOTICES.txt").writeText(buildString {
            if (gpl) {
                append("$app is free software. Its own source is under the MIT licence (Siren-MIT.txt); the app as it is handed out also\n")
                append("holds InnerTubeX, which is under the GNU General Public License 3.0, so as a whole it is under that licence (GPL-3.0.txt)\n")
                append("and comes WITHOUT ANY WARRANTY. Its whole source, with what builds it: https://github.com/IHAIVAL/siren\n\n")
            } else append("The source of $app is free software under the MIT licence (Siren-MIT.txt): https://github.com/IHAIVAL/siren\n\n")
            if (rust.isNotEmpty()) {
                append("Rust's standard library, inside Siren's own native libraries, is under the MIT licence or the Apache License 2.0,\n")
                append("https://github.com/rust-lang/rust\n\n")
            }
            append("The libraries in it. The licences many of them share are beside this file in full; the source of each is at its address.\n\n")
            if (parts.any { it.name.startsWith("com.google.android.gms:") })
                append("The exception is Google's Play services libraries (com.google.android.gms): Google gives them out without their source.\n\n")
            for (p in parts) append("${p.name} ${p.version}: ${p.licence}" + (if (p.home.isEmpty()) "" else ", ${p.home}") + "\n")
            if (inside != null) append(line).append("What comes with them or lies inside them:\n\n").append(inside.readText().trim())
            for ((t, of) in notices.values) append(line).append(of.joinToString(", ")).append("\n\n").append(t)
            append("\n")
        })
        logger.lifecycle("${parts.size} libraries, ${notices.size} notices of their own")
    }
}
