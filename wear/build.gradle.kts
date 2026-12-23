// Siren on the watch (docs/WATCH_PLAN.md): a Wear OS companion of the phone app (next/), in its own APK. It plays nothing
// itself: it shows and controls what the phone's Siren plays.
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The same git-ignored release key as next/: the watch and the phone only talk when both the package and the key match
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}

android {
    namespace = "com.oneuibook.siren.next.wear"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "io.github.ihaival.siren.next"
        // Wear OS 4, which every Galaxy Watch with Wear OS (Watch4 on) has been updated to
        minSdk = 33
        targetSdk = 37
        versionCode = (findProperty("sirenVersionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("sirenVersionName") as String?) ?: rootProject.file("next/VERSION").readText().trim()
        // (res/values/wear.xml: the phone sees which build is on the watch)
        resValue("string", "wear_build", "siren_watch_b$versionCode")
    }

    buildFeatures { compose = true; resValues = true }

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

    // the same three kinds as next/ ("fast": the test build that goes out)
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        create("fast") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }
    // (the test app's gray launcher icon, the phone's own files; the release build keeps src/main's)
    for (t in listOf("debug", "fast")) sourceSets.getByName(t).res.srcDir("../next/src/testapp/res")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions { unitTests { isIncludeAndroidResources = true } }
}

dependencies {
    // the phone app's Compose, no Material and no Wear library: the round screen's layout is Siren's own
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    // the link to the phone (user card 12-22 "Google 것 넣기", see next/build.gradle.kts)
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    // the tile (user card 12-23 00:12 KST "넣기", this app only)
    implementation("androidx.wear.tiles:tiles:1.6.2")
    implementation("androidx.wear.protolayout:protolayout:1.4.2")
    // (the tile's answers are its ListenableFuture; the two above bring this very version, named here to be compiled against)
    implementation("androidx.concurrent:concurrent-futures:1.3.0")
    // the entry in the Now Bar, and the song on a watch face (user card 12-23 03:16 KST "둘 다 넣기", this app only)
    implementation("androidx.wear:wear-ongoing:1.1.1")
    implementation("androidx.wear.watchface:watchface-complications-data-source:1.3.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}

/** What the watch has in common with the phone, taken from next/ as it is: one copy of each. */
abstract class PhoneSources : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.NAME_ONLY) abstract val from: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        out.get().asFile.deleteRecursively()
        from.forEach { it.copyTo(out.get().file(it.name).asFile) }
    }
}
// (the phone app's code: next/ and the parts of ui/ it takes in, ui/README.md)
val phone = listOf("next/src/main", "next/src/watch", "ui/src/commonMain", "ui/src/androidMain").map { rootProject.layout.projectDirectory.dir("$it/kotlin/com/oneuibook/siren/next") }
androidComponents {
    onVariants(selector().withBuildType("release")) { it.applicationId.set("io.github.ihaival.siren") }
    onVariants { v ->
        val t = tasks.register<PhoneSources>("take${v.name.replaceFirstChar { it.uppercase() }}PhoneSources") {
            from.from(listOf("watch/WatchWire.kt", "watch/WatchClock.kt", "watch/WatchLook.kt", "ui/Glyphs.kt", "look/AndroidCanvas.kt", "browse/Icons.kt").map { f -> phone.map { it.file(f).asFile }.first { it.isFile } })
        }
        v.sources.kotlin!!.addGeneratedSourceDirectory(t, PhoneSources::out)
        // (the phone app of the same kind takes this APK inside: next/build.gradle.kts, "the watch app")
        artifacts.add(configurations.create("${v.name}WatchApk") { isCanBeResolved = false }.name, v.artifacts.get(com.android.build.api.artifact.SingleArtifact.APK))
    }
}

// ---------------------------------------------------------------- the licences (licenses/)
// The libraries in this app with their notices, made from the release's own list: in this APK's assets under licenses/, and for the
// phone app, which carries this one and shows them (next/build.gradle.kts, "the watch app").
extra["licenses.app"] = "Siren for Wear OS"
extra["licenses.classpath"] = "releaseRuntimeClasspath"
extra["licenses.rust"] = emptyMap<String, String>()
extra["licenses.target"] = ""
apply(from = "../licenses/notices.gradle.kts")
configurations.create("licenseTexts") { isCanBeResolved = false }
artifacts.add("licenseTexts", layout.buildDirectory.dir("licenses")) { builtBy(tasks.named("licenses")) }

/** Puts the texts one folder down in the assets. */
abstract class LicenseAssets : DefaultTask() {
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val texts: ConfigurableFileCollection
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction fun run() {
        out.get().asFile.deleteRecursively()
        texts.asFileTree.forEach { it.copyTo(out.get().file("licenses/${it.name}").asFile) }
    }
}
androidComponents {
    onVariants { v ->
        val put = tasks.register<LicenseAssets>("put${v.name.replaceFirstChar { it.uppercase() }}Licenses") { texts.from(tasks.named("licenses")) }
        v.sources.assets!!.addGeneratedSourceDirectory(put, LicenseAssets::out)
    }
}
