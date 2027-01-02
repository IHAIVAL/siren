import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.jar.Manifest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.imageio.ImageIO
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    // the same Kotlin as the phone app (../build.gradle.kts)
    id("org.jetbrains.kotlin.jvm") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    // (user card 12-23 00:12 KST, with cpal, wry and tao in native/)
    id("org.jetbrains.compose") version "1.13.0"
}

// The day the build is given (YY.MMDD.R, R = its order that day; user 12-27), the phone's form too; the same as VERSION in Main.kt.
version = "27.0103.1"

// Compose without Material, as on the phone (CLAUDE.md)
configurations.configureEach {
    exclude(group = "org.jetbrains.compose.material")
    exclude(group = "org.jetbrains.compose.material3")
}

/** Whether SMB servers, and smbj for them, are in the app (gradle.properties). */
val smb = providers.gradleProperty("siren.smb").get().toBoolean()

dependencies {
    implementation(compose.desktop.currentOs)
    // the bindings UniFFI writes call the libraries through JNA (the phone's version)
    implementation("net.java.dev.jna:jna:5.19.1")
    // YouTube Music, the phone's way and versions (../next/build.gradle.kts): user card 12-23 04:31 KST "InnerTubeX와 Ktor 넣기".
    // InnerTubeX is GPL-3.0, so the PC app that carries it is a GPL-3.0 work (as is QuackJS, which it brings).
    implementation("com.github.MetrolistGroup.innertubex:innertubex-desktop:v0.14.0")
    // (the phone's engine is ktor-client-android; its stand-in is our own: src/main/kotlin/io/ktor/client/engine/android)
    implementation("io.ktor:ktor-client-core:3.6.2")
    implementation("io.ktor:ktor-client-content-negotiation:3.6.2")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.2")
    // Music servers over SMB, the phone's (../next/build.gradle.kts), with what it brings; user card 12-25 11:21 KST "넣기"; siren.smb=false (gradle.properties) leaves it out
    if (smb) implementation("com.hierynomus:smbj:0.15.0")
    testImplementation("junit:junit:4.13.2")
}

kotlin { jvmToolchain(21) }

// The phone's own screens (ui/), with the libraries they bring (ui/README.md)
apply(from = "../ui/shared.gradle.kts")

// (the PC's own texts beside them, res/values, values-ko and values-ja)
tasks.named("pcStrings") { (property("res") as ConfigurableFileCollection).from(fileTree("res") { include("*/*.xml") }) }

