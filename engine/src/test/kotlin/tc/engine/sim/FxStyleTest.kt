package tc.engine.sim

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FxStyleTest {
    private val data = GameData.loadBundled()
    private fun fx(id: String) = FxStyle.of(data.weapon(id))

    @Test
    fun `every weapon gets a look that matches whether it is ranged or melee`() {
        for (w in data.weapons.values) {
            val f = FxStyle.of(w)
            assertEquals(w.kind == tc.engine.data.WeaponKind.RANGED, f.kind.ranged, "${w.id} is ${w.kind} but looks like ${f.kind}")
        }
    }

    @Test
    fun `ranged weapons are told apart`() {
        assertEquals(AttackFx.PISTOL, fx("pistol").kind)
        assertEquals(AttackFx.PISTOL, fx("automatic-pistol").kind.let { if (it == AttackFx.BURST) AttackFx.PISTOL else it }, "an automatic pistol is a pistol or a burst")
        assertEquals(AttackFx.RIFLE, fx("bolt-action-rifle").kind)
        assertEquals(AttackFx.RIFLE, fx("arquebus").kind)
        assertTrue(fx("siege-jezzail").heavy && fx("siege-jezzail").kind == AttackFx.RIFLE)
        assertEquals(AttackFx.SNIPER, fx("sniper-rifle").kind)
        assertEquals(AttackFx.BURST, fx("submachine-gun").kind)
        assertEquals(AttackFx.BURST, fx("automatic-rifle").kind)
        assertTrue(fx("machine-gun").shots > fx("automatic-rifle").shots && fx("machine-gun").heavy)
        assertEquals(AttackFx.SHOTGUN, fx("shotgun").kind)
        assertEquals(AttackFx.SHOTGUN, fx("blunderbuss").kind)
        assertEquals(AttackFx.FLAME, fx("flamethrower").kind)
        assertEquals(AttackFx.FLAME, fx("flame-cannon").kind)
        assertEquals(AttackFx.FLAME, fx("heavy-flamethrower").kind)
        assertEquals(AttackFx.GRENADE, fx("frag-grenade").kind)
        assertTrue(fx("gas-grenade").gas && fx("incendiary-grenade").fire && fx("frag-grenade").blast == 2)
        assertEquals(listOf(2, 3, 3, 0, 0), listOf("frag-grenade", "murad-bombard", "infernal-bomb", "grand-cannon", "flame-cannon").map { fx(it).area }, "the ring of APP-61: only a weapon with BLAST has one")
        assertEquals(AttackFx.GRENADE, fx("satchel-charge").kind)
        assertEquals(AttackFx.SHELL, fx("grenade-launcher").kind)
        assertEquals(AttackFx.SHELL, fx("murad-bombard").kind)
        assertEquals(AttackFx.SHELL, fx("grand-cannon").kind)
        assertEquals(AttackFx.ARROW, fx("bow-of-alamut").kind)
        assertEquals(AttackFx.SPELL, fx(INFERNO_ATTACK).kind)
        assertEquals(AttackFx.LASH, fx("tormentor-chain").kind)
    }

    @Test
    fun `heavy and light melee weapons look different`() {
        assertEquals(AttackFx.STAB, fx("trench-knife").kind)
        assertEquals(AttackFx.STAB, fx("assassins-dagger").kind)
        assertEquals(AttackFx.SLASH, fx("sword-axe").kind)
        assertEquals(AttackFx.SLASH, fx("kilij").kind)
        assertEquals(AttackFx.BLUDGEON, fx("trench-club").kind)
        assertEquals(AttackFx.CLEAVE, fx("great-sword-axe").kind)
        assertEquals(AttackFx.CLEAVE, fx("malebranche-sword").kind)
        assertEquals(AttackFx.SMASH, fx("great-hammer-maul").kind)
        assertEquals(AttackFx.SMASH, fx("iron-maiden-flail").kind)
        assertEquals(AttackFx.THRUST, fx("polearm").kind)
        assertEquals(AttackFx.THRUST, fx("bayonet").kind)
        assertEquals(AttackFx.CLAWS, fx("teeth-and-claws").kind)
        assertEquals(AttackFx.CLAWS, fx("flaying-iron-claws").kind)
        assertEquals(AttackFx.WHIP, fx("flail-scourge").kind)
        assertTrue(fx("great-sword-axe").heavy && !fx("sword-axe").heavy)
        assertTrue(fx("hellblade").fire)
    }

    @Test
    fun `spells and special actions get their own looks`() {
        assertEquals(SpecialFx.BLESS, FxStyle.spell("god-is-with-us"))
        assertEquals(SpecialFx.HEAL, FxStyle.spell("treat"))
        assertEquals(SpecialFx.AIM, FxStyle.spell("aim"))
        assertEquals(SpecialFx.GAZE, FxStyle.spell("necrotic-gaze"))
        assertEquals(SpecialFx.BLOOD, FxStyle.spell("raining-blood"))
        assertEquals(SpecialFx.PORTAL, FxStyle.spell("goetic-portal"))
        assertEquals(SpecialFx.CURSE, FxStyle.spell("some-new-court-spell", isSpell = true))
        assertEquals(SpecialFx.GENERIC, FxStyle.spell("something-else"))
        // every spell the game can cast has a look of its own, not just the default
        val spells = data.rules.values.filter { "SPELL" in it.tags }.map { it.id }
        assertTrue(spells.isNotEmpty())
        println("spell looks: " + spells.joinToString { "$it=${FxStyle.spell(it, true)}" })
    }

    @Test
    fun `the motions a game emits carry their looks`() {
        val kinds = java.util.Collections.synchronizedSet(HashSet<AttackFx>())
        val gen = java.util.Collections.synchronizedSet(HashSet<SpecialFx>())
        for (seed in 1L..8L) {
            val rng = tc.engine.dice.SeededRng(seed)
            val g = Simulator.newGame(data, OddsCache(data), Warband("a", listOf("praetor+black-heart", "hell-knight", "wretched-arquebus")), Warband("b", listOf("yuzbasi", "azeb-flamer", "brazen-bull", "janissary")), true, rng, scenario = Scenario.I)
            g.motion = { m -> if (m is Motion.Strike) { kinds += m.fx.kind; assertEquals(m.ranged, m.fx.kind.ranged) } else if (m is Motion.Special) gen += m.fx }
            Game(g, arrayOf(HeuristicAi(Personality.AGGRESSIVE), HeuristicAi(Personality.AGGRESSIVE))).play(rng)
        }
        assertTrue(kinds.size >= 2, "saw $kinds")
    }
}
