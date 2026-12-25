import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Kalena for Galaxy Watch (phase 1, 2.18.0): its own install, same identity and same signature
// as the phone's Kalena, which is what lets them talk. Signed like the phone app: the key lives
// only in GitHub's secrets (or a local keystore.properties).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(propKey: String, envKey: String): String? =
    (keystoreProps.getProperty(propKey) ?: System.getenv(envKey))?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "SONORA_KEYSTORE_PATH")
val hasReleaseSigning = releaseStoreFile != null && file(releaseStoreFile).exists()

android {
    namespace = "com.rubengb.kalena.watch"
    testOptions { unitTests.isIncludeAndroidResources = true }
    // 37.1: what Compose 1.13 asks for (25-dic).
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.rubengb.sonora"
        // Wear OS 3 (Galaxy Watch 4) and later.
        minSdk = 30
        targetSdk = 34
        versionCode = (System.getenv("SONORA_VERSION_CODE") ?: "1").toInt()
        versionName = "1.16.3"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = signingValue("storePassword", "SONORA_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "SONORA_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "SONORA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Pairs with the phone's debug build (same suffix).
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            // Shrunk like the phone's: only the icons and code it uses (a watch has little room).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// What the phone and the watch say to each other: the same file as the phone app.
android.sourceSets.getByName("main").kotlin.srcDir(rootProject.file("wearlink/src"))

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.wear.compose.material)
    implementation(libs.wear.compose.foundation)
    implementation(libs.wear.compose.navigation)
    implementation(libs.androidx.wear)
    implementation(libs.androidx.wear.input)
    implementation(libs.androidx.wear.ongoing)
    // BridgingManager: «Sesión de música» turns off the copy of the phone's notices on the watch
    // (Jorge, 4-nov). Written here, not in the catalogue, so the Windows build does not run for it.
    implementation("androidx.wear:wear-phone-interactions:1.0.1")
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)
    // Watch 1.7.0: the music on the watch's own speaker.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.session)
    // Watch 1.8.0: downloads in the background (Wi-Fi and charging).
    implementation(libs.androidx.work.runtime)
    testImplementation(libs.junit)
    // Pictures of the watch's screens, drawn on the computer (compared with Rubén's videos by
    // tools/medir_animacion.py, never by eye).
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
