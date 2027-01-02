package tc.engine.sim

import tc.engine.data.Stat
import tc.engine.data.WeaponKind
import tc.engine.dice.ScriptedRng
import tc.engine.dice.SeededRng
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Severity
import tc.engine.roster.Variants
import tc.engine.rules.AttackContext
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Court abilities that the data stored as Battlekit, and Court Battlekit whose Keyword the data left out (finding of 2026-12-10, `docs/court-abilities-v1.1.md`).
 * The V1.1 Court compendium prints Corpse Candles, Auxilia Sorcerer and Insectile Stingers under a model's Abilities, never in an Armoury list;
 * the Unholy Relic (rulebook p.41) and the Shroud of Balak (p.42) are Equipment whose profile carries FEAR and TOUGH.
 */
class CourtAbilityKitTest {
    private val data = TestShared.data
    private fun p(x: Int, y: Int) = Pos(x, y)
    private fun errs(vararg m: Pair<String, Int>, variant: String? = null) =
        Rosters.validate(data, Roster("t", m.toMap(), 3000, variant, 20)).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 5, List(150) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        val g = GameState(data, b, models, 5, TestShared.cache, ArrayList())
        g.startTurn(SeededRng(1)); g.beginActivation(models[0])
        return g
    }
    private fun hasEffect(key: String, stat: Stat) = data.model(key).let { m -> (data.gearOf(m) + data.abilitiesOf(m)).flatMap { it.effects }.any { it.stat == stat } }
    private fun isKit(id: String) = data.rules.getValue(id).tags.let { "EQUIPMENT" in it || it.any { t -> t.startsWith("ARMOURY:") } }

    // ---- Corpse Candles (p.12) -------------------------------------------------------------------------------------------------------------
    @Test fun `Corpse Candles - a Hell Knight ability, FEAR for 5 ducats, not Equipment (p12)`() {
        assertFalse(isKit("fear-upgrade"), "the book prints it under the Hell Knight's Abilities, not in an Armoury list")
        val hk = data.model("hell-knight+fear-upgrade")
        assertTrue("fear-upgrade" in hk.abilities && "fear-upgrade" !in hk.gear)
        assertTrue("FEAR" in hk.keywords && hasEffect(hk.key, Stat.FEAR))
        assertEquals(data.totalCost(data.model("hell-knight")) + 5, data.totalCost(hk))
        assertTrue(data.rule("fear-upgrade").name.startsWith("Corpse Candles"))
        assertTrue(errs("praetor" to 1, "hell-knight+fear-upgrade" to 1).isEmpty())
        assertTrue(errs("praetor+fear-upgrade" to 1).any { "cannot take" in it }, "only a Hell Knight")
    }

    @Test fun `Corpse Candles does not count toward the Greed Battlekit minimum of a Hell Knight (pp12 and 20)`() {
        val e = errs("praetor+great-hammer-maul+reinforced-armour" to 1, "hell-knight+fear-upgrade+trench-shield+pistol+trench-knife+sword-axe" to 1, variant = "greed")
        assertTrue(e.any { "Hell Knight" in it && "at least 50" in it && "(it costs 36)" in it }, "36 of Battlekit, the ability's 5 left out: $e")
    }

    // ---- Auxilia Sorcerer (p.11) ----------------------------------------------------------------------------------------------------------
    @Test fun `Auxilia Sorcerer - a Sorcerer ability, LEADER for 5 ducats, not Equipment (p11)`() {
        assertFalse(isKit("auxilia-sorcerer"))
        val s = data.model("sorcerer+auxilia-sorcerer")
        assertTrue("auxilia-sorcerer" in s.abilities && "auxilia-sorcerer" !in s.gear && "LEADER" in s.keywords)
        val e = errs("sorcerer+auxilia-sorcerer+reinforced-armour+~standard-armour" to 1, variant = "greed")
        assertTrue(e.any { "Sorcerer" in it && "(it costs 44)" in it }, "the Greed minimum counts only Battlekit (p.20): $e")
    }

    // ---- Uncaring Gluttony (p.33) only chews Equipment ------------------------------------------------------------------------------------
    @Test fun `Uncaring Gluttony can chew an Unholy Relic but not Corpse Candles or Auxilia Sorcerer (p33)`() {
        val g = game(Triple(0, "sorcerer+uncaring-gluttony", p(2, 2)), Triple(1, "hell-knight+fear-upgrade+unholy-relic", p(8, 2)), Triple(1, "sorcerer+auxilia-sorcerer", p(9, 2)))
        g.models[0].sin = 2
        val picks = g.legalActions().filterIsInstance<Action.Cast>().filter { it.spell == "uncaring-gluttony" }.map { it.targetId to it.cmd }.toSet()
        assertEquals(setOf(1 to "unholy-relic"), picks)
    }

    // ---- Insectile Stingers (p.14) and its Wrath version (p.36) ---------------------------------------------------------------------------
    @Test fun `Insectile Stingers - a Pit Locust has no Melee Weapon but attacks with CLEAVE 2 and SHRAPNEL (p14)`() {
        val pl = data.model("pit-locust")
        assertTrue(pl.weapons.isEmpty(), "no Weapon: ${pl.weapons}")
        assertTrue("insectile-stingers" in pl.abilities)
        val atk = data.weaponsOf(pl).single()
        assertEquals("Insectile Stingers", atk.name)
        assertEquals(WeaponKind.MELEE, atk.kind)
        assertTrue("CLEAVE 2" in atk.tags && "SHRAPNEL" in atk.tags && "FIRE" !in atk.tags)
        assertEquals(90, data.totalCost(pl))
        val g = game(Triple(0, "pit-locust", p(2, 2)), Triple(1, "hell-knight", p(3, 2)))
        assertEquals(listOf(atk.id), g.fightWeapons(g.models[0]).map { it.id }, "the simulator still fights with it")
    }

    @Test fun `Insectile Stingers in Wrath - FIRE replaces SHRAPNEL (p36)`() {
        val key = Variants.granted(Variants.byId("wrath"), "pit-locust")
        val pl = data.model(key)
        assertTrue("insectile-stingers-fire" in pl.abilities && "insectile-stingers" !in pl.abilities && pl.weapons.isEmpty())
        val atk = data.weaponsOf(pl).single()
        assertTrue("CLEAVE 2" in atk.tags && "FIRE" in atk.tags && "SHRAPNEL" !in atk.tags)
    }

    @Test fun `rosters saved with the old stinger weapons still load`() {
        val old = data.model("pit-locust+fire-stingers+~poison-stingers")
        assertTrue(old.weapons.isEmpty() && "insectile-stingers-fire" in old.abilities && "insectile-stingers" !in old.abilities)
        assertTrue(Rosters.unknown(data, mapOf("pit-locust+fire-stingers+~poison-stingers" to 1, "pit-locust+~poison-stingers" to 1)).isEmpty())
        assertTrue("insectile-stingers" in data.model("pit-locust+~poison-stingers").abilities, "a lone ~poison-stingers no longer removes anything")
    }

    // ---- Mercurial Blade (p.31): only the target's Melee Weapons ---------------------------------------------------------------------------
    @Test fun `Mercurial Blade has nothing to borrow from a Pit Locust or from De-Coronate (pp14 and 31)`() {
        val g = game(Triple(0, "hell-knight+lying-knife", p(2, 2)), Triple(1, "pit-locust", p(3, 2)),
            Triple(1, Variants.granted(Variants.byId("wrath"), "pit-locust"), p(2, 3)), Triple(1, "hell-knight+usurpers-saw-wire", p(3, 3)))
        assertTrue(g.mercurialOptions(g.models[1]).isEmpty(), "Insectile Stingers are not a Melee Weapon")
        assertTrue(g.mercurialOptions(g.models[2]).isEmpty(), "nor are the Wrath stingers")
        assertTrue(g.borrowableWeapons(g.models[3]).none { it.id == "de-coronate" }, "De-Coronate is the Saw-Wire's Equipment attack, not a Melee Weapon")
        assertTrue(g.borrowableWeapons(g.models[3]).any { it.id == "hellblade" })
    }

    // ---- Unholy Relic (rulebook p.41) ------------------------------------------------------------------------------------------------------
    @Test fun `Unholy Relic gives its bearer FEAR (rulebook p41)`() {
        val rk = data.model("hell-knight+unholy-relic")
        assertTrue("FEAR" in rk.keywords && hasEffect(rk.key, Stat.FEAR))
        fun hit(def: String) = Resolver.resolve(data, AttackContext("yoke-fiend", "trench-club", def, range = RangeBand.SHORT, targetActivated = true, enforceLoadout = false)).spec.hitNet
        assertEquals(hit("hell-knight") - 1, hit("hell-knight+unholy-relic"), "FEAR: -1 DICE to Melee Attacks against it")
        val w = Rosters.validate(data, Roster("t", mapOf("praetor" to 1, "hell-knight+unholy-relic" to 1), 3000)).map { it.text }
        assertTrue(w.none { "Unholy Relic has no effect" in it })
    }

    // ---- Shroud of Balak (Sloth, p.42) -----------------------------------------------------------------------------------------------------
    @Test fun `Shroud of Balak gives TOUGH that the simulator applies (p42)`() {
        val s = data.model("sorcerer+shroud-of-balak")
        assertTrue("TOUGH" in s.keywords)
        assertTrue(Resolver.hasTough(data, s.key))
    }

    // ---- Golden Seat of Greed, Yoke Fiends (p.20) ------------------------------------------------------------------------------------------
    @Test fun `a Greed Yoke Fiend needs Battlekit worth at least 35 ducats (p20)`() {
        fun yf(e: List<String>) = e.filter { "Yoke Fiend" in it && "at least" in it }
        val k34 = "yoke-fiend+pistol+standard-armour+gas-mask+combat-helmet"   // Trench Club 3 + 6 + 15 + 5 + 5
        assertTrue(yf(errs("praetor+great-hammer-maul+reinforced-armour" to 1, "$k34+trench-knife" to 1, variant = "greed")).isEmpty(), "35 is enough")
        assertTrue(yf(errs("praetor+great-hammer-maul+reinforced-armour" to 1, k34 to 1, variant = "greed")).any { "at least 35" in it && "(it costs 34)" in it })
    }

    @Test fun `campaign Keywords printed on the Court profiles - Pit Locust and Desecrated Saint LIMITED POTENTIAL, Wretched and Yoke Fiends UNPROMOTABLE (pp14-15)`() {
        for (id in listOf("pit-locust", "desecrated-saint")) assertTrue("LIMITED POTENTIAL" in data.model(id).keywords, id)
        for (id in listOf("wretched", "wretched-arquebus", "yoke-fiend", "yoke-fiend-muzzled")) assertTrue("UNPROMOTABLE" in data.model(id).keywords, id)
    }

    // ---- Court kit and powers no test checked (TEST-22) ----------------------------------------------------------------------------------------

    private fun spec(att: String, weapon: String, def: String, cover: Boolean = false, range: RangeBand = RangeBand.SHORT, activated: Boolean = true) =
        Resolver.resolve(data, AttackContext(att, weapon, def, range = range, targetInCover = cover, targetActivated = activated, enforceLoadout = false)).spec
    private fun field(vararg ms: Triple<Int, String, Pos>, chooser: BloodChooser = NoChoice, board: Board = Board(40, 12, List(480) { Terrain.OPEN }), activate: Boolean = true, rng: Int = 1): GameState {
        val g = GameState(data, board, ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }, 5, TestShared.cache, ArrayList())
        g.choosers[0] = chooser; g.choosers[1] = chooser
        g.startTurn(SeededRng(rng.toLong()))
        if (activate) g.beginActivation(g.models[0])
        return g
    }
    private fun at(side: Int, key: String, x: Int, y: Int = 5) = Triple(side, key, p(x, y))
    private fun GameState.net(a: Int, weapon: String, t: Int) = cache.get(attackContext(models[a], data.weapon(weapon), models[t])).first.spec.hitNet

    @Test fun `Ambush Weapon - the Headtaker adds +2 INJURY against a target that has not Activated (p8)`() {
        assertEquals(spec("hell-knight", "headtaker", "yeoman").injMod + 2, spec("hell-knight", "headtaker", "yeoman", activated = false).injMod)
    }

    @Test fun `Unnatural Inversion - Cover and Long Range each add a die to the Ophidian Rifle instead of taking one (p8)`() {
        fun net(cover: Boolean, range: RangeBand) = spec("praetor", "ophidian-rifle", "yeoman", cover, range).hitNet
        val plain = net(false, RangeBand.SHORT)
        assertEquals(listOf(plain + 1, plain + 1, plain + 2), listOf(net(true, RangeBand.SHORT), net(false, RangeBand.LONG), net(true, RangeBand.LONG)))
    }

    @Test fun `Brought to Heel - a muzzled Yoke Fiend shoots with +1 DICE and has no Sin ability (p9)`() {
        assertEquals(spec("yoke-fiend", "bolt-action-rifle", "yeoman").hitNet + 1, spec("yoke-fiend+restraining-muzzle", "bolt-action-rifle", "yeoman").hitNet)
        val sins = Variants.all.filter { it.unmuzzled.isNotEmpty() }
        assertTrue(sins.isNotEmpty())
        for (v in sins) for (sin in v.unmuzzled) {
            assertTrue(sin in Variants.granted(v, "yoke-fiend").split('+'), "${v.id} $sin")
            assertFalse(sin in Variants.granted(v, "yoke-fiend+restraining-muzzle").split('+'), "${v.id} $sin, muzzled")
            // Rulebook p.66: the Muzzle bought with Glory is a Restraining Muzzle too
            assertFalse(sin in Variants.granted(v, "yoke-fiend+restraining-muzzle-glory").split('+'), "${v.id} $sin, Glory Muzzle")
        }
    }

    @Test fun `Glorious to Behold - attacks on a Glorious Light wearer take -1 DICE (p19)`() {
        fun net(def: String, weapon: String) = spec("yeoman", weapon, def).hitNet
        for (w in listOf("bolt-action-rifle", "sword-axe")) assertEquals(net("hell-knight", w) - 1, net("hell-knight+glorious-light", w), w)
    }

    @Test fun `Indentured Computation - beside Queen's Bones, +1 DICE against a model worth the Weregild Threshold or more (p23)`() {
        fun net(target: String, bonesAt: Int): Int {
            val g = field(at(0, "hell-knight+sword-axe", 5), at(1, target, 6), at(0, "wretched+queens-bones", bonesAt))
            return g.net(0, "sword-axe", 1)
        }
        assertEquals(net("desecrated-saint", 20) + 1, net("desecrated-saint", 4))
        assertEquals(net("wretched", 20), net("wretched", 4), "a cheap target is under the Threshold")
    }

    @Test fun `As the Tyrant Made Us - the target ignores its armour, or the Naamahrite Scourge's wielder gains a Sin Marker (p27)`() {
        fun run(ignore: Boolean): Pair<GameState, Int> {
            val choose = object : BloodChooser by NoChoice { override fun scourgeIgnoreArmour(g: GameState, target: ModelState, attacker: ModelState, armour: Int) = ignore }
            val g = field(at(0, "hell-knight+naamahrite-scourge", 5), at(1, "brazen-bull", 7), chooser = choose)
            val sin = g.models[0].sin
            g.resolveAttack(g.models[0], data.weapon("naamahrite-scourge"), g.models[1], ScriptedRng(List(30) { 4 }))
            return g to g.models[0].sin - sin
        }
        val (took, none) = run(true)
        assertTrue(took.log!!.any { "adds IGNORE ARMOUR" in it })
        val (kept, gained) = run(false)
        assertEquals(none + 1, gained, "beside whatever else the hit gave")
        assertTrue(kept.log!!.none { "adds IGNORE ARMOUR" in it })
    }

    @Test fun `A Simulacrum of Power - either Craven Vassalage gives a 50mm base and Flying 6 (p31)`() {
        for (id in listOf("craven-vassalage-leviathan", "craven-vassalage-moloch")) {
            val m = data.model("hell-knight+$id")
            assertEquals(50 to 6, m.baseMm to m.move, id); assertTrue("FLYING" in m.keywords, id)
        }
        assertFalse("FLYING" in data.model("hell-knight").keywords)
    }

    @Test fun `Agent of Change - Leviathan gives Beacon of Corruption, Moloch gives Burning Inferno (p31)`() {
        fun sin(key: String) = field(at(0, key, 5), at(1, "yeoman", 30)).models[0].sin
        assertEquals(1, sin("hell-knight+craven-vassalage-leviathan"))
        assertEquals(0, sin("hell-knight+craven-vassalage-moloch"))
        fun burns(key: String): Boolean {
            val g = field(at(0, key, 5), at(1, "yeoman", 12))
            g.models[0].sin = 3
            return g.legalActions().any { it is Action.Cast && it.spell == "burning-inferno" }
        }
        assertTrue(burns("hell-knight+craven-vassalage-moloch"))
        assertFalse(burns("hell-knight+craven-vassalage-leviathan"))
    }

    @Test fun `Most Conspicuous - Ranged Attacks on friends within 3 inches of Tawdry Finery take -1 DICE (p35)`() {
        fun net(wearer: String, wearerAt: Int) = field(at(0, "yeoman+bolt-action-rifle", 5), at(1, "wretched", 20), at(1, wearer, wearerAt)).net(0, "bolt-action-rifle", 1)
        val bare = net("hell-knight", 22)
        assertEquals(bare - 1, net("hell-knight+tawdry-finery", 22))
        assertEquals(bare, net("hell-knight+tawdry-finery", 30), "too far")
    }

    @Test fun `Part a Path - a piece Ostentatious Ornamentation touches is Difficult for enemies only (p35)`() {
        val board = Board(40, 8, List(320) { i -> if (i % 40 in 8..11) Terrain.COVER else Terrain.OPEN })
        fun reach(wearer: String, side: Int): Int {
            val g = field(at(0, "azeb-skirmisher", 6), at(side, wearer, 12), at(1, "yeoman", 35), board = board)
            return g.legalActions().filterIsInstance<Action.Move>().maxOf { it.to.x }
        }
        assertTrue(reach("praetor+ostentatious-ornamentation", 1) < reach("praetor", 1))
        assertEquals(reach("praetor", 0), reach("praetor+ostentatious-ornamentation", 0))
    }

    @Test fun `Ravening Jaws - the Jawed Bascinet regenerates 3 only within 1 inch of an enemy (p35)`() {
        fun left(enemyAt: Int): Int {
            val g = field(at(0, "hell-knight+jawed-bascinet", 5), at(1, "azeb-skirmisher", enemyAt), activate = false)
            g.models[0].blood = 4; g.beginActivation(g.models[0])
            return g.models[0].blood
        }
        assertEquals(1, left(6)); assertEquals(4, left(20))
        assertTrue("NEGATE SHRAPNEL" in data.rule("jawed-bascinet").tags)
    }

    @Test fun `Imitation Flight - Locust Gait makes the Hell Knight move 6 and fly (p38)`() {
        val m = data.model("hell-knight+locust-gait")
        assertEquals(6, m.move); assertTrue("FLYING" in m.keywords && "FLYING" !in data.model("hell-knight").keywords)
    }

    @Test fun `Murderer - the Lesser Mark of Cain gives -1 INJURY DICE to Injury Rolls against its bearer (p38)`() {
        assertEquals(spec("yeoman", "sword-axe", "praetor").injDice - 1, spec("yeoman", "sword-axe", "praetor+lesser-mark-of-cain").injDice)
    }

    @Test fun `Undying Fire - Apollyon's Ember gives FIRE to Melee Attacks only (p38)`() {
        val g = field(at(0, "hell-knight+apollyons-ember", 5), at(0, "hell-knight", 8), at(1, "yeoman", 6))
        val sword = data.weapon("sword-axe"); val gun = data.weapon("bolt-action-rifle")
        assertTrue("FIRE" in g.carried(g.models[0], sword).tags)
        assertFalse("FIRE" in g.carried(g.models[1], sword).tags)
        assertFalse("FIRE" in g.carried(g.models[0], gun).tags)
    }

    @Test fun `Crushed Inside - an Iron Maiden Flail takes a Wretched of its warband at deployment (p8)`() {
        fun wretched(carrier: String) = field(at(0, carrier, 5), at(0, "wretched", 8), at(1, "yeoman", 30), activate = false).models[1].status
        assertEquals(Status.OUT, wretched("desecrated-saint+iron-maiden-flail"))
        assertEquals(Status.ACTIVE, wretched("desecrated-saint"))
    }

    @Test fun `Forbidden Pleasures - a model without DEMONIC is deployed with 3 Blood Markers (Lust p25)`() {
        fun blood(caster: String) = field(at(0, caster, 5), at(0, "wretched", 8), at(1, "yeoman", 30), activate = false).models[1].blood
        assertEquals(3, blood("praetor+forbidden-pleasures"))
        assertEquals(0, blood("praetor"))
    }

    @Test fun `Charge of Hatred - a Risky Success Roll is shown for a charge past the closest enemy (p37)`() {
        val g = field(at(0, "hell-knight+charge-of-hatred", 5), at(1, "azeb-skirmisher", 10), at(1, "azeb-skirmisher", 14, 8))
        fun tests(t: Int) = g.chargeTests(g.models[0], g.models[t], false).map { it.first }
        assertEquals(listOf("CHARGE OF HATRED"), tests(2))
        assertEquals(emptyList(), tests(1))
    }
}
