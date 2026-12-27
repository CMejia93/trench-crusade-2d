package tc.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tc.engine.sim.MapEdit
import tc.engine.sim.MapIo
import tc.engine.sim.Maps
import tc.engine.sim.Placement
import tc.engine.sim.Pos

/** APP-199: the player's own maps are kept one by one, under ids that never change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TableStoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val device = AndroidDevice(ctx)
    private val raw = ctx.getSharedPreferences("tables", Context.MODE_PRIVATE)

    @After fun clean() { raw.edit().clear().commit() }

    @Test fun everyBuiltInTableSurvivesACopy() {
        for (l in Maps.all + tc.engine.sim.Places.crossroads.with(id = "set", setting = tc.engine.sim.Setting.CLAY)) {
            val own = TableStore.copyOf(device, l, "Mine ${l.id}")
            assertEquals(l.id, l.setting to l.digs, own.setting to own.digs)
            assertTrue(own.id.startsWith("own-"))
            assertTrue(TableStore.save(device, own, MapState.READY))
            val back = TableStore.all(device).single { it.id == own.id }
            assertEquals("Mine ${l.id}", back.name)
            assertEquals(MapState.READY, back.state)
            assertEquals(MapIo.toJson(own), MapIo.toJson(back.layout!!))
            assertEquals("no texts of the built-in table", "", back.layout.blurb + back.layout.scene + back.layout.logic)
        }
        assertEquals(Maps.all.size + 1, TableStore.all(device).size)
    }

    @Test fun aNewNameKeepsTheId() {
        val own = TableStore.copyOf(device, tc.engine.sim.Places.crossroads, "Before")
        TableStore.save(device, own)
        TableStore.save(device, own.with(name = "After"))
        val m = TableStore.all(device).single()
        assertEquals(own.id to "After", m.id to m.name)
        assertEquals("After 2", TableStore.freeName(device, "After"))
        assertEquals("Other", TableStore.freeName(device, "Other"))
        assertNotEquals(TableStore.newId(device), TableStore.newId(device))
        TableStore.delete(device, own.id)
        assertTrue(raw.all.isEmpty())
    }

    @Test fun aMapThatCannotBeReadIsListedAndBreaksNoOther() {
        TableStore.save(device, MapEdit.empty("own-good", "Good"))
        val overlap = MapIo.toJson(tc.engine.sim.Places.crossroads.with(id = "own-over", placements = tc.engine.sim.Places.crossroads.placements.let { it + it[0].with(id = "again") }))
        raw.edit().putString("own-bad", "{not a map").putString("own-over", overlap).putInt("own-odd", 3).commit()
        val all = TableStore.all(device)
        assertEquals(setOf("own-good", "own-bad", "own-over", "own-odd"), all.map { it.id }.toSet())
        assertEquals(listOf("own-good"), all.filter { it.layout != null }.map { it.id })
        TableStore.delete(device, "own-bad")
        assertEquals(3, TableStore.all(device).size)
    }

    @Test fun aCheckCountsOnlyForTheVersionThatMadeItAndUntilTheNextChange() {
        val l = MapEdit.empty("own-a", "A")
        TableStore.save(device, l)
        assertNull(TableStore.all(device).single().state)
        TableStore.setState(device, "own-a", MapState.WARNINGS)
        assertEquals(MapState.WARNINGS, TableStore.all(device).single().state)
        raw.edit().putString("own-a.check", "WARNINGS|0.1.1 (1)").commit()
        assertNull("another version of the app", TableStore.all(device).single().state)
        TableStore.setState(device, "own-a", MapState.READY)
        TableStore.save(device, l)
        assertNull("changed since", TableStore.all(device).single().state)
    }

    /** APP-200: the text Share sends comes back as the same map, under its id unless a different map has it. */
    @Test fun aSharedMapIsImportedAsItWas() {
        val own = TableStore.copyOf(device, tc.engine.sim.Places.crossroads, "Shared")
        val text = MapIo.toJson(own)
        val first = TableStore.import(device, "  $text\n") as MapImport.Done
        assertEquals(own.id, first.map.id)
        assertFalse(first.wallsChanged)
        assertEquals(own.setting, first.map.setting)
        assertEquals(text, MapIo.toJson(TableStore.all(device).single().layout!!))
        assertEquals("Shared", (TableStore.import(device, text) as MapImport.Already).name)
        // renamed here: still the same map
        TableStore.save(device, own.with(name = "Renamed"))
        assertEquals("Renamed", (TableStore.import(device, text) as MapImport.Already).name)
        // a different map under the same id gets a new one, and both are kept
        TableStore.save(device, MapEdit.empty(own.id, "Shared"))
        val other = TableStore.import(device, text) as MapImport.Done
        assertNotEquals(own.id, other.map.id)
        assertEquals("Shared 2", other.map.name)
        assertEquals(2, TableStore.all(device).size)
    }

    @Test fun aMapWithABuiltInIdGetsOneOfItsOwnAndSaysWhenItsWallsChange() {
        val results = Maps.all.map { l -> l to TableStore.import(device, MapIo.toJson(l)) as MapImport.Done }
        for ((l, r) in results) {
            assertTrue(r.map.id.startsWith("own-"))
            val a = Maps.board(l); val b = Maps.board(r.map)
            val same = a.width == b.width && (0 until a.width).all { x -> (0 until a.height).all { y -> a.at(Pos(x, y)) == b.at(Pos(x, y)) && a.heightAt(Pos(x, y)) == b.heightAt(Pos(x, y)) } }
            assertEquals(l.id, !same, r.wallsChanged)
        }
    }

    @Test fun whatIsNotAPlayableMapFileIsRefused() {
        fun why(text: String) = (TableStore.import(device, text) as MapImport.Refused).why
        for (text in listOf("", "hello", "{}", "[1,2]", "{\"schemaVersion\":4}", "{\"schemaVersion\":99}", "[".repeat(100_000), "{\"a\":".repeat(50_000)))
            assertEquals(text.take(30), "ui.maps.import.notMap", why(text))
        assertEquals("ui.maps.import.tooBig", why(" ".repeat(MAX_MAP_TEXT + 1)))
        val l = tc.engine.sim.Places.crossroads.with(id = "own-x")
        val off = MapIo.toJson(l.with(placements = l.placements.let { listOf(it[0].let { p -> Placement(p.piece, 35, 35, single = true, id = "off") }) }, mirror = false))
        assertEquals("ui.maps.import.broken", why(off))
        assertEquals("ui.maps.import.broken", why(MapIo.toJson(l.with(placements = l.placements + l.placements[0].with(id = "again")))))
        assertTrue(raw.all.isEmpty())
    }
}
