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
include(":app")
// Siren Next, the rebuild (docs/APP_REWRITE.md); replaces :app at N14
include(":next")
