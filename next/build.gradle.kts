// Siren Next (docs/APP_REWRITE.md): the whole app rebuilt in Kotlin + Compose, beside the old app/ until the swap (N14).
// Libraries: Kotlin standard library, Compose and other official AndroidX only (user 12-05); anything else needs approval.
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile
import org.gradle.process.ExecOperations

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: the same git-ignored keystore.properties as app/ (never committed)
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

/**
 * The builds that have to do with the watch: Google's closed library that talks to it, all of src/watch, and (but a debug build) the
 * watch app inside. The official build is not among them (user card 12-23 21:03 KST "정식 버전에서는 빼기"): it has src/nowatch,
 * and nothing in it, its manifest, its pages or its licences tells of a watch. Put "release" in to have it there again.
 */
val withWatch = listOf("debug", "fast")

/**
 * The builds that can open Vulkan themselves to measure it (core/siren-gpu, src/testapp's GpuProbe.kt): the test builds alone, and never
 * before the user presses for it. Neither the library nor the code that loads it is in the official build.
 */
val withGraphicsProbe = listOf("debug", "fast")

/**
 * The builds that get the Linux runtime for Spotify's Soloist (soloist-runtime/, docs/SOLOIST_PHONE_SIREN_PLAN.md 6): the test builds
 * (user card 12-26 20:19 KST "Siren 안에 넣기", asked for those) and, since 26.1229.5, the official one (user 12-29 14:16 KST "무손실
 * 왜빼"). Spotify's own program is in none of them. [CheckSoloistRuntime] looks at each APK.
 */
val withSoloistRuntime = listOf("debug", "fast", "release")