// The phone's players and what plays with them, built from where they are: what they ask of a phone is its own small interfaces
// (Voice, Focus, InAppDevice, SoloistHost, InAppWeb), which this app answers for a PC
val phoneParts = tasks.register<Sync>("phoneParts") {
    from("../next/src/main/kotlin") {
        val next = "com/oneuibook/siren/next"
        include("$next/local/LocalPlayback.kt", "$next/local/PlaceKept.kt", "$next/local/LocalSound.kt", "$next/local/ReplayGain.kt", "$next/local/YtmSongs.kt",
            "$next/link/Link.kt", "$next/link/Handover.kt", "$next/link/Friends.kt", "$next/link/Mine.kt", "$next/link/LinkHost.kt", "$next/link/LinkShare.kt", "$next/link/LentSongs.kt", "$next/link/ToldQuality.kt", "$next/output/Outputs.kt", "$next/output/DeviceForm.kt",
            "$next/share/ServerFiles.kt", "$next/playback/PlayRouter.kt", "$next/playback/SameSong.kt", "$next/playlist/MixedQueue.kt",
            "$next/preview/EngineVoice.kt", "$next/spotify/SpotifyPlayback.kt", "$next/spotify/AppSession.kt", "$next/spotify/InAppTrace.kt",
            "$next/ytm/YtmStream.kt", "$next/ytm/YtmItx.kt", "$next/ytm/YtmBotGuard.kt",
            // (the user's music servers; what they ask of the device: src/main/kotlin/…/net/NetDevice.kt)
            "$next/net/*.kt", "$next/settings/NetWords.kt", "$next/settings/ServerForm.kt")
        exclude("$next/net/NetDevice.kt")
        if (!smb) exclude("$next/net/SmbFs.kt")
    }
    into(layout.buildDirectory.dir("phone-parts"))
    // Spotify's Soloist: by name, as what the phone has behind SoloistHost and InAppWeb lies beside these
    from("../next/src/main/kotlin") {
        include(listOf("OneSpotifyDevice", "SkipFade", "SoloistControls", "SoloistHost", "SoloistLevel", "SoloistNow", "SoloistText", "SoloistView", "SpotifySoloist")
            .map { "com/oneuibook/siren/next/spotify/soloist/$it.kt" })
    }
}
kotlin.sourceSets.main {
    kotlin.srcDir(phoneParts)
    if (!smb) kotlin.srcDir("src/nosmb/kotlin")
    // (ui/'s own build plays nothing and has no servers, and says so in files of these names; here are the phone's)
    val silent = listOf("local/LocalPlayback.kt", "playback/PlayRouter.kt", "ytm/YtmStream.kt", "net/NetMusic.kt", "settings/NetWords.kt").map { file("../ui/src/desktopMain/kotlin/com/oneuibook/siren/next/$it") }
    kotlin.exclude { it.file in silent }
}
// (what the tests of both apps are made with)
kotlin.sourceSets.test { kotlin.srcDir("../ui/src/sharedTest/kotlin") }

// ---------------------------------------------------------------- the Rust side: ../core (as it is) and native/

/** Builds one Rust library for this computer, and the Kotlin that calls it. */
abstract class RustLibrary : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Internal abstract val workspace: DirectoryProperty
    @get:Input abstract val crate: Property<String>
    @get:OutputDirectory abstract val library: DirectoryProperty
    @get:OutputDirectory abstract val bindings: DirectoryProperty
    @get:Inject abstract val exec: ExecOperations

    private fun cargo(vararg args: String) {
        exec.exec {
            workingDir = workspace.get().asFile
            commandLine(listOf("cargo") + args)
        }
    }

    @TaskAction fun run() {
        library.get().asFile.deleteRecursively()
        bindings.get().asFile.deleteRecursively()
        cargo("build", "--release", "--locked", "-p", crate.get())
        val name = System.mapLibraryName(crate.get().replace('-', '_'))
        val built = workspace.get().file("target/release/$name").asFile
        built.copyTo(library.get().file(name).asFile)
        cargo("run", "--locked", "-p", crate.get(), "--features", "bindgen", "--bin", "uniffi-bindgen", "--", "generate",
            built.path, "--language", "kotlin", "--no-format", "--out-dir", bindings.get().asFile.path)
    }
}

val rust = listOf("siren-ffi" to file("../core"), "siren-desktop" to file("native")).map { (name, dir) ->
    tasks.register<RustLibrary>("build" + name.split('-').joinToString("") { it.replaceFirstChar(Char::uppercase) }) {
        crate.set(name)
        workspace.set(dir)
        sources.from(fileTree(dir) { exclude("target") })
        library.set(layout.buildDirectory.dir("rust/$name/library"))
        bindings.set(layout.buildDirectory.dir("rust/$name/kotlin"))
    }
}

// (Compose puts what is in <root>/common beside the app and says where, see Libraries.kt)
val appLibraries = tasks.register<Sync>("appLibraries") {
    rust.forEach { from(it.flatMap(RustLibrary::library)) }
    into(layout.buildDirectory.dir("app-resources/common"))
}

