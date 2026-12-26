@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

// BUILD-22: the engine for the JVM (the app, the tests, the command line) and for the browser (Kotlin/Wasm), from the same sources: src/main is what both
// share, src/jvmMain and src/wasmJsMain hold what each needs of its own (package tc.engine.platform). The JVM tests stay in src/test.
plugins {
    kotlin("multiplatform")
    kotlin("plugin.serialization")
}

kotlin {
    // Java 17 bytecode (what Android needs) with whatever JDK 17+ is installed.
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    wasmJs {
        // BUILD-33: the Wasm exceptions of the final standard (try_table; the old ones make Firefox warn). app/build.gradle.kts has it too, and index.html tests for it
        compilerOptions { freeCompilerArgs.add("-Xwasm-use-new-exception-proposal") }
        nodejs { testTask { environment("TC_ENGINE", projectDir.absolutePath) } }
        browser { testTask { enabled = false } }   // the same test as under Node; webHostTest is the one in a browser
        // APP-117: two programs on top of the engine: the Web Worker's script (src/workerhost), and the page that tests it (src/workertest)
        for (name in listOf("webhost", "webtest")) {
            val main = compilations.getByName("main")
            val c = compilations.create(name) { associateWith(main) }
            c.defaultSourceSet.kotlin.srcDir("src/worker${name.removePrefix("web")}/kotlin")   // not src/web...: Kotlin reads src/webTest as the tests of every web target
            binaries.executable(c)
        }
    }
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    sourceSets {
        commonMain {
            kotlin.srcDir("src/main/kotlin")
            resources.srcDir("src/main/resources")
            dependencies { implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3") }
        }
        jvmTest {
            kotlin.srcDirs("src/test/kotlin", "src/test/shared")
            resources.srcDir("src/test/resources")
            dependencies {
                implementation(kotlin("test-junit5"))
                implementation(project.dependencies.platform("org.junit:junit-bom:5.10.3"))
                implementation("org.junit.jupiter:junit-jupiter")
                runtimeOnly("org.junit.platform:junit-platform-launcher")
                implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
            }
        }
        named("wasmJsWebtest") { kotlin.srcDir("src/test/shared") }
        wasmJsTest {
            kotlin.srcDir("src/test/shared")
            dependencies { implementation(kotlin("test")) }
        }
    }
}
val jvmMain = kotlin.jvm().compilations.getByName("main")
val jvmTests = kotlin.jvm().compilations.getByName("test")
val testClasses: FileCollection = jvmTests.output.classesDirs
val testClasspath: FileCollection = jvmTests.output.allOutputs + files(jvmTests.runtimeDependencyFiles)

// `test` is the quick run for everyday work: it skips the tests tagged "slow" (whole simulated games over every model, a few minutes together).
// `testAll` runs everything and is the one to run before a commit or release.
val testForks = (findProperty("testForks") as String?)?.toIntOrNull()
    ?: (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 6)

// The smoke test of the browser build compares its games with the JVM's, worked out just before. `gradlew :engine:wasmJsNodeTest` runs it.
val parityLines by tasks.registering(JavaExec::class) {
    mainClass.set("tc.engine.ParityLinesKt")
    classpath = testClasspath
    val files = listOf("parity/jvm.txt", "parity/solo.txt").map { layout.buildDirectory.file(it).get().asFile }   // the second is for webHostTest
    outputs.files(files)
    args(files.map { it.path })
}
tasks.named("wasmJsNodeTest") { dependsOn(parityLines); inputs.files(parityLines, "src/main/resources") }

// APP-117: a whole match in a headless Chrome with the engine in a Web Worker (tools/test_web_host.mjs). `gradlew :engine:webHostTest` runs it.
val webHostSite by tasks.registering(Sync::class) {
    for (name in listOf("webhost", "webtest")) {
        val optimize = "compile${name.replaceFirstChar { it.uppercase() }}ProductionExecutableKotlinWasmJsOptimize"
        from(layout.buildDirectory.dir("compileSync/wasmJs/$name/${name}ProductionExecutable/optimized")) { into(name); exclude("*.map") }
        dependsOn(optimize)
    }
    from("src/workertest/index.html")
    from("src/main/resources") { into("resources") }
    into(layout.buildDirectory.dir("web-host-site"))
    // the list the Worker fetches its files by; the real site's is resourceIndex in app/build.gradle.kts
    val root = file("src/main/resources")
    doLast { destinationDir.resolve("resources/index.json").writeText(root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).invariantSeparatorsPath }.sorted().joinToString(",\n", "[\n", "\n]\n") { " \"$it\"" }) }
}
tasks.register<Exec>("webHostTest") {
    description = "Plays a match in a headless browser with the engine in a Web Worker and compares it with the JVM's."
    group = "verification"
    dependsOn(webHostSite, parityLines)
    commandLine("node", rootProject.file("tools/test_web_host.mjs").path, layout.buildDirectory.dir("web-host-site").get().asFile.path, layout.buildDirectory.file("parity/solo.txt").get().asFile.path)
}

