package tc.engine.roster

import tc.engine.sim.TestShared
import tc.engine.sim.GameState
import tc.engine.sim.Simulator
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * BUILDER-9: each model's own price carries the variant's price changes, and the lines of the warband list add up to the total.
 * The variant prices are those in `Variants.kt` (audited in the New Antioch and Heretic Legions audit docs): Free State of Prussia, Incendiary Grenades
 * 15 ducats; Kingdom of Alba, Great Sword/Axe 7 ducats and Cold Steel (the first copy of each Melee Weapon at half price); Knights of Avarice, the
 * first Goetic Warlock 110 ducats.
 */
class LineCostsTest {
    private val data = TestShared.data

    private fun key(id: String, vararg kit: String) = Rosters.bareKey(data, id, kit.toList())
    private fun sums(r: Roster) {
        assertEquals(Rosters.cost(data, r), Rosters.modelCosts(data, r).sum(), "model costs add up to the warband's cost")
        assertEquals(Rosters.cost(data, r), Rosters.lineCosts(data, r).values.sum(), "lines add up to the warband's cost")
    }

    @Test fun `Prussia Incendiary Grenades are 15 ducats in each model's price`() {
        val with = key("lieutenant", "incendiary-grenade")
        val plain = key("lieutenant")
        val r = Roster("p", mapOf(with to 3, plain to 1), 1000, "prussia")
        sums(r)
        val lines = Rosters.lineCosts(data, r)
        val diff = (lines.getValue(with) - lines.getValue(plain) * 3) / 3
        assertEquals(15, diff, "each grenade adds the variant's 15 ducats")
    }

    @Test fun `Cold Steel halves only the first copy for the whole warband`() {
        val g = key("lieutenant", "great-sword-axe")
        val r = Roster("a", mapOf(g to 2), 1000, "alba")
        sums(r)
        val c = Rosters.modelCosts(data, r)
        assertEquals(7 / 2, c[1] - c[0], "the first model takes the half-price discount, the second pays the full 7")
    }

    @Test fun `a firstOnly model price goes to the first model only`() {
        val w = key("goetic-warlock-legions")
        val r = Roster("k", mapOf(w to 2), 1000, "avarice")
        sums(r)
        val c = Rosters.modelCosts(data, r)
        assertEquals(110, c[0])
        assertEquals(data.totalCost(data.model(w)), c[1])
    }

    @Test fun `a game knows each model's price in its warband`() {
        val r = Roster("p", mapOf(key("lieutenant", "incendiary-grenade") to 1), 1000, "prussia")
        val g: GameState = Simulator.newGameUndeployed(data, TestShared.cache, Rosters.warband(data, r, "A"), Rosters.warband(data, Roster("b", mapOf(key("lieutenant") to 1)), "B"), true)
        assertEquals(Rosters.cost(data, r), g.cost(g.models[0]))
        assertEquals(data.totalCost(g.models[1].def), g.cost(g.models[1]))
    }
}
