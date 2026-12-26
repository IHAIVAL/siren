import java.util.Properties

plugins { id("com.android.application") }

// The same key as Siren's builds, so that each build installs over the last one (git-ignored file, made by CI)
val key = Properties().apply { rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) } }
// what native/build.sh and glibc/prepare.py made: libs/<abi>/, and for the tests libs/test-assets/ (native/make.sh)
val libs = rootProject.file("libs")

android {
    namespace = "io.github.ihaival.siren.soloistprobe"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "io.github.ihaival.siren.soloistprobe"
        // clone3 is allowed to apps from Android 14 (docs/SOLOIST_PHONE_PLAN.md 4)
        minSdk = 34
        targetSdk = 37
        versionCode = (findProperty("probeCode") as String?)?.toInt() ?: 1
        versionName = "0.1.$versionCode"
    }

    signingConfigs {
        if (key.getProperty("storeFile") != null) create("release") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }

    // release: what the user gets, 64-bit ARM, fetches from Spotify's address only (src/release/…/Variant.kt).
    // debug: for CI's emulator only, x86_64, with a stand-in for Soloist and a test that walks through the steps
    buildTypes {
        release {
            isMinifyEnabled = false
            ndk { abiFilters += "arm64-v8a" }
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        debug { ndk { abiFilters += "x86_64" } }
    }
    sourceSets {
        getByName("main") {
            jniLibs.directories += libs.resolve("jni").path
            assets.directories += libs.resolve("licences").path
        }
        getByName("debug") { assets.directories += libs.resolve("test-assets").path }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true // unpacked at installation: they are programs, started from there
            keepDebugSymbols += "**/*.so" // and stay byte for byte what prepare.py wrote
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
}

dependencies { testImplementation("junit:junit:4.13.2") }
