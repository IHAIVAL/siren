plugins {
    id("com.android.application")
}

android {
    // Source package stays com.oneuibook.prism (see docs/PLAN.md, M1-1).
    namespace = "com.oneuibook.prism"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.oneuibook.prism"
        minSdk = 31
        targetSdk = 35
        versionCode = 254
        versionName = "9.5.31"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
                it.jvmArgs("--add-opens=java.base/java.io=ALL-UNNAMED")
            }
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
