@file:OptIn(ExperimentalWasmJsInterop::class)

import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.platform.resourceReader
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.net.Bot
import tc.engine.play.net.ClientFrame
import tc.engine.play.net.FairDice
import tc.engine.play.net.JoinDesk
import tc.engine.play.net.MatchPapers
import tc.engine.play.net.MatchRecord
import tc.engine.play.net.PageJob
import tc.engine.play.net.RemoteSession
import tc.engine.play.net.RoomGame
import tc.engine.play.net.SavedMatch
import tc.engine.play.net.SoloMatch
import tc.engine.play.net.Transport
import tc.engine.play.net.WebDesk
import tc.engine.play.net.WebMatch
import tc.engine.play.net.WebRoom
import tc.engine.play.net.checkInWorker
import tc.engine.play.net.readText
import tc.engine.roster.Rosters
import tc.engine.sim.MapIo
import tc.engine.sim.Places
import tc.engine.sim.Scenario
import tc.engine.sim.TableCheck
import tc.engine.sim.randomTable
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/*
 * APP-117: the page tools/test_web_host.mjs opens. It plays the SoloMatch against the engine in the Worker, with every animation and pause of the host on, cut
 * short by the page. `?play`: up to its 40th prompt, with an Undo at a prompt and one in the middle of an animation, then says DONE as if the player closed
 * the page. `?resume`: goes on from what the browser has kept, prints the end (`= ` lines, which must be the JVM's), and starts the match anew.
 * `?room` (APP-109): hosts a match for another player, both played by bots on this page: the guest's line breaks, the host starts again from its last save, the
 * guest checks the dice at the end in a Worker, a rematch begins, and the host leaves it. `?keep` (APP-249): a match whose records the page keeps itself. `?desk` (APP-241): the page's odd jobs.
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

/** APP-249: the records go to the page, none to the browser's storage; the match goes on from one, and a Restart gives it another id. */
private class Keeping(private val data: GameData, private val match: SoloMatch) {
    private val bot = match.bot(); private var prompts = 0; private var kept = ""; private var first: String? = null
    private lateinit var web: WebMatch
    private fun fail(why: String) = say("DONE FAIL keep: $why")
    private fun make() = WebMatch(data, WORKER, "/resources/") { kept = web.text!! }
    fun start() { web = make(); web.play(match.setup, SoloMatch.NAME, match.mine, ::fail, half = { SoloMatch.NONCE }) { follow(it, ::before) } }
    private fun follow(s: RemoteSession, asked: (RemoteSession, Prompt) -> Unit) {
        s.fxListener = { fx, _, _ -> s.skipFx(fx.id) }; s.endListener = { _, _, _ -> s.skipPause() }; s.diceListener = { s.skipDice() }
        s.listener = { p -> if (p is Prompt.Failed) fail(p.message) else if (p !== Prompt.Watching && p !== Prompt.Starting) asked(s, p) }
        s.start()
    }
    private fun before(s: RemoteSession, p: Prompt) {
        if (++prompts < 20) return bot.play(s, p, 0)
        first = web.id; val ticket = s.ticket; s.stop()
        val r = MatchRecord.decode(kept, data) ?: return fail("nothing was kept")
        if (first == null || first != SavedMatch.idOf(r)) return fail("the id $first")
        if (r.played.steps.size != 19) return fail("${r.played.steps.size} answers kept")
        if (web.saved() != null) return fail("the browser's storage has it too")
        kept = ""; web = make()
        web.resume(WebMatch.Saved(r, ticket), ::fail) { follow(it, ::after) }
    }
    private fun after(s: RemoteSession, p: Prompt) {
        if (MatchRecord.decode(kept, data)?.played?.steps?.size != 19 || web.id != first) return fail("the match that went on was not kept as the same one")
        follow(s.restarted()!!) { n, _ -> if (web.id == null || web.id == first) fail("a new start has the old id") else { n.stop(); if (kept.isEmpty()) fail("leaving took the record") else say("DONE") } }
    }
}

/** The guest's end of a line to the host's page, and the host's: in memory, each message on a turn of its own. */
private class PageLine : Transport {
    var other: PageLine? = null
    private val waiting = ArrayDeque<ByteArray>()
    override var onMessage: ((ByteArray) -> Unit)? = null
        set(v) { field = v; while (field != null && waiting.isNotEmpty()) field?.invoke(waiting.removeFirst()) }
    override var onClose: (() -> Unit)? = null
    override fun send(bytes: ByteArray) { val to = other; later { if (to != null && to.other === this) to.onMessage?.invoke(bytes) ?: to.waiting.addLast(bytes) } }
    override fun close() { val o = other ?: return; other = null; o.other = null; later { onClose?.invoke(); o.onClose?.invoke() } }
    companion object { fun pair(): Pair<PageLine, PageLine> { val a = PageLine(); val b = PageLine(); a.other = b; b.other = a; return a to b } }
}
private fun later(f: () -> Unit) { js("setTimeout(f, 0)") }

private class Rooms(private val match: SoloMatch) : WebRoom.Events {
    private val data = match.data
    private val secret = FairDice.secret(); private val nextSecret = FairDice.secret()
    private var line = PageLine.pair()
    private lateinit var room: WebRoom; private lateinit var guest: RemoteSession
    private lateinit var record: MatchRecord
    private var saved = ""; private var step = 0; private var left = false; private val start = now()
    private fun fail(why: String) = say("DONE FAIL room step $step: $why")
    private fun game(r: MatchRecord, join: ClientFrame.Join? = null) = RoomGame(r.encode(), join, pace = 0.2, endPauseMs = 20)
    private fun open(g: RoomGame, first: Transport?) { room = WebRoom(data, WORKER, "/resources/", g, first, this) }

