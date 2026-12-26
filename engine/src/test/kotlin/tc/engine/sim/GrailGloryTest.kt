package tc.engine.sim

import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** RULES-37: the Black Grail's campaign Glory Items in a match (Rulebook pp.67-71). */
class GrailGloryTest {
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

    // ---------- Armour of the Fly ----------
    @Test fun `Armour of the Fly - Movement 8 and Flying, minus 2 and NEGATE SHRAPNEL (Rulebook p67)`() {
        val g = game(t(0, "plague-knight+armour-of-the-fly", 5), t(1, "yeoman+bolt-action-rifle", 9))
        val m = g.models[0]
        assertEquals(8, m.def.move); assertTrue("FLYING" in m.def.keywords); assertTrue(g.negates(m, "SHRAPNEL"))
        assertEquals(-2, g.cache.get(g.attackContext(g.models[1], data.weapon("bolt-action-rifle"), m)).first.spec.injMod)
    }

    @Test fun `Sucked Dry - one more Melee Attack right after the Fight, a hit places a Blood Marker (Rulebook p67)`() {
        fun fought(): GameState {
            val g = game(t(0, "plague-knight+armour-of-the-fly+trench-club", 5), t(1, "yeoman", 6))
            assertTrue(casts(g, SUCKED_DRY).isEmpty(), "not before the Fight")
            g.apply(g.legalActions().filterIsInstance<Action.Fight>().first(), ones())
            return g
        }
        val g = fought(); val foe = g.models[1]; assertEquals(0, foe.blood)
        assertEquals(1 + g.models[0].def.melee!!, g.cache.get(g.attackContext(g.models[0], SUCKED_DRY_ATTACK, foe)).first.spec.hitNet)
        val taken = g.act.taken
        g.apply(casts(g, SUCKED_DRY).single(), sixes())
        assertEquals(1, foe.blood); assertEquals(Status.ACTIVE, foe.status, "no Injury Roll"); assertEquals(taken, g.act.taken, "no ACTION of its own")
        assertTrue(casts(g, SUCKED_DRY).isEmpty()); assertTrue(g.legalActions().none { it is Action.Fight }, "the Fight ACTION is over")
        val missed = fought(); missed.apply(casts(missed, SUCKED_DRY).single(), ones()); assertEquals(0, missed.models[1].blood)
    }

    // ---------- Beelzebub's Embrace ----------
    private val embrace = "plague-knight+beelzebubs-embrace"

    @Test fun `Many-Legged Form - CLEAVE 4 without a weapon, the fourth hit takes a small base Out (Rulebook p68)`() {
        // the first three attacks hit and wound nobody; the fourth makes no Injury Roll
        val dice = ScriptedRng(List(3) { listOf(4, 4, 1, 1) }.flatten() + List(40) { 4 })
        val g = game(t(0, embrace, 5), t(1, "yeoman", 6)); val foe = g.models[1]
        val w = data.weapon(EMBRACE_ATTACK); assertEquals(4, g.cleaveCount(w)); assertTrue(g.meleeWeapons(g.models[0]).any { it.id == EMBRACE_ATTACK })
        g.apply(Action.Fight(1, EMBRACE_ATTACK), dice)
        assertEquals(Status.OUT, foe.status, g.log!!.toString()); assertEquals(1, g.models[0].kills)
        assertTrue(g.log!!.any { "Many-Legged Form" in it })
    }

    @Test fun `Many-Legged Form - not on a base over 32mm, nor when one attack misses (Rulebook p68)`() {
        val big = data.models.values.first { it.faction == "New Antioch" && it.baseMm > 32 }.id
        val g = game(t(0, embrace, 5), t(1, big, 7))
        g.embraced = 1; g.embraceHits = 3
        g.resolveAttack(g.models[0], data.weapon(EMBRACE_ATTACK), g.models[1], ScriptedRng(List(40) { 1 }), skipHit = true)
        assertTrue(g.models[1].alive)
        val m = game(t(0, embrace, 5), t(1, "yeoman", 6))
        m.apply(Action.Fight(1, EMBRACE_ATTACK), ScriptedRng(listOf(1, 1) + List(60) { 1 }))
        assertTrue(m.models[1].alive); assertTrue(m.log!!.none { "Many-Legged Form" in it })
    }

    // ---------- Blessings of Beelzebub ----------
    private fun lord(vararg ms: Triple<Int, String, Pos>, pick: Int) = game(t(0, "lord-of-tumours+blessings-of-beelzebub", 3), *ms).also { g -> g.beelzebubsGifts { _, _ -> pick } }

    @Test fun `Favoured Strain - the player chooses one, the AI the one most models have (Rulebook p68)`() {
        val g = game(t(0, "lord-of-tumours+blessings-of-beelzebub", 3), t(0, "grail-thrall+leech-grip", 8), t(0, "grail-thrall+leech-grip", 8, 9), t(1, "yeoman", 30))
        g.beelzebubsGifts { _, c -> assertEquals(4, c.options.size); c.suggested }
        assertEquals("leech-grip", g.favouredStrain[0]); assertEquals(null, g.favouredStrain[1])
        assertEquals("bolgias-gut", lord(t(1, "yeoman", 30), pick = 3).favouredStrain[0])
    }

    @Test fun `Bolgias Gut Favoured - Burst without its minus 1 INJURY DICE (Rulebook p68)`() {
        val g = lord(t(0, "grail-thrall+bolgias-gut", 8), t(1, "yeoman", 10), pick = 3); val (_, thrall, foe) = g.models
        fun dice(w: tc.engine.data.WeaponDef) = g.cache.get(g.attackContext(thrall, w, foe)).first.spec.injDice
        assertEquals(dice(GUT_BURST) + 1, dice(g.gutBurst(thrall)))
        g.favouredStrain[0] = "leech-grip"; assertEquals(GUT_BURST, g.gutBurst(thrall))
    }

