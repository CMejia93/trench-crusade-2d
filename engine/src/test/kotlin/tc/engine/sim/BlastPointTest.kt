package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.dice.SuccessRoll
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * BLAST weapons aimed at a point (Rulebook p.24, BLAST X": "The target can either be an enemy model or a visible point on the battlefield or on a terrain
 * piece"; p.38: "Unlike other Weapons with the BLAST Keyword, Grenades that have the BLAST Keyword cannot target a point on the battlefield (they can only
 * target an enemy model)"). Finding F3 of commit120.
 */
class BlastPointTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun m(key: String) = data.model(key)
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, wall: Pos? = null, log: MutableList<String> = ArrayList()): GameState {
        val b = Board(30, 12, List(360) { i -> if (wall != null && i == wall.y * 30 + wall.x) Terrain.WALL else Terrain.OPEN }, null)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private val launcher get() = data.weapon("grenade-launcher")
    private val shooter get() = m("feldkaplan+grenade-launcher")
    /** Shooter at (2,5), two enemies 4" apart around (14,5), a third far away. */
    private fun pair(log: MutableList<String> = ArrayList(), wall: Pos? = null) = game(
        Triple(0, shooter, p(2, 5)), Triple(1, m("azeb-skirmisher"), p(12, 5)), Triple(1, m("azeb-skirmisher"), p(16, 5)),
        Triple(1, m("azeb-skirmisher"), p(26, 10)), wall = wall, log = log)

    @Test fun `only BLAST weapons that are not Grenades can target a point - Rulebook p24 p38`() {
        val g = pair()
        assertTrue(g.pointBlast(launcher))
        assertTrue(g.pointBlast(data.weapon("murad-bombard")))
        for (id in listOf("frag-grenade", "gas-grenade", "satchel-charge")) assertFalse(g.pointBlast(data.weapon(id)), id)
        assertFalse(g.pointBlast(data.weapon("jezzail")), "no BLAST")
    }

    @Test fun `a point must be free, in range, in Line of Sight and not a wall - Rulebook p24`() {
        val g = pair(wall = p(8, 7))
        val a = g.models[0]
        assertTrue(g.canShootPoint(a, launcher, p(14, 5)))
        assertFalse(g.canShootPoint(a, launcher, p(12, 5)), "a model stands there: target the model")
        assertFalse(g.canShootPoint(a, launcher, p(8, 7)), "a wall")
        assertFalse(g.canShootPoint(a, launcher, p(14, 9)), "behind the wall")
        val far = game(Triple(0, shooter, p(0, 0)), Triple(1, m("azeb-skirmisher"), p(10, 0)))
        assertTrue(launcher.range!! < 40)
        assertFalse(GameState(data, Board(60, 12, List(720) { Terrain.OPEN }, null), far.models, 5, cache, null).let { gg ->
            gg.startTurn(SeededRng(1)); gg.beginActivation(gg.models[0]); gg.canShootPoint(gg.models[0], launcher, p(launcher.range!! + 1, 0)) }, "out of range")
        val frag = game(Triple(0, m("feldkaplan+frag-grenade"), p(2, 5)), Triple(1, m("azeb-skirmisher"), p(6, 5)))
        assertFalse(frag.canShootPoint(frag.models[0], data.weapon("frag-grenade"), p(6, 6)), "a Grenade targets only an enemy model")
        assertFailsWith<IllegalArgumentException> { frag.apply(Action.Shoot(-1, "frag-grenade", at = p(6, 6)), ScriptedRng(List(20) { 4 })) }
    }

    @Test fun `a hit at a point makes an Injury Roll for every model in the blast with Line of Sight to it - Rulebook p24`() {
        val log = ArrayList<String>()
        val g = pair(log)
        g.apply(Action.Shoot(-1, "grenade-launcher", at = p(14, 5)), ScriptedRng(List(4) { 6 } + List(40) { 1 }))   // 6+6: a hit, then 1s for the Injury Rolls
        assertTrue(log.any { "at a point on the battlefield, 14,5" in it }, log.joinToString("\n"))
        val injured = log.count { "Grenade Launcher" in it && ("Azeb" in it) }
        assertTrue(injured >= 2, log.joinToString("\n"))
        assertTrue(g.act.shot)
        assertTrue(log.none { "strays" in it }, "no shooting-into-melee roll for a point")
    }

    @Test fun `a miss at a point without SCATTER hits nobody - Rulebook p24`() {
        val log = ArrayList<String>()
        val g = pair(log)
        g.apply(Action.Shoot(-1, "grenade-launcher", at = p(14, 5)), ScriptedRng(List(4) { 1 }))
        assertTrue(log.any { "misses the point" in it }, log.joinToString("\n"))
        assertTrue(g.models.all { it.status == Status.ACTIVE })
    }

    @Test fun `a Bombard at a point takes everyone in the blast Down - Sultanate p9`() {
        val g = game(Triple(0, m("brazen-bull+murad-bombard"), p(2, 5)), Triple(1, m("azeb-skirmisher"), p(12, 5)), Triple(1, m("azeb-skirmisher"), p(16, 5)))
        g.apply(Action.Shoot(-1, "murad-bombard", at = p(14, 5)), ScriptedRng(List(6) { 6 }))
        assertEquals(Status.DOWN, g.models[1].status)
        assertEquals(Status.DOWN, g.models[2].status)
    }

    @Test fun `the preview of a point lists the models caught with the chance of the hit times their Injury Roll`() {
        val g = pair()
        val area = g.pointArea(g.models[0], launcher, p(14, 5))
        assertEquals(setOf(1, 2), area.affected.map { it.model.id }.toSet())
        assertTrue(area.affected.all { it.role == AreaRole.BLAST })
        val pHit = SuccessRoll.passChance(cache.get(g.pointContext(g.models[0], launcher, p(14, 5))).first.spec.hitNet).toDouble()
        for (r in g.areaOdds(g.models[0], launcher, area)) { assertEquals(pHit, r.pHit, 1e-9); assertTrue(r.pDown <= pHit) }
    }

    @Test fun `a point ignores the cover a model target would have - Rulebook p24`() {
        val g = pair()
        val point = cache.get(g.pointContext(g.models[0], launcher, p(14, 5))).first.spec.hitNet
        val model = cache.get(g.attackContext(g.models[0], launcher, g.models[1])).first.spec.hitNet
        assertEquals(model, point, "open ground, same range band: the same dice")
    }

    @Test fun `the AI aims between two enemies when the blast catches both`() {
        val g = pair()
        val shots = g.pointShots()
        assertTrue(shots.isNotEmpty())
        val best = shots.first()
        assertEquals(setOf(1, 2), g.pointArea(g.models[0], launcher, best.at!!).affected.map { it.model.id }.toSet())
        val pick = HeuristicAi(Personality.AGGRESSIVE).pickAction(g, g.legalActions(), SeededRng(3))
        assertTrue(pick is Action.Shoot && pick.at != null, "picked $pick")
    }

    @Test fun `no point shot catches a friend`() {
        val g = game(Triple(0, shooter, p(2, 5)), Triple(1, m("azeb-skirmisher"), p(12, 5)), Triple(0, m("azeb-skirmisher"), p(12, 6)))
        for (s in g.pointShots()) assertTrue(g.pointArea(g.models[0], launcher, s.at!!).affected.none { it.model.side == 0 })
    }
}
