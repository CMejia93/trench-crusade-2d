package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-34: the Trench Companion (Rulebook p.74), a second model that hangs on a piece of Battlekit. */
class CompanionTest {
    private val data = TestShared.data
    private val foes = Warband("b", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher"))
    private fun undeployed(vararg a: String, b: Warband = foes) = Simulator.newGameUndeployed(data, TestShared.cache, Warband("a", a.toList()), b, true, Scenario.I, ArrayList())
    private fun beast(owner: String, vararg bought: String) = data.model((listOf(GameData.COMPANION, "of:$owner") + bought).joinToString("+"))
    private fun field(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice): GameState {
        val g = GameState(data, Board(40, 16, List(640) { Terrain.OPEN }), ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }

    @Test fun `the animal is a model of its own with its profile and its owner's Faction Keyword (Rulebook p74)`() {
        val g = undeployed("lieutenant+trench-companion", "yeoman")
        assertEquals(3, g.models.count { it.side == 0 })
        val c = g.models.first { isCompanion(it) }
        with(c.def) { assertEquals(listOf<Any?>(8, 0, null, 0, 25, "Trench Companion", "New Antioch"), listOf(move, melee, ranged, armour, baseMm, name, faction)) }
        assertTrue("NEW ANTIOCH" in c.def.keywords && "ELITE" !in c.def.keywords && "agile" in c.def.abilities)
        assertEquals(1, g.meleeWeapons(c).size); assertEquals(1, g.agile(c))
        assertEquals(g.models[0], g.ownerOf(c)); assertEquals(c, g.companionOf(g.models[0]))
        assertEquals("THE COURT", beast("praetor").keywords.single { it != "UNPROMOTABLE" })
        assertEquals(2, undeployed("lieutenant", "yeoman").models.count { it.side == 0 }, "nobody without the item has one")
    }

    @Test fun `its Glory Points are lost with the animal, not with its owner (Rulebook p74)`() {
        val plain = undeployed("lieutenant", "yeoman"); val g = undeployed("lieutenant+trench-companion+companion-fireteam+companion-guardian", "yeoman")
        val c = g.models.first { isCompanion(it) }
        assertEquals(3, g.gloryOf(c)); assertEquals(0, g.cost(c))
        assertEquals(plain.gloryOf(plain.models[0]), g.gloryOf(g.models[0])); assertEquals(plain.cost(plain.models[0]), g.cost(g.models[0]))
        val w = Warband("a", listOf("lieutenant+trench-companion")); assertEquals(w.withCompanion(data), w.withCompanion(data).withCompanion(data))
    }

    @Test fun `it does not count for Morale Checks, neither lost nor in the warband (Rulebook p74)`() {
        val g = undeployed("lieutenant+trench-companion", "yeoman")
        assertEquals(2, g.rosterSize[0])
        g.models.first { isCompanion(it) }.status = Status.OUT
        assertEquals(0, g.lostForMorale(0))
        g.models[1].status = Status.DOWN
        assertEquals(1, g.lostForMorale(0))
    }

    @Test fun `it is deployed immediately after its owner (Rulebook p74)`() {
        for (seed in 1L..6L) {
            val g = undeployed("yeoman", "lieutenant+trench-companion", "yeoman")
            Deployment.run(g, SeededRng(seed), humanSide = null) { error("no human") }
            val order = g.deployedModels
            assertEquals(g.models[1], order[order.indexOfFirst { isCompanion(it) } - 1], "seed $seed")
            assertEquals(emptyList(), g.invariantViolations())
        }
        // a player is offered the animal alone, right after its owner
        val g = undeployed("yeoman", "lieutenant+trench-companion", "yeoman"); val asked = ArrayList<List<String>>()
        Deployment.run(g, SeededRng(2), humanSide = 0) { left ->
            asked += left.map { it.def.id }
            val m = left.firstOrNull { it.def.id == "lieutenant" } ?: left.first()
            DeployChoice.Place(m, Deployment.allowedCells(g, m).first())
        }
        assertEquals(listOf(listOf("yeoman", "lieutenant", "yeoman"), listOf(GameData.COMPANION), listOf("yeoman", "yeoman"), listOf("yeoman")), asked)
    }

    @Test fun `Guardian - no enemy uses INFILTRATOR within 12 inches of it (Rulebook p74)`() {
        fun cells(key: String): Pair<GameState, Set<Pos>> {
            val g = GameState(data, Board(48, 30, List(48 * 30) { if (it % 48 == 30 && it / 48 in 5..25) Terrain.WALL else Terrain.OPEN }), listOf(ModelState(0, 0, 0, data.model(key), Pos(24, 15)), ModelState(1, 1, 0, data.model("yeoman+trench-mole"), Pos(-1, -1))), 5, TestShared.cache, ArrayList())
            g.deployedModels += g.models[0]; g.models[0].status = Status.DOWN
            return g to Deployment.allowedCells(g, g.models[1])
        }
        val (g, guarded) = cells("companion-beast+of:lieutenant+companion-guardian"); val zone = Deployment.zoneCells(g, 1).toSet()
        assertTrue(guarded.filter { it !in zone }.also { assertTrue(it.isNotEmpty()) }.all { g.gapIn(g.models[1], it, g.models[0], g.models[0].pos) > 12 })
        val open = cells("companion-beast+of:lieutenant").let { (h, c) -> c.filter { it !in zone && h.gapIn(h.models[1], it, h.models[0], h.models[0].pos) <= 12 } }
        assertTrue(open.isNotEmpty(), "without Guardian only 8 inches are kept")
    }

    @Test fun `Hellbeast - NEGATE FIRE and +1 DICE with FIRE, or GAS for the Black Grail (Rulebook p74)`() {
        val fire = beast("praetor", "companion-hellbeast"); val gas = beast("plague-knight", "companion-hellbeast-gas")
        assertTrue("NEGATE FIRE" in fire.keywords && "NEGATE FIRE" in gas.keywords)
        assertEquals(listOf("FIRE", "GAS"), listOf(fire, gas).map { d -> data.weaponsOf(d).single().tags.first { it == "FIRE" || it == "GAS" } })
        fun dice(key: String) = field(Triple(0, key, Pos(5, 5)), Triple(1, "yeoman", Pos(6, 5))).let { g -> g.attackContext(g.models[0], g.meleeWeapons(g.models[0]).single(), g.models[1]).let { TestShared.cache.get(it).first.spec.hitNet } }
        assertEquals(dice("companion-beast+of:praetor") + 1, dice(fire.key))
    }

    @Test fun `Martyrdom Companion - it can Detonate a Martyrdom Device (Rulebook p74)`() {
        val g = field(Triple(0, beast("trench-pilgrim", "companion-martyrdom").key, Pos(5, 5)), Triple(1, "yeoman", Pos(6, 5)))
        assertTrue(Action.Cast("detonate", -1, 0) in g.legalActions())
    }

    @Test fun `Mercy Companion - it treats, and drags a Down friend along with a Move of half its Movement (Rulebook p74)`() {
        val dog = beast("lieutenant", "companion-mercy").key
        val pick = object : BloodChooser by NoChoice { override fun chooseCell(g: GameState, card: CellCard): Pos = card.options.minWith(compareBy({ it.x }, { Math.abs(it.y - 5) })) }
        val g = field(Triple(0, dog, Pos(10, 5)), Triple(0, "yeoman", Pos(11, 5)), Triple(1, "yeoman", Pos(18, 5)), chooser = pick)
        val f = g.models[1]
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "drag" }, "the friend stands")
        f.status = Status.DOWN
        assertTrue(Action.Cast("treat", 1, 0, "stand") in g.legalActions())
        assertTrue(Action.Cast("drag", 1, 0) in g.legalActions())
        g.apply(Action.Cast("drag", 1, 0), ScriptedRng(emptyList()))
        assertEquals(Pos(6, 5), g.models[0].pos, "4 inches"); assertEquals(1, cheb(f.pos, g.models[0].pos)); assertEquals(Status.DOWN, f.status)
        assertTrue(g.legalActions().none { it is Action.Move || it is Action.Charge || (it is Action.Cast && it.spell == "drag") }, "it was its Move")
        // an enemy within 1" of the friend forbids it
        val h = field(Triple(0, dog, Pos(10, 5)), Triple(0, "yeoman", Pos(11, 5)), Triple(1, "yeoman", Pos(12, 5)))
        h.models[1].status = Status.DOWN
        assertTrue(h.legalActions().none { it is Action.Cast && it.spell == "drag" })
    }

