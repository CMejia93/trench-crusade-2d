rootProject.name = "trench-crusade-sim"

pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // APP-120: Filament for the browser is only on its releases page
        exclusiveContent {
            forRepository {
                ivy("https://github.com/google/filament/releases/download") {
                    patternLayout { artifact("v[revision]/filament-v[revision]-web.[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("filament-web") }
        }
    }
}

include(":engine")

// The app (:app, its code; :androidApp, the APK) is only part of the build when an Android SDK is found, so `:engine` still builds anywhere.
val sdkFound = file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") } ||
    System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null
if (sdkFound) include(":app", ":androidApp")
