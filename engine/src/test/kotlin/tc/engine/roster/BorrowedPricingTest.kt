package tc.engine.roster

import tc.engine.sim.TestShared
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * RULES-1 and RULES-3: kit borrowed from another armoury ("id@SRC" in the model key) is bought from that armoury, so it costs what that armoury
 * charges. Court p.29 (Envious Eyes: Battlekit "that have a cost in 👑" from the New Antioch, Trench Pilgrims, Iron Sultanate or Heretic Legions
 * Armouries); Sultanate p.23 (Weapon Collections: "purchase 1 piece of Battlekit from the New Antioch Armoury, and 1 piece ... from the Trench
 * Pilgrims Armoury"); Black Grail p.11 (Knight of the Rotten Cross: a Weapon "from the New Antioch or Heretic Legions Armoury Tables").
 */
class BorrowedPricingTest {
    private val data = TestShared.data
    private fun problems(variant: String?, vararg m: Pair<String, Int>) = Rosters.validate(data, Roster("t", mapOf(*m), 3000, variant, 20))
    private fun errs(variant: String?, vararg m: Pair<String, Int>) = problems(variant, *m).filter { it.severity == Severity.ERROR }.map { it.text }
    private fun options(variant: String?, key: String, vararg others: Pair<String, Int>) =
        Rosters.options(data, Roster("e", mapOf(*others) + (key to 1), 100000, variant, 1000), key)

    @Test fun `House of Wisdom pays the source armoury's price`() {
        val alch = Rosters.bareKey(data, "jabirean-alchemist")
        val fromTp = data.model("$alch+martyrdom-pills@TP"); val fromNa = data.model("$alch+martyrdom-pills@NA")
        val bare = data.model(alch)
        assertEquals(20, data.totalCost(fromTp) - data.totalCost(bare), "Trench Pilgrims sell Martyrdom Pills for 20 ducats (TP p.6)")
        assertEquals(0, data.gloryCost(fromTp) - data.gloryCost(bare))
        assertEquals(0, data.totalCost(fromNa) - data.totalCost(bare))
        assertEquals(1, data.gloryCost(fromNa) - data.gloryCost(bare), "New Antioch sells them for 1 Glory")
        assertEquals(setOf("martyrdom-pills@NA", "martyrdom-pills@TP"), options("wisdom", alch).filter { it.id.startsWith("martyrdom-pills") }.map { it.id }.toSet())
        assertTrue(errs("wisdom", "jabirean-alchemist+martyrdom-pills@TP" to 1).none { "Armoury" in it }, errs("wisdom", "jabirean-alchemist+martyrdom-pills@TP" to 1).toString())
        // an armoury the variant does not borrow from is refused
        assertTrue(errs("wisdom", "jabirean-alchemist+martyrdom-pills@PROCESSION" to 1).any { "cannot be taken from the Procession Armoury" in it })
    }

    @Test fun `Envy borrows only what costs ducats at the source`() {
        val hk = Rosters.bareKey(data, "hell-knight")
        assertEquals(listOf("TP"), Rosters.envySources(data, "martyrdom-pills"), "20 ducats from the Trench Pilgrims; 1 Glory from New Antioch")
        val ids = options("envy", hk, "hell-knight" to 1).filter { it.allowed }.map { it.id }
        assertTrue("martyrdom-pills@TP" in ids && "martyrdom-pills@NA" !in ids, ids.filter { "pills" in it }.toString())
        // the Flail/Scourge is a Trench Pilgrims piece too, not only a Sloth item
        assertEquals(listOf("TP"), Rosters.envySources(data, "flail-scourge"))
        assertEquals(5, data.totalCost(data.model("$hk+flail-scourge@TP")) - data.totalCost(data.model(hk)))
        // the Heretic Legions Armoury is one Envy borrows from (Court p.29)
        assertTrue(data.weapons.values.any { w -> "ARMOURY:HL" in w.tags && "HL" in Rosters.envySources(data, w.id) })
        // a Machine Gun is 2 Glory in the Trench Pilgrims armoury: only New Antioch, Sultanate or Heretic Legions lend it for ducats
        assertTrue("TP" !in Rosters.envySources(data, "machine-gun") && "NA" in Rosters.envySources(data, "machine-gun"))
    }

    @Test fun `a Rotten Cross weapon is priced by the armoury it comes from (RULES-3)`() {
        val pk = Rosters.bareKey(data, "plague-knight", listOf("standard-armour", "knight-rotten-cross"))
        val base = data.model(pk)
        val hb = data.model("$pk+hellblade@HL")
        assertEquals(0, data.totalCost(hb) - data.totalCost(base), "Heretic Legions sell the Hellblade for 1 Glory, no ducats")
        assertEquals(1, data.gloryCost(hb) - data.gloryCost(base))
        assertTrue(errs(null, "$pk+hellblade@HL" to 1).none { "Armoury" in it || "only 1 Weapon" in it }, errs(null, "$pk+hellblade@HL" to 1).toString())
    }

    @Test fun `an old roster without a source still validates, with a note`() {
        val old = problems("wisdom", "jabirean-alchemist+martyrdom-pills" to 1)
        assertTrue(old.none { it.severity == Severity.ERROR && "Armoury" in it.text }, old.toString())
        assertTrue(old.any { it.severity == Severity.WARNING && "no source armoury" in it.text }, old.toString())
    }
}
