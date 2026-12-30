package tc.engine.sim

import tc.engine.data.ModelDef
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The Iron Curule of Wrath (Court compendium pp.36-38): Wrathful, Hellfire Spit, Undo Creation, Apollyon's Ember, the Ruinous Pernach (Crushed Plate)
 * and the Spear of Apollyon (Rend the World).
 */
class WrathTest {
    private val data = TestShared.data
    private val cache = TestShared.cache
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun def(id: String, abilities: List<String> = emptyList(), gear: List<String> = emptyList()): ModelDef =
        data.model(id).let { it.copy(abilities = it.abilities + abilities, gear = it.gear + gear) }

    /** A model of a Wrath warband: Exterminans Omnium replaces Mortal Suffering (which would turn the Blood Markers placed on enemies into Sin Markers). */
    private fun wrath(def: ModelDef) = def.copy(abilities = def.abilities + "exterminans-omnium")
    private fun game(vararg ms: Triple<Int, ModelDef, Pos>, terrain: Map<Pos, Terrain> = emptyMap(), fire: Set<Pos> = emptySet(), start: Boolean = true,
                     rng: SeededRng? = null, log: MutableList<String>? = ArrayList()): GameState {
        val cells = MutableList(240) { Terrain.OPEN }
        for ((c, t) in terrain) cells[c.y * 30 + c.x] = t
        var b = Board(30, 8, cells)
        if (fire.isNotEmpty()) b = b.withFire(fire)
        val models = ms.mapIndexed { i, (side, d, pos) -> ModelState(i, side, i, d, pos) }
        val g = GameState(data, b, models, 5, cache, log)
        g.choosers[0] = NoChoice; g.choosers[1] = NoChoice
        if (start) { g.startTurn(SeededRng(1)); g.beginActivation(models[0], rng) }
        return g
    }
    private fun GameState.said(s: String) = log!!.any { s in it }
    private fun charges(g: GameState) = g.legalActions().filterIsInstance<Action.Charge>()

    // ---- Wrathful ------------------------------------------------------------------------------------------------------------------------
    @Test fun `Wrathful - the first ACTION must be a Charge at the closest enemy within 12 inches in Line of Sight`() {
        val g = game(Triple(0, def("yoke-fiend", listOf("wrathful")), p(3, 3)), Triple(1, data.model("wretched"), p(9, 3)), Triple(1, data.model("wretched"), p(7, 5)))
        val legal = g.legalActions()
        assertTrue(legal.isNotEmpty() && legal.all { it is Action.Charge && it.targetId == 2 }, "only Charges at the closer Wretched: $legal")
    }

    @Test fun `Wrathful - a Yoke Fiend without the ability keeps every ACTION`() {
        val g = game(Triple(0, data.model("yoke-fiend"), p(3, 3)), Triple(1, data.model("wretched"), p(9, 3)))
        assertTrue(g.legalActions().any { it is Action.Move })
    }

    @Test fun `Wrathful - nothing is forced when an enemy is within 1 inch, out of reach or out of sight`() {
        val engaged = game(Triple(0, def("yoke-fiend", listOf("wrathful")), p(3, 3)), Triple(1, data.model("wretched"), p(4, 3)))
        assertTrue(engaged.legalActions().any { it is Action.Fight }, "engaged: it may fight")
        val far = game(Triple(0, def("yoke-fiend", listOf("wrathful")), p(3, 3)), Triple(1, data.model("wretched"), p(20, 3)))
        assertTrue(far.legalActions().any { it is Action.Move }, "over 12 inches away")
        val hidden = game(Triple(0, def("yoke-fiend", listOf("wrathful")), p(3, 3)), Triple(1, data.model("wretched"), p(9, 3)),
            terrain = (0..7).associate { p(6, it) to Terrain.WALL })
        assertTrue(hidden.legalActions().any { it is Action.Move }, "a wall hides the enemy")
    }

