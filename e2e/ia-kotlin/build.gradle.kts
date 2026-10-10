// Medición de la IA de Kalena en un ordenador (GitHub): el mismo código Kotlin que el móvil
// (lyricsai y data/lyrics, tomados tal cual de la app) con ONNX Runtime para Java en vez del de
// Android. Solo para medir tiempos y precisión; no forma parte de la app.
plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.serialization") version "2.0.21"
    application
}


sourceSets {
    main {
        kotlin {
            srcDir("src/main/kotlin")
            srcDir("../../app/src/main/java")
            include(
                "com/rubengb/kalena/medir/**",
                "com/rubengb/kalena/core/Time.kt",
                "com/rubengb/kalena/data/jellyfin/dto/Dtos.kt",
                "com/rubengb/kalena/data/edit/LrcWriter.kt",
                "com/rubengb/kalena/domain/model/Lyrics.kt",
                "com/rubengb/kalena/domain/model/Models.kt",
                "com/rubengb/kalena/data/repository/LrcParser.kt",
                "com/rubengb/kalena/data/lyrics/**",
                "com/rubengb/kalena/lyricsai/Pipeline.kt",
                "com/rubengb/kalena/lyricsai/Timing.kt",
                "com/rubengb/kalena/lyricsai/Ctc.kt",
                "com/rubengb/kalena/lyricsai/Dsp.kt",
                "com/rubengb/kalena/lyricsai/AiText.kt",
                "com/rubengb/kalena/lyricsai/Numbers.kt",
                "com/rubengb/kalena/lyricsai/AiRefine.kt",
                "com/rubengb/kalena/lyricsai/AiLyricLines.kt",
                "com/rubengb/kalena/lyricsai/AiModelStore.kt",
                "com/rubengb/kalena/lyricsai/SeparationCache.kt",
            )
        }
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.microsoft.onnxruntime:onnxruntime:1.19.2")
}

kotlin { jvmToolchain(17) }

application {
    mainClass.set("com.rubengb.kalena.medir.MedirKt")
    applicationDefaultJvmArgs = listOf("-Xmx5g")
}
