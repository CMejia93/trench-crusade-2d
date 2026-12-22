package tc.engine.rules

import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import tc.engine.data.GameData
import tc.engine.dice.AttackSpec
import tc.engine.dice.Frac
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Names each Phase 0 case as a real attacker / weapon / defender scenario and checks the whole pipeline. */
class ResolverTest {
    private val data = GameData.loadBundled()
    private val fixtures = ObjectMapper().readTree(javaClass.getResourceAsStream("/test_fixtures.json")!!).associateBy { it["id"].asText() }

    /** Scenarios live in scenarios.json so the app's calculator is tested on the same cases (CalculatorTest). */
    private val scenarios: Map<String, AttackContext> =
        ObjectMapper().readTree(javaClass.getResourceAsStream("/scenarios.json")!!).fields().asSequence().associate { (id, n) ->
            fun bool(k: String, d: Boolean = false) = if (n.has(k)) n[k].asBoolean() else d
            id to AttackContext(
                attackerId = n["attackerId"].asText(), weaponId = n["weaponId"].asText(), defenderId = n["defenderId"].asText(),
                range = if (n.has("range")) RangeBand.valueOf(n["range"].asText()) else RangeBand.SHORT,
                targetInCover = bool("targetInCover"), targetDown = bool("targetDown"), attackerDown = bool("attackerDown"),
                attackerCharged = bool("attackerCharged"), bloodbath = bool("bloodbath"), enforceLoadout = bool("enforceLoadout", true),
            )
        }

    @Test
    fun `every fixture has a named scenario`() = assertEquals(fixtures.keys, scenarios.keys)

    @TestFactory
    fun `resolver builds the fixture's dice and odds from names alone`() = scenarios.map { (id, ctx) ->
        DynamicTest.dynamicTest("case $id: ${fixtures.getValue(id)["label"].asText()}") {
            val f = fixtures.getValue(id)
            val i = f["inputs"]
            val expected = AttackSpec(
                hitNet = i["hit_net"].asInt(), injDice = i["inj_dice"].asInt(), injMod = i["inj_mod"].asInt(),
                critBonus = if (i.has("crit_bonus")) i["crit_bonus"].asInt() else 1,
                autoHit = i.has("auto_hit") && i["auto_hit"].asBoolean(),
                bloodbath = i.has("bloodbath") && i["bloodbath"].asBoolean(),
            )
            val r = Calculator.duel(data, ctx)
            assertEquals(expected, r.resolved.spec, r.resolved.breakdown.joinToString("; "))
            assertEquals(Frac.parse(f["pHit"].asText()), r.odds.pHit)
            assertEquals(Frac.parse(f["pWound"].asText()), r.odds.pWound)
            assertEquals(Frac.parse(f["pOutOfAction"].asText()), r.odds.pOutOfAction)
        }
    }

    @Test
    fun `armour cap holds when modifiers exceed minus three`() {
        // Reinforced + Shield (-3) plus a hypothetical extra point of armour must still stop at -3.
        val models = """{"rulesVersion":"1.1","items":[
            {"id":"a","name":"A","faction":"f","role":"r","baseMm":25,"move":6,"ranged":0,"baseCost":0,"weapons":["gun"]},
            {"id":"d","name":"D","faction":"f","role":"r","baseMm":25,"move":6,"baseCost":0,"armour":2,"gear":["reinforced","shield"]}]}"""
        val weapons = """{"rulesVersion":"1.1","items":[{"id":"gun","name":"Gun","kind":"RANGED","range":18}]}"""
        val rules = """{"rulesVersion":"1.1","items":[
            {"id":"reinforced","name":"R","effects":[{"stat":"ARMOUR","amount":2,"scope":"DEFENDING"}]},
            {"id":"shield","name":"S","effects":[{"stat":"ARMOUR","amount":1,"scope":"DEFENDING"}]}]}"""
        val d = GameData.fromJson(models, weapons, rules)
        val r = Resolver.resolve(d, AttackContext("a", "gun", "d"))
        assertEquals(-3, r.spec.injMod)
        assertTrue(r.breakdown.any { "capped" in it })
    }

    @Test
    fun `TOUGH targets are flagged`() {
        assertTrue(Resolver.resolve(data, scenarios.getValue("8")).targetHasTough)
        assertEquals(false, Resolver.resolve(data, scenarios.getValue("1")).targetHasTough)
    }

    @Test
    fun `a weapon the attacker does not carry is rejected`() {
        assertFailsWith<IllegalArgumentException> {
            Resolver.resolve(data, AttackContext("janissary", "trench-club", "azeb-skirmisher"))
        }
    }

    @Test
    fun `breakdown explains the modifiers`() {
        val b = Resolver.resolve(data, scenarios.getValue("7")).breakdown.joinToString("\n")
        assertTrue("ARMOUR PIERCING" in b, b)
        assertTrue("armour 3" in b, b)
    }

    @Test
    fun `ammunition applies only to the weapon it is bound to`() {
        val models = """{"rulesVersion":"1.1","items":[
            {"id":"a","name":"A","faction":"f","role":"r","baseMm":25,"move":6,"ranged":0,"baseCost":0,
             "weapons":["rifle","pistol"],"gear":["ap"],"ammoOn":{"ap":"rifle"}},
            {"id":"d","name":"D","faction":"f","role":"r","baseMm":25,"move":6,"baseCost":0,"gear":["armour"]}]}"""
        val weapons = """{"rulesVersion":"1.1","items":[
            {"id":"rifle","name":"Rifle","kind":"RANGED","range":18},{"id":"pistol","name":"Pistol","kind":"RANGED","range":8}]}"""
        val rules = """{"rulesVersion":"1.1","items":[
            {"id":"ap","name":"AP","tags":["AMMUNITION"],"effects":[{"stat":"ARMOUR_PIERCING","when":["RANGED"]}]},
            {"id":"armour","name":"Armour","effects":[{"stat":"ARMOUR","amount":2,"scope":"DEFENDING"}]}]}"""
        val d = GameData.fromJson(models, weapons, rules)
        assertEquals(-1, Resolver.resolve(d, AttackContext("a", "rifle", "d")).spec.injMod)
        assertEquals(-2, Resolver.resolve(d, AttackContext("a", "pistol", "d")).spec.injMod)
    }
}
