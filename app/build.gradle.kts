@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

// APP-118: the app's code is a Kotlin Multiplatform module (Android + the browser, Kotlin/Wasm) on Compose Multiplatform. src/commonMain holds the screens
// both share; src/main is Android's own part (its Kotlin and assets) and src/test its Robolectric tests; src/wasmJsMain is the web page.
// BUILD-36: a library; what the phone installs (manifest, icon, version, signing, APK) is in androidApp/, which has no code.
plugins {
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

/** The androidx Compose version Compose Multiplatform 1.13.0 uses on Android; the test libraries must match it. */
val composeUi = "1.13.0"

/** Filament draws the 3D table on Android and on the web (APP-120); the materials are compiled with the same version's matc (tools/build_materials.sh). */
val filament = "1.75.1"

/** APP-108: the room server of matches over the network (relay/README.md), from gradle.properties; empty: Play online is not shown. */
val relayUrl = providers.gradleProperty("relayUrl").map { it.trim().trimEnd('/') }.orElse("")

/** BUILD-36: the relay's address as a constant for Android (a library module has no BuildConfig). */
abstract class RelayUrlTask : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:OutputDirectory abstract val out: DirectoryProperty
    @TaskAction fun write() = out.get().asFile.resolve("RelayUrl.kt").writeText("package tc.app\n\ninternal const val RELAY_URL = \"${url.get()}\"\n")
}
val androidRelayUrl by tasks.registering(RelayUrlTask::class) {
    url.set(relayUrl)
    out.set(layout.buildDirectory.dir("generated/relayUrl"))
}

kotlin {
    android {
        namespace = "tc.app"
        compileSdk { version = release(37) { minorApiLevel = 1 } }   // APP-175: Compose 1.13.0 asks for 37.1; targetSdk stays
        minSdk = 26
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
        androidResources { enable = true }   // without it a library module has no assets, and they are left out of the APK without a word
        // Robolectric unit tests (app/src/test): they draw tiles into a real bitmap on the JVM, no emulator needed
        // BUILD-7: Android resources too, so Compose screens can be composed in Robolectric smoke tests (app/src/test/.../SmokeTest.kt)
        withHostTest { isReturnDefaultValues = true; isIncludeAndroidResources = true }
    }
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
            kotlin.srcDir(androidRelayUrl)
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.core:core-ktx:1.15.0")
                // HD-2D table view (spike): Filament renders the 3D table. 1.76 and later need kotlin-stdlib 2.4, which the project's
                // compiler reads since BUILD-31; raising it also means rebuilding the materials.
                implementation("com.google.android.filament:filament-android:$filament")
                // APP-108: the WebSocket to the relay, and the room code as a QR code, drawn and scanned
                implementation("com.squareup.okhttp3:okhttp:4.12.0")
                implementation("com.journeyapps:zxing-android-embedded:4.3.0")
            }
        }
        val androidHostTest by getting {
            kotlin.srcDir("src/test/kotlin")
            dependencies {
                implementation("junit:junit:4.13.2")
                implementation("org.robolectric:robolectric:4.14.1")
                // BUILD-7: Compose UI tests on the JVM (Robolectric); the manifest library supplies the empty activity the test rule starts
                implementation("androidx.compose.ui:ui-test-junit4-android:${composeUi}")
                implementation("androidx.compose.ui:ui-test-manifest:${composeUi}")
            }
        }
        wasmJsMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-browser:0.5.0")
        }
    }
}

// BUILD-35: Compose brings Skiko, its drawing library, already built with the old Wasm exceptions, which Firefox calls deprecated. The Binaryen that Kotlin
// downloads rewrites them as the new ones (BUILD-33), in place, before webpack packs the page. If Compose renames its task, this line fails: look for the new name.
interface ExecService { @get:Inject val exec: ExecOperations }
tasks.named("unpackSkikoRuntimeForWasmJs") {
    val binaryen = project.the<org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec>()
    val wasmOpt = binaryen.executable
    val service = objects.newInstance<ExecService>()
    dependsOn(with(binaryen) { project.binaryenSetupTaskProvider })
    inputs.property("binaryen", binaryen.version)
    doLast {
        val wasm = outputs.files.singleFile.resolve("skiko.wasm")
        service.exec.exec { commandLine(wasmOpt.get(), "-all", "--translate-to-exnref", wasm.path, "-o", wasm.path) }
    }
}

// BUILD-24: CalculatorTest reads the engine's odds fixtures
tasks.withType<Test>().configureEach { inputs.dir(rootProject.file("engine/src/test/resources")).withPropertyName("engineFixtures").withPathSensitivity(PathSensitivity.RELATIVE) }

