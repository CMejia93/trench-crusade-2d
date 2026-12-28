package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import tc.engine.dice.ScriptedRng
import tc.engine.play.Surface
import tc.engine.play.TableMeshes
import tc.engine.play.TableScatter

/** SCENARIOS-25: V Armoured Train (Rulebook p.84-85). Part 1: its 48" table, the embankments, the bridge and the wagons. */
class ArmouredTrainTest {
    private val b = Scenario.V.board()
    /** A spot of the table as the book draws it: the parapets past each zone are left out ([Maps.toBoard]). */
    private fun at(x: Int, y: Int) = Maps.toBoard(Maps.armouredTrain, Pos(x, y))
    private fun d(x: Int, y: Int) = Maps.toBoard(Maps.armouredTrain, Pos(x, y, 1))
    private fun game(from: Pos, foe: Pos = at(47, 47), id: String = "yeoman") = GameState(TestShared.data, b,
        listOf(ModelState(0, 0, 0, TestShared.data.model(id), from), ModelState(1, 1, 0, TestShared.data.model("yeoman"), foe)), 5, TestShared.cache, ArrayList(), scenario = Scenario.V)
    private fun GameState.cost(to: Pos, budget: Int = 1200) = movePlanH(models[0], to, budget = budget)?.takeIf { it.cells.last() == to }?.len

    /** p.84: a 48" x 48" table with 6" Deployment Zones (Christian, 2026-12-26); 5 Turns (p.85). */
    @Test fun theTableIsFortyEightInchesSquare() {
        assertEquals(48 to 48, b.layoutWidth to b.height); assertEquals(6, b.zoneDepth)
        assertEquals(36, b.stripRight + 1 - b.stripLeft); assertEquals(5, Scenario.V.turns)
        val banks = b.features.filter { it.dress == Dress.EMBANKMENT }
        assertEquals(2, banks.size); for (f in banks) assertEquals(12 to 20, f.cells.maxOf { it.x } - f.cells.minOf { it.x } + 1 to f.cells.maxOf { it.y } - f.cells.minOf { it.y } + 1)
        assertEquals(emptyList(), MapValidator.playable(Maps.armouredTrain).blocking.map { it.message })
        assertTrue(MapValidator.openLanes(b.layoutView(), 6).none { it.first >= 30 }, "no line of fire from zone to zone")
        assertTrue(MapProfile.forLayout(Maps.armouredTrain).strictTables, "held to the 36\" places' checks")
    }

    /** p.84: "the sides of the embankments are Open terrain": up and down with no Risky ACTION and no Fall; a side costs its height both ways, as in XI. */
    @Test fun theEmbankmentsSidesAreOpenTerrain() {
        val g = game(at(17, 10)); val m = g.models[0]
        assertFalse(g.climbs(at(17, 10), at(18, 10), m)); assertEquals(500, g.cost(at(18, 10)))
        g.walk(m, listOf(at(18, 10)), ScriptedRng(emptyList())); assertEquals(at(18, 10), m.pos)
        assertEquals(500, g.cost(at(17, 10)))
        assertFalse(g.falls(at(18, 10), at(17, 10), m)); g.walk(m, listOf(at(17, 10)), ScriptedRng(emptyList())); assertEquals(at(17, 10), m.pos)
    }

    /** p.84: models may walk under the bridge from its sides, also under the wagon that stands on it, and get onto it only from its ends. */
    @Test fun theBridgeIsWalkedUnderAndEnteredFromItsEnds() {
        val g = game(at(19, 23)); val m = g.models[0]
        assertEquals(500, g.cost(at(24, 23))); assertEquals(900, g.cost(at(28, 23)))
        assertTrue(g.deckBars(at(19, 23), d(20, 23), m)); assertTrue(g.deckBars(at(21, 23), d(20, 23), m), "not up through the deck")
        val top = game(at(20, 19)); assertFalse(top.climbs(at(20, 19), d(20, 20), top.models[0])); assertEquals(100, top.cost(d(20, 20))); assertEquals(900, top.cost(at(20, 28)))
        val bull = game(at(19, 23), id = "brazen-bull"); assertEquals(500, bull.cost(at(24, 23)), "there is 4.75\" of room")
    }

