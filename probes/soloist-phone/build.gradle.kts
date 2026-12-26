// The versions Siren builds with (the repository's build.gradle.kts)
buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0") }
}
plugins { id("com.android.application") version "9.5.3" apply false }
