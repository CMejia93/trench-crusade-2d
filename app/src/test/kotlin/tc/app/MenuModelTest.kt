package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Templates

/** APP-111 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the main menu's buttons, the warband count and the Rematch rows. */
class MenuModelTest {
    private val pick = MenuModel.Pick("Scenario I", "700", "My Pilgrims", Templates.PREFIX + "Iron Wall")

    /** APP-148: the three large play buttons, then the six small ones, in Christian's order. */
    @Test fun threeMainButtonsThenSixInOrder() = Tr.with(Lang.EN) {
        val m = MenuModel.of(0, null)
        assertEquals(listOf("play", "rematch", "quick"), m.main.map { it.screen })
        assertEquals(listOf("builder", "sim", "library", "guide", "calc", "options"), m.more.map { it.screen })
        assertEquals("Skirmish", m.tile("play").title)
        assertEquals("Rematch", m.tile("rematch").title)
        assertEquals("Play a match from Skirmish first", m.tile("rematch").note)
        assertEquals(Tr.t("ui.menu.quick"), m.tile("quick").title)
    }

    /** APP-108: Play online is there only where the app has a relay, and names the opponent of a match to resume. */
    @Test fun playOnlineOnlyWithARelay() = Tr.with(Lang.EN) {
        assertNull(MenuModel.of(0, null).online)
        assertEquals("Play online", MenuModel.of(0, null, online = true).tile("online").title)
        assertEquals("Resume against Ana", MenuModel.of(0, null, online = true, waiting = "Ana").tile("online").note)
    }

    /** APP-122 decision 4: a tile's title and note fit two lines of the narrowest tile, so nothing is cut off; APP-148: the Rematch rows with a 20-character name too. */
    @Test fun tileTextsStayWithinTheBudgetInBothLanguages() {
        for (lang in listOf(Lang.EN, Lang.ES)) Tr.with(lang) {
            for (saved in listOf(0, 1, 12)) MenuModel.of(saved, null, online = true, waiting = if (saved == 1) "N".repeat(24) else null).let { m ->
                for (t in m.main + m.online!! + m.more) {
                    assertTrue("$lang title '${t.title}'", t.title.length <= 22)
                    assertTrue("$lang note '${t.note}'", t.note.length <= 44)
                }
            }
            val r = MenuModel.of(0, MenuModel.Pick("S".repeat(20), "700", "M".repeat(20), "T".repeat(20))).rematch!!
            for (row in listOf(r.match, r.mine, r.theirs)) assertTrue("$lang row '$row'", row.length <= 44)
        }
    }

    @Test fun theBuilderTileCountsTheSavedWarbands() {
        Tr.with(Lang.EN) {
            assertEquals("0 saved warbands", MenuModel.of(0, null).tile("builder").note)
            assertEquals("1 saved warband", MenuModel.of(1, null).tile("builder").note)
            assertEquals("3 saved warbands", MenuModel.of(3, pick).tile("builder").note)
            assertEquals(3, MenuModel.of(3, pick).saved)
        }
        Tr.with(Lang.ES) { assertEquals("2 Warbands guardadas", MenuModel.of(2, null).tile("builder").note) }
    }

    @Test fun rematchShowsOnlyWhenBothWarbandsArePicked() {
        Tr.with(Lang.EN) {
            assertNull(MenuModel.of(2, null).rematch)
            assertNull(MenuModel.of(2, pick.copy(mine = null)).rematch)
            assertNull(MenuModel.of(2, pick.copy(theirs = null)).rematch)
            // a template's prefix is left out, as in the match setup's ready bar
            assertEquals(MenuModel.Rematch("700 · Scenario I", "You: My Pilgrims", "AI: Iron Wall"), MenuModel.of(2, pick).rematch)
        }
        Tr.with(Lang.ES) { assertEquals(MenuModel.Rematch("700 · Scenario I", "Tú: My Pilgrims", "IA: Iron Wall"), MenuModel.of(2, pick).rematch) }
    }
}
