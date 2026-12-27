// BUILD-41: a newer R8 (it writes the app's dex code) than the one Android plugin 9.3.1 brings, whose release builds crash as a match opens
// (VerifyError in GameScreenKt; https://issuetracker.google.com/issues/573664753, fixed in 9.3.35). Remove it once the plugin's own R8 is newer.
buildscript {
    repositories { google(); mavenCentral() }
    dependencies { classpath("com.android.tools:r8:9.3.38") }
}

// Every plugin is declared here, once, so Kotlin and the Android plugin share one classloader.
plugins {
    kotlin("multiplatform") version "2.4.21" apply false
    kotlin("plugin.serialization") version "2.4.21" apply false
    id("com.android.application") version "9.3.1" apply false
    id("com.android.kotlin.multiplatform.library") version "9.3.1" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    // APP-118: Compose Multiplatform for the app (Android + web); 1.13.0 needs Kotlin 2.4.20 and the Android plugin 9.1 (APP-175)
    id("org.jetbrains.compose") version "1.13.0" apply false
}

// BUILD-3a: versionCode is the git commit count, so every build installs over the last one; versionName 0.<minor>.<count> (minor in gradle.properties).
// Without git (a copy with no history) it falls back to 2 / 0.<minor>. CI checks out the whole history for it. Read by androidApp/ (the APK) and app/ (the web page).
val gitCommitCount: Int? = runCatching {
    providers.exec { commandLine("git", "rev-list", "--count", "HEAD"); isIgnoreExitValue = true }.standardOutput.asText.get().trim().toInt()
}.getOrNull()
extra["appVersionCode"] = gitCommitCount ?: 2
extra["appVersionName"] = "0.${providers.gradleProperty("appVersionMinor").getOrElse("2")}" + (gitCommitCount?.let { ".$it" } ?: "")

// One command for a tested debug APK:  gradlew buildApk
// Runs the quick engine suite and the app compile, assembles the debug APK, then copies it to build/apk/ and prints its version
// (on Windows through tools/publish-apk.ps1, into the folder mirrored to Google Drive; BUILD-9).
// A failed step stops the build before the copy, so an APK already in build/apk/ is then from an earlier run.
val apkCopy = layout.buildDirectory.file("apk/trench-crusade-sim-debug.apk")
// BUILD-2: a clear message instead of an obscure failure when Gradle runs on Java 25 or later (this Gradle and Kotlin need JDK 17-24).
gradle.taskGraph.whenReady {
    if (allTasks.any { it.name == "buildApk" } && JavaVersion.current() >= JavaVersion.VERSION_25)
        throw GradleException("buildApk: use JDK 17-24 (set JAVA_HOME, for example C:\\Program Files\\Java\\jdk-21); Java " + JavaVersion.current() + " breaks this Gradle")
}
tasks.register("buildApk") {
    group = "build"
    description = "Quick tests, app compile and debug APK, copied to build/apk/."
    if (findProject(":androidApp") == null) {
        doFirst { throw GradleException("No Android SDK found: set ANDROID_HOME or put sdk.dir in local.properties.") }
    } else {
        dependsOn(":engine:test", ":app:compileDebugKotlin", ":androidApp:assembleDebug")
        val built = file("androidApp/build/outputs/apk/debug")
        val root = rootDir
        doLast {
            val metadata = groovy.json.JsonSlurper().parse(built.resolve("output-metadata.json")) as Map<*, *>
            val apk = (metadata["elements"] as List<*>).single() as Map<*, *>
            val target = apkCopy.get().asFile
            val source = built.resolve(apk["outputFile"] as String)
            if (System.getProperty("os.name").startsWith("Windows")) {
                // BUILD-9: on the PC, tools/publish-apk.ps1 puts it in build/apk/ (mirrored to Google Drive by Drive
                // for desktop); only the newest build is kept.
                fun run(vararg cmd: String): String {
                    val p = ProcessBuilder(*cmd).directory(root).redirectErrorStream(true).start()
                    val text = p.inputStream.bufferedReader().readText()
                    if (p.waitFor() != 0) throw GradleException("${cmd.joinToString(" ")} failed:\n$text")
                    return text
                }
                val sha = run("git", "rev-parse", "HEAD").trim()
                val dirty = run("git", "status", "--porcelain", "--untracked-files=no").isNotBlank()
                print(run("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "tools/publish-apk.ps1",
                    "-Apk", source.absolutePath, "-Commit", if (dirty) "$sha-dirty" else sha,
                    "-Version", apk["versionName"].toString(), "-Source", "local"))
            } else {
                source.copyTo(target, overwrite = true)
                println("APK:     ${target.absolutePath}")
            }
            println("Version: ${apk["versionName"]} (versionCode ${apk["versionCode"]}), debug build")
        }
    }
}
// The app build waits for the tests, so a failing test stops it before any packaging.
listOf(":app", ":androidApp").forEach { path ->
    findProject(path)?.tasks?.matching { it.name == "preBuild" || it.name == "preAndroidMainBuild" }?.configureEach { mustRunAfter(":engine:test") }
}