sourceSets.main { rust.forEach { kotlin.srcDir(it.flatMap(RustLibrary::bindings)) } }

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(appLibraries) }
// (Java's own https drops an "Origin" it is given, Android's sends it: YouTube Music's lists are asked with one)
val SENDS_ORIGIN = "-Dsun.net.http.allowRestrictedHeaders=true"
// (the clean-up the app asks for when its window goes out of sight, PcApp.rest: beside the music, which is only 120 ms ahead)
val CLEANS_BESIDE = "-XX:+ExplicitGCInvokesConcurrent"
// (a build for trying things out says so, Main.kt's TEST_APP; -PsirenRelease=true: the one for everyone)
val TRIED = if (providers.gradleProperty("sirenRelease").orNull == "true") emptyList() else listOf("-Dsiren.test=true")

tasks.test {
    jvmArgs(listOf(SENDS_ORIGIN) + TRIED)
    // (the core holds each app's callbacks as long as the process lives: one app in the user's, some three hundred here, a megabyte or two each.
    // With Gradle's own 512 MB the last classes ran out)
    maxHeapSize = "1536m"
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        // (so that a run that stops says at which test)
        events("started", "failed", "skipped")
    }
    dependsOn(appLibraries)
    systemProperty("compose.application.resources.dir", layout.buildDirectory.dir("app-resources/common").get().asFile.path)
}

compose.desktop {
    application {
        mainClass = "com.oneuibook.siren.next.desktop.MainKt"
        jvmArgs += listOf(SENDS_ORIGIN, CLEANS_BESIDE) + TRIED
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "SirenPc"
            packageVersion = "1.0.0"
            vendor = "Siren"
            description = "Siren"
            appResourcesRootDir.set(layout.buildDirectory.dir("app-resources"))
            // jdk.unsupported: JNA and Compose; java.net.http: InnerTubeX's requests, Soloist's socket
            modules("jdk.unsupported", "jdk.accessibility", "jdk.crypto.ec", "java.net.http")
        }
        // (R8's counterpart for desktops, ProGuard, would need rules for JNA; it is not that big)
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}

// ---------------------------------------------------------------- what is handed over

extra["licenses.app"] = "Siren for Windows"
extra["licenses.classpath"] = "runtimeClasspath"
extra["licenses.rust"] = mapOf("native" to "siren-desktop", "../core" to "siren-ffi")
extra["licenses.target"] = "x86_64-pc-windows-msvc"
extra["licenses.inside"] = "../licenses/inside-pc.txt"
apply(from = "../licenses/notices.gradle.kts")

val windows = System.getProperty("os.name").startsWith("Windows")
interface Runs { @get:Inject val exec: ExecOperations }
val runs = objects.newInstance<Runs>()

/**
 * Makes `app/siren.jsa` in the app's folder [to] with the Java that lies there: the app goes once through its pages (Tour.kt),
 * Java writes down which classes it took, and puts those into the archive. An archive that does not fit what it finds later
 * (another Java, a changed jar) is passed over by Java itself, and the app starts as it would without.
 */
fun classArchive(to: File) {
    val tour = layout.buildDirectory.dir("tour").get().asFile
    delete(tour)
    tour.mkdirs()
    val classes = tour.resolve("classes.lst")
    fun java(vararg args: String) = runs.exec.exec {
        workingDir = to
        commandLine(listOf(to.resolve("runtime/bin/javaw.exe").path) + args)
    }
    java("-XX:DumpLoadedClassList=${classes.path}", "@app/siren.args", "--tour", tour.path)
    check(tour.resolve("done.txt").isFile) { "the app did not get through its tour" }
    // (Java takes the archive only while the jars have the dates they had at its making: PcPlace.dated gives them this one again on the user's PC)
    to.resolve("app").listFiles { f -> f.name.endsWith(".jar") }!!.forEach { check(it.setLastModified(1_577_836_800_000)) }
    val archive = to.resolve("app/siren.jsa")
    java("-Xshare:dump", "-XX:SharedClassListFile=${classes.path}", "-XX:SharedArchiveFile=app/siren.jsa", "@app/siren.args")
    check(archive.length() > 20_000_000) { "no class archive" }
    val args = to.resolve("app/siren.args").run { ("\"-XX:SharedArchiveFile=app/siren.jsa\"\n" + readText()).also { writeText(it) } }
    // (an archive it does not take Java passes over without a word: asked with "on", it ends instead)
    val asked = tour.resolve("asked.args").apply { writeText(args.substringBeforeLast('\n')) }
    java("-Xshare:on", "@${asked.path}", "-version")
    logger.lifecycle("${tour.resolve("start.txt").readText()} without the archive; ${classes.readLines().size} classes, ${archive.length() / 1024 / 1024} MB")
}

