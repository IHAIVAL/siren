// What a PC build needs to compile the shared screens, in one place: ui/'s own build and desktop/ both say
//     apply(from = "../ui/shared.gradle.kts")      (ui/: "shared.gradle.kts")
// The calling build brings Kotlin, Compose Multiplatform and the core's UniFFI bindings (package …next.core.ffi).
apply(from = rootDir.resolve("../ui/strings.gradle.kts"))

val here = rootDir.resolve("../ui")
val strings = layout.buildDirectory.dir("strings")

the<SourceSetContainer>().named("main") {
    (extensions.getByName("kotlin") as SourceDirectorySet).apply {
        srcDirs(here.resolve("src/commonMain/kotlin"), here.resolve("src/desktopMain/kotlin"), here.resolve("../next/vendor/lyrics-ui/src"),
            files(strings.map { it.dir("kotlin") }).builtBy("pcStrings"))
        // (the lyrics library's Android half; the PC's is in src/desktopMain/kotlin/com/mocharealm)
        exclude("**/AndroidMeshGlyphBatch.kt", "**/LyricsGlyphBackend.android.kt", "**/LyricsTrace.android.kt",
            "**/*Boundaries.android.kt", "**/LyricsLayerPaintObserver.android.kt")
    }
    resources.srcDir(files(strings.map { it.dir("resources") }).builtBy("pcStrings"))
}

dependencies {
    // the phone's frosted glass, the same version (../next/build.gradle.kts)
    "implementation"("dev.chrisbanes.haze:haze:2.2.0")
    "implementation"("dev.chrisbanes.haze:haze-blur:2.2.0")
    // the lyrics' lines (their screen's source is ../next/vendor/lyrics-ui) and the rounded shape it uses, the phone's versions
    "implementation"("com.mocharealm.accompanist:lyrics-core:0.5.1")
    "implementation"("com.mocharealm.gaze:capsule:2.1.1-patch2")
    // the Rust core's bindings call it through JNA (the phone's version)
    "implementation"("net.java.dev.jna:jna:5.19.1")
}
