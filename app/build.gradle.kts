plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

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
        versionName = "0.${providers.gradleProperty("appVersionMinor").getOrElse("2")}" + (gitCommitCount?.let { ".$it" } ?: "")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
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
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":engine"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    // HD-2D table view (spike): Filament renders the 3D table. 1.75.1 is the newest release that does not pull in kotlin-stdlib 2.4, which this
    // project's Kotlin 2.2 compiler cannot read. Materials in src/main/materials are compiled with the same version's matc (tools/build_materials.sh).
    implementation("com.google.android.filament:filament-android:1.75.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    // BUILD-7: Compose UI tests on the JVM (Robolectric); the manifest library supplies the empty activity the test rule starts
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
