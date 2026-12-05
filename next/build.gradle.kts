// Siren Next (docs/APP_REWRITE.md): the whole app rebuilt in Kotlin + Compose, beside the old app/ until the swap (N14).
// Libraries: Kotlin standard library, Compose and other official AndroidX only (user 12-05); anything else needs approval.
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: the same git-ignored keystore.properties as app/ (never committed)
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

android {
    namespace = "com.oneuibook.siren.next"
    // same SDKs as app/ (Compose BOM 2026.11.01 needs compileSdk 37.1)
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // own package so it installs next to Siren (user 12-05 "Siren Next"); N14 moves it to io.github.ihaival.siren
        applicationId = "io.github.ihaival.siren.next"
        minSdk = 31
        targetSdk = 37
        versionCode = (findProperty("sirenVersionCode") as String?)?.toInt() ?: 1
        // next/VERSION (CI passes it with the run number as versionCode)
        versionName = (findProperty("sirenVersionName") as String?) ?: rootProject.file("next/VERSION").readText().trim()
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging { events("failed") }
            }
        }
    }
}

dependencies {
    // Compose: the BOM app/ and demos/foldable build with (Google Maven, 2026-12-01). No Material.
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    // ComponentActivity.setContent: latest stable on Google Maven (checked 2026-12-05)
    implementation("androidx.activity:activity-compose:1.13.0")
    // media session, notification, lock screen and Bluetooth buttons (AndroidX, allowed 12-05); latest stable on Google
    // Maven (checked 2026-12-05)
    implementation("androidx.media3:media3-session:1.11.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
