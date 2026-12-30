package tc.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import tc.engine.sim.Personality

/** APP-118 part 2: the stores moved to the shared code still read what the Android app saved before, and a match starts as it was set up. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoresTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val device = AndroidDevice(ctx)
    private fun old(name: String) = ctx.getSharedPreferences(name, Context.MODE_PRIVATE)

    @After fun clean() { old("rosters").edit().clear().commit(); old("presets").edit().clear().commit(); old("campaign-rosters").edit().clear().commit() }

    @Test fun presetsSavedByTheOldAppAreRead() {
        // org.json, which wrote them until now, escapes a slash
        old("presets").edit().putString("list", """[{"name":"Sword \/ shield","key":"praetor+shield"},{"name":"Áxe","key":"praetor+axe"}]""").commit()
        assertEquals(listOf(Preset("Sword / shield", "praetor+shield"), Preset("Áxe", "praetor+axe")), PresetStore.all(device))
        PresetStore.save(device, Preset("Renamed", "praetor+axe"))
        assertEquals(listOf("Renamed", "Sword / shield"), PresetStore.all(device).map { it.name })
        PresetStore.delete(device, "praetor+axe")
        assertEquals(1, PresetStore.all(device).size)
        assertEquals("text that cannot be read", emptyList<Preset>(), PresetStore.parse("[{"))
    }

    /** BUILDER-34: the campaign's list and the Builder's do not see each other, and a warband brought over is a copy under a free name. */
    @Test fun theCampaignHasItsOwnWarbands() {
        val r = SAMPLE_WARBANDS.first().copy(name = "Mine")
        RosterStore.save(device, r)
        assertEquals(emptyList<Any>(), CampaignRosters.all(device))
        assertEquals("Mine", CampaignRosters.bring(device, r).name)
        assertEquals("mine 2", CampaignRosters.bring(device, r.copy(name = "mine")).name)
        assertEquals(listOf(r), RosterStore.all(device))
        CampaignRosters.delete(device, "Mine")
        RosterStore.delete(device, "Mine")
        assertEquals(listOf("mine 2"), CampaignRosters.all(device).map { it.name })
        assertEquals(emptyList<Any>(), RosterStore.all(device))
    }

    @Test fun warbandsStayInTheirOldPlace() {
        val r = SAMPLE_WARBANDS.first().copy(name = "Mine")
        RosterStore.save(device, r)
        assertTrue(old("rosters").getString("list", "")!!.contains("\"Mine\""))
        assertEquals(listOf(r), RosterStore.all(device))
        assertEquals(SAMPLE_WARBANDS.size + 1, RosterStore.pool(device).size)
        RosterStore.delete(device, "Mine")
        assertEquals(1, RosterStore.import(device, tc.engine.roster.Rosters.toJson(r)))
        assertEquals(listOf("Mine"), RosterStore.all(device).map { it.name })
    }

    @Test fun aScreenTheDeviceLacksHasNoTile() {
        val shown = MenuModel.of(0, null, setOf("library", "sim", "calc"))
        assertEquals(listOf("saves", "maps", "guide", "options"), shown.more.map { it.screen })
        assertEquals(listOf("play", "quick"), shown.solo.map { it.screen })
        assertEquals(2, shown.main.size)
        assertEquals(5, MenuModel.of(0, null, device.hidden).more.size)
    }

    @Test fun aMatchIsPlayedAsItWasSetUp() {
        val (a, b) = SAMPLE_WARBANDS.take(2)
        val s = NewMatch(a, b, SCENARIOS.first(), 7L, 1, Personality.AGGRESSIVE, manualDeploy = false).session(Holder.data)
        assertEquals(1, s.humanSide)
        assertEquals(Settings.pace, s.pace, 0.0)
        assertFalse(s.paused)
    }
}
