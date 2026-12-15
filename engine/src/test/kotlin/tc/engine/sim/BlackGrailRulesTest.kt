package tc.engine.sim

import tc.engine.data.WeaponDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** SIM-13 batch 2: the Cult of the Black Grail compendium V1.1 (pp.8-18), and the Infernal Mine of SIM-15 (Heretic Naval Raiders p.34). */
class BlackGrailRulesTest {
    private val data = TestShared.data

    /** A chooser that gives fixed answers where a test needs one. */
    private open class Fixed(val sacrifice: Int? = null, val trigger: Boolean? = null, val mine: Boolean? = null) : BloodChooser by NoChoice {
        override fun selfSacrifice(g: GameState, a: ModelState, t: ModelState, max: Int) = sacrifice?.coerceAtMost(max) ?: g.autoSacrifice(a, t, max)
        override fun sarcophagusTrigger(g: GameState, bearer: ModelState, foes: Int, friends: Int, what: String) = trigger ?: (foes > friends)
        override fun leaveMine(g: GameState, hag: ModelState, at: Pos, foes: Int, friends: Int) = mine ?: (foes <= friends)
    }

    private fun game(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, start: Boolean = true): GameState {
        val b = Board(40, 12, List(480) { Terrain.OPEN })
        val g = GameState(data, b, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(1))
        if (start) g.beginActivation(g.models[0])
        return g
    }
    private fun t(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, Pos(x, y))
    private fun casts(g: GameState, id: String) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == id }
    private fun part(g: GameState, a: ModelState, w: WeaponDef, t: ModelState, label: String) = g.attackContext(a, w, t).hitParts.firstOrNull { label in it.first }?.second

    @Test fun `Plague Almoner - its Bloodbath costs 1 marker less (p11)`() {
        val g = game(t(0, "plague-knight+plague-almoner", 3), t(0, "plague-knight", 3, 8), t(1, "azeb-skirmisher", 8))
        assertEquals(5, g.bloodbathCost(g.models[2], g.models[0]))
        assertEquals(6, g.bloodbathCost(g.models[2], g.models[1]))
        g.models[2].status = Status.DOWN
        assertEquals(2, g.bloodbathCost(g.models[2], g.models[0]))
    }

    @Test fun `Tapeworm Throng - minus 1 DICE at Short Range only, and never for a shooter with NEGATE FEAR (p13)`() {
        val g = game(t(0, "heretic-trooper", 3), t(1, "grail-thrall+tapeworm-throng", 8), t(1, "grail-thrall+tapeworm-throng", 25), t(0, "sea-hag", 3, 8))
        val gun = data.weapon("bolt-action-rifle")
        assertEquals(-1, part(g, g.models[0], gun, g.models[1], "Tapeworm"))
        assertEquals(null, part(g, g.models[0], gun, g.models[2], "Tapeworm"))
        assertEquals(null, part(g, g.models[3], gun, g.models[1], "Tapeworm"))
    }

    @Test fun `Leech Grip - an enemy that Retreats within 1 inch gains a Blood Marker (p13)`() {
        val g = game(t(0, "azeb-skirmisher", 5), t(1, "grail-thrall+leech-grip", 6))
        g.apply(g.legalActions().filterIsInstance<Action.Retreat>().first(), ScriptedRng(List(12) { 1 }))
        assertTrue(g.log!!.any { "Leech Grip" in it }); assertEquals(1, g.models[0].blood)
    }

    @Test fun `Broken Crown - enemies within 1 inch gain an Infection Marker when the wearer is Activated (p18)`() {
        val g = game(t(0, "executor+broken-crown", 5), t(1, "azeb-skirmisher", 6), t(1, "azeb-skirmisher", 12))
        assertEquals(listOf(1, 0), g.models.drop(1).map { it.infection })
    }

    @Test fun `Bodyguard - a Corpse Guard takes a hit meant for a BLACK GRAIL model beside it (p12)`() {
        val g = game(t(0, "heretic-trooper+bolt-action-rifle", 5), t(1, "lord-of-tumours", 12), t(1, "corpse-guard", 12, 7))
        g.resolveAttack(g.models[0], data.weapon("bolt-action-rifle"), g.models[1], ScriptedRng(List(12) { 5 }))
        assertTrue(g.log!!.any { "Bodyguard:" in it }, g.log.toString())
        assertEquals(0, g.models[1].markers)
    }

    @Test fun `Power of the Black Grail - a Success takes 2 DICE off the Ranged Attack and a Critical makes it fail (p8)`() {
        fun shot(dice: List<Int>): GameState = game(t(0, "heretic-trooper+bolt-action-rifle", 5), t(1, "plague-knight+black-grail-shield", 12)).also {
            it.resolveAttack(it.models[0], data.weapon("bolt-action-rifle"), it.models[1], ScriptedRng(dice + List(20) { 3 })) }
        assertTrue(shot(listOf(6, 6)).log!!.any { "attack on" in it && "fails" in it })
        assertTrue(shot(listOf(6, 2)).log!!.any { "-2 DICE to the attack" in it })
        assertTrue(shot(listOf(1, 1)).log!!.any { "Power of the Black Grail: no effect" in it })
        val melee = game(t(0, "heretic-trooper+trench-club", 11), t(1, "plague-knight+black-grail-shield", 12))
        melee.resolveAttack(melee.models[0], data.weapon("trench-club"), melee.models[1], SeededRng(2))
        assertTrue(melee.log!!.none { "Power of the Black Grail" in it }, "Ranged Attacks only")
    }

    @Test fun `Self Sacrifice - Blood Markers on the shooter put as many Infection Markers on the target (p9)`() {
        val g = game(t(0, "plague-knight+viscera-cannon", 5), t(1, "brazen-bull", 15), chooser = Fixed(sacrifice = 2))
        g.resolveAttack(g.models[0], data.weapon("viscera-cannon"), g.models[1], ScriptedRng(listOf(5, 5, 1, 1) + List(20) { 1 }))
        assertEquals(2, g.models[0].blood); assertEquals(2, g.models[1].infection)
    }

    @Test fun `Terrifying Hallucinations - the target of a Parasite Grenade can be moved up to 3 inches in a straight line (p8)`() {
        val g = game(t(0, "plague-knight+parasite-grenades", 5), t(1, "brazen-bull", 11), chooser = object : Fixed() {
            override fun puppetMove(g: GameState, by: ModelState, t: ModelState, rolled: Int, options: List<Pos>, what: String): Pos { assertEquals(3, rolled); assertEquals("Terrifying Hallucinations", what); return Pos(14, 5) }
        })
        g.resolveAttack(g.models[0], data.weapon("parasite-grenades"), g.models[1], ScriptedRng(listOf(5, 5, 5, 5) + List(20) { 1 }))
        assertEquals(Pos(14, 5), g.models[1].pos)
    }

    @Test fun `Bolgias Gut - the Burst ACTION places Infection Markers within 3 inches and the Thrall is Out (p13)`() {
        val g = game(t(0, "grail-thrall+bolgias-gut", 5), t(1, "azeb-skirmisher", 7), t(1, "azeb-skirmisher", 20))
        g.apply(casts(g, "burst").single(), ScriptedRng(List(20) { 2 }))
        assertEquals(Status.OUT, g.models[0].status)
        assertTrue(g.models[1].infection >= 1 && g.models[1].blood == 0, "GAS: its extra marker is an Infection Marker too")
        assertEquals(0, g.models[2].markers)
    }

    @Test fun `Bolgias Gut - it can interrupt an enemy that finishes a move within 3 inches (p13)`() {
        for (yes in listOf(true, false)) {
            val g = game(t(0, "azeb-skirmisher", 12), t(1, "grail-thrall+bolgias-gut", 5), chooser = Fixed(trigger = yes))
            g.apply(g.legalActions().filterIsInstance<Action.Move>().first { Math.abs(it.to.x - 5) <= 3 && it.to.y == 5 }, SeededRng(4))
            assertEquals(if (yes) Status.OUT else Status.ACTIVE, g.models[1].status)
        }
    }

    @Test fun `Hegemon's Will - each Command removes an Infection Marker and a Bereaved gets one a Turn (p17)`() {
        val g = game(t(0, "executor+hegemons-will", 3), t(0, "bereaved+musket", 5, 8), t(0, "bereaved", 4, 2), t(1, "azeb-skirmisher", 18), start = false)
        assertTrue(g.enemiesOf(g.models[0]).isNotEmpty())
        g.beginActivation(g.models[0])
        assertTrue(casts(g, "hegemons-will").isEmpty(), "no Infection Markers to remove")
        g.models[3].infection = 2
        val shoot = assertNotNull(casts(g, "hegemons-will").firstOrNull { it.targetId == 1 && it.cmd == "shoot:3:musket" }, "${casts(g, "hegemons-will")}")
        g.apply(shoot, SeededRng(5))
        assertEquals(g.models[0], g.active); assertFalse(g.act.ended, "the Bereaved's RELOAD does not end the Executor's Activation")
        assertFalse(g.models[1].activated)
        assertTrue(casts(g, "hegemons-will").none { it.targetId == 1 } && casts(g, "hegemons-will").any { it.targetId == 2 }, "one Command a Turn each, and the ACTION goes on")
        g.models[3].infection = 1
        val x = g.models[2].pos.x
        g.apply(casts(g, "hegemons-will").single { it.targetId == 2 && it.cmd == "move" }, SeededRng(5))
        assertEquals(0, g.models[3].infection); assertTrue(g.models[2].pos.x > x)
    }

    @Test fun `Hegemon's Will - another ACTION closes the Command ACTION`() {
        val g = game(t(0, "executor+hegemons-will", 3), t(0, "bereaved", 5, 8), t(0, "bereaved", 4, 2), t(1, "azeb-skirmisher", 30))
        g.models[3].infection = 4
        g.apply(casts(g, "hegemons-will").first { it.cmd == "move" }, SeededRng(5))
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first(), SeededRng(5))
        assertTrue(casts(g, "hegemons-will").isEmpty())
    }

    @Test fun `Amalgam - Trample is an ACTION of its own against a Down enemy, beside the Fight ACTION (p16)`() {
        val g = game(t(0, "amalgam", 5), t(1, "brazen-bull", 8))
        assertTrue(g.near(g.models[0], g.models[1]))
        assertTrue(g.legalActions().none { it is Action.Fight && it.weaponId == "trample" })
        g.models[1].status = Status.DOWN
        g.apply(g.legalActions().filterIsInstance<Action.Fight>().single { it.weaponId == "trample" }, ScriptedRng(List(30) { 1 }))
        assertTrue(g.legalActions().none { it is Action.Fight && it.weaponId == "trample" })
        assertTrue(g.legalActions().any { it is Action.Fight && it.weaponId == "gluttonous-arsenal" })
    }

    @Test fun `Amalgam - Unstoppable, small enemies neither hold it nor strike at it as it leaves (p16)`() {
        val small = game(t(0, "amalgam", 10), t(1, "azeb-skirmisher", 12))
        assertTrue(small.near(small.models[0], small.models[1]))
        assertTrue(small.legalActions().any { it is Action.Move })
        small.apply(small.legalActions().filterIsInstance<Action.Retreat>().firstOrNull() ?: Action.Move(small.legalActions().filterIsInstance<Action.Move>().first().to), SeededRng(1))
        assertTrue(small.log!!.none { "free strike" in it })
        val big = game(t(0, "amalgam", 10), t(1, "brazen-bull", 13))
        assertTrue(big.near(big.models[0], big.models[1]) && big.legalActions().none { it is Action.Move })
    }

    @Test fun `Amalgam - Absorb removes a Blood Marker and gives TOUGH back for a large model (p16)`() {
        val g = game(t(0, "amalgam", 5), t(1, "brazen-bull", 8), t(1, "azeb-skirmisher", 5, 7))
        val (a, bull, azeb) = g.models
        a.blood = 2; a.toughUsed = true
        val stood = g.models.map { it.pos }
        azeb.status = Status.OUT; g.absorb(stood, listOf(true, true, true))
        assertEquals(1, a.blood); assertTrue(a.toughUsed, "a 25mm base gives nothing back")
        bull.status = Status.OUT; g.absorb(stood, listOf(true, true, false))
        assertEquals(0, a.blood); assertFalse(a.toughUsed)
    }

    @Test fun `Bombardment Horde - the Arsenal can be shot with BLAST 3 and SCATTER instead of AUTOMATIC 3 (p16)`() {
        val g = game(t(0, "amalgam+bombardment-horde", 5), t(1, "azeb-skirmisher", 15))
        val guns = g.legalActions().filterIsInstance<Action.Shoot>().map { it.weaponId }.toSet()
        assertEquals(setOf("gluttonous-arsenal-ranged", "gluttonous-arsenal-blast"), guns)
        g.apply(Action.Shoot(1, "gluttonous-arsenal-blast"), SeededRng(2))
        assertTrue(g.legalActions().none { it is Action.Shoot }, "one Shoot ACTION")
        assertTrue(game(t(0, "amalgam", 5), t(1, "azeb-skirmisher", 15)).legalActions().none { it is Action.Shoot && it.weaponId == "gluttonous-arsenal-blast" })
    }

    @Test fun `Infernal Mine - a bomb that scatters can be left, and goes off when an enemy ends a move within 3 inches (Naval Raiders p34)`() {
        val g = game(t(0, "sea-hag+infernal-mine", 3), t(1, "azeb-skirmisher", 25), chooser = Fixed(mine = true, trigger = true))
        g.apply(Action.Shoot(1, "infernal-bomb"), ScriptedRng(listOf(1, 1) + List(20) { 2 }))
        val mk = g.infernalMarks.single()
        assertEquals(0, g.models[1].markers)
        g.endActivation(); g.beginActivation(g.models[1])
        g.models[1].pos = Pos(mk.pos.x + 7, mk.pos.y)
        g.apply(g.legalActions().filterIsInstance<Action.Move>().first { Math.hypot((it.to.x - mk.pos.x).toDouble(), (it.to.y - mk.pos.y).toDouble()) in 1.5..3.0 }, SeededRng(3))
        assertTrue(g.infernalMarks.isEmpty()); assertTrue(g.log!!.any { "explodes" in it })
    }

    @Test fun `Infernal Mine - the Detonate ACTION sets it off, and without the upgrade no bomb stays`() {
        val g = game(t(0, "sea-hag+infernal-mine", 3), t(1, "azeb-skirmisher", 25))
        g.infernalMarks += GameState.InfernalMark(0, Pos(25, 6))
        g.apply(casts(g, "detonate-infernal").single(), SeededRng(3))
        assertTrue(g.infernalMarks.isEmpty() && (g.models[1].markers > 0 || !g.models[1].alive))
        val plain = game(t(0, "sea-hag", 3), t(1, "azeb-skirmisher", 25), chooser = Fixed(mine = true))
        plain.apply(Action.Shoot(1, "infernal-bomb"), ScriptedRng(listOf(1, 1) + List(40) { 2 }))
        assertTrue(plain.infernalMarks.isEmpty())
    }

    @Test fun `The Black Grail plays whole games with its rules on`() {
        val grail = listOf("executor+hegemons-will+broken-crown+standard-armour+black-grail-shield", "bereaved+musket", "bereaved", "amalgam+bombardment-horde", "corpse-guard", "grail-thrall+bolgias-gut", "grail-thrall+leech-grip", "herald-of-beelzebub+viscera-cannon", "plague-knight+parasite-grenades+plague-almoner")
        val naval = listOf("heretic-captain", "sea-hag+infernal-mine", "abyssal-commando+reinforced-armour+abyssal-armour", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher", "azeb-skirmisher")
        for (seed in 1L..3L) Simulator.playOne(data, TestShared.cache, Warband("Dirge", grail), Warband("Raiders", naval), seed, afterAction = { g ->
            assertTrue(g.invariantViolations().isEmpty(), "${g.invariantViolations()}")
        })
    }
}
