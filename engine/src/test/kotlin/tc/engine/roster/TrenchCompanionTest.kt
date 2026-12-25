package tc.engine.roster

import tc.engine.data.GameData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TrenchCompanionTest {
    private val data = GameData.loadBundled()
    private val text = javaClass.getResource("/trench-companion-wrath.txt")!!.readText()

    @Test
    fun `the wrath export becomes a roster from names and ids only`() {
        assertTrue(TrenchCompanion.looksLike(text))
        val res = TrenchCompanion.import(data, text)
        println(res.warnings)
        val r = assertNotNull(res.roster)
        println(Rosters.toJson(r))
        assertEquals("700 - Wrath", r.name)
        assertEquals(700, r.budget)
        assertEquals("wrath", r.variant)
        assertEquals(7, r.size)
        assertEquals(700, Rosters.cost(data, r))
        assertEquals(emptyList(), Rosters.validate(data, r).filter { it.severity == Severity.ERROR }.map { it.text })
        println(Rosters.validate(data, r).joinToString("\n") { "${it.severity}: ${it.text}" })
        assertEquals(2, r.models.entries.filter { it.key.startsWith("pit-locust") }.sumOf { it.value })
        assertEquals(3, r.models.entries.filter { it.key.startsWith("yoke-fiend") }.sumOf { it.value })
        val praetor = data.model(r.models.keys.single { it.startsWith("praetor") })
        for (w in listOf("hellblade", "trench-club", "incendiary-grenade")) assertTrue(w in praetor.weapons, "praetor has $w")
        for (g in listOf("lesser-mark-of-cain", "black-heart", "charge-of-hatred")) assertTrue(g in praetor.gear + praetor.abilities, "praetor has $g")
        assertTrue("pistol" !in praetor.weapons && "sword-axe" !in praetor.weapons)
        val sorc = data.model(r.models.keys.single { it.startsWith("sorcerer") })
        assertTrue("musical-instrument" in sorc.gear && "trench-shield" in sorc.gear && "sword-axe" !in sorc.weapons)
        val yokes = r.models.keys.filter { it.startsWith("yoke-fiend") }.map { data.model(it) }
        assertTrue(yokes.any { "flamethrower" in it.weapons && "trench-knife" in it.weapons && "standard-armour" in it.gear })
        assertTrue(yokes.any { "pistol" in it.weapons && "trench-club" in it.weapons })
    }

    @Test
    fun `bad text gives no roster`() {
        assertEquals(null, TrenchCompanion.import(data, "hello").roster)
    }
}

class TrenchCompanionExportTest {
    private val data = GameData.loadBundled()

    @Test
    fun `an imported warband exports and imports again unchanged`() {
        val text = javaClass.getResource("/trench-companion-wrath.txt")!!.readText()
        val r = assertNotNull(TrenchCompanion.import(data, text).roster)
        val out = TrenchCompanionExport.export(data, r)
        println(out.take(1800))
        assertTrue(TrenchCompanion.looksLike(out))
        val back = assertNotNull(TrenchCompanion.import(data, out).roster)
        assertEquals(r.models, back.models)
        assertEquals(r.variant, back.variant)
        assertEquals(r.budget, back.budget)
        assertEquals(r.name, back.name)
        val root = kotlinx.serialization.json.Json.parseToJsonElement(out) as kotlinx.serialization.json.JsonObject
        assertEquals(7, (root["models"] as kotlinx.serialization.json.JsonArray).size)
    }

    /** BUILDER-24: a Grand Cannon kept as a gun battery (Sultanate p.21) is not written to the file, so the export names it. */
    @Test
    fun `the export names the gun batteries and second copies it leaves out`() {
        val plain = Roster("t", mapOf("janissary" to 1), 700)
        assertEquals(emptyList<String>(), TrenchCompanionExport.leftOut(data, plain))
        val battery = plain.copy(armoury = mapOf("grand-cannon" to 2))
        assertEquals(listOf("2 x " + data.weapons.getValue("grand-cannon").name), TrenchCompanionExport.leftOut(data, battery))
        val twice = Roster("t", mapOf("janissary+trench-knife+dup:trench-knife" to 3), 700)
        assertEquals(listOf("3 x " + data.weapons.getValue("trench-knife").name.substringBefore(" (") + " (second copy)"), TrenchCompanionExport.leftOut(data, twice))
    }

    @Test
    fun `sample rosters of every faction round trip`() {
        for (m in listOf(
            mapOf("yuzbasi" to 1, "janissary" to 3),
            mapOf("lieutenant" to 1, "trench-ranger" to 2),
        )) {
            val ok = m.keys.all { it in data.models }
            if (!ok) continue
            val r = Roster("t", m, 700)
            val back = assertNotNull(TrenchCompanion.import(data, TrenchCompanionExport.export(data, r)).roster, "import $m")
            assertEquals(r.models, back.models, "round trip $m")
        }
    }
}
