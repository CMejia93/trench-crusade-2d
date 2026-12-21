package tc.engine.play

import tc.engine.data.GameData
import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.rules.ExplainLine
import tc.engine.rules.ExplainSection
import tc.engine.rules.Explanation
import tc.engine.rules.Kind
import tc.engine.rules.SectionKind
import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Tone
import tc.engine.sim.Warband
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * APP-92 (docs/plans/2026-12-17-app-92-structured-log.md): the structured log groups the history by Turn and Activation, words each action with
 * its actor, target and weapon, names the modifiers of the rolls behind it and links every one of those rolls.
 */
class LogEntryTest {
    private val names = mapOf(1 to "Yuzbasi", 2 to "Brazen Bull", 3 to "Janissary")
    private fun name(id: Int) = names.getValue(id)
    private fun roll(id: Int, actor: Int, target: Int?, vararg lines: ExplainLine, kind: SectionKind = SectionKind.HIT) =
        RollEvent(id, 1, "r$id", actor, target, emptyList(), "HIT", Tone.GOOD, Explanation("r$id", "", listOf(ExplainSection("To hit", lines.toList(), kind = kind))))

    private val cover = ExplainLine("Cover", "target in cover", -1, Kind.DICE)
    private val history = listOf(
        HistoryEntry(1, 1, "moves 5\"", 1, kind = LogKind.TRAVEL, result = "move", inches = 5),
        HistoryEntry(1, 1, "shoots", 1, rollIds = listOf(1), kind = LogKind.SHOOT, target = 2, weapon = "Musket", result = "DOWN"),
        HistoryEntry(1, 2, "Activation ends: done", 1, kind = LogKind.END),
        HistoryEntry(1, 2, "strikes", 2, rollIds = listOf(2, 3), kind = LogKind.FIGHT, target = 3, weapon = "Maul", result = "MISS"),
        HistoryEntry(1, 3, "strikes back", 2, rollIds = listOf(4), reaction = true, kind = LogKind.FIGHT, target = 2, weapon = "Sword", result = "MINOR HIT"),
        HistoryEntry(2, 1, "charges", 3, kind = LogKind.TRAVEL, result = "charge", inches = 7),
    )
    private val rolls = listOf(
        roll(1, 1, 2, cover, ExplainLine("Long range", "over half the Range", -1, Kind.DICE), ExplainLine("Rolled 4, 5", "")),
        roll(2, 2, 3, ExplainLine("Charge", "Rulebook", 1, Kind.DICE)),
        roll(3, 2, 3, ExplainLine("Distance", "", 6, Kind.MOD), kind = SectionKind.CHARGE),
        roll(4, 3, 2, ExplainLine("Armour", "Plate", -2, Kind.MOD), kind = SectionKind.ARMOUR),
    )

    @Test fun `the log is grouped by Turn and Activation, oldest first, and an Activation belongs to the model that is not reacting`() {
        val log = GameLog.build(history, rolls, ::name)
        assertEquals(listOf(1, 2), log.map { it.turn })
        assertEquals(listOf(1, 2), log[0].activations.map { it.no })
        assertEquals(listOf(1, 2), log[0].activations.map { it.actor }, "the Janissary only reacts in Activation 2")
        assertEquals(setOf(2, 3), log[0].activations[1].models)
        assertEquals(listOf(3), log[1].activations.map { it.no })
    }

    @Test fun `each action names actor, target, weapon and result, with every roll id behind it`() {
        val a = GameLog.build(history, rolls, ::name)[0].activations
        assertEquals("Yuzbasi moves 5\"", a[0].actions[0].text)
        assertEquals("Yuzbasi shoots Brazen Bull with Musket", a[0].actions[1].text)
        assertEquals("DOWN", a[0].actions[1].result)
        assertEquals(listOf(1), a[0].actions[1].rollIds)
        assertEquals("Activation ends: done", a[0].actions[2].text)
        assertEquals("Brazen Bull strikes Janissary with Maul", a[1].actions[0].text)
        assertEquals(listOf(2, 3), a[1].actions[0].rollIds)
        assertTrue(a[1].actions[1].reaction)
        assertEquals("", a[0].actions[0].result, "a move has no result word")
    }

    @Test fun `the modifiers are the dice and totals the rolls named, without the charge distances or plain facts`() {
        val a = GameLog.build(history, rolls, ::name)[0].activations
        assertEquals(listOf("Cover (target in cover): -1 DICE", "Long range (over half the Range): -1 DICE"), a[0].actions[1].modifiers)
        assertEquals(listOf("Charge (Rulebook): +1 DICE"), a[1].actions[0].modifiers)
        assertEquals(listOf("Armour (Plate): -2"), a[1].actions[1].modifiers)
        assertEquals(1, GameLog.modifiers(listOf(roll(9, 1, 2, cover), roll(10, 1, 2, cover))).size, "each once")
    }

    @Test fun `in Spanish the log reads in Spanish and keeps the CAPS keywords`() {
        Tr.with(Lang.ES) {
            val a = GameLog.build(history, rolls, ::name)[0].activations
            assertEquals("Yuzbasi se mueve 5\"", a[0].actions[0].text)
            assertEquals("DERRIBADO", a[0].actions[1].result)
            assertEquals("Cover (target in cover): -1 DICE", a[0].actions[1].modifiers[0])
        }
    }

