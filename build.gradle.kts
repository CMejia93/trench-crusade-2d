// Every plugin is declared here, once, so Kotlin and the Android plugin share one classloader.
plugins {
    kotlin("multiplatform") version "2.2.20" apply false
    kotlin("plugin.serialization") version "2.2.20" apply false
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    // APP-118: Compose Multiplatform for the app (Android + web); 1.10.3 works with Kotlin 2.2.20 (APP-116 spike)
    id("org.jetbrains.compose") version "1.10.3" apply false
}

// One command for a tested debug APK:  gradlew buildApk
// Runs the quick engine suite and the app compile, assembles the debug APK, then copies it to build/apk/ and prints its version
// (on Windows through tools/publish-apk.ps1, which also keeps build/apk/history/ for the Google Drive mirror; BUILD-9).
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
    if (findProject(":app") == null) {
        doFirst { throw GradleException("No Android SDK found: set ANDROID_HOME or put sdk.dir in local.properties.") }
    } else {
        dependsOn(":engine:test", ":app:compileDebugKotlin", ":app:assembleDebug")
        val built = file("app/build/outputs/apk/debug")
        val root = rootDir
        doLast {
            val metadata = groovy.json.JsonSlurper().parse(built.resolve("output-metadata.json")) as Map<*, *>
            val apk = (metadata["elements"] as List<*>).single() as Map<*, *>
            val target = apkCopy.get().asFile
            val source = built.resolve(apk["outputFile"] as String)
            if (System.getProperty("os.name").startsWith("Windows")) {
                // BUILD-9: on the PC, tools/publish-apk.ps1 puts it in build/apk/ (mirrored to Google Drive by Drive
                // for desktop) with the last 5 builds in build/apk/history/.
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
project(":engine").let { engine ->
    findProject(":app")?.tasks?.matching { it.name == "preBuild" }?.configureEach { mustRunAfter("${engine.path}:test") }
}
