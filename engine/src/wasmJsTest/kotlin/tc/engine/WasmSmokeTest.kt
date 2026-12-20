@file:OptIn(ExperimentalWasmJsInterop::class)
package tc.engine

import tc.engine.platform.resourceReader
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsModule
import kotlin.js.js
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@JsModule("node:fs") private external object Files { fun existsSync(path: String): Boolean; fun readFileSync(path: String, encoding: String): String }
private fun engineDir(): String = js("process.env.TC_ENGINE")
private fun read(path: String): String? = (engineDir() + path).let { if (Files.existsSync(it)) Files.readFileSync(it, "utf8") else null }

/** BUILD-22: the engine built for the browser, under Node: it loads the game data and plays whole games exactly as the JVM does. */
class WasmSmokeTest {
    @Test fun theBrowserBuildPlaysTheSameGamesAsTheJvm() {
        resourceReader = { read("/src/main/resources" + (if (it.startsWith("/")) it else "/$it")) }
        val jvm = assertNotNull(read("/build/parity/jvm.txt"), "the JVM's lines (task parityLines)").split("\n")
        val here = parityLines()
        jvm.zip(here).forEach { (a, b) -> assertEquals(a, b) }
        assertEquals(jvm.size, here.size)
    }
}