    /** APP-157: an entry's marker changes become pills worded in the player's language: gains with +, losses with -, singular and plural. */
    @Test fun `an entry's marker changes are worded as gains and losses`() {
        val h = listOf(
            HistoryEntry(1, 1, "strikes", 1, kind = LogKind.FIGHT, target = 2, weapon = "Maul", result = "MINOR HIT",
                markers = listOf(MarkerDelta(2, MarkerKind.BLOOD, 2), MarkerDelta(1, MarkerKind.BLESSING, -1))),
            HistoryEntry(1, 1, "ends", 1, kind = LogKind.END),
        )
        val a = GameLog.build(h, emptyList(), ::name)[0].activations[0].actions
        assertEquals(listOf(LogMarker(MarkerKind.BLOOD, "+2 Blood Markers on Brazen Bull"), LogMarker(MarkerKind.BLESSING, "-1 Blessing Marker on Yuzbasi")), a[0].markers)
        assertTrue(a[1].markers.isEmpty(), "an entry with no change has none")
        Tr.with(Lang.ES) { assertEquals("+1 marcador de sangre en Toro de bronce", GameLog.marker(MarkerDelta(2, MarkerKind.BLOOD, 1), ::name).text) }
    }

    // ---- the session: a whole game, shots and fights included

    @Test fun `in a played game every attack's entry links its own roll and no roll goes with two entries`() {
        val data = GameData.loadBundled()
        val s = InteractiveSession(data, Warband("me", listOf("yuzbasi", "janissary", "azeb-skirmisher")), Warband("ai", listOf("brazen-bull", "azeb-flamer", "lion-of-jabir")),
            Scenario.I.withMap(tc.engine.sim.MapLayout("bare", "Bare", 36, 36, emptyList())), 5L, 0, manualDeploy = false).noPause()
        s.pace = 0.0; s.endPauseMs = 0; s.askBlessing = false; s.diceAnimation = false
        val done = CountDownLatch(1)
        s.fxListener = { f, _, _ -> s.skipFx(f.id) }
        s.listener = { p ->
            when (p) {
                is Prompt.Deploy -> s.deployRest()
                is Prompt.PickModel -> s.chooseModel(p.candidates.first())
                is Prompt.PickAction -> {
                    val a = (p.fights.firstOrNull() ?: p.shoots.firstOrNull() ?: p.charges.firstOrNull())?.action
                    if (a != null) s.act(a)
                    else if (p.moveCells.isNotEmpty() && s.view.active?.moved != true) s.act(Action.Move(p.moveCells.maxBy { it.x }))
                    else s.endActivation()
                }
                is Prompt.SpendOnTest -> s.spendOnTest(0)
                is Prompt.SpendOnAttack -> s.spendOnAttack(0)
                is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
                is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
                is Prompt.PaySin -> s.paySinAuto()
                is Prompt.GoFirst -> s.goFirst(true)
                is Prompt.StrayShot -> s.strayShot(p.options.first())
                is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
                is Prompt.SoundRetreat -> s.soundRetreat(false)
                is Prompt.ChargeWrap -> s.stayPut()
                is Prompt.GameOver -> done.countDown()
                else -> {}
            }
        }
        s.start()
        assertTrue(done.await(120, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")
        s.stop()
        val history = s.view.history; val rolls = s.rollHistory(); val byId = rolls.associateBy { it.id }
        val ids = history.flatMap { it.rollIds }
        assertEquals(ids.distinct(), ids, "no roll goes with two entries")
        assertEquals(ids.sorted(), ids, "in the order they were rolled")
        val attacks = history.filter { (it.kind == LogKind.SHOOT || it.kind == LogKind.FIGHT) && it.target != null }
        assertTrue(attacks.any { it.kind == LogKind.SHOOT } && attacks.any { it.kind == LogKind.FIGHT }, "a shot and a fight")
        for (e in attacks) assertTrue(e.rollIds.mapNotNull { byId[it] }.any { it.actorId == e.actor && it.targetId == e.target }, "its own roll is linked: $e")
        // APP-157: a Minor Hit puts a Blood Marker on its target, and it is on that Strike's entry or the next one of the Activation
        val minor = history.withIndex().filter { (_, e) -> e.kind == LogKind.FIGHT || e.kind == LogKind.SHOOT }.filter { (_, e) -> e.result == "MINOR HIT" && e.target != null }
        println("APP-157 minor hits: ${minor.size}, on the same entry: ${minor.count { (_, e) -> e.markers.any { it.model == e.target && it.kind == MarkerKind.BLOOD && it.change > 0 } }}")
        assertTrue(minor.isNotEmpty(), "the game has a Minor Hit")
        assertTrue(minor.any { (i, e) -> (listOfNotNull(e, history.getOrNull(i + 1))).any { x -> x.markers.any { it.model == e.target && it.kind == MarkerKind.BLOOD && it.change > 0 } } }, "a Minor Hit's Blood Marker is on its entry or the next")
        val log = GameLog.build(history, rolls) { id -> "m$id" }
        assertEquals(history.size, log.sumOf { t -> t.activations.sumOf { it.actions.size } }, "every entry is in the log")
        val acts = log.flatMap { t -> t.activations.flatMap { it.actions } }
        assertTrue(acts.filter { it.kind == LogKind.SHOOT || it.kind == LogKind.FIGHT }.all { it.result.isNotEmpty() }, "every attack has its result")
        assertTrue(acts.any { it.modifiers.isNotEmpty() }, "some modifier is named")
    }
}
