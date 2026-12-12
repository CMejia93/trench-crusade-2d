package tc.engine.sim

import kotlin.test.Test
import kotlin.test.assertEquals

/** Heretic Legions (pp.9, 13): Stealth Generator, Unholy Hymns (attacks) and Loping Dash. */
class HereticLegionsSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun GameState.part(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).hitParts.filter { label in it.first }.sumOf { it.second }

    @Test fun `Stealth Generator - -1 DICE to Ranged Attacks against a Death Commando (p9)`() {
        val g = game(Triple(0, "trench-pilgrim+pistol+sword-axe", Pos(5, 3)), Triple(1, "death-commando", Pos(8, 3)), Triple(1, "heretic-trooper", Pos(8, 5)))
        assertEquals(-1, g.part(0, 1, "pistol", "Stealth Generator"))
        assertEquals(0, g.part(0, 2, "pistol", "Stealth Generator"))
        assertEquals(0, g.part(0, 1, "sword-axe", "Stealth Generator"))
    }

    @Test fun `Unholy Hymns - -1 DICE to attacks by enemies within 8 inches of a Chorister (p9)`() {
        val g = game(Triple(0, "trench-pilgrim+pistol", Pos(5, 3)), Triple(1, "chorister", Pos(9, 3)), Triple(1, "heretic-trooper", Pos(6, 3)), Triple(0, "trench-pilgrim+pistol", Pos(20, 3)))
        assertEquals(-1, g.part(0, 2, "pistol", "Unholy Hymns"))
        assertEquals(0, g.part(3, 2, "pistol", "Unholy Hymns"))
        assertEquals(0, g.part(2, 0, "pistol", "Unholy Hymns"))
    }

    @Test fun `Loping Dash - +1 DICE on the War Wolf's Dash only (p13)`() {
        val g = game(Triple(1, "war-wolf", Pos(5, 3)), Triple(0, "heretic-trooper", Pos(20, 3)))
        assertEquals(1, g.lopingDash(g.models[0])); assertEquals(0, g.agile(g.models[0])); assertEquals(0, g.lopingDash(g.models[1]))
    }
}

/** Trench Ghosts (Heretic Legions p.14): Barbed Wire Banshee, Semi-corporeal, Slow and Creeping. */
class TrenchGhostsSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun GameState.inj(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).injParts.filter { label in it.first }.sumOf { it.second }
    private fun GameState.hit(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).hitParts.filter { label in it.first }.sumOf { it.second }

    @Test fun `Barbed Wire Banshee - +1 INJURY DICE against enemies within 8 inches of it`() {
        val g = game(Triple(1, "barbed-wire-banshee", Pos(9, 3)), Triple(1, "heretic-trooper+pistol", Pos(6, 3)), Triple(0, "trench-pilgrim+pistol", Pos(5, 3)), Triple(0, "trench-pilgrim+pistol", Pos(25, 3)))
        assertEquals(1, g.inj(1, 2, "pistol", "Barbed Wire Banshee"))
        assertEquals(0, g.inj(1, 3, "pistol", "Barbed Wire Banshee"))
        assertEquals(0, g.inj(2, 1, "pistol", "Barbed Wire Banshee"))
    }

    @Test fun `Semi-corporeal - -1 INJURY DICE from Ranged Attacks only`() {
        val g = game(Triple(0, "trench-pilgrim+pistol+sword-axe", Pos(5, 3)), Triple(1, "heretic-trooper+semi-corporeal", Pos(6, 3)))
        assertEquals(-1, g.inj(0, 1, "pistol", "Semi-corporeal"))
        assertEquals(0, g.inj(0, 1, "sword-axe", "Semi-corporeal"))
    }

    @Test fun `Slow and Creeping - -1 DICE against an enemy making a Retreat`() {
        val g = game(Triple(1, "heretic-trooper+slow-and-creeping+sword-axe", Pos(5, 3)), Triple(0, "trench-pilgrim+sword-axe", Pos(6, 3)))
        assertEquals(0, g.hit(0, 1, "sword-axe", "Slow and Creeping"))
        g.retreatingId = 1
        assertEquals(-1, g.hit(0, 1, "sword-axe", "Slow and Creeping"))
    }
}

/** Heretic Naval Raiders (pp.11, 23): Fast as Lightning, Mist-Shrouded. */
class NavalRaidersSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }

    @Test fun `Fast as Lightning - +1 DICE to the Dash roll of every Naval Raider (p11)`() {
        val g = game(Triple(1, "heretic-raider", Pos(5, 3)), Triple(0, "heretic-trooper", Pos(20, 3)))
        assertEquals(1, g.lopingDash(g.models[0])); assertEquals(0, g.lopingDash(g.models[1]))
    }

    @Test fun `Mist-Shrouded - -1 DICE to Ranged Attacks against the Abyssal Commando (p23)`() {
        val g = game(Triple(0, "trench-pilgrim+pistol+sword-axe", Pos(5, 3)), Triple(1, "abyssal-commando", Pos(8, 3)))
        val part = { w: String -> g.attackContext(g.models[0], data.weapon(w), g.models[1]).hitParts.filter { "Mist-Shrouded" in it.first }.sumOf { it.second } }
        assertEquals(-1, part("pistol")); assertEquals(0, part("sword-axe"))
    }
}

