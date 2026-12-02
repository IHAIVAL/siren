// Versions pinned 2026-11-29 from the official release notes (see docs/PROGRESS.md).
buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        // AGP 9.x compiles Kotlin itself (built-in Kotlin). Without this line AGP 9.5 falls back to KGP 2.2.10.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    id("com.android.application") version "9.5.1" apply false
    // Compose compiler plugin, same version as Kotlin (user 2026-12-02: the album shelf motion is made in Compose,
    // "compose로 바꿀 예정이잖아. 걍 compose로 만들지"; the same set the foldable demo builds with)
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}
