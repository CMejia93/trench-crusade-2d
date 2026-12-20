package tc.engine

import java.io.File

/** Writes the JVM's [parityLines] to the file named by the first argument, for WasmSmokeTest. */
fun main(args: Array<String>) { File(args[0]).apply { parentFile.mkdirs() }.writeText(parityLines().joinToString("\n")) }
