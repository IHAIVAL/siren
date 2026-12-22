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
        // InnerTubeX only (Siren Next's YouTube Music playback, user card 12-13): JitPack builds it from its GitHub tag.
        // A local build of the same tag (mavenLocal, same coordinates) is taken first where JitPack cannot be reached.
        mavenLocal { content { includeGroup("com.github.MetrolistGroup.innertubex") } }
        maven("https://jitpack.io") { content { includeGroup("com.github.MetrolistGroup.innertubex") } }
    }
}

rootProject.name = "siren"
// Siren Next (docs/APP_REWRITE.md); the old :app module was removed after 2.8.7
include(":next")
// the watch app (docs/WATCH_PLAN.md)
include(":wear")
