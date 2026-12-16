package tc.engine.i18n

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import tc.engine.data.InfoJson
import tc.engine.roster.Variants
import tc.engine.sim.Maps
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import kotlin.test.*

/** APP-64 LN: the Spanish names table (`names.es.json`) is complete and well formed. Nothing shows it until Christian approves it. */
class NamesEsTest {
    private val data = TestShared.data
    private val table: Map<String, Map<String, String>> by lazy {
        val raw = NamesEsTest::class.java.getResourceAsStream("/i18n/names.es.json")!!.readBytes().toString(Charsets.UTF_8)
        InfoJson.decodeFromString(MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer())), raw)
    }

    /** Kinds still to be named. */
    private val namesEsPending = emptySet<String>()

    private val english: Map<String, Map<String, String>> by lazy {
        mapOf(
            "model" to data.models.values.associate { it.id to it.name },
            "weapon" to data.weapons.values.associate { it.id to it.name },
            "rule" to data.rules.values.associate { it.id to it.name },
            "faction" to data.models.values.map { it.faction }.distinct().associate { Names.idOf(it) to it },
            "variant" to Variants.all.associate { it.id to it.name },
            "scenario" to Scenario.all.associate { it.id to it.name },
            "map" to Maps.all.associate { it.id to it.name },
            "piece" to Maps.all.flatMap { m -> m.placements.map { it.piece.name } }.distinct().associate { Names.idOf(it) to it },
        )
    }

    /** Christian (2026-12-16): a Spanish name never carries the Glory cost, so two entries that differ only by it share their Spanish name. */
    private val GLORY = Regex(" \\((\\d+ )?Glory\\)")

    @Test fun `no Spanish name carries a Glory cost`() {
        assertEquals(emptyList(), table.values.flatMap { it.values }.filter { "de gloria)" in it || "Glory)" in it })
    }

    @Test fun `every name of every kind has a Spanish one`() {
        assertTrue(namesEsPending.none { it in table }, "listed as pending but in the table")
        for ((kind, names) in english) assertEquals(emptyList(), (names.keys - table.getValue(kind).keys).sorted(), "no Spanish $kind")
    }

    @Test fun `two different English names never share a Spanish one and the same English name has one Spanish name`() {
        for ((kind, names) in english) {
            val es = table.getValue(kind)
            assertEquals(emptyList(), names.entries.groupBy { es.getValue(it.key).lowercase() }.values.filter { g -> g.map { it.value.replace(GLORY, "") }.distinct().size > 1 }.map { g -> g.map { it.value } }, "$kind: shared Spanish")
            assertEquals(emptyList(), names.entries.groupBy { it.value }.values.filter { g -> g.map { es.getValue(it.key) }.distinct().size > 1 }.map { g -> g.first().value }, "$kind: two Spanish")
        }
    }

    @Test fun `CAPS keywords stay as they are and no name holds a brace`() {
        val caps = Regex("\\b[A-Z]{3,}(?: [A-Z]{3,})*\\b")
        for ((kind, es) in table) for ((id, name) in es) {
            assertFalse('{' in name || '}' in name, "$kind $id")
            val en = english[kind]?.get(id) ?: continue
            for (k in caps.findAll(en)) assertTrue(k.value in name, "$kind $id: ${k.value} is gone from $name")
        }
    }

    @Test fun `the table is sorted`() {
        assertEquals(table.keys.sorted(), table.keys.toList())
        for ((kind, es) in table) assertEquals(es.keys.sorted(), es.keys.toList(), kind)
    }
}
