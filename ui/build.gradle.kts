// The screens and rules the phone and the PC share (docs/RUST_PC_PLAN.md stage SU, ui/README.md). Neither app depends on
// this build: next/ and desktop/ each take the source folders in and compile them with their own Compose, so the phone's
// APK gets no library from here. This build compiles the PC's half (commonMain + desktopMain) and runs its tests.
plugins {
    // the same versions as ../desktop/build.gradle.kts
    id("org.jetbrains.kotlin.jvm") version "2.5.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
}

// Compose without Material, as on the phone (CLAUDE.md)
configurations.configureEach {
    exclude(group = "org.jetbrains.compose.material")
    exclude(group = "org.jetbrains.compose.material3")
}

dependencies {
    implementation(compose.desktop.currentOs)
    testImplementation("junit:junit:4.13.2")
}

apply(from = "shared.gradle.kts")

// The Kotlin that calls the Rust core, written by UniFFI from the core built for this computer (as desktop/ and next/ do)
abstract class CoreBindings : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Internal abstract val core: DirectoryProperty
    @get:OutputDirectory abstract val library: DirectoryProperty
    @get:OutputDirectory abstract val bindings: DirectoryProperty
    @get:Inject abstract val exec: ExecOperations

    @TaskAction fun run() {
        fun cargo(vararg args: String) = exec.exec { workingDir = core.get().asFile; commandLine(listOf("cargo") + args) }
        library.get().asFile.deleteRecursively()
        bindings.get().asFile.deleteRecursively()
        cargo("build", "--release", "--locked", "-p", "siren-ffi")
        val name = System.mapLibraryName("siren_ffi")
        val built = core.get().file("target/release/$name").asFile
        built.copyTo(library.get().file(name).asFile)
        cargo("run", "--locked", "-p", "siren-ffi", "--features", "bindgen", "--bin", "uniffi-bindgen", "--", "generate",
            built.path, "--language", "kotlin", "--no-format", "--out-dir", bindings.get().asFile.path)
    }
}
val coreBindings = tasks.register<CoreBindings>("coreBindings") {
    core.set(file("../core"))
    sources.from(fileTree("../core") { exclude("target") })
    library.set(layout.buildDirectory.dir("core/library"))
    bindings.set(layout.buildDirectory.dir("core/kotlin"))
}

kotlin { jvmToolchain(21) }

sourceSets {
    main { kotlin.srcDir(coreBindings.flatMap { it.bindings }) }
    // (and the phone's own tests of what is shared, as they are: the ones that run in Robolectric for android.graphics run
    // here over the PC's stand-ins, src/desktopTest/kotlin/org/robolectric)
    test {
        resources.setSrcDirs(listOf("../next/src/test/resources"))   // (their expected layouts)
        kotlin.setSrcDirs(listOf("src/desktopTest/kotlin", "src/sharedTest/kotlin", "../next/src/test/kotlin"))
        val phone = listOf("state/*", "layout/*", "look/MirrorTest.kt", "look/DarkCoverTest.kt", "look/StagePouredTest.kt", "look/SoftEdgesEverywhereTest.kt", "look/SoftsTest.kt", "look/Ambient*",
            "ui/ControlsClockTest.kt", "ytm/PicturePaceTest.kt", "ui/QualityContrastTest.kt", "ui/LineWrapTest.kt", "browse/Fixtures.kt", "browse/SpotifyListFake.kt",
            "lyrics/LyricsEditTest.kt", "lyrics/FileWordsTest.kt", "lyrics/MachineTranslateTest.kt",
            "share/ShareCardTest.kt", "share/ShareMotionTest.kt", "share/ShareClipTest.kt", "share/SharePlacesTest.kt").map { "com/oneuibook/siren/next/$it" }
        val mine = file("src/desktopTest/kotlin").toPath()
        kotlin.exclude("**/B250CanvasTest.kt")   // (Canvas's seam: the clips are not on the PC, stage PC5)
        kotlin.include { it.isDirectory || it.file.toPath().startsWith(mine) || phone.any { p -> it.path.startsWith(p.removeSuffix("*")) } }
    }
}

tasks.test {
    dependsOn(coreBindings)
    systemProperty("jna.library.path", layout.buildDirectory.dir("core/library").get().asFile.path)
}
tasks.test { testLogging { events("failed") } }
