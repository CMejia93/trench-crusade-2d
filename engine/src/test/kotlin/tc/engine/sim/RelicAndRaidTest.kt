package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.play.net.ScenarioDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SCENARIOS-23: the rules of III Relic Hunt (Rulebook V1.1 p.81) and VII Supply Raid (p.89-90), one test for each. */
class RelicAndRaidTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private val soldier = "azeb-skirmisher"
    private val gunner = "azeb-skirmisher+machine-gun"

    /** An open board of the book's size: rim 2, 6" zones, parapets of 2". */
    private fun open() = Maps.board(MapLayout("bare", "Bare", 36, 36, emptyList(), zone = 6))

    private fun game(sc: Scenario, vararg ms: Triple<Int, String, Pos>, turns: Int = sc.turns, attacker: Int = 0, caches: List<Pos> = emptyList(), board: Board = open()): GameState {
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, board, models, turns, cache, scenario = sc)
        if (sc.rules.force.roles) g.scene.attacker = attacker
        g.placeRelics()
        caches.forEachIndexed { i, c -> g.scene.markers += g.sceneMarker(SceneMarkerKind.CACHE, i + 1, Pt.centreOf(c)) }
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        for (m in models) m.toughUsed = true
        return g
    }
    private val sixes get() = ScriptedRng(List(200) { 6 })
    private val ones get() = ScriptedRng(List(200) { 1 })
    private fun relic(g: GameState, n: Int) = g.scene.markers.first { it.number == n }
    private fun GameState.claims() = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == CLAIM_RELIC }
    private fun GameState.raids() = legalActions().filterIsInstance<Action.Cast>().filter { it.spell == DESTROY_CACHE }
    private fun GameState.strike(a: Int = 0, t: Int = 1) { val m = models[a]; resolveAttack(m, meleeWeapons(m).first(), models[t], sixes) }
    private val far = Pos(38, 1)
    /** Cells of the open board beside its Reliquaries 1 (12,6), 5 (18,15) and 6 (18,21). */
    private val at1 = Pos(16, 6); private val at5 = Pos(22, 15); private val at6 = Pos(22, 21)

    // ---------- III ----------

    @Test fun `III - on its own table a 40 mm base walks from both zones to within 1 inch of every Reliquary (p81)`() {
        val own = Scenario.III.board(); val r = Scenario.III.rules
        for (mm in listOf(25, 32, 40, 50, 60)) assertEquals(emptySet(), relicsOutOfReach(own, r, mm), "$mm mm")
        // the Burnt Convoy, where III was played before: a gap 1" wide against a 4" wall
        val convoy = Maps.board(Maps.byId("burnt-convoy")!!)
        assertEquals(emptySet(), relicsOutOfReach(convoy, r, 25)); assertEquals(setOf(5, 6), relicsOutOfReach(convoy, r, 40))
        // and in the game: on some spot by each Reliquary such a model has the ACTION
        r.relics.forEachIndexed { i, _ ->
            val g = game(Scenario.III, Triple(0, "mech-infantry", Pos(5, 1)), Triple(1, soldier, far), board = own); val m = g.models[0]; assertEquals(40, m.def.baseMm)
            val k = g.scene.markers[i]; val map = own.clearanceFor(40)
            assertTrue((-3..3).flatMap { x -> (-3..3).map { Pos(k.at.cell.x + x, k.at.cell.y + it) } }.filter { map.stopsIn(it) }.any { m.pos = it; g.claims().any { a -> a.cmd == "$i" } }, "Reliquary ${i + 1}")
        }
    }

    @Test fun `III - no wall, prop or trench of its own table lies within 2 inches of a Reliquary`() {
        val b = Scenario.III.board()
        for (r in Scenario.III.rules.relics) { val at = relicPoint(b, r).cell
            for (x in at.x - 2..at.x + 1) for (y in at.y - 2..at.y + 1) Pos(x, y).let { assertTrue(b.at(it) == Terrain.OPEN && b.heightAt(it) == 0 && b.featureAt(it) == null, "$r: $it") } }
    }

    @Test fun `III - a table where a 40 mm base cannot claim a Reliquary is refused, with the reason in both languages`() {
        val convoy = Maps.byId("burnt-convoy")!!
        val said = tc.engine.i18n.Lang.entries.map { tc.engine.i18n.Tr.with(it) { Scenario.III.misfit(convoy) } }
        assertTrue(said.all { it != null && "40mm" in it } && said.toSet().size == said.size, "$said")
        assertEquals(listOf("pilgrim-shrine"), Maps.madeFor("III").map { it.id }); assertEquals(null, Scenario.III.misfit(Maps.byId(Scenario.III.mapId!!)!!))
    }

    @Test fun `III - the Crossroads is left out since one side wins there too often, and only for III`() {
        val l = Maps.byId("crossroads")!!
        val said = tc.engine.i18n.Lang.entries.map { tc.engine.i18n.Tr.with(it) { Scenario.III.misfit(l) } }
        assertTrue(said.all { it != null } && said.toSet().size == said.size, "$said"); assertNull(Scenario.I.misfit(l))
    }

    @Test fun `III - the Reliquaries stand where the map shows them and 1 to 4 leave in time (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, Pos(5, 1)), Triple(1, soldier, far))
        assertEquals(listOf(16 to 6, 28 to 30, 28 to 6, 16 to 30, 22 to 15, 22 to 21), g.scene.markers.map { it.at.x / 100 to it.at.y / 100 })
        g.endTurn(sixes); assertEquals(listOf(3, 4, 5, 6), g.scene.markers.filter { !it.gone }.map { it.number })
        g.startTurn(SeededRng(1)); g.endTurn(sixes); assertEquals(listOf(5, 6), g.scene.markers.filter { !it.gone }.map { it.number })
        g.startTurn(SeededRng(1)); g.endTurn(sixes); assertEquals(listOf(5, 6), g.scene.markers.filter { !it.gone }.map { it.number })
    }

    @Test fun `III - a model within 1 inch claims with a Success Roll that is not Risky (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, at1), Triple(1, soldier, far))
        val a = g.claims().single(); assertEquals("0", a.cmd)
        assertFalse(assertNotNull(g.actionRoll(g.models[0], a)).risky)
        g.apply(a, sixes); assertEquals(0, relic(g, 1).claimedBy); assertFalse(g.act.ended); assertTrue(g.claims().isEmpty())
        val h = game(Scenario.III, Triple(0, soldier, at1), Triple(1, soldier, far))
        h.apply(h.claims().single(), ones); assertEquals(-1, relic(h, 1).claimedBy); assertFalse(h.act.ended, "not Risky"); assertTrue(h.claims().isEmpty(), "once an Activation")
        assertTrue(game(Scenario.III, Triple(0, soldier, Pos(16, 9)), Triple(1, soldier, far)).claims().isEmpty(), "too far")
    }

    @Test fun `III - a claimed Reliquary is closed for the Turn and open to both the next, and stays claimed if its model goes down (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, at5), Triple(1, soldier, Pos(22, 14)), Triple(0, soldier, Pos(5, 1)))
        g.apply(g.claims().single(), sixes)
        g.models[0].status = Status.OUT; g.endActivation()
        g.beginActivation(g.models[1]); assertTrue(g.claims().isEmpty(), "claimed this Turn")
        g.endActivation(); g.endTurn(sixes)
        assertEquals(1, g.vp[0]); assertEquals(0, g.vp[1])
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[1]); assertEquals(1, g.claims().size)
    }

    @Test fun `III - 1 VP for each claimed, 4 a Turn at most, and 2 each without limit in the last Turn (p81)`() {
        for ((turns, vp) in listOf(4 to 4, 1 to 12)) {
            val g = game(Scenario.III, Triple(0, soldier, Pos(5, 1)), Triple(1, soldier, far), turns = turns)
            g.scene.markers.forEach { it.claimedBy = 0 }
            g.endTurn(sixes); assertEquals(vp, g.vp[0])
        }
    }

    @Test fun `III - no Morale Checks (p81)`() { assertFalse(Scenario.III.morale); assertTrue(Scenario.III.infiltratorsNormal); assertEquals(4, Scenario.III.turns) }

    @Test fun `Blood Sacrifice - one model takes three enemies out (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, Pos(10, 12)), Triple(1, soldier, Pos(11, 12)), Triple(1, soldier, Pos(9, 12)), Triple(1, soldier, Pos(10, 13)), Triple(1, soldier, far))
        g.strike(0, 1); g.strike(0, 2); assertFalse("Blood Sacrifice" in g.deeds[0])
        g.strike(0, 3); assertTrue("Blood Sacrifice" in g.deeds[0]); assertFalse("Protect the Relic" in g.deeds[0])
    }

    @Test fun `Protect the Relic - an enemy within 1 inch of a Reliquary goes out (p81)`() {
        for ((y, scored) in listOf(14 to true, 11 to false)) {
            val g = game(Scenario.III, Triple(0, soldier, Pos(23, y)), Triple(1, soldier, Pos(22, y)), Triple(1, soldier, far))
            g.strike(); assertFalse(g.models[1].alive); assertEquals(scored, "Protect the Relic" in g.deeds[0], "at y $y")
        }
    }

    @Test fun `Relic Hunter - one model claims two different Reliquaries (p81)`() {
        val g = game(Scenario.III, Triple(0, soldier, at5), Triple(1, soldier, far))
        g.apply(g.claims().single(), sixes); g.endActivation(); g.endTurn(sixes)
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); g.apply(g.claims().single(), sixes); assertFalse("Relic Hunter" in g.deeds[0], "the same one twice")
        g.endActivation(); g.endTurn(sixes)
        g.models[0].pos = at6; g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); g.apply(g.claims().single(), sixes); assertTrue("Relic Hunter" in g.deeds[0])
    }

    @Test fun `Implacable Control - a model ends its Activation by Reliquary 5 or 6 three Turns running (p81)`() {
        for (gap in listOf(false, true)) {
            val g = game(Scenario.III, Triple(0, soldier, at5), Triple(1, soldier, far))
            for (t in 1..3) {
                if (t > 1) { g.startTurn(SeededRng(1)); g.models[0].pos = if (t == 2) (if (gap) Pos(22, 8) else at6) else at5; g.beginActivation(g.models[0]) }
                assertFalse("Implacable Control" in g.deeds[0]); g.endActivation(); g.endTurn(sixes)
            }
            assertEquals(!gap, "Implacable Control" in g.deeds[0])
        }
    }

    // ---------- VII ----------

    @Test fun `VII - six caches in turn, the defender first, where the book allows them (p89)`() {
        for (l in Maps.all.filter { Scenario.VII.misfit(it) == null }) for (aLeft in listOf(true, false)) {
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", List(4) { soldier }), Warband("b", List(3) { soldier }), aLeft, Scenario.VII.withMap(l))
            val asked = ArrayList<Int>()
            g.setUpScene(SeededRng(5), { null }, { s -> { c -> asked += s; c.options[(c.options.size * 7) / 11] } })
            assertEquals(listOf(1, 0, 1, 0, 1, 0), asked, l.id)
            val b = g.board; val ps = g.scene.markers.map { it.at }
            for ((i, p) in ps.withIndex()) {
                val x = p.x / 100.0; val y = p.y / 100.0
                assertTrue(minOf(minOf(x - b.fieldLeft, b.fieldRight + 1 - x), minOf(y, b.height - y)) > 6, "${l.id}: $p near the edge")
                assertTrue(if (aLeft) x - (b.fieldLeft + b.zoneDepth) > 12 else (b.fieldRight + 1 - b.zoneDepth) - x > 12, "${l.id}: $p within 12 inches of the attacker's zone")
                for (q in ps.drop(i + 1)) assertTrue(Math.hypot((p.x - q.x) / 100.0, (p.y - q.y) / 100.0) > 6)
                for (dx in -1..1) for (dy in -1..1) assertTrue(b.passable(Pos(p.cell.x + dx, p.cell.y + dy)), "${l.id}: Impassable by $p")
            }
            assertTrue(ps.count { Deployment.inZone(g, 1, it.cell) } <= 1)
        }
    }

    @Test fun `VII - any Melee Attack within 1 inch destroys a cache on a Success, with no enemy near (p89)`() {
        val g = game(Scenario.VII, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, far), caches = listOf(Pos(21, 10), Pos(30, 20)))
        val a = g.raids().first(); assertTrue(g.raids().all { it.cmd.startsWith("0:") })
        val roll = assertNotNull(g.actionRoll(g.models[0], a)); assertFalse(roll.risky)
        assertEquals(g.cache.get(g.cacheContext(g.models[0], g.data.weapon(a.cmd.substringAfter(':')), g.scene.markers[0])).first.spec.hitNet, roll.net)
        g.apply(a, sixes); assertTrue(g.scene.markers[0].gone); assertFalse(g.scene.markers[1].gone)
        val h = game(Scenario.VII, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, far), caches = listOf(Pos(21, 10)))
        h.apply(h.raids().first(), ones); assertFalse(h.scene.markers[0].gone); assertTrue(h.act.fightWeapons.isNotEmpty(), "it was the Fight ACTION")
        assertTrue(game(Scenario.VII, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, far), caches = listOf(Pos(24, 10))).raids().isEmpty())
    }

    @Test fun `VII - only a HEAVY Ranged Attack can shoot a cache, in its range (p89)`() {
        val g = game(Scenario.VII, Triple(0, gunner, Pos(8, 10)), Triple(1, soldier, far), caches = listOf(Pos(20, 10), Pos(21, 30)))
        val a = g.raids().first { it.cmd == "0:machine-gun" }
        g.apply(a, sixes); assertTrue(g.scene.markers[0].gone); assertTrue(g.act.shot && g.act.heavyShot); assertTrue(g.act.ended, "RELOAD")
        val light = game(Scenario.VII, Triple(0, soldier, Pos(8, 10)), Triple(1, soldier, far), caches = listOf(Pos(12, 10)))
        assertTrue(light.rangedWeapons(light.models[0]).isNotEmpty()); assertTrue(light.raids().isEmpty())
        val engaged = game(Scenario.VII, Triple(0, gunner, Pos(8, 10)), Triple(1, soldier, Pos(9, 10)), caches = listOf(Pos(20, 10)))
        assertTrue(engaged.raids().isEmpty(), "engaged")
    }

    @Test fun `VII - an AUTOMATIC weapon goes on until the cache is destroyed`() {
        val g = game(Scenario.VII, Triple(0, gunner, Pos(8, 10)), Triple(1, soldier, far), caches = listOf(Pos(20, 10)))
        g.apply(g.raids().first(), ScriptedRng(List(4) { 1 } + List(80) { 6 })); assertTrue(g.scene.markers[0].gone)
    }

    @Test fun `VII - VP for caches and for enemies Out of Action at the end (p90)`() {
        val g = game(Scenario.VII, Triple(0, soldier, Pos(5, 1)), Triple(1, soldier, far), Triple(1, soldier, Pos(38, 5)), Triple(1, soldier, Pos(38, 9)), turns = 1, caches = List(6) { Pos(20, 2 + it * 5) })
        g.scene.markers.take(4).forEach { it.gone = true }; g.models[2].status = Status.OUT
        g.endTurn(sixes)
        assertEquals(4 + 1, g.vp[0] - g.deeds[0].size); assertEquals(2 * 2, g.vp[1] - g.deeds[1].size)
        assertFalse("Save the Supplies!" in g.deeds[1])
    }

    @Test fun `Save the Supplies - three caches left at the end (p90)`() {
        val g = game(Scenario.VII, Triple(0, soldier, Pos(5, 1)), Triple(1, soldier, far), turns = 1, caches = List(6) { Pos(20, 2 + it * 5) })
        g.scene.markers.take(3).forEach { it.gone = true }; g.endTurn(sixes); assertTrue("Save the Supplies!" in g.deeds[1])
    }

    @Test fun `Daring Raid and Rampage are the attacker's (p90)`() {
        for (attacker in 0..1) {
            val g = game(Scenario.VII, Triple(0, soldier, Pos(20, 10)), Triple(1, soldier, Pos(19, 10)), attacker = attacker, caches = listOf(Pos(21, 10), Pos(21, 20)))
            g.apply(g.raids().first(), sixes); assertEquals(attacker == 0, "Daring Raid" in g.deeds[0]); assertFalse("Rampage" in g.deeds[0])
            g.endActivation(); g.endTurn(sixes); g.models[1].pos = far; g.models[0].pos = Pos(20, 20)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0]); g.apply(g.raids().first(), sixes); assertEquals(attacker == 0, "Rampage" in g.deeds[0])
        }
    }

    @Test fun `Stop Them - the defender takes out an enemy at least partly in its zone (p90)`() {
        for ((x, scored) in listOf(36 to true, 28 to false)) for (attacker in 0..1) {
            val g = game(Scenario.VII, Triple(1, soldier, Pos(x + 1, 10)), Triple(0, soldier, Pos(x, 10)), Triple(0, soldier, Pos(5, 1)), attacker = attacker, caches = listOf(Pos(20, 20)))
            g.strike(); assertFalse(g.models[1].alive)
            assertEquals(scored && attacker == 0, "Stop Them!" in g.deeds[1], "x $x, attacker $attacker")
        }
    }

    @Test fun `a table with terrain on a Reliquary's place is refused, and the rules travel with the scenario`() {
        assertNotNull(Scenario.III.misfit(TestTables.brokenManors)); assertNull(Scenario.III.misfit(Battlefields.pilgrimShrine))
        for (sc in listOf(Scenario.III, Scenario.VII)) assertEquals(sc.rules, ScenarioDto(sc).scenario(sc.board()).rules)
    }

    @Test fun `the deeds of both scenarios are the book's, with its pages (p81, p90)`() = tc.engine.i18n.Tr.with(tc.engine.i18n.Lang.EN) {
        assertEquals(listOf("Blood Sacrifice", "Implacable Control", "Protect the Relic", "Relic Hunter", "Resist and Bite"), ScenarioBrief.deeds(Scenario.III).map { it.name })
        assertEquals(listOf("Daring Raid", "Hold Your Ground", "Rampage", "Save the Supplies!", "Stop Them!"), ScenarioBrief.deeds(Scenario.VII).map { it.name })
        assertTrue(ScenarioBrief.deeds(Scenario.III).filter { it.name != "Resist and Bite" }.all { it.vp == 1 && it.source == "Rulebook p.81" })
        assertTrue(ScenarioBrief.deeds(Scenario.VII).filter { it.name != "Hold Your Ground" }.all { it.vp == 1 && it.source == "Rulebook p.90" })
    }
}
