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
}
