plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "tc.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "tc.sim"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    // Robolectric unit tests (app/src/test): they draw tiles into a real bitmap on the JVM, no emulator needed
    testOptions { unitTests { isReturnDefaultValues = true } }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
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
}