android {
    namespace = "com.oneuibook.siren.next"
    // same SDKs as app/ (Compose BOM 2026.11.01 needs compileSdk 37.1)
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    // builds the Rust core (below) and strips the native libraries. AGP 9.5's own default, named so that CI caches and
    // PCs hold the same one
    ndkVersion = "28.2.13676358"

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
        jniLibs {
            useLegacyPackaging = true
            // (soloist-runtime/ finishes its files itself; its launcher and glibc's loader are no libraries for the NDK to work on)
            keepDebugSymbols += listOf("**/libsoloist*.so", "**/libglibc_*.so")
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // the screens and rules shared with the PC version (ui/README.md): taken in as source and compiled here with the
    // phone's own Compose, so nothing is added to the APK
    sourceSets.getByName("main").kotlin.srcDir("../ui/src/commonMain/kotlin")
    sourceSets.getByName("main").kotlin.srcDir("../ui/src/androidMain/kotlin")
    // (lyrics-ui 2.0.0's source, vendored: vendor/lyrics-ui/README.md)
    sourceSets.getByName("main").kotlin.srcDir("vendor/lyrics-ui/src")
    // (what the tests of both apps are made with)
    sourceSets.getByName("test").kotlin.srcDir("../ui/src/sharedTest/kotlin")
    // (what only the test app has: its sleep mode's alarm receiver; the release manifest is src/main's alone)
    sourceSets.getByName("debug").manifest.srcFile("src/testapp/AndroidManifest.xml")
    // (and its gray launcher icon, user 12-23)
    sourceSets.getByName("debug").res.srcDir("src/testapp/res")
    // (and the small clip of 버즈 진단)
    sourceSets.getByName("debug").assets.srcDir("src/testapp/assets")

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
    sourceSets.getByName("fast").res.srcDir("src/testapp/res")
    sourceSets.getByName("fast").assets.srcDir("src/testapp/assets")
    for (type in withGraphicsProbe) sourceSets.getByName(type).kotlin.srcDir("src/testapp/kotlin")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.testLogging { events("failed") }
                // Every test's app stays in memory: it and the core's objects hold each other (870 of them fill Gradle's 512 MB).
                it.maxHeapSize = "2g"
                // (and what they draw with is outside that heap: about 3,000 tests in one process took all the 15 GB of a computer, 01-02)
                if (it.name == "testDebugUnitTest") it.setForkEvery(60)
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
    // player cipher and PO-token contracts. User card 12-13 02:12 KST "InnerTubeX 라이브러리 추가"; GPL-3.0
    // (MetrolistGroup/innertubex, tag v0.14.0, JitPack): the APK that carries it is a GPL-3.0 work. It brings QuackJS
    // 0.1.4 (MetrolistGroup/quackjs, GPL-3.0, Kotlin only; user 12-23 15:38 KST) for the cipher, in place of quickjs-kt.
    // Its HTTP client is Ktor's (the version it is built with, 3.6.2), on the platform's own connection (no OkHttp).
    implementation("com.github.MetrolistGroup.innertubex:innertubex-android:v0.14.0")
    implementation("io.ktor:ktor-client-android:3.6.2")
    implementation("io.ktor:ktor-client-content-negotiation:3.6.2")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.2")
    // Music servers' SMB shares (docs/NETWORK_SOURCES_PLAN.md 9; user card 2026-12-21 23:55 KST "smbj 추가 승인"):
    // smbj 0.15.0 (Apache-2.0; Maven Central, checked 2026-12-21) with what it brings: Bouncy Castle bcprov-jdk18on
    // 1.85.2 (MIT-style), mbassador 1.3.2 (MIT), asn-one 0.6.0 (Apache-2.0), slf4j-api 2.0.18 (MIT; no binding: its
    // messages go nowhere). SMB 2/3 only.
    implementation("com.hierynomus:smbj:0.15.0")
    // The Rust core's bindings (core/, docs/RUST_PC_PLAN.md; user card 12-22 08:27 KST): the Kotlin that UniFFI writes calls
    // the library through JNA. The .aar holds JNA's own native part for Android, the jar the one for a JVM (unit tests)
    implementation("net.java.dev.jna:jna:5.19.1@aar")
    testImplementation("net.java.dev.jna:jna:5.19.1")
    // The watch app's messages (watch/, docs/WATCH_PLAN.md): Google's data layer, the only way a phone app and its watch app
    // talk over the watch's own Bluetooth link. User card 12-22 22:41 KST "Google 것 넣기". Closed source (Android SDK
    // terms), and the APK is a GPL-3.0 work: the official build does without it ([withWatch])
    for (type in withWatch) add("${type}Implementation", "com.google.android.gms:play-services-wearable:20.0.1")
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
// So do browse/PageFootTest and ui/PageFootShellTest (the one page put at one place after another), and
// browse/SearchFieldTest, ui/FieldShotTest and ui/SirenFieldTest (typed in letter by letter, the label on its way), and
// browse/AccountSwipeTest (its slides are watched frame by frame), browse/UnifiedPagesTest, browse/UnifiedHomePageTest and browse/UnifiedPlacesTest,
// and ui/WatchSettingsShotTest (its page follows an install step by step), and browse/LongListPageTest (a list's next pages come as it is scrolled).
tasks.withType<Test>().configureEach {
    if (name == "testDebugUnitTest") filter { excludeTestsMatching("*.BehaviourTest"); excludeTestsMatching("*.LyricsShotTest"); excludeTestsMatching("*.LyricsKeep*Test"); excludeTestsMatching("*.PouredAheadTest"); excludeTestsMatching("*.PlayerMovesTest"); excludeTestsMatching("*.PlayerAheadTest"); excludeTestsMatching("*.CaptionClockTest"); excludeTestsMatching("*.ListingRetryTest"); excludeTestsMatching("*.ArtistPageTest"); excludeTestsMatching("*.ArtistPageWideTest"); excludeTestsMatching("*.SearchPageTest"); excludeTestsMatching("*.AlbumPageTest"); excludeTestsMatching("*.AlbumPageWideTest"); excludeTestsMatching("*.SharedCoverSheetTest"); excludeTestsMatching("*.SongPickPageTest"); excludeTestsMatching("*.SearchPeekPageTest"); excludeTestsMatching("*.RailWidthDragTest"); excludeTestsMatching("*.RailWidthLocalDragTest"); excludeTestsMatching("*.YtmSearchOrderTest"); excludeTestsMatching("*.SharedCopyPageTest"); excludeTestsMatching("*.ArtChangeDemoTest"); excludeTestsMatching("*.LinkSettingsPairTest"); excludeTestsMatching("*.RecentAllPageTest"); excludeTestsMatching("*.UnifiedHomePageTest"); excludeTestsMatching("*.WidgetSettingsPageTest"); excludeTestsMatching("*.CoverEditorTest"); excludeTestsMatching("*.SearchSpeedTest"); excludeTestsMatching("*.YtmTapTest"); excludeTestsMatching("*.SearchStillTest"); excludeTestsMatching("*.SearchFieldTest"); excludeTestsMatching("*.FieldShotTest"); excludeTestsMatching("*.SirenFieldTest"); excludeTestsMatching("*.SearchShotTest"); excludeTestsMatching("*.SearchFlowPageTest"); excludeTestsMatching("*.SearchAllPageTest"); excludeTestsMatching("*.SearchLikedPageTest"); excludeTestsMatching("*.SearchOfflinePageTest"); excludeTestsMatching("*.PageFoot*Test"); excludeTestsMatching("*.CanvasEdge*Test"); excludeTestsMatching("*.FlipShrink*Test"); isFailOnNoMatchingTests = false; excludeTestsMatching("*.AccountSwipeTest"); excludeTestsMatching("*.UnifiedPagesTest"); excludeTestsMatching("*.UnifiedPlacesTest"); excludeTestsMatching("*.WatchSettingsShotTest"); excludeTestsMatching("*.LongListPageTest") }
}
// So do ui/SmallMotion*Test (docs/SMALL_MOTION_PLAN.md: small movements watched frame by frame).
val smallMotion = "*.SmallMotion*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(smallMotion) } }
// And the CiderMotion*Test (docs/CIDER_MOTION_PLAN.md 8), watched the same way.
val ciderMotion = "*.CiderMotion*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(ciderMotion) } }
// And browse/LocalGroupPagesTest (the phone's album and artist pages read what is told of them off the main thread).
val localGroups = "*.LocalGroupPagesTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(localGroups) } }
// And browse/ArtistRetry*Test and browse/HomeMoodKeptTest (a page that did not load, and home come back to).
val pageAgain = listOf("*.ArtistRetry*Test", "*.HomeMoodKeptTest", "*.YtmAgainTest", "*.YtmNothing*Test")
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { pageAgain.forEach { excludeTestsMatching(it) } } }
// And ui/LyricsLinkFieldTest (the sheet's search answers off the main thread, its field is typed in).
val linkField = "*.LyricsLinkFieldTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(linkField) } }
// And ui/WidgetTapShellTest (what a widget's tap opens in the whole app, waited for over several seconds of frames).
val widgetTap = "*.WidgetTapShellTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(widgetTap) } }
// And ui/Unseen*Test (the frames the real player asks for are counted).
val unseenRest = "*.Unseen*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(unseenRest) } }
// And ui/Sideways*Test (a phone on its side: the standing bar, pages in two columns, the player opening beside them), watched frame by frame.
val sideways = "*.Sideways*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(sideways) } }
// And browse/ListPage*Test (a service's playlist in the album page's look, its answers read off the main thread).
val listPages = "*.ListPage*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(listPages) } }
// And ui/LyricsWay*Test (the preview's line on the way between the split and the full window), watched frame by frame.
val lyricsWay = "*.LyricsWay*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(lyricsWay) } }
// And browse/HomeBoard*Test (the board of home's rows in the settings, home's answers read off the main thread).
val homeBoard = "*.HomeBoard*Test"
// And browse/HomeHideTest (what is kept off home), for the same reason.
val homeHide = "*.HomeHideTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(homeBoard); excludeTestsMatching(homeHide) } }
// And ui/LettersPlaceTest (the whole app gone round in one font and size after another).
val lettersPlace = "*.LettersPlaceTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(lettersPlace) } }
// And preview/PreviewPage*Test (the preview feed swiped through in the whole app).
val previewPage = "*.PreviewPage*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(previewPage) } }
// And browse/GiveSheetTest (an album's page and the sheet over it): after other tests in one JVM what it writes is not drawn.
val giveSheet = "*.GiveSheetTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(giveSheet) } }
// And ui/PlateauBareQualityTest, for the same reason.
val bareQuality = "*.PlateauBareQualityTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(bareQuality) } }
// And output/RemoteRouteSystemTest (Android 16 and 17 whole, with the system server's code: too much memory beside the rest).
val systemSide = "*.RemoteRouteSystemTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(systemSide) } }
// And ui/DeviceMenuShellTest (the list of devices opened and pressed in the whole app).
val deviceMenu = "*.DeviceMenuShellTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(deviceMenu) } }
// And ui/FrameStatsWindowTest (the whole app in a window folded, turned and resized, and what the frame record says of it).
val windowWays = "*.FrameStatsWindowTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(windowWays) } }
// And ui/AlbumSideMenuTest (the player's ⋮ and the album side's own, the whole app by touch: a JVM each)
val albumMenu = "*.AlbumSideMenu*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(albumMenu) } }
// And ui/LosslessSetupTest (Spotify 무손실's setup sheet over the whole app, following what its player does on other threads).
val losslessSetup = "*.LosslessSetupTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(losslessSetup) } }
// And settings/LinkClockTest (the page that says another device's clock is too far off, while it is open).
val linkClock = "*.LinkClockTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(linkClock) } }
// And ui/ColumnShellTest, ui/PlayBarShellTest, ui/SidePaneShellTest, ui/SongColsShellTest, ui/SearchLeavesTest and ui/SongPagesShellTest (a tablet on its side: the library column, the row that plays, what it opens beside the pages, the songs' columns and the playing song's pages, in the whole app).
val tabletColumn = listOf("*.ColumnShellTest", "*.PlayBarShellTest", "*.SidePaneShellTest", "*.SongColsShellTest", "*.SearchLeavesTest", "*.SongPagesShellTest")
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { tabletColumn.forEach { excludeTestsMatching(it) } } }
// Home and search as pictures (ui/HomeSearchBaselineTest): the whole app, only when its folder is named.
val homeSearch = "*.HomeSearchBaselineTest"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(homeSearch) } }
// And browse/SongEdit*Test (a playlist's songs drawn by their handles, watched frame by frame).
val songEdit = "*.SongEdit*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(songEdit) } }
// And ui/Access*Test (every page of the app read as a screen reader does, its keys and its letters at their largest).
val access = "*.Access*Test"
tasks.withType<Test>().configureEach { if (name == "testDebugUnitTest") filter { excludeTestsMatching(access) } }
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
        filter { includeTestsMatching("*.BehaviourTest"); includeTestsMatching("*.LyricsShotTest"); includeTestsMatching("*.LyricsKeep*Test"); includeTestsMatching("*.PouredAheadTest"); includeTestsMatching("*.PlayerMovesTest"); includeTestsMatching("*.PlayerAheadTest"); includeTestsMatching("*.CaptionClockTest"); includeTestsMatching("*.ListingRetryTest"); includeTestsMatching("*.ArtistPageTest"); includeTestsMatching("*.ArtistPageWideTest"); includeTestsMatching("*.SearchPageTest"); includeTestsMatching("*.AlbumPageTest"); includeTestsMatching("*.AlbumPageWideTest"); includeTestsMatching("*.SharedCoverSheetTest"); includeTestsMatching("*.SongPickPageTest"); includeTestsMatching("*.SearchPeekPageTest"); includeTestsMatching("*.RailWidthDragTest"); includeTestsMatching("*.RailWidthLocalDragTest"); includeTestsMatching("*.YtmSearchOrderTest"); includeTestsMatching("*.SharedCopyPageTest"); includeTestsMatching("*.ArtChangeDemoTest"); includeTestsMatching("*.LinkSettingsPairTest"); includeTestsMatching("*.RecentAllPageTest"); includeTestsMatching("*.UnifiedHomePageTest"); includeTestsMatching("*.WidgetSettingsPageTest"); includeTestsMatching("*.CoverEditorTest"); includeTestsMatching("*.SearchSpeedTest"); includeTestsMatching("*.YtmTapTest"); includeTestsMatching("*.SearchStillTest"); includeTestsMatching("*.SearchFieldTest"); includeTestsMatching("*.FieldShotTest"); includeTestsMatching("*.SirenFieldTest"); includeTestsMatching("*.SearchShotTest"); includeTestsMatching("*.SearchFlowPageTest"); includeTestsMatching("*.SearchAllPageTest"); includeTestsMatching("*.SearchLikedPageTest"); includeTestsMatching("*.SearchOfflinePageTest"); includeTestsMatching("*.PageFoot*Test"); includeTestsMatching("*.CanvasEdge*Test"); includeTestsMatching("*.FlipShrink*Test"); includeTestsMatching("*.AccountSwipeTest"); includeTestsMatching("*.UnifiedPagesTest"); includeTestsMatching("*.UnifiedPlacesTest"); includeTestsMatching("*.WatchSettingsShotTest"); includeTestsMatching("*.LongListPageTest") }
        filter { includeTestsMatching(smallMotion) }
        filter { includeTestsMatching(ciderMotion) }
        filter { includeTestsMatching(localGroups) }
        filter { pageAgain.forEach { includeTestsMatching(it) } }
        filter { includeTestsMatching(linkField) }
        filter { includeTestsMatching(widgetTap) }
        filter { includeTestsMatching(unseenRest) }
        filter { includeTestsMatching(sideways) }
        filter { includeTestsMatching(listPages) }
        filter { includeTestsMatching(lyricsWay) }
        filter { includeTestsMatching(homeBoard); includeTestsMatching(homeHide) }
        filter { includeTestsMatching(lettersPlace) }
        filter { includeTestsMatching(previewPage) }
        filter { includeTestsMatching(giveSheet) }
        filter { includeTestsMatching(bareQuality) }
        filter { includeTestsMatching(systemSide) }
        filter { includeTestsMatching(deviceMenu) }
        filter { includeTestsMatching(windowWays) }
        filter { includeTestsMatching(albumMenu) }
        filter { includeTestsMatching(losslessSetup) }
        filter { includeTestsMatching(homeSearch) }
        filter { includeTestsMatching(access) }
        filter { includeTestsMatching(linkClock) }
        filter { tabletColumn.forEach { includeTestsMatching(it) } }
        filter { includeTestsMatching(songEdit) }
        // (-PsirenBehaviourHalf=1 or 2: one half of the classes, told apart by their names, for two computers at once: next.yml. Every class is in one of them)
        providers.gradleProperty("sirenBehaviourHalf").orNull?.toInt()?.let { half ->
            require(half in 1..2)
            exclude { f -> !f.isDirectory && Math.floorMod(f.name.removeSuffix(".class").substringBefore('$').hashCode(), 2) != half - 1 }
        }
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

