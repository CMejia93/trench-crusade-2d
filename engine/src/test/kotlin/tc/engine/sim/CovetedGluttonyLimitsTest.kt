package tc.engine.sim

import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-9: what Coveted Position and Uncaring Gluttony cannot do (Court of the Seven-Headed Serpent Compendium p.29, p.33). */
class CovetedGluttonyLimitsTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** The first model is the active caster of side 0, with 4 Sin Markers. */
    private fun game(vararg ms: Triple<Int, String, Pos>, walls: List<Pos> = emptyList()): GameState {
        val w = 30
        val board = Board(w, 9, List(w * 9) { i -> if (Pos(i % w, i / w) in walls) Terrain.WALL else Terrain.OPEN })
        val slots = IntArray(2)
        val g = GameState(data, board, ms.mapIndexed { i, (s, key, pos) -> ModelState(i, s, slots[s]++, data.model(key), pos) }, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        g.models.forEach { it.sin = 0 }
        g.models[0].sin = 4
        return g
    }
    private fun GameState.casts(spell: String) = castOptions(models[0]).filterIsInstance<Action.Cast>().filter { it.spell == spell }

    // ---- Coveted Position (p.29) ----
    private val caster = "desecrated-saint+coveted-position"

    @Test fun `a swap that would put the larger base into a wall is not offered and moves nobody (p 29)`() {
        val g = game(Triple(0, caster, p(3, 4)), Triple(1, "wretched", p(10, 4)), walls = listOf(p(11, 4)))
        assertTrue(g.casts("coveted-position").isEmpty())
        val before = g.models.map { it.at }
        g.doCast(g.models[0], Action.Cast("coveted-position", 1, 2), SeededRng(1))
        assertEquals(before, g.models.map { it.at })
        assertEquals(2, g.models[0].sin, "the cast is still paid")
    }

    @Test fun `another model in the way leaves both where they are (p 29)`() {
        val g = game(Triple(0, caster, p(3, 4)), Triple(1, "wretched", p(10, 4)), Triple(1, "wretched", p(11, 4)))
        assertFalse(g.swapFits(g.models[0], g.models[1]))
        val before = g.models.map { it.at }
        g.doCast(g.models[0], Action.Cast("coveted-position", 1, 2), SeededRng(1))
        assertEquals(before, g.models.map { it.at })
    }

    @Test fun `a legal swap works, within 1 of an enemy and with a Down target (p 29, Rulebook p 23)`() {
        val g = game(Triple(0, "sorcerer+coveted-position", p(3, 4)), Triple(0, "wretched", p(10, 4)), Triple(1, "wretched", p(2, 4)))
        g.models[1].status = Status.DOWN
        val cast = g.casts("coveted-position").first { it.targetId == 1 }
        val from = g.models[0].at; val to = g.models[1].at
        g.apply(cast, SeededRng(1))
        assertEquals(to, g.models[0].at)
        assertEquals(from, g.models[1].at)
        assertTrue(g.near(g.models[1], g.models[2]), "redeployed next to an enemy")
    }

    // ---- Uncaring Gluttony (p.33) ----
    private fun gluttony(target: String, at: Pos = p(12, 4)) = game(Triple(0, "sorcerer+uncaring-gluttony", p(2, 4)), Triple(1, target, at))
    private fun GameState.chewable() = casts("uncaring-gluttony").map { it.cmd }

    @Test fun `CONSUMABLE Equipment used at deployment cannot be picked (p 33)`() {
        for (item in listOf("hashashin-leaf", "elixir-of-al-khidr", "holy-smoke", "holy-water-of-lalibela", "sacrificial-lamb", "dum-dum-bullets")) {
            val g = gluttony("azeb-skirmisher+musical-instrument+$item")
            assertFalse(item in g.chewable(), item)
            assertTrue("musical-instrument" in g.chewable(), "the rest of the kit still can")
        }
    }

    @Test fun `CONSUMABLE Equipment used in play cannot be picked, unused it can (p 33)`() {
        for ((item, used) in listOf("blessed-icon" to "blessed-icon", "shark-tooth-talisman" to "blood-frenzy", "flower-of-lytos" to "flower-of-lytos")) {
            val g = gluttony("azeb-skirmisher+$item")
            assertTrue(item in g.chewable(), item)
            g.models[1].usedUp += used
            assertFalse(item in g.chewable(), item)
        }
    }

    @Test fun `an Altar of Torment set up more than 1 away cannot be picked (p 33)`() {
        val g = gluttony("azeb-skirmisher+altar-of-torment")
        assertTrue("altar-of-torment" in g.chewable(), "still carried")
        val al = g.setUpPainEngine(g.models[1], false)
        al.cells = g.altarCells(p(20, 4))
        assertFalse("altar-of-torment" in g.chewable())
        al.cells = g.altarCells(p(13, 4))
        assertTrue("altar-of-torment" in g.chewable())
    }

    @Test fun `an Anqa Guard set up more than 1 away cannot be picked (p 33)`() {
        val g = gluttony("azeb-skirmisher+anqa-guard")
        assertTrue("anqa-guard" in g.chewable(), "still carried")
        g.anqaGuards[1] = g.altarCells(p(20, 4))
        assertFalse("anqa-guard" in g.chewable())
        g.anqaGuards[1] = g.altarCells(p(13, 4))
        assertTrue("anqa-guard" in g.chewable())
    }
}
