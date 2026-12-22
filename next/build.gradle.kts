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
        // the emulator checks' build (ci/Ci.kt): only the CI job that drives the emulator passes -PsirenCiHooks=true
        buildConfigField("boolean", "CI_HOOKS", if ((findProperty("sirenCiHooks") as String?) == "true") "true" else "false")
        // (ONNX Runtime, for reading lyric videos, brings native code for four CPU kinds, 150 MB in a debug APK: only the
        // 64-bit ARM one the phones use; the test builds add x86_64 below)
        ndk { abiFilters += listOf("arm64-v8a") }
        // Self-test relay (relay/, a Cloudflare Worker) that puts testers' reports on GitHub: its address and app key
        // come from CI (next.yml, from the repository's secrets, as debug-apk.yml does for the old app); empty = no relay.
        // The key only keeps casual callers out (anyone can read it from an APK): the relay's limits do the real work.
        // the test app ("Siren (테스트)", debug and fast): its sleep mode, rest/Dormant.kt; the release build sets it false
        buildConfigField("boolean", "TEST_APP", "true")
        val relayUrl = ((findProperty("sirenRelayUrl") as String?) ?: "").filter { it.isLetterOrDigit() || it in ":/.-_" }
        val relayKey = ((findProperty("sirenRelayKey") as String?) ?: "").filter { it.isLetterOrDigit() }
        buildConfigField("String", "SELFTEST_RELAY_URL", "\"$relayUrl\"")
        buildConfigField("String", "SELFTEST_RELAY_KEY", "\"$relayKey\"")
    }

    // (as the old app: native libraries compressed in the APK; libonnxruntime.so alone is 36 MB stored)
    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // (lyrics-ui 2.0.0's source, vendored: vendor/lyrics-ui/README.md)
    sourceSets.getByName("main").kotlin.srcDir("vendor/lyrics-ui/src")
    // (what only the test app has: its sleep mode's alarm receiver; the release manifest is src/main's alone)
    sourceSets.getByName("debug").manifest.srcFile("src/testapp/AndroidManifest.xml")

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
        debug {
            // (the test builds are checked on an x86_64 emulator before they go out: the same APK has to run there
            // without the ARM translator, which crashed the old app at start on the Windows emulator, 12-05)
            ndk { abiFilters += listOf("x86_64") }
        }
        release {
            isMinifyEnabled = true
            buildConfigField("boolean", "TEST_APP", "false")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
            // next-release.yml's emulator smoke builds a second copy with x86_64 added (-PsirenSmokeX86=true); the
            // published APK stays arm64-v8a only
            if ((findProperty("sirenSmokeX86") as String?) == "true") ndk { abiFilters += listOf("x86_64") }
        }
        // Speed plan S1 (coordinator 12-07, "testRelease as proposed"; Gradle refuses build type names starting with
        // "test", so "fast"): the test builds users get are built like the release (R8, not debuggable: Compose runs
        // several times faster than in a debug build) but keep Siren Next's package, so each installs over the last
        // with its data. Frames are still recorded (ci/FrameStats: BUILD_TYPE != "release"); the main-thread message
        // log only when Settings > Debug turns it on. Signed with the release key when keystore.properties is there
        // (next.yml writes it from the release secrets: one key on every branch, user 12-20), else the debug key.
        create("fast") {
            initWith(getByName("release"))
            buildConfigField("boolean", "TEST_APP", "true")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    sourceSets.getByName("fast").manifest.srcFile("src/testapp/AndroidManifest.xml")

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
    // the lyrics' lines and their motion (user 12-06 "가사 애니메이션 … 걍 외부 라이브러리 써"; the versions the old app
    // has, app/build.gradle.kts). lyrics-ui 2.0.0 is built from its source in vendor/lyrics-ui (Apache-2.0; 0.0.8 b49
    // feedback 1: its caption drawing changed, see vendor/lyrics-ui/README.md); it no longer brings Compose material3.
    implementation("com.mocharealm.accompanist:lyrics-core:0.5.1")
    // (what lyrics-ui 2.0.0 itself depends on for its rounded line backgrounds; it came with it before, same version)
    implementation("com.mocharealm.gaze:capsule-android:2.1.1-patch2")
    // the frosted glass of the bars, strip, menus and sheets (user 12-06 "14 ㅇㅋ": Haze approved; latest stable on
    // Maven Central, checked 2026-12-06: 2.x keeps the blur in its own artifact)
    implementation("dev.chrisbanes.haze:haze:2.2.0")
    implementation("dev.chrisbanes.haze:haze-blur:2.2.0")
    // Lyric videos' burned-in Korean lines read on the phone (lyrics/VideoOcr.kt: PaddleOCR models run by ONNX Runtime,
    // as 0.20.0; user 12-06 approved it for Next). Version as the old app's (1.32.0).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    // YouTube Music played from the signed-in account (Premium audio), as BitChord does: InnerTubeX's client catalogue,
    // player cipher (QuickJS) and PO-token contracts. User card 12-13 02:12 KST "InnerTubeX 라이브러리 추가"; GPL-3.0
    // (MetrolistGroup/innertubex, tag v0.7.0, JitPack): the APK that carries it is a GPL-3.0 work. Its HTTP client is
    // Ktor's (the version it is built with, 3.5.2), on the platform's own connection (no OkHttp).
    implementation("com.github.MetrolistGroup.innertubex:innertubex-android:v0.7.0")
    implementation("io.ktor:ktor-client-android:3.5.2")
    implementation("io.ktor:ktor-client-content-negotiation:3.5.2")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.5.2")
    // Music servers' SMB shares (docs/NETWORK_SOURCES_PLAN.md 9; user card 2026-12-21 23:55 KST "smbj 추가 승인"):
    // smbj 0.15.0 (Apache-2.0; Maven Central, checked 2026-12-21) with what it brings: Bouncy Castle bcprov-jdk18on
    // 1.85.2 (MIT-style), mbassador 1.3.2 (MIT), asn-one 0.6.0 (Apache-2.0), slf4j-api 2.0.18 (MIT; no binding: its
    // messages go nowhere). SMB 2/3 only.
    implementation("com.hierynomus:smbj:0.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}

// The behaviour test (ui/BehaviourTest: the whole app driven by touches on every device) needs the app's own
// animations to run; under Robolectric, Compose keeps the frame clock of the first activity a JVM shows, so after other
// UI tests nothing would move. It runs in a JVM of its own, right after the other unit tests. So does the lyrics
// picture test (ui/LyricsShotTest, and ui/CaptionClockTest): the lyrics library lays its lines out off the main thread and shows them on a later
// frame, which never comes after another UI test. So do the pages that read their answer off the main thread and draw it
// when it comes back (the page tests, browse/YtmSearchOrderTest): after another UI test the answer's step never runs.
// So does settings/LinkSettingsPairTest (2.10.2: its page never redrew the code after other UI tests), and
// browse/CoverEditorTest (3.4.0: in the full unit run its shape chip's tap never reached the editor; alone it passes).
tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") filter { excludeTestsMatching("*.BehaviourTest"); excludeTestsMatching("*.LyricsShotTest"); excludeTestsMatching("*.CaptionClockTest"); excludeTestsMatching("*.ListingRetryTest"); excludeTestsMatching("*.ArtistPageTest"); excludeTestsMatching("*.ArtistPageWideTest"); excludeTestsMatching("*.SearchPageTest"); excludeTestsMatching("*.AlbumPageTest"); excludeTestsMatching("*.AlbumPageWideTest"); excludeTestsMatching("*.SharedCoverSheetTest"); excludeTestsMatching("*.SongPickPageTest"); excludeTestsMatching("*.SearchPeekPageTest"); excludeTestsMatching("*.RailWidthDragTest"); excludeTestsMatching("*.RailWidthLocalDragTest"); excludeTestsMatching("*.YtmSearchOrderTest"); excludeTestsMatching("*.SharedCopyPageTest"); excludeTestsMatching("*.ArtChangeDemoTest"); excludeTestsMatching("*.LinkSettingsPairTest"); excludeTestsMatching("*.RecentAllPageTest"); excludeTestsMatching("*.WidgetSettingsPageTest"); excludeTestsMatching("*.CoverEditorTest"); excludeTestsMatching("*.CanvasEdge*Test"); isFailOnNoMatchingTests = false }
}
// golden/ (golden/README.md) is read by golden/GoldenTest: a changed answer there runs the unit tests again.
tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") {
        inputs.dir(rootProject.file("golden")).withPropertyName("golden").withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.property("goldenRecord", providers.environmentVariable("GOLDEN_RECORD").orElse(""))
    }
}
afterEvaluate {
    val unit = tasks.named<Test>("testDebugUnitTest")
    val behaviour = tasks.register<Test>("behaviourDebugUnitTest") {
        description = "Drives the whole app by touch on each device window (ui/BehaviourTest), in a JVM of its own."
        group = "verification"
        testClassesDirs = files(provider { unit.get().testClassesDirs })
        classpath = files(provider { unit.get().classpath })
        filter { includeTestsMatching("*.BehaviourTest"); includeTestsMatching("*.LyricsShotTest"); includeTestsMatching("*.CaptionClockTest"); includeTestsMatching("*.ListingRetryTest"); includeTestsMatching("*.ArtistPageTest"); includeTestsMatching("*.ArtistPageWideTest"); includeTestsMatching("*.SearchPageTest"); includeTestsMatching("*.AlbumPageTest"); includeTestsMatching("*.AlbumPageWideTest"); includeTestsMatching("*.SharedCoverSheetTest"); includeTestsMatching("*.SongPickPageTest"); includeTestsMatching("*.SearchPeekPageTest"); includeTestsMatching("*.RailWidthDragTest"); includeTestsMatching("*.RailWidthLocalDragTest"); includeTestsMatching("*.YtmSearchOrderTest"); includeTestsMatching("*.SharedCopyPageTest"); includeTestsMatching("*.ArtChangeDemoTest"); includeTestsMatching("*.LinkSettingsPairTest"); includeTestsMatching("*.RecentAllPageTest"); includeTestsMatching("*.WidgetSettingsPageTest"); includeTestsMatching("*.CoverEditorTest"); includeTestsMatching("*.CanvasEdge*Test") }
        setForkEvery(1)
        testLogging { events("failed") }
        mustRunAfter(unit)
        doFirst {
            val u = unit.get()
            jvmArgs(u.allJvmArgs.filter { !it.startsWith("-Xmx") && !it.startsWith("-Xms") })
            systemProperties(u.systemProperties)
            u.environment.forEach { (k, v) -> environment(k, v) }
            workingDir = u.workingDir
            maxHeapSize = u.maxHeapSize
        }
    }
    unit.configure { finalizedBy(behaviour) }
}

// The GitHub alpha (user 12-06, .github/workflows/next-release.yml): release builds take the app's final package and
// replace the old app on the phone; debug test builds keep io.github.ihaival.siren.next, so the two install side by side.
// The label comes from src/release/res ("Siren").
androidComponents {
    onVariants(selector().withBuildType("release")) { it.applicationId.set("io.github.ihaival.siren") }
}
