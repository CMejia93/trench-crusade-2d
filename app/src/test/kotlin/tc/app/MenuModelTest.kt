package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.net.MatchTitle
import tc.engine.play.net.SavedMatch

/** APP-111 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the main menu's buttons, the warband count and the rows of the newest saved match (APP-211). */
class MenuModelTest {
    private fun saved(title: MatchTitle, turn: Int = 2) = SavedMatch("a", "1", 1L, title, turn, 5, listOf(0, 0))
    private val newest = saved(MatchTitle("700", "Scenario I", "My Pilgrims", "Iron Wall"))

    /** APP-265: the large buttons, the small ones and the Single player screen's, in Christian's order. */
    @Test fun theThreeListsInOrder() = Tr.with(Lang.EN) {
        val m = MenuModel.of(0, null)
        assertEquals(listOf("solo", "builder"), m.main.map { it.screen })
        assertEquals(listOf("saves", "maps", "library", "guide", "options"), m.more.map { it.screen })
        assertEquals(listOf("play", "quick", "sim", "calc"), m.solo.map { it.screen })
        assertEquals(listOf("campaign", "solo", "online", "builder"), MenuModel.of(0, null, online = true, campaign = true).main.map { it.screen })
        assertEquals("Single player", m.tile("solo").title)
        assertEquals("Skirmish", m.tile("play").title)
        assertEquals("Map builder", m.tile("maps").title)
        assertEquals("Load match", m.tile("saves").title)
        assertEquals("No saved matches", m.tile("saves").note)
        assertEquals(Tr.t("ui.menu.quick"), m.tile("quick").title)
    }

    /** APP-108: Play online is there only where the app has a relay, and names the opponent of a match to resume. */
    @Test fun playOnlineOnlyWithARelay() = Tr.with(Lang.EN) {
        assertTrue(MenuModel.of(0, null).main.none { it.screen == "online" })
        assertEquals(listOf("solo", "online", "builder"), MenuModel.of(0, null, online = true).main.map { it.screen })
        assertEquals("Play online", MenuModel.of(0, null, online = true).tile("online").title)
        assertEquals("Resume against Ana", MenuModel.of(0, null, online = true, waiting = "Ana").tile("online").note)
    }

    /** APP-122 decision 4: a tile's title and note fit two lines of the narrowest tile, so nothing is cut off; APP-211: the Load match rows with a 20-character name too. */
    @Test fun tileTextsStayWithinTheBudgetInBothLanguages() {
        for (lang in listOf(Lang.EN, Lang.ES)) Tr.with(lang) {
            for (saved in listOf(0, 1, 12)) MenuModel.of(saved, null, online = true, campaign = true, waiting = if (saved == 1) "N".repeat(24) else null).let { m ->
                for (t in m.main + m.more + m.solo) {
                    assertTrue("$lang title '${t.title}'", t.title.length <= 22)
                    assertTrue("$lang note '${t.note}'", t.note.length <= 44)
                }
            }
            val r = MenuModel.of(0, saved(MatchTitle("700", "S".repeat(20), "M".repeat(20), "T".repeat(20)), 0)).load!!
            for (row in listOf(r.match, r.mine, r.theirs)) assertTrue("$lang row '$row'", row.length <= 44)
        }
    }

    @Test fun theBuilderTileCountsTheSavedWarbands() {
        Tr.with(Lang.EN) {
            assertEquals("0 saved warbands", MenuModel.of(0, null).tile("builder").note)
            assertEquals("1 saved warband", MenuModel.of(1, null).tile("builder").note)
            assertEquals("3 saved warbands", MenuModel.of(3, newest).tile("builder").note)
            assertEquals(3, MenuModel.of(3, newest).saved)
        }
        Tr.with(Lang.ES) { assertEquals("2 Warbands guardadas", MenuModel.of(2, null).tile("builder").note) }
    }

    @Test fun theLoadTileShowsTheNewestSavedMatch() {
        Tr.with(Lang.EN) {
            assertNull(MenuModel.of(2, null).load)
            assertEquals(MenuModel.Load("700 · Scenario I · Turn 2", "You: My Pilgrims", "AI: Iron Wall"), MenuModel.of(2, newest).load)
            assertEquals("Player 2: Iron Wall", MenuModel.of(2, saved(newest.title.copy(two = true))).load!!.theirs)
            assertEquals("700 · Scenario I · Deployment", MenuModel.of(2, saved(newest.title, 0)).load!!.match)
        }
        Tr.with(Lang.ES) { assertEquals(listOf("Tú: My Pilgrims", "IA: Iron Wall"), MenuModel.of(2, newest).load!!.let { listOf(it.mine, it.theirs) }) }
    }
}
