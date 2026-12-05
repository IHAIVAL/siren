import java.time.Duration
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: values come from keystore.properties next to settings.gradle.kts (git-ignored, never committed):
//   storeFile=<path to .jks>  storePassword=…  keyAlias=…  keyPassword=…
// Without that file assembleRelease still builds, but the APK is unsigned.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

android {
    // Source package (namespace) stays com.oneuibook.prism so upstream changes merge easily; the app id is our own.
    namespace = "com.oneuibook.prism"
    // Compose 1.13 (BOM 2026.11.01, as in demos/foldable) needs compileSdk 37.1; the app still targets 35.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.ihaival.siren"
        minSdk = 31
        targetSdk = 35
        // The only place the version is set; MainActivity.VERSION reads BuildConfig.VERSION_NAME.
        // MAJOR.MINOR.PATCH (docs/VERSIONING.md): CI passes it (-PsirenVersionName=0.1.3 -PsirenVersionCode=<run>) from
        // .github/semver.py; the release workflow passes the tag's version, so every published APK installs over the last.
        versionCode = (findProperty("sirenVersionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("sirenVersionName") as String?) ?: "0.1.0"

        // Spotify OAuth redirect: sirenmusic://callback (manifest intent filter, Spotify.REDIRECT, callback check)
        val redirectScheme = "sirenmusic"
        manifestPlaceholders["redirectScheme"] = redirectScheme
        buildConfigField("String", "REDIRECT_SCHEME", "\"$redirectScheme\"")

        // (ONNX Runtime brings native code for four CPU kinds, 150MB in a debug APK: only the 64-bit ARM one, which the
        // Fold6 and the Tab S10+ use, so the APK stays under GitHub's 100MB file limit for the download link)
        ndk { abiFilters += listOf("arm64-v8a") }
        // (the side-by-side emulator rig only, -PsirenCiHooks=true: the x86_64 code too, so the app runs on an x86_64
        // emulator without the ARM translator, which crashed it at start on the Windows emulator, 12-05)
        if ((findProperty("sirenCiHooks") as String?) == "true") ndk { abiFilters += listOf("x86_64") }

        // In-app updates come from this repository's GitHub Releases
        buildConfigField("String", "UPDATE_REPO", "\"IHAIVAL/siren\"")

        // Self-test relay (relay/, a Cloudflare Worker) that puts testers' reports on GitHub: its address and app key
        // come from CI (debug-apk.yml, from the repository's secrets); empty = no relay, the token / zip paths remain.
        // The key only keeps casual callers out (anyone can read it from an APK): the relay's limits do the real work.
        val relayUrl = ((findProperty("sirenRelayUrl") as String?) ?: "").filter { it.isLetterOrDigit() || it in ":/.-_" }
        val relayKey = ((findProperty("sirenRelayKey") as String?) ?: "").filter { it.isLetterOrDigit() }
        buildConfigField("String", "SELFTEST_RELAY_URL", "\"$relayUrl\"")
        buildConfigField("String", "SELFTEST_RELAY_KEY", "\"$relayKey\"")

        // CI's emulator screenshots (device-shots.yml) drive the player through CiHooks: only its own build passes
        // -PsirenCiHooks=true; every other APK ignores those intents
        buildConfigField("boolean", "CI_HOOKS", if ((findProperty("sirenCiHooks") as String?) == "true") "true" else "false")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Native libraries go into the APK compressed (2026-12-02, "가볍게"): libonnxruntime.so alone is 36 MB stored
    // uncompressed (the default since minSdk 23), which made the download ~44 MB. Compressed, the installer unpacks it
    // to the app's lib folder once; the cost is that extra copy on the phone, not a slower start.
    packaging {
        jniLibs { useLegacyPackaging = true }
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
            // R8 on (2026-12-02, "가볍게") in its most careful form: it only drops unused library code; the app's own
            // classes are kept whole and unrenamed, with no optimisation passes (see proguard-rules.pro), so WebView
            // bridges, ONNX Runtime's JNI and reflection keep working and crash reports keep readable stack traces.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // PrismUiTest writes its screenshots here (it only saves PNGs, it does not compare them)
                it.systemProperty("prism.output", layout.buildDirectory.dir("outputs/ui-screens").get().asFile.absolutePath)
                // the player builds its cover mirrors at once (on a device off the UI thread): the tests look at a frame
                // right after asking for one; NowPlaying.inlineBuilds is turned off where the threaded builds are tested
                it.systemProperty("siren.inlineBlur", "true")
                it.jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
                // (the every-panel sweep launches many window sizes with full-size frames: more room than the default)
                it.maxHeapSize = "4g"
                // (CI 12-03: some test runs stalled for about an hour inside one test, and the log could not say which;
                // each test's start and end is printed, and a test run that goes past 45 minutes is stopped)
                it.testLogging { events("started", "passed", "skipped", "failed") }
                it.timeout.set(Duration.ofMinutes(45))
            }
        }
    }
}

dependencies {
    // Cover fill B (user 2026-12-01, "인물 인식되면 B로", approved with that pick): runs the LaMa model the app downloads
    // on first use (CoverFill). Version from Maven Central's release metadata (1.32.0, 2026-11-13).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    // Jetpack Compose (user 2026-12-02, approved: "compose로 만들지"), first for the album / playlist shelf motion
    // (ShelfMotion.kt), hosted in ComposeViews inside the View pages. Only ui, foundation and animation; the BOM is the
    // one demos/foldable builds with (checked against Google Maven 2026-12-01).
    val composeBom = platform("androidx.compose:compose-bom:2026.11.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    // the settings rows' ripple (SettingsCompose), the same pressed colour as the View rows; only the ripple, not Material
    implementation("androidx.compose.material:material-ripple")
    // Lyrics view trial (user 2026-12-03, "다 써봐", then "ㅇㅇ" to Accompanist again with the estimated fill; Settings > Debug, LyricsLab.kt).
    // Accompanist lyrics-ui (Apache-2.0) 2.0.0 and its lyrics-core 0.5.1, from Maven Central's release metadata
    // (2026-12-03). amlv was tried and dropped. Kept only if the user picks it.
    implementation("com.mocharealm.accompanist:lyrics-ui:2.0.0")
    implementation("com.mocharealm.accompanist:lyrics-core:0.5.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}


// Unit tests only: AGP compiles them against a JDK image built from android.jar (java.base only), but
// PrismUiTest writes GIFs with javax.imageio / java.awt (module java.desktop). Compile them against the
// full JDK with android.jar on the classpath (AGP already puts it there), as the old tests/ui/run.ps1 did.
tasks.withType<JavaCompile>().configureEach {
    if (name.contains("UnitTest")) {
        // AGP registers the provider after this block runs, so drop it right before compiling
        doFirst { options.compilerArgumentProviders.removeIf { it.javaClass.simpleName == "JdkImageInput" } }
    }
}
