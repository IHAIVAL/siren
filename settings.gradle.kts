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
        // InnerTubeX (Siren Next's YouTube Music playback, user card 12-13) and its QuackJS only: JitPack builds them from
        // their GitHub tags. A local build of the same tag (mavenLocal, same coordinates) is taken first where JitPack
        // cannot be reached.
        val metrolist = listOf("innertubex", "quackjs").map { "com.github.MetrolistGroup.$it" }
        mavenLocal { content { metrolist.forEach(::includeGroup) } }
        maven("https://jitpack.io") { content { metrolist.forEach(::includeGroup) } }
    }
}

rootProject.name = "siren"
// Siren Next (docs/APP_REWRITE.md); the old :app module was removed after 2.8.7
include(":next")
// the watch app (docs/WATCH_PLAN.md)
include(":wear")
