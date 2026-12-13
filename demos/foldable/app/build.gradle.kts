plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.foldable"
    // Compose 1.13 (BOM 2026.11.01) needs compileSdk 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Own id so the demo installs beside Siren (io.github.ihaival.siren).
        applicationId = "io.github.ihaival.foldabledemo"
        // API 30: first release with the hinge angle sensor feature flag.
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            // FoldScreensTest renders the real screens with Robolectric and saves them here as PNGs.
            isIncludeAndroidResources = true
            all {
                it.systemProperty("fold.output", layout.buildDirectory.dir("outputs/fold-screens").get().asFile.absolutePath)
                it.maxHeapSize = "3g"
            }
        }
    }
}

dependencies {
    // Versions checked against Google Maven / Maven Central on 2026-12-01.
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.window:window:1.4.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