val OTHER_SYSTEMS = Regex("^com/sun/jna/(?!win32-x86-64/)[a-z0-9]+-[a-z0-9-]+/")
/** The tables of Picnic, a signature scheme of Bouncy Castle's that was given up and that nothing here asks for: 1.2 MB of the download. */
val PICNIC = Regex("^org/bouncycastle/pqc/legacy/picnic/lowmcL\\d\\.bin\\.properties$")
/** What a jar was signed with, 0.7 MB in Bouncy Castle's with the sums in its manifest. Java asks a library's jar for none, and one written again without its tables is no longer the jar that was signed. */
val SIGNATURE = Regex("^META-INF/[^/]+\\.(SF|RSA|DSA|EC)$")

/**
 * [jar] written again with nothing in it pressed together: the zip around the folder then presses it as a whole, where a jar's
 * classes, each pressed by itself, share nothing. A third less to download, for 60 MB more on the disk.
 * JNA's own library for every other system stays out of the Windows app: 1.6 MB of the download that nothing there can load.
 * [PICNIC] and [SIGNATURE] stay out too: GitHub takes no file over 100 MiB, and 27.0102.2 was 1.4 MB over it.
 */
fun loosen(jar: File) {
    val loose = File(jar.path + ".new")
    ZipFile(jar).use { from ->
        ZipOutputStream(loose.outputStream().buffered()).use { to ->
            val signed = from.entries().asSequence().any { SIGNATURE.matches(it.name) }
            for (e in from.entries()) {
                if (windows && OTHER_SYSTEMS.containsMatchIn(e.name) || PICNIC.matches(e.name) || SIGNATURE.matches(e.name)) continue
                var bytes = from.getInputStream(e).use { it.readBytes() }
                // (what it says of the jar stays, the sums of each file go with the signature)
                if (signed && e.name == "META-INF/MANIFEST.MF") bytes = ByteArrayOutputStream().also { m ->
                    Manifest(bytes.inputStream()).apply { entries.clear() }.write(m)
                }.toByteArray()
                to.putNextEntry(ZipEntry(e.name).apply {
                    method = ZipEntry.STORED
                    size = bytes.size.toLong()
                    crc = CRC32().apply { update(bytes) }.value
                    time = 1_577_836_800_000
                })
                to.write(bytes)
                to.closeEntry()
            }
        }
    }
    check(jar.delete() && loose.renameTo(jar)) { "$jar could not be written again" }
}

/** The app's picture as Windows wants it for the Start menu and its list of apps: one file with a PNG for each size. */
fun icon(png: File, to: File) {
    val whole = ImageIO.read(png)
    val sizes = listOf(16, 20, 24, 32, 40, 48, 64, 256)
    val pictures = sizes.map { px ->
        var b = whole
        // (halved step by step: in one step most of its pixels would not be looked at)
        while (b.width > px) {
            val half = maxOf(px, b.width / 2)
            b = BufferedImage(half, half, BufferedImage.TYPE_INT_ARGB).also {
                val g = it.createGraphics()
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                g.drawImage(b, 0, 0, half, half, null)
                g.dispose()
            }
        }
        ByteArrayOutputStream().also { check(ImageIO.write(b, "png", it)) }.toByteArray()
    }
    val out = ByteBuffer.allocate(6 + 16 * sizes.size + pictures.sumOf { it.size }).order(ByteOrder.LITTLE_ENDIAN)
    out.putShort(0).putShort(1).putShort(sizes.size.toShort())
    var at = 6 + 16 * sizes.size
    for ((px, p) in sizes.zip(pictures)) {
        // (0: 256 pixels)
        out.put(px.toByte()).put(px.toByte()).put(0).put(0).putShort(1).putShort(32).putInt(p.size).putInt(at)
        at += p.size
    }
    pictures.forEach { out.put(it) }
    to.writeBytes(out.array())
}

