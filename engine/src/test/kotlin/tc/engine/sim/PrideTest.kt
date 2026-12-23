package tc.engine.sim

import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.dice.Injury
import tc.engine.dice.RollResult
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The High Cathedra of Pride (Court compendium, pp.16-19): Proud Standard, Prideful, Wounded Pride, the Cloak and the Lightbringer Rifle. */
class PrideTest {
    private val data = GameData.loadBundled()
    private val cache = OddsCache(data)
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun with(id: String, vararg extra: String): ModelDef = data.model(id).let { it.copy(abilities = it.abilities + extra) }
    private val log = ArrayList<String>()

    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, heights: List<Int>? = null): GameState {
        log.clear()
        val b = Board(30, 5, List(150) { Terrain.OPEN }, heights)
        val models = ms.mapIndexed { i, (side, def, pos) -> ModelState(i, side, i, def, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    /** A Critical hit roll (five dice of 6) followed by Injury dice of 1, so the target survives to be moved. */
    private fun sixes() = ScriptedRng(List(5) { 6 } + List(80) { 1 })

    // ---- Proud Standard (p.17): the Critical Success roll is 1 lower while a standing model holds the Troop Flag ----------------------------
    @Test fun `a roll of 11 is a Critical Success once the threshold drops by one`() {
        assertEquals(RollResult.SUCCESS, SuccessRoll.classify(11))
        assertEquals(RollResult.CRITICAL, SuccessRoll.classify(11, 11))
        assertEquals(RollResult.SUCCESS, SuccessRoll.classify(10, 11))
        assertEquals(RollResult.FAILURE, SuccessRoll.classify(6, 11))
        assertTrue(SuccessRoll.probabilities(0, 11).getValue(RollResult.CRITICAL).toDouble() > SuccessRoll.probabilities(0).getValue(RollResult.CRITICAL).toDouble(), "a lower threshold means more criticals")
    }

    @Test fun `the Troop Flag bearer standing lowers the Critical threshold for the whole warband and Down switches it off`() {
        val bearer = with("hell-knight+troop-flag-pride", "proud-standard")
        val g = game(Triple(0, with("yoke-fiend", "proud-standard"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, bearer, p(5, 2)))
        val a = g.models[0]; val t = g.models[1]
        val w = g.fightWeapons(a).first()
        assertTrue(g.proudStandard(0))
        assertEquals(listOf("Proud Standard" to 1), g.attackContext(a, w, t).critParts)
        assertEquals(11, Resolver.resolve(data, g.attackContext(a, w, t)).spec.critAt)
        g.models[2].status = Status.DOWN
        assertFalse(g.proudStandard(0), "a Down flag-bearer lowers nothing")
        assertEquals(12, Resolver.resolve(data, g.attackContext(a, w, t)).spec.critAt)
        g.models[2].status = Status.ACTIVE
        g.models[2].status = Status.OUT
        assertFalse(g.proudStandard(0), "nor does a dead one")
    }

    @Test fun `the enemy gets no Proud Standard from my flag`() {
        val g = game(Triple(0, with("yoke-fiend", "proud-standard"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)), Triple(0, with("hell-knight+troop-flag-pride", "proud-standard"), p(5, 2)))
        val w = g.fightWeapons(g.models[1]).first()
        assertEquals(12, Resolver.resolve(data, g.attackContext(g.models[1], w, g.models[0])).spec.critAt)
    }

    // ---- Prideful (p.17) -----------------------------------------------------------------------------------------------------------------------
    @Test fun `an unmuzzled Yoke Fiend of Pride never chooses to retreat`() {
        val proud = game(Triple(0, with("yoke-fiend", "prideful"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)))
        assertFalse(proud.legalActions().any { it is Action.Retreat }, "Prideful: no voluntary retreat")
        assertTrue(proud.legalActions().any { it is Action.Fight }, "but it can still fight")
        val plain = game(Triple(0, data.model("yoke-fiend"), p(2, 2)), Triple(1, data.model("lieutenant"), p(3, 2)))
        assertTrue(plain.legalActions().any { it is Action.Retreat }, "the ordinary Yoke Fiend may retreat")
    }

    // ---- Wounded Pride (p.19) ------------------------------------------------------------------------------------------------------------------
    @Test fun `Wounded Pride puts the same Blood Markers next to a non-ELITE attacker`() {
        val g = game(Triple(0, data.model("azeb-skirmisher"), p(2, 2)), Triple(1, with("hell-knight", "wounded-pride"), p(3, 2)))
        g.choosers[0] = NoChoice.declineSuffering(); g.choosers[1] = NoChoice.declineSuffering()   // Mortal Suffering would turn the markers into Sin Markers
        val a = g.models[0]; val t = g.models[1]
        g.apply(Action.Fight(1, "trench-club"), ScriptedRng(List(5) { 4 } + List(40) { 1 }))
        assertEquals(1, t.blood, "the minor hit placed a Blood Marker next to the Hell Knight")
        assertEquals(1, a.blood, "and Wounded Pride placed the same number next to the attacker")
        assertTrue(log.any { it.contains("Wounded Pride") })
    }

    @Test fun `Wounded Pride ignores an ELITE attacker`() {
        val g = game(Triple(0, data.model("hell-knight"), p(2, 2)), Triple(1, with("hell-knight", "wounded-pride"), p(3, 2)))
        g.choosers[0] = NoChoice.declineSuffering(); g.choosers[1] = NoChoice.declineSuffering()
        val a = g.models[0]
        g.apply(Action.Fight(1, g.fightWeapons(a).first().id), ScriptedRng(List(5) { 4 } + List(40) { 1 }))
        assertEquals(0, a.blood)
        assertFalse(log.any { it.contains("Wounded Pride") })
    }

    // ---- Cloak of the Morningstar (p.18): Defiant Rebellion -----------------------------------------------------------------------------------
    @Test fun `Defiant Rebellion refuses every forced move`() {
        val g = game(Triple(0, data.model("lieutenant"), p(2, 2)), Triple(1, data.model("hell-knight+cloak-of-the-morningstar"), p(4, 2)), Triple(1, data.model("hell-knight"), p(4, 3)))
        assertTrue(g.cannotBeMoved(g.models[1]))
        assertFalse(g.forcedStep(g.models[1], p(5, 2), SeededRng(1)))
        assertEquals(p(4, 2), g.models[1].pos)
        assertTrue(g.forcedStep(g.models[2], p(5, 3), SeededRng(1)), "an ordinary model can be moved")
        assertEquals(p(5, 3), g.models[2].pos)
    }

    // ---- Lightbringer Rifle (p.18): Pride Comes Before the Fall -------------------------------------------------------------------------------
    private fun cliff(): List<Int> = List(150) { i -> val x = i % 30; if (x in 6..8) 4 else 0 }   // a 4" high plateau between x=6 and x=8

    @Test fun `the Lightbringer gains 3 DICE against a target at least 2 inches higher`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("lieutenant"), p(7, 2)), heights = cliff())
        val w = data.weapon("lightbringer-rifle")
        val high = g.attackContext(g.models[0], w, g.models[1])
        assertTrue(high.hitParts.any { it.first.startsWith("Pride Comes Before the Fall") && it.second == 3 })
        g.models[1].pos = p(10, 2)
        val low = g.attackContext(g.models[0], w, g.models[1])
        assertFalse(low.hitParts.any { it.first.startsWith("Pride Comes Before the Fall") })
    }

    @Test fun `a Lightbringer hit sends a target within 2 inches of a ledge over it`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("hell-knight"), p(8, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertTrue(log.any { it.contains("Pride Comes Before the Fall") }, log.joinToString(" | "))
        assertTrue(log.any { it.contains("sent over the ledge") }, log.joinToString(" | "))
        assertTrue(g.models[1].pos.x >= 9)
    }

    @Test fun `a target nowhere near a ledge stays where it is`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(12, 2)), Triple(1, data.model("hell-knight"), p(22, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertFalse(log.any { it.contains("sent over the ledge") })
        assertEquals(22, g.models[1].pos.x)
    }

    @Test fun `the Cloak keeps its wearer on the ledge`() {
        val g = game(Triple(0, data.model("hell-knight+lightbringer-rifle"), p(2, 2)), Triple(1, data.model("hell-knight+cloak-of-the-morningstar"), p(8, 2)), heights = cliff())
        g.apply(Action.Shoot(1, "lightbringer-rifle"), sixes())
        assertFalse(log.any { it.contains("sent over the ledge") })
        assertTrue(log.any { it.contains("Defiant Rebellion") }, log.joinToString(" | "))
        assertEquals(8, g.models[1].pos.x)
    }

    // ---- Non Pavebo (p.17): 2 Sin Markers when an ELITE model Activates in Open terrain, clear of a terrain piece that would give it COVER -------
    /** Activates model 0, a Pride [def] at [at] on a 30x5 table of Open ground, after the cells of [terrain] are laid; returns its Sin Markers. */
    private fun pavebo(at: Pos, def: String = "praetor", sin: Int = 0, terrain: Map<Pos, Terrain> = emptyMap(), raised: Set<Pos> = emptySet()): Int {
        val cells = List(150) { terrain[p(it % 30, it / 30)] ?: Terrain.OPEN }
        val heights = List(150) { if (p(it % 30, it / 30) in raised) 1 else 0 }
        val obstacles = List(150) { if (cells[it] == Terrain.COVER) 1 else 0 }
        val b = Board(30, 5, cells, heights, obstacles = obstacles)
        val models = listOf(ModelState(0, 0, 0, pavebear(def), at), ModelState(1, 1, 1, data.model("lieutenant"), p(28, 2)))
        val g = GameState(data, b, models, 5, cache, log)
        models[0].sin = sin
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return models[0].sin
    }
    /** [def] with Non Pavebo and without the Praetor's Beacon of Corruption, which adds a Sin Marker of its own when it Activates. */
    private fun pavebear(def: String) = with(def, "non-pavebo").let { it.copy(abilities = it.abilities - "beacon-of-corruption") }
    private val trench = (0 until 30).flatMap { x -> (1..3).map { p(x, it) to Terrain.TRENCH } }.toMap()
    private val banks = (0 until 30).flatMap { listOf(p(it, 0), p(it, 4)) }.toSet()

    @Test fun `a trench floor is Open terrain unless the model touches the wall`() {
        assertEquals(2, pavebo(p(5, 2), terrain = trench, raised = banks), "Court p.17: clear of both walls in the corridor")
        assertEquals(0, pavebo(p(5, 1), terrain = trench, raised = banks), "Court p.17: in contact with the trench wall")
    }

    @Test fun `only a terrain piece as wide as the base and in contact with it shelters`() {
        assertEquals(2, pavebo(p(5, 2), terrain = mapOf(p(6, 2) to Terrain.COVER)), "Court p.17: one barrel is narrower than a 50mm base")
        assertEquals(0, pavebo(p(5, 2), terrain = (1..3).associate { p(6, it) to Terrain.COVER }), "Court p.17: sandbags as wide as its base")
        assertEquals(2, pavebo(p(5, 2), terrain = (1..3).associate { p(7, it) to Terrain.COVER }), "Court p.17: the obstacle is not touched")
    }

    @Test fun `the COVER Keyword of Battlekit or Fortify is no terrain piece`() {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = listOf(ModelState(0, 0, 0, pavebear("praetor"), p(5, 2)), ModelState(1, 1, 1, data.model("lieutenant"), p(28, 2)))
        val g = GameState(data, b, models, 5, cache, log)
        models[0].fortified = true
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        assertEquals(2, models[0].sin, "Court p.17")
    }

    @Test fun `Difficult ground and non-ELITE models gain nothing and 6 markers is the most`() {
        val rough = (0 until 30).flatMap { x -> (0 until 5).map { p(x, it) to Terrain.DIFFICULT } }.toMap()
        assertEquals(0, pavebo(p(5, 2), terrain = rough), "Court p.17: not Open terrain")
        assertEquals(0, pavebo(p(5, 2), def = "yoke-fiend"), "Court p.17: ELITE only")
        assertEquals(6, pavebo(p(5, 2), sin = 5), "Court, SIN MARKERS: never more than 6")
    }

    @Test fun `a spell cannot be paid with the markers of another friend that has a Goetic Power`() {
        val g = game(Triple(0, with("sorcerer", "non-pavebo", "black-heart"), p(2, 2)), Triple(0, with("hell-knight", "non-pavebo", "black-heart"), p(5, 2)),
            Triple(0, with("yoke-fiend", "non-pavebo"), p(8, 2)), Triple(1, data.model("lieutenant"), p(20, 2)))
        val (sorcerer, knight, fiend) = g.models
        sorcerer.sin = 1; knight.sin = 3; fiend.sin = 2
        assertEquals(0, g.spellUnits(knight, 0, sorcerer), "Court p.17")
        assertEquals(1, g.spellUnits(sorcerer, 0, sorcerer), "its own")
        assertEquals(2, g.spellUnits(fiend, 0, sorcerer), "a friend with no Goetic Power")
        assertEquals(3, g.spellBlood(0, sorcerer))
        assertEquals(3 + 2, g.spellBlood(0, knight), "the Knight pays with its own and the Fiend's, not the Sorcerer's")
    }

    @Test fun `in Pride a power a model always has locks its markers too`() {
        // Court p.17: "any Goetic Powers"; a Hell Knight's Blood Magic (p.12), a Sorcerer's Burning Inferno (p.11) and the Hunter's three (p.13) are Goetic Powers
        for (holder in listOf("hell-knight", "sorcerer", "hunter-left-hand-path")) {
            val g = game(Triple(0, with("sorcerer", "non-pavebo"), p(2, 2)), Triple(0, with(holder, "non-pavebo"), p(5, 2)), Triple(1, data.model("lieutenant"), p(20, 2)))
            val (caster, friend) = g.models
            caster.sin = 0; friend.sin = 3
            assertEquals(0, g.spellUnits(friend, 0, caster), "$holder keeps its markers from another caster")
            assertEquals(3, g.spellUnits(friend, 0, friend), "$holder pays for itself with all of them")
        }
    }

    @Test fun `in Pride a model with no Goetic Power pays for any caster`() {
        // Court p.17 locks only the markers next to models with a Goetic Power
        for (payer in listOf("yoke-fiend", "praetor")) {
            val g = game(Triple(0, with("sorcerer", "non-pavebo"), p(2, 2)), Triple(0, pavebear(payer), p(5, 2)), Triple(1, data.model("lieutenant"), p(20, 2)))
            val (caster, friend) = g.models
            caster.sin = 0; friend.sin = 3
            assertEquals(3, g.spellUnits(friend, 0, caster), payer)
        }
    }
}
