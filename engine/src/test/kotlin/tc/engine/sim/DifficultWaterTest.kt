package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Terrain can be both Difficult and Dangerous: the water of a swamp or river costs double, wire does not. */
class DifficultWaterTest {
    private val data = GameData.loadBundled()
    private fun p(x: Int, y: Int) = Pos(x, y)

    private fun board(kind: FeatureKind?, t: Terrain): Board {
        val w = 14; val h = 5
        val cells = (3..12).flatMap { x -> (0..4).map { y -> p(x, y) } }
        val terr = List(w * h) { if (it % w in 3..12) t else Terrain.OPEN }
        val features = if (kind == null) emptyList() else listOf(TerrainFeature("f1", kind, "piece", cells.toSet()))
        return Board(w, h, terr, features = features)
    }

    private fun game(b: Board, id: String = "janissary"): GameState {
        val models = listOf(ModelState(0, 0, 0, data.model(id), p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(13, 0)))
        val g = GameState(data, b, models, 5, OddsCache(data), scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    @Test fun swampWaterCostsDoubleMovement() {
        val g = game(board(FeatureKind.SWAMP, Terrain.DANGEROUS))
        val m = g.models[0]
        assertTrue(g.board.isDifficult(p(5, 2)))
        val far = g.moveCells(m, m.def.move).filter { it.x >= 3 }.maxOf { it.x }
        assertEquals(2 + m.def.move / 2, far, "move ${m.def.move}\" into swamp water reaches only half as far")
        assertEquals(2, g.movePlan(m, p(3, 2))!!.cost, "one cell of swamp water costs 2\"")
    }

    /** Rulebook p.30: a river is Dangerous terrain only. */
    @Test fun riverWaterIsDangerousOnlyAndCostsOneInchPerCell() {
        val g = game(board(FeatureKind.STREAM, Terrain.DANGEROUS))
        assertFalse(g.board.isDifficult(p(5, 2)))
        assertEquals(1, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    /** Rulebook p.30: a stream is Difficult terrain only. */
    @Test fun streamWaterIsDifficultOnly() {
        val g = game(board(FeatureKind.STREAM, Terrain.DIFFICULT))
        assertTrue(g.board.isDifficult(p(5, 2)))
        assertEquals(2, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    @Test fun wireIsDangerousOnlyAndCostsOneInchPerCell() {
        val g = game(board(FeatureKind.BARBED_WIRE, Terrain.DANGEROUS))
        assertFalse(g.board.isDifficult(p(5, 2)))
        assertEquals(1, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    @Test fun bareDangerousCellsOfATableWithoutFeaturesStayOneInch() {
        val g = game(board(null, Terrain.DANGEROUS))
        assertFalse(g.board.isDifficult(p(5, 2)))
        assertEquals(1, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    @Test fun difficultGroundStillCostsDouble() {
        val g = game(board(FeatureKind.CRATER_FIELD, Terrain.DIFFICULT))
        assertEquals(2, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    @Test fun aDesecratedSaintWithNegateDifficultTerrainWadesThroughAtFullSpeed() {
        val g = game(board(FeatureKind.SWAMP, Terrain.DANGEROUS), "desecrated-saint")
        assertEquals(1, g.movePlan(g.models[0], p(3, 2))!!.cost)
    }

    @Test fun aWrathfulYokeFiendIgnoresDifficultGroundButAPlainOneDoesNot() {
        val plain = game(board(FeatureKind.CRATER_FIELD, Terrain.DIFFICULT), "yoke-fiend")
        assertEquals(2, plain.movePlan(plain.models[0], p(3, 2))!!.cost)
        val wrath = data.model("yoke-fiend").let { it.copy(abilities = it.abilities + "wrathful") }
        val b = board(FeatureKind.CRATER_FIELD, Terrain.DIFFICULT)
        val models = listOf(ModelState(0, 0, 0, wrath, p(2, 2)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), p(13, 0)))
        val g = GameState(data, b, models, 5, OddsCache(data), scenario = Scenario.SKIRMISH)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        assertEquals(1, g.movePlan(models[0], p(3, 2))!!.cost)
    }

    @Test fun everySwampCellOfEveryMapIsDifficultAndRiverAndWireAreNot() {
        var water = 0; var wire = 0
        for (l in Maps.all) {
            val b = Maps.board(l)
            for (x in 0 until b.width) for (y in 0 until b.height) {
                val c = p(x, y)
                if (b.at(c) != Terrain.DANGEROUS) continue
                val kind = b.featureAt(c)?.kind
                if (kind == FeatureKind.SWAMP) { water++; assertTrue(b.isDifficult(c), "${l.id} $c") }
                else if (kind == FeatureKind.STREAM) assertFalse(b.isDifficult(c), "${l.id} river $c is Dangerous only")
                else if (kind == FeatureKind.BARBED_WIRE) { wire++; assertFalse(b.isDifficult(c), "${l.id} $c") }
            }
        }
        assertTrue(water > 0 && wire > 0, "maps have both: water $water, wire $wire")
    }
}
