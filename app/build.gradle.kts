import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Release signing: read from keystore.properties (local) or environment variables (CI).
// Nothing secret is ever committed to the repository.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(propKey: String, envKey: String): String? =
    (keystoreProps.getProperty(propKey) ?: System.getenv(envKey))?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "SONORA_KEYSTORE_PATH")
val hasReleaseSigning = releaseStoreFile != null && file(releaseStoreFile).exists()

android {
    namespace = "com.rubengb.kalena"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rubengb.sonora"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("SONORA_VERSION_CODE") ?: "1").toInt()
        versionName = "3.8.17"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        // Public repository holding only the published APKs, read by the in-app updater (no
        // token involved). The code itself lives in a private repository.
        buildConfigField("String", "UPDATE_REPO", "\"RubenGB99/kalena-releases\"")
    }

    signingConfigs {
        // The release key lives only in GitHub's secrets (or a local keystore.properties): no
        // signing key is kept in the repository. Debug builds use Android's default debug key.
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
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the private key when available (CI then adds the key-rotation proof
            // with apksigner, see .github/workflows/android.yml); otherwise left unsigned.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
        // Emulator tests only (-Pe2eMinified): the debug app shrunk with R8 exactly like release,
        // to test what users actually install. Never published.
        create("minified") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".minified"
            versionNameSuffix = "-minified"
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro", "proguard-e2e.pro")
            matchingFallbacks += listOf("debug")
        }
    }
    if (project.hasProperty("e2eMinified")) testBuildType = "minified"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Pictures of the player's parts drawn on the computer (ImmersiveRenderTest), to measure
        // them against Apple's screenshots with numbers, never by eye.
        unitTests.isIncludeAndroidResources = true
        // Style Material's pictures (ui.material.*Shots): only with -Pshots, into build/material-shots.
        unitTests.all { test ->
            // 3.6.11: a known heap for the suite (Gradle's default, 512 MB, left Robolectric
            // collecting garbage most of the time); the machine has room for it beside Gradle.
            test.maxHeapSize = "2g"
            // Robolectric's Android jars from Google's copy of Maven Central (9-dic: Maven Central
            // answered «429 Too Many Requests» to GitHub and 91 test classes failed to start).
            test.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            // The light check (Jorge, 7-dic, Actions budget): without the pictures and frame audits,
            // which are most of the suite's time; the full one runs them once per version.
            if (project.hasProperty("light")) {
                test.filter {
                    excludeTestsMatching("*Shots")
                    excludeTestsMatching("*FrameAudit")
                    isFailOnNoMatchingTests = false
                }
            }
            if (project.hasProperty("shots")) {
                test.systemProperty("shots", "1")
                if (project.hasProperty("photo")) test.systemProperty("photo", project.property("photo") as String)
                // PROPUESTA (21-dic): -Pfonteverywhere, Kalena's typeface also for the text.
                if (project.hasProperty("fonteverywhere")) test.systemProperty("fonteverywhere", "1")
                test.systemProperty("shots.dir", project.layout.buildDirectory.dir("material-shots").get().asFile.absolutePath)
            }
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

// Kotlin is built into the Android plugin since AGP 9.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.media3.common.util.UnstableApi",
            "androidx.compose.ui.text.ExperimentalTextApi",
        )
    }
}