    /** p.84: "ladders on both sides": no Risky ACTION to go up or down them; the rest of a wagon's side is a Climb. The three wagons work the same. */
    @Test fun everyWagonHasALadderOnBothSides() {
        fun check(foot: Pos, roof: Pos) {
            val g = game(foot); val m = g.models[0]
            assertEquals(8, b.heightAt(roof)); assertEquals(5, b.heightAt(foot))
            assertFalse(g.climbs(foot, roof, m), "$foot $roof"); assertEquals(300, g.cost(roof), "$foot $roof")
            g.walk(m, listOf(roof), ScriptedRng(emptyList())); assertEquals(roof, m.pos)
            assertFalse(g.falls(roof, foot, m)); g.walk(m, listOf(foot), ScriptedRng(emptyList())); assertEquals(foot, m.pos)
        }
        check(d(26, 22), d(25, 22)); check(d(21, 25), d(22, 25))
        val g = game(d(26, 23)); assertTrue(g.climbs(d(26, 23), d(25, 23), g.models[0]), "beside the ladder")
        for (f in b.features.filter { it.name == "Railway wagon" && it.cells.none { c -> c.up > 0 } }) {
            val x0 = f.cells.minOf { it.x }; val x1 = f.cells.maxOf { it.x }; val ys = f.cells.map { it.y }.distinct()
            assertEquals(4 to 8, x1 - x0 + 1 to ys.size)
            for ((roof, foot) in listOf(x0 to x0 - 1, x1 to x1 + 1)) { val y = ys.single { y -> game(Pos(foot, y)).let { !it.climbs(Pos(foot, y), Pos(roof, y), it.models[0]) } }; check(Pos(foot, y), Pos(roof, y)) }
        }
        assertEquals(2, b.features.count { it.name == "Railway wagon" && it.cells.none { c -> c.up > 0 } })
    }

    /** The wagon on the bridge is a solid body, not a second slab: ground, bridge and roof are three heights over one spot in two levels ([Deck.solid]). */
    @Test fun theWagonOnTheBridgeIsSolid() {
        fun view(a: Pos, t: Pos) = game(a, t).let { it.view(it.models[0], it.models[1]) }
        assertEquals(Sight.View.FULL, view(at(15, 23), at(32, 23)), "under the bridge and the wagon")
        assertEquals(Sight.View.NONE, view(d(20, 23), d(27, 23)), "not through the wagon")
        assertEquals(Sight.View.FULL, view(d(20, 20), d(20, 27)), "along the bridge beside it")
        assertEquals(Sight.View.FULL, view(d(23, 21), d(23, 26)), "along the roof")
        assertEquals(Sight.View.NONE, view(d(23, 23), at(23, 23)), "not down through roof, wagon and bridge")
        val g = game(d(21, 23)); assertTrue(d(22, 23) !in g.moveCells(g.models[0], 2), "a wagon is not walked through")
    }

    @Test fun theDeckBodySurvivesAFile() {
        val back = Maps.board(MapIo.fromJson(MapIo.toJson(Maps.armouredTrain)))
        assertEquals(b.decks, back.decks); assertEquals(32, b.decks.values.count { it.solid == 3 })
    }

    /** SCENARIOS-34: the bank is Open terrain (p.84), so it does not look like the rubble that is Difficult; nothing lies on the track, under the bridge or behind a zone. */
    @Test fun theBankIsBallastAndTheTrackIsClear() {
        val bank = b.features.filter { it.dress == Dress.EMBANKMENT }.flatMap { it.cells }.filter { b.featureAt(it)?.dress == Dress.EMBANKMENT }
        assertEquals(setOf(Surface.RAILYARD), bank.map { TableMeshes.groundCloth(b, it).first }.toSet())
        assertTrue(Surface.RAILYARD !in (0 until b.height).flatMap { y -> (0 until b.width).map { Pos(it, y) } }.filter { b.at(it) == Terrain.DIFFICULT }.map { TableMeshes.groundCloth(b, it).first })
        val s = TableScatter.of(b); val mid = at(24, 0).x
        for (p in s.things.flatMap { it.cells } + s.flat.map { Pos(it.x.toInt(), it.z.toInt()) }) {
            assertTrue(b.featureAt(p)?.dress != Dress.EMBANKMENT || p.x !in mid - 2..mid + 1, "on the track at $p"); assertEquals(null, b.deckOver(p), "under the bridge at $p")
        }
        assertTrue(s.placed.map { it.first }.containsAll(listOf("SLEEPERS", "TRUNKS", "LEVERS")), "${s.placed}")
    }
}