/** Naval Raiders variants (pp.36, 38): A Wretched Chorus, Mounting Madness, Feeding Frenzy. */
class NavalVariantsSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun GameState.hit(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).hitParts.filter { label in it.first }.sumOf { it.second }

    @Test fun `A Wretched Chorus - +1 DICE in melee within 8 inches of a Drowned Chorister`() {
        val g = game(Triple(1, "naval-wretched+wretched-chorus+trench-club", Pos(5, 3)), Triple(0, "trench-pilgrim+sword-axe", Pos(6, 3)), Triple(1, "drowned-chorister", Pos(12, 3)))
        assertEquals(1, g.hit(0, 1, "trench-club", "A Wretched Chorus"))
        g.models[2].pos = Pos(20, 3)
        assertEquals(0, g.hit(0, 1, "trench-club", "A Wretched Chorus"))
    }

    @Test fun `Mounting Madness - Unholy Hymns reaches 12 inches near another Chorister`() {
        val g = game(Triple(0, "trench-pilgrim+pistol", Pos(2, 3)), Triple(1, "drowned-chorister+mounting-madness", Pos(13, 3)), Triple(1, "heretic-raider", Pos(3, 3)), Triple(1, "drowned-chorister", Pos(25, 3)))
        assertEquals(0, g.hit(0, 2, "pistol", "Unholy Hymns"))
        g.models[3].pos = Pos(17, 3)
        assertEquals(-1, g.hit(0, 2, "pistol", "Unholy Hymns"))
    }

    @Test fun `Feeding Frenzy - +1 DICE per bloodied model within 1 inch, up to 3`() {
        val g = game(Triple(1, "heretic-raider+feeding-frenzy+sword-axe", Pos(5, 3)), Triple(0, "trench-pilgrim+sword-axe", Pos(6, 3)), Triple(1, "heretic-raider", Pos(5, 4)))
        assertEquals(0, g.hit(0, 1, "sword-axe", "Feeding Frenzy"))
        g.models[1].blood = 2; g.models[2].blood = 1
        assertEquals(2, g.hit(0, 1, "sword-axe", "Feeding Frenzy"))
    }
}

/** Cult of the Black Grail (pp.10-16): Undead Fortitude, Corpulent, Overwhelming Horde, Frightening Speed. */
class BlackGrailSimTest {
    private val data = TestShared.data
    private fun game(vararg ms: Triple<Int, String, Pos>): GameState {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val models = ms.mapIndexed { i, (side, id, pos) -> ModelState(i, side, i, data.model(id), pos) }
        return GameState(data, b, models, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
    }
    private fun GameState.inj(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).injParts.filter { label in it.first }.sumOf { it.second }
    private fun GameState.hit(a: Int, t: Int, w: String, label: String) = attackContext(models[a], data.weapon(w), models[t]).hitParts.filter { label in it.first }.sumOf { it.second }

    @Test fun `Undead Fortitude - -1 INJURY DICE unless the attack has FIRE, Corpulent -2`() {
        val g = game(Triple(0, "trench-pilgrim+pistol+flamethrower", Pos(5, 3)), Triple(1, "corpse-guard", Pos(7, 3)), Triple(1, "amalgam", Pos(9, 3)))
        assertEquals(-1, g.inj(0, 1, "pistol", "Undead Fortitude"))
        assertEquals(0, g.inj(0, 1, "flamethrower", "Undead Fortitude"))
        assertEquals(-2, g.inj(0, 2, "pistol", "Corpulent")); assertEquals(0, g.inj(0, 2, "pistol", "Undead Fortitude"))
    }

    @Test fun `Overwhelming Horde - +1 DICE per other friendly model within 3 inches`() {
        val g = game(Triple(1, "grail-thrall", Pos(5, 3)), Triple(0, "trench-pilgrim+sword-axe", Pos(6, 3)), Triple(1, "grail-thrall", Pos(5, 5)), Triple(1, "grail-thrall", Pos(3, 3)), Triple(1, "grail-thrall", Pos(20, 3)))
        assertEquals(2, g.hit(0, 1, "thrall-attack", "Overwhelming Horde"))
    }

    @Test fun `Frightening Speed - +1 DICE to the Grail Hound's Dash`() {
        val g = game(Triple(1, "grail-hound", Pos(5, 3)), Triple(0, "grail-thrall", Pos(20, 3)))
        assertEquals(1, g.lopingDash(g.models[0])); assertEquals(0, g.lopingDash(g.models[1]))
    }
}

/** Dirge of the Lost Hegemon (p.18): the Urn of the Bitter Ashes. */
class DirgeSimTest {
    private val data = TestShared.data
    @Test fun `Sinister Whispers - -1 DICE to Ranged Attacks against the bearer or a model within 3 inches`() {
        val b = Board(30, 8, MutableList(240) { Terrain.OPEN })
        val ids = listOf(0 to "trench-pilgrim+pistol", 1 to "plague-knight+standard-armour+urn-of-bitter-ashes", 1 to "bereaved", 1 to "bereaved")
        val pos = listOf(Pos(2, 3), Pos(10, 3), Pos(12, 3), Pos(20, 3))
        val g = GameState(data, b, ids.mapIndexed { i, (s, id) -> ModelState(i, s, i, data.model(id), pos[i]) }, 5, TestShared.cache, ArrayList()).also { it.choosers[0] = NoChoice; it.choosers[1] = NoChoice }
        val part = { t: Int -> g.attackContext(g.models[0], data.weapon("pistol"), g.models[t]).hitParts.filter { "Sinister Whispers" in it.first }.sumOf { it.second } }
        assertEquals(-1, part(1)); assertEquals(-1, part(2)); assertEquals(0, part(3))
    }
}
