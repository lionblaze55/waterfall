plugins {
    id("com.android.application")
}

android {
    namespace = "app.waterfall.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.waterfall.launcher"
        minSdk = 26
        targetSdk = 33
        // Changed by tools/bump_version.py when a release is started.
        versionCode = 20
        versionName = "1.9.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("signing/waterfall.jks")
            storePassword = System.getenv("WATERFALL_KS_PASS") ?: "waterfall"
            keyAlias = "waterfall"
            keyPassword = storePassword
        }
    }

    buildTypes {
        debug {
            // Its own id, so a build from Android Studio installs beside the real Waterfall.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Without the key (on GitHub, or a fresh clone) the release APK is left unsigned.
            if (rootProject.file("signing/waterfall.jks").exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // The built-in icons are read straight from the APK (memory-mapped), so icons.bin must
        // not be compressed. See ArcticonsPack.
        noCompress += "bin"
    }

    lint {
        // Android's own checks (gradlew lint). A warning is worth reading; an error fails the build.
        // lint.xml lists the checks Waterfall turns off, and why.
        lintConfig = file("lint.xml")
        textReport = true // app/build/reports/lint-results-debug.txt, which GitHub prints in its log
    }

    // Leaves out the encrypted list of libraries Google Play uses; there are none to list.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// The app has no libraries, on purpose: everything it uses is part of Android. These are only
// for the tests and never end up in the APK.
dependencies {
    // src/test: logic, run on this computer.
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.vaadin.external.google:android-json:0.0.20131108.vaadin1") // Android's org.json

    // src/androidTest: the screens, run on an emulator or a phone.
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
