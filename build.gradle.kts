// Every plugin is declared here, once, so Kotlin and the Android plugin share one classloader.
plugins {
    kotlin("jvm") version "2.2.20" apply false
    kotlin("plugin.serialization") version "2.2.20" apply false
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
}

// One command for a tested debug APK:  gradlew buildApk
// Runs the quick engine suite and the app compile, assembles the debug APK, then copies it to build/apk/ and prints its version.
// A failed step stops the build before the copy, so an APK already in build/apk/ is then from an earlier run.
val apkCopy = layout.buildDirectory.file("apk/trench-crusade-sim-debug.apk")
tasks.register("buildApk") {
    group = "build"
    description = "Quick tests, app compile and debug APK, copied to build/apk/."
    if (findProject(":app") == null) {
        doFirst { throw GradleException("No Android SDK found: set ANDROID_HOME or put sdk.dir in local.properties.") }
    } else {
        dependsOn(":engine:test", ":app:compileDebugKotlin", ":app:assembleDebug")
        val built = file("app/build/outputs/apk/debug")
        doLast {
            val metadata = groovy.json.JsonSlurper().parse(built.resolve("output-metadata.json")) as Map<*, *>
            val apk = (metadata["elements"] as List<*>).single() as Map<*, *>
            val target = apkCopy.get().asFile
            built.resolve(apk["outputFile"] as String).copyTo(target, overwrite = true)
            println("APK:     ${target.absolutePath}")
            println("Version: ${apk["versionName"]} (versionCode ${apk["versionCode"]}), debug build")
        }
    }
}
// The app build waits for the tests, so a failing test stops it before any packaging.
project(":engine").let { engine ->
    findProject(":app")?.tasks?.matching { it.name == "preBuild" }?.configureEach { mustRunAfter("${engine.path}:test") }
}
