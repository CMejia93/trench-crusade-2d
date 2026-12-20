@file:OptIn(ExperimentalWasmJsInterop::class)

import tc.engine.data.GameData
import tc.engine.platform.resourceReader
import tc.engine.play.Prompt
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.SoloMatch
import tc.engine.play.net.WebMatch
import tc.engine.play.net.readText
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/*
 * APP-117: the page tools/test_web_host.mjs opens. It plays the SoloMatch against the engine in the Worker, with every animation and pause of the host on, cut
 * short by the page. `?play`: up to its 40th prompt, with an Undo at a prompt and one in the middle of an animation, then says DONE as if the player closed
 * the page. `?resume`: goes on from what the browser has kept, prints the end (`= ` lines, which must be the JVM's), and starts the match anew.
 */
private fun say(s: String) { js("console.log(s)") }
private fun query(): String = js("location.search")
private fun now(): Double = js("performance.now()")

private class Run(private val web: WebMatch, private val match: SoloMatch, private val resumed: Boolean) {
    private val bot = match.bot()
    private var prompts = 0; private var undone = 0; private var over = false; private var undoAt = 0.0; private var start = now()
    private fun fail(why: String) = say("DONE FAIL $why")

    fun follow(s: RemoteSession) {
        s.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) asked(s, p) }
        s.fxListener = { fx, _, _ -> if (undone == 1 && prompts > 25 && fx.byAi) undo(s) else s.skipFx(fx.id) }
        s.endListener = { _, _, _ -> s.skipPause() }
        s.diceListener = { s.skipDice() }
        s.start()
    }
    private fun undo(s: RemoteSession) {
        if (!s.canUndo) return fail("no Undo")
        undone++; undoAt = now()
        val n = s.undone()!!
        if (n.busy != "Undoing...") return fail("no note: ${n.busy}")
        follow(n)
    }
    private fun asked(s: RemoteSession, p: Prompt) {
        if (undoAt > 0) { say("undo $undone took ${(now() - undoAt).toInt()} ms"); undoAt = 0.0 }
        prompts++
        when {
            over -> { say("= again ${p::class.simpleName}"); s.stop(); if (web.saved() == null) say("DONE") else fail("a match that was left is still kept") }
            p is Prompt.Failed -> fail(p.message + "\n" + p.details)
            SoloMatch.isOver(p) -> {
                if (!resumed) return fail("over before the page was closed")
                say("ended after ${(now() - start).toInt()} ms")
                SoloMatch.lines(s).forEach { say("= $it") }
                over = true; follow(s.restarted()!!)
            }
            !resumed && prompts == 15 && undone == 0 -> undo(s)
            !resumed && prompts >= 40 && undone == 2 -> say(if (web.saved() != null) "DONE" else "DONE FAIL nothing was saved")
            else -> bot.play(s, p, 0)
        }
    }
}

fun main() {
    resourceReader = { readText("/resources" + (if (it.startsWith("/")) it else "/$it")) }
    val match = SoloMatch(GameData.loadBundled()); val web = WebMatch(match.data, "/webhost/trench-crusade-sim-engine-webhost.mjs", "/resources/")
    val error = { e: String -> say("DONE FAIL $e") }
    if (query() == "?resume") web.saved().let { if (it == null) error("no saved match") else web.resume(it, error) { s -> Run(web, match, true).follow(s) } }
    else web.play(match.setup, SoloMatch.NAME, match.mine, error, half = { SoloMatch.NONCE }) { s -> Run(web, match, false).follow(s) }
}
