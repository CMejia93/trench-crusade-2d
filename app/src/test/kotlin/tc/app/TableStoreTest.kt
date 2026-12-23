package tc.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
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

/** APP-199: the player's own maps are kept one by one, under ids that never change. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TableStoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val device = AndroidDevice(ctx)
    private val raw = ctx.getSharedPreferences("tables", Context.MODE_PRIVATE)

    @After fun clean() { raw.edit().clear().commit() }

    @Test fun everyBuiltInTableSurvivesACopy() {
        for (l in Maps.all) {
            val own = TableStore.copyOf(device, l, "Mine ${l.id}")
            assertTrue(own.id.startsWith("own-"))
            assertTrue(TableStore.save(device, own, MapState.READY))
            val back = TableStore.all(device).single { it.id == own.id }
            assertEquals("Mine ${l.id}", back.name)
            assertEquals(MapState.READY, back.state)
            assertEquals(MapIo.toJson(own), MapIo.toJson(back.layout!!))
            assertEquals("no texts of the built-in table", "", back.layout.blurb + back.layout.scene + back.layout.logic)
        }
        assertEquals(Maps.all.size, TableStore.all(device).size)
    }

    @Test fun aNewNameKeepsTheId() {
        val own = TableStore.copyOf(device, Maps.gallowsRedoubt, "Before")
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
        val overlap = MapIo.toJson(Maps.gallowsRedoubt.with(id = "own-over", placements = Maps.gallowsRedoubt.placements.let { it + it[0].with(id = "again") }))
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
}
