package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The odds shown for Success Roll ACTIONs and the models an area attack affects come from the same engine functions the resolver uses
 * (GameState.actionRoll, actionChance, weaponArea, castArea, areaOdds). docs/odds-and-area-preview-v1.1.md lists what is covered.
 */
class OddsPreviewTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)

    /** A 30 x 5 table; `special` puts other terrain on given cells (index y * 30 + x). */
    private fun game(special: Map<Pos, Terrain> = emptyMap(), vararg ms: Triple<Int, String, Pos>): GameState {
        val cells = List(150) { i -> special[Pos(i % 30, i / 30)] ?: Terrain.OPEN }
        val b = Board(30, 5, cells)
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }

    /** Runs `act` on a fresh game for each seed until `ok` accepts the roll events of that run; returns the events and the game. */
    private fun firstRun(make: () -> GameState, act: (GameState) -> Action, ok: (GameState, List<RollEvent>) -> Boolean): Pair<GameState, List<RollEvent>> {
        for (seed in 1L..400L) {
            val g = make()
            val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
            g.apply(act(g), SeededRng(seed))
            if (ok(g, ev)) return g to ev
        }
        error("no run in 400 seeds matched")
    }

    // ---------- (a) Success Roll ACTIONs ----------

    @Test
    fun `set mine shows the chance of 2D6 plus 2 DICE and the resolver rolls those dice - Sultanate p14`() {
        fun make() = game(mapOf(p(6, 2) to Terrain.COVER), Triple(0, "sultanate-sapper", p(5, 2)), Triple(1, "azeb-skirmisher", p(25, 2)))
        val g = make()
        val cast = g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "set-mine" }
        val roll = assertNotNull(g.actionRoll(g.models[0], cast))
        assertEquals(2, roll.net); assertEquals(false, roll.risky)
        assertEquals(SuccessRoll.passChance(2).toDouble(), g.actionChance(g.models[0], roll), 1e-12)
        // +2 DICE: 4 dice, the 2 highest kept. 1,1,1,6 keeps 6+1 = 7, a Success; 1,1,1,5 keeps 6, a Failure.
        val hit = make(); hit.apply(hit.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "set-mine" }, ScriptedRng(listOf(1, 1, 1, 6)))
        assertEquals(1, hit.mines.size)
        val miss = make(); miss.apply(miss.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "set-mine" }, ScriptedRng(listOf(1, 1, 1, 5)))
        assertEquals(0, miss.mines.size)
    }

    @Test
    fun `necrotic gaze shown chance matches the rolls - Mercenaries p13`() {
        // 14" away: long range for a 24" attack (-1 DICE), plus the Warlock's Ranged stat.
        fun make() = game(emptyMap(), Triple(0, "goetic-warlock", p(2, 2)), Triple(1, "azeb-skirmisher", p(16, 2)), Triple(1, "azeb-skirmisher", p(28, 4)))
        val g0 = make()
        val cast = g0.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "necrotic-gaze" && it.targetId == 1 }
        val roll = assertNotNull(g0.actionRoll(g0.models[0], cast))
        assertEquals(listOf("Ranged stat" to 1, "Long range (beyond 12\")" to -1), roll.parts)
        val shown = g0.actionChance(g0.models[0], roll)
        val n = 4000
        var ok = 0
        for (seed in 1L..n.toLong()) {
            val g = make()
            // the roll event says whether the gaze hit (Mortal Suffering may turn the Blood Marker into a Sin Marker on the Warlock)
            val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "necrotic-gaze" && it.targetId == 1 }, SeededRng(seed))
            if (ev.single().outcome == "BLOOD") ok++
        }
        val f = ok.toDouble() / n
        assertTrue(abs(f - shown) < 4 * sqrt(shown * (1 - shown) / n), "shown $shown, rolled $f")
    }

    @Test
    fun `aim odds come from the shared action roll - New Antioch p10`() {
        // the odds of Aim (+2 DICE, Risky) come from actionRoll, not from a second copy: New Antioch p.10
        val g = game(emptyMap(), Triple(0, "sniper-priest", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)))
        val aim = assertNotNull(g.legalActions().filterIsInstance<Action.Cast>().firstOrNull { it.spell == "aim" })
        val r = assertNotNull(g.actionRoll(g.models[0], aim))
        assertEquals(2, r.net); assertTrue(r.risky)
        assertEquals(SuccessRoll.passChance(2).toDouble(), g.specialTest(g.models[0], aim)!!.second, 1e-12)
    }

    // ---------- (b) who an area attack affects: the preview equals the resolver ----------

    /** Ids of the models the resolver rolled for in one run (each Injury Roll, Down or hit roll is an event naming its target). */
    private fun rolledFor(ev: List<RollEvent>) = ev.mapNotNull { it.targetId }.toSet()

    private fun infernoBoard(walls: Map<Pos, Terrain>) = game(walls,
        Triple(0, "sorcerer", p(2, 2)),           // 0 caster
        Triple(1, "azeb-skirmisher", p(14, 2)),   // 1 target
        Triple(1, "azeb-skirmisher", p(16, 2)),   // 2 enemy 2" from the target
        Triple(0, "wretched", p(17, 2)),          // 3 the caster's friend within 1" of enemy 2, outside the radius
        Triple(1, "azeb-skirmisher", p(25, 2)),   // 4 far away
    ).also { it.models[0].sin = 3 }

    @Test
    fun `burning inferno preview lists the models the blast hits - Court p11, Rulebook p24`() {
        for ((name, walls) in listOf(
            "open ground" to emptyMap(),
            "a wall between the target and enemy 2" to mapOf(p(15, 2) to Terrain.WALL),
            "the target in cover" to mapOf(p(13, 2) to Terrain.COVER),
        )) {
            val g0 = infernoBoard(walls)
            val cast = g0.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 2 && it.targetId == 1 }
            val preview = assertNotNull(g0.castArea(g0.models[0], cast)).affected.map { it.model.id }.toSet()
            val (_, ev) = firstRun({ infernoBoard(walls) }, { g -> g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 2 && it.targetId == 1 } }) { _, e ->
                e.firstOrNull()?.let { it.targetId == 1 && it.outcome != "MISS" } == true
            }
            assertEquals(preview, rolledFor(ev), name)
            if (walls.isEmpty()) assertEquals(setOf(1, 2, 3), preview, "target, enemy in the radius, friend within 1\" of it")
            if (walls.values.contains(Terrain.WALL)) assertTrue(2 !in preview && 3 !in preview, "no Line of Sight to the target: not hit, and so the friend is not either")
        }
    }

    @Test
    fun `burning inferno shown hit chance matches the rolls and its strength follows the sin paid - Court p11`() {
        val g0 = infernoBoard(emptyMap())
        val c1 = g0.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 1 && it.targetId == 1 }
        val c2 = g0.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 2 && it.targetId == 1 }
        assertEquals(1, g0.castArea(g0.models[0], c1)!!.radius)
        assertEquals(2, g0.castArea(g0.models[0], c2)!!.radius)
        val w = data.weapon("burning-inferno")
        val rows = g0.areaOdds(g0.models[0], w, g0.castArea(g0.models[0], c2)!!, 2, c2)
        val shown = rows.first { it.role == AreaRole.TARGET }.pHit
        assertEquals(cache.get(g0.attackContext(g0.models[0], w, g0.models[1], infernoPaid = 2)).second.pHit.toDouble(), shown, 1e-12)
        // the other models are hit only if the attack hits: their chance to be hit is the target's
        rows.filter { it.role != AreaRole.TARGET }.forEach { assertEquals(shown, it.pHit, 1e-12) }
        // 2 Sin Markers give ARMOUR PIERCING (the preview reads the same context the cast uses)
        assertTrue(g0.attackContext(g0.models[0], w, g0.models[1], infernoPaid = 2).forceArmourPiercing)
        assertTrue(!g0.attackContext(g0.models[0], w, g0.models[1], infernoPaid = 1).forceArmourPiercing)
        val n = 3000
        var hits = 0
        for (seed in 1L..n.toLong()) {
            val g = infernoBoard(emptyMap())
            val ev = ArrayList<RollEvent>(); g.rollListener = { ev += it }
            g.apply(g.legalActions().filterIsInstance<Action.Cast>().first { it.spell == "burning-inferno" && it.cost == 2 && it.targetId == 1 }, SeededRng(seed))
            if (ev.firstOrNull()?.outcome != "MISS") hits++
        }
        val f = hits.toDouble() / n
        assertTrue(abs(f - shown) < 4 * sqrt(shown * (1 - shown) / n), "shown $shown, rolled $f")
    }

    @Test
    fun `frag grenade preview equals the resolver's blast with friends and cover - Rulebook p24 and p37`() {
        fun make() = game(mapOf(p(9, 1) to Terrain.COVER),
            Triple(0, "yeoman+frag-grenade", p(3, 2)),
            Triple(1, "azeb-skirmisher", p(9, 2)),   // target, cover next to it
            Triple(1, "azeb-skirmisher", p(10, 3)),  // in the blast
            Triple(0, "yeoman", p(11, 4)),           // friend: 2" from the target (in the blast)
            Triple(1, "azeb-skirmisher", p(25, 2)))
        val g0 = make()
        val shot = g0.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "frag-grenade" && it.targetId == 1 }
        val preview = assertNotNull(g0.weaponArea(g0.models[0], data.weapon("frag-grenade"), g0.models[1])).affected.map { it.model.id }.toSet()
        assertEquals(setOf(1, 2, 3), preview)
        val (_, ev) = firstRun(::make, { g -> g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "frag-grenade" && it.targetId == 1 } }) { _, e ->
            e.firstOrNull()?.let { it.targetId == 1 && it.outcome != "MISS" && it.outcome != "FUMBLE" } == true
        }
        assertEquals(preview, rolledFor(ev))
        assertTrue(shot.targetId == 1)
    }

    @Test
    fun `greek fire preview equals the models the flames reach - Sultanate p9`() {
        fun make() = game(emptyMap(),
            Triple(0, "brazen-bull", p(3, 2)),
            Triple(1, "azeb-skirmisher", p(8, 2)),
            Triple(0, "wretched", p(10, 2)),          // a friend on the line
            Triple(1, "azeb-skirmisher", p(12, 3)),   // off the line
            Triple(1, "azeb-skirmisher", p(25, 2)))
        val g0 = make()
        val preview = assertNotNull(g0.weaponArea(g0.models[0], data.weapon("flame-cannon"), g0.models[1])).affected.map { it.model.id }.toSet()
        val (_, ev) = firstRun(::make, { g -> g.legalActions().filterIsInstance<Action.Shoot>().first { it.weaponId == "flame-cannon" && it.targetId == 1 } }) { _, _ -> true }
        assertEquals(preview, rolledFor(ev))
        assertTrue(2 in preview, "a friend on the line is caught")
    }

    @Test
    fun `swinging blow preview lists each enemy within 1 inch - Mercenaries p14`() {
        fun make() = game(emptyMap(),
            Triple(0, "sin-eater", p(5, 2)),
            Triple(1, "azeb-skirmisher", p(6, 2)),
            Triple(1, "azeb-skirmisher", p(5, 3)),
            Triple(0, "wretched", p(4, 2)),           // a friend within 1": not attacked
            Triple(1, "azeb-skirmisher", p(25, 2)))
        val g0 = make()
        val preview = assertNotNull(g0.weaponArea(g0.models[0], data.weapon("tenderiser-maul"), g0.models[1])).affected.map { it.model.id }.toSet()
        assertEquals(setOf(1, 2), preview)
        val (_, ev) = firstRun(::make, { g -> g.legalActions().filterIsInstance<Action.Fight>().first { it.weaponId == "tenderiser-maul" && it.targetId == 1 } }) { _, _ -> true }
        assertEquals(preview, rolledFor(ev))
    }

    @Test
    fun `bombard preview marks everyone but the target as taken down only - Sultanate p9`() {
        val g = game(emptyMap(), Triple(0, "brazen-bull+murad-bombard", p(2, 2)), Triple(1, "azeb-skirmisher", p(20, 2)), Triple(1, "azeb-skirmisher", p(22, 2)))
        val area = assertNotNull(g.weaponArea(g.models[0], data.weapon("murad-bombard"), g.models[1]))
        assertEquals(AreaRole.TARGET, area.affected.first { it.model.id == 1 }.role)
        assertEquals(AreaRole.DOWN_ONLY, area.affected.first { it.model.id == 2 }.role)
        assertTrue(area.scatter)
    }
}