    fun start() {
        JoinDesk(data, line.first, FairDice.commitment(secret)) { j, w ->
            val m = MatchPapers.of("room", secret, mapOf(1 to j), "Host")
            record = MatchRecord(InteractiveSession(data, Rosters.warband(data, match.mine, "Host"), w, Scenario.I, m.seed, 0, blessingPrompts = true, seats = setOf(0, 1)), m)
            open(game(record, j), line.first)
        }
        RemoteSession.join(data, line.second, "Guest", match.mine, { fail(it) }) { guest = it; it.onRematch = { it.rematch() }; it.onNext = { n -> guest = n; play(n, 1) }; play(it, 1) }
    }
    override fun shown(s: RemoteSession) = play(s, 0)
    private fun play(s: RemoteSession, seat: Int) {
        val bot = Bot(5L + seat); var prompts = 0
        s.fxListener = { fx, _, _ -> s.skipFx(fx.id) }; s.endListener = { _, _, _ -> s.skipPause() }; s.diceListener = { s.skipDice() }
        s.listener = { p ->
            if (p is Prompt.Failed) fail(p.message + "\n" + p.details)
            else if (p is Prompt.GameOver) ended(s, seat)
            else if (p !== Prompt.Watching && p !== Prompt.Starting) {
                prompts++
                if (seat == 0 && step == 0 && prompts == 12) { step = 1; line.second.close(); line = PageLine.pair(); room.attach(line.first); guest.reconnect(line.second); say("the guest's line broke") }
                if (seat == 0 && step == 1 && prompts == 25) { step = 2; again() }
                else if (seat == 0 && step == 4 && prompts == 5) { step = 5; room.leave() }
                else bot.play(s, p, seat)
            }
        }
    }
    /** The host's page is closed and opened again. */
    private fun again() {
        room.close(); line.first.close(); line = PageLine.pair()
        val r = MatchRecord.decode(saved, data) ?: return fail("nothing was saved")
        say("the host starts again after ${r.played.steps.size} answers")
        open(game(r), null); room.attach(line.first); guest.reconnect(line.second); step = 3
    }
    private fun ended(s: RemoteSession, seat: Int) {
        if (step == 5) { if (seat == 1) { left = true; say("the guest was told that the host left"); if (over) finish() }; return }
        if (seat != 1) return
        if (step != 3) return fail("over too early")
        say("ended after ${(now() - start).toInt()} ms, ${s.view.history.size} entries")
        val t = now()
        s.checkDice({ r, tell -> checkInWorker(WORKER, "/resources/", r, tell) }) { c ->
            if (c?.ok != true) fail("the dice: ${c?.text}") else { say("dice checked in ${(now() - t).toInt()} ms"); step = 4; over = false; room.offerRematch(FairDice.commitment(nextSecret)) }
        }
    }
    private var over = false
    private fun finish() { room.close(); say("DONE") }
    override fun saved(record: String) { saved = record }
    override fun changed() { if (room.away) say("the guest is away") }
    override fun rematch(nonce: String) { if (nonce.isNotEmpty()) room.next(game(record.again(record.papers.next(nextSecret, mapOf(1 to nonce))))) }
    override fun over() { over = true; if (left) finish() }
    override fun failed(why: String) = fail(why)
}
/** APP-241: the page's odd jobs in one Worker: each answer is the page's own, a job dropped in time is never answered, and one that fails says so and stops no other. */
private fun desk(data: GameData) {
    val desk = WebDesk(WORKER, "/resources/"); val end = desk.hold(); val start = now()
    fun fail(why: String) = say("DONE FAIL desk: $why")
    val map = MapIo.toJson(Places.crossroads)
    desk.ask(PageJob(PageJob.Kind.MAP_CHECK, map, Lang.ES)) { a ->
        say("a map checked after ${(now() - start).toInt()} ms, the Worker's start included")
        Tr.lang = Lang.ES
        if (a != TableCheck.of(Places.crossroads).encode()) fail("the check: $a")
    }
    desk.ask(PageJob(PageJob.Kind.MAP_CHECK, map)) { fail("a dropped job was done") }()
    desk.ask(PageJob(PageJob.Kind.MAP_CHECK, "no map")) { a -> if (a != null) fail("a map that is none: $a") }
    desk.ask(PageJob(PageJob.Kind.MAP_RANDOM, "5")) { a -> if (a != MapIo.toJson(randomTable(5, checked = true))) fail("the random table: ${a?.take(200)}") }
    val t = now()
    desk.ask(PageJob(PageJob.Kind.BOUGHT, "trench-pilgrim")) { a ->
        if (a != Rosters.arms(data, "trench-pilgrim").joinToString("\n")) return@ask fail("what a model buys: $a")
        say("the rest took ${(now() - t).toInt()} ms"); end(); say("DONE")
    }
}
private const val WORKER = "/webhost/trench-crusade-sim-engine-webhost.mjs"

fun main() {
    resourceReader = { readText("/resources" + (if (it.startsWith("/")) it else "/$it")) }
    val match = SoloMatch(GameData.loadBundled()); val web = WebMatch(match.data, WORKER, "/resources/")
    val error = { e: String -> say("DONE FAIL $e") }
    if (query() == "?desk") { desk(match.data); return }
    if (query() == "?keep") { Keeping(match.data, match).start(); return }
    if (query() == "?room") { Rooms(match).start(); return }
    if (query() == "?resume") web.saved().let { if (it == null) error("no saved match") else web.resume(it, error) { s -> Run(web, match, true).follow(s) } }
    else web.play(match.setup, SoloMatch.NAME, match.mine, error, half = { SoloMatch.NONCE }) { s -> Run(web, match, false).follow(s) }
}
