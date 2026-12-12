package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Kit a list sells can be bought: `Rosters.options` offers it to a model it is meant for, and `Rosters.isInnate` (which the Builder uses to lock a row as
 * "always") does not call it fixed until it is bought (docs/fixed-bugs.md, 2026-12-12, Cloak of the Morningstar).
 */
class BuyableKitTest {
    private val data = GameData.loadBundled()
    private fun errs(r: Roster) = Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text }

    /** Offered as a purchase the Builder can tick: allowed by the engine and not locked as INNATE. */
    private fun buyable(r: Roster, key: String, id: String): Boolean {
        val o = Rosters.options(data, r, key).firstOrNull { it.id == id } ?: return false
        return o.allowed && !o.has && !Rosters.isInnate(data, data.model(key), id)
    }

    @Test fun `the Cloak of the Morningstar can be bought by a Praetor and a Desecrated Saint (Court pp17-19)`() {
        // "Cloak of the Morningstar | 3 Glory | ELITE or Desecrated Saint only, Limit: 1" (p.18); Desecrated Saints "can replace their armour with" it (p.17)
        val praetor = Rosters.bareKey(data, "praetor"); val saint = Rosters.bareKey(data, "desecrated-saint"); val sorcerer = Rosters.bareKey(data, "sorcerer")
        val r = Roster("pride", mapOf(praetor to 1, saint to 1, sorcerer to 1, Rosters.bareKey(data, "yoke-fiend") to 2), 1000, "pride", 10)
        assertTrue(buyable(r, praetor, "cloak-of-the-morningstar"))
        assertTrue(buyable(r, saint, "cloak-of-the-morningstar"))
        assertTrue(buyable(r, sorcerer, "cloak-of-the-morningstar"))
        // once bought it stays on (INNATE) and the Praetor's Reinforced Armour goes (one suit of Armour)
        val cloaked = Rosters.withKit(data, praetor, "cloak-of-the-morningstar")
        assertTrue(Rosters.isInnate(data, data.model(cloaked), "cloak-of-the-morningstar") || "cloak-of-the-morningstar" in data.model(cloaked).gear)
        assertFalse("reinforced-armour" in data.model(cloaked).gear)
        // Limit: 1 - one Cloak is accepted, a second is refused
        val troopFlag = Rosters.withKit(data, sorcerer, "troop-flag-pride")
        val one = Roster("pride", mapOf(cloaked to 1, saint to 1, troopFlag to 1, Rosters.bareKey(data, "yoke-fiend") to 2), 1000, "pride", 10)
        assertTrue(errs(one).none { "Cloak" in it }, "${errs(one)}")
        val two = one.copy(models = one.models - saint + (Rosters.withKit(data, saint, "cloak-of-the-morningstar") to 1))
        assertTrue(errs(two).any { "Cloak of the Morningstar" in it && "limit 1 per warband" in it }, "${errs(two)}")
        // and the Saint is no longer offered it while the Praetor has it
        assertFalse(buyable(one, saint, "cloak-of-the-morningstar"))
    }

    @Test fun `a Hell Knight keeps its Infernal Iron Armour and cannot wear the Cloak (Court p12)`() {
        val knight = Rosters.bareKey(data, "hell-knight")
        val r = Roster("pride", mapOf(knight to 1, Rosters.bareKey(data, "praetor") to 1), 1000, "pride", 10)
        assertFalse(buyable(r, knight, "cloak-of-the-morningstar"))
    }

    @Test fun `INNATE kit a Sin armoury sells is not locked before it is bought (Court pp29-30)`() {
        val saint = data.model(Rosters.bareKey(data, "desecrated-saint")); val knight = data.model(Rosters.bareKey(data, "hell-knight"))
        assertFalse(Rosters.isInnate(data, saint, "iron-maiden-flail-saint"))
        assertFalse(Rosters.isInnate(data, knight, "craven-vassalage-moloch"))
        assertFalse(Rosters.isInnate(data, knight, "craven-vassalage-leviathan"))
        // an entry's own INNATE kit and a Mercenary's kit stay fixed
        assertTrue(Rosters.isInnate(data, data.models.getValue("hell-knight"), "infernal-iron-armour"))
        assertTrue(Rosters.isInnate(data, data.models.getValue("sorcerer"), "burning-inferno") || "burning-inferno" in data.models.getValue("sorcerer").abilities)
    }

    @Test fun `a Defenders Janissary Officer can have the Regimental Kasik (Sultanate p19, Rulebook p65)`() {
        // "A Defenders of the Iron Wall Warband can have 0-2 Janissaries, which have the ELITE Keyword" (p.19): the Kaşık is for Janissaries
        val officer = Rosters.bareKey(data, "janissary-officer")
        val r = Roster("iw", mapOf(officer to 1, Rosters.bareKey(data, "silahdar") to 1), 1000, "ironwall", 10)
        assertTrue(buyable(r, officer, "regimental-kasik"))
        assertEquals(emptyList(), errs(r.copy(models = mapOf(Rosters.withKit(data, officer, "regimental-kasik") to 1, Rosters.bareKey(data, "silahdar") to 1))).filter { "Ka" in it })
    }
}
