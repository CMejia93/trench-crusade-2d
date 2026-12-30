package tc.engine.play

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Board
import tc.engine.sim.InjurySpend
import tc.engine.sim.Motion
import tc.engine.sim.Pos
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.Terrain
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import tc.engine.sim.beginActivation
import tc.engine.sim.startTurn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-209: a question inside an attack comes after the dice rolled for it so far have landed, and those dice do not roll again (docs/plans/archive/2026-12-23-app-209-hit-before-injury-questions.md). */
class HitBeforeQuestionTest {
    private val data = TestShared.data

    /** One attack as a screen gets it: [told] in short words, in order; the views of the dice, the questions with their view, the animation of the attack. */
    private class Seen(val s: InteractiveSession) {
        val told = ArrayList<String>(); val dice = ArrayList<ViewState>(); val asked = ArrayList<Pair<Prompt, ViewState>>(); val fx = ArrayList<Pair<Fx, ViewState>>()
        val strike get() = fx.single { it.first.motion is Motion.Strike }
        val roll: RollEvent get() = s.rollHistory().last()
    }
    private fun labels(e: RollEvent) = e.steps.joinToString("+") { it.label }

    /** The first of [mine], at 5,2, makes [act]; every die after [rolls] shows 1. [theirs] stand from 6,2 on. */
    private fun attack(mine: List<String>, theirs: List<String>, rolls: List<Int>, act: Action, side: Int = 0, animated: Boolean = true, set: (InteractiveSession) -> Unit = {}): Seen {
        val s = InteractiveSession(data, Warband("a", mine), Warband("b", theirs), Scenario.I, 1L, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.askBlessing = false; suffer(s, SufferingMode.BLOOD); s.diceAnimation = animated
        val g = s.state
        g.board = Board(30, 9, List(270) { Terrain.OPEN })
        val (own, foes) = g.models.partition { it.side == side }
        own.forEachIndexed { i, m -> m.pos = Pos(if (i == 0) 5 else 4 + 2 * i, if (i == 0) 2 else 7) }
        foes.forEachIndexed { i, m -> m.pos = Pos(6 + i, 2) }
        g.startTurn(SeededRng(1)); g.beginActivation(own[0])
        for (i in 0..1) g.choosers[i] = s.players[i]
        set(s)
        val seen = Seen(s)
        s.diceListener = { v -> seen.told += "dice " + v.rolls.last().let { labels(it) }; seen.dice += v; s.skipDice() }
        s.fxListener = { f, _, v ->
            if (f.motion is Motion.Strike) seen.told += "strike " + f.beats.flatMap { b -> b.steps.withIndex().filter { it.value.land > it.value.start }.map { (i, _) -> v.rolls.single { it.id == b.rollId }.steps[i].label } }.joinToString("+")
            seen.fx += f to v; s.skipFx(f.id)
        }
        s.listener = { p ->
            seen.told += p::class.simpleName!!; seen.asked += p to s.view
            when (p) {
                is Prompt.CastBloodMagic -> s.castBloodMagic(true)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SelfSacrifice -> s.selfSacrifice(0)
                is Prompt.MeatShield -> s.meatShield(true)
                is Prompt.MortalSuffering -> s.mortalSuffering(false)
                is Prompt.PaySin -> s.paySinAuto()
                else -> error("asked $p")
            }
        }
        g.apply(act, ScriptedRng(rolls + List(40) { 1 }))
        return seen
    }
    private fun suffer(s: InteractiveSession, m: SufferingMode) { s.sufferingMode = m; s.inForce[0].sufferingMode = m }   // the match has no start here to take the options over
    private fun foe(s: InteractiveSession, i: Int = 0) = s.state.models.filter { it.side == 1 }[i]
    private val fight = Action.Fight(1, "hellblade")

    @Test fun `a Hell Knight that hits sees the hit, then is asked about Blood Magic, then the injury rolls (Court p12)`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { it.state.models[0].sin = 1 }
        assertEquals(listOf("dice HIT", "CastBloodMagic", "strike INJURY"), r.told)
        val hit = r.dice.single().rolls.single(); val asked = r.asked.single().second.rolls.single()
        assertTrue(hit.open); assertEquals(hit, asked, "the hit stays on the strip while the question is open"); assertEquals("HIT", asked.outcome)
        val done = r.strike.second.rolls.single()
        assertEquals("HIT+INJURY", labels(done)); assertTrue(!done.open); assertEquals(hit.id, done.id, "one entry, under one id"); assertEquals(hit.steps, done.steps.take(1))
        assertEquals(listOf(done), r.s.rollHistory()); assertEquals(listOf(done.id), r.strike.second.history.single { it.kind == LogKind.FIGHT }.rollIds)
        val f = r.strike.first; assertEquals(f.beats.single().steps.last().land + FxTiming.RESULT_HOLD_MS, f.waitMs, "the blow falls after the injury has shown")
    }

    @Test fun `APP-253 the camera goes to an attack once, and again after a question`() {
        fun led(sin: Int) = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { s ->
            s.state.models[0].sin = sin; s.leadMs = 450; s.lookListener = { l -> looks += l; s.skipDice() }
        }
        val plain = led(0)
        assertEquals(listOf("strike HIT+INJURY"), plain.told); assertEquals(450, plain.strike.first.leadMs); assertTrue(looks.isEmpty(), "its own animation has the wait")
        val asked = led(1)
        assertEquals(listOf("dice HIT", "CastBloodMagic", "strike INJURY"), asked.told); assertEquals(listOf(RollLook(0, 1)), looks, "before the hit")
        assertEquals(450, asked.strike.first.leadMs, "the question took the camera to the target")
    }
    private val looks = ArrayList<RollLook>()

