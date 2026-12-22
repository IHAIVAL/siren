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

kotlin { jvmToolchain(21) }

sourceSets {
    main { kotlin.setSrcDirs(listOf("src/commonMain/kotlin", "src/desktopMain/kotlin")) }
    // (and the phone's own tests of what is shared, as they are, where they need no Android)
    test {
        resources.setSrcDirs(listOf("../next/src/test/resources"))   // (their expected layouts)
        kotlin.setSrcDirs(listOf("src/desktopTest/kotlin", "../next/src/test/kotlin"))
        val phone = listOf("state/*", "layout/*").map { "com/oneuibook/siren/next/$it" }
        val mine = file("src/desktopTest/kotlin").toPath()
        kotlin.exclude("**/B250CanvasTest.kt")   // (Canvas's seam: the clips are not on the PC, stage PC5)
        kotlin.include { it.isDirectory || it.file.toPath().startsWith(mine) || phone.any { p -> it.path.startsWith(p.removeSuffix("*")) } }
    }
}

tasks.test { testLogging { events("failed") } }
