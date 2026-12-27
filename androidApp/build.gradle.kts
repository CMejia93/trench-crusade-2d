// BUILD-36: what the phone installs: the manifest, the icon, the version, the signing and the APK. All the code is in :app.
plugins { id("com.android.application") }

android {
    namespace = "tc.sim.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }   // APP-175: Compose 1.13.0 asks for 37.1; targetSdk stays
    enableKotlin = false   // BUILD-37: no Kotlin here, so the Android plugin's own Kotlin support stays off

    defaultConfig {
        applicationId = "tc.sim"
        minSdk = 26
        targetSdk = 36
        // BUILD-3a: the commit count, worked out in the root build.gradle.kts
        versionCode = rootProject.extra["appVersionCode"] as Int
        versionName = rootProject.extra["appVersionName"] as String
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }

    // One stable signing key for every APK CI builds, so a new APK installs over the last one instead of needing an uninstall.
    // Without it each fresh CI runner makes its own throwaway debug key and Android refuses the update. The keystore never lives in the
    // repo: CI decodes it from a GitHub secret and passes these environment variables; a build without them (a local one, a pull
    // request from a fork) keeps the default debug key, and its release APK is unsigned.
    // BUILD-41: releases are release builds (Google Play refuses debuggable ones); shrinking stays off until BUILD-3b.
    buildTypes { getByName("release") { isMinifyEnabled = false } }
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
        buildTypes { listOf("debug", "release").forEach { getByName(it) { signingConfig = signingConfigs.getByName("stable") } } }
    }
}

dependencies { implementation(project(":app")) }
