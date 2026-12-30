package tc.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.foundation.layout.heightIn
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.play.ScreenRect
import tc.engine.play.ViewState
import tc.engine.sim.DiceStep
import tc.engine.sim.RollEvent
import tc.engine.sim.Tone

/** APP-283, APP-284 (docs/plans/2026-12-30-app-282-284-match-screen.md): the match screen's grid, how much of the table its pieces cover, and that their longest texts fit. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HudGridTest {
    @get:Rule val rule = createComposeRule()

    private val sizes = listOf(360 to 640, 411 to 891, 640 to 360, 800 to 360, 1280 to 800)
    private fun rect(l: Dp, t: Dp, w: Dp, h: Dp) = ScreenRect(l.value.toDouble(), t.value.toDouble(), (l + w).value.toDouble(), (t + h).value.toDouble())
    private fun HudGrid.rows(message: Boolean = false, note: Boolean = false) = listOfNotNull(
        rect(edge, edge, col, topH), rect(rightLeft, edge, col, topH), rect(edge, screenH - edge - bottomH, col, bottomH), rect(rightLeft, screenH - edge - bottomH, col, bottomH),
        if (message) rect(centreLeft, edge, centreW, topH) else null, if (note) rect(centreLeft, screenH - edge - bottomH, centreW, bottomH) else null)
    private fun HudGrid.info(h: Dp) = if (wide) rect(0.dp, panelTop, side, panelH) else rect(edge, panelTop, side, h)
    private fun HudGrid.menu(w: Dp, h: Dp) = if (wide) rect(screenW - w, panelTop, w, panelH) else rect(edge, screenH - panelBottom - h, side, h)

    @Test fun theRowsShareTheirColumns() {
        for ((w, h) in sizes) for (tools in listOf(false, true)) {
            val g = HudGrid.of(w.dp, h.dp, tools = tools)
            assertEquals("$w x $h: the side columns mirror each other", g.edge.value, w - g.rightLeft.value - g.col.value, 0.01f)
            assertEquals("the centre is centred", w / 2f, g.centreLeft.value + g.centreW.value / 2, 0.01f)
            assertTrue("$w x $h: gaps between them", g.centreLeft >= g.edge + g.col + 4.dp && g.centreLeft + g.centreW + 4.dp <= g.rightLeft + 0.01.dp)
            assertTrue("$w x $h: room for a message: ${g.centreW}", g.centreW >= 100.dp)
            val all = g.rows(true, true) + g.info(60.dp) + g.menu(g.side, 60.dp)
            for (i in all.indices) for (j in i + 1 until all.size) assertFalse("$w x $h: ${all[i]} meets ${all[j]}", all[i].overlaps(all[j]))
        }
        assertTrue("the table between two side panels", HudGrid.of(640.dp, 360.dp).let { it.screenW - it.side * 2 } >= 352.dp)
    }

    /** The plan's limits, as shares of the screen. */
    @Test fun theyLeaveTheTableFree() {
        fun HudGrid.share(vararg more: ScreenRect) = HudLayout.coverage(rows() + more, screenW, screenH)
        fun limit(what: String, most: Double, share: Double) = assertTrue("$what: $share of $most", share <= most + 1e-6)
        val p = HudGrid.of(360.dp, 640.dp)
        limit("portrait, the bar", 0.15, p.share(p.menu(p.side, p.bar(8).height)))
        limit("portrait, a bar of 11", 0.21, p.share(p.menu(p.side, p.bar(11).height)))
        limit("portrait, the units and a summary", 0.30, p.share(p.menu(p.side, HudGrid.CARDS_H), p.info(HudGrid.SUMMARY_H)))
        // APP-294: the dice (or the summary) at the top, the question at the bottom
        for (top in listOf(HudLayout.STRIP_GUESS, HudGrid.SUMMARY_H))
            limit("portrait, a question and $top at the top", 0.45, p.share(p.info(top), p.menu(p.side, p.questionMax(top + HudGrid.GAP))))
        limit("portrait, a note over the bottom row", 0.15, p.share(p.menu(p.side, HudGrid.BAR_ROW)))
        limit("portrait, a target and its odds", 0.40, p.share(p.menu(p.side, HudGrid.CARDS_H), p.info(60.dp)))
        val l = HudGrid.of(640.dp, 360.dp)
        limit("landscape, the bar", 0.19, l.share(l.menu(l.bar(6).width, 0.dp)))
        limit("landscape, a bar of 7", 0.28, l.share(l.menu(l.bar(7).width, 0.dp)))
        limit("landscape, the bar and a summary", 0.37, l.share(l.info(0.dp), l.menu(l.bar(6).width, 0.dp)))
        limit("landscape, the units and a summary", 0.46, l.share(l.info(0.dp), l.menu(l.side, 0.dp)))
        limit("landscape, a question and its dice", 0.46, l.share(l.info(0.dp), l.menu(l.side, 0.dp)))
        assertEquals("what lies twice over the table counts once", 0.25, HudLayout.coverage(listOf(rect(0.dp, 0.dp, 50.dp, 50.dp), rect(10.dp, 10.dp, 40.dp, 40.dp)), 100.dp, 100.dp), 1e-9)
    }

    @Test fun informationAndMenusEachHaveTheirSide() {
        val menus = setOf(HudPanel.PROMPT, HudPanel.BAR, HudPanel.TARGETS, HudPanel.DEPLOY, HudPanel.MOVE, HudPanel.PLACE)
        for (p in HudPanel.values()) {
            assertEquals("$p in portrait", if (p in menus || p == HudPanel.NOTE) SlideEdge.BOTTOM else SlideEdge.TOP, HudLayout.edgeOf(p, false))
            assertEquals("$p in landscape", if (p in menus) SlideEdge.RIGHT else if (p == HudPanel.NOTE) SlideEdge.BOTTOM else SlideEdge.LEFT, HudLayout.edgeOf(p, true))
        }
    }

    @Test fun everyButtonOfTheBarHasAPlace() {
        for ((w, h) in sizes) for (n in 1..11) {
            val g = HudGrid.of(w.dp, h.dp); val b = g.bar(n)
            assertTrue("$w x $h, $n: $b", b.rows * b.perRow >= n && b.width <= g.side + 0.01.dp && b.buttonW >= 40.dp)
            if (g.wide) assertTrue("$w x $h, $n: $b in ${g.panelH}", b.height <= g.panelH + 0.01.dp && b.buttonH >= 40.dp) else assertTrue("$n: $b", b.buttonH >= 40.dp)
        }
    }

    private fun SemanticsNode.cut(): Boolean {
        val out = ArrayList<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action!!(out)
        return out.single().let { it.multiParagraph.didExceedMaxLines || (0 until it.lineCount).any { l -> it.isLineEllipsized(l) || it.getLineRight(l) - it.getLineLeft(l) > size.width + 1.5f } }
    }
    private fun texts(t: String) = rule.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes()

    /** The narrowest buttons that show a label, in both orientations; the inches of a halved Movement (SIM-58) too. */
    private fun checkLabels(lang: Lang) = Tr.with(lang) {
        val labels = listOf(ActCat.Charge.title) + listOf("ui.hud.retreat", "ui.hud.act", "ui.hud.attacks", "ui.hud.heart", "ui.hud.switch", "ui.hud.end").map { iconAndLabel(Tr.t(it)).second }
        val inches = "🎲 ${budgetInches(250)}\""
        val buttons = (labels + inches).map { BarButton(it, "⚔", it) }
        val shapes = listOf(HudGrid.of(360.dp, 640.dp).bar(11), HudGrid.of(640.dp, 360.dp).bar(11))
        rule.setContent { TcTheme { Column { for (s in shapes) HudBar(buttons, s) {} } } }
        rule.waitForIdle()
        for (l in labels + inches) texts(l).let { n -> assertEquals(l, 2, n.size); assertEquals("\"$l\" is cut on $shapes", listOf(false, false), n.map { it.cut() }) }
    }
    @Test @Config(qualifiers = "w800dp-h900dp") fun theBarsLabelsFitInEnglish() = checkLabels(Lang.EN)
    @Test @Config(qualifiers = "w800dp-h900dp") fun theBarsLabelsFitInSpanish() = checkLabels(Lang.ES)

    @Test fun inchesKeepTheirHalf() {
        assertEquals("2,5", Tr.with(Lang.ES) { budgetInches(250) })
        assertEquals(listOf("6", "2.5", "0", "1.6"), Tr.with(Lang.EN) { listOf(600, 250, 0, 159).map { budgetInches(it) } })
    }

    /** APP-184: without room for labels the bar keeps the count and what is a button's state, and TalkBack still reads the name. */
    @Test fun aBarWithNoRoomForLabelsStillSaysWhatEachButtonIs() {
        val pressed = mutableListOf<String>()
        val list = listOf(BarButton("attacks", "⚔", "Attacks", 3), BarButton("move", "⚡", "🎲 6\""), BarButton("bless", "✦", "+1", desc = "Blessing"), BarButton("end", "✔", "End"))
        val shape = HudGrid.of(360.dp, 640.dp).bar(8)
        assertFalse(shape.labels)
        rule.setContent { TcTheme { HudBar(list, shape) { pressed += it.id } } }
        rule.waitForIdle()
        assertEquals(listOf(0, 1, 1, 1), listOf("Attacks", "3", "+1", "🎲6\"").map { texts(it).size })
        assertEquals(1, rule.onAllNodes(hasContentDescription("Attacks")).fetchSemanticsNodes().size)
        rule.onAllNodesWithTag("hud-barbtn", useUnmergedTree = true)[0].performClick()
        assertEquals(listOf("attacks"), pressed)
    }

    /** The score with 2-digit VP and a message as long as any, in the narrowest columns, in both orientations. */
    @Test @Config(qualifiers = "w800dp-h900dp") fun theTopRowHoldsItsLongestTexts() {
        val rows = listOf(ScoreRow(true, "Court", 12, 24, true), ScoreRow(false, "Sultanate", 11, 18, false))
        val say = "Slavemaster: Heretic Priest Ezequiel fights with his Great Hammer"
        val grids = listOf(HudGrid.of(360.dp, 640.dp), HudGrid.of(640.dp, 360.dp))
        rule.setContent { TcTheme { Column { for ((i, g) in grids.withIndex()) {
            HudScore("From Below: the longest name of a scenario", rows, false, Modifier.size(g.col, g.topH).testTag("score$i")) {}
            HudInfoLine(say, if (g.wide) 2 else 3, "say$i", P.bone, Modifier.size(g.centreW, g.topH))
        } } } }
        rule.waitForIdle()
        for (i in grids.indices) {
            val at = rule.onNodeWithTag("score$i", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            for (vp in listOf("24", "18")) assertFalse("$vp is whole", texts(vp)[i].cut())
            for (t in listOf("avatar.mine", "avatar.theirs")) rule.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().getOrNull(i)
                ?.let { assertTrue("$t ${it.boundsInRoot} in $at", it.boundsInRoot.left >= at.left && it.boundsInRoot.right <= at.right && it.size.width <= it.boundsInRoot.width + 1) }
            assertFalse("the message is whole", rule.onNodeWithTag("say$i", useUnmergedTree = true).fetchSemanticsNode().cut())
        }
    }

    /** The information's side at its narrowest (144 dp): six dice, a long weapon name and a long title, whole. */
    private fun checkNarrow(lang: Lang) = Tr.with(lang) {
        val weapon = "Bow of Lethe (Fell Arrows: +2 INJURY DICE)"
        val o = tc.engine.play.Option(tc.engine.sim.Action.End, "Bow", null, null, weapon, 16, stats = tc.engine.play.OddsView(0.81, 0.79, 0.43, 0.17))
        val title = "Heretic Naval Raider shoots the Sultanate Janissary"
        fun step(l: String) = DiceStep(l, listOf(3, 5, 2, 6, 1, 4), listOf(true, true, false, false, false, false), 1, 0, 8, "HIT", Tone.GOOD)
        val e = RollEvent(1, 1, title, null, null, listOf(step("HIT"), step("INJURY")), "DOWN", Tone.BAD)
        rule.setContent { TcTheme { CompositionLocalProvider(LocalNarrow provides true) { Column(Modifier.width(138.dp)) {
            Box(Modifier.testTag("strip")) { RollStrip(e, ViewState.EMPTY) }
            Box(Modifier.testTag("card")) { RollCard(e, ViewState.EMPTY) }
            Box(Modifier.testTag("odds")) { OddsBar(o, ViewState.EMPTY) }
        } } } }
        rule.waitForIdle()
        val right = 138 * rule.density.density + 1
        for (t in listOf("strip", "card", "odds")) {
            fun walk(n: SemanticsNode) {
                assertTrue("$t: ${n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }} at ${n.positionInRoot} ${n.size}", n.positionInRoot.x + n.size.width <= right)
                if (SemanticsActions.GetTextLayoutResult in n.config) assertFalse("$t: ${n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }} is cut", n.cut())
                n.children.forEach { walk(it) }
            }
            walk(rule.onNodeWithTag(t, useUnmergedTree = true).fetchSemanticsNode())
        }
    }
    @Test @Config(qualifiers = "w400dp-h1200dp") fun theNarrowSideHoldsDiceAndOddsInEnglish() = checkNarrow(Lang.EN)
    @Test @Config(qualifiers = "w400dp-h1200dp") fun theNarrowSideHoldsDiceAndOddsInSpanish() = checkNarrow(Lang.ES)

    /** APP-294: a new question takes no touch for [GUARD_MS]; then it does; the next one, though it reads the same, is guarded again. */
    @Test fun aNewQuestionTakesNoTouchAtOnce() {
        var taps = 0; var folds = 0
        val asked = androidx.compose.runtime.mutableStateOf(listOf(1), androidx.compose.runtime.referentialEqualityPolicy())
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { HudPromptSheet({ folds++ }, asked.value, Modifier.size(200.dp, 300.dp), false, "Question" to P.ash,
            body = { TacticalButton("Answer", { taps++ }) }, footer = { TacticalButton("Roll", { taps += 10 }) }) } }
        fun press() { for (t in listOf("Answer", "Roll")) rule.onNodeWithText(t, ignoreCase = true).performClick(); rule.onNodeWithTag("prompt.fold").performClick(); rule.mainClock.advanceTimeByFrame() }
        rule.mainClock.advanceTimeBy(100); press()
        assertEquals("too soon", 0 to 0, taps to folds)
        rule.mainClock.advanceTimeBy(GUARD_MS); press()
        assertEquals("answered", 11 to 1, taps to folds)
        rule.runOnUiThread { asked.value = listOf(1) }
        rule.mainClock.advanceTimeBy(50); press()
        assertEquals("a new question is guarded", 11 to 1, taps to folds)
        rule.mainClock.advanceTimeBy(GUARD_MS); press()
        assertEquals(22 to 2, taps to folds)
    }

    /** APP-293: the longest note (an end of an Activation, a long name) is whole over the bottom row of the narrowest phone. */
    private fun checkNote(lang: Lang) = Tr.with(lang) {
        val name = "Heretic Priest Ezequiel of the Sultanate"
        val end = tc.engine.sim.ActivationEnd(1, 12, 1, tc.engine.sim.EndReason.RISKY_FAILED)
        val note = Notes.of(tc.engine.play.EndNote(1, end, name, false, end.message(name, false), 0))
        val g = HudGrid.of(360.dp, 640.dp)
        rule.setContent { TcTheme { HudNote(note, true, {}, Modifier.width(g.side).heightIn(min = HudGrid.BAR_ROW)) } }
        rule.waitForIdle()
        assertFalse(note.message, rule.onNodeWithTag("note.text", useUnmergedTree = true).fetchSemanticsNode().cut())
    }
    @Test fun theLongestNoteFitsInEnglish() = checkNote(Lang.EN)
    @Test fun theLongestNoteFitsInSpanish() = checkNote(Lang.ES)

    /** In portrait the dice and one more; in landscape every section, in order. */
    @Test fun whatTheInformationSideShows() {
        fun parts(dice: Boolean) = listOf(HudPanel.ROLLS, HudPanel.ODDS, HudPanel.STATS).map { p -> InfoPart(p, p.name, dice || p != HudPanel.ROLLS) {} }
        assertEquals(listOf(HudPanel.ROLLS, HudPanel.ODDS), infoShown(parts(true), false).map { it.panel })
        assertEquals(listOf(HudPanel.ROLLS, HudPanel.ODDS, HudPanel.STATS), infoShown(parts(true), true, question = true).map { it.panel })
        // APP-294: with a question at the bottom the top holds one thing
        assertEquals(listOf(HudPanel.ROLLS), infoShown(parts(true), false, question = true).map { it.panel })
        assertEquals(listOf(HudPanel.ODDS), infoShown(parts(false), false, question = true).map { it.panel })
    }

    /** In landscape a high section leaves 80 dp to each one under it; the last takes the rest. */
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun sectionsShareTheHeight() {
        val g = HudGrid.of(640.dp, 360.dp)
        fun part(p: HudPanel, h: Dp) = InfoPart(p, p.name, true) { at -> Box(at.size(100.dp, h)) }
        rule.setContent { TcTheme { Box(Modifier.size(640.dp, 360.dp)) { HudInfo(g, listOf(part(HudPanel.ROLLS, 60.dp), part(HudPanel.ODDS, 400.dp), part(HudPanel.STATS, 20.dp))) { Modifier.testTag(it) } } } }
        rule.waitForIdle()
        val dp = rule.density.density
        fun box(t: String) = rule.onNodeWithTag(t, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val all = box("hud-info")
        assertEquals("against the edge", 0f, all.left, 0.5f); assertEquals(g.side.value * dp, all.width, 1f); assertEquals(g.panelH.value * dp, all.height, 1f)
        assertEquals("the dice as high as they are", 60 * dp, box("ROLLS").height, 1f)
        assertEquals("the last keeps its 80 dp", 80 * dp, box("STATS").height, 1f)
        assertTrue("one under the other", box("ROLLS").bottom < box("ODDS").top && box("ODDS").bottom < box("STATS").top)
    }
}