// Kotlin's own name for the JVM tests is jvmTest; `test` is the one everything calls (CLAUDE.md, CI, tools/), so that one runs them.
tasks.named("jvmTest") { enabled = false }
val test by tasks.registering(Test::class) {
    description = "Runs the quick suite: every test not tagged slow."
    group = "verification"
    testClassesDirs = testClasses
    classpath = testClasspath
    useJUnitPlatform { excludeTags("slow") }
    // Most of the suite is whole simulated games, so test classes run side by side in separate JVMs. Cores minus 2 by default (the interactive tests
    // wait on timeouts, so they need some headroom), at most 6 (TEST-8: 6 was fastest on the 20-core PC, 8 slower); `-PtestForks=1` runs them one at a time, `-PtestForks=N` sets the number.
    maxParallelForks = testForks
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}

val testAll by tasks.registering(Test::class) {
    description = "Runs every test, the slow whole-game ones included."
    group = "verification"
    testClassesDirs = testClasses
    classpath = testClasspath
    useJUnitPlatform()
    maxParallelForks = testForks
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = false
    }
}

// BUILD-15, BUILD-16: only the tests tagged "slow" (the quick suite runs in ci.yml). The "Slow tests" workflow runs this nightly and by hand in 4 shards:
// -PslowShard=i/n runs only the classes engine/slow-shards.txt puts in shard i (a class not listed goes to abs(simple name hashCode) % n). Without it, everything runs.
val slowShardOf: (String, Int) -> Int = { simpleName, n ->
    val listed = file("slow-shards.txt").takeIf { it.exists() }?.readLines()
        ?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith("#") }
        ?.associate { line -> line.split(Regex("\\s+")).let { it[0] to it[1].toInt() } }.orEmpty()
    listed[simpleName] ?: (Math.abs(simpleName.hashCode().toLong()) % n).toInt()
}
val testSlow by tasks.registering(Test::class) {
    description = "Runs only the tests tagged slow (-PslowShard=i/n: only shard i of n)."
    group = "verification"
    testClassesDirs = testClasses
    classpath = testClasspath
    useJUnitPlatform { includeTags("slow") }
    // BUILD-16: a hung test fails by name after 25 minutes instead of silently using up the 45-minute job limit.
    systemProperty("junit.jupiter.execution.timeout.default", "25m")
    (findProperty("slowShard") as String?)?.let { spec ->
        val (i, n) = spec.split("/").map { it.trim().toInt() }
        exclude { el ->
            el.name.endsWith(".class") && slowShardOf(el.name.removeSuffix(".class").substringBefore('$'), n) != i
        }
    }
    maxParallelForks = testForks
    testLogging {
        events("started", "passed", "skipped", "failed")
        showStandardStreams = false
    }
}

// BUILDER-20: the template report and workbench read these. Gradle properties reach the test JVM as system properties (and count as task inputs, so a
// new value reruns the task); an environment variable set on the client may not reach a daemon's test workers. -PtemplateReport=10 -PworkbenchIters=N
tasks.withType<Test>().configureEach {
    // SpriteAtlasTest and SpriteRowsTest read the app's sprite sheets: a changed sheet must rerun them, also with the build cache
    // BUILD-16: SlowShardsTest reads the shard list (outside src), and testSlow picks classes by it
    inputs.file("slow-shards.txt").withPropertyName("slowShards").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("app/src/main/assets/sprites")).withPropertyName("spriteSheets").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("app/src/main/assets/terrain")).withPropertyName("terrainTextures").withPathSensitivity(PathSensitivity.RELATIVE)
    // APP-64: I18nKeysUsedTest reads the sources of both modules for the text keys they ask for
    inputs.dir(rootProject.file("app/src/main/kotlin")).withPropertyName("appSources").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir(rootProject.file("app/src/commonMain/kotlin")).withPropertyName("appSharedSources").withPathSensitivity(PathSensitivity.RELATIVE)
    listOf("templateReport" to "tc.templateReport", "templateOnly" to "tc.templateOnly", "tradeOnly" to "tc.tradeOnly", "workbench" to "tc.workbench", "workbenchIters" to "tc.workbenchIters", "campaigns" to "tc.campaigns", "campaignGames" to "tc.campaignGames").forEach { (p, sp) ->
        (findProperty(p) as String?)?.let { systemProperty(sp, it) }
    }
    // The report's 1950 games ran out of the default 512 MB test heap after about 155 templates; -PtestHeap=4g gives the test JVM more.
    (findProperty("testHeap") as String?)?.let { maxHeapSize = it }
}

