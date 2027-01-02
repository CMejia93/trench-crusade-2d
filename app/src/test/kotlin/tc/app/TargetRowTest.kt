package tc.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tc.engine.i18n.Tr
import tc.engine.play.CastView
import tc.engine.play.CoverMark
import tc.engine.play.GameDriver
import tc.engine.play.InteractiveSession
import tc.engine.play.OddsView
import tc.engine.play.Option
import tc.engine.play.Prompt
import tc.engine.play.TargetEntry
import tc.engine.play.TargetKind
import tc.engine.play.TargetWay
import tc.engine.play.Targeting
import tc.engine.sim.Action
import tc.engine.sim.ModelState
import tc.engine.sim.Scenario
import tc.engine.sim.Warband

/**
 * APP-182 (docs/plans/2026-12-22-app-182-targeting-flow.md): the tactical HUD's target row. Attack, Charge and Act open it in the action bar's place:
 * a target, then what to do to it, then ✔; every step can be taken back, and nothing is sent to the game before ✔.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TargetRowTest {
    @get:Rule val rule = createComposeRule()
    private var session: InteractiveSession? = null

    @Before fun settings() { Settings.load(ApplicationProvider.getApplicationContext()) }
    @After fun stop() { session?.stop() }

    /** The session with [prompt] in place of its own, keeping what the screen sends instead of playing it. */
    private class Asking(private val s: InteractiveSession, override val prompt: Prompt) : GameDriver by s {
        val sent = java.util.Collections.synchronizedList(ArrayList<Any>())
        override fun answer(a: Any, seat: Int) { sent += a }
        override fun act(a: Action, seat: Int) { sent += a }
        override fun endActivation(seat: Int) { sent += Action.End }
        override fun strayShot(m: ModelState, seat: Int) { sent += m }
        override fun automaticTarget(m: ModelState, seat: Int) { sent += m }
    }

    private lateinit var foes: List<ModelState>
    private lateinit var rifle: Option
    private lateinit var pistol: Option
    private lateinit var knife: Option
    private lateinit var charge: Option

    /** Your first Activation, in a match against two enemies. */
    private fun activation(): Pair<InteractiveSession, Prompt.PickAction> {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("trench-cleric", "yeoman")), Warband("AI", listOf("yuzbasi", "janissary")), Scenario.I, 2L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0
        session = s
        s.start()
        val end = System.currentTimeMillis() + 20_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        s.chooseModel((s.prompt as Prompt.PickModel).candidates.first())
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        return s to s.prompt as Prompt.PickAction
    }

    /** The screen at an Activation with two shots and a blow at the first enemy, a charge at the second, and a spell and an ability that is not simulated of its own. */
    private fun show(keep: ScreenKeep = ScreenKeep(), change: (Prompt.PickAction) -> Prompt.PickAction = { it }): Asking {
        val (s, pa) = activation()
        foes = s.state.models.filter { it.side == 1 && it.alive }
        val st = OddsView(0.81, 0.79, 0.43, 0.17)
        val a = foes[0].id
        rifle = Option(Action.Shoot(a, "rifle"), "Rifle", null, a, "Rifle", 24, stats = st)
        pistol = Option(Action.Shoot(a, "pistol"), "Pistol", null, a, "Pistol", 12, stats = st)
        knife = Option(Action.Fight(a, "knife"), "Trench Knife", null, a, "Trench Knife", stats = st)
        charge = Option(Action.Charge(foes[1].id), "Charge", null, foes[1].id, "Trench Knife", stats = st, chance = 0.5)
        val spell = CastView(Action.Cast("god-is-with-us", -1, 0), "God is With Us", 0)
        val never = CastView(Action.Cast("undo-creation", -1, 0), "Something else", 0, notSimulated = "no")
        val d = Asking(s, change(pa.copy(shoots = listOf(rifle, pistol), fights = listOf(knife), charges = listOf(charge), casts = listOf(spell, never))))
        rule.mainClock.autoAdvance = keep.hd   // the 2D map's ring round the active model pulses without end: its clock is moved by hand
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        if (keep.hd) rule.waitUntil(30_000) { shown("hud-actionbar") || shown("hud-targets") }
        else { val end = System.currentTimeMillis() + 30_000; while (!shown("hud-actionbar") && !shown("hud-targets") && System.currentTimeMillis() < end) settle() }
        settle()
        return d
    }

    /** Idle first: under Robolectric what a tap changed reaches the composition only then, and with nothing else moving the time would pass before it. */
    private fun settle() { rule.waitForIdle(); if (!rule.mainClock.autoAdvance) rule.mainClock.advanceTimeBy(600); rule.waitForIdle() }
    private fun nodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
    private fun count(tag: String) = nodes(tag).fetchSemanticsNodes().size
    private fun shown(tag: String) = count(tag) > 0
    private fun tap(tag: String, i: Int = 0) { nodes(tag)[i].let { n -> runCatching { n.performScrollTo() }; n.performClick() }; settle() }
    /** Presses the action bar's button [id] (by its place: a narrow landscape bar drops labels). */
    private fun GameDriver.bar(id: String) {
        val p = prompt as Prompt.PickAction
        tap("hud-barbtn", barButtonsFor(p, view, MoveCtl.OFF, eye = true, switch = true, boosts = rollBoosts(p, view, blackHeartNext, blessNext)).indexOfFirst { it.id == id })
    }

    private val pieces = listOf("hud-menu", "hud-camera", "hud-line", "hud-calc", "hud-score", "hud-turn", "hud-actionbar", "hud-prompt", "hud-sheet", "hud-note", "hud-stats", "hud-targets")
    private fun boxes(): Map<String, Rect> = pieces.mapNotNull { t -> nodes(t).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.takeIf { it.width > 0f && it.height > 0f }?.let { t to it } }.toMap()

    private fun clear(step: String) {
        val b = boxes()
        assertTrue("$step: the row shows: $b", "hud-targets" in b)
        assertTrue("$step: in the bar's place, with no stat panel: $b", "hud-actionbar" !in b && "hud-stats" !in b)
        val keys = b.keys.toList()
        for (i in keys.indices) for (j in i + 1 until keys.size) assertFalse("$step: ${keys[i]} meets ${keys[j]}: $b", b.getValue(keys[i]).overlaps(b.getValue(keys[j])))
        val root = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot
        for (t in listOf("target.back", "target.eye", "target.cancel", "target.ok")) nodes(t).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?.let { assertTrue("$step: $t is on screen: $it", it.left >= root.left && it.right <= root.right && it.bottom <= root.bottom && it.width > 0f) }
    }

    /** The prompt of an ACTION carried out on an order: nothing but that ACTION. */
    private fun Prompt.PickAction.ordered(c: tc.engine.sim.Command) = copy(command = c, commandRule = "Slavemaster", charges = if (c == tc.engine.sim.Command.CHARGE) charges else emptyList(), casts = emptyList(), dashCells = emptySet(), retreatCells = emptySet(), blockedCasts = emptyList(), blackHeartSin = 0,
        shoots = if (c == tc.engine.sim.Command.SHOOT) shoots else emptyList(), fights = if (c == tc.engine.sim.Command.FIGHT) fights else emptyList(), moveCells = if (c == tc.engine.sim.Command.MOVE) moveCells else emptySet(),
        ranges = if (c == tc.engine.sim.Command.SHOOT) ranges else emptyList())

    @Test fun `APP-269 an ordered Fight opens the row with its targets, and out of it Done closes the order`() {
        val d = show { it.ordered(tc.engine.sim.Command.FIGHT) }
        assertTrue("the row is open without a tap", shown("hud-targets")); assertEquals(1, count("target.entry"))
        tap("target.cancel")
        assertTrue(shown("hud-actionbar")); assertFalse("closed by the player, it stays closed", shown("hud-targets")); assertTrue(shown("hud-command"))
        d.bar("end"); assertEquals(listOf<Any>(Action.End), d.sent)
    }

    @Test fun `APP-270 an ordered Charge opens the row with its targets, and its bar has only Charge and Done`() {
        val d = show { it.ordered(tc.engine.sim.Command.CHARGE).copy(commandRule = "Hegemon's Will") }
        val p = d.prompt as Prompt.PickAction
        assertTrue("the row is open without a tap", shown("hud-targets")); assertEquals(1, count("target.entry"))
        tap("target.cancel")
        assertFalse("closed by the player, it stays closed", shown("hud-targets")); assertTrue(shown("hud-command"))
        assertEquals(listOf("eye", "charge", "end"), barButtonsFor(p, d.view, startCtl(p, null), eye = true, switch = true).map { it.id })
        assertEquals("Hegemon's Will: ${d.view.model(p.active.id)!!.name} charges", commandText(p, d.view))
        d.bar("end"); assertEquals(listOf<Any>(Action.End), d.sent)
    }

    @Test fun `APP-270 an order that is the only way still says what is ordered`() {
        fun one(spell: String, cmd: String, label: String) = wayLabels(listOf(tc.engine.play.TargetWay(cast = tc.engine.play.CastView(Action.Cast(spell, 1, 0, cmd), label, 0)))).single()
        assertEquals("${ActCat.Cast.icon} Hegemon's Will: move", one("hegemons-will", "move", "Hegemon's Will: move"))
        assertEquals("${ActCat.Cast.icon} Slavemaster: sacrifice", one("slavemaster", "sacrifice", "Slavemaster: sacrifice"))
    }

    @Test fun `APP-269 an ordered Move has the movement button on and says who moves`() {
        val d = show { it.ordered(tc.engine.sim.Command.MOVE) }
        val p = d.prompt as Prompt.PickAction
        assertEquals(MoveCtl.MOVE, startCtl(p, null)); assertEquals(MoveCtl.OFF, startCtl(p.copy(command = null), null))
        val bar = barButtonsFor(p, d.view, startCtl(p, null), eye = true, switch = true)
        assertEquals(listOf("eye", "move", "end"), bar.map { it.id }); assertTrue(bar[1].selected); assertEquals("Done", bar[2].label)
        assertFalse(shown("hud-targets")); assertTrue(shown("hud-command"))
        assertEquals("Slavemaster: ${d.view.model(p.active.id)!!.name} moves", commandText(p, d.view))
    }

    /** The row meets no other piece at any step, at the four phone sizes, and ✔ sends what was chosen. */
    private fun checkSteps() {
        val d = show()
        d.bar("attacks")
        clear("the targets")
        assertEquals("one enemy to attack", 1, count("target.entry"))
        tap("target.entry")
        clear("the ways")
        assertEquals("two guns and the knife", 3, count("target.way"))
        assertFalse("nothing to confirm yet", shown("target.ok"))
        tap("target.way", 1)
        clear("the confirmation")
        assertTrue("its chances", shown("target.odds"))
        assertEquals("nothing is sent before ✔", emptyList<Any>(), d.sent)
        tap("target.ok")
        assertEquals(listOf<Any>(pistol.action), d.sent)
        assertFalse(shown("hud-targets"))
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port") fun stepsAt360x640() = checkSteps()
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun stepsAt411x891() = checkSteps()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun stepsAt640x360() = checkSteps()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun stepsAt800x360() = checkSteps()

    @Test fun everyStepCanBeCancelledAndTheGameHearsNothing() {
        val d = show()
        fun closed(what: String) { assertTrue("$what: the bar is back", shown("hud-actionbar")); assertFalse("$what: the row is gone", shown("hud-targets")) }
        // the targets: ‹ and ✕
        d.bar("attacks"); tap("target.back"); closed("‹ at the targets")
        d.bar("attacks"); tap("target.cancel"); closed("✕ at the targets")
        // the ways: ✕, and ‹ back to the targets
        d.bar("attacks"); tap("target.entry"); tap("target.cancel"); closed("✕ at the ways")
        d.bar("attacks"); tap("target.entry"); tap("target.back")
        assertTrue("‹ goes back to the targets", shown("target.entry") && !shown("target.way"))
        // the confirmation: ‹ to the ways, ‹ to the targets, ‹ out; and ✕
        tap("target.entry"); tap("target.way"); assertTrue(shown("target.ok"))
        tap("target.back"); assertTrue("the ways again", count("target.way") == 3 && !shown("target.ok"))
        tap("target.back"); assertTrue("the targets again", shown("target.entry"))
        tap("target.back"); closed("‹ three times")
        d.bar("attacks"); tap("target.entry"); tap("target.way", 2); tap("target.cancel"); closed("✕ at the confirmation")
        // a charge has one way, so it is at ✔ at once, and ‹ goes back to the targets
        d.bar("charge"); tap("target.entry"); assertTrue("straight to ✔", shown("target.ok") && !shown("target.way"))
        assertFalse("no Eye view for a charge", shown("target.eye"))
        tap("target.back"); assertTrue(shown("target.entry")); tap("target.cancel"); closed("✕ after a charge")
        // your own ACTIONs: the one that is not simulated says so and is not taken
        d.bar("cast"); tap("target.entry"); assertEquals(2, count("target.way"))
        tap("target.way", 1)
        assertTrue("it says why", rule.onAllNodesWithText(Tr.t("ui.game.cast.notSim"), useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
        assertFalse(shown("target.ok"))
        tap("target.cancel"); closed("✕ at an ACTION")
        assertEquals("nothing was sent", emptyList<Any>(), d.sent)
    }

    /** APP-215: a spell that cannot be cast is greyed after the castable ones; a tap says why and there is no ✔. */
    @Test fun aBlockedSpellIsGreyedAndSaysWhy() {
        val (s, pa) = activation()
        val why = "Needs 2 Sin Markers, 0 can pay."
        val blocked = CastView(Action.Cast("left-hand-path", -1, 2), "Left-Hand Path", 2, blocked = why)
        val d = Asking(s, pa.copy(casts = emptyList(), blockedCasts = listOf(blocked)))
        rule.setContent { TcTheme { GameScreen(d, onExit = {}) } }
        rule.waitUntil(30_000) { shown("hud-actionbar") }
        rule.waitForIdle()
        d.bar("cast"); tap("target.entry")
        assertEquals(1, count("target.way"))
        tap("target.way")
        assertTrue("it says why", rule.onAllNodesWithText(why, useUnmergedTree = true).fetchSemanticsNodes().size >= 2)
        assertFalse(shown("target.ok"))
        assertEquals(emptyList<Any>(), d.sent)
    }

    private fun infoText() = nodes("hud-tapnote").fetchSemanticsNodes().flatMap { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() } }.joinToString()

    /** APP-286: with no Charge to take the button stays, dimmed, and a tap writes the nearest enemy's reason in the top row. */
    @Test fun theDimmedChargeSaysWhy() {
        val d = show { p ->
            val near = foes.minBy { f -> Targeting.gap(session!!.view.model(p.active.id)!!, session!!.view.model(f.id)!!, session!!.state.board) }
            p.copy(charges = emptyList(), blockedCharges = foes.associate { it.id to if (it === near) "the nearest one's" else "another's" })
        }
        assertTrue(barButtonsFor(d.prompt as Prompt.PickAction, d.view, MoveCtl.OFF, eye = true, switch = true).single { it.id == "charge" }.dim)
        d.bar("charge")
        assertEquals("the nearest one's", infoText()); assertFalse(shown("hud-targets")); assertTrue(shown("hud-actionbar"))
        assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-287: after a Fight with nothing to shoot, Attacks stays, dimmed, and a tap writes the nearest enemy's reason. */
    @Test fun theDimmedAttacksSaysWhy() {
        val d = show { p ->
            val near = foes.minBy { f -> Targeting.gap(session!!.view.model(p.active.id)!!, session!!.view.model(f.id)!!, session!!.state.board) }
            p.copy(shoots = emptyList(), fights = emptyList(), ranges = emptyList(), blockedShots = foes.associate { it.id to if (it === near) "the nearest one's" else "another's" })
        }
        assertTrue(barButtonsFor(d.prompt as Prompt.PickAction, d.view, MoveCtl.OFF, eye = true, switch = true).single { it.id == "attacks" }.dim)
        d.bar("attacks")
        assertEquals("the nearest one's", infoText()); assertFalse(shown("hud-targets")); assertTrue(shown("hud-actionbar"))
        assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-286: a network match asks the same again after a lost line. The row that was open closes, and Charge opens it again. */
    @Test fun anEqualPromptSentAgainDoesNotKillTheButton() {
        val (s, pa) = activation()
        val foe = s.state.models.first { it.side == 1 && it.alive }
        val first = pa.copy(charges = listOf(Option(Action.Charge(foe.id), "Charge", null, foe.id, "Trench Knife", chance = 0.5)))
        val d = object : GameDriver by s { @Volatile override var prompt: Prompt = first }
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        val end = System.currentTimeMillis() + 30_000; while (!shown("hud-actionbar") && System.currentTimeMillis() < end) settle()
        d.bar("charge"); assertTrue("it opens", shown("hud-targets"))
        val again = first.copy(); assertEquals(first, again)
        rule.runOnUiThread { d.prompt = again; s.listener!!(again) }
        settle(); settle()
        assertTrue("the bar is back", shown("hud-actionbar"))
        d.bar("charge"); assertTrue("and opens it again", shown("hud-targets"))
    }

    /** APP-286: Christian's case, in a real match: a Lazarist Prophet with no Melee Weapon, a Raider in reach; Charge opens the row and ✔ sends the Prophet off. */
    private fun checkUnarmedCharge() {
        val s = InteractiveSession(Holder.data, Warband("You", listOf("lazarist-prophet", "leper-pilgrim")), Warband("AI", listOf("anointed-heretic-raider")), Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 2L, 0, manualDeploy = false)
        s.pace = 0.0; s.endPauseMs = 0; session = s; s.start()
        val end = System.currentTimeMillis() + 60_000
        while (s.prompt !is Prompt.PickModel && System.currentTimeMillis() < end) Thread.sleep(20)
        s.state.models[0].pos = tc.engine.sim.Pos(13, 18); s.state.models[1].pos = tc.engine.sim.Pos(1, 1); s.state.models[2].pos = tc.engine.sim.Pos(19, 18)
        s.chooseModel((s.prompt as Prompt.PickModel).candidates.first { it.id == 0 })
        while (s.prompt !is Prompt.PickAction && System.currentTimeMillis() < end) Thread.sleep(20)
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(s, onExit = {}, keep = ScreenKeep().apply { hd = false }) } }
        while (!shown("hud-actionbar") && System.currentTimeMillis() < end) settle()
        s.bar("charge"); assertTrue("the targets", shown("hud-targets")); assertEquals(1, count("target.entry"))
        tap("target.entry"); assertTrue("the confirmation", shown("target.ok"))
        tap("target.ok")
        while (s.state.models[0].pos == tc.engine.sim.Pos(13, 18) && System.currentTimeMillis() < end) { settle(); Thread.sleep(20) }
        assertTrue("it charged", s.state.models[0].pos.x > 13)
    }
    @Test fun aModelWithNoMeleeWeaponCharges() = checkUnarmedCharge()
    @Test @Config(qualifiers = "w800dp-h360dp-land") fun aModelWithNoMeleeWeaponChargesInLandscape() = checkUnarmedCharge()

    /** A question of the rules that asks only for a target (Rulebook p.24, AUTOMATIC) uses the same row, which cannot be left. */
    @Test fun theNextTargetOfAnAutomaticWeaponIsAskedInTheRow() {
        val (s, pa) = activation()
        val enemies = s.state.models.filter { it.side == 1 && it.alive }
        val d = Asking(s, Prompt.AutomaticTarget(pa.active, Holder.data.weaponsOf(pa.active.def).first(), 2, 3, enemies, enemies[0]))
        rule.setContent { TcTheme { GameScreen(d, onExit = {}) } }
        rule.waitUntil(30_000) { shown("hud-targets") }
        rule.waitForIdle()
        assertTrue("no prompt sheet, no ✕, no ‹", !shown("hud-prompt") && !shown("target.cancel") && !shown("target.back"))
        assertEquals(enemies.size, count("target.entry"))
        tap("target.entry")
        assertEquals("a tap only picks", emptyList<Any>(), d.sent)
        tap("target.back"); tap("target.entry", 1); tap("target.ok")
        val far = Targeting.answers(enemies.map { it.id }, pa.active.id, s.view, s.state.board).entries[1].id
        assertEquals("the farther one", listOf(far), d.sent.map { (it as ModelState).id })
    }

    /** Until a target is picked the table tells who is seen and nothing about their state; then only the picked one's shows. */
    @Test fun enemiesHideTheirStatusUntilOneIsPicked() {
        val (s, pa) = activation()
        val v0 = s.view
        val (a, b) = v0.models.filter { !it.mine }.map { it.id }
        val me = v0.models.first { it.id == pa.active.id }
        val v = v0.copy(coverMarks = mapOf(a to CoverMark(a, true, false, false), b to CoverMark(b, true, false, false)),
            models = v0.models.map { if (it.id == me.id) it.copy(weaponInfo = listOf("Rifle" to 1)) else it })
        val t = Targeting(TargetKind.ATTACKS, listOf(TargetEntry(a, options = listOf(Option(Action.Shoot(a, "rifle"), "Rifle", null, a, "Rifle", 24)))))
        val before = targetMarks(t, v)
        assertEquals("both seen, one can be taken", mapOf(a to true, b to false), before.sees)
        assertEquals(setOf(a, b), before.hide); assertEquals(listOf(a), before.frame)
        val after = targetMarks(t.pick(a), v)
        assertEquals(setOf(b), after.hide); assertEquals("the picked one keeps its target icon", mapOf(a to true, b to false), after.sees); assertEquals("the aim frames the pair", null, after.frame)
        // a tap on the other one says why
        val far = v.models.first { it.id == b }
        assertTrue(whyNotTarget(t, far, v, s.state.board).startsWith(Tr.t("ui.target.outOfRange", "d" to "#", "range" to 1).substringBefore("#")))
        assertEquals(Tr.t("ui.target.noSight"), whyNotTarget(t, far, v.copy(coverMarks = emptyMap()), s.state.board))
        assertEquals("APP-228", Tr.t("ui.target.smoke"), whyNotTarget(t, far, v.copy(coverMarks = emptyMap()), s.state.board, InTheWay.SMOKE))
        assertEquals("SIM-70", Tr.t("ui.target.parts"), whyNotTarget(t, far, v.copy(coverMarks = emptyMap()), s.state.board, InTheWay.PARTS))
        assertEquals("seen past the smoke", whyNotTarget(t, far, v, s.state.board), whyNotTarget(t, far, v, s.state.board, InTheWay.SMOKE))
        // APP-286: a Charge says how far it reaches, or what blocks it
        assertTrue(whyNotTarget(t.copy(kind = TargetKind.CHARGE), far, v, s.state.board).startsWith(Tr.t("ui.target.outOfRange", "d" to "#", "range" to 12).substringBefore("#")))
        assertEquals("the way is blocked", whyNotTarget(t.copy(kind = TargetKind.CHARGE), far, v, s.state.board, blocked = mapOf(b to "the way is blocked")))
    }

    /** APP-203: what can be taken without a Line of Sight (Divine Judgement) is marked too, and so is the point aimed at. */
    @Test fun marksOnWhatNeedsNoSightAndOnPoints() {
        val (s, pa) = activation()
        val (a, b) = s.view.models.filter { !it.mine }.map { it.id }
        val v = s.view.copy(coverMarks = mapOf(a to CoverMark(a, false, false, false), b to CoverMark(b, true, false, false)))
        val judge = TargetEntry(a, casts = listOf(CastView(Action.Cast("divine-judgement", a, 0), "Divine Judgement", 0, stats = OddsView(0.5, 0.4, 0.2, 0.1))))
        val never = TargetEntry(b, casts = listOf(CastView(Action.Cast("undo-creation", b, 0), "Something else", 0, notSimulated = "no")))
        assertEquals("one that cannot be cast is no target", mapOf(a to true, b to false), targetMarks(Targeting(TargetKind.CASTS, listOf(judge, never)), v).sees)
        // a point: marked once it can be taken, or when it is seen but refused
        val gun = tc.engine.play.PointAction("bombard", "Bombard", false, 36)
        val t = Targeting(TargetKind.ATTACKS, listOf(TargetEntry(TargetEntry.POINT, points = listOf(gun)))).pick(TargetEntry.POINT)
        val at = tc.engine.sim.Pos(9, 9)
        assertEquals(null, targetMarks(t, v).point)
        assertEquals(at to false, targetMarks(t, v, refused = at).point)
        val way = tc.engine.play.PointWay("bombard", "Bombard", 0, tc.engine.play.PointPreview(true, null, action = Action.Shoot(-1, "bombard", at = at)))
        assertEquals(at to true, targetMarks(t.aim(at, listOf(way)), v).point)
    }

    /** APP-268: your own unit picked (a spell with no target): it alone is framed; an enemy picked leaves the aim to frame the pair. */
    @Test fun pickingYourOwnUnitFramesIt() {
        val (s, pa) = activation()
        val v = s.view
        val (a, b) = v.models.filter { !it.mine }.map { it.id }
        val me = pa.active.id
        val cast = { id: Int -> CastView(Action.Cast("left-hand-path", id, 2), "Left-Hand Path", 2) }
        val t = Targeting(TargetKind.CASTS, listOf(TargetEntry(a, casts = listOf(cast(a))), TargetEntry(b, casts = listOf(cast(b))), TargetEntry(me, casts = listOf(cast(-1)))))
        assertEquals(listOf(a, b, me), targetMarks(t, v).frame)
        assertEquals(listOf(me), targetMarks(t.pick(me), v).frame)
        assertEquals("and says so: the camera moves even when it was the only one framed", listOf(false, true), listOf(targetMarks(t, v).own, targetMarks(t.pick(me), v).own))
        assertEquals(null, targetMarks(t.pick(a), v).frame)
    }

    /** APP-189: with a gun and nobody in reach, Attack still opens: it says there is no target, and there is nothing to confirm. */
    @Test fun attackWithNoTargetShowsTheRangesOnly() {
        val (s, pa) = activation()
        val d = Asking(s, pa.copy(shoots = emptyList(), fights = emptyList(), ranges = listOf(tc.engine.play.WeaponRange("rifle", "Rifle", 24))))
        rule.setContent { TcTheme { GameScreen(d, onExit = {}) } }
        rule.waitUntil(30_000) { shown("hud-actionbar") }
        rule.waitForIdle()
        d.bar("attacks")
        clear("no target")
        assertEquals(1, rule.onAllNodesWithText(Tr.t("ui.target.none"), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("nothing to pick", !shown("target.entry") && !shown("target.ok"))
        tap("target.back")
        assertTrue(shown("hud-actionbar")); assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-221: with a gun and nobody in reach, the row still has 👁; it looks out, and closes with the row. */
    @Test fun theEyeViewOpensWithNoTargetToTake() {
        val (s, pa) = activation()
        val d = Asking(s, pa.copy(shoots = emptyList(), fights = emptyList(), ranges = listOf(tc.engine.play.WeaponRange("rifle", "Rifle", 1))))
        rule.setContent { TcTheme { GameScreen(d, onExit = {}) } }
        rule.waitUntil(30_000) { shown("hud-actionbar") }
        rule.waitForIdle()
        fun looking() = rule.onAllNodes(hasText("⤢") and hasAnyAncestor(hasTestTag("target.eye")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        d.bar("attacks")
        assertTrue(shown("target.eye") && !looking())
        tap("target.eye")
        assertTrue("in the Eye view", looking())
        tap("target.cancel")
        assertTrue(shown("hud-actionbar"))
        d.bar("attacks")
        assertFalse("it closed with the row", looking())
        assertEquals(emptyList<Any>(), d.sent)
    }

    /** APP-221: a model with nothing but melee attacks has no 👁. */
    @Test fun aMeleeModelHasNoEyeView() {
        val (s, pa) = activation()
        val foe = s.state.models.first { it.side == 1 && it.alive }.id
        val blade = Option(Action.Fight(foe, "knife"), "Trench Knife", null, foe, "Trench Knife", stats = OddsView(0.81, 0.79, 0.43, 0.17))
        val d = Asking(s, pa.copy(shoots = emptyList(), fights = listOf(blade), ranges = emptyList()))
        rule.setContent { TcTheme { GameScreen(d, onExit = {}) } }
        rule.waitUntil(30_000) { shown("hud-actionbar") }
        rule.waitForIdle()
        d.bar("attacks")
        assertTrue(shown("target.entry") && !shown("target.eye"))
    }

    /** APP-190: 📏 in the camera's section; while it is on, taps and drags on the table send nothing; 📏 puts it away. */
    private fun checkTape() {
        val d = show(ScreenKeep().apply { hd = false })   // the 2D map: the 3D table does not start here, so nothing takes the touches
        fun box(t: String) = nodes(t).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("whole", box("hud-tape").let { it.width >= 24f && it.right <= box("hud-camera").right + 0.5f })
        tap("hud-tape"); until("the tape") { shown("tape.text") }
        assertEquals(1, rule.onAllNodesWithText(Tr.t("ui.tape.hint"), substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertFalse("its line is between the score and the camera", box("tape.text").overlaps(box("hud-score")) || box("tape.text").overlaps(box("hud-camera")))
        rule.onNodeWithTag("game.root").performTouchInput { click(center) }
        settle()
        rule.onNodeWithTag("game.root").performTouchInput { down(center); moveBy(Offset(60f, 0f)); moveBy(Offset(60f, 0f)); up() }
        until("it reads a distance") { rule.onAllNodesWithText(Tr.t("ui.tape.hint"), substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        assertEquals("it reads a distance", 0, rule.onAllNodesWithText(Tr.t("ui.tape.hint"), substring = true, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue(shown("tape.text") && !shown("hud-targets"))
        tap("hud-tape"); until("📏 puts it away") { !shown("tape.text") }; assertFalse(shown("tape.text"))
        assertEquals(emptyList<Any>(), d.sent)
    }

    @Test @Config(qualifiers = "w360dp-h640dp-port") fun tapeAt360x640() = checkTape()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun tapeAt640x360() = checkTape()

    // ---- APP-216: 🎯 Fire
    private val launcher = tc.engine.play.PointAction("grenade-launcher", "Grenade Launcher", false, 36)
    private fun wayAt(at: tc.engine.sim.Pos, id: String = launcher.id, sin: Int = 0) = tc.engine.play.PointWay(id, id, sin, tc.engine.play.PointPreview(true, null, hit = 0.5,
        action = if (sin == 0) Action.Shoot(-1, id, at = at) else Action.Cast(id, -1, sin, "${at.x},${at.y}")))

    /** [Asking] whose model holds [gun], which can shoot any point in [ways], or none while there is a [reason]. */
    private class Pointing(private val s: InteractiveSession, override val prompt: Prompt, val gun: tc.engine.play.PointAction, val ways: (tc.engine.sim.Pos) -> List<tc.engine.play.PointWay>) : GameDriver by s {
        val sent = java.util.Collections.synchronizedList(ArrayList<Any>())
        @Volatile var reason: String? = null
        val asked = java.util.Collections.synchronizedList(ArrayList<tc.engine.sim.Pos>())
        override fun act(a: Action, seat: Int) { sent += a }
        override fun endActivation(seat: Int) { sent += Action.End }
        @Suppress("UNCHECKED_CAST")
        override fun <R> query(ask: tc.engine.play.Ask<R>, done: (R) -> Unit) {
            when (val q = ask.query) {
                is tc.engine.play.Query.PointWeapons -> done(listOf(gun) as R)
                is tc.engine.play.Query.PointWays -> { asked += q.at; done(tc.engine.play.PointAims(if (reason == null) ways(q.at) else emptyList(), reason) as R) }
                else -> s.query(ask, done)
            }
        }
    }

    /** Your Activation on the 2D map with nobody to shoot and the launcher, "A point" picked in the row. */
    private fun pointing(): Pair<Pointing, ScreenKeep> {
        val (s, pa) = activation(); val keep = ScreenKeep().apply { hd = false }
        val d = Pointing(s, pa.copy(shoots = emptyList(), fights = emptyList(), charges = emptyList(), casts = emptyList(), blockedCasts = emptyList(), ranges = emptyList()), launcher) { listOf(wayAt(it)) }
        rule.mainClock.autoAdvance = false
        rule.setContent { TcTheme { GameScreen(d, onExit = {}, keep = keep) } }
        until("the bar") { shown("hud-actionbar") && keep.focus?.spot != null }
        val p = d.prompt as Prompt.PickAction
        tap("hud-barbtn", barButtonsFor(p, d.view, MoveCtl.OFF, eye = true, switch = true, points = listOf(launcher), boosts = rollBoosts(p, d.view, d.blackHeartNext, d.blessNext)).indexOfFirst { it.id == "attacks" })
        assertEquals("only the point", 1, count("target.entry"))
        tap("target.entry")
        return d to keep
    }

    /** Taps a free cell the model sees that no piece covers, and gives it. */
    private fun aimAt(d: Pointing, keep: ScreenKeep): tc.engine.sim.Pos {
        val g = session!!.state; val m = g.active!!
        val root = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot; val taken = boxes().values
        fun at(c: tc.engine.sim.Pos) = keep.focus!!.spot!!(c)!!.let { (x, y) -> Offset(x, y) }
        val cell = (0 until g.board.width).flatMap { x -> (0 until g.board.height).map { y -> tc.engine.sim.Pos(x, y) } }.filter { c ->
            m.pos.let { kotlin.math.abs(it.x - c.x) in 4..14 && kotlin.math.abs(it.y - c.y) <= 8 } && g.board.at(c) == tc.engine.sim.Terrain.OPEN && g.seesPoint(m, c) &&
                g.models.none { it.onTable && kotlin.math.abs(it.pos.x - c.x) <= 2 && kotlin.math.abs(it.pos.y - c.y) <= 2 } &&
                at(c).let { o -> root.deflate(20f).contains(o) && taken.none { it.inflate(10f).contains(o) } } &&
                tc.engine.play.EyeCamera.lookingAt(g, m, c).let { e -> (e.hit(g.board) as? tc.engine.play.EyeCamera.Hit.Point)?.cell == c && e.aim(g, m, g.models.filter { it.onTable }.map { tc.engine.play.TableSprites.standee(g.board, d.view.model(it.id)!!) })?.model == null }
        }.first()
        rule.onNodeWithTag("game.root").performTouchInput { click(at(cell)) }
        until("the point is aimed at") { cell in d.asked }
        until("its ways are in the row") { shown("target.ok") }
        settle()   // the ✔ moved the row's other buttons
        return cell
    }
    private fun until(what: String, ok: () -> Boolean) = rule.until(what, ok = ok)

    /** 🎯 in the Eye view: clear of every piece, lit on ground that can be shot; a double tap sends one shot at the point under the crosshair. */
    private fun checkFire() {
        val (d, keep) = pointing()
        val at = aimAt(d, keep)
        d.asked.clear()
        tap("target.eye")
        until("lit on the ground") { shown("fire.eye.on") }
        val f = nodes("fire.eye.on").fetchSemanticsNodes().first().boundsInRoot
        val root = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot
        assertTrue("at the lower right: $f of $root", f.center.x > root.center.x && f.center.y > root.center.y && f.right <= root.right && f.bottom <= root.bottom)
        for ((t, b) in boxes()) assertFalse("🎯 $f meets $t $b", f.overlaps(b))
        assertFalse("the table's own is gone", shown("fire.table"))
        assertEquals("the point under the crosshair, asked once", listOf(at), d.asked.toList())
        rule.onNodeWithTag("fire.eye.on", useUnmergedTree = true).performTouchInput { click(); advanceEventTime(60); click() }
        settle()
        until("the shot closes the aim") { d.sent.isNotEmpty() && !shown("hud-targets") && !shown("fire.eye.on") && !shown("fire.eye.off") }
        assertEquals("one shot", listOf<Any>(Action.Shoot(-1, launcher.id, at = at)), d.sent)
        assertFalse(shown("hud-targets") || shown("fire.eye.on") || shown("fire.eye.off"))
    }
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun fireInTheEyeViewAt411x891() = checkFire()
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun fireInTheEyeViewAt891x411() = checkFire()
    @Test @Config(qualifiers = "w640dp-h360dp-land") fun fireInTheEyeViewAt640x360() = checkFire()

    @Test fun fireIsGreyAndSaysWhyWhenThePointCannotBeShot() {
        val (d, keep) = pointing()
        aimAt(d, keep)
        d.reason = "out of range (36\")"; d.asked.clear()
        tap("target.eye")
        until("the game was asked") { d.asked.isNotEmpty() }
        settle()
        tap("fire.eye.off")
        fun note() = nodes("target.note").fetchSemanticsNodes().flatMap { it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() } }.joinToString()
        runCatching { until("") { note() == d.reason } }
        assertEquals("the reason in the row (${d.asked.size} asked, lit ${shown("fire.eye.on")}, grey ${shown("fire.eye.off")})", d.reason, note())
        assertTrue("nothing sent, still aiming", d.sent.isEmpty() && shown("hud-targets"))
    }

    /** Burning Inferno (Court p.11: 1 to 3 Sin Markers): the cheapest unless the row says otherwise, and what is chosen there is kept. */
    @Test fun fireTakesTheCheapestWayOrTheOneChosen() {
        val at = tc.engine.sim.Pos(9, 9)
        val ways = listOf(3, 1, 2).map { TargetWay(point = wayAt(at, "burning-inferno", it)) }
        assertEquals(1, waySin(fireWay(ways)!!))
        assertEquals(3, waySin(fireWay(ways, ways[0])!!))
        assertEquals("one that is no longer there: the cheapest", 1, waySin(fireWay(ways.drop(1), ways[0])!!))
        val two = listOf(TargetWay(point = wayAt(at, "murad-bombard"))) + ways
        assertEquals("the weapon chosen stays", "burning-inferno", fireWay(two.filter { it != ways[0] }, ways[0])!!.point!!.id)
        assertEquals(null, fireWay(emptyList(), ways[0]))
        assertTrue(fireText(2).endsWith("☠2") && "☠" !in fireText(0))
    }

    /** Rulebook p.24: a BLAST is aimed at an enemy model or at a point: an enemy under the crosshair is the target when the weapon can take it. */
    @Test fun anEnemyUnderTheCrosshairIsTheTarget() {
        val (_, pa) = activation()
        val shot = Option(Action.Shoot(7, launcher.id), "Grenade Launcher", null, 7, "Grenade Launcher", 36)
        val other = Option(Action.Shoot(7, "rifle"), "Rifle", null, 7, "Rifle", 24)
        val inferno = (1..2).map { CastView(Action.Cast("burning-inferno", 7, it), "Burning Inferno", it) }
        val p = pa.copy(shoots = listOf(other, shot), casts = inferno)
        assertEquals(listOf<Action?>(shot.action), enemyWays(7, listOf(launcher), p).map { it.action })
        assertEquals("not that enemy", 0, enemyWays(8, listOf(launcher), p).size)
        val spell = tc.engine.play.PointAction("burning-inferno", "Burning Inferno", false, 36, 3)
        assertEquals(1, waySin(fireWay(enemyWays(7, listOf(spell), p))!!))
        assertEquals("a line has no target model", 0, enemyWays(7, listOf(tc.engine.play.PointAction("rend-the-world", "Rend the World", true, 12, 3)), p).size)
    }

    /** On the table 🎯 stands by the point once one is tapped, clear of the pieces, and shoots it once. */
    private fun checkFireOnTheTable() {
        val (d, keep) = pointing()
        assertFalse("nothing aimed yet", shown("fire.table"))
        val at = aimAt(d, keep)
        until("🎯 by the point") { shown("fire.table") }
        val f = nodes("fire.table").fetchSemanticsNodes().first().boundsInRoot
        val root = rule.onNodeWithTag("game.root").fetchSemanticsNode().boundsInRoot
        assertTrue("on the screen: $f", f.left >= root.left && f.right <= root.right && f.top >= root.top && f.bottom <= root.bottom)
        for ((t, b) in boxes()) assertFalse("🎯 $f meets $t $b", f.overlaps(b))
        rule.onNodeWithTag("fire.table", useUnmergedTree = true).performTouchInput { click(); advanceEventTime(60); click() }
        settle()
        until("the shot closes the aim") { d.sent.isNotEmpty() && !shown("fire.table") }
        assertEquals("one shot", listOf<Any>(Action.Shoot(-1, launcher.id, at = at)), d.sent)
        assertFalse(shown("fire.table"))
    }
    @Test @Config(qualifiers = "w411dp-h891dp-port") fun fireOnTheTableAt411x891() = checkFireOnTheTable()
    @Test @Config(qualifiers = "w891dp-h411dp-land") fun fireOnTheTableAt891x411() = checkFireOnTheTable()
}