// APP-198: KeywordStyleTest compares KeywordIcons.kt with the drawings it is made from
tasks.withType<Test>().configureEach { inputs.dir(rootProject.file("tools/icons/keywords")).withPropertyName("keywordIcons").withPathSensitivity(PathSensitivity.RELATIVE) }

// APP-244: SoundFilesTest compares the sound files with the names the code plays and with where they come from
tasks.withType<Test>().configureEach {
    inputs.files(fileTree("src/main/assets/sounds"), rootProject.file("tools/sounds/sources.json")).withPropertyName("sounds").withPathSensitivity(PathSensitivity.RELATIVE)
}

// APP-118: the assets keep their old folder (Kotlin Multiplatform would look in src/androidMain).
androidComponents { onVariants { it.sources.assets!!.addStaticSourceDirectory("src/main/assets") } }

// The Android compile keeps the task name the docs, check.bat and buildApk use.
tasks.register("compileDebugKotlin") { group = "build"; dependsOn("compileAndroidMain", ":androidApp:compileDebugSources") }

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
    val text = "${rootProject.extra["appVersionName"]} (${rootProject.extra["appVersionCode"]})"
    val out = layout.buildDirectory.file("web-version/version.txt")
    inputs.property("version", text); outputs.file(out)
    doLast { out.get().asFile.writeText(text) }
}
/** APP-109: the relay's address for the page (as Android's RELAY_URL); empty: Play online is not shown. */
val webRelay by tasks.registering {
    val text = relayUrl.get()
    val out = layout.buildDirectory.file("web-relay/relay.txt")
    inputs.property("relay", text); outputs.file(out)
    doLast { out.get().asFile.writeText(text) }
}
// APP-118 part 3: the web page has no system fonts to fall back on for symbols and emoji, so the site brings Android's own: the ones Robolectric draws the
// app's tests with (the build already uses that jar; its version is the one robolectric above asks for).
val webFonts: Configuration by configurations.creating { isTransitive = false }
dependencies { webFonts("org.robolectric:nativeruntime-dist-compat:1.0.16") }
val WEB_FONTS = listOf("NotoSansSymbols-Regular-Subsetted.ttf", "NotoSansSymbols-Regular-Subsetted2.ttf", "NotoColorEmoji.ttf", "DroidSansMono.ttf", "NotoSerif-Regular.ttf", "NotoSerif-Bold.ttf")
/** APP-120: Filament for the browser, from its releases (settings.gradle.kts; npm has no version as new as Android's). */
val webFilament: Configuration by configurations.creating { isTransitive = false }
dependencies { webFilament("filament-web:filament:$filament@tgz") }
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
    from("src/main/assets/sounds") { into("sounds") }   // APP-244
    from(webVersion)
    from(webRelay)
    from(resourceIndex) { into("resources") }
    from({ zipTree(webFonts.singleFile) }) { include(WEB_FONTS.map { "fonts/$it" }); includeEmptyDirs = false }
    // APP-120: the 3D table, fetched by the page when it is first opened
    from("src/wasmJsMain/table3d/gpu.mjs") { into("table3d"); filter { it.replace("@FILAMENT@", filament) } }
    from("src/main/assets/materials") { into("table3d/materials"); include("*.filamat") }
    from("src/wasmJsMain/table3d/LICENSE") { into("table3d/$filament") }
    from({ tarTree(resources.gzip(webFilament.singleFile)) }) { into("table3d/$filament"); include("**/filament.js", "**/filament.wasm"); eachFile { path = "table3d/$filament/$name" }; includeEmptyDirs = false }
    into(layout.buildDirectory.dir("web-site"))
    // BUILD-23: the headers Cloudflare sends (a Worker's static assets read _headers). COOP and COEP let the page share memory with the engine's
    // Worker; the .wasm files named by a hash of their content and Filament are kept for a year, everything else is checked again at each visit (the default);
    // noindex, since the site is unlisted.
    doLast {
        val hashed = destinationDir.listFiles().orEmpty().map { it.name }.filter { it.matches(Regex("[0-9a-f]{16,}\\.wasm")) }.sorted()
        destinationDir.resolve("_headers").writeText(buildString {
            append("/*\n  Cross-Origin-Opener-Policy: same-origin\n  Cross-Origin-Embedder-Policy: require-corp\n  X-Robots-Tag: noindex\n")
            // Filament's own files lie in a folder named after its version; its materials are ours and are checked again
            (hashed + listOf("filament.js", "filament.wasm").map { "table3d/$filament/$it" }).forEach { append("\n/$it\n  ! Cache-Control\n  Cache-Control: public, max-age=31536000, immutable\n") }
        })
    }
}
