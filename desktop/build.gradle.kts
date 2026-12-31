import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

/** Kalena for Windows: its own version, apart from the phone's (MSI needs major ≥ 1). */
val kalenaWindowsVersion = "1.12.0"

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    // Real frosted glass (the content under the bar blurred), as on the phone (review of Windows 1.5.0).
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.okhttp)
    // Material on Windows (Jorge, 12-nov): the colours of the cover, as the phone's Material.
    implementation(libs.material.color.utilities)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.swing)
    // Windows' own safe for the session (DPAPI): the token is never written in plain text.
    implementation(libs.jna.platform)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}

// The version, readable by the app (Ajustes → Acerca de) and the CI.
val writeVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/version")
    outputs.dir(out)
    doLast {
        val f = out.get().file("com/rubengb/kalena/desktop/BuildInfo.kt").asFile
        f.parentFile.mkdirs()
        f.writeText("package com.rubengb.kalena.desktop\n\nobject BuildInfo {\n    const val VERSION = \"$kalenaWindowsVersion\"\n}\n")
    }
}
kotlin.sourceSets.main { kotlin.srcDir(writeVersion) }

// What the phone and Windows do exactly alike is one file for both, the phone's: the lyrics (their times by
// words and syllables), Buscar that forgives mistakes and what goes on after the queue. Plain Kotlin.
val phonesOwn by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/java")) {
        include("com/rubengb/kalena/core/Time.kt", "com/rubengb/kalena/data/jellyfin/dto/Dtos.kt", "com/rubengb/kalena/domain/model/Lyrics.kt",
            "com/rubengb/kalena/data/search/SearchIndex.kt", "com/rubengb/kalena/data/repository/KeepGoing.kt", "com/rubengb/kalena/data/repository/LrcParser.kt",
            "com/rubengb/kalena/domain/model/AudioQuality.kt", "com/rubengb/kalena/data/artwork/AppleLooks.kt",
            "com/rubengb/kalena/data/recognition/RecognitionModels.kt", "com/rubengb/kalena/data/recognition/SpotifyLinks.kt")
    }
    filteringCharset = "UTF-8"
    // (The same function, reached through the file that comes here.)
    filter { it.replace("OnlineLyrics.splitsWords", "Lyrics.splitsWords") }
    into(layout.buildDirectory.dir("generated/phone"))
}
kotlin.sourceSets.main { kotlin.srcDir(phonesOwn) }

// «Emisoras de Kalena»: the phone's own copy of the list goes inside the Windows app too (one file
// for both; the current one is read from the «radio» release).
tasks.processResources {
    from(rootProject.file("app/src/main/assets")) { include("kalena-radio.json") }
    // The logos of the quality tag, the phone's own.
    from(rootProject.file("app/src/main/res/drawable")) { include("ic_dolby_atmos.xml", "ic_360_reality_audio.xml"); into("kalena") }
    from(rootProject.file("app/src/main/res/drawable-nodpi")) { include("ic_hires_audio.png"); into("kalena") }
}

// A test that fails says why in the log (GitHub's Windows is the only one there is).
tasks.withType<Test>().configureEach { testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }

compose.desktop {
    application {
        mainClass = "com.rubengb.kalena.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Kalena"
            packageVersion = kalenaWindowsVersion
            description = "Kalena, tu música de Jellyfin"
            vendor = "Kalena"
            // mpv (the sound) goes inside the installer, next to the app (CI puts it in resources/windows).
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.unsupported", "jdk.crypto.ec", "jdk.net")
            windows {
                menuGroup = "Kalena"
                shortcut = true
                menu = true
                perUserInstall = true
                dirChooser = false
                // Fixed for ever: a new MSI replaces the installed one instead of installing beside it.
                upgradeUuid = "6c1b6a0e-5d0e-4e7a-9b6f-2f1a3c9d7e41"
                iconFile.set(project.file("icons/kalena.ico"))
            }
        }
    }
}
