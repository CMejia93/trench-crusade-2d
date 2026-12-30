package tc.engine.play

import tc.engine.sim.Action
import tc.engine.sim.InjurySpend
import tc.engine.sim.MapLayout
import tc.engine.sim.Pos
import tc.engine.sim.Scenario
import tc.engine.sim.TestShared
import tc.engine.sim.Warband
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** APP-286: the Charge of the action bar opens the choice of its target for every model that may Charge, one with no Melee Weapon included, and says why when none can be taken. */
class ChargeSessionTest {
    private val asked = LinkedBlockingQueue<Prompt>()
    private lateinit var s: InteractiveSession
    @AfterTest fun stop() { if (::s.isInitialized) s.stop() }

    private fun next(): Prompt {
        while (true) when (val p = assertNotNull(asked.poll(60, TimeUnit.SECONDS), "stuck at ${s.prompt::class.simpleName}")) {
            is Prompt.GoFirst -> s.goFirst(true)
            is Prompt.SpendOnTest -> s.spendOnTest(0)
            is Prompt.SpendOnAttack -> s.spendOnAttack(0)
            is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
            is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
            else -> return p
        }
    }

    /** [mine], just Activated on open level ground, an Anointed Heretic Raider [gap] cells away, every other model far off. */
    private fun activated(mine: String, gap: Int): Prompt.PickAction {
        s = InteractiveSession(TestShared.data, Warband("me", listOf(mine, "leper-pilgrim")), Warband("ai", listOf("anointed-heretic-raider")),
            Scenario.I.withMap(MapLayout("bare", "Bare", 36, 36, emptyList())), 5L, 0, manualDeploy = false, blessingPrompts = true).noPause()
        s.endPauseMs = 0
        s.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) asked.put(p) }
        s.start()
        val pick = next() as Prompt.PickModel
        s.state.models[0].pos = Pos(13, 18); s.state.models[1].pos = Pos(1, 1); s.state.models[2].pos = Pos(13 + gap, 18)
        s.chooseModel(pick.candidates.first { it.id == 0 })
        return next() as Prompt.PickAction
    }

    private fun charges(mine: String) {
        for (gap in listOf(3, 4, 7, 10)) {
            val p = activated(mine, gap)
            assertEquals(listOf<Action>(Action.Charge(2)), p.charges.map { it.action }, "$mine at $gap")
            val t = assertNotNull(Targeting.of(TargetKind.CHARGE, p, emptyList(), s.view, s.state.board), "$mine at $gap: the button is there, so it opens the targets")
            assertEquals(listOf(2), t.entries.map { it.id })
            val way = assertNotNull(t.pick(2).confirmed); assertNotNull(way.option!!.chance)
            val from = s.state.models[0].pos
            s.act(way.action!!)
            next()
            assertTrue(s.state.models[0].pos != from, "$mine at $gap: it charges")
            s.stop(); asked.clear()
        }
    }

    @Test fun `a Prophet with no Melee Weapon picks the target of its Charge and makes it (Rulebook p18)`() = charges("lazarist-prophet")
    @Test fun `after a Move the prompt tells in words why the Charge is gone (Rulebook p17)`() {
        val p = activated("lazarist-prophet", 10)
        assertTrue(p.blockedCharges.isEmpty())
        s.act(Action.Move(Pos(14, 18)))
        val after = next() as Prompt.PickAction
        assertTrue(after.charges.isEmpty()); assertEquals(mapOf(2 to tc.engine.i18n.Tr.t("prompt.charge_moved")), after.blockedCharges)
    }
    @Test fun `and so does one with a Melee Weapon`() = charges("lazarist-prophet+sword-axe")
}