// The history of versions travels inside the app, so Perfil → Actualizaciones shows it offline
// (the copy published next to the APK is only used to show what a new version brings).
val bundleChangelog = tasks.register<Copy>("bundleChangelog") {
    from(rootProject.file("docs/changelog.json"))
    rename { "kalena-changelog.json" }
    into(layout.buildDirectory.dir("generated/changelog"))
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/changelog").get().asFile)
tasks.named("preBuild") { dependsOn(bundleChangelog) }

// The logos of «Emisoras de Kalena» travel inside the app too (assets/radio), so they show even
// when the phone cannot reach GitHub's downloads (Jorge, 3-nov); the release keeps them for
// stations added to the list later.
val bundleRadioLogos = tasks.register<Sync>("bundleRadioLogos") {
    from(rootProject.file("docs/radio")) { include("*.png", "*.jpg", "*.webp") }
    into(layout.buildDirectory.dir("generated/radioLogos/radio"))
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/radioLogos").get().asFile)
tasks.named("preBuild") { dependsOn(bundleRadioLogos) }

// Licences of the open-source libraries inside the app (Ajustes → Acerca de → Licencias), worked
// out at build time from the app's dependencies and their Maven POMs (following parent POMs when
// the licence is declared there): never written by hand.
val generateLicenses = tasks.register("generateLicenses") {
    val outDir = layout.buildDirectory.dir("generated/licenses")
    inputs.file(rootProject.file("gradle/libs.versions.toml"))
    inputs.file(project.file("build.gradle.kts"))
    outputs.dir(outDir)
    doLast {
        fun pom(group: String, module: String, version: String): org.w3c.dom.Element? {
            val file = dependencies.createArtifactResolutionQuery()
                .forModule(group, module, version)
                .withArtifacts(org.gradle.maven.MavenModule::class.java, org.gradle.maven.MavenPomArtifact::class.java)
                .execute()
                .resolvedComponents
                .flatMap { it.getArtifacts(org.gradle.maven.MavenPomArtifact::class.java) }
                .filterIsInstance<org.gradle.api.artifacts.result.ResolvedArtifactResult>()
                .firstOrNull()?.file ?: return null
            return runCatching {
                javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            }.getOrNull()
        }
        fun org.w3c.dom.Element.child(name: String): org.w3c.dom.Element? =
            (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>().firstOrNull { it.tagName == name }
        fun org.w3c.dom.Element.children(name: String): List<org.w3c.dom.Element> =
            (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<org.w3c.dom.Element>().filter { it.tagName == name }
        fun org.w3c.dom.Element.text(name: String): String? = child(name)?.textContent?.trim()?.takeIf { it.isNotEmpty() }

        val modules = configurations.getByName("releaseRuntimeClasspath").incoming.resolutionResult.allComponents
            .mapNotNull { it.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier }
            .distinctBy { "${it.group}:${it.module}" }
        val libraries = modules.map { id ->
            var element = pom(id.group, id.module, id.version)
            val name = element?.text("name")?.takeUnless { it.startsWith("\${") } ?: id.module
            var licenses = emptyList<Map<String, String?>>()
            var depth = 0
            while (element != null && depth < 4) {
                licenses = element.child("licenses")?.children("license").orEmpty()
                    .mapNotNull { l -> l.text("name")?.let { mapOf("name" to it, "url" to l.text("url")) } }
                if (licenses.isNotEmpty()) break
                val parent = element.child("parent") ?: break
                element = pom(parent.text("groupId") ?: break, parent.text("artifactId") ?: break, parent.text("version") ?: break)
                depth++
            }
            mapOf("name" to name, "id" to "${id.group}:${id.module}", "version" to id.version, "licenses" to licenses)
        }.plus(
            // Built by .github/workflows/ffmpeg-libs.yml into app/src/main/jniLibs (3.6.65), not a Maven library.
            mapOf(
                "name" to "FFmpeg (ALAC, Dolby, DTS)", "id" to "org.ffmpeg:ffmpeg", "version" to "6.0 (573f2b81)",
                "licenses" to listOf(mapOf("name" to "GNU Lesser General Public License v2.1 or later", "url" to "https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html")),
            ),
        ).sortedBy { (it["name"] as String).lowercase() }
        val out = outDir.get().file("kalena-licenses.json").asFile
        out.parentFile.mkdirs()
        out.writeText(groovy.json.JsonOutput.toJson(libraries))
    }
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/licenses").get().asFile)

// What the phone and the watch say to each other: one file shared by both apps (2.18.0).
android.sourceSets.getByName("main").kotlin.srcDir(rootProject.file("wearlink/src"))
tasks.named("preBuild") { dependsOn(generateLicenses) }

// Output files carry the app name and version (Kalena-2.0.5-release.apk…).
base {
    archivesName.set("Kalena-${android.defaultConfig.versionName}")
}

dependencies {
    // Kalena on the watch (2.18.0): the phone answers the watch over Wear OS's own channel.
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.compose.material3.windowsize)
    implementation(libs.androidx.compose.material.icons)
    // Material colour schemes from the playing cover (style Material, 3.0.0): Google's Material Color Utilities in Kotlin
    implementation(libs.material.color.utilities)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    // Apple Music's moving covers made into animated WebP for Jellyfin (3.6.0, MotionFrames).
    implementation(libs.androidx.media3.inspector.frame)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.datasource)
    implementation(libs.androidx.media3.database)
    // ALAC (and Dolby/DTS where the device has no decoder) with FFmpeg, Media3's own decoder
    // module, built once by .github/workflows/ffmpeg-libs.yml (Jorge, 10-dic: Rubén's ALAC did not play).
    implementation(libs.androidx.media3.decoder)
    compileOnly(libs.checker.qual)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.palette)

    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    // Home-screen widget (Jorge's note of 16-oct, point 14).
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation(libs.haze)
    implementation(libs.haze.blur)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)

    // Test builds only: composables named in system traces (e2e/startup-probe.sh).
    debugImplementation("androidx.compose.runtime:runtime-tracing:1.7.6")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    "minifiedImplementation"(libs.androidx.compose.ui.test.manifest)
}