// ---------------------------------------------------------------- the Rust core (core/, docs/RUST_PC_PLAN.md stage RC0)
// Every variant gets the core's .so for its own CPU kinds and the Kotlin that calls it; unit tests load a build for this
// computer. Beside the Android SDK it needs rustup only: that brings the pinned Rust (core/rust-toolchain.toml), and the tasks
// below bring the NDK, cargo-ndk and CMake (libopus, the one part in C, is built with it).

/** Runs cargo in core/. */
abstract class CargoTask : DefaultTask() {
    @get:Inject abstract val execs: ExecOperations
    @get:Internal abstract val coreDir: DirectoryProperty
    /** The SDK's CMake, for the tasks that build the core. */
    @get:Internal abstract val cmake: DirectoryProperty

    /** Builds with the core's crates in them: [cargo] with the SDK's CMake and Ninja, the same on every computer. */
    protected fun build(args: List<String>, extraPath: File? = null, env: Map<String, String> = emptyMap()) {
        val bin = cmake.get().dir("bin").asFile
        val exe = bin.resolve(if (System.getProperty("os.name").startsWith("Windows")) "cmake.exe" else "cmake")
        cargo(args, listOfNotNull(extraPath, bin), env + mapOf("CMAKE" to exe.path, "CMAKE_GENERATOR" to "Ninja"))
    }

