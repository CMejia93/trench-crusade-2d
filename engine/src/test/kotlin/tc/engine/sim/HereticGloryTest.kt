package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-37: the Heretics' campaign Glory Items in a match (Rulebook pp.67-73). */
class HereticGloryTest {
    private val data = TestShared.data
    private val w = 40; private val h = 16

    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun board(heights: Map<Pos, Int> = emptyMap(), features: List<TerrainFeature> = emptyList()) =
        Board(w, h, List(w * h) { Terrain.OPEN }, List(w * h) { heights[Pos(it % w, it / w)] ?: 0 }, features = features)
    private fun game(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, board: Board = board(), activate: Boolean = true): GameState {
        val g = GameState(data, board, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(1)); if (activate) g.beginActivation(g.models[0])
        return g
    }
    private fun sixes(n: Int = 60) = ScriptedRng(List(n) { 6 })
    private fun ones(n: Int = 60) = ScriptedRng(List(n) { 1 })

    // ---------- Armour of Cobar ----------
    @Test fun `Armour of Cobar - minus 3 to the Injury Roll and minus 1 DICE on the Dash (Rulebook p67)`() {
        val g = game(t(0, "heretic-priest+armour-of-cobar", 5), t(0, "heretic-priest", 5, 9), t(1, "yeoman+bolt-action-rifle", 9))
        fun mod(m: ModelState) = g.cache.get(g.attackContext(g.models[2], data.weapon("bolt-action-rifle"), m)).first.spec.injMod
        assertEquals(-3, mod(g.models[0]))
        assertEquals(g.dashDiceParts(g.models[1]).sumOf { it.second } - 1, g.dashDiceParts(g.models[0]).sumOf { it.second })
    }

    @Test fun `Lead to Death - a Blessing Marker for each friendly model taken Out (Rulebook p67)`() {
        val g = game(t(0, "heretic-priest+armour-of-cobar", 5), t(0, "heretic-trooper", 9), t(0, "heretic-trooper", 9, 9), t(1, "yeoman", 30))
        val (cobar, one, two, foe) = g.models; val start = cobar.blessing
        for (m in listOf(one, two, foe)) { m.status = Status.OUT; g.onOut(m) }
        assertEquals(start + 2, cobar.blessing, "two friends, and not the enemy")
    }

    // ---------- Demonic Aura Grenade ----------
    private val aura = data.weapon("demonic-aura-grenade")

    @Test fun `Deadly Light - Injury Rolls place twice the Blood Markers (Rulebook p69)`() {
        for ((id, n) in listOf("demonic-aura-grenade" to 2, "bolt-action-rifle" to 1)) {
            val g = game(t(0, "heretic-trooper+demonic-aura-grenade+bolt-action-rifle", 5), t(1, "trench-pilgrim", 11))
            g.resolveAttack(g.models[0], data.weapon(id), g.models[1], ScriptedRng(List(30) { 2 }), skipHit = true)
            assertEquals(Status.ACTIVE, g.models[1].status); assertEquals(n, g.models[1].blood, id)
        }
        assertEquals(3, blastOf()); assertEquals(8, aura.range)
        for (tag in listOf("ASSAULT", "GRENADE", "FUMBLE", "SCATTER")) assertTrue(tag in aura.tags, tag)
    }
    private fun blastOf() = game(t(0, "heretic-trooper", 5), t(1, "yeoman", 30)).blastRadius(aura)

    @Test fun `Deadly Light - terrain in the way saves nobody within 3 inches (Rulebook p69)`() {
        val wall = (0 until h).associate { Pos(13, it) to 6 }
        val g = game(t(0, "heretic-trooper+demonic-aura-grenade", 5), t(1, "yeoman", 12), t(1, "yeoman", 14), board = board(wall))
        val (a, near, behind) = g.models
        assertFalse(g.sees(near, behind))
        fun hit(id: String) = g.blastHits(near.pos, 3, a, target = near, w = data.weapon(id)).map { it.first.id }.toSet()
        assertEquals(setOf(1, 2), hit("demonic-aura-grenade")); assertEquals(setOf(1), hit("frag-grenade"))
        assertEquals(setOf(1, 2), g.weaponArea(a, aura, near)!!.affected.map { it.model.id }.toSet(), "the preview shows it too")
    }

    // ---------- Executioner's Axe ----------
    @Test fun `Executioner's Axe - 2-Handed, +2 INJURY DICE, CLEAVE 2 and CRITICAL (Rulebook p70)`() {
        val g = game(t(0, "heretic-trooper+executioners-axe", 5), t(1, "yeoman", 6))
        val axe = data.weapon("executioners-axe")
        assertEquals(2, axe.hands); assertEquals(2, g.cleaveCount(axe)); assertTrue("CRITICAL" in axe.tags)
        assertEquals(2, g.cache.get(g.attackContext(g.models[0], axe, g.models[1])).first.spec.injDice)
    }

    // ---------- The Mark of Cain ----------
    @Test fun `Retribution - the attacker gets as many Blood Markers as it placed (Rulebook p73)`() {
        val g = game(t(0, "yeoman+bolt-action-rifle", 5), t(1, "heretic-priest+mark-of-cain", 12))
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first(), ScriptedRng(listOf(4, 4, 4) + List(40) { 3 }))
        assertTrue(g.models[1].blood > 0); assertEquals(g.models[1].blood, g.models[0].blood)
    }

    @Test fun `Retribution - two Marks do not answer each other, and only ACTIONs count (Rulebook p73)`() {
        val g = game(t(0, "heretic-priest+mark-of-cain", 5), t(1, "heretic-priest+mark-of-cain", 12))
        g.addBlood(g.models[1], 1); assertEquals(0, g.models[0].blood, "no ACTION")
        g.cainOwed = 0; g.addBlood(g.models[1], 2, g.models[0]); g.retribution(g.models[0])
        assertEquals(2, g.models[0].blood); assertEquals(3, g.models[1].blood)
    }
}
