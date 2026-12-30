package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.AttackFx
import tc.engine.sim.InjurySpend
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.StrikeFx
import tc.engine.sim.Warband
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * APP-51 (docs/plans/2026-12-13-app-51-dice-animation.md): the dice of an action roll on screen.
 * APP-93 (docs/plans/2026-12-17-app-93-rolls-before-actions.md): they roll before it plays, one roll test at a time, each result held for
 * [FxTiming.RESULT_HOLD_MS]; moves keep their pace; skipping still ends at once.
 */
class DiceTimelineTest {
    private fun near(a: Float, b: Float, msg: String) = assertTrue(abs(a - b) < 1e-4f, "$msg: $a vs $b")
    private fun mv(id: Int, x: Int, y: Int, status: Status = Status.ACTIVE) = ModelView(id, 'A', "m$id", id == 1, Pos(x, y), status, 0, 6, false, 0)

    // ---- the timeline itself

    /** Every moment of a sequence, as start-land pairs per roll, then when the action starts. */
    private fun beats(vararg r: RollSpan, pace: Double = 1.0) = FxTiming.sequence(r.toList(), pace)

    @Test fun `APP-130 a step rolls for longer with more dice, up to a limit`() {
        assertEquals(listOf(380, 460, 620, 900, 900), listOf(1, 2, 4, 8, 12).map { FxTiming.stepMs(it) })
    }

    @Test fun `APP-130 the hit dice land and show for a moment before the injury dice and the attack`() {
        val b = beats(RollSpan(7, listOf(2, 2))).single()
        assertEquals(listOf(StepBeat(0, 460), StepBeat(1060, 1520)), b.steps, "hit dice, the result for 600 ms, injury dice")
        assertEquals(2120, b.end, "and 600 ms more before the blow")
        assertEquals(RollBeat(7, listOf(StepBeat(0, 460)), 460), beats(RollSpan(7, listOf(2))).single(), "a miss: one roll, then the attack at once")
        assertEquals(RollBeat(1, listOf(StepBeat(0, 620)), 620), beats(RollSpan(1, listOf(4))).single(), "a Success Roll of 4 dice: no hold, the action starts as it lands (APP-73)")
    }

    @Test fun `APP-93 never two rolls at once, whatever an action brings`() {
        val all = beats(RollSpan(1, listOf(3)), RollSpan(2, emptyList()), RollSpan(3, listOf(2)), RollSpan(4, listOf(3, 1)))
        assertEquals(listOf(1, 3, 4), all.map { it.rollId }, "a roll without dice takes no time")
        val steps = all.flatMap { it.steps }
        for ((a, b) in steps.zipWithNext()) assertEquals(a.land + FxTiming.RESULT_HOLD_MS, b.start, "each waits for the one before and its result")
        assertEquals(steps.last().land + FxTiming.RESULT_HOLD_MS, all.last().end)
    }

    @Test fun `the pace scales the dice and the holds, and no pace means no wait`() {
        assertEquals(1060, beats(RollSpan(7, listOf(2, 2)), pace = 0.5).single().end)
        assertEquals(emptyList(), beats(RollSpan(7, listOf(2, 2)), pace = 0.0))
        assertEquals(emptyList(), beats())
    }

    @Test fun `APP-130 a tap lands every die at once and the next one ends the hold`() {
        val b = beats(RollSpan(7, listOf(2, 2)))
        assertEquals(1520, FxTiming.skipTo(b, 0)); assertEquals(1520, FxTiming.skipTo(b, 459), "the hit dice and the injury dice all land")
        assertEquals(1520, FxTiming.skipTo(b, 1200), "inside the injury dice")
        assertEquals(2120, FxTiming.skipTo(b, 1520), "the last result is held until the blow")
        assertNull(FxTiming.skipTo(b, 2120), "nothing left to skip")
        val two = beats(RollSpan(1, listOf(3)), RollSpan(2, listOf(1)))
        assertEquals(two.last().steps.last().land, FxTiming.skipTo(two, 100), "with two rolls, the last die of the last one")
        assertNull(FxTiming.skipTo(emptyList(), 0))
    }

