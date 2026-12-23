// The PC version's own build (docs/RUST_PC_PLAN.md stage PC0), apart from the phone's: it needs no Android SDK.
// Run it with the repository's wrapper: .\gradlew.bat -p desktop run
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // InnerTubeX, as in ../settings.gradle.kts
        val metrolist = listOf("innertubex", "quackjs").map { "com.github.MetrolistGroup.$it" }
        mavenLocal { content { metrolist.forEach(::includeGroup) } }
        maven("https://jitpack.io") { content { metrolist.forEach(::includeGroup) } }
    }
}

rootProject.name = "siren-desktop"