    @Test fun `Fireteam with its owner - both can be Activated at once (Rulebook p74)`() {
        val g = undeployed("lieutenant+trench-companion+companion-fireteam", "yeoman")
        val c = g.models.first { isCompanion(it) }
        assertEquals("COMPANION", g.fireteamOf(c)); assertEquals("COMPANION", g.fireteamOf(g.models[0]))
        assertEquals(null, undeployed("lieutenant+trench-companion").let { it.fireteamOf(it.models[0]) })
    }

    @Test fun `the Builder sells the options with the animal, one ability, and to the right factions (Rulebook p74)`() {
        fun errs(variant: String?, vararg m: String) = Rosters.validate(data, Roster("t", m.associateWith { 1 }, 1000, variant, 30)).filter { it.severity == Severity.ERROR && !it.budget }.map { it.text }
        fun about(l: List<String>) = l.filter { "ompanion" in it || "Hellbeast" in it || "Guardian" in it }
        assertEquals(emptyList(), about(errs(null, "lieutenant+trench-companion+companion-fireteam+companion-mercy")))
        assertTrue(about(errs(null, "lieutenant+companion-guardian")).isNotEmpty(), "needs the animal")
        assertTrue(about(errs(null, "lieutenant+trench-companion+companion-guardian+companion-mercy")).isNotEmpty(), "one ability")
        assertTrue(about(errs(null, "praetor+trench-companion+companion-guardian")).isNotEmpty(), "not THE COURT")
        assertEquals(emptyList(), about(errs(null, "praetor+trench-companion+companion-hellbeast")))
        assertEquals(emptyList(), about(errs(null, "heretic-priest+trench-companion+companion-hellbeast")))
        assertTrue(about(errs(null, "heretic-priest+trench-companion+companion-hellbeast-gas")).isNotEmpty())
        assertEquals(emptyList(), about(errs("avarice", "heretic-priest+trench-companion+companion-hellbeast-gas")))
        assertTrue(about(errs("avarice", "heretic-priest+trench-companion+companion-hellbeast")).isNotEmpty())
        assertTrue(errs(null, "lieutenant+trench-companion+companion-fireteam+fireteam-a", "yeoman+fireteam-a").any { "Fireteam" in it })
    }

    @Test fun `whole games with an animal on each side keep the rules`() {
        val a = Warband("a", listOf("lieutenant+trench-companion+companion-mercy+companion-fireteam", "yeoman", "yeoman", "yeoman"))
        val b = Warband("b", listOf("praetor+trench-companion+companion-hellbeast", "hell-knight", "wretched", "wretched"))
        var acted = 0
        for (i in 0 until 6) Simulator.playOne(data, TestShared.cache, a, b, 7, i, afterAction = { g -> assertEquals(emptyList(), g.invariantViolations()); if (g.active?.let { isCompanion(it) } == true) acted++ }).also { r ->
            assertEquals(5, r.outOfAction[0].size)
        }
        assertTrue(acted > 6, "$acted")
        assertEquals(5, Simulator.runBatch(data, a, b, 2).slotKills[0].size)
    }
}
