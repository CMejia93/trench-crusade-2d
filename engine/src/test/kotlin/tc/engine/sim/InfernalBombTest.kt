package tc.engine.sim

import tc.engine.data.Stat
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-6: the Infernal Bomb's own rules, Infernal Strike, Mighty Explosion and Duck (Heretic Legions V1.1 p.12; Sea Hag, Heretic Naval Raiders V1.1 p.34). */
class InfernalBombTest {
    private val data = TestShared.data
    private val bomb = data.weapon("infernal-bomb")

    /** A 40 x [h] table, open but for [pieces]: obstacles of the given height. The first model is Activated. */
    private fun game(vararg ms: Triple<Int, String, Pos>, h: Int = 14, pieces: Map<Pos, Int> = emptyMap()): GameState {
        val at = { i: Int -> Pos(i % 40, i / 40) }
        val b = Board(40, h, List(40 * h) { if (at(it) in pieces) Terrain.COVER else Terrain.OPEN }, obstacles = List(40 * h) { pieces[at(it)] ?: 0 })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun dice(vararg d: Int) = ScriptedRng(d.toList() + 6)
    /** Every scripted die but the closing 6 was rolled: the number of dice is part of the rule. */
    private fun ScriptedRng.spent() { assertEquals(6, nextInt(6) + 1); assertTrue(runCatching { nextInt(6) }.isFailure, "fewer dice rolled than scripted") }
    private fun deadly(g: GameState, a: ModelState, t: ModelState, blastAt: Pt? = null) = g.cache.get(g.attackContext(a, bomb, t, blastAt = blastAt)).first.spec.deadly
    private fun duck(g: GameState, a: ModelState, t: ModelState, blastAt: Pt) = g.attackContext(a, bomb, t, blastAt = blastAt).injParts.filter { it.first.startsWith("Duck") }.sumOf { it.second }

    @Test fun `a hit - DEADLY on the target only, which flies from the Witch, the others from the target (p12)`() {
        val g = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25), t(1, "yeoman", 25, 7))
        // hit 8; target 3D6 = 3 (Minor Hit), D3 = 2; the other 2D6 = 2 (Minor Hit), D3 = 3
        val rng = dice(4, 4, 1, 1, 1, 3, 1, 1, 6)
        g.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent()
        assertEquals(listOf(Pos(27, 5), Pos(25, 10)), g.models.drop(1).map { it.pos })
    }

    @Test fun `a scatter onto a base - DEADLY on that model, blown from the Witch, the others from the point (p12)`() {
        // a table 1 inch wide: the 2 rolled scatters the bomb 5 inches and only one way stays on the table
        val g = game(t(0, "artillery-witch", 0, 0), t(1, "yeoman", 4, 0), t(1, "yeoman", 9, 0), t(1, "yeoman", 7, 0), h = 1)
        val rng = dice(1, 1, 1, 1, 1, 5, 1, 1, 2)
        g.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent()
        assertEquals(listOf(Pos(4, 0), Pos(12, 0), Pos(6, 0)), g.models.drop(1).map { it.pos })
    }

    @Test fun `a hit on a point of the battlefield strikes nobody directly (p12)`() {
        val g = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25))
        val rng = dice(4, 4, 1, 1, 3)
        g.doShootPoint(g.models[0], Pos(25, 7), bomb, rng)
        rng.spent()
        assertEquals(Pos(25, 3), g.models[1].pos)
    }

    // ---- RULES-10: Choking Gas (Gas Bombs, Heretic Legions p.16) splits its victims the same way; -1 INJURY DICE: 3 dice, the 2 lowest kept ----
    private val gasWitch = "artillery-witch+~infernal-bomb+gas-bombs"

    @Test fun `Choking Gas - the target staggers from the Witch, the others from the target point (p16)`() {
        val g = game(t(0, gasWitch, 3), t(1, "yeoman", 25), t(1, "yeoman", 25, 7))
        val rng = dice(4, 4, 1, 1, 1, 3, 1, 1, 1, 6)
        g.apply(Action.Shoot(1, "gas-bombs"), rng)
        rng.spent()
        assertEquals(listOf(Pos(27, 5), Pos(25, 10)), g.models.drop(1).map { it.pos })
    }

    @Test fun `Choking Gas after a scatter - the model under the point staggers from the Witch, the others from the point (p16)`() {
        val g = game(t(0, gasWitch, 0, 0), t(1, "yeoman", 4, 0), t(1, "yeoman", 9, 0), t(1, "yeoman", 7, 0), h = 1)
        val rng = dice(1, 1, 1, 1, 1, 5, 1, 1, 1, 2)
        g.apply(Action.Shoot(1, "gas-bombs"), rng)
        rng.spent()
        assertEquals(listOf(Pos(4, 0), Pos(12, 0), Pos(6, 0)), g.models.drop(1).map { it.pos })
    }

    @Test fun `Infernal Strike needs an enemy target for the Witch (p12), not for the Sea Hag (Naval Raiders p34)`() {
        val g = game(t(0, "artillery-witch", 3), t(0, "sea-hag", 3, 8), t(0, "heretic-trooper", 20), t(1, "yeoman", 25))
        val (witch, hag, friend, foe) = g.models
        assertTrue(deadly(g, witch, foe)); assertTrue(deadly(g, hag, foe))
        assertFalse(deadly(g, witch, friend)); assertTrue(deadly(g, hag, friend))
        assertFalse(deadly(g, witch, foe, blastAt = Pt.centreOf(Pos(25, 7))), "caught in the BLAST only")
        assertTrue(Stat.DEADLY !in bomb.effects.map { it.stat })
    }

    @Test fun `Mighty Explosion moves a Down model, not one taken Out of Action, and never Climbs (p12)`() {
        val down = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25))
        down.models[1].status = Status.DOWN
        down.apply(Action.Shoot(1, "infernal-bomb"), dice(4, 4, 1, 1, 1, 6))
        assertEquals(Status.DOWN, down.models[1].status); assertEquals(Pos(28, 5), down.models[1].pos)

        val out = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25))
        val rng = dice(4, 4, 6, 6, 6)
        out.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent(); assertEquals(Status.OUT, out.models[1].status)

        val wall = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25), pieces = (0..13).associate { Pos(27, it) to 2 })
        wall.apply(Action.Shoot(1, "infernal-bomb"), dice(4, 4, 1, 1, 1, 6))
        assertEquals(Pos(26, 5), wall.models[1].pos, "a 2 inch wall stops it")
    }

    @Test fun `who a hit catches is settled before the target is blown away (Rulebook p24)`() {
        // 3 inches from where the target stood; after its 3 inch flight the model would be out of the blast
        val g = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25), t(1, "yeoman", 22))
        val rng = dice(4, 4, 1, 1, 1, 6, 1, 1, 1)
        g.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent(); assertEquals(listOf(Pos(28, 5), Pos(21, 5)), g.models.drop(1).map { it.pos })
    }

    @Test fun `Duck - minus 1 INJURY DICE behind a 1 inch wall towards the point, none with the wall behind the model (p12)`() {
        val ms = arrayOf(t(0, "artillery-witch", 3), t(1, "yeoman", 25), t(1, "yeoman", 25, 8))
        val before = game(*ms, pieces = (24..26).associate { Pos(it, 7) to 1 })
        val behind = game(*ms, pieces = (24..26).associate { Pos(it, 9) to 1 })
        for ((g, n) in listOf(before to -1, behind to 0)) {
            val (a, target, caught) = g.models
            assertEquals(n, duck(g, a, caught, target.at)); assertEquals(0, duck(g, a, target, target.at))
        }
        // a wall it does not touch does not help it
        val far = game(*ms, pieces = (24..26).associate { Pos(it, 6) to 1 })
        assertEquals(0, duck(far, far.models[0], far.models[2], far.models[1].at))
        // the roll itself: 3 dice, the 2 lowest kept, and the preview knows it
        val rng = dice(4, 4, 1, 1, 1, 1, 6, 1, 1, 1)
        fun odds(g: GameState) = g.areaOdds(g.models[0], bomb, g.blastArea(g.models[0], bomb, g.models[1], 3)).single { it.model === g.models[2] }.pOut
        assertTrue(odds(before) < odds(behind))
        before.apply(Action.Shoot(1, "infernal-bomb"), rng)
        rng.spent(); assertEquals(Status.ACTIVE, before.models[2].status)
    }

    @Test fun `IGNORE ELEVATED POSITION - no DICE for height with the Infernal Bomb and the Gas Bombs, a rifle keeps its own (p12, p16, Rulebook p21)`() {
        fun shot(key: String, weapon: String, high: Int, point: Boolean): tc.engine.rules.ResolvedAttack {
            val b = Board(40, 14, List(40 * 14) { Terrain.OPEN }, heights = List(40 * 14) { if (it % 40 < 6) high else 0 })
            val g = GameState(data, b, listOf(ModelState(0, 0, 0, data.model(key), Pos(3, 5)), ModelState(1, 1, 1, data.model("yeoman"), Pos(15, 5))), 5, TestShared.cache, ArrayList())
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            val w = data.weapon(weapon)
            return tc.engine.rules.Resolver.resolve(data, if (point) g.pointContext(g.models[0], w, Pos(15, 5)) else g.attackContext(g.models[0], w, g.models[1]))
        }
        for (point in listOf(false, true)) {
            for ((key, weapon) in listOf("artillery-witch" to "infernal-bomb", "sea-hag" to "infernal-bomb", "artillery-witch+~infernal-bomb+gas-bombs" to "gas-bombs")) {
                val level = shot(key, weapon, 0, point); val above = shot(key, weapon, 3, point)
                assertEquals(level.spec.hitNet, above.spec.hitNet, "$key, point: $point")
                assertTrue(above.lines.any { it.line.label == "Elevated position ignored" }, "the breakdown says so")
                assertTrue(level.lines.none { it.line.label == "Elevated position ignored" })
            }
            // the same 3 inches help a weapon without the Keyword
            assertEquals(shot("heretic-trooper+bolt-action-rifle", "bolt-action-rifle", 0, point).spec.hitNet + 1, shot("heretic-trooper+bolt-action-rifle", "bolt-action-rifle", 3, point).spec.hitNet)
        }
    }

    @Test fun `an Infernal Mine goes off as an Infernal Bomb at its marker, with no direct hit (Naval Raiders p34)`() {
        val g = game(t(0, "sea-hag+infernal-mine", 3), t(1, "yeoman", 25))
        val mk = GameState.InfernalMark(0, Pos(25, 7)); g.infernalMarks += mk
        val rng = dice(1, 1, 3)
        g.detonateInfernal(mk, rng)
        rng.spent(); assertEquals(Pos(25, 3), g.models[1].pos)
    }

    @Test fun `the target's preview and its explanation show the DEADLY roll`() {
        val g = game(t(0, "artillery-witch", 3), t(1, "yeoman", 25), t(1, "yeoman", 25, 7))
        val (a, target, caught) = g.models
        val r = g.cache.get(g.attackContext(a, bomb, target)).first
        assertTrue(r.lines.any { "Infernal Strike" in it.line.label })
        val odds = g.areaOdds(a, bomb, g.blastArea(a, bomb, target, 3)).associateBy { it.model }
        assertTrue(odds.getValue(target).pOut > odds.getValue(caught).pOut)
    }
}