/**
 * The app's folder as it is given to the user. jpackage's SirenPc.exe is Java's launcher with our name written into it, signed by
 * no one, and Defender refused it on the user's PC (Trojan:Win32/Ulthar.A!ml, a guess by machine learning). So the app starts the
 * plain Java way instead: Siren.cmd opens javaw.exe, as the Eclipse Foundation made and signed it, with the list jpackage wrote.
 * A Siren.exe can come back when Siren has a signature of its own.
 *
 * Beside the app's jars lies `siren.jsa`, Java's own archive of the classes the app uses, already read and checked
 * ([classArchive]): on CI's Windows the first picture comes after 2.9 s instead of 4.6 s with it.
 */
tasks.register<Sync>("handOver") {
    val made = layout.buildDirectory.dir("compose/binaries/main/app/SirenPc")
    val java = javaToolchains.launcherFor(project.java.toolchain).map { it.metadata.installationPath }
    val out = layout.buildDirectory.dir("hand-over/Siren")
    dependsOn("createDistributable")
    // (jvm.lib is for programs that are linked to Java, of no use here)
    // (left out of the folder, but the app's arguments are read from it: without this a build with others was taken for the last one)
    inputs.file(made.map { it.file("app/SirenPc.cfg") })
    from(made) { exclude("SirenPc.exe", "app/SirenPc.cfg", "app/.jpackage.xml", "runtime/lib/jvm.lib") }
    from(java.map { it.file("bin/javaw.exe") }) { into("runtime/bin") }
    from(tasks.named("licenses")) { into("licenses") }
    into(out)
    doLast {
        val cfg = made.get().file("app/SirenPc.cfg").asFile.readLines()
        fun all(name: String) = cfg.filter { it.startsWith("$name=") }.map { it.substringAfter('=').replace("\$APPDIR", "app").replace('\\', '/') }
        val args = all("java-options").filterNot { it.startsWith("-Djpackage") } + listOf("-cp", all("app.classpath").joinToString(";")) + all("app.mainclass")
        val to = out.get().asFile
        to.resolve("app/siren.args").writeText(args.joinToString("\n") { "\"$it\"" })
        // (what PcPlace.kt and PcUpdate.kt know a Siren's folder and its version by)
        to.resolve("app/version.txt").writeText("$version")
        icon(file("src/main/resources/siren.png"), to.resolve("app/siren.ico"))
        // (before the archive, which knows the jars by their size)
        to.resolve("app").listFiles { f -> f.name.endsWith(".jar") }!!.forEach(::loosen)
        if (windows) classArchive(to)
        // (Java finds its own files by the PC's code page: a folder whose name that page has no letters for cannot be started from, by its short name neither)
        to.resolve("Siren.cmd").writeText(listOf("@echo off", "cd /d \"%~dp0\"", "start \"\" \"runtime\\bin\\javaw.exe\" @app\\siren.args %*", "").joinToString("\r\n"))
        // (last: what has to be there, and how large, for PcPlace.missing. The version is asked for by itself)
        to.resolve("app/files.txt").writeText(to.walk().filter { it.isFile }.map { it.length() to it.relativeTo(to).invariantSeparatorsPath }
            .filterNot { (_, name) -> name == "app/version.txt" || name == "app/files.txt" }.sortedBy { it.second }.joinToString("") { (bytes, name) -> "$bytes $name\n" })
    }
}