    @Test fun `APP-253 no dice before the camera is there, and a tap on its way goes to them`() {
        val rolls = arrayOf(RollSpan(1, listOf(3)), RollSpan(2, listOf(1, 2)))
        val now = beats(*rolls); val b = FxTiming.sequence(rolls.toList(), 1.0, FxTiming.LEAD_MS)
        fun steps(l: List<RollBeat>, by: Int = 0) = l.map { r -> r.steps.map { (it.start + by) to (it.land + by) } to r.end + by }
        assertEquals(steps(now, 450), steps(b), "every beat as much later"); assertEquals(450, b.first().steps.first().start)
        val fx = Fx(1, Motion.Special(1, "x"), 450 + now.last().end + 900, false, "", diceMs = now.last().end, startAt = 0.5f, beats = b, leadMs = 450)
        assertEquals(450, fx.skipTo(0)); assertEquals(450, fx.skipTo(449)); assertEquals(b.last().steps.last().land, fx.skipTo(450)); assertNull(fx.skipTo(b.last().end.toLong()))
        assertEquals(b.last().end, fx.waitMs); assertEquals(900, fx.actMs)
        val walk = Fx(2, Motion.Special(1, "x"), 1350, false, "", startAt = 450f / 1350, leadMs = 450)
        assertEquals(450, walk.waitMs, "with no dice the action itself waits"); assertEquals(450, walk.skipTo(10)); assertNull(walk.skipTo(450))
    }

    @Test fun `APP-288 the camera has time to reach the model injured and to come back`() {
        fun span(vararg injury: Int) = RollSpan(7, listOf(2, 2), injury = injury.toSet())
        for (pace in listOf(1.0, 0.25)) {
            val (hit, hurt) = FxTiming.sequence(listOf(span(1)), pace, 450, 450).single().steps; val end = FxTiming.sequence(listOf(span(1)), pace, 450, 450).single().end
            val pause = maxOf(450, (600 * pace).toInt())
            assertEquals(hit.land + pause, hurt.start, "pace $pace"); assertEquals(hurt.land + pause, end, "pace $pace")
            assertEquals(FxTiming.sequence(listOf(RollSpan(7, listOf(2, 2))), pace), FxTiming.sequence(listOf(span(1)), pace), "with no wait for the camera, as ever")
        }
        val two = FxTiming.sequence(listOf(span()), 0.25, 450, 450).single().steps
        assertEquals(two[0].land + 150, two[1].start, "two rolls with no injury are not held apart")
        assertEquals(460 + 450, FxTiming.sequence(listOf(RollSpan(7, listOf(2), injury = setOf(0))), 1.0, 0, 450).single().end, "an injury alone")
    }

    @Test fun `the target shows its old state and stands until the dice are done and the blow lands`() {
        val a = mv(1, 0, 0); val b = mv(2, 1, 0, Status.DOWN)
        val view = ViewState.EMPTY.copy(models = listOf(a, b))
        val s = Motion.Strike(1, 2, "Maul", false, "DOWN", Status.ACTIVE, StrikeFx(AttackFx.SMASH))
        val startAt = 4000f / 5300
        for (t in listOf(0.1f, 0.5f, startAt)) {
            assertEquals(Status.ACTIVE, FxPose.shownStatus(b, s, FxTiming.actionT(t, startAt)), "not yet Down")
            assertEquals(0f, FxPose.pose(b, view, s, FxTiming.actionT(t, startAt)).tilt, "standing")
            assertEquals(0f, FxPose.swing(s.fx, FxTiming.actionT(t, startAt)).first, "the striker has not swung")
        }
        assertEquals(Status.DOWN, FxPose.shownStatus(b, s, FxTiming.actionT(0.99f, startAt)))
        assertTrue(FxPose.pose(b, view, s, FxTiming.actionT(0.99f, startAt)).tilt > 0.5f, "fallen by the end")
    }

    // ---- the session

    private val data = GameData.loadBundled()
    private val mine = Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher"))
    private val theirs = Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir"))

    /** [rolls]: those the screen was told of, by id; [log] and [history]: every roll and every entry of the whole game, in order. */
    private class Seen(val fx: List<Fx>, val rolls: Map<Int, RollEvent>, val log: List<RollEvent>, val history: List<HistoryEntry>,
        /** APP-261: how long each move takes at normal pace, its climbs included, by the id of its animation. */ val walks: Map<Int, Int>)

