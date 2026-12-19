package tc.engine.sim

import tc.engine.dice.SeededRng
import tc.engine.play.TableSprites
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * RULES-14: every model is drawn and seen at its own height. The V1.1 books give base sizes only (Rulebook p.15: Line of Sight is drawn from the
 * model itself), so the heights come from Christian's reference `docs/model-heights-v1.1.md` (`heightMm` in models.json, written by
 * `tools/model_heights.py`); upgrades that make a model bigger set or add to it (`SET-HEIGHT-MM:`, `ADD-HEIGHT-MM:`).
 */
class ModelHeightTest {
    private val data = TestShared.data

    private fun h(key: String) = data.model(key).heightMm

    @Test fun `the three reference models stand at the file's heights`() {
        assertEquals(49, h("hell-knight"))
        assertEquals(72, h("praetor"))
        assertEquals(82, h("desecrated-saint"))
        // the picture and Line of Sight use the same body height (decision 4): the Praetor is no longer drawn shorter than the Hell Knight
        assertEquals(72 / 25.4, Geometry.bodyHeight(data.model("praetor")), 1e-9)
        assertTrue(Geometry.bodyHeight(data.model("praetor")) > Geometry.bodyHeight(data.model("hell-knight")))
        assertEquals(TableSprites.size(50, 72).second, Geometry.bodyHeight(data.model("praetor")), 1e-9)
    }

    @Test fun `every model has a height`() {
        val none = data.models.values.filter { it.heightMm <= 0 }.map { it.id }
        assertEquals(emptyList(), none)
    }

    @Test fun `Machine Armour makes a model as tall as Mechanized Heavy Infantry and never shorter`() {
        // Machine Armour (BULKY: a 40mm base); docs/model-heights-v1.1.md, Size-Changing Upgrades: 48 mm
        assertEquals(38, h("lieutenant"))
        assertEquals(48, h("lieutenant+machine-armour"))
        assertEquals(40, data.model("lieutenant+machine-armour").baseMm)
        assertEquals(48, h("mech-infantry"))
    }

    @Test fun `the Wings formula adds to the Takwin Homunculus' height and the size formulas set it`() {
        assertEquals(34, h("takwin-homunculus"))
        assertEquals(46, h("takwin-homunculus+formula-wings"))
        assertEquals(40, h("takwin-homunculus+formula-inhuman-strength"))
        assertEquals(60, h("takwin-homunculus+formula-inhuman-strength+formula-massive-size"))
    }

    @Test fun `Wrath of God and Leviathal Chorus set the height of the bigger model (Christian 2026-12-19)`() {
        // docs/model-heights-v1.1.md, Size-Changing Upgrades: Wrath of God ~35-38 mm (37), Leviathal Chorus ~55-65 mm (60); a SET never makes a model shorter
        assertEquals(34, h("leper-pilgrim"))
        assertEquals(37, h("leper-pilgrim+wrath-of-god"))
        assertEquals(37, h("leper-pilgrim+martyr-penitent+wrath-of-god"))
        assertEquals(38, h("lazarist-castigator+wrath-of-god"))
        assertEquals(38, h("drowned-chorister"))
        assertEquals(60, h("drowned-chorister+leviathal-chorus"))
    }

    @Test fun `a model without a height falls back to its base`() {
        assertEquals(Geometry.bodyHeight(25), Geometry.bodyHeight(25, 0), 1e-9)
        assertEquals(0.9 * 32 / 25.0 * 1.6, Geometry.bodyHeight(32), 1e-9)
        assertNotEquals(Geometry.bodyHeight(32), Geometry.bodyHeight(32, 38))
        assertEquals(0.9 * 38 / 25.4, Geometry.eyeHeight(32, 38), 1e-9)
    }

    @Test fun `p15 a tall model sees over a wall that hides it from a short one`() {
        // A 2" wall 3" in front of the viewer. The Desecrated Saint (82 mm) looks over it at an Azeb (34 mm); the Azeb's eyes are too low to see the Saint.
        val w = 20; val ht = 11
        val wall = (4..6).map { Pos(5, it) }.toSet()
        val board = Board(w, ht, List(w * ht) { if (Pos(it % w, it / w) in wall) Terrain.BLOCKER else Terrain.OPEN }, List(w * ht) { 0 },
            obstacles = List(w * ht) { if (Pos(it % w, it / w) in wall) 2 else 0 })
        val models = listOf(ModelState(0, 0, 0, data.model("desecrated-saint"), Pos(2, 5)), ModelState(1, 1, 1, data.model("azeb-skirmisher"), Pos(10, 5)))
        val models2 = listOf(ModelState(0, 0, 0, data.model("azeb-skirmisher"), Pos(2, 5)), ModelState(1, 1, 1, data.model("desecrated-saint"), Pos(10, 5)))
        val tall = GameState(data, board, models, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)) }
        val short = GameState(data, board, models2, 5, TestShared.cache, ArrayList()).also { it.startTurn(SeededRng(1)) }
        assertNotEquals(Sight.View.NONE, tall.view(tall.models[0], tall.models[1]))
        assertEquals(Sight.View.NONE, short.view(short.models[0], short.models[1]))
    }
}
