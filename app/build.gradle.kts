// Build file for the app module: how to compile, package and sign the APK.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)        // Compose compiler (turns @Composable into UI code)
    alias(libs.plugins.kotlin.serialization)  // @Serializable navigation keys
}

android {
    namespace = "app.duenorth.launcher"
    // Compile against Android 17 QPR2 (API 37.2). Compose 1.13 needs at least 37.1.
    // compileSdk only decides which APIs the code may *use*; it doesn't change
    // which devices can install the app (that's minSdk).
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.duenorth.launcher"
        // "Latest Android minus two": Android 17 (37), 16 (36), 15 (35).
        minSdk = 35
        targetSdk = 37
        versionCode = 15
        versionName = "0.6.5"
    }

    signingConfigs {
        // One shared debug key, checked in. Without it every CI run makes a new
        // random key, and Android refuses to install an update signed by a
        // different key ("app not installed"). Debug keys are public by design
        // (the password is literally "android"); release builds use a real key.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }

        // The real release key never lives in the repo. When CI (or your machine)
        // provides these four environment variables, release builds are signed
        // with that key. Until then they fall back to the debug key above, so the
        // APK still installs, and installs as an update over the debug build.
        val releaseKeystore = System.getenv("DUE_NORTH_KEYSTORE_PATH")
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("DUE_NORTH_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DUE_NORTH_KEY_ALIAS")
                keyPassword = System.getenv("DUE_NORTH_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // R8 shrinks, optimises and obfuscates. Launchers must start fast,
            // so release builds are always minified.
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true // exposes BuildConfig.VERSION_NAME for the about screen
    }

    testOptions {
        // Android framework calls in plain JVM unit tests return defaults instead of throwing.
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // Fail CI on real problems, but don't block on "a newer version exists".
        warningsAsErrors = false
        abortOnError = true
        disable += "GradleDependency"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    // Compose (versions from the BOM)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // State + ViewModels
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)

    // Navigation 3
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json) // music: folder scan cache + saved queue

    // Frosted glass (real backdrop blur, with a translucent fallback)
    implementation(libs.haze)
    implementation(libs.haze.blur)

    // Music player (Media3)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.browser)

    // Storage + async
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