// BUILD-18 C2: the coverage map for tools/quicktest.py. `gradlew :engine:testMap` runs the quick suite with the JaCoCo agent, one JVM per test
// class (so each class also gets the lines run once per JVM, such as data loading), dumps one .exec per class (tc.testmap.DumpPerClass, on this
// task's classpath only) and writes engine/build/testmap/map.json (tc.testmap.MapReport): which tests reach which lines.
// BUILD-29: .github/workflows/test-map.yml builds it every night in shards (-PtestMapShard=i/n, a class goes to abs(simple name hashCode) % n) and
// then runs testMapReport alone on all the shards' files put together in build/testmap/exec.
val jacocoVersion = "0.8.15"   // supports class files up to Java 26 (the PC runs JDK 17-24)
val testmapLibs: Configuration by configurations.creating
val jacocoAgent: Configuration by configurations.creating
val compileTestmap by tasks.registering(JavaCompile::class) {
    source("src/testmap/java")
    classpath = testmapLibs
    sourceCompatibility = "17"; targetCompatibility = "17"
    destinationDirectory.set(layout.buildDirectory.dir("classes/java/testmap"))
}
val testmapClasses = compileTestmap.flatMap { it.destinationDirectory }
dependencies {
    testmapLibs(platform("org.junit:junit-bom:5.10.3"))
    testmapLibs("org.junit.platform:junit-platform-launcher")
    testmapLibs("org.jacoco:org.jacoco.core:$jacocoVersion")
    jacocoAgent("org.jacoco:org.jacoco.agent:$jacocoVersion:runtime")
}
val testMapDir = layout.buildDirectory.dir("testmap")
val testMap by tasks.registering(Test::class) {
    description = "Runs the quick suite with coverage per test class and writes build/testmap/map.json (BUILD-18)."
    group = "verification"
    testClassesDirs = testClasses
    classpath = testClasspath + files(testmapClasses, "src/testmap/resources")
    useJUnitPlatform { excludeTags("slow") }
    maxParallelForks = testForks
    forkEvery = 1
    (findProperty("testMapShard") as String?)?.let { spec ->
        val (i, n) = spec.split("/").map { it.trim().toInt() }
        exclude { el ->
            el.name.endsWith(".class") && (Math.abs(el.name.removeSuffix(".class").substringBefore('$').hashCode().toLong()) % n).toInt() != i
        }
    }
    outputs.upToDateWhen { false }
    val execDir = testMapDir.get().dir("exec").asFile
    doFirst {
        execDir.deleteRecursively(); execDir.mkdirs()
        jvmArgs("-javaagent:${jacocoAgent.singleFile.absolutePath}=output=none,includes=tc.engine.*,jmx=false")
        systemProperty("tc.testmap.dir", execDir.absolutePath)
        systemProperty("tc.testmap.data", "true")   // BUILD-19: tc.engine.data.DataReads records which data entries each class reads
    }
    ignoreFailures = true   // a failing test still has its coverage; the report says how many ran
    finalizedBy("testMapReport")
}
val testMapReport by tasks.registering(JavaExec::class) {
    description = "Writes build/testmap/map.json from the .exec files of testMap."
    classpath = files(testmapClasses) + testmapLibs
    dependsOn("compileKotlinJvm")   // it reads the main classes, also when it runs without testMap
    mainClass.set("tc.testmap.MapReport")
    val commit = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.map { it.trim() }
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(testMapDir.get().dir("exec").asFile.path, jvmMain.output.classesDirs.files.first { it.path.contains("kotlin") }.path,
            file("src/main/kotlin").path, testMapDir.get().file("map.json").asFile.path, commit.get())
    })
}

// The command line (Cli.kt); reads the keyboard for the play mode, and keeps accented model names readable.
tasks.register<JavaExec>("run") {
    group = "application"
    mainClass.set("tc.engine.sim.CliKt")
    classpath = jvmMain.output.allOutputs + files(jvmMain.runtimeDependencyFiles)
    standardInput = System.`in`
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
}