    protected fun cargo(args: List<String>, extraPath: List<File> = emptyList(), env: Map<String, String> = emptyMap()) {
        val exe = if (System.getProperty("os.name").startsWith("Windows")) "cargo.exe" else "cargo"
        // (an IDE's Gradle does not always see the PATH rustup set up)
        val home = System.getenv("CARGO_HOME")?.let(::File) ?: File(System.getProperty("user.home"), ".cargo")
        val pathKey = System.getenv().keys.firstOrNull { it.equals("PATH", ignoreCase = true) } ?: "PATH"
        val path = extraPath.map { it.path } + home.resolve("bin").path + System.getenv(pathKey).orEmpty().split(File.pathSeparator)
        val cargo = path.map { File(it, exe) }.firstOrNull { it.isFile }
            ?: throw GradleException("Siren's core is built with Rust, and cargo was not found: install rustup from https://rustup.rs and build again")
        execs.exec {
            workingDir = coreDir.get().asFile
            environment(pathKey, path.joinToString(File.pathSeparator))
            environment(env)
            commandLine(listOf(cargo.path) + args)
        }
    }
}

/** cargo-ndk, the pinned version, once per checkout (kept over a clean). */
abstract class InstallCargoNdk : CargoTask() {
    @get:Input abstract val version: Property<String>
    @get:OutputDirectory abstract val root: DirectoryProperty

