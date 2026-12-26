package tc.engine.sim

import tc.engine.campaign.MatchReport
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-37: the Pilgrims' campaign Glory Items in a match (Rulebook pp.67-75). */
class PilgrimGloryTest {
    private val data = TestShared.data
    private val w = 40; private val h = 16

    private class Pick(val answer: Int, val cell: (CellCard) -> Pos = { it.suggested }) : BloodChooser by NoChoice {
        val asked = ArrayList<String>()
        override fun choose(g: GameState, card: ChoiceCard): Int { asked += card.title; return answer }
        override fun chooseCell(g: GameState, card: CellCard): Pos { asked += card.title; return cell(card) }
    }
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
    private fun casts(g: GameState, id: String) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }

    // ---------- Armoured Sanctum ----------
    private fun sanctum(chooser: BloodChooser, key: String = "trench-pilgrim", x: Int = 12): GameState {
        val g = game(t(0, "war-prophet+armoured-sanctum", 3), t(0, key, x), t(1, "yeoman", 35), chooser = chooser, activate = false)
        g.board = g.board.withPieces(sanctumCells(Pos(8, 4))); g.sanctums += GameState.Sanctum(0, sanctumCells(Pos(8, 4)))
        return g
    }

    @Test fun `Place of Worship - an 80mm Impassable piece wholly within the Deployment Zone (Rulebook p67)`() {
        val g = game(t(0, "war-prophet+armoured-sanctum", 1), t(1, "yeoman", 35), activate = false)
        val spots = g.sanctumAnchors(0); val zone = Deployment.zoneCells(g, 0).toSet()
        assertTrue(spots.isNotEmpty()); assertTrue(spots.all { a -> sanctumCells(a).all { it in zone } })
        g.deploySanctum(g.models[0]) { it.suggested }
        val cells = g.sanctums.single().cells
        assertEquals(9, cells.size); assertTrue(cells.none { g.board.passable(it) }); assertTrue(g.models[0].pos !in cells)
        g.deploySanctum(g.models[0]) { it.suggested }
        assertEquals(1, g.sanctums.size, "it is no longer carried")
        assertFalse(g.gluttonyCanPick(g.models[0], SANCTUM))
        val kept = game(t(0, "war-prophet+armoured-sanctum", 1), t(1, "yeoman", 35), activate = false)
        kept.deploySanctum(kept.models[0]) { it.stay!! }
        assertTrue(kept.sanctums.isEmpty(), "the player may keep it")
    }

    @Test fun `Place of Worship - the deployment sets it up for the AI (Rulebook p67)`() {
        val a = Warband("a", listOf("war-prophet+armoured-sanctum", "trench-pilgrim", "trench-pilgrim")); val b = Warband("b", listOf("lieutenant", "yeoman"))
        val g = Simulator.newGameUndeployed(data, TestShared.cache, a, b, true, Scenario.I, ArrayList())
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertEquals(1, g.sanctums.size); assertEquals(emptyList(), g.invariantViolations())
    }

    @Test fun `Eat of His Flesh - a PILGRIM that ends its Activation within 1 inch loses 1 Blood Marker (Rulebook p68)`() {
        for ((key, x, left) in listOf(Triple("trench-pilgrim", 11, 1), Triple("trench-pilgrim", 13, 2))) {
            val g = sanctum(NoChoice, key, x); g.beginActivation(g.models[1]); g.models[1].blood = 2
            g.endActivation()
            assertEquals(left, g.models[1].blood, "$key at $x")
        }
        val foe = game(t(0, "yeoman", 11), t(1, "yeoman", 35))
        foe.sanctums += GameState.Sanctum(1, sanctumCells(Pos(8, 4))); foe.models[0].blood = 2; foe.endActivation()
        assertEquals(2, foe.models[0].blood, "not a PILGRIM")
    }

    @Test fun `Supplication under Fire - down by choice within 4 inches and blessed when next Activated (Rulebook p68)`() {
        val yes = Pick(1); val g = sanctum(yes, x = 14); val m = g.models[1]
        g.beginActivation(m); g.endActivation(SeededRng(1))
        assertEquals(Status.DOWN, m.status); assertEquals(0, m.blood, "nobody hurt it"); assertEquals(1, yes.asked.size)
        m.activated = false; val before = m.blessing
        g.beginActivation(m)
        assertEquals(before + 1, m.blessing); assertEquals(Status.ACTIVE, m.status)
        val far = Pick(1); val f = sanctum(far, x = 17); f.beginActivation(f.models[1]); f.endActivation()
        assertTrue(far.asked.isEmpty()); assertEquals(Status.ACTIVE, f.models[1].status)
        val ai = sanctum(NoChoice, x = 14); ai.beginActivation(ai.models[1]); ai.endActivation()
        assertEquals(Status.ACTIVE, ai.models[1].status)
    }

    // ---------- the weapons ----------
    @Test fun `Donkey's Jawbone - a 1-Handed Melee Weapon with +2 INJURY DICE (Rulebook p70)`() {
        val g = game(t(0, "castigator+donkeys-jawbone", 5), t(1, "yeoman", 6))
        val club = game(t(0, "castigator+trench-club", 5), t(1, "yeoman", 6))
        fun inj(g: GameState, id: String) = g.cache.get(g.attackContext(g.models[0], data.weapon(id), g.models[1])).first.spec.injDice
        assertEquals(inj(club, "trench-club") + 2, inj(g, "donkeys-jawbone")); assertEquals(1, data.weapon("donkeys-jawbone").hands)
    }

    @Test fun `Holy Grenade - Spirit of Vengeance against BLACK GRAIL and DEMONIC models (Rulebook p70)`() {
        val g = game(t(0, "trench-pilgrim+holy-grenade", 5), t(1, "heretic-trooper", 11), t(1, "hell-knight", 11, 9), t(1, "grail-thrall", 11, 1))
        val nade = data.weapon("holy-grenade")
        fun inj(i: Int) = g.cache.get(g.attackContext(g.models[0], nade, g.models[i])).first.spec.injDice
        assertEquals(listOf(0, 1), listOf(inj(1), inj(2))); assertEquals(0, inj(3), "+1, and -1 for Undead Fortitude")
        assertEquals(8, nade.range); assertEquals(2, g.blastRadius(nade))
        for (tag in listOf("ASSAULT", "SHRAPNEL", "GRENADE", "FUMBLE")) assertTrue(tag in nade.tags, tag)
    }

    // ---------- Horn of Joshua ----------
    /** A mound of 4 by 2 cells, [high]" high, its corner at 10,5. */
    private fun mound(high: Int, objective: Boolean = false): Board {
        val c = (10..13).flatMap { x -> (5..6).map { Pos(x, it) } }.toSet()
        return board(c.associateWith { high }, listOf(TerrainFeature("m", FeatureKind.RAISED_GROUND, "Mound", c, objectiveMarker = if (objective) Pos(10, 5) else null)))
    }

    @Test fun `Blow Thy Horn - an Injury Roll for each model in contact, and the piece is gone (Rulebook p70)`() {
        val g = game(t(0, "war-prophet+horn-of-joshua", 3), t(1, "yeoman", 9), t(0, "trench-pilgrim", 14, 6), t(1, "yeoman", 20), board = mound(2))
        val a = casts(g, HORN_OF_JOSHUA).single()
        assertEquals(1, g.actionRoll(g.models[0], a)!!.net); assertTrue(g.actionRoll(g.models[0], a)!!.risky)
        g.apply(a, ScriptedRng(listOf(6, 6, 6) + List(40) { 4 }))
        assertEquals(listOf(1, 1, 0), listOf(1, 2, 3).map { g.models[it].blood })
        assertEquals(0, g.board.heightAt(Pos(11, 5))); assertTrue(g.board.features.isEmpty())
        assertTrue(casts(g, HORN_OF_JOSHUA).isEmpty()); assertTrue(HORN_OF_JOSHUA in g.models[0].usedUp)
    }

    @Test fun `Blow Thy Horn - models on top Fall, a failure ends the Activation and keeps the Horn (Rulebook p70)`() {
        val g = game(t(0, "war-prophet+horn-of-joshua", 3), t(1, "yeoman", 11), board = mound(4))
        g.apply(casts(g, HORN_OF_JOSHUA).single(), ScriptedRng(listOf(6, 6, 6) + List(40) { 1 }))
        assertEquals(0, g.standHeight(g.models[1].pos, g.models[1])); assertTrue(g.log!!.count { "Yeoman#1" in it && "minor hit" in it } == 2, g.log!!.takeLast(8).toString())
        val f = game(t(0, "war-prophet+horn-of-joshua", 3), t(1, "yeoman", 11), board = mound(4))
        f.apply(casts(f, HORN_OF_JOSHUA).single(), ones())
        assertEquals(1, f.board.features.size); assertFalse(HORN_OF_JOSHUA in f.models[0].usedUp); assertTrue(f.act.ended)
        assertTrue(casts(game(t(0, "war-prophet+horn-of-joshua", 3), t(1, "yeoman", 30), board = mound(2, objective = true)), HORN_OF_JOSHUA).isEmpty(), "an objective stays")
        assertTrue(casts(game(t(0, "war-prophet+horn-of-joshua", 28), t(1, "yeoman", 30), board = mound(2)), HORN_OF_JOSHUA).isEmpty(), "beyond 12 inches")
    }

    // ---------- Trenchant Galero ----------
    @Test fun `Trenchant Galero - BLESSED 1 and Trenchant Defense (Rulebook p75)`() {
        val g = game(t(0, "yeoman+frag-grenade", 5), t(1, "castigator+trenchant-galero", 11), t(1, "castigator", 11, 9))
        val (a, hat, bare) = g.models
        assertEquals(1, hat.blessing - bare.blessing)
        fun parts(w: String, m: ModelState) = g.attackContext(a, data.weapon(w), m).injParts.sumOf { it.second }
        assertEquals(parts("frag-grenade", bare) - 1, parts("frag-grenade", hat)); assertEquals(parts("bolt-action-rifle", bare), parts("bolt-action-rifle", hat))
        assertTrue(g.negates(hat, "SHRAPNEL") && g.negates(hat, "FEAR"))
        val before = hat.blessing
        g.galeroBlessing(hat); assertEquals(before + 1, hat.blessing); g.galeroBlessing(bare); assertEquals(0, bare.blessing)
        val blast = g.log!!.size
        g.resolveAttack(a, data.weapon("frag-grenade"), hat, sixes(), skipHit = true)
        assertTrue(g.log!!.drop(blast).any { "Trenchant Defense" in it })
        val shot = g.log!!.size
        if (hat.alive) { g.resolveAttack(a, data.weapon("bolt-action-rifle"), hat, ones(), skipHit = true); assertFalse(g.log!!.drop(shot).any { "Trenchant Defense" in it }) }
    }

    // ---------- Writ of Absolution ----------
    private val prisoner = "ecclesiastic-prisoner+martyrdom-device"

    @Test fun `Words of Absolution - a Success Roll makes a Prisoner within 8 inches detonate (Rulebook p75)`() {
        val g = game(t(0, "war-prophet+writ-of-absolution", 3), t(0, prisoner, 10), t(1, "yeoman", 12), t(0, prisoner, 25))
        val a = casts(g, WRIT).single(); assertEquals(1, a.targetId); assertFalse(g.actionRoll(g.models[0], a)!!.risky)
        g.apply(a, ScriptedRng(listOf(6, 6) + List(60) { 4 }))
        assertTrue("martyrdom-device" in g.models[1].usedUp); assertTrue(g.models[2].blood >= 1)
        assertTrue(g.deviceMarkers.isEmpty(), "it was used"); assertFalse(g.act.ended)
        val f = game(t(0, "war-prophet+writ-of-absolution", 3), t(0, prisoner, 10), t(1, "yeoman", 12))
        f.apply(casts(f, WRIT).single(), ones())
        assertFalse("martyrdom-device" in f.models[1].usedUp)
    }

    @Test fun `Words of Absolution - a fallen Prisoner leaves a Marker that detonates once and is lost to the warband (Rulebook p75)`() {
        val g = game(t(0, "war-prophet+writ-of-absolution", 3), t(0, prisoner, 10), t(1, "yeoman", 12), t(1, "yeoman", 30))
        val p = g.models[1]; p.status = Status.OUT; g.onOut(p)
        assertEquals(Pos(10, 5), g.deviceMarkers.single().pos)
        assertEquals(listOf(1), casts(g, WRIT).map { it.targetId })
        g.apply(casts(g, WRIT).single(), ScriptedRng(listOf(6, 6) + List(60) { 4 }))
        assertTrue(g.deviceMarkers.isEmpty()); assertTrue(g.models[2].blood >= 1); assertEquals(0, g.models[3].blood)
        g.over = true
        val r = MatchReport.of(g, 0, listOf(70, 71), "them")
        assertEquals(listOf(71), r.gone); assertEquals(emptyList(), r.out)
        val none = game(t(0, "war-prophet", 3), t(0, prisoner, 10), t(1, "yeoman", 12)); none.models[1].status = Status.OUT; none.onOut(none.models[1])
        assertTrue(none.deviceMarkers.isEmpty(), "no Writ, no Marker")
    }

    @Test fun `Rhadamanthine Presence - +1 DICE on the Dash of a Prisoner within 8 inches (Rulebook p75)`() {
        val g = game(t(0, "war-prophet+writ-of-absolution", 3), t(0, prisoner, 10), t(0, prisoner, 25), t(0, "ecclesiastic-prisoner", 10, 9), t(1, "yeoman", 35))
        fun plus(i: Int) = g.dashDiceParts(g.models[i]).filter { "Rhadamanthine" in it.first }.sumOf { it.second }
        assertEquals(listOf(1, 0, 0), listOf(plus(1), plus(2), plus(3)))
    }
}
