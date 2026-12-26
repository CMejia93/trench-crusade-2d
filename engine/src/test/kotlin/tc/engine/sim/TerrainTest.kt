package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TerrainTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun board(w: Int = 14, h: Int = 5, terrain: Map<Pos, Terrain> = emptyMap(), heights: Map<Pos, Int> = emptyMap()): Board =
        Board(w, h, List(w * h) { terrain[p(it % w, it / w)] ?: Terrain.OPEN }, List(w * h) { heights[p(it % w, it / w)] ?: 0 })

    private fun game(b: Board, vararg ms: Triple<Int, String, Pos>, sc: Scenario = Scenario.SKIRMISH): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, cache, scenario = sc)
    }

    private fun GameState.begin(i: Int = 0): GameState { startTurn(SeededRng(1)); beginActivation(models[i]); return this }

    // ---------- difficult ground ----------
    @Test
    fun `difficult ground costs double movement`() {
        val terr = (3..12).flatMap { x -> (0..4).map { y -> p(x, y) to Terrain.DIFFICULT } }.toMap()
        val g = game(board(terrain = terr), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(13, 0))).begin()
        val m = g.models[0]
        val cells = g.moveCells(m, m.def.move)
        // an open row 2 cells away would let a move-6 model reach x=8; difficult ground halves that
        assertTrue(p(2 + m.def.move / 2, 2) in cells)
        assertTrue(cells.none { it.x > 2 + m.def.move / 2 })
    }

    // ---------- climbing ----------
    private fun ledge() = board(heights = (5..9).flatMap { x -> (0..4).map { y -> p(x, y) to 3 } }.toMap())

    @Test
    fun `climbing a 3 inch ledge costs 3 movement and needs a risky roll`() {
        val g = game(ledge(), Triple(0, "janissary", p(4, 2)), Triple(1, "azeb-skirmisher", p(13, 0))).begin()
        val m = g.models[0]
        assertTrue(p(5, 2) in g.moveCells(m, m.def.move))
        val plan = g.movePlan(m, p(5, 2))!!
        assertEquals(3, plan.cost)
        assertEquals(listOf(p(4, 2) to p(5, 2)), g.planHazards(m, plan))
        assertFalse(p(5, 2) in g.moveCells(m, 2), "climbing 3 inches with 2 movement")
    }

    @Test
    fun `a failed climb stops the model and ends its activation`() {
        val g = game(ledge(), Triple(0, "janissary", p(4, 2)), Triple(1, "azeb-skirmisher", p(13, 0))).begin()
        g.apply(Action.Move(p(5, 2)), ScriptedRng(listOf(1, 1)))
        assertEquals(p(4, 2), g.models[0].pos)
        assertTrue(g.act.ended)
    }

    @Test
    fun `a successful climb puts the model on the ledge`() {
        val g = game(ledge(), Triple(0, "janissary", p(4, 2)), Triple(1, "azeb-skirmisher", p(13, 0))).begin()
        g.apply(Action.Move(p(5, 2)), ScriptedRng(listOf(4, 4)))
        assertEquals(p(5, 2), g.models[0].pos)
        assertFalse(g.act.ended)
    }

    // ---------- falling ----------
    @Test
    fun `jumping down 3 inches or more takes a falling injury roll`() {
        val g = game(ledge(), Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "janissary", p(13, 0))).begin()
        val rng = CountingRng(ScriptedRng(List(10) { 1 }))
        g.apply(Action.Move(p(4, 2)), rng)
        assertEquals(p(4, 2), g.models[0].pos)
        assertEquals(3, rng.n, "2 injury dice + 1 for the 3 inch fall")
        assertEquals(Status.ACTIVE, g.models[0].status)
    }

    @Test
    fun `a six inch fall rolls two extra injury dice and can put a model out of action`() {
        val hs = (5..9).flatMap { x -> (0..4).map { y -> p(x, y) to 6 } }.toMap()
        val g = game(board(heights = hs), Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "janissary", p(13, 0))).begin()
        val rng = CountingRng(ScriptedRng(List(10) { 6 }))
        g.apply(Action.Move(p(4, 2)), rng)
        assertEquals(4, rng.n)
        assertFalse(g.models[0].alive)
        assertEquals(emptyList(), g.invariantViolations())
    }

    @Test
    fun `a drop of less than 3 inches is free`() {
        val hs = (5..9).flatMap { x -> (0..4).map { y -> p(x, y) to 2 } }.toMap()
        val g = game(board(heights = hs), Triple(0, "azeb-skirmisher", p(5, 2)), Triple(1, "janissary", p(13, 0))).begin()
        val rng = CountingRng(ScriptedRng(List(10) { 1 }))
        g.apply(Action.Move(p(4, 2)), rng)
        assertEquals(0, rng.n)
    }

    // ---------- dangerous terrain ----------
    @Test
    fun `dangerous terrain takes one risky roll per move, not one per cell`() {
        val terr = (4..5).flatMap { x -> (0..4).map { y -> p(x, y) to Terrain.DANGEROUS } }.toMap()
        val g = game(board(terrain = terr), Triple(0, "janissary", p(3, 2)), Triple(1, "azeb-skirmisher", p(13, 0))).begin()
        val rng = CountingRng(ScriptedRng(listOf(4, 4, 6, 6, 6, 6)))
        g.apply(Action.Move(p(6, 2)), rng)
        assertEquals(2, rng.n, "one 2d6 success roll")
        assertEquals(p(6, 2), g.models[0].pos)
    }

    @Test
    fun `failing in dangerous terrain injures the model and ends its activation`() {
        val terr = (0..4).associate { y -> p(4, y) to Terrain.DANGEROUS }
        val g = game(board(terrain = terr), Triple(0, "azeb-skirmisher", p(3, 2)), Triple(1, "janissary", p(13, 0))).begin()
        g.apply(Action.Move(p(6, 2)), ScriptedRng(listOf(1, 1, 6, 6)))   // fail the roll, then roll a high injury
        assertEquals(4, g.models[0].pos.x)   // stopped in the wire
        assertTrue(g.act.ended)
        assertFalse(g.models[0].alive)
    }

    @Test
    fun `activating a model standing in dangerous terrain needs a risky roll`() {
        val terr = mapOf(p(3, 2) to Terrain.DANGEROUS)
        val g = game(board(terrain = terr), Triple(0, "azeb-skirmisher", p(3, 2)), Triple(1, "janissary", p(13, 0)))
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], ScriptedRng(listOf(1, 1, 1, 1)))
        assertTrue(g.act.ended)
    }

    // ---------- risk it all, downed models ----------
    private fun riskyLedge(): Board {
        val hs = (5..9).flatMap { x -> (0..4).map { y -> p(x, y) to 3 } }.toMap()
        val terr = (0..4).associate { y -> p(6, y) to Terrain.DANGEROUS }
        return board(heights = hs, terrain = terr)
    }

    @Test
    fun `two successful risky rolls in one activation complete risk it all`() {
        val g = game(riskyLedge(), Triple(0, "janissary", p(4, 2)), Triple(1, "azeb-skirmisher", p(13, 0)), sc = Scenario.IX).begin()
        g.apply(Action.Move(p(7, 2)), ScriptedRng(listOf(4, 4, 4, 4)))    // the climb, then the wire
        assertEquals(p(7, 2), g.models[0].pos)
        assertTrue("Risk It All" in g.deeds[0])
        assertNotNull(g.deedBy[0]["Risk It All"])
    }

    @Test
    fun `one risky roll is not enough for risk it all`() {
        val g = game(ledge(), Triple(0, "janissary", p(4, 2)), Triple(1, "azeb-skirmisher", p(13, 0)), sc = Scenario.IX).begin()
        g.apply(Action.Move(p(6, 2)), ScriptedRng(listOf(4, 4)))
        assertFalse("Risk It All" in g.deeds[0])
    }

    @Test
    fun `a model that ends up Down ends its activation`() {
        val terr = (0..4).associate { y -> p(4, y) to Terrain.DANGEROUS }
        val g = game(board(terrain = terr), Triple(0, "azeb-skirmisher", p(3, 2)), Triple(1, "janissary", p(13, 0))).begin()
        g.apply(Action.Move(p(6, 2)), ScriptedRng(listOf(1, 1, 4, 4)))     // fail, injury of 8 = Down
        assertEquals(Status.DOWN, g.models[0].status)
        assertTrue(g.act.ended)
        assertEquals(listOf<Action>(Action.End), g.legalActions())
    }

    // ---------- diving charge ----------
    private fun cliff() = board(heights = (0..4).map { y -> p(2, y) to 3 }.toMap() + (0..4).map { y -> p(1, y) to 3 } + (0..4).map { y -> p(0, y) to 3 })

    @Test
    fun `diving charge is legal only when the last step drops 3 inches next to the target`() {
        val g = game(cliff(), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(4, 2))).begin()
        val legal = g.legalActions()
        assertTrue(Action.Charge(1, dive = true) in legal)
        val flat = game(board(), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(5, 2))).begin()
        assertTrue(flat.legalActions().none { it is Action.Charge && it.dive })
    }

    @Test
    fun `a successful diving charge adds a die to the next melee attack and is cleared after it`() {
        val g = game(cliff(), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(4, 2))).begin()
        g.apply(Action.Charge(1, dive = true), ScriptedRng(listOf(6, 4, 4)))   // charge bonus, then the risky roll
        assertTrue(g.models[0].divingBonus)
        val w = g.meleeWeapons(g.models[0]).first()
        val plain = cache.get(g.attackContext(g.models[0], w, g.models[1], dive = false)).first.spec.hitNet
        val diving = cache.get(g.attackContext(g.models[0], w, g.models[1])).first.spec.hitNet
        assertEquals(plain + 1, diving)
        g.apply(Action.Fight(1, w.id), ScriptedRng(List(12) { 1 }))
        assertFalse(g.models[0].divingBonus)
    }

    @Test
    fun `a failed diving charge takes the model Down and rolls a falling injury`() {
        val g = game(cliff(), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(4, 2))).begin()
        val rng = CountingRng(ScriptedRng(listOf(6, 1, 1) + List(6) { 1 }))
        g.apply(Action.Charge(1, dive = true), rng)
        assertEquals(Status.DOWN, g.models[0].status)
        assertTrue(g.act.ended)
        assertFalse(g.models[0].divingBonus)
    }

    @Test
    fun `death from above needs an out of action with the diving charge die`() {
        val g = game(cliff(), Triple(0, "janissary", p(2, 2)), Triple(1, "azeb-skirmisher", p(4, 2)), sc = Scenario.IX).begin()
        g.apply(Action.Charge(1, dive = true), ScriptedRng(listOf(6, 4, 4)))
        val w = g.meleeWeapons(g.models[0]).first()
        g.apply(Action.Fight(1, w.id), ScriptedRng(List(12) { 6 }))
        assertFalse(g.models[1].alive)
        assertTrue("Death From Above" in g.deeds[0])
    }

    @Test
    fun `the resolver gives a diving charge exactly one extra to-hit die`() {
        val base = AttackContext("janissary", g0w(), "azeb-skirmisher")
        val a = Resolver.resolve(data, base).spec.hitNet
        val b = Resolver.resolve(data, base.copy(divingCharge = true)).spec.hitNet
        assertEquals(a + 1, b)
    }
    private fun g0w() = data.model("janissary").weapons.first { data.weapon(it).kind == tc.engine.data.WeaponKind.MELEE }

    // ---------- trench raider ----------
    @Test
    fun `scenario IX trenches are 6 to 12 inches long and each side can only raid the ones near the enemy zone`() {
        // SCENARIOS-21: the Canal Docks: three zone-trench runs a side, and the canal down the middle in three 12" lengths, too far from either zone to raid
        val b = Scenario.IX.board()
        assertEquals(9, b.trenchSections.size)
        assertTrue(b.trenchSections.all { it.size in 6..12 && it.all { c -> b.at(c) == Terrain.TRENCH } })
        val g = game(b, Triple(0, "janissary", p(1, 1)), Triple(1, "azeb-skirmisher", p(38, 12)), sc = Scenario.IX)  // side A on the left
        assertEquals(3, g.raidSections(0).size)
        assertEquals(3, g.raidSections(1).size)
        assertTrue(g.raidSections(0).all { sec -> sec.all { it.x > b.width / 2 } })    // A raids the right-hand trenches
        assertTrue(g.raidSections(1).all { sec -> sec.all { it.x < b.width / 2 } })
    }

    @Test
    fun `holding an enemy-side trench with nobody next to it completes trench raider`() {
        val b = Scenario.IX.board()
        val g = game(b, Triple(0, "janissary", p(1, 1)), Triple(1, "azeb-skirmisher", p(38, 12)), sc = Scenario.IX)
        val sec = g.raidSections(0).first()
        g.models[0].pos = sec[2]
        g.checkTrenchRaid()
        assertTrue("Trench Raider" in g.deeds[0])
        assertNull(g.deedBy[0]["Trench Raider"], "the warband's deed, no model's")
        assertFalse("Trench Raider" in g.deeds[1])
    }

    @Test
    fun `an enemy within an inch contests the trench`() {
        val b = Scenario.IX.board()
        val g = game(b, Triple(0, "janissary", p(1, 1)), Triple(1, "azeb-skirmisher", p(38, 12)), sc = Scenario.IX)
        val sec = g.raidSections(0).first()
        g.models[0].pos = sec[2]
        g.models[1].pos = Pos(sec[3].x, sec[3].y + 1)
        g.checkTrenchRaid()
        assertFalse("Trench Raider" in g.deeds[0])
    }

    // ---------- boards ----------
    @Test
    fun `scenario boards made of twins are symmetric, all are legal and the objectives are on open ground`() {
        for (sc in listOf(Scenario.I, Scenario.IX, Scenario.XII)) {
            val b = sc.board()
            if (Maps.byId(sc.mapId!!)!!.mirror) for (x in 0 until b.width) for (y in 0 until b.height) {
                val q = p(b.width - 1 - x, b.height - 1 - y)
                assertEquals(b.at(p(x, y)), b.at(q), "${sc.id} terrain $x,$y")
                assertEquals(b.heightAt(p(x, y)), b.heightAt(q), "${sc.id} height $x,$y")
            }
            for (o in sc.objectives) assertTrue(b.passable(o) && b.at(o) != Terrain.DANGEROUS, "${sc.id} objective $o")
            // SCENARIOS-5: terrain may stand in the 6" zones (Rulebook p.77); half of each zone at least stays clear flat ground
            // SCENARIOS-11: the zone lies inside the rim, and the zone trench's corridor and bank are set-up ground
            assertTrue((b.fieldLeft until b.fieldLeft + b.zoneDepth).sumOf { x -> (0 until b.height).count { y -> b.at(p(x, y)) == Terrain.OPEN && b.heightAt(p(x, y)) == 0 || Maps.isZoneTrench(b.featureAt(p(x, y))) } } * 2 >= b.zoneDepth * b.height, "${sc.id} zone room")
        }
        assertEquals(2, Board.fields().let { b -> (0 until b.width).count { b.heightAt(p(it, 6)) == 3 } } / 2)
    }

    @org.junit.jupiter.api.Tag("slow")
    @Test
    fun `games on the scenario boards keep their invariants and sometimes use terrain deeds`() {
        val a = Warband("a", listOf("yuzbasi", "janissary", "janissary", "azeb-skirmisher"))
        val b = Warband("b", listOf("brazen-bull", "azeb-skirmisher", "azeb-flamer", "lion-of-jabir"))
        var raids = 0
        for (sc in listOf(Scenario.I, Scenario.IX, Scenario.XII)) repeat(80) { i ->
            val rng = SeededRng(11L * 1_000_003 + i)
            val g = Simulator.newGame(data, cache, a, b, i % 2 == 0, rng, scenario = sc)
            Game(g, arrayOf(HeuristicAi(Personality.BALANCED), HeuristicAi(Personality.BALANCED))).play(rng) { s -> assertEquals(emptyList(), s.invariantViolations()) }
            if ("Trench Raider" in g.deeds[0] || "Trench Raider" in g.deeds[1]) raids++
        }
        assertTrue(raids > 0, "AI never captured a trench in 80 Scenario IX games")
    }
}