    @TaskAction fun run() = cargo(listOf("install", "cargo-ndk", "--version", version.get(), "--locked", "--root", root.get().asFile.path))
}

/** The Android SDK's [name] in [version] ("ndk", "cmake"), when it is not there (AGP brings them only for its own C++ builds). */
abstract class InstallSdkPart : DefaultTask() {
    @get:Inject abstract val execs: ExecOperations
    @get:Input abstract val part: Property<String>
    @get:Input abstract val version: Property<String>
    @get:Internal abstract val sdk: DirectoryProperty

    fun there() = sdk.file("${part.get()}/${version.get()}/source.properties").get().asFile.isFile

    @TaskAction fun run() {
        val manager = sdk.get().file("cmdline-tools/latest/bin/sdkmanager" + if (System.getProperty("os.name").startsWith("Windows")) ".bat" else "").asFile
        val name = "${part.get()};${version.get()}"
        // (no answer to a licence question: one not accepted yet is the user's to accept)
        if (manager.isFile) execs.exec { commandLine(manager.path, "--sdk_root=${sdk.get().asFile.path}", name); isIgnoreExitValue = true }
        if (!there()) throw GradleException("Siren's core needs \"$name\": install it with Android Studio's SDK Manager (SDK Tools) or sdkmanager, then build again")
    }
}

/** The core for this computer: unit tests load it and the bindings are read from it. */
abstract class BuildCoreHost : CargoTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        build(listOf("build", "--locked", "-p", "siren-ffi"))
        val lib = System.mapLibraryName("siren_ffi")
        coreDir.get().file("target/debug/$lib").asFile.copyTo(out.get().file(lib).asFile, overwrite = true)
    }
}

/** The Kotlin side of the core, written by UniFFI. */
abstract class CoreBindings : CargoTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val host: DirectoryProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        out.get().asFile.deleteRecursively()
        build(listOf("run", "--locked", "-p", "siren-ffi", "--features", "bindgen", "--bin", "uniffi-bindgen", "--", "generate",
            host.get().file(System.mapLibraryName("siren_ffi")).asFile.path, "--language", "kotlin", "--no-format", "--out-dir", out.get().asFile.path))
    }
}

/** The core's .so for each of [abis]. */
abstract class BuildCoreAndroid : CargoTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Input abstract val abis: ListProperty<String>
    /** The libraries wanted: the core itself, and siren-gpu where the test builds' graphics check is. */
    @get:Input abstract val crates: ListProperty<String>
    @get:Input abstract val minSdk: Property<Int>
    @get:Input abstract val ndkVersion: Property<String>
    @get:Internal abstract val sdk: DirectoryProperty
    @get:InputDirectory @get:PathSensitive(PathSensitivity.NONE) abstract val cargoNdk: DirectoryProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        out.get().asFile.deleteRecursively()
        build(listOf("ndk") + abis.get().flatMap { listOf("-t", it) } +
            listOf("-P", minSdk.get().toString(), "-o", out.get().asFile.path, "build", "--release", "--locked") + crates.get().flatMap { listOf("-p", it) },
            cargoNdk.get().dir("bin").asFile, mapOf("ANDROID_NDK_HOME" to sdk.get().dir("ndk/${ndkVersion.get()}").asFile.path))
    }
}

/**
 * No method of our screens over [limit] in the APK as it ships, after R8 (3.15.0): Android never compiles a method of more than
 * 10,000 code units, neither ahead of time nor while it runs, and logs that only from 16,383 on. PlayerScreen had grown to
 * 24,210.
 */
abstract class CheckMethodSizes : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.NONE) abstract val apk: DirectoryProperty
    @get:Input abstract val limit: Property<Int>
    /** Whose methods: the starts of their classes' names, and of those left out (run once, at start). */
    @get:Input abstract val ours: ListProperty<String>
    @get:Input abstract val leftOut: ListProperty<String>
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction fun run() {
        val all = apk.get().asFile.walk().filter { it.extension == "apk" }.flatMap { f ->
            ZipFile(f).use { z -> z.entries().toList().filter { it.name.matches(Regex("classes\\d*\\.dex")) }.map { z.getInputStream(it).readBytes() } }
        }.flatMap { sizes(it) }.filter { (name, _) -> ours.get().any { name.startsWith(it) } && leftOut.get().none { name.startsWith(it) } }.toList()
        if (all.isEmpty()) throw GradleException("No method of ${ours.get()} in ${apk.get()}: the check reads nothing")
        val top = all.sortedByDescending { it.second }.take(10).joinToString("\n") { (name, size) -> "$size $name" }
        report.get().asFile.writeText(top + "\n")
        if (all.any { it.second > limit.get() })
            throw GradleException("A method over ${limit.get()} code units is never compiled on the phone: split it (as PlayerScreen's parts). The largest:\n$top")
    }

    /** Every method with code in a dex file, as class.method, and its size in code units (the format: source.android.com, Dalvik executable). */
    private fun sizes(dex: ByteArray): List<Pair<String, Int>> {
        val b = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
        var at = 0
        fun uleb(): Int { var r = 0; var s = 0; while (true) { val x = dex[at++].toInt(); r = r or (x and 127 shl s); if (x >= 0) return r; s += 7 } }
        val strings = b.getInt(0x3c); val types = b.getInt(0x44); val methods = b.getInt(0x5c); val classes = b.getInt(0x64)
        fun string(i: Int): String { at = b.getInt(strings + 4 * i); uleb(); val from = at; while (dex[at] != 0.toByte()) at++; return String(dex, from, at - from) }
        val out = mutableListOf<Pair<String, Int>>()
        for (c in 0 until b.getInt(0x60)) {
            val data = b.getInt(classes + 32 * c + 24)
            if (data == 0) continue
            val name = string(b.getInt(types + 4 * b.getInt(classes + 32 * c))).removePrefix("L").removeSuffix(";").replace('/', '.')
            at = data
            val fields = uleb() + uleb(); val direct = uleb(); val virtual = uleb()
            repeat(2 * fields) { uleb() }
            for (kind in listOf(direct, virtual)) {
                var method = 0
                repeat(kind) {
                    method += uleb(); uleb()
                    val code = uleb()
                    if (code != 0) { val back = at; out += "$name.${string(b.getInt(methods + 8 * method + 4))}" to b.getInt(code + 12); at = back }
                }
            }
        }
        return out
    }
}

