@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

// APP-118: the app is a Kotlin Multiplatform module (Android + the browser, Kotlin/Wasm) on Compose Multiplatform. src/commonMain holds the screens
// both share; src/main stays the Android app (its Kotlin, manifest, assets and resources) and src/test its Robolectric tests; src/wasmJsMain is the web page.
plugins {
    kotlin("multiplatform")
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

/** The androidx Compose version Compose Multiplatform 1.10.3 uses on Android; the test libraries must match it. */
val composeUi = "1.10.5"

/** The number of commits up to HEAD (BUILD-3a); null when git or the history is missing. CI checks out the whole history for it. */
val gitCommitCount: Int? = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD"); isIgnoreExitValue = true }.standardOutput.asText.get().trim().toInt()
}.getOrNull()

android {
    namespace = "tc.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "tc.sim"
        minSdk = 26
        targetSdk = 36
        // BUILD-3a: versionCode is the git commit count, so every build installs over the last one; versionName 0.<minor>.<count>
        // (minor in gradle.properties). Without git (a copy with no history) it falls back to 2 / 0.<minor>.
        versionCode = gitCommitCount ?: 2
        // APP-108: the room server of matches over the network (relay/README.md), from gradle.properties; empty: Play online is not shown
        buildConfigField("String", "RELAY_URL", "\"${providers.gradleProperty("relayUrl").getOrElse("").trim().trimEnd('/')}\"")
        versionName = "0.${providers.gradleProperty("appVersionMinor").getOrElse("2")}" + (gitCommitCount?.let { ".$it" } ?: "")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // APP-108: buildConfig for the relay's address
    buildFeatures { compose = true; buildConfig = true }
    // Robolectric unit tests (app/src/test): they draw tiles into a real bitmap on the JVM, no emulator needed
    // BUILD-7: Android resources too, so Compose screens can be composed in Robolectric smoke tests (app/src/test/.../SmokeTest.kt)
    testOptions { unitTests { isReturnDefaultValues = true; isIncludeAndroidResources = true } }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    // One stable signing key for every APK CI builds, so a new APK installs over the last one instead of needing an uninstall.
    // Without it each fresh CI runner makes its own throwaway debug key and Android refuses the update. The keystore never lives in the
    // repo: CI decodes it from a GitHub secret and passes these environment variables; a build without them (a local one, a pull
    // request from a fork) keeps the default debug key.
    val tcKeystore = System.getenv("TC_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }
    if (tcKeystore != null) {
        signingConfigs {
            create("stable") {
                storeFile = file(tcKeystore)
                storePassword = System.getenv("TC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TC_KEY_ALIAS")
                keyPassword = System.getenv("TC_KEY_PASSWORD")
            }
        }
        buildTypes { getByName("debug") { signingConfig = signingConfigs.getByName("stable") } }
    }
}

kotlin {
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    wasmJs {
        // BUILD-33: the new Wasm exceptions, as in engine/build.gradle.kts
        compilerOptions { freeCompilerArgs.add("-Xwasm-use-new-exception-proposal") }
        browser { commonWebpackConfig { outputFileName = "trench-crusade-sim-web.js" } }
        binaries.executable()
    }
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    sourceSets {
        commonMain.dependencies {
            implementation(project(":engine"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.animation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
        }
        androidMain {
            kotlin.srcDir("src/main/kotlin")
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.core:core-ktx:1.15.0")
                // HD-2D table view (spike): Filament renders the 3D table. 1.76 and later need kotlin-stdlib 2.4, which the project's
                // compiler reads since BUILD-31; raising it also means rebuilding the materials. Materials in src/main/materials are compiled with the same version's matc (tools/build_materials.sh).
                implementation("com.google.android.filament:filament-android:1.75.1")
                // APP-108: the WebSocket to the relay, and the room code as a QR code, drawn and scanned
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("com.journeyapps:zxing-android-embedded:4.3.0")
            }
        }
        val androidUnitTest by getting {
            kotlin.srcDir("src/test/kotlin")
            dependencies {
                implementation("junit:junit:4.13.2")
                implementation("org.robolectric:robolectric:4.14.1")
                // BUILD-7: Compose UI tests on the JVM (Robolectric); the manifest library supplies the empty activity the test rule starts
                implementation("androidx.compose.ui:ui-test-junit4-android:${composeUi}")
            }
        }
        wasmJsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
    }
}

dependencies { debugImplementation("androidx.compose.ui:ui-test-manifest:${composeUi}") }

// BUILD-24: CalculatorTest reads the engine's odds fixtures
tasks.withType<Test>().configureEach { inputs.dir(rootProject.file("engine/src/test/resources")).withPropertyName("engineFixtures").withPathSensitivity(PathSensitivity.RELATIVE) }

// APP-198: KeywordStyleTest compares KeywordIcons.kt with the drawings it is made from
tasks.withType<Test>().configureEach { inputs.dir(rootProject.file("tools/icons/keywords")).withPropertyName("keywordIcons").withPathSensitivity(PathSensitivity.RELATIVE) }

// APP-118: the Android app keeps its old folders (Kotlin Multiplatform would look in src/androidMain); set after the kotlin block, which sets its own.
android.sourceSets["main"].apply {
    manifest.srcFile("src/main/AndroidManifest.xml")
    res.srcDirs("src/main/res")
    assets.srcDirs("src/main/assets")
}

// The Android compile keeps the task name the docs, CI and buildApk use.
tasks.register("compileDebugKotlin") { group = "build"; dependsOn("compileDebugKotlinAndroid") }

// APP-118: the web site, put together in app/build/web-site: the page (wasmJsBrowserDistribution), the engine's Worker (APP-117) and data files, and the
// sprites packed for the web. `gradlew :app:webSite` (needs Python with Pillow), then `node tools/serve_web.mjs app/build/web-site` serves it with the
// headers it needs.
/** BUILD-23: the idle rows of the sprite sheets, one WebP per faction, with their index. */
val webSprites by tasks.registering(Exec::class) {
    val script = rootProject.file("tools/pack_web_sprites.py")
    val sprites = file("src/main/assets/sprites")
    val out = layout.buildDirectory.dir("web-sprites")
    inputs.file(script); inputs.dir(sprites); outputs.dir(out)
    val python = if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
    commandLine(python, script.path, sprites.path, out.get().asFile.path)
}
/** The version Options and the menu show on the site, as Android's: "0.2.136 (136)". */
val webVersion by tasks.registering {
    val text = "${android.defaultConfig.versionName} (${android.defaultConfig.versionCode})"
    val out = layout.buildDirectory.file("web-version/version.txt")
    inputs.property("version", text); outputs.file(out)
    doLast { out.get().asFile.writeText(text) }
}
/** APP-109: the relay's address for the page (as Android's RELAY_URL); empty: Play online is not shown. */
val webRelay by tasks.registering {
    val text = providers.gradleProperty("relayUrl").getOrElse("").trim().trimEnd('/')
    val out = layout.buildDirectory.file("web-relay/relay.txt")
    inputs.property("relay", text); outputs.file(out)
    doLast { out.get().asFile.writeText(text) }
}
// APP-118 part 3: the web page has no system fonts to fall back on for symbols and emoji, so the site brings Android's own: the ones Robolectric draws the
// app's tests with (the build already uses that jar; its version is the one robolectric above asks for).
val webFonts: Configuration by configurations.creating { isTransitive = false }
dependencies { webFonts("org.robolectric:nativeruntime-dist-compat:1.0.16") }
val WEB_FONTS = listOf("NotoSansSymbols-Regular-Subsetted.ttf", "NotoSansSymbols-Regular-Subsetted2.ttf", "NotoColorEmoji.ttf", "DroidSansMono.ttf", "NotoSerif-Regular.ttf", "NotoSerif-Bold.ttf")
/** The engine's data files, listed so that the page can fetch them all before it starts. */
val resourceIndex by tasks.registering {
    val root = project(":engine").file("src/main/resources")
    val out = layout.buildDirectory.file("web-resources/index.json")
    inputs.dir(root); outputs.file(out)
    doLast { out.get().asFile.writeText(root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().joinToString(",\n", "[\n", "\n]\n") { " \"$it\"" }) }
}
val webSite by tasks.registering(Sync::class) {
    group = "build"
    description = "The web app in app/build/web-site."
    val engine = project(":engine")
    from(tasks.named("wasmJsBrowserDistribution"))
    from(engine.layout.buildDirectory.dir("compileSync/wasmJs/webhost/webhostProductionExecutable/optimized")) { into("webhost"); exclude("*.map") }
    dependsOn(":engine:compileWebhostProductionExecutableKotlinWasmJsOptimize")
    from(engine.file("src/main/resources")) { into("resources") }
    from(webSprites) { into("sprites") }
    from("src/main/assets/terrain") { into("terrain") }
    from(webVersion)
    from(webRelay)
    from(resourceIndex) { into("resources") }
    from({ zipTree(webFonts.singleFile) }) { include(WEB_FONTS.map { "fonts/$it" }); includeEmptyDirs = false }
    into(layout.buildDirectory.dir("web-site"))
    // BUILD-23: the headers Cloudflare sends (a Worker's static assets read _headers). COOP and COEP let the page share memory with the engine's
    // Worker; the .wasm files named by a hash of their content are kept for a year, everything else is checked again at each visit (the default);
    // noindex, since the site is unlisted.
    doLast {
        val hashed = destinationDir.listFiles().orEmpty().map { it.name }.filter { it.matches(Regex("[0-9a-f]{16,}\\.wasm")) }.sorted()
        destinationDir.resolve("_headers").writeText(buildString {
            append("/*\n  Cross-Origin-Opener-Policy: same-origin\n  Cross-Origin-Embedder-Policy: require-corp\n  X-Robots-Tag: noindex\n")
            hashed.forEach { append("\n/$it\n  ! Cache-Control\n  Cache-Control: public, max-age=31536000, immutable\n") }
        })
    }
}
