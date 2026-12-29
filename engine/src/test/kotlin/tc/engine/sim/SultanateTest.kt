package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.rules.AttackContext
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Iron Sultanate in play (V1.1 compendium pp.8-26): Counter-Charge, the Iron Wall's Marksmanship / Siege Jezzail Teams / Sappers Corps, Flame Repellent,
 * Sandstorm, Thunderbolt of Alamut, Slashing Attack, 'Ilm al-Mizan, the School of Medicine, Philosophy, Poetry and Theology and Rapid Redeployment.
 */
class SultanateTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun heights(w: Int, h: Int, vararg hs: Triple<Int, Int, Int>): List<Int> { val a = IntArray(w * h); for ((x, y, v) in hs) a[y * w + x] = v; return a.toList() }
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, heights: List<Int>? = null, start: Boolean = true, log: MutableList<String>? = ArrayList()): GameState {
        val b = Board(30, 8, List(240) { Terrain.OPEN }, heights)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0]) }
        return g
    }
    private fun m(key: String) = data.model(key)
    private fun hit(g: GameState, a: Int, t: Int, weapon: String) = cache.get(g.attackContext(g.models[a], data.weapon(weapon), g.models[t])).first.spec.hitNet

    // ---- Dervishes (Alamut, "Dervishes") -----------------------------------------------------------------------------------------------------
    @Test fun `Counter-Charge - a Dervish adds +1 DICE to Melee Attacks after a CHARGE, a Janissary does not`() {
        fun net(att: String, charged: Boolean) = Resolver.resolve(data, AttackContext(att, "great-sword-axe", "azeb-skirmisher", attackerCharged = charged, enforceLoadout = false)).spec.hitNet
        assertEquals(net("dervish", false) + 1, net("dervish", true))
        assertEquals(net("janissary", false), net("janissary", true))
    }

    // ---- Defenders of the Iron Wall (pp.19-21) -----------------------------------------------------------------------------------------------
    @Test fun `Marksmanship of the Iron Wall - +2 DICE instead of +1 from an Elevated Position`() {
        fun net(key: String, h: Int): Int {
            val g = game(Triple(0, m(key), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(8, 2)), heights = heights(30, 8, Triple(2, 2, h)))
            return hit(g, 0, 1, "jezzail")
        }
        val plain = net("azeb-skirmisher", 0)
        assertEquals(plain + 1, net("azeb-skirmisher", 3), "no Marksmanship: +1")
        assertEquals(plain + 2, net("azeb-skirmisher+marksmanship-iron-wall", 3), "Marksmanship: +2")
        assertEquals(plain, net("azeb-skirmisher+marksmanship-iron-wall", 2), "2\" is not Elevated")
    }

    @Test fun `Siege Jezzail Teams - +1 DICE with a Siege Jezzail while a friendly model is within 1 inch`() {
        fun net(ability: Boolean, friend: Pos?, weapon: String = "siege-jezzail"): Int {
            val key = "janissary" + if (ability) "+siege-jezzail-teams" else ""
            val ms = mutableListOf(Triple(0, m(key), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(10, 2)))
            if (friend != null) ms += Triple(0, m("azeb-skirmisher"), friend)
            return hit(game(*ms.toTypedArray()), 0, 1, weapon)
        }
        val base = net(false, null)
        assertEquals(base + 1, net(true, p(3, 2)))
        assertEquals(base, net(true, p(5, 2)), "a friend 3\" away is no team")
        assertEquals(base, net(true, null))
        assertEquals(base, net(false, p(3, 2)), "the rule belongs to the Iron Wall")
    }

    @Test fun `Sappers Corps - a Sapper rolls an extra die to climb a sheer surface`() {
        fun climbDice(key: String): Int {
            val g = game(Triple(0, m(key), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)), heights = heights(30, 8, Triple(3, 2, 3), Triple(4, 2, 3), Triple(5, 2, 3)))
            // scripted dice: two sixes are enough for a 2-DICE Risky roll; a third die is asked for only with +1 DICE
            return try { g.apply(Action.Move(p(3, 2)), ScriptedRng(listOf(6, 6))); 2 } catch (e: IllegalStateException) { 3 }
        }
        assertEquals(2, climbDice("sultanate-sapper"))
        assertEquals(3, climbDice("sultanate-sapper+sappers-corps"))
    }

    @Test fun `the Iron Wall variant grants these rules to the warband`() {
        val ids = tc.engine.roster.Variants.granted(tc.engine.roster.Variants.byId("ironwall"), "sultanate-sapper")
        assertTrue("marksmanship-iron-wall" in ids && "siege-jezzail-teams" in ids && "sappers-corps" in ids, ids)
        assertFalse("sappers-corps" in tc.engine.roster.Variants.granted(tc.engine.roster.Variants.byId("ironwall"), "silahdar"))
        assertEquals(tc.engine.roster.Variants.granted(null, "silahdar"), "silahdar")
    }

    @Test fun `Sandstorm - Banner of Desert Wind takes 1 off the Movement of enemies starting within 12 inches`() {
        fun move(dx: Int, bannerDown: Boolean = false): Int {
            val g = game(Triple(0, m("azeb-skirmisher"), p(2, 2)), Triple(1, m("yuzbasi+banner-of-desert-wind"), p(2 + dx, 2)), start = false)
            if (bannerDown) g.models[1].status = Status.DOWN
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0])
            return g.moveStat(g.models[0])
        }
        // measured between the bases (Rulebook p.15): a 25mm Azeb and a 32mm Yüzbaşı, 1.12" of radii
        assertEquals(5, move(13), "11.88\" between the bases")
        assertEquals(6, move(14), "12.88\" between the bases")
        assertEquals(6, move(5, bannerDown = true), "not while the Banner's bearer is Down")
        // the bearer's own side is not slowed
        val g = game(Triple(0, m("yuzbasi+banner-of-desert-wind"), p(2, 2)), Triple(0, m("azeb-skirmisher"), p(4, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        g.beginActivation(g.models[1]); assertEquals(6, g.moveStat(g.models[1]))
    }

    // ---- Alamut and the House of Wisdom -------------------------------------------------------------------------------------------------------
    @Test fun `Thunderbolt of Alamut - +2 inches of Movement and +1 DICE to the Dash roll`() {
        val g = game(Triple(0, m("sultanate-assassin+thunderbolt-of-alamut"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(8, g.moveStat(g.models[0]))
        assertTrue(g.dashDiceParts(g.models[0]).any { "Thunderbolt" in it.first })
        val plain = game(Triple(0, m("sultanate-assassin"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(6, plain.moveStat(plain.models[0])); assertEquals(0, plain.dashDice(plain.models[0]))
    }

    @Test fun `Startling Speed - +1 DICE to a Homunculus's Dash`() {
        val g = game(Triple(0, m("takwin-homunculus+formula-startling-speed"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(1, g.dashDice(g.models[0]))
    }

    @Test fun `Flame Repellent, Protection From Harm and Elemental Resistance each take away an INJURY DICE`() {
        val g = game(Triple(0, m("janissary"), p(2, 2)), Triple(1, m("janissary+fire-shield"), p(10, 2)), Triple(1, m("jabirean-alchemist+alchemist-armour"), p(10, 4)),
            Triple(1, m("takwin-homunculus+formula-elemental-resistance"), p(10, 6)), Triple(1, m("janissary"), p(12, 2)))
        val shield = g.models[1]; val armour = g.models[2]; val formula = g.models[3]; val bare = g.models[4]
        assertEquals(-1, g.elementalGuard(shield, true, false).sumOf { it.second }, "a Fire Shield against FIRE")
        assertEquals(0, g.elementalGuard(shield, false, true).sumOf { it.second }, "but not against GAS")
        assertEquals(-1, g.elementalGuard(armour, true, false).sumOf { it.second })
        assertEquals(-1, g.elementalGuard(armour, false, true).sumOf { it.second })
        assertEquals(-1, g.elementalGuard(formula, true, false).sumOf { it.second })
        assertEquals(-1, g.elementalGuard(formula, false, true).sumOf { it.second })
        assertEquals(0, g.elementalGuard(bare, true, true).sumOf { it.second })
        // a model with a Fire Shield and Alchemist Armour loses two against FIRE
        val both = game(Triple(0, m("janissary"), p(2, 2)), Triple(1, m("yuzbasi+fire-shield+alchemist-armour"), p(5, 2)))
        assertEquals(-2, both.elementalGuard(both.models[1], true, false).sumOf { it.second })
    }

    @Test fun `Additional Arm - Pummelling Blows has CLEAVE 2`() {
        val plain = game(Triple(0, m("takwin-homunculus"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(3, 2)))
        val arm = game(Triple(0, m("takwin-homunculus+formula-additional-arm"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(3, 2)))
        assertEquals(1, plain.cleaveCount(data.weapon("pummelling-blows"), plain.models[0]))
        assertEquals(2, arm.cleaveCount(data.weapon("pummelling-blows"), arm.models[0]))
    }

    @Test fun `Human Hands - a Homunculus armed with a Melee Weapon loses Pummelling Blows`() {
        assertTrue("pummelling-blows" in m("takwin-homunculus").weapons)
        val armed = m("takwin-homunculus+formula-human-hands+sword-axe")
        assertFalse("pummelling-blows" in armed.weapons); assertTrue("sword-axe" in armed.weapons)
        assertTrue("pummelling-blows" in m("takwin-homunculus+formula-human-hands+pistol").weapons, "a Ranged Weapon leaves it")
    }

    @Test fun `Gargantuan Size - a 60mm base`() {
        assertEquals(60, m("takwin-homunculus+formula-human-hands+formula-inhuman-strength+formula-massive-size+formula-gargantuan-size").baseMm)
        assertEquals(50, m("takwin-homunculus+formula-massive-size").baseMm)
    }

    @Test fun `Philosophy, Poetry and Theology - +1 DICE on Morale Checks while the Alchemist is not Down`() {
        val g = game(Triple(0, m("jabirean-alchemist+secret-philosophy"), p(2, 2)), Triple(0, m("azeb-skirmisher"), p(4, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(1, g.moraleDice(0)); assertEquals(0, g.moraleDice(1))
        g.models[0].status = Status.DOWN
        assertEquals(0, g.moraleDice(0), "Down: no bonus")
        val led = game(Triple(0, m("yuzbasi"), p(2, 2)), Triple(0, m("jabirean-alchemist+secret-philosophy"), p(4, 2)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        assertEquals(2, led.moraleDice(0), "a LEADER's +1 DICE and Philosophy's +1 DICE add")
    }

    // ---- Alamut: Slashing Attack (Assassin's Dagger) ------------------------------------------------------------------------------------------
    @Test fun `Slashing Attack - a retreat draws no free strikes once the dagger has drawn blood`() {
        fun retreat(slashed: Boolean): String {
            val log = ArrayList<String>()
            val g = game(Triple(0, m("sultanate-assassin"), p(5, 3)), Triple(1, m("janissary"), p(6, 3)), log = log)
            g.act.slashed = slashed
            g.apply(g.legalActions().first { it is Action.Retreat }, SeededRng(3))
            return log.joinToString("\n")
        }
        assertTrue("free strike by" in retreat(false))
        val s = retreat(true)
        assertFalse("free strike by" in s); assertTrue("Slashing Attack" in s)
    }

    @Test fun `Slashing Attack - a dagger that places a Blood Marker marks the Activation, another weapon does not`() {
        fun slashed(key: String, weapon: String): Boolean {
            val g = game(Triple(0, m(key), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(6, 3)))
            // a hit (sixes), then injury dice of 1 so that the Injury Roll is no worse than Down: Blood Markers are placed
            g.apply(Action.Fight(1, weapon), ScriptedRng(List(5) { 6 } + List(20) { 1 }))
            return g.act.slashed
        }
        assertTrue(slashed("sultanate-assassin", "assassins-dagger"))
        assertFalse(slashed("janissary", "great-sword-axe"))
    }

    // ---- House of Wisdom: 'Ilm al-Mizan and the School of Medicine -----------------------------------------------------------------------------
    @Test fun `Ilm al-Mizan - a friendly ARTIFICIAL model within 6 inches in sight, with the Alchemist clear of the enemy`() {
        fun offered(lion: Pos, enemy: Pos?, down: Boolean = true): Boolean {
            val ms = mutableListOf(Triple(0, m("jabirean-alchemist+al-inbiq-kit"), p(5, 3)), Triple(0, m("lion-of-jabir"), lion))
            ms += Triple(1, m("azeb-skirmisher"), enemy ?: p(25, 6))
            val g = game(*ms.toTypedArray())
            g.models[1].blood = 2; if (down) g.models[1].status = Status.DOWN
            return g.legalActions().any { it is Action.Cast && it.spell == "ilm-al-mizan" && it.targetId == 1 }
        }
        // measured between the bases (Rulebook p.15): a 32mm Alchemist and a 50mm Lion, 0.63" + 0.98" from their centres
        assertTrue(offered(p(10, 3), null), "3.39\" between the bases")
        assertTrue(offered(p(12, 3), null), "5.39\" between the bases")
        assertFalse(offered(p(13, 3), null), "6.39\" between the bases")
        assertFalse(offered(p(10, 3), p(6, 4)), "the Alchemist is within 1\" of an enemy")
    }

    @Test fun `Ilm al-Mizan - a Down ARTIFICIAL model stands up and loses D3 Blood Markers`() {
        val g = game(Triple(0, m("jabirean-alchemist+al-inbiq-kit"), p(5, 3)), Triple(0, m("lion-of-jabir"), p(9, 3)), Triple(1, m("azeb-skirmisher"), p(25, 6)))
        g.models[1].blood = 4; g.models[1].status = Status.DOWN
        // Risky roll: two sixes; D3: a 6 is 3
        g.apply(g.legalActions().first { it is Action.Cast && it.spell == "ilm-al-mizan" }, ScriptedRng(listOf(6, 6, 6)))
        assertEquals(Status.ACTIVE, g.models[1].status)
        assertEquals(1, g.models[1].blood)
    }

    @Test fun `School of Medicine - 2 Blood Markers off, or a Down friend up, within 1 inch`() {
        val g = game(Triple(0, m("jabirean-alchemist+secret-medicine"), p(5, 3)), Triple(0, m("azeb-skirmisher"), p(6, 3)), Triple(0, m("azeb-skirmisher"), p(5, 4)), Triple(1, m("azeb-skirmisher"), p(25, 6)))
        g.models[1].blood = 3; g.models[2].status = Status.DOWN
        val acts = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "school-of-medicine" }
        assertTrue(acts.any { it.targetId == 1 && it.cmd == "blood" } && acts.any { it.targetId == 2 && it.cmd == "stand" }, acts.toString())
        g.apply(acts.first { it.targetId == 1 }, ScriptedRng(listOf(6, 6, 6)))
        assertEquals(1, g.models[1].blood)
        // no Medi-kit on this Alchemist: the builder refuses the pair
        val errs = tc.engine.roster.Rosters.validate(data, tc.engine.roster.Roster("t", mapOf("jabirean-alchemist+secret-medicine+medi-kit" to 1), 1500, "wisdom")).map { it.text }
        assertTrue(errs.any { "cannot have a Medi-kit" in it }, errs.toString())
    }

    // ---- Defenders of the Iron Wall: the Silahdar's Rapid Redeployment ------------------------------------------------------------------------
    @Test fun `Rapid Redeployment - the Silahdar's side re-places its models after both sides have deployed`() {
        fun run(withSilahdar: Boolean): List<String> {
            val a = if (withSilahdar) listOf("silahdar", "janissary", "janissary") else listOf("yuzbasi", "janissary", "janissary")
            val g = Simulator.newGameUndeployed(data, cache, Warband("a", a), Warband("b", listOf("brazen-bull", "azeb-skirmisher")), true, Scenario.SKIRMISH, ArrayList())
            val order = Deployment.run(g, SeededRng(5), humanSide = null) { error("no human") }
            assertEquals(emptyList(), g.invariantViolations())
            return order
        }
        assertTrue(run(true).any { "Rapid Redeployment" in it })
        assertFalse(run(false).any { "Rapid Redeployment" in it })
    }

    @Test fun `Hallucinogen Disguise - an Assassin deploys anywhere at least 8 inches from the enemy`() {
        val g = Simulator.newGameUndeployed(data, cache, Warband("a", listOf("master-assassin+hallucinogen-disguise")), Warband("b", listOf("janissary")), true, Scenario.SKIRMISH, ArrayList())
        val foe = g.models.first { it.side == 1 }
        foe.pos = Pos(g.board.width - 2, 3); g.deployedModels += foe
        val cells = Deployment.allowedCells(g, g.models.first { it.side == 0 })
        val assassin = g.models.first { it.side == 0 }
        assertTrue(cells.isNotEmpty() && cells.all { g.gapIn(assassin, it, foe, foe.pos) >= 8 - Geometry.EPS || it.x in 0..2 }, "8\" between the bases (Rulebook p.15)")
        assertTrue(cells.any { it.x > 3 }, "not tied to its own zone")
    }

    // ---- Brazen Bull, Living Battering Ram (p.16) ---------------------------------------------------------------------------------------------
    // "make a Success Roll for each enemy model within 1" of the Brazen Bull. Add -1 DICE to the Success Roll if the enemy model is on a 40mm base or larger.
    //  On a Success or a Critical Success, the enemy model is immediately taken Down."
    private fun ramGame(): GameState {
        val g = game(Triple(0, m("brazen-bull"), p(5, 2)), Triple(1, m("azeb-skirmisher"), p(6, 2)), Triple(0, m("azeb-skirmisher"), p(5, 3)), Triple(1, m("brazen-bull"), p(4, 1)))
        g.act.charged = true; g.act.movedOrCharged = true
        return g
    }

    @Test fun `Living Battering Ram rolls only against enemy models within 1 inch - Sultanate p16`() {
        val g = ramGame()
        assertEquals(setOf(1, 3), g.ramTargets(g.models[0]).map { it.id }.toSet(), "the friendly Azeb is not a target")
        val area = g.castArea(g.models[0], Action.Cast("battering-ram"))!!
        assertEquals(setOf(1, 3), area.affected.map { it.model.id }.toSet(), "the preview lists the same models")
    }

    @Test fun `Living Battering Ram adds no Melee stat, only -1 DICE for a 40mm base or larger - Sultanate p16`() {
        val g = ramGame()
        val bull = g.models[0]
        assertTrue((bull.def.melee ?: 0) != 0, "the Bull has a Melee stat the roll must ignore")
        assertEquals(0, g.actionRoll(bull, Action.Cast("battering-ram"), g.models[1])!!.net, "25mm Azeb: plain 2D6")
        assertEquals(-1, g.actionRoll(bull, Action.Cast("battering-ram"), g.models[3])!!.net, "60mm Bull: -1 DICE")
    }

    @Test fun `Living Battering Ram takes a hit enemy Down and leaves friends alone - Sultanate p16`() {
        val g = ramGame()
        assertTrue(g.legalActions().any { it is Action.Cast && it.spell == "battering-ram" })
        g.apply(Action.Cast("battering-ram"), ScriptedRng(listOf(4, 3, 1, 1, 1)))   // Azeb: 4+3 = 7 Success; Bull: 3 dice, lowest two 1+1 = Failure
        assertEquals(Status.DOWN, g.models[1].status, "the enemy Azeb is taken Down")
        assertEquals(Status.ACTIVE, g.models[2].status, "the friendly Azeb is never rolled against")
        assertEquals(Status.ACTIVE, g.models[3].status, "the enemy Bull resisted")
    }

    @Test fun `Living Battering Ram is not offered when no enemy is within 1 inch - Sultanate p16`() {
        val g = game(Triple(0, m("brazen-bull"), p(5, 2)), Triple(0, m("azeb-skirmisher"), p(5, 3)), Triple(1, m("azeb-skirmisher"), p(20, 2)))
        g.act.charged = true; g.act.movedOrCharged = true
        assertFalse(g.legalActions().any { it is Action.Cast && it.spell == "battering-ram" })
    }

    // ---- Masterwork Jezzail, Enhanced Bullets (p.7) -----------------------------------------------------------------------------------------
    // "you do not have to roll a D6 to see if the friendly model is hit by the attack. In addition, if the Success Roll ... is more than 7, after making
    //  the Injury Roll for the target, subtract 7 from the Success Roll. Then make an Injury Roll for the closest enemy model that is within this distance
    //  in inches of the target model and has a Line of Sight to it (no Success Roll is taken)."
    private val mj get() = data.weapon(MASTERWORK_JEZZAIL)
    private fun jezzailGame(log: MutableList<String>) = game(
        Triple(0, m("janissary+masterwork-jezzail"), p(2, 2)),     // 0 shooter (ELITE only)
        Triple(1, m("azeb-skirmisher"), p(10, 2)),    // 1 target
        Triple(1, m("azeb-skirmisher"), p(12, 2)),    // 2 enemy 2" from the target
        Triple(1, m("azeb-skirmisher"), p(15, 2)),    // 3 enemy 5" from the target
        Triple(0, m("azeb-skirmisher"), p(10, 3)),    // 4 friend within 1" of the target
        log = log)
    /** Hit dice that make a Success Roll of `a + b` with this net (+DICE keeps the two highest), then 1s for every Injury Roll. */
    private fun dice(net: Int, a: Int, b: Int): ScriptedRng { assertTrue(net >= 0); return ScriptedRng(listOf(a, b) + List(net) { 1 } + List(40) { 1 }) }

    @Test fun `Enhanced Bullets - no D6 for a friendly model within 1 inch of the target - Sultanate p7`() {
        val log = ArrayList<String>()
        val g = jezzailGame(log)
        val titles = ArrayList<String>(); g.rollListener = { titles += it.title }
        g.doShoot(g.models[0], g.models[1], mj, dice(hit(g, 0, 1, MASTERWORK_JEZZAIL), 1, 1))   // a 1 would have sent the shot to the friend
        assertTrue(titles.isNotEmpty() && titles.none { it.startsWith("SHOOTING INTO MELEE") }, titles.toString())
        assertTrue(log.none { "strays" in it }, log.joinToString("\n"))
        assertTrue(log.any { "Enhanced Bullets: no roll" in it })
        assertEquals(Status.ACTIVE, g.models[4].status)
    }

    @Test fun `Enhanced Bullets - a roll of 9 carries the shot to the closest enemy within 2 inches of the target - Sultanate p7`() {
        val log = ArrayList<String>()
        val g = jezzailGame(log)
        g.doShoot(g.models[0], g.models[1], mj, dice(hit(g, 0, 1, MASTERWORK_JEZZAIL), 6, 3))
        assertTrue(log.any { "Enhanced Bullets: the roll of 9 carries the shot 2\" on to" in it && g.models[2].def.name in it }, log.joinToString("\n"))
    }

    @Test fun `Enhanced Bullets - a roll of 7 or a miss carries nothing on - Sultanate p7`() {
        for ((a, b) in listOf(4 to 3, 1 to 2)) {
            val log = ArrayList<String>()
            val g = jezzailGame(log)
            g.doShoot(g.models[0], g.models[1], mj, dice(hit(g, 0, 1, MASTERWORK_JEZZAIL), a, b))
            assertTrue(log.none { "carries the shot" in it }, "roll ${a + b}")
        }
    }

    @Test fun `Enhanced Bullets - the closest enemy in range with Line of Sight, never a friend - Sultanate p7`() {
        val g = jezzailGame(ArrayList())
        val (a, t) = g.models[0] to g.models[1]
        assertEquals(null, g.enhancedBulletsVictim(a, t, 7))
        assertEquals(null, g.enhancedBulletsVictim(a, t, 8), "nobody within 1\" but the friend")
        assertEquals(2, g.enhancedBulletsVictim(a, t, 9)?.id)
        assertEquals(2, g.enhancedBulletsVictim(a, t, 12)?.id, "the closest, not the farther one")
        val walled = game(Triple(0, m("janissary+masterwork-jezzail"), p(2, 2)), Triple(1, m("azeb-skirmisher"), p(10, 2)), Triple(1, m("azeb-skirmisher"), p(12, 2)))
        val wb = Board(30, 8, List(240) { i -> if (i == 2 * 30 + 11) Terrain.WALL else Terrain.OPEN }, null)
        val g2 = GameState(data, wb, walled.models, 5, cache, ArrayList())
        assertEquals(null, g2.enhancedBulletsVictim(g2.models[0], g2.models[1], 12), "a wall blocks the Line of Sight from the target")
    }

    @Test fun `Enhanced Bullets preview - the second enemy with the chance of a roll of 9 or more - Sultanate p7`() {
        val g = jezzailGame(ArrayList())
        val area = g.weaponArea(g.models[0], mj, g.models[1])!!
        assertEquals(listOf(1 to AreaRole.TARGET, 2 to AreaRole.PASS_THROUGH), area.affected.map { it.model.id to it.role })
        val row = g.areaOdds(g.models[0], mj, area).single { it.role == AreaRole.PASS_THROUGH }
        val net = hit(g, 0, 1, MASTERWORK_JEZZAIL)
        assertEquals(tc.engine.dice.SuccessRoll.sumDistribution(net).probWhere { it >= 9 }.toDouble(), row.pHit, 1e-9)
        assertTrue(row.pDown <= row.pHit)
    }
}
