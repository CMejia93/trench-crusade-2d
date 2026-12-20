plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    application
}

// Target Java 17 bytecode (what Android needs) with whatever JDK 17+ is installed.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
    testImplementation(platform("org.junit:junit-bom:5.10.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
}

application {
    mainClass.set("tc.engine.sim.CliKt")
}

// `test` is the quick run for everyday work: it skips the tests tagged "slow" (whole simulated games over every model, a few minutes together).
// `testAll` runs everything and is the one to run before a commit or release.
val testForks = (findProperty("testForks") as String?)?.toIntOrNull()
    ?: (Runtime.getRuntime().availableProcessors() - 2).coerceIn(1, 6)

tasks.test {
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
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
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
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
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
    // APP-64: I18nKeysUsedTest reads the sources of both modules for the text keys they ask for
    inputs.dir(rootProject.file("app/src/main/kotlin")).withPropertyName("appSources").withPathSensitivity(PathSensitivity.RELATIVE)
    listOf("templateReport" to "tc.templateReport", "templateOnly" to "tc.templateOnly", "tradeOnly" to "tc.tradeOnly", "workbench" to "tc.workbench", "workbenchIters" to "tc.workbenchIters").forEach { (p, sp) ->
        (findProperty(p) as String?)?.let { systemProperty(sp, it) }
    }
    // The report's 1950 games ran out of the default 512 MB test heap after about 155 templates; -PtestHeap=4g gives the test JVM more.
    (findProperty("testHeap") as String?)?.let { maxHeapSize = it }
}

// BUILD-18 C2: the coverage map for tools/quicktest.py. `gradlew :engine:testMap` runs the quick suite with the JaCoCo agent, one JVM per test
// class (so each class also gets the lines run once per JVM, such as data loading), dumps one .exec per class (tc.testmap.DumpPerClass, on this
// task's classpath only) and writes engine/build/testmap/map.json (tc.testmap.MapReport): which tests reach which lines. Not run by CI.
val jacocoVersion = "0.8.15"   // supports class files up to Java 26 (the PC runs JDK 17-24)
val testmap: SourceSet = sourceSets.create("testmap")
val jacocoAgent: Configuration by configurations.creating
dependencies {
    "testmapImplementation"(platform("org.junit:junit-bom:5.10.3"))
    "testmapImplementation"("org.junit.platform:junit-platform-launcher")
    "testmapImplementation"("org.jacoco:org.jacoco.core:$jacocoVersion")
    jacocoAgent("org.jacoco:org.jacoco.agent:$jacocoVersion:runtime")
}
val testMapDir = layout.buildDirectory.dir("testmap")
val testMap by tasks.registering(Test::class) {
    description = "Runs the quick suite with coverage per test class and writes build/testmap/map.json (BUILD-18)."
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath + testmap.output
    useJUnitPlatform { excludeTags("slow") }
    maxParallelForks = testForks
    forkEvery = 1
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
    classpath = testmap.runtimeClasspath
    mainClass.set("tc.testmap.MapReport")
    val commit = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD") }.standardOutput.asText.map { it.trim() }
    argumentProviders.add(CommandLineArgumentProvider {
        listOf(testMapDir.get().dir("exec").asFile.path, sourceSets.main.get().output.classesDirs.files.first { it.path.contains("kotlin") }.path,
            file("src/main/kotlin").path, testMapDir.get().file("map.json").asFile.path, commit.get())
    })
}

// Lets `gradlew :engine:run` read the keyboard for the play mode, and keeps accented model names readable.
tasks.named<JavaExec>("run") {
    standardInput = System.`in`
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
}
