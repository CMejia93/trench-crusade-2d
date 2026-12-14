package tc.engine.play

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * APP-49 (docs/plans/2026-12-13-app-49-roll-strip.md): the roll strip goes where neither the acting models nor the other HUD pieces are:
 * bottom centre, then top centre, bottom left, top right; when nothing is free, the spot with the least overlap.
 */
class HudPlacementTest {
    // an 800 x 360 dp landscape phone: ☰ row and camera bar top left, roster rail on the right, action bar bottom left
    private val w = 800.0; private val h = 360.0
    private val topLeft = ScreenRect(6.0, 6.0, 156.0, 102.0)
    private val rail = ScreenRect(752.0, 46.0, 794.0, 250.0)
    private val actionBar = ScreenRect(6.0, 300.0, 420.0, 354.0)
    private val reserved = listOf(topLeft, rail, actionBar)
    private fun place(focus: ScreenRect?, extra: List<ScreenRect> = emptyList()) =
        HudPlacement.rollAnchor(w, h, 220.0, 90.0, focus, reserved + extra, topY = 110.0, bottomY = 294.0, rightX = 746.0)

    @Test fun nothingToAvoidGoesBottomCentre() {
        val a = place(null)
        assertEquals(RollSpot.BOTTOM_CENTRE, a.spot)
        assertEquals(ScreenRect(290.0, 204.0, 510.0, 294.0), a.rect)
    }

    @Test fun modelsLowOnTheScreenSendItToTheTop() {
        val a = place(ScreenRect(330.0, 220.0, 470.0, 290.0))
        assertEquals(RollSpot.TOP_CENTRE, a.spot)
        assertFalse(a.rect.overlaps(ScreenRect(330.0, 220.0, 470.0, 290.0)))
    }

    @Test fun modelsHighOnTheScreenKeepItAtTheBottom() =
        assertEquals(RollSpot.BOTTOM_CENTRE, place(ScreenRect(300.0, 110.0, 500.0, 180.0)).spot)

    @Test fun modelsFillingTheCentreSendItToACorner() {
        val focus = ScreenRect(250.0, 100.0, 560.0, 300.0)
        val a = place(focus)
        assertEquals(RollSpot.BOTTOM_LEFT, a.spot)
        assertFalse(a.rect.overlaps(focus))
        reserved.forEach { assertFalse(a.rect.overlaps(it), "${a.rect} over $it") }
    }

    @Test fun aTargetCardAndLeftModelsLeaveTheTopRight() {
        // models across the centre and the left, the target card bottom right: only the top right is free
        val focus = ScreenRect(120.0, 100.0, 520.0, 300.0)
        val a = place(focus, extra = listOf(ScreenRect(534.0, 208.0, 794.0, 308.0)))
        assertEquals(RollSpot.TOP_RIGHT, a.spot)
        assertEquals(ScreenRect(526.0, 110.0, 746.0, 200.0), a.rect)
    }

    @Test fun whenNothingIsFreeTheLeastOverlapWins() {
        // the models cover the whole middle band: every spot overlaps; the top centre overlaps them least (they start lower down)
        val focus = ScreenRect(0.0, 150.0, 800.0, 360.0)
        val a = place(focus)
        assertEquals(RollSpot.TOP_CENTRE, a.spot)
    }
}
