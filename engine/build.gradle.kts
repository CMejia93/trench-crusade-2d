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
    ?: (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

tasks.test {
    useJUnitPlatform { excludeTags("slow") }
    // Most of the suite is whole simulated games, so test classes run side by side in separate JVMs. Half the cores by default (the interactive tests
    // wait on timeouts, so they need some headroom), at most 4; `-PtestForks=1` runs them one at a time, `-PtestForks=N` sets the number.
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

// Lets `gradlew :engine:run` read the keyboard for the play mode, and keeps accented model names readable.
tasks.named<JavaExec>("run") {
    standardInput = System.`in`
    jvmArgs("-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8")
}