    @Test fun `APP-288 the hit, the camera on the model injured, the injury, then the question`() {
        val r = attack(listOf("corpse-guard+viscera-cannon"), listOf("yeoman"), listOf(5, 5, 5, 5, 5, 3, 3, 3, 3), Action.Shoot(1, "viscera-cannon")) { s ->
            foe(s).pos = Pos(14, 2); s.leadMs = 450
            s.lookListener = { l -> looks += l; s.skipDice() }
        }
        assertEquals(listOf("dice HIT", "dice HIT+INJURY", "SelfSacrifice", "strike "), r.told)
        assertEquals(listOf(RollLook(0, 1), RollLook(null, 1)), looks)
        for (v in r.dice) assertEquals(Status.ACTIVE to 0, v.models.single { it.id == 1 }.let { it.status to it.blood }, "no effect before the dice are down")
        assertEquals(450, r.strike.first.leadMs, "and back to both for the shot"); assertEquals(1, r.s.rollHistory().size)
    }

    @Test fun `a Hell Knight that misses is asked nothing`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(1, 1), fight) { it.state.models[0].sin = 1 }
        assertEquals(listOf("strike HIT"), r.told); assertEquals("MISS", r.roll.outcome)
    }

    @Test fun `with no question nothing waits`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { it.state.models[0].sin = 0 }
        assertEquals(listOf("strike HIT+INJURY"), r.told)
    }

    @Test fun `Blood Markers are spent on the injury once the hit is seen`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { it.state.models[0].sin = 0; foe(it).blood = 2 }
        assertEquals(listOf("dice HIT", "SpendOnInjury", "strike INJURY"), r.told)
    }

    @Test fun `two questions show the hit once`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { it.state.models[0].sin = 1; foe(it).blood = 2 }
        assertEquals(listOf("dice HIT", "SpendOnInjury", "CastBloodMagic", "strike INJURY"), r.told)
    }

    @Test fun `each question shows only the dice that are new (Court p12, p6)`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight) { it.state.models[0].sin = 3; suffer(it, SufferingMode.ASK) }
        assertEquals(listOf("dice HIT", "CastBloodMagic", "dice HIT+INJURY", "MortalSuffering"), r.told.take(4)); assertEquals("strike ", r.told.last())
        assertEquals(1, r.asked.last().second.rolls.size)
    }

    @Test fun `a question after the injury comes when both have been seen, over the table as it was (Black Grail p9)`() {
        val r = attack(listOf("corpse-guard+viscera-cannon"), listOf("yeoman"), listOf(5, 5, 5, 5, 5, 3, 3, 3, 3), Action.Shoot(1, "viscera-cannon")) { foe(it).pos = Pos(14, 2) }
        assertEquals(listOf("dice HIT+INJURY", "SelfSacrifice", "strike "), r.told)
        assertEquals(Status.ACTIVE, r.dice.single().models.single { it.id == 1 }.status); assertEquals(0, r.dice.single().models.single { it.id == 1 }.blood, "no effect before the dice are down")
        assertTrue(foe(r.s).blood > 0 || foe(r.s).status != Status.ACTIVE, "it had one")
        assertEquals(0, r.strike.first.waitMs, "nothing left to roll")
    }

    @Test fun `the hit is seen before a Wretched takes it, and goes into its roll (Court p29)`() {
        val r = attack(listOf("hell-knight", "wretched"), listOf("hell-knight"), listOf(4, 4), Action.Fight(0, "hellblade"), side = 1) { s ->
            val (w, k) = s.state.models.filter { it.side == 0 }.let { l -> l.single { it.def.id == "wretched" } to l.single { it.def.id == "hell-knight" } }
            k.def = k.def.copy(abilities = k.def.abilities + "meat-shield"); k.pos = Pos(6, 2); w.pos = Pos(6, 3)
            s.state.active!!.pos = Pos(5, 2); s.state.active!!.sin = 0
        }
        assertEquals(listOf("dice HIT", "MeatShield", "strike INJURY"), r.told)
        assertEquals("HIT+INJURY", labels(r.roll)); assertTrue("Wretched" in r.roll.titleText, r.roll.titleText)
    }

    @Test fun `a blast shows its hit once and asks once (Court p12)`() {
        val r = attack(listOf("hell-knight+frag-grenade"), listOf("yeoman", "yeoman"), listOf(4, 4, 4, 4), Action.Shoot(1, "frag-grenade")) {
            it.state.models[0].sin = 1; foe(it, 0).pos = Pos(10, 2); foe(it, 1).pos = Pos(11, 2)
        }
        assertEquals(1, r.told.count { "HIT" in it }, "${r.told}"); assertEquals(listOf("dice HIT", "CastBloodMagic", "strike INJURY"), r.told.take(3))
        assertEquals(1, r.told.count { it == "CastBloodMagic" })
    }

    @Test fun `with the dice animation off the hit shows at once with the question`() {
        val r = attack(listOf("hell-knight"), listOf("yeoman"), listOf(4, 4), fight, animated = false) { it.state.models[0].sin = 1 }
        assertEquals(listOf("CastBloodMagic", "strike "), r.told)
        assertEquals("HIT", labels(r.asked.single().second.rolls.single()))
    }

    @Test fun `steps already shown take no time`() {
        val b = FxTiming.sequence(listOf(RollSpan(7, listOf(2, 2), shown = 1)), 1.0).single()
        assertEquals(listOf(StepBeat(0, 0), StepBeat(0, 460)), b.steps); assertEquals(1060, b.end, "the injury is held before the blow, as after both")
        assertEquals(emptyList(), FxTiming.sequence(listOf(RollSpan(7, listOf(2, 2), shown = 2)), 1.0))
        assertNull(FxTiming.skipTo(emptyList(), 0))
    }
}