val core = rootProject.layout.projectDirectory.dir("core")
val coreSources = fileTree(core) { exclude("target") }
val cmakeVersion = "3.31.6"
tasks.withType<CargoTask>().configureEach {
    coreDir.set(core)
    cmake.set(androidComponents.sdkComponents.sdkDirectory.map { it.dir("cmake/$cmakeVersion") })
}

val installCargoNdk = tasks.register<InstallCargoNdk>("installCargoNdk") {
    version.set("4.1.2")
    root.set(rootProject.layout.projectDirectory.dir(".gradle/cargo-ndk-4.1.2"))
}
tasks.withType<InstallSdkPart>().configureEach {
    sdk.set(androidComponents.sdkComponents.sdkDirectory)
    onlyIf { !there() }
}
val installCmake = tasks.register<InstallSdkPart>("installCmake") { part.set("cmake"); version.set(cmakeVersion) }
val installNdk = tasks.register<InstallSdkPart>("installNdk") {
    part.set("ndk")
    version.set(android.ndkVersion)
    // (one sdkmanager at a time)
    mustRunAfter(installCmake)
}
val coreHost = tasks.register<BuildCoreHost>("buildCoreHost") {
    dependsOn(installCmake)
    sources.from(coreSources)
    out.set(layout.buildDirectory.dir("core/host"))
}
androidComponents {
    onVariants { v ->
        val name = v.name.replaceFirstChar { it.uppercase() }
        val bindings = tasks.register<CoreBindings>("generate${name}CoreBindings") {
            dependsOn(installCmake)
            sources.from(coreSources)
            host.set(coreHost.flatMap { it.out })
        }
        v.sources.kotlin!!.addGeneratedSourceDirectory(bindings, CoreBindings::out)
        val libs = tasks.register<BuildCoreAndroid>("build${name}Core") {
            sources.from(coreSources)
            // (the same CPU kinds as the other native libraries of this variant: defaultConfig's and its build type's)
            abis.set((android.defaultConfig.ndk.abiFilters + android.buildTypes.getByName(v.buildType!!).ndk.abiFilters).sorted())
            crates.set(listOf("siren-ffi") + if (v.buildType in withGraphicsProbe) listOf("siren-gpu") else emptyList())
            minSdk.set(v.minSdk.apiLevel)
            ndkVersion.set(android.ndkVersion)
            dependsOn(installNdk, installCmake)
            sdk.set(sdkComponents.sdkDirectory)
            cargoNdk.set(installCargoNdk.flatMap { it.root })
        }
        v.sources.jniLibs!!.addGeneratedSourceDirectory(libs, BuildCoreAndroid::out)
        if (v.buildType != "debug") {
            val sizes = tasks.register<CheckMethodSizes>("check${name}MethodSizes") {
                apk.set(v.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK))
                limit.set(10_000)
                ours.set(listOf("com.oneuibook.siren.next.", "com.mocharealm.accompanist."))
                leftOut.set(listOf("com.oneuibook.siren.next.core.ffi."))
                report.set(layout.buildDirectory.file("reports/method-sizes-${v.name}.txt"))
            }
            tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(sizes) }
        }
    }
}
tasks.withType<Test>().configureEach {
    val host = coreHost.flatMap { it.out }
    inputs.dir(host).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("coreHost")
    systemProperty("jna.library.path", host.get().asFile.path)
}

// ---------------------------------------------------------------- the licences (licenses/, Settings > 정보 > 오픈소스 라이선스)
// The APK is a GPL-3.0 work because InnerTubeX is in it, and has to carry the licences and notices of what is in it: made from the
// release's own list of libraries and the core's crates, in the assets under licenses/. The builds with the watch have a list of their
// own, with Google's library in it.
extra["licenses.app"] = "Siren for Android"
extra["licenses.classpath"] = "releaseRuntimeClasspath"
extra["licenses.more"] = mapOf("licensesFast" to "fastRuntimeClasspath")
extra["licenses.rust"] = mapOf("../core" to "siren-ffi")
extra["licenses.target"] = "aarch64-linux-android"
extra["licenses.inside"] = "../licenses/inside-phone.txt"
extra["licenses.beside"] = listOf("../licenses/texts/onnxruntime-1.32.0.txt")
apply(from = "../licenses/notices.gradle.kts")

