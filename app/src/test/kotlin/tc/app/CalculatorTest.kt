package tc.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.data.WeaponKind
import tc.engine.dice.Frac
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.rules.Calculator

/** BUILD-24: the calculator's numbers are the fixtures' (those the JS port it replaced was checked against), and its two views fit the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CalculatorTest {
    @get:Rule val rule = createComposeRule()
    private val st = CalculatorState(Holder.data)

    private fun json(name: String) = Json.parseToJsonElement(File("../engine/src/test/resources/$name").readText())

    @Test fun everyFixtureHasTheSameOdds() {
        val scenarios = json("scenarios.json").jsonObject
        val fixtures = json("test_fixtures.json").jsonArray.map { it.jsonObject }
        assertEquals(scenarios.keys, fixtures.map { it.getValue("id").jsonPrimitive.content }.toSet())
        for (f in fixtures) {
            val id = f.getValue("id").jsonPrimitive.content
            val s = scenarios.getValue(id).jsonObject
            fun JsonObject.text(k: String) = getValue(k).jsonPrimitive.content
            fun yes(k: String) = s[k]?.jsonPrimitive?.boolean == true
            val on = buildSet {
                if (s["range"]?.jsonPrimitive?.content == "LONG") add(Situation.LONG)
                if (yes("targetInCover")) add(Situation.COVER)
                if (yes("targetDown")) add(Situation.TARGET_DOWN)
                if (yes("attackerDown")) add(Situation.ATTACKER_DOWN)
                if (yes("attackerCharged")) add(Situation.CHARGED)
            }
            // a Bloodbath takes 3 markers from a Down target, 6 from another (Rulebook p.22)
            val blood = if (yes("bloodbath")) Blood(if (Situation.TARGET_DOWN in on) 3 else 6, Spend.BLOODBATH) else Blood()
            val ctx = st.context(st.data.model(s.text("attackerId")), st.data.weapon(s.text("weaponId")), st.data.model(s.text("defenderId")), on, blood)
                .copy(enforceLoadout = s["enforceLoadout"]?.jsonPrimitive?.boolean ?: true)
            val r = Calculator.duel(st.data, ctx)
            val i = f.getValue("inputs").jsonObject
            assertEquals("$id to hit", i.getValue("hit_net").jsonPrimitive.int, r.resolved.spec.hitNet)
            assertEquals("$id injury dice", i.getValue("inj_dice").jsonPrimitive.int, r.resolved.spec.injDice)
            assertEquals("$id injury modifier", i.getValue("inj_mod").jsonPrimitive.int, r.resolved.spec.injMod)
            assertEquals("$id hit", Frac.parse(f.text("pHit")), r.odds.pHit)
            assertEquals("$id wound", Frac.parse(f.text("pWound")), r.odds.pWound)
            assertEquals("$id down", Frac.parse(f.text("pDownOrWorse")), r.odds.pDownOrWorse)
            assertEquals("$id out", Frac.parse(f.text("pOutOfAction")), r.odds.pOutOfAction)
        }
    }

    /** Blood Markers (Rulebook p.22): +1 INJURY DICE each, 6 (3 if Down) for a Bloodbath and the rest as dice, -1 DICE for each of the attacker's own. */
    @Test fun bloodMarkersChangeTheDice() {
        val plain = st.duel().resolved.spec
        st.blood = Blood(2, Spend.DICE)
        assertEquals(plain.injDice + 2, st.duel().resolved.spec.injDice)
        st.blood = Blood(2, Spend.NONE, attacker = 2)
        assertEquals(plain.copy(hitNet = plain.hitNet - 2), st.duel().resolved.spec)
        st.blood = Blood(5, Spend.BLOODBATH)
        assertNotNull(st.problem)
        st.blood = Blood(6, Spend.BLOODBATH)
        assertEquals(null, st.problem)
        assertEquals(plain.copy(bloodbath = true), st.duel().resolved.spec)
        st.toggle(Situation.TARGET_DOWN); st.blood = Blood()
        val down = st.duel().resolved.spec
        st.blood = Blood(5, Spend.BLOODBATH)
        assertEquals(null, st.problem)
        assertEquals(down.copy(bloodbath = true, injDice = down.injDice + 2), st.duel().resolved.spec)
        // an automatic hit has no to-hit dice to take away
        st.blood = Blood(attacker = 2)
        st.open(st.rows.first { it.weapon.id == "flamethrower" }, st.target)
        assertEquals(0, st.duel().resolved.spec.hitNet)
    }

    @Test fun aSituationOfTheOtherKindOfAttackIsLeftOut() {
        val all = Situation.entries.toSet()
        for (row in st.rows) {
            val c = st.context(row.attacker, row.weapon, st.target, all)
            assertEquals(row.weapon.kind == WeaponKind.RANGED, c.range == tc.engine.rules.RangeBand.LONG)
            assertEquals(row.weapon.kind == WeaponKind.MELEE, c.divingCharge && c.attackerCharged)
        }
    }

    /** APP-181: a model without a profile weapon attacks with one it can buy, as `id+weapon`, and is offered only what the Builder offers it. */
    @Test fun aModelAttacksWithAWeaponItBuys() {
        for (id in listOf("trench-pilgrim", "heretic-trooper", "plague-knight")) {
            val m = st.data.model(id)
            assertTrue("$id has no profile weapon", st.weaponsOf(m).isEmpty())
            assertTrue("$id is not an attacker", m in st.attackers)
            st.pickAttacker(m)
            assertTrue("$id has a weapon before it is known what it buys", st.waiting)
            runBlocking { st.load(m) }
            assertFalse(st.waiting)
            assertEquals(id, st.attacker.id)
            assertTrue("$id attacks as ${st.armed.key}", st.armed.key.startsWith("$id+"))
            val options = Rosters.options(st.data, Roster("t", mapOf(id to 1), 100000, null, 1000), id).filter { it.id in st.data.weapons }
            val refused = options.filter { !it.allowed }.map { it.id }.toSet()
            assertTrue(refused.isNotEmpty())
            assertEquals("$id is offered what the Builder refuses", emptySet<String>(), st.boughtBy(m).map { it.weapon.id }.toSet() intersect refused)
            for (row in st.boughtBy(m)) { st.weapon = row.weapon; assertTrue("$id ${row.weapon.id}", st.duel().odds.pHit.toDouble() > 0) }
        }
    }

    /** APP-241: what a model can buy comes a moment later: its own weapon is there at once, one it must buy waits, and a late answer changes no other attacker. */
    @Test fun theWeaponsToBuyComeLater() {
        val asked = ArrayList<String>()
        val late = CalculatorState(Holder.data) { asked += it; Rosters.arms(Holder.data, it) }
        assertFalse("the first attacker carries its weapon", late.waiting)
        val rifle = late.weapon
        val pilgrim = late.data.model("trench-pilgrim"); val yuzbasi = late.data.model("yuzbasi")
        late.pickAttacker(pilgrim)
        assertTrue(late.waiting); assertEquals("kept until it is known", rifle, late.weapon)
        late.pickAttacker(yuzbasi)
        late.weapon = late.weaponsOf(yuzbasi).last()
        val own = late.weapon
        assertFalse("its own weapon needs no answer", late.waiting)
        runBlocking { late.load(pilgrim) }
        assertEquals(own, late.weapon); assertEquals(yuzbasi, late.attacker)
        runBlocking { late.load(yuzbasi); late.load(yuzbasi) }
        assertEquals("a weapon picked meanwhile stays", own, late.weapon)
        assertEquals("asked once each", listOf("trench-pilgrim", "yuzbasi"), asked)
        late.pickAttacker(pilgrim)
        assertFalse("known by now", late.waiting); assertTrue(late.armed.key.startsWith("trench-pilgrim+"))
    }

    @Test fun everyAttackerHasAWeapon() {
        runBlocking { st.attackers.filter { st.weaponsOf(it).isEmpty() }.forEach { st.load(it) } }
        assertEquals(emptyList<String>(), st.attackers.filter { st.weaponsOf(it).isEmpty() && st.boughtBy(it).isEmpty() }.map { it.id })
        assertTrue("a Mercenary with no weapon attacks", st.attackers.none { it.id.startsWith("ammo-monk") })
        assertTrue("a bought weapon is in the grid", st.rows.all { it.attacker.key == it.attacker.id })
    }

    /** The list shows the profile's weapons first, then those to buy, each under its heading. */
    @Test @Config(qualifiers = "w411dp-h891dp") fun theWeaponListStartsWithItsOwn() { Tr.with(Lang.EN) {
        val yuzbasi = st.data.model("yuzbasi")
        st.pickAttacker(yuzbasi)
        runBlocking { st.load(yuzbasi) }
        assertEquals("yuzbasi", st.armed.key)
        assertEquals("halberd-gun-ranged", st.weapon.id)
        assertTrue(st.boughtBy(yuzbasi).isNotEmpty())
        rule.setContent { TcTheme { CalculatorScreen(st) {} } }
        rule.onNodeWithTag("calc.weapon").performClick()
        rule.waitForIdle()
        fun top(key: String) = rule.onNodeWithText(Tr.t(key).uppercase()).fetchSemanticsNode().positionInRoot.y
        assertTrue(top("ui.calc.weapon.own") < top("ui.calc.weapon.buy"))
    } }

    /** Every weapon against every model has odds, and the ones the duel shows. */
    @Test fun theGridAgreesWithTheDuel() {
        val on = setOf(Situation.COVER, Situation.TARGET_DOWN)
        val odds = st.rows.map { st.rowOdds(it, on) }
        assertTrue(odds.all { it.size == st.models.size })
        st.on = on
        st.open(st.rows[7], st.models[20])
        assertEquals(odds[7][20], st.duel().odds)
    }

    @Test fun shownNumbers() { Tr.with(Lang.EN) {
        assertEquals("99.9%", oddsPct(0.99999)); assertEquals("100.0%", oddsPct(1.0)); assertEquals("58.3%", oddsPct(7 / 12.0))
        assertEquals("never", oneIn(0.0)); assertEquals("always", oneIn(1.0)); assertEquals("1 in 2.4", oneIn(5 / 12.0)); assertEquals("1 in 36", oneIn(1 / 36.0))
    } }

    private fun views(lang: Lang, wide: Boolean) { Tr.with(lang) {
        rule.setContent { TcTheme { CalculatorScreen(st) {} } }
        rule.waitForIdle()
        if (wide) rule.assertNoScrollExcept("calc.setup", "calc.results") else rule.assertNoScrollExcept("calc.page")
        for (tag in listOf("calc.attacker", "calc.weapon", "calc.target")) rule.onNodeWithTag(tag).assertIsDisplayed()
        for (m in Metric.entries) rule.onNodeWithTag("calc.meter.${m.name.lowercase()}").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("calc.tab.grid").performClick()
        rule.waitForIdle()
        assertTrue("the grid tab was not picked", st.grid)
        // every row, not just the first: a row that comes from the other thread while the cells are searched can take a node away in the middle of it
        rule.waitUntil(60_000) { st.table().all { it != null } }
        rule.waitForIdle()
        rule.onNodeWithTag("calc.grid").assertIsDisplayed()
        // a cell opens as a duel
        val row = st.rows[0]; val target = st.models[1]
        val name = gridName(row.attacker) + " · " + tc.engine.i18n.Names.weaponNamed(row.weapon.name)
        val p = Metric.OUT.of(st.table()[0]!![1])
        val says = Tr.t("ui.calc.grid.cell", "attacker" to name, "target" to gridName(target), "p" to oddsPct(p))
        // the odds are worked out on another thread, so the cell may be drawn a moment after the table has them
        rule.waitUntil(20_000) { rule.onAllNodesWithContentDescription(says).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription(says).performClick()
        rule.waitForIdle()
        assertEquals(listOf(row.attacker.id, row.weapon.id, target.id), listOf(st.attacker.id, st.weapon.id, st.target.id))
        rule.onNodeWithTag("calc.attacker").assertIsDisplayed()
    } }

    @Test @Config(qualifiers = "w891dp-h411dp-land") fun landscapePhone() = views(Lang.EN, wide = true)
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun smallLandscapeSpanish() = views(Lang.ES, wide = true)
    @Test @Config(qualifiers = "w411dp-h891dp") fun portraitPhone() = views(Lang.EN, wide = false)
    @Test @Config(qualifiers = "w360dp-h640dp") fun smallPortraitSpanish() = views(Lang.ES, wide = false)
}