    /** One game in which the human attacks when it can, at [pace]; every animation is skipped at once so the test runs fast. */
    private fun play(pace: Double, dice: Boolean, seed: Long = 9L, lead: Int = 0): Seen {   // seed 9: both sides attack, some with an injury roll (re-chosen for MOVE-22; seed 8 before)
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.pace = pace; s.endPauseMs = 0; s.askBlessing = false; s.diceAnimation = dice; s.leadMs = lead
        val fx = CopyOnWriteArrayList<Fx>(); val rolls = java.util.concurrent.ConcurrentHashMap<Int, RollEvent>(); val done = CountDownLatch(1); val walks = java.util.concurrent.ConcurrentHashMap<Int, Int>(); val table = Scenario.I.board()
        s.fxListener = { f, _, v ->
            (f.motion as? Motion.Travel)?.let { t -> val m = v.models.first { it.id == t.actor }; walks[f.id] = travelBase(t, f.byAi, FxPose.way(table, t, m.baseMm, m.heightMm, m.flying)) }
            fx += f; v.rolls.forEach { rolls[it.id] = it }; s.skipFx(f.id) }
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull() ?: p.charges.firstOrNull())?.action
                    if (a != null) s.act(a)
                    else if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        return Seen(fx.toList(), rolls.toMap(), s.rollHistory(), s.view.history, walks)
    }

    @Test fun `attacks carry their dice and last until they have settled`() {
        val seen = play(1.0, dice = true)
        val strikes = seen.fx.filter { it.motion is Motion.Strike }
        assertTrue(strikes.any { !it.byAi }, "the human attacked"); assertTrue(strikes.any { it.byAi }, "the AI attacked")
        for (f in strikes) {
            val m = f.motion as Motion.Strike
            assertTrue(f.rollIds.isNotEmpty(), "an attack carries its roll: ${f.text}")
            val attack = f.rollIds.mapNotNull { seen.rolls[it] }.lastOrNull { it.actorId == m.actor && it.targetId == m.target }
            assertTrue(attack != null, "its own roll is among them: ${f.text}")
            assertNull(m.fx.hitAt); assertNull(m.fx.fallAt)
            if (m.fx.kind.ranged) assertTrue(m.fx.launchAt!! < FxPose.impactAt(m.fx), "APP-42: the shot is launched before it lands: ${f.text}") else assertNull(m.fx.launchAt)
            val own = ((if (f.byAi) 2400 else if (m.ranged) 1100 else 950) * 1.1 * 1.25).toInt()
            assertEquals(own, f.actMs, "the attack itself keeps its length: ${f.text}")
            val mine = f.beats.single { it.rollId == attack!!.id }
            assertEquals(attack!!.steps.size, mine.steps.size, "every dice step of the attack rolls")
        }
        assertTrue(strikes.any { f -> f.beats.any { it.steps.size == 2 } }, "a hit and an injury roll")
        // APP-93: whatever plays, its dice come first, one test at a time, each result held before the next
        for (f in seen.fx.filter { it.beats.isNotEmpty() }) {
            val steps = f.beats.flatMap { it.steps }
            for ((a, b) in steps.zipWithNext()) assertEquals(a.land + FxTiming.RESULT_HOLD_MS, b.start, f.text)
            assertEquals(steps.last().land + (if (steps.size > 1) FxTiming.RESULT_HOLD_MS else 0), f.waitMs, "the action starts after the last result: ${f.text}")
            near(f.waitMs.toFloat() / f.ms, f.startAt, f.text)
        }
        // every roll goes with one animation at most
        val ids = seen.fx.flatMap { it.rollIds }
        assertEquals(ids.size, ids.toSet().size, "no roll is shown twice")
        // a move keeps its walking pace; one with a Success Roll (a Dash, a climb) walks after its dice have landed (APP-73)
        for (f in seen.fx.filter { it.motion is Motion.Travel }) {
            val own = (seen.walks.getValue(f.id) * 1.1 * 1.25).toInt()
            val tested = f.rollIds.any { seen.rolls[it]?.success == true }
            if (f.rollIds.isEmpty()) assertEquals(0, f.diceMs)
            if (tested) assertTrue(f.diceMs > 0, f.text)
            assertEquals(own + f.diceMs, f.ms, "a move is not slowed: ${f.text}")
        }
        assertTrue(strikes.all { it.startAt > 0f }, "an attack plays after its dice")
    }

    @Test fun `APP-253 the camera comes before the dice when there is something else to look at, and the game is the same`() {
        val plain = play(1.0, dice = true); val led = play(1.0, dice = true, lead = 450)
        assertEquals(plain.log.map { r -> r.title to r.steps.map { it.dice } }, led.log.map { r -> r.title to r.steps.map { it.dice } }, "the same dice")
        assertEquals(plain.history, led.history); assertEquals(plain.fx.map { it.motion }, led.fx.map { it.motion })
        assertTrue(plain.fx.all { it.leadMs == 0 })
        fun at(f: Fx) = f.motion.actor to ((f.motion as? Motion.Strike)?.target ?: (f.motion as? Motion.Travel)?.target?.takeIf { it >= 0 })
        for ((i, f) in led.fx.withIndex()) {
            val p = plain.fx[i]
            // APP-288: an Injury Roll on its own gives the camera time to go back; every other pause is long enough already
            val back = f.diceMs - p.diceMs
            assertTrue(back == 0 || back == 450 && f.beats.sumOf { it.steps.size } == 1 && led.rolls.getValue(f.rollIds.single()).steps.single().injury, "$back: ${f.text}")
            assertEquals(p.ms + f.leadMs + back, f.ms, f.text); assertEquals(p.actMs, f.actMs, f.text)
            assertTrue(f.beats.flatMap { it.steps }.all { it.start >= f.leadMs }, "no beat before the lead: ${f.text}")
            near(f.waitMs.toFloat() / f.ms, f.startAt, f.text)
            if (f.motion is Motion.Activate) assertEquals(0, f.leadMs, "nothing rolls while a unit activates")
            else if (f.motion is Motion.Strike && i > 0 && at(led.fx[i - 1]) != at(f)) assertEquals(450, f.leadMs, "others to look at: ${led.fx[i - 1].text}, then ${f.text}")
            else if ((f.motion as? Motion.Travel)?.kind == "charge" && i > 0 && at(led.fx[i - 1]) != at(f)) assertEquals(450, f.leadMs, "APP-288, a Charge too: ${f.text}")
            if (f.motion is Motion.Travel && at(f).second == null && f.rollIds.isEmpty() && i > 0 && at(led.fx[i - 1]) == at(f)) assertEquals(0, f.leadMs, "the camera walks along: ${f.text}")
        }
        assertTrue(led.fx.any { it.motion is Motion.Strike && it.byAi && it.leadMs > 0 } && led.fx.any { it.motion is Motion.Strike && !it.byAi && it.leadMs > 0 })
        assertTrue(play(0.0, dice = true, lead = 450).fx.isEmpty(), "with no animations there is no wait")
    }

    @Test fun `with the dice animation off nothing changes but the dice timing`() {
        for (seed in listOf(8L, 12L, 13L)) {   // TEST-17: 12 and 13 have an Injury Roll over a model that does not move
            val on = play(1.0, dice = true, seed); val off = play(1.0, dice = false, seed)
            // the game itself first: the same rolls with the same dice, and the same history
            fun rolled(s: Seen) = s.log.map { r -> "${r.title}: ${r.steps.map { it.dice }}" }
            assertTrue(on.log.isNotEmpty() && on.history.isNotEmpty(), "seed $seed: a game was played")
            assertEquals(rolled(on), rolled(off), "seed $seed: the same rolls")
            assertEquals(on.history, off.history, "seed $seed: the same history")
            // TEST-17: an animation of dice only (actMs 0) has nothing left to play with the dice off, so it is not sent
            assertEquals(on.fx.filter { it.actMs > 0 }.map { it.text }, off.fx.map { it.text }, "seed $seed: the same animations")
            for (f in off.fx) {
                assertEquals(0, f.diceMs); assertEquals(0f, f.startAt); assertEquals(emptyList(), f.beats)
                val m = f.motion
                if (m is Motion.Strike) { assertNull(m.fx.hitAt); assertNull(m.fx.fallAt) }
            }
            assertTrue(off.fx.filter { it.motion is Motion.Strike && !it.byAi }.all { it.ms < 2000 }, "seed $seed: own attacks keep their old length")
        }
    }

    // ---- APP-73 and APP-75: a Success Roll first, then its action

    @Test fun `the mover stands still until its Success Roll lands`() {
        near(0f, FxTiming.actionT(0.5f, 0.75f), "waiting"); near(0f, FxTiming.actionT(0.75f, 0.75f), "landed")
        near(0.5f, FxTiming.actionT(0.875f, 0.75f), "half way"); near(1f, FxTiming.actionT(1f, 0.75f), "done"); near(0.3f, FxTiming.actionT(0.3f, 0f), "no roll")
        val m = mv(1, 6, 0); val view = ViewState.EMPTY.copy(models = listOf(m))
        val dash = Motion.Travel(1, listOf(Pos(0, 0), Pos(6, 0)), "dash")
        assertEquals(0.5f to 0.5f, FxPose.centre(m, view, dash, FxTiming.actionT(0.74f, 0.75f)), "at its start while the dice roll")
        assertTrue(FxPose.centre(m, view, dash, FxTiming.actionT(0.9f, 0.75f)).first > 1f, "on its way once they land")
    }

    // ---- APP-183: the Success Rolls of a move happen where the model reaches what asks for them (Rulebook p.19, p.20, p.25)

    /** What the screen is told of one move: each animation and each view with loose dice, in order, then the history. */
    private class Move(val seen: List<Any>, val rolls: Map<Int, RollEvent>, val history: List<HistoryEntry>, val at: Pos) {
        val fx get() = seen.filterIsInstance<Fx>()
        fun travel(i: Int) = fx[i].motion as Motion.Travel
        fun titles(ids: List<Int>) = ids.map { rolls.getValue(it).title.substringBefore(" - ") }
        /** The moves in the history. */
        val entries get() = history.filter { it.kind == LogKind.TRAVEL }
    }

    /** A Janissary of [side] at 6,8 on a table of [cell] (terrain and height by column) goes to column [to]; every die shows [dice]. [friend]: the column of a friend in the same row. */
    private fun move(to: Int, dice: Int, side: Int = 0, dash: Boolean = false, friend: Int? = null, lead: Int = 0, cell: (Int) -> Pair<tc.engine.sim.Terrain, Int>): Move {
        val band = Warband("j", listOf("janissary", "janissary"))
        val s = InteractiveSession(data, band, band, Scenario.I, 1L, 0, manualDeploy = false).noPause()
        s.pace = 1.0; s.askBlessing = false; s.leadMs = lead
        val g = s.state; val w = 30; val h = 17
        g.board = tc.engine.sim.Board(w, h, List(w * h) { cell(it % w).first }, List(w * h) { cell(it % w).second })
        val own = g.models.filter { it.side == side }; val m = own[0]
        g.models.forEachIndexed { i, o -> o.pos = Pos(28, 1 + 4 * i) }
        m.pos = Pos(6, 8); if (friend != null) own[1].pos = Pos(friend, 8)
        g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(m)
        val seen = ArrayList<Any>(); val rolls = HashMap<Int, RollEvent>()
        s.fxListener = { f, _, v -> seen += f; v.rolls.forEach { rolls[it.id] = it }; s.skipFx(f.id) }
        s.diceListener = { v -> seen += v; v.rolls.forEach { rolls[it.id] = it }; s.skipDice() }
        s.lookListener = { l -> seen += l; s.skipDice() }
        g.apply(if (dash) Action.Dash(Pos(to, 8)) else Action.Move(Pos(to, 8)), tc.engine.dice.ScriptedRng(List(80) { dice }))
        s.rollHistory().forEach { rolls[it.id] = it }
        // the history is read with a later motion, as the screen gets it; that one must find no roll left over from the move
        var history = emptyList<HistoryEntry>()
        s.fxListener = { f, _, v -> history = v.history; assertEquals(emptyList(), f.rollIds, "the move left a roll behind"); s.skipFx(f.id) }
        g.emitMotion(Motion.Special(m.id, "later", -1, tc.engine.sim.SpecialFx.PORTAL))
        return Move(seen, rolls, history, m.pos)
    }
    private val open = tc.engine.sim.Terrain.OPEN
    private val ledge = { x: Int -> open to (if (x >= 10) 2 else 0) }
    private val gap = { x: Int -> open to (if (x in 10..11) 0 else 4) }
    private val wire = { x: Int -> (if (x == 10) tc.engine.sim.Terrain.DANGEROUS else open) to 0 }
    private fun cells(xs: IntRange) = xs.map { Pos(it, 8) }

    @Test fun `APP-183 a climb is rolled when the model reaches the wall (Rulebook p19)`() {
        for (side in 0..1) {
            val r = move(10, 5, side, cell = ledge)
            assertEquals(Pos(10, 8), r.at); assertEquals(2, r.seen.size, "${r.seen}")
            assertEquals(cells(6..9), r.travel(0).path); assertTrue(r.travel(0).part)
            assertEquals(emptyList(), r.fx[0].rollIds, "no dice while it walks up to the wall"); assertEquals(0, r.fx[0].waitMs)
            assertEquals(cells(9..10), r.travel(1).path); assertTrue(!r.travel(1).part)
            assertEquals(listOf("RISKY CLIMB"), r.titles(r.fx[1].rollIds)); assertTrue(r.fx[1].waitMs > 0, "the climb waits for its dice")
            assertEquals(side == 1, r.fx[1].byAi)
            val e = r.entries.single()
            assertEquals(listOf("RISKY CLIMB"), r.titles(e.rollIds)); assertEquals(4, e.inches); assertEquals("move", e.result)
        }
    }

    @Test fun `APP-183 a failed climb ends at the wall, its dice after the walk (Rulebook p19)`() {
        val r = move(10, 1, cell = ledge)
        assertEquals(Pos(9, 8), r.at); assertEquals(2, r.seen.size, "${r.seen}")
        assertEquals(cells(6..9), r.travel(0).path); assertEquals(emptyList(), r.fx[0].rollIds)
        val v = r.seen[1] as ViewState
        assertTrue(v.rolls.last { it.success }.title.startsWith("RISKY CLIMB"), "then the dice, with nothing left to walk")
        val e = r.entries.single()
        assertEquals(listOf("RISKY CLIMB"), r.titles(e.rollIds), "the move keeps its roll"); assertEquals(3, e.inches)
    }

    @Test fun `APP-183 a jump is rolled at the gap (Rulebook p20)`() {
        val ok = move(12, 5, cell = gap)
        assertEquals(listOf(cells(6..9), listOf(Pos(9, 8), Pos(12, 8))), ok.fx.map { (it.motion as Motion.Travel).path })
        assertEquals(listOf(emptyList(), listOf("RISKY JUMP")), ok.fx.map { ok.titles(it.rollIds) })
        val fell = move(12, 1, cell = gap)
        assertEquals(Pos(10, 8), fell.at)
        assertEquals(listOf(cells(6..9), cells(9..10)), fell.fx.map { (it.motion as Motion.Travel).path }, "it falls once the dice are down")
        assertEquals("RISKY JUMP", fell.titles(fell.fx[1].rollIds).first()); assertEquals(1, fell.entries.size)
    }

    @Test fun `APP-183 Dangerous terrain is rolled when the model has moved into it (Rulebook p25)`() {
        val ok = move(12, 5, cell = wire)
        assertEquals(listOf(cells(6..10), cells(10..12)), ok.fx.map { (it.motion as Motion.Travel).path })
        assertEquals(listOf(emptyList(), listOf("RISKY WIRE")), ok.fx.map { ok.titles(it.rollIds) })
        val hurt = move(12, 1, cell = wire)
        assertEquals(Pos(10, 8), hurt.at); assertEquals(cells(6..10), hurt.travel(0).path)
        assertTrue((hurt.seen[1] as ViewState).rolls.last { it.success }.title.startsWith("RISKY WIRE"), "${hurt.seen}")
        // the Injury Roll after it still rolls on screen, over a model that does not move
        assertEquals(listOf("INJURY"), hurt.titles(hurt.fx.last().rollIds)); assertEquals(0, hurt.fx.last().actMs)
        assertEquals(listOf("RISKY WIRE", "INJURY"), hurt.titles(hurt.entries.single().rollIds)); assertEquals(4, hurt.entries.single().inches)
    }

    @Test fun `APP-183 a Dash with a climb rolls the Dash, walks, rolls the climb and climbs (Rulebook p9, p17, p19)`() {
        val r = move(10, 5, dash = true, cell = ledge)
        assertEquals(listOf(listOf("RISKY DASH"), listOf("RISKY CLIMB")), r.fx.map { r.titles(it.rollIds) })
        assertEquals(listOf(cells(6..9), cells(9..10)), r.fx.map { (it.motion as Motion.Travel).path })
        assertEquals(listOf("RISKY DASH", "RISKY CLIMB"), r.titles(r.entries.single().rollIds)); assertEquals("dash", r.entries.single().result)
    }

    @Test fun `APP-183 a model stopped over a friend steps back to where its base fits, in one move`() {
        val r = move(10, 1, friend = 9, cell = ledge)
        val back = r.fx.last().motion as Motion.Travel
        assertTrue(back.back, "${r.seen}"); assertEquals(cells(6..9), r.travel(0).path)
        assertEquals(Pos(9, 8), back.path.first()); assertEquals(r.at, back.path.last()); assertTrue(r.at.x < 9)
        assertEquals(Math.round(FxPose.travelInches(r.travel(0)) - FxPose.travelInches(back)), r.entries.single().inches, "as far as it got")
    }

    @Test fun `APP-253 one glide for a move, and only when dice open it`() {
        assertEquals(listOf(0), move(11, 5, lead = 450) { open to 0 }.fx.map { it.leadMs }, "a walk with no roll is not longer")
        assertEquals(listOf(0, 0), move(10, 5, lead = 450, cell = ledge).fx.map { it.leadMs }, "nor is a climb held up in the middle of the walk")
        val dash = move(10, 5, dash = true, lead = 450, cell = ledge)
        assertEquals(listOf(450, 0), dash.fx.map { it.leadMs }); assertEquals(450, dash.fx[0].beats.first().steps.first().start)
    }

    @Test fun `APP-288 a Charge names its target and waits for the camera, also one that falls short (Rulebook p18)`() {
        for ((far, reaches) in listOf(12 to true, 17 to false)) {
            val band = Warband("j", listOf("janissary")); val s = InteractiveSession(data, band, band, Scenario.I, 1L, 0, manualDeploy = false).noPause()
            s.pace = 1.0; s.askBlessing = false; s.leadMs = 450
            val g = s.state; g.board = tc.engine.sim.Board(30, 17, List(510) { open }, List(510) { 0 })
            val m = g.models.first { it.side == 0 }; val foe = g.models.first { it.side == 1 }; m.pos = Pos(6, 8); foe.pos = Pos(far, 8)
            g.startTurn(tc.engine.dice.SeededRng(1)); g.beginActivation(m)
            val seen = ArrayList<Pair<Fx, ViewState>>()
            s.fxListener = { f, _, v -> seen += f to v; s.skipFx(f.id) }; s.lookListener = { s.skipDice() }; s.diceListener = { s.skipDice() }
            g.apply(Action.Charge(foe.id), tc.engine.dice.ScriptedRng(List(80) { 1 }))
            val (f, v) = seen.single { (it.first.motion as? Motion.Travel)?.kind == "charge" }
            assertEquals(foe.id, (f.motion as Motion.Travel).target); assertEquals(450, f.leadMs); assertEquals(450, f.waitMs)
            assertEquals(far + 0.5, CameraDirector.forFx(f, v)!!.points.last().x, 0.01); assertEquals(reaches, m.pos.x >= far - 2, "at ${m.pos}")
        }
    }

    @Test fun `APP-288 an action on a target waits for the camera with no dice too, a second one of the same action does not`() {
        val band = Warband("j", listOf("janissary", "janissary")); val s = InteractiveSession(data, band, band, Scenario.I, 1L, 0, manualDeploy = false).noPause()
        s.pace = 1.0; s.leadMs = 450; val g = s.state; val m = g.models.first { it.side == 0 }; val foe = g.models.first { it.side == 1 }
        val leads = ArrayList<Int>(); s.fxListener = { f, _, _ -> leads += f.leadMs; s.skipFx(f.id) }
        val curse = Motion.Special(m.id, "Curse", foe.id)
        g.emitMotion(curse); g.emitMotion(curse); assertEquals(listOf(450, 0), leads)
    }

    @Test fun `APP-183 a move with no roll on the way stays one motion`() {
        val r = move(11, 5) { open to 0 }
        assertEquals(listOf(cells(6..11)), r.fx.map { (it.motion as Motion.Travel).path }); assertTrue(!r.travel(0).part)
    }

    /** One game in which the human only Dashes; every wait is skipped. Returns what the screen was told, in order: Fx, loose dice (ViewState), EndNote. */
    private fun dashes(seed: Long, lead: Int = 0): List<Any> {
        val s = InteractiveSession(data, mine, theirs, Scenario.I, seed, 0, manualDeploy = false).noPause()
        s.pace = 1.0; s.endPauseMs = 0; s.askBlessing = false; s.leadMs = lead
        val seen = CopyOnWriteArrayList<Any>(); val done = CountDownLatch(1)
        s.fxListener = { f, _, v -> seen += f to v; s.skipFx(f.id) }
        s.diceListener = { v -> seen += v; s.skipDice() }
        s.endListener = { n, _, _ -> seen += n }
        s.lookListener = { l -> seen += l; s.skipDice() }
        s.listener = { p ->
            when (p) {
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> if (p.dashCells.isNotEmpty() && s.view.active?.dashed != true) s.act(Action.Dash(p.dashCells.maxBy { it.x })) else s.endActivation()
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        return seen.toList()
    }

    @Test fun `a Dash carries its roll and a failed one lands its dice before the end note`() {
        val seen = (1L..4L).flatMap { dashes(it) }
        val own = seen.mapNotNull { (it as? Pair<*, *>)?.let { p -> (p.first as Fx) to (p.second as ViewState) } }.filter { (f, _) -> !f.byAi && (f.motion as? Motion.Travel)?.kind == "dash" }
        assertTrue(own.isNotEmpty(), "the human dashed")
        for ((i, e) in own.withIndex()) {
            val (f, v) = e
            // APP-183: the Dash's roll goes with its first part; what follows a part has the roll taken on the way
            if (i > 0 && (own[i - 1].first.motion as Motion.Travel).part) { assertTrue(f.rollIds.none { id -> v.rolls.any { it.id == id && it.title.startsWith("RISKY DASH") } }, f.text); continue }
            assertTrue(v.rolls.any { it.id in f.rollIds && it.success && it.title.startsWith("RISKY DASH") }, "its roll goes with it: ${f.text}")
            assertTrue(f.diceMs > 0); assertEquals(f.beats.last().end, f.diceMs); assertEquals(f.diceMs, f.waitMs); assertTrue(f.startAt > 0f)
        }
        val failed = seen.withIndex().filter { (_, e) -> e is EndNote && e.mine && e.end.reason == tc.engine.sim.EndReason.RISKY_FAILED && e.end.detail == "RISKY DASH" }
        assertTrue(failed.isNotEmpty(), "a Dash failed")
        for ((i, _) in failed) {
            val v = seen[i - 1] as? ViewState
            assertTrue(v != null && v.rolls.last { it.success }.title.startsWith("RISKY DASH"), "its dice land first: ${seen[i - 1]}")
        }
        // APP-253: with a camera that follows, it goes to the unit before those dice
        val led = (1L..4L).flatMap { dashes(it, lead = 450) }
        val fell = led.withIndex().filter { (_, e) -> e is EndNote && e.mine && e.end.reason == tc.engine.sim.EndReason.RISKY_FAILED && e.end.detail == "RISKY DASH" }
        assertEquals(failed.size, fell.size); assertTrue(seen.none { it is RollLook })
        for ((i, e) in fell) { assertTrue(led[i - 1] is ViewState); assertEquals(RollLook((e as EndNote).end.modelId, null), led[i - 2]) }
    }
}