    @Test fun `Wrathful - only the first ACTION is forced`() {
        val g = game(Triple(0, def("yoke-fiend", listOf("wrathful")), p(3, 3)), Triple(1, data.model("hell-knight"), p(9, 3)))
        g.apply(charges(g).first(), SeededRng(3))
        assertFalse(g.legalActions().isEmpty())
        assertTrue(g.legalActions().none { it is Action.Charge }, "the Charge is taken")
    }

    @Test fun `Wrathful - the rule is granted to Yoke Fiends of a Wrath warband`() {
        val v = tc.engine.roster.Variants.byId("wrath")!!
        assertTrue("wrathful" in v.grants["yoke-fiend"]!!)
        assertTrue(v.notSimulated.isEmpty(), "every Wrath item is simulated: ${v.notSimulated}")
    }

    // ---- Hellfire Spit -------------------------------------------------------------------------------------------------------------------
    private fun locust(sin: Int, ability: Boolean = true, enemyAt: Pos = p(8, 3)): GameState {   // 1.92" between the bases: not within 1"
        val g = game(Triple(0, wrath(def("pit-locust", if (ability) listOf("hellfire-spit") else emptyList())), p(5, 3)), Triple(1, data.model("wretched"), enemyAt))
        g.models[0].sin = sin
        return g
    }
    /** Hellfire Spit is an ACTION of the Pit Locust, offered as its own ACTION and not as a Shoot with a weapon. */
    private fun spits(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "hellfire-spit" }

    @Test fun `Hellfire Spit - is an ACTION ability and not a weapon`() {
        assertTrue(data.weapons["hellfire-spit"] == null, "it is not in the weapon list")
        val g = locust(3)
        assertTrue(g.rangedWeapons(g.models[0]).none { it.id == "hellfire-spit" }, "it is not one of the Pit Locust's weapons")
        assertTrue(g.legalActions().filterIsInstance<Action.Shoot>().none { it.weaponId == "hellfire-spit" }, "and it is not a Shoot ACTION")
        assertTrue(spits(g).isNotEmpty(), "it is its own ACTION")
        assertTrue(g.castLabel(spits(g).first()).contains("Hellfire Spit ACTION"))
    }

    @Test fun `Hellfire Spit - needs 2 or more Sin Markers next to the Pit Locust`() {
        assertTrue(spits(locust(2)).isNotEmpty())
        assertTrue(spits(locust(1)).isEmpty(), "one marker is not enough")
        assertTrue(spits(locust(0)).isEmpty())
    }

    @Test fun `Hellfire Spit - only Pit Locusts that bought the ability have it`() {
        assertTrue(spits(locust(3, ability = false)).isEmpty())
    }

    @Test fun `Hellfire Spit - the Range is 4 inches`() {
        // measured between the bases (Rulebook p.20): a 30mm Pit Locust and a 25mm Wretched, 1.08" of radii
        assertTrue(spits(locust(2, enemyAt = p(10, 3))).isNotEmpty(), "3.92 inches")
        assertTrue(spits(locust(2, enemyAt = p(11, 3))).isEmpty(), "4.92 inches")
    }

    @Test fun `Hellfire Spit - ASSAULT lets the Pit Locust Charge or Fight afterwards`() {
        val g = locust(2, enemyAt = p(8, 3))
        g.apply(spits(g).first(), SeededRng(2))
        assertTrue(g.said("FIRE: +1 Blood Marker") || g.said("Hellfire Spit"), "the attack was made")
        assertTrue(g.legalActions().any { it is Action.Charge } || g.legalActions().any { it is Action.Fight }, "an ASSAULT weapon leaves the Charge open")
    }

    @Test fun `Hellfire Spit - FLAMETHROWER always hits and FIRE leaves a Blood Marker`() {
        for (seed in 1..8L) {
            val g = locust(2)
            g.apply(spits(g).first(), SeededRng(seed))
            assertTrue(g.said("FIRE: +1 Blood Marker") || g.models[1].status == Status.OUT, "seed $seed: an automatic hit with FIRE")
        }
    }

