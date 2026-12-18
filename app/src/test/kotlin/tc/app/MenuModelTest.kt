package tc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.roster.Templates

/** APP-111 (docs/plans/2026-12-18-app-110-menus-and-lobby.md): the main menu's tiles, the warband count and the Rematch line. */
class MenuModelTest {
    private val pick = MenuModel.Pick("Scenario I", "700", "My Pilgrims", Templates.PREFIX + "Iron Wall")

    @Test fun tilesComeInOrderQuickMatchFirstAndTheSmallRowLast() = Tr.with(Lang.EN) {
        val m = MenuModel.of(0, null)
        assertEquals(listOf("quick", "play", "builder", "sim", "calc", "guide", "library", "options"), m.tiles.map { it.screen })
        assertEquals(listOf(MenuModel.Kind.PRIMARY), m.tiles.filter { it.kind == MenuModel.Kind.PRIMARY }.map { it.kind })
        assertEquals(MenuModel.Kind.PRIMARY, m.tiles.first().kind)
        assertEquals(listOf("guide", "library", "options"), m.tiles.filter { it.kind == MenuModel.Kind.SMALL }.map { it.screen })
        assertEquals(Tr.t("ui.menu.quick"), m.tile("quick").title)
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
            assertEquals("Scenario I · 700 · My Pilgrims vs Iron Wall", MenuModel.of(2, pick).rematch)
        }
        Tr.with(Lang.ES) { assertEquals(true, MenuModel.of(2, pick).rematch?.contains("My Pilgrims contra Iron Wall")) }
    }
}