/** Puts the texts one folder down, where the page looks for them. */
abstract class LicenseAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val texts: ConfigurableFileCollection
    /** The watch app's texts, where it is inside: its own list, what it shares with the others is there already. */
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val watch: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        out.get().asFile.deleteRecursively()
        texts.asFileTree.forEach { it.copyTo(out.get().file("licenses/${it.name}").asFile) }
        watch.asFileTree.filter { it.name == "NOTICES.txt" }.forEach { it.copyTo(out.get().file("licenses/NOTICES-watch.txt").asFile) }
    }
}
androidComponents {
    onVariants { v ->
        val put = tasks.register<LicenseAssets>("put${v.name.replaceFirstChar { it.uppercase() }}Licenses") { texts.from(tasks.named(if (v.buildType in withWatch) "licensesFast" else "licenses")) }
        v.sources.assets!!.addGeneratedSourceDirectory(put, LicenseAssets::out)
    }
}

// ---------------------------------------------------------------- the Linux runtime for Spotify's Soloist (soloist-runtime/README.md)
// [withSoloistRuntime], at the top, says which builds get it. -PsirenSoloistRuntime: "auto" (as if not said) puts it in where this
// computer can build it (Linux, a gcc for the phone's processor, Debian's servers) and leaves it out elsewhere, which the app then
// says; "require" fails there (CI's APKs, next.yml and next-release.yml); "off" leaves it out.

/** Builds soloist-runtime/ for each of [abis]: its files into [out], what the APK has to say about them into [texts]. */
abstract class BuildSoloistRuntime : DefaultTask() {
    @get:Inject abstract val execs: ExecOperations
    @get:Internal abstract val dir: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val sources: ConfigurableFileCollection
    @get:Input abstract val abis: ListProperty<String>
    @get:Input abstract val mode: Property<String>
    /** What this computer lacks for it. */
    @get:Input abstract val lacks: ListProperty<String>
    /** Our own stand-in for Soloist too (native/test/fake_soloist.c): the emulator checks' build alone (ci/CiSoloist.kt). */
    @get:Input abstract val fake: Property<Boolean>
    @get:OutputDirectory abstract val out: DirectoryProperty
    @get:OutputDirectory abstract val texts: DirectoryProperty

    init {
        // (Debian's servers could not be reached last time: they are asked again)
        outputs.upToDateWhen { mode.get() == "off" || lacks.get().isNotEmpty() || out.get().asFile.list().orEmpty().isNotEmpty() }
    }

    @TaskAction fun run() {
        if (mode.get() !in listOf("auto", "require", "off")) throw GradleException("sirenSoloistRuntime is auto, require or off, not ${mode.get()}")
        empty()
        if (mode.get() == "off") return
        if (lacks.get().isNotEmpty()) return without("it needs ${lacks.get().joinToString()}")
        for (abi in abis.get()) {
            val done = execs.exec {
                commandLine(dir.get().file("make.sh").asFile.path, ARCH.getValue(abi), out.get().dir(abi).asFile.path, "--licences", texts.get().asFile.path)
                isIgnoreExitValue = true
            }.exitValue
            if (done == OFFLINE) return without("Debian's servers cannot be reached")
            if (done != 0) throw GradleException("soloist-runtime/make.sh ended with $done")
            if (fake.get()) execs.exec { commandLine(dir.get().file("native/build.sh").asFile.path, ARCH.getValue(abi), out.get().dir(abi).asFile.path, "fake") }
        }
    }

    private fun without(why: String) {
        if (mode.get() == "require") throw GradleException("The Linux runtime for Soloist has to be in this build, but $why")
        logger.warn("Built without the Linux runtime for Soloist: $why")
        empty()
    }
    private fun empty() { for (d in listOf(out, texts)) d.get().asFile.run { deleteRecursively(); mkdirs() } }

    companion object {
        const val OFFLINE = 3
        val ARCH = mapOf("arm64-v8a" to "arm64", "x86_64" to "x86_64")

        fun lacking(abis: List<String>): List<String> {
            if (System.getProperty("os.name") != "Linux") return listOf("Linux")
            val arm = System.getProperty("os.arch") == "aarch64"
            // (native/build.sh's compilers)
            val gcc = abis.map { if (it == "arm64-v8a") (if (arm) "gcc" else "aarch64-linux-gnu-gcc") else if (arm) "an x86_64 computer" else "gcc" }
            val path = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            return (gcc + "python3" + "readelf").distinct().filter { tool -> path.none { File(it, tool).canExecute() } }
        }
    }
}