    // ---- Apollyon's Ember ----------------------------------------------------------------------------------------------------------------
    @Test fun `Apollyon's Ember - Melee Attacks of the wearer have FIRE`() {
        var fired = false
        for (seed in 1..40L) {
            val g = game(Triple(0, wrath(def("yoke-fiend", gear = listOf("apollyons-ember"))), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)))
            g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
            if (g.said("FIRE: +1 Blood Marker")) { fired = true; break }
        }
        assertTrue(fired, "FIRE puts a Blood Marker next to a target left standing — unless it is DEMONIC")
    }

    @Test fun `Apollyon's Ember - a model without it has no FIRE`() {
        for (seed in 1..40L) {
            val g = game(Triple(0, wrath(data.model("yoke-fiend")), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)))
            g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
            assertFalse(g.said("FIRE: +1 Blood Marker"), "seed $seed")
        }
    }

    @Test fun `Apollyon's Ember - DEMONIC targets are not set alight`() {
        for (seed in 1..40L) {
            val g = game(Triple(0, wrath(def("yoke-fiend", gear = listOf("apollyons-ember"))), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
            g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
            assertFalse(g.said("FIRE: +1 Blood Marker"), "seed $seed")
        }
    }

    @Test fun `Apollyon's Ember - the FIRE of a Wrath Melee Attack feeds Exterminans Omnium`() {
        var seen = false
        for (seed in 1..60L) {
            val g = game(Triple(0, wrath(def("yoke-fiend", gear = listOf("apollyons-ember"))), p(5, 3)), Triple(1, data.model("wretched"), p(6, 3)))
            g.apply(Action.Fight(1, g.meleeWeapons(g.models[0]).first().id), SeededRng(seed))
            if (g.said("FIRE: +1 Blood Marker") && g.said("Exterminans")) { seen = true; break }
        }
        assertTrue(seen, "an Injury Roll made by a DEMONIC model with a FIRE attack places a Sin Marker")
    }

    // ---- Ruinous Pernach -----------------------------------------------------------------------------------------------------------------
    @Test fun `Crushed Plate - after a first Melee Attack with the Pernach, later ones at the same target have ARMOUR PIERCING`() {
        val g = game(Triple(0, data.model("hell-knight+~hellblade+ruinous-pernach"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)), Triple(1, data.model("hell-knight"), p(4, 3)))
        val a = g.models[0]; val w = g.meleeWeapons(a).first { it.id == "ruinous-pernach" }
        assertFalse(g.attackContext(a, w, g.models[1]).forceArmourPiercing, "nothing before the first attack")
        g.apply(Action.Fight(1, "ruinous-pernach"), SeededRng(3))
        assertTrue(g.attackContext(a, w, g.models[1]).forceArmourPiercing, "the same target")
        assertFalse(g.attackContext(a, w, g.models[2]).forceArmourPiercing, "another target")
    }

    @Test fun `Crushed Plate - a first attack with another weapon gives nothing`() {
        val g = game(Triple(0, data.model("hell-knight+dup:hellblade"), p(5, 3)), Triple(1, data.model("hell-knight"), p(6, 3)))
        val a = g.models[0]; val w = g.meleeWeapons(a).first()
        g.apply(Action.Fight(1, w.id), SeededRng(3))
        assertFalse(g.attackContext(a, w, g.models[1]).forceArmourPiercing)
    }

    @Test fun `Ruinous Pernach and Spear of Apollyon are simulated`() {
        assertFalse("UNMODELED" in data.weapon("ruinous-pernach").tags)
        assertFalse("UNMODELED" in data.weapon("spear-of-apollyon").tags)
        for (id in listOf("wrathful", "hellfire-spit", "undo-creation", "apollyons-ember")) assertFalse("UNMODELED" in data.rule(id).tags, id)
    }

    // ---- Undo Creation -------------------------------------------------------------------------------------------------------------------
    private val block = (2..4).flatMap { y -> (10..12).map { x -> p(x, y) to Terrain.COVER } }.toMap()
    private fun caster(sin: Int = 3, terrain: Map<Pos, Terrain> = block): GameState {
        val g = game(Triple(0, def("sorcerer", listOf("undo-creation")), p(3, 3)), Triple(1, data.model("wretched"), p(25, 3)), terrain = terrain)
        g.models[0].sin = sin
        return g
    }
    private fun undo(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "undo-creation" }

    @Test fun `Undo Creation - a terrain piece in sight within 12 inches can be set ablaze for 3 Sin Markers`() {
        val g = caster()
        val opts = undo(g)
        assertEquals(1, opts.size, "one piece: $opts")
        assertEquals(3, opts[0].cost)
        g.apply(opts[0], SeededRng(2))
        for ((c, _) in block) { assertTrue(g.board.dangerous(c), "$c"); assertTrue(g.board.ablaze(c)) }
        assertFalse(g.board.dangerous(p(9, 3)), "the ground beside it is untouched")
        assertEquals(0, g.models[0].sin, "3 Sin Markers paid")
    }

    @Test fun `Undo Creation - needs 3 Sin Markers and is cast once`() {
        assertTrue(undo(caster(sin = 2)).isEmpty())
        val g = caster()
        g.apply(undo(g)[0], SeededRng(2))
        g.models[0].sin = 3
        assertTrue(undo(g).isEmpty(), "the burning piece is not a target any more")
    }

    @Test fun `Undo Creation - the piece must be within 12 inches`() {
        val far = (2..4).flatMap { y -> (20..22).map { x -> p(x, y) to Terrain.COVER } }.toMap()
        assertTrue(undo(caster(terrain = far)).isEmpty())
    }

    @Test fun `Undo Creation - the piece must be in Line of Sight`() {
        val g = caster(terrain = block + (0..7).associate { p(7, it) to Terrain.WALL })
        assertTrue(undo(g).none { it.cmd.substringBefore(',').toInt() >= 10 }, "the wall hides the block")
    }

    @Test fun `Undo Creation - a piece larger than 8 by 8 is not a target`() {
        val big = (2..3).flatMap { y -> (4..13).map { x -> p(x, y) to Terrain.COVER } }.toMap()
        assertTrue(undo(caster(terrain = big)).isEmpty(), "10 inches wide")
    }

    @Test fun `Undo Creation - a burning cell needs a Risky Success Roll to Activate on, and a failure is an Injury Roll with FIRE`() {
        var burnt = false; var untouched = false
        for (seed in 1..80L) {
            val log = ArrayList<String>()
            val g = game(Triple(0, data.model("wretched"), p(5, 3)), Triple(1, data.model("wretched"), p(25, 3)), fire = setOf(p(5, 3)), start = false, log = log)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], SeededRng(seed))
            if (g.said("fails a Risky roll in Dangerous terrain")) { burnt = true; assertTrue(g.said("FIRE: +1 Blood Marker") || g.models[0].status == Status.OUT, "seed $seed"); break } else untouched = true
        }
        assertTrue(burnt, "some seed fails the Risky roll"); assertTrue(untouched || burnt)
    }

    @Test fun `Undo Creation - DEMONIC models and NEGATE FIRE models take no extra Blood Marker`() {
        for (seed in 1..80L) {
            val log = ArrayList<String>()
            val g = game(Triple(0, data.model("hell-knight"), p(5, 3)), Triple(1, data.model("wretched"), p(25, 3)), fire = setOf(p(5, 3)), start = false, log = log)
            g.startTurn(SeededRng(1)); g.beginActivation(g.models[0], SeededRng(seed))
            assertFalse(g.said("FIRE: +1 Blood Marker"), "seed $seed")
        }
    }

    @Test fun `Undo Creation - a FIRE overlay keeps the terrain's other rules`() {
        val g = caster()
        g.apply(undo(g)[0], SeededRng(2))
        assertEquals(Terrain.COVER, g.board.at(p(11, 3)), "still a Cover piece")
        assertTrue(g.board.dangerous(p(11, 3)))
        assertTrue(g.board.passable(p(11, 3)))
    }

    // ---- Spear of Apollyon ---------------------------------------------------------------------------------------------------------------
    private fun spear(sin: Int, vararg others: Triple<Int, ModelDef, Pos>): GameState {
        val g = game(Triple(0, wrath(data.model("hell-knight+~hellblade+spear-of-apollyon")), p(5, 3)), *others)
        g.models[0].sin = sin
        return g
    }
    private fun rends(g: GameState) = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "rend-the-world" }

    @Test fun `Rend the World - needs Sin Markers and an enemy in sight`() {
        assertTrue(rends(spear(0, Triple(1, data.model("hell-knight"), p(10, 3)))).isEmpty(), "no Sin Markers")
        assertTrue(rends(spear(2, Triple(1, data.model("hell-knight"), p(10, 3)))).isNotEmpty())
        assertTrue(rends(spear(2, Triple(1, data.model("hell-knight"), p(20, 3)))).isEmpty(), "over 12 inches")
    }

    @Test fun `Rend the World - only a Spear of Apollyon carries it`() {
        val g = game(Triple(0, data.model("hell-knight"), p(5, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        g.models[0].sin = 3
        assertTrue(rends(g).isEmpty())
    }

    @Test fun `Rend the World - one die per Sin Marker, the attacker takes the lowest and the dearest enemy the highest`() {
        // the line from the knight at 5 to the knight at 10 also touches the Wretched at 8
        val g = spear(3, Triple(1, data.model("wretched"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        val opt = rends(g).first { it.cmd == "10,3:3" }
        g.apply(opt, ScriptedRng(listOf(2, 6, 4)))
        assertEquals(0, g.models[0].sin, "3 Sin Markers removed")
        assertEquals(2, g.models[0].blood, "the lowest die lands on the attacker")
        assertEquals(6, g.models[2].blood, "the highest on the Hell Knight")
        assertEquals(4, g.models[1].blood, "the rest on the Wretched")
    }

    @Test fun `Rend the World - the player pairs the dice, the default is the automatic pairing (APP-7 G5)`() {
        // Court p.38: choose a rolled D6 for each model the line touches; at least one must go to the attacking model
        var seen: List<Int>? = null
        fun pairing(answer: List<Int>) = object : BloodChooser by NoChoice {
            override fun rendTheWorld(g: GameState, m: ModelState, dice: List<Int>, candidates: List<ModelState>, suggested: List<Int>): List<Int> { seen = suggested; return answer }
        }
        val g = spear(3, Triple(1, data.model("wretched"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        g.choosers[0] = pairing(listOf(0, 2, 1))
        g.apply(rends(g).first { it.cmd == "10,3:3" }, ScriptedRng(listOf(2, 6, 4)))
        assertEquals(listOf(0, 1, 2), seen, "the default: 2 on the attacker, 4 on the Wretched, 6 on the Hell Knight")
        assertEquals(2, g.models[0].blood); assertEquals(4, g.models[2].blood, "the player gave the Hell Knight the 4"); assertEquals(6, g.models[1].blood)
        // an answer that leaves the attacker out is not allowed: the default is used
        val h = spear(3, Triple(1, data.model("wretched"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        h.choosers[0] = pairing(listOf(1, 2, 2))
        h.apply(rends(h).first { it.cmd == "10,3:3" }, ScriptedRng(listOf(2, 6, 4)))
        assertEquals(2, h.models[0].blood); assertEquals(6, h.models[2].blood)
    }

    @Test fun `Rend the World - the attacker always gets a die, even with one Sin Marker`() {
        val g = spear(1, Triple(1, data.model("hell-knight"), p(10, 3)))
        g.apply(rends(g).single(), ScriptedRng(listOf(5)))
        assertEquals(5, g.models[0].blood)
        assertEquals(0, g.models[1].blood)
    }

    @Test fun `Rend the World - a friend on the line is paired too, once the enemies have their dice`() {
        val g = spear(3, Triple(0, data.model("wretched"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        g.apply(rends(g).first { it.cmd == "10,3:3" }, ScriptedRng(listOf(1, 3, 6)))
        assertEquals(1, g.models[0].blood); assertEquals(6, g.models[2].blood); assertEquals(3, g.models[1].blood, "the friend takes what is left")
    }

    @Test fun `Rend the World - never more dice than models on the line`() {
        val g = spear(5, Triple(1, data.model("hell-knight"), p(10, 3)))
        assertEquals(setOf("10,3:1", "10,3:2"), rends(g).map { it.cmd }.toSet(), "the attacker and one enemy")
    }

    @Test fun `Rend the World - Sin Markers come off any friendly models, the most laden first`() {
        val g = spear(0, Triple(0, def("hell-knight"), p(5, 5)), Triple(0, def("hell-knight"), p(5, 7)), Triple(1, data.model("hell-knight"), p(10, 3)))
        g.models[1].sin = 3; g.models[2].sin = 1
        g.apply(rends(g).first { it.cmd == "10,3:2" }, ScriptedRng(listOf(3, 4)))
        assertEquals(1, g.models[1].sin, "two taken from the most laden model"); assertEquals(1, g.models[2].sin)
    }

    @Test fun `Rend the World - takes the place of the Fight ACTION`() {
        val g = spear(2, Triple(1, data.model("hell-knight"), p(10, 3)), Triple(1, data.model("wretched"), p(6, 3)))
        g.apply(rends(g).first(), SeededRng(4))
        assertTrue(g.legalActions().none { it is Action.Fight }, "the Fight ACTION is spent")
        assertTrue(rends(g).isEmpty(), "and so is Rend the World")
    }

    @Test fun `Rend the World - a Shoot without ASSAULT is open before and after it, Court p38`() {
        fun armed() = game(Triple(0, wrath(data.model("hell-knight+~hellblade+spear-of-apollyon+arquebus")), p(5, 3)), Triple(1, data.model("hell-knight"), p(12, 3))).also { it.models[0].sin = 2 }
        fun GameState.gun() = legalActions().filterIsInstance<Action.Shoot>().firstOrNull { it.weaponId == "arquebus" }
        val g = armed()
        g.apply(rends(g).first(), ScriptedRng(List(20) { 1 }))
        assertTrue(g.gun() != null, "after Rend the World: ${g.legalActions()}")
        val h = armed()
        h.apply(h.gun()!!, ScriptedRng(List(20) { 1 }))
        assertTrue(rends(h).isNotEmpty(), "after the shot: ${h.legalActions()}")
    }

    @Test fun `Rend the World - a model off the line is left alone`() {
        val g = spear(3, Triple(1, data.model("hell-knight"), p(10, 3)), Triple(1, data.model("wretched"), p(9, 6)))
        g.apply(rends(g).first { it.cmd == "10,3:1" }, ScriptedRng(listOf(4)))
        assertEquals(0, g.models[2].blood)
    }

    @Test fun `Rend the World - the AI uses it against a line of enemies`() {
        val g = spear(4, Triple(1, data.model("hell-knight"), p(8, 3)), Triple(1, data.model("hell-knight"), p(10, 3)))
        val picked = HeuristicAi(Personality.BALANCED).pickAction(g, g.legalActions(), SeededRng(5))
        assertTrue(picked is Action.Cast && picked.spell == "rend-the-world", "picked $picked")
    }
}