    @Test fun `Hellfly Host Favoured - Undead Fortitude, not against FIRE (Rulebook p68)`() {
        val g = game(t(0, "lord-of-tumours+blessings-of-beelzebub", 3), t(0, "corpse-guard+hellfly-host", 8), t(1, "yeoman", 14))
        val (_, m, foe) = g.models
        fun inj(w: String) = g.attackContext(foe, data.weapon(w), m).injParts.sumOf { it.second }
        val before = inj("bolt-action-rifle") to inj("flamethrower"); g.favouredStrain[0] = "hellfly-host"
        val own = if ("undead-fortitude" in m.def.abilities) 0 else 1
        assertEquals(before.first - own, inj("bolt-action-rifle")); assertEquals(before.second, inj("flamethrower"))
    }

    @Test fun `Leech Grip Favoured - D3 Blood Markers on a Retreat (Rulebook p68)`() {
        for ((strain, n) in listOf(2 to 3, 0 to 1)) {
            val g = game(t(1, "yeoman", 9), t(0, "lord-of-tumours+blessings-of-beelzebub", 3), t(0, "grail-thrall+leech-grip", 8))
            g.beelzebubsGifts { _, _ -> strain }; g.models[2].status = Status.DOWN   // no free strike: only the grip
            g.apply(g.legalActions().filterIsInstance<Action.Retreat>().first(), sixes())
            assertEquals(n, g.models[0].blood)
        }
    }

    @Test fun `Tapeworm Throng Favoured - minus 1 DICE at Long Range too (Rulebook p68)`() {
        val g = lord(t(0, "grail-thrall+tapeworm-throng", 8), t(1, "yeoman+bolt-action-rifle", 28), pick = 1); val (_, m, foe) = g.models
        fun hit() = g.attackContext(foe, data.weapon("bolt-action-rifle"), m).hitParts.sumOf { it.second }
        val with = hit(); g.favouredStrain[0] = null
        assertEquals(hit() - 1, with)
    }

    // ---------- Cup of Filth ----------
    @Test fun `Drink from the Cup - up to 4 Thralls or 1 ELITE model, +1 DICE on the Dash (Rulebook p69)`() {
        val ms = arrayOf(t(0, "plague-knight+cup-of-filth", 3)) + Array(5) { t(0, "grail-thrall", 6, 1 + it * 3) } + t(1, "yeoman", 30)
        val g = game(*ms); g.beelzebubsGifts { _, c -> c.suggested }
        assertEquals(4, g.drankFilth.size); assertTrue(0 !in g.drankFilth)
        val (dry, wet) = g.models.filter { it.def.id == "grail-thrall" }.partition { it.id !in g.drankFilth }
        assertEquals(g.dashDiceParts(dry.first()).sumOf { it.second } + 1, g.dashDiceParts(wet.first()).sumOf { it.second })
        val e = game(*ms); e.beelzebubsGifts { _, _ -> 0 }; assertEquals(setOf(0), e.drankFilth.toSet(), "an ELITE model drinks alone")
        val none = game(*ms); none.beelzebubsGifts { _, c -> c.options.lastIndex }; assertTrue(none.drankFilth.isEmpty())
    }

    @Test fun `both are asked before anybody deploys (Rulebook pp68-69)`() {
        val a = Warband("a", listOf("lord-of-tumours+blessings-of-beelzebub", "plague-knight+cup-of-filth", "grail-thrall+leech-grip", "grail-thrall", "grail-thrall")); val b = Warband("b", listOf("lieutenant", "yeoman"))
        val g = Simulator.newGameUndeployed(data, TestShared.cache, a, b, true, Scenario.I, ArrayList())
        Deployment.run(g, SeededRng(3), humanSide = null) { error("no human") }
        assertEquals("leech-grip", g.favouredStrain[0]); assertEquals(3, g.drankFilth.size)
    }

    // ---------- Locust Spitter ----------
    @Test fun `Devouring Swarm - from model to model until the 18 inches are spent, friends too (Rulebook p71)`() {
        val g = game(t(0, "plague-knight+locust-spitter", 2), t(1, "yeoman", 12), t(0, "corpse-guard", 15), t(1, "yeoman", 18), t(1, "yeoman", 27))
        val w = data.weapon(LOCUST_SPITTER); val a = g.models[0]
        assertEquals(18, w.range); assertEquals(2, w.hands)
        assertEquals(listOf(2, 3), g.swarmPath(a, w, g.models[1]).map { it.id })
        assertEquals(setOf(1, 2, 3), g.weaponArea(a, w, g.models[1])!!.affected.map { it.model.id }.toSet())
        val odds = g.areaOdds(a, w, g.weaponArea(a, w, g.models[1])!!); assertTrue(odds.all { it.pHit == odds[0].pHit })
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first { it.targetId == 1 }, ScriptedRng(listOf(6, 6, 6) + List(60) { 2 }))
        assertEquals(2, g.log!!.count { "Devouring Swarm" in it })
    }

    @Test fun `Devouring Swarm - a miss goes nowhere (Rulebook p71)`() {
        val g = game(t(0, "plague-knight+locust-spitter", 2), t(1, "yeoman", 12), t(1, "yeoman", 15))
        g.apply(g.legalActions().filterIsInstance<Action.Shoot>().first { it.targetId == 1 }, ones())
        assertEquals(0, g.log!!.count { "Devouring Swarm" in it }); assertEquals(0, g.models[2].blood)
    }
}