/** The APK holds the runtime's files as they were built, or, with [runtime] not set, nothing of it at all. */
abstract class CheckSoloistRuntime : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.NONE) abstract val apk: DirectoryProperty
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val runtime: ConfigurableFileCollection
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val texts: ConfigurableFileCollection
    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction fun run() {
        val want = runtime.asFileTree.files.associateBy { "lib/${it.parentFile.name}/${it.name}" } + texts.asFileTree.files.associateBy { "assets/licenses/${it.name}" }
        val said = apk.get().asFile.walk().filter { it.extension == "apk" }.map { f ->
            ZipFile(f).use { z ->
                val its = z.entries().toList().filter { e -> e.name in want || NAMES.any { it in e.name.lowercase() } }
                val strange = its.map { it.name } - want.keys
                val gone = want.keys - its.map { it.name }.toSet()
                val changed = its.filter { e -> want[e.name]?.let { !it.readBytes().contentEquals(z.getInputStream(e).readBytes()) } ?: false }.map { it.name }
                if (strange.isNotEmpty() || gone.isNotEmpty() || changed.isNotEmpty())
                    throw GradleException("The Linux runtime for Soloist in ${f.name}: not to be there $strange, missing $gone, changed on the way $changed")
                "${f.name}: ${its.size} files of the Linux runtime for Soloist, ${its.sumOf { it.compressedSize } / 1024} KB"
            }
        }.toList()
        if (said.isEmpty()) throw GradleException("No APK in ${apk.get()}: the check reads nothing")
        report.get().asFile.writeText(said.joinToString("\n", postfix = "\n"))
        said.forEach { logger.lifecycle(it) }
    }

    companion object { val NAMES = listOf("soloist", "glibc", "libgcc") }
}

androidComponents {
    onVariants { v ->
        val name = v.name.replaceFirstChar { it.uppercase() }
        val check = tasks.register<CheckSoloistRuntime>("check${name}SoloistRuntime") {
            apk.set(v.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK))
            report.set(layout.buildDirectory.file("reports/soloist-runtime-${v.name}.txt"))
        }
        tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(check) }
        if (v.buildType !in withSoloistRuntime) return@onVariants
        val runtime = tasks.register<BuildSoloistRuntime>("build${name}SoloistRuntime") {
            dir.set(rootProject.layout.projectDirectory.dir("soloist-runtime"))
            fake.set(providers.gradleProperty("sirenCiHooks").map { it == "true" }.orElse(false))
            sources.from(fileTree(dir) { exclude("**/test/**", "**/*.md") }, rootProject.file("licenses/texts/LGPL-2.1.txt"))
            if (fake.get()) sources.from(dir.file("native/test/fake_soloist.c"))
            abis.set((android.defaultConfig.ndk.abiFilters + android.buildTypes.getByName(v.buildType!!).ndk.abiFilters).sorted())
            mode.set(providers.gradleProperty("sirenSoloistRuntime").orElse("auto"))
            lacks.set(abis.map { BuildSoloistRuntime.lacking(it) })
            texts.set(layout.buildDirectory.dir("soloist-runtime/${v.name}/licenses"))
        }
        v.sources.jniLibs!!.addGeneratedSourceDirectory(runtime, BuildSoloistRuntime::out)
        tasks.named<LicenseAssets>("put${name}Licenses") { texts.from(runtime.flatMap { it.texts }) }
        check.configure {
            this.runtime.from(runtime.flatMap { it.out })
            texts.from(runtime.flatMap { it.texts })
        }
    }
}

// ---------------------------------------------------------------- the watch app (docs/WATCH_INSTALL_PLAN.md 4.3)
// [withWatch], at the top, says which builds have to do with the watch: they get src/watch (its code, texts and service), the others
// src/nowatch. The test build also carries the watch app of the same build (wear/: same package, key and versionCode), which
// Settings > 워치 puts on the watch; its SHA-256 beside it is looked at before it is sent. A debug build has none and says so. Its cards
// in the guide and in the news (settings/Tour.kt) and its libraries among the licences go by whether it is inside.
for (type in android.buildTypes) android.sourceSets.getByName(type.name).run {
    val at = if (type.name in withWatch) "src/watch" else "src/nowatch"
    kotlin.srcDir("$at/kotlin")
    if (type.name in withWatch) res.srcDir("$at/res")
}
androidComponents {
    for (type in withWatch) onVariants(selector().withBuildType(type)) { it.sources.manifests.addStaticManifestFile("src/watch/AndroidManifest.xml") }
}
abstract class TakeWatchApp : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val from: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        val apk = from.asFileTree.files.single { it.extension == "apk" }.readBytes()
        val dir = out.get().dir("watch").asFile
        dir.deleteRecursively()
        dir.mkdirs()
        dir.resolve("siren-watch.apk").writeBytes(apk)
        dir.resolve("siren-watch.apk.sha256").writeText(MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) })
    }
}
androidComponents {
    for (type in withWatch - "debug") onVariants(selector().withBuildType(type)) { v ->
        val watch = configurations.create("${v.name}WatchApp") { isCanBeConsumed = false }
        dependencies.add(watch.name, dependencies.project(mapOf("path" to ":wear", "configuration" to "${v.name}WatchApk")))
        val take = tasks.register<TakeWatchApp>("take${v.name.replaceFirstChar { it.uppercase() }}WatchApp") { from.from(watch) }
        v.sources.assets!!.addGeneratedSourceDirectory(take, TakeWatchApp::out)
        val its = configurations.create("${v.name}WatchLicenses") { isCanBeConsumed = false }
        dependencies.add(its.name, dependencies.project(mapOf("path" to ":wear", "configuration" to "licenseTexts")))
        tasks.named<LicenseAssets>("put${v.name.replaceFirstChar { it.uppercase() }}Licenses") { this.watch.from(its) }
    }
}
