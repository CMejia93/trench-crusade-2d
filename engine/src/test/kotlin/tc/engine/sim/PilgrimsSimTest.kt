package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SIM-2: Trench Pilgrims rules (Trench Pilgrims compendium V1.1, warband pages; Battlekit from the Rulebook V1.1). */
class PilgrimsSimTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, start: Boolean = true): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }

    // ---- batch 1: simple modifiers ----------------------------------------------------------------------------------------------------------
    @Test fun `Memento Mori - the War Prophet's first Out of Action is No Effect, the second is not`() {
        val g = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), start = false)
        val wp = g.models[0]
        g.applyHazardInjury(wp, 0, ScriptedRng(listOf(6, 6)), "falls", armour = false)
        assertEquals(Status.ACTIVE, wp.status, "the first Out of Action counts as No Effect")
        assertEquals(0, wp.blood)
        g.applyHazardInjury(wp, 0, ScriptedRng(listOf(6, 6)), "falls", armour = false)
        assertEquals(Status.OUT, wp.status, "only the first time")
    }

    @Test fun `Blessed Stigmata - each Blood Marker REGENERATE removes places a Blessing Marker`() {
        val g = game(Triple(0, m("stigmatic-nun"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), start = false)
        val nun = g.models[0]; nun.blood = 2
        g.startTurn(SeededRng(1)); g.beginActivation(nun)
        assertEquals(1, nun.blood); assertEquals(1, nun.blessing)
        val plain = game(Triple(0, m("procession-stigmatic-nun"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)), start = false)
        assertTrue("blessed-stigmata" in plain.models[0].def.abilities, "the Procession's Nun shares the rule")
    }

    @Test fun `Mad Dash - +1 DICE on the Prisoner's Dash roll`() {
        val g = game(Triple(0, m("ecclesiastic-prisoner"), p(3, 3)), Triple(0, m("stigmatic-nun"), p(3, 6)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        assertEquals(1, g.dashDice(g.models[0]))
        assertEquals(0, g.dashDice(g.models[1]))
    }

    @Test fun `Path of Righteousness - a PILGRIM dashing within 6 inches of a Castigator is not bound to the enemy`() {
        fun cells(castigatorAt: Pos): Int {
            val g = game(Triple(0, m("stigmatic-nun"), p(10, 3)), Triple(0, m("castigator"), castigatorAt), Triple(1, m("azeb-skirmisher"), p(25, 3)))
            return g.dashCells(g.models[0], 400).size
        }
        assertTrue(cells(p(10, 6)) > cells(p(1, 7)), "near the Castigator the Dash may end anywhere in reach")
    }

    @Test fun `Anti-Tank Hammer Dangerous - a successful Melee Attack places a Blood Marker on the wielder`() {
        val g = game(Triple(0, m("castigator+anti-tank-hammer"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        g.apply(Action.Fight(1, "anti-tank-hammer"), ScriptedRng(List(5) { 6 } + List(20) { 1 }))
        assertEquals(1, g.models[0].blood)
        val miss = game(Triple(0, m("castigator+anti-tank-hammer"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
        miss.apply(Action.Fight(1, "anti-tank-hammer"), ScriptedRng(List(30) { 1 }))
        assertEquals(0, miss.models[0].blood, "a failed Success Roll places none")
    }

    @Test fun `Flail Unwieldy - no +1 DICE as an Off-Hand Weapon`() {
        fun net(off: Boolean) = Resolver.resolve(data, AttackContext("castigator", "flail-scourge", "azeb-skirmisher", offHand = off, enforceLoadout = false)).spec.hitNet
        assertEquals(net(false) - 2, net(true), "-1 DICE off-hand and the +1 DICE gone")
        fun sword(off: Boolean) = Resolver.resolve(data, AttackContext("castigator", "sword-axe", "azeb-skirmisher", offHand = off, enforceLoadout = false)).spec.hitNet
        assertEquals(sword(false) - 1, sword(true))
    }

    // ---- batch 2: ACTIONs ----------------------------------------------------------------------------------------------------------------------
    @Test fun `Laying on of Hands - a Success removes 1 Blood Marker from a friend within 6 inches, a Critical Success 3`() {
        fun heal(roll: List<Int>): Int {
            val g = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(0, m("stigmatic-nun"), p(6, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
            g.models[1].blood = 4
            val a = g.legalActions().filterIsInstance<Action.Cast>().single { it.spell == "laying-on-of-hands" && it.targetId == 1 }
            g.apply(a, ScriptedRng(roll))
            return g.models[1].blood
        }
        assertEquals(3, heal(listOf(4, 4)))
        assertEquals(1, heal(listOf(6, 6)))
        assertEquals(4, heal(listOf(1, 2)))
        val far = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(0, m("stigmatic-nun"), p(12, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        far.models[1].blood = 2
        assertTrue(far.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "laying-on-of-hands" && it.targetId == 1 }, "beyond 6 inches")
    }

    @Test fun `Enforced Orthodoxy - a Success stands up every friendly Down model within 8 inches`() {
        val g = game(Triple(0, m("castigator"), p(3, 3)), Triple(0, m("stigmatic-nun"), p(6, 3)), Triple(0, m("stigmatic-nun"), p(20, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        g.models[1].status = Status.DOWN; g.models[2].status = Status.DOWN
        g.apply(Action.Cast("enforced-orthodoxy"), ScriptedRng(listOf(6, 6, 6)))
        assertEquals(Status.ACTIVE, g.models[1].status)
        assertEquals(Status.DOWN, g.models[2].status, "beyond 8 inches")
        assertEquals(1, g.actionRoll(g.models[0], Action.Cast("enforced-orthodoxy"))!!.net, "+1 DICE")
        assertTrue(g.actionRoll(g.models[0], Action.Cast("enforced-orthodoxy"))!!.risky)
    }

    @Test fun `Detonate - models within 3 inches in sight are hit, +1 INJURY DICE within 1 inch, +2 with a Minenhelm`() {
        val g = game(Triple(0, m("ecclesiastic-prisoner+martyrdom-device"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(11, 3)), Triple(1, m("azeb-skirmisher"), p(13, 3)),
            Triple(0, m("stigmatic-nun"), p(20, 3)))
        assertEquals(listOf(1 to 1, 2 to 0), g.detonateVictims(g.models[0]).map { it.first.id to it.second })
        val helm = game(Triple(0, m("ecclesiastic-prisoner+martyrdom-device+minenhelm"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(11, 3)))
        assertEquals(2, helm.detonateVictims(helm.models[0]).single().second)
        g.apply(Action.Cast("detonate"), ScriptedRng(List(40) { 6 }))
        assertEquals(Status.OUT, g.models[1].status, "hit with no Success Roll; sixes take it Out of Action")
        assertEquals(Status.ACTIVE, g.models[3].status, "out of reach")
    }

    @Test fun `Seek Martyrdom - the Prisoner rolls 4D6 added together, the device is used up`() {
        val g = game(Triple(0, m("ecclesiastic-prisoner+martyrdom-device"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.apply(Action.Cast("detonate"), ScriptedRng(List(4) { 1 }))
        val pr = g.models[0]
        assertEquals(Status.ACTIVE, pr.status, "4 on 4D6 is a Minor Hit")
        assertEquals(1, pr.blood)
        assertTrue(g.legalActions().filterIsInstance<Action.Cast>().none { it.spell == "detonate" }, "used up")
        val dead = game(Triple(0, m("ecclesiastic-prisoner+martyrdom-device"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        dead.apply(Action.Cast("detonate"), ScriptedRng(List(4) { 3 }))
        assertEquals(Status.OUT, dead.models[0].status, "12 is Out of Action")
        assertTrue("awaited-out" in dead.models[0].usedUp, "Awaited: not counted for Morale")
    }

    @Test fun `Last Act - a Prisoner with a Minenhelm is killed when its device detonates`() {
        val g = game(Triple(0, m("ecclesiastic-prisoner+martyrdom-device+minenhelm"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        g.apply(Action.Cast("detonate"), ScriptedRng(emptyList()))
        assertEquals(Status.OUT, g.models[0].status)
        assertTrue("awaited-out" in g.models[0].usedUp)
    }

    // ---- batch 3: choices ----------------------------------------------------------------------------------------------------------------------
    @Test fun `Bodyguard - the Communicant takes a hit meant for a PILGRIM within 1 inch`() {
        val g = game(Triple(1, m("azeb-skirmisher"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(12, 3)), Triple(0, m("communicant"), p(13, 3)))
        g.choosers[0] = object : BloodChooser by NoChoice { override fun bodyguard(g: GameState, target: ModelState, guard: ModelState, attacker: ModelState) = true }
        g.apply(Action.Shoot(1, "jezzail"), ScriptedRng(List(40) { 6 }))
        assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(0, g.models[1].blood, "the Pilgrim is untouched")
        assertTrue(g.models[2].status != Status.ACTIVE || g.models[2].blood > 0, "the Communicant took the Injury Roll")
    }

    @Test fun `Blessed Icon - once a game a failed Risky roll does not end the Activation`() {
        val g = game(Triple(0, m("trench-pilgrim+blessed-icon"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(6) { 1 }))
        assertFalse(g.act.ended, "the Icon keeps the Activation going")
        assertTrue("blessed-icon" in g.models[0].usedUp)
        val plain = game(Triple(0, m("trench-pilgrim"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        plain.apply(plain.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(6) { 1 }))
        assertTrue(plain.act.ended)
    }

    @Test fun `Unholy Trinket - the same Talisman as the Blessed Icon, once a game (Rulebook p 41) - RULES-23`() {
        val g = game(Triple(0, m("heretic-trooper+unholy-trinket"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        assertEquals("unholy-trinket", g.talisman(g.models[0]))
        g.apply(g.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(6) { 1 }))
        assertFalse(g.act.ended, "the Trinket keeps the Activation going")
        assertTrue("unholy-trinket" in g.models[0].usedUp)
        assertFalse("blessed-icon" in g.models[0].usedUp)
        assertTrue(g.log!!.any { "Unholy Trinket (Talisman)" in it }, "the log names the Trinket: ${g.log}")
        assertEquals("Unholy Trinket", tc.engine.play.Prompt.BlessedIcon(g.models[0], "x").item)

        val spent = game(Triple(0, m("heretic-trooper+unholy-trinket"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        spent.models[0].usedUp += "unholy-trinket"
        spent.apply(spent.legalActions().filterIsInstance<Action.Dash>().first(), ScriptedRng(List(6) { 1 }))
        assertTrue(spent.act.ended, "once a game")
        val w = tc.engine.roster.Rosters.validate(data, tc.engine.roster.Roster("t", mapOf("heretic-trooper+unholy-trinket" to 1), 700)).map { it.text }
        assertTrue(w.none { "Trinket" in it }, "no warning in the Builder: $w")
    }

    @Test fun `Whip of God - the Castigator may strike a friend within 1 inch, and a friend taken Out adds a die to the next Morale Check`() {
        val g = game(Triple(0, m("castigator+trench-club"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(4, 3)), Triple(1, m("azeb-skirmisher"), p(28, 6)))
        val fight = g.legalActions().filterIsInstance<Action.Fight>().single { it.targetId == 1 }
        val before = g.moraleDice(0)
        g.apply(fight, ScriptedRng(List(40) { 6 }))
        assertEquals(Status.OUT, g.models[1].status)
        assertEquals(1, g.whipDice[0]); assertEquals(before + 1, g.moraleDice(0))
    }

    // ---- batches 4-5: Loudspeakers, Overcharge -----------------------------------------------------------------------------------------------------
    @Test fun `Loudspeakers - friends within 8 inches surge up to 3 inches toward the nearest enemy they see, ending within 1 inch counts as charging`() {
        val g = game(Triple(0, m("war-prophet"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(5, 3)), Triple(0, m("trench-pilgrim"), p(6, 5)), Triple(1, m("azeb-skirmisher"), p(20, 3)), Triple(1, m("azeb-skirmisher"), p(10, 5)))
        assertEquals(2, g.actionRoll(g.models[0], Action.Cast("loudspeakers"))!!.net)
        g.apply(Action.Cast("loudspeakers"), ScriptedRng(List(10) { 6 }))
        assertEquals(8, g.models[1].pos.x, "3 inches toward the nearest enemy it sees (the one at 10,5)")
        assertTrue(g.near(g.models[2], g.models[4]), "within 1 inch of the enemy")
        assertTrue(g.models[2].chargedThisTurn, "counts as charging")
        assertFalse(g.models[1].chargedThisTurn)
    }

    @Test fun `Punt Gun Overcharge - needs STRONG or a friend in contact, gains BLAST 3, then a Blood Marker and the Activation ends`() {
        val alone = game(Triple(0, m("trench-pilgrim+punt-gun"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(10, 3)))
        assertTrue(alone.legalActions().filterIsInstance<Action.Shoot>().none { it.mode == "overcharge" })
        val g = game(Triple(0, m("trench-pilgrim+punt-gun"), p(3, 3)), Triple(0, m("trench-pilgrim"), p(3, 4)), Triple(1, m("azeb-skirmisher"), p(10, 3)), Triple(1, m("azeb-skirmisher"), p(11, 4)))
        val oc = g.legalActions().filterIsInstance<Action.Shoot>().single { it.mode == "overcharge" && it.targetId == 2 }
        assertEquals(3, g.blastRadius(overcharged(g.data.weapon("punt-gun"))))
        g.apply(oc, ScriptedRng(List(60) { 6 }))
        assertEquals(1, g.models[0].blood)
        assertTrue(g.act.ended)
        assertTrue(g.models[3].status != Status.ACTIVE || g.models[3].blood > 0, "the blast caught the second enemy")
    }

    // RULES-25: Trench Pilgrims p.7 (Overcharge), p.16 (the Shrine's Punt Gun has the same rule; the Shrine is STRONG)
    @Test fun `Punt Gun Overcharge - a lone Anchorite Shrine may, then takes a Blood Marker and its Activation ends`() {
        val g = game(Triple(0, m("anchorite-shrine+anchorite-armoury+anchorite-punt-gun"), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(10, 3)))
        val oc = g.legalActions().filterIsInstance<Action.Shoot>().single { it.mode == "overcharge" }
        g.apply(oc, ScriptedRng(List(60) { 6 }))
        assertEquals(1, g.models[0].blood)
        assertTrue(g.act.ended)
        assertFalse("UNMODELED" in data.weapon("anchorite-punt-gun").tags)
    }

    @Test fun `the simulated rules are no longer flagged as not simulated`() {
        for (id in listOf("memento-mori", "path-of-righteousness", "blessed-stigmata", "mad-dash", "laying-on-of-hands", "enforced-orthodoxy", "awaited", "martyrdom-device", "minenhelm", "bodyguard", "whip-of-god", "blessed-icon", "loudspeakers")) assertFalse("UNMODELED" in data.rule(id).tags, id)
        for (id in listOf("anti-tank-hammer", "flail-scourge", "punt-gun")) assertFalse("UNMODELED" in data.weapon(id).tags, id)
    }

    @Test fun `Agile and Mad Dash - +1 DICE on a Dash for the Stigmatic Nun and the Ecclesiastic Prisoner`() {
        val g = game(Triple(0, m("stigmatic-nun"), p(3, 3)), Triple(0, m("ecclesiastic-prisoner"), p(5, 3)), Triple(0, m("trench-pilgrim"), p(7, 3)), Triple(1, m("azeb-skirmisher"), p(25, 3)))
        val (nun, prisoner, pilgrim) = g.models
        assertEquals(1, g.agile(nun)); assertEquals(0, g.agile(pilgrim))
        assertEquals(1, g.dashDice(prisoner)); assertEquals(0, g.dashDice(pilgrim))
    }

    @Test fun `Feeble Flailing - a Melee Attack at -1 DICE, which Minenhelm Slam takes away`() {
        fun net(att: String) = Resolver.resolve(data, AttackContext(att, "feeble-flailing-attack", "azeb-skirmisher", enforceLoadout = false)).spec.hitNet
        val bare = net("ecclesiastic-prisoner+martyrdom-device")
        assertEquals((data.model("ecclesiastic-prisoner").melee ?: 0) - 1, bare)
        assertEquals(bare + 1, net("ecclesiastic-prisoner+martyrdom-device+minenhelm"))
    }

    @Test fun `Punishing Millstones - +1 INJURY DICE on a Down target, +2 with a Blessed Millstone`() {
        fun dice(att: String, down: Boolean): Int {
            val g = game(Triple(0, m(att), p(3, 3)), Triple(1, m("azeb-skirmisher"), p(4, 3)))
            if (down) g.models[1].status = Status.DOWN
            return Resolver.resolve(data, g.attackContext(g.models[0], data.weapon("sword-axe"), g.models[1])).spec.injDice
        }
        fun extra(att: String) = dice(att, true) - dice(att, false)
        val usual = extra("trench-pilgrim+sword-axe")
        assertEquals(usual + 1, extra("leper-knight+sword-axe"))
        assertEquals(usual + 2, extra("leper-pilgrim+sword-axe+blessed-millstone"))
    }
}
