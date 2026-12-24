package tc.engine.play.net

import org.junit.jupiter.api.Tag
import tc.engine.i18n.Lang
import tc.engine.i18n.Names
import tc.engine.i18n.SpanishText
import tc.engine.i18n.Tr
import tc.engine.play.Fx
import tc.engine.play.InteractiveSession
import tc.engine.play.Prompt
import tc.engine.play.told
import tc.engine.rules.ExplainBar
import tc.engine.rules.ExplainLine
import tc.engine.rules.ExplainSection
import tc.engine.rules.Explanation
import tc.engine.sim.CellCard
import tc.engine.sim.ChoiceCard
import tc.engine.sim.IncomingAttack
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Motion
import tc.engine.sim.RollEvent
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** APP-172: in a match of two languages each player reads their own, also what the game words once for both. */
class TwoLanguagesTest : NetMatches() {
    private val marks = listOf('\uE000', '\uE001', '\uE002')

    /** What one seat was shown of a whole match. */
    private class Seen(val log: List<String>, val rolls: List<RollEvent>, val history: List<String>, val shown: List<String>, val cards: List<String>)

    /** Two [Bot]s play the match [seed] over the line, each reading its own of [langs]; no message may hold a mark. */
    private fun play(seed: Long, a: Int, b: Int, langs: List<Lang>): List<Seen> {
        val far = listOf(Bot(seed), Bot(seed + 1)); val done = CountDownLatch(2)
        val logs = List(2) { ArrayList<String>() }; val shown = List(2) { CopyOnWriteArrayList<String>() }; val cards = List(2) { CopyOnWriteArrayList<String>() }
        val marked = CopyOnWriteArrayList<String>()
        val m = match(seed, listOf(rosters[a % rosters.size], rosters[b % rosters.size]), langs = langs, host = { it.pace = 0.01; it.endPauseMs = 1 }) { c ->
            val me = c.humanSide
            c.fxListener = { fx: Fx, _, _ -> shown[me] += fx.text; (fx.motion as? Motion.Special)?.let { shown[me] += it.label }; c.skipFx(fx.id) }
            c.endListener = { n, _, _ -> shown[me] += n.text; n.end.detail?.let { shown[me] += it }; c.skipPause() }
            c.listener = { p ->
                if (p is Prompt.GameOver || p is Prompt.Failed) { if (p is Prompt.GameOver) shown[me] += p.summary; done.countDown() }
                else if (p !== Prompt.Watching && p !== Prompt.Starting) {
                    if (p is Prompt.Choose) cards[me] += listOf(p.card.title, p.card.text) + p.card.options
                    if (p is Prompt.ChooseCell) cards[me] += listOf(p.card.title, p.card.text, p.card.stayText)
                    far[me].play(c, p, me)
                }
            }
        }
        m.lines.forEachIndexed { i, l ->
            val wire = Wire { x -> m.host.state.models.firstOrNull { it.id == x } }
            l.tap = { bytes ->
                val text = bytes.decodeToString()
                if (marks.any { it in text }) marked += "seat $i: " + text.indexOfFirst { it in marks }.let { text.substring(maxOf(0, it - 80), minOf(text.length, it + 80)) }
                (wire.host(bytes)?.frame as? HostFrame.View)?.let { logs[i] += it.news.log }
            }
        }
        m.host.start()
        assertTrue(done.await(180, TimeUnit.SECONDS), "the match finishes"); assertNull(m.host.failure)
        assertEquals(emptyList(), marked.distinct().take(5), "a text of both languages was sent")
        assertEquals(m.host.log.map { Tr.read(it, langs[0]) }, logs[0]); assertEquals(m.host.log.map { Tr.read(it, langs[1]) }, logs[1])
        return (0..1).map { i -> Seen(logs[i], m.clients[i].rollHistory(), m.clients[i].view.history.map { "${it.text} | ${it.weapon}" }, shown[i].toList(), cards[i].toList()) }.also { end(m) }
    }

    private fun texts(e: RollEvent) = e.explain?.let { x -> listOf(x.title, x.headline) + x.sections.flatMap { s -> listOfNotNull(s.title, s.result) + s.lines.flatMap { listOf(it.label, it.source) } + s.bars.map { it.label } } }.orEmpty()

    /** The match in both languages is, for each player, the match in that player's language alone; and the Spanish one is Spanish. */
    private fun compare(seed: Long, a: Int, b: Int) {
        val mixed = play(seed, a, b, listOf(Lang.EN, Lang.ES)); val english = play(seed, a, b, listOf(Lang.EN, Lang.EN))[0]
        val spanish = Tr.with(Lang.ES) { play(seed, a, b, listOf(Lang.ES, Lang.ES))[1] }
        for ((name, got, alone) in listOf(Triple("English", mixed[0], english), Triple("Spanish", mixed[1], spanish))) {
            assertEquals(alone.log, got.log, name); assertEquals(alone.rolls, got.rolls, name); assertEquals(alone.history, got.history, name); assertEquals(alone.cards, got.cards, name)
            assertTrue(got.log.size > 150 && got.rolls.size > 5 && got.shown.size > 100, "a whole match: ${got.log.size} lines, ${got.rolls.size} rolls, ${got.shown.size} captions")
        }
        assertEquals(mixed[0].log.size, mixed[1].log.size); assertTrue(mixed[0].log.zip(mixed[1].log).count { (x, y) -> x != y } > mixed[0].log.size / 2, "two languages")
        val (dice, lines) = mixed[1].log.partition { "\uD83C\uDFB2" in it }
        val said = lines + mixed[1].history + mixed[1].shown   // not the calculations: many of their modifiers have no Spanish yet, in any match (APP-230)
        assertEquals(emptyList(), said.distinct().map { it to SpanishText.englishWords(it) }.filter { it.second.isNotEmpty() }.take(12), "English for the Spanish reader")
        assertEquals(emptyList(), dice.map { it to SpanishText.rollWords(it) }.filter { it.second.isNotEmpty() }.take(12), "English roll words for the Spanish reader")
        val foreign = Regex("[áéíóúñ¿¡]|\\b(el|los|las|del|con|una|para|que)\\b")
        val own = mixed[0].let { it.log + it.history + it.shown + it.cards + it.rolls.flatMap(::texts) }.distinct().filter { l -> foreign.containsMatchIn(names.fold(l) { t, n -> if (n in t) t.replace(n, " ") else t }) }
        assertEquals(emptyList(), own.take(12), "Spanish for the English reader")
    }
    private val names = (data.models.values.map { it.name } + data.weapons.values.map { it.name } + data.rules.values.map { it.name }).filter { foreignLetters.containsMatchIn(it) }

    @Test fun `an English and a Spanish player each read the whole match in their own language`() = compare(7, 0, 1)

    @Tag("slow")
    @Test fun `no message of any warband's match holds both languages, and every eighth reads the same as in one`() {
        for (i in 1 until rosters.size step 2) if (i % 16 == 7) compare(300L + i, i, i + 1) else play(300L + i, i, i + 1, listOf(Lang.EN, Lang.ES))   // 7: with match 55, whose Hallucinations ask where to
    }

    @Test fun `a match resumed by the host is told to the other player in that player's language at once`() {
        val bots = listOf(Bot(23), Bot(24)); val stopped = CountDownLatch(1); var game: InteractiveSession? = null
        val m = match(23, rosters.take(2), langs = listOf(Lang.EN, Lang.ES), host = { game = it }) { c ->
            c.listener = { p -> if (p !== Prompt.Watching && p !== Prompt.Starting) { if (game!!.answered.size >= 40) stopped.countDown() else bots[c.humanSide].play(c, p, c.humanSide) } }
        }
        m.host.start(); assertTrue(stopped.await(60, TimeUnit.SECONDS))
        val was = (0..1).map { m.host.viewFor(it) }
        val again = assertNotNull(MatchRecord.decode(MatchRecord(m.host, m.papers).encode(), data)).session(data); end(m)
        val there = CountDownLatch(1); again.listener = { there.countDown() }; again.start(); assertTrue(there.await(60, TimeUnit.SECONDS))
        for (i in 0..1) { val v = again.viewFor(i); assertEquals(was[i].log, v.log); assertEquals(was[i].history, v.history); assertEquals(was[i].rolls, v.rolls); assertEquals(was[i].models.map { it.name }, v.models.map { it.name }) }
        assertTrue(was[0].log != was[1].log && was[1].log.any { "tiene la iniciativa" in it }, "${was[1].log.take(5)}")
        again.stopAndWait()
    }

    @Test fun `a question the game asks is read in one language`() {
        val m = ModelState(0, 0, 0, data.model("yeoman"), Pos(0, 0)); val (en, es) = listOf(Lang.EN, Lang.ES).map { l -> Tr.readAs(l) { Tr.t("prompt.draw") } }
        val both = Tr.forAll { Tr.t("prompt.draw") }
        fun ask(t: String) = listOf(Prompt.Choose(ChoiceCard(t, t, listOf(t, "x"), 0)), Prompt.ChooseCell(CellCard(m, t, t, listOf(Pos(1, 1)), Pos(1, 1), stayText = t)), Prompt.BlessedIcon(m, t), Prompt.SpendOnTest(m, t, 0, 1, emptyList()), Prompt.SpendBlessingOnRoll(m, t, 0, 1, emptyList()),
            Prompt.CastBlackHeart(m, t, 0, 1, emptyList()), Prompt.TaediumOperandi(m, t, 1, 0.5), Prompt.PaySin(m, t, 1, listOf(m)), Prompt.PuppetMove(m, m, 1, listOf(m.pos), m.pos, t), Prompt.SarcophagusMine(m, 1, 0, true, t),
            Prompt.MortalSuffering(m, m, t, 1), Prompt.MarkerTakes(m, t, 1, emptyList(), listOf(m), emptyList(), emptyList()), Prompt.MeatShield(m, m, m, t), Prompt.MercurialBlade(m, m, listOf(t)),
            Prompt.SpendOnAttack(m, m, 1, IncomingAttack("a", "w", emptyList(), 0, 12, false, emptyList(), emptyList(), false, Explanation(t, t, listOf(ExplainSection(t, listOf(ExplainLine(t, t)), t, bars = listOf(ExplainBar(t, 0.5, tc.engine.rules.Tone.GOOD))))))))
        assertEquals(ask(en), ask(both).map { it.told(Lang.EN) }); assertEquals(ask(es), ask(both).map { it.told(Lang.ES) }); assertTrue(en != es)
    }

    @Test fun `a text made for all is read in each language, also inside another text`() {
        val (plain, both) = Tr.with(Lang.EN) {
            fun line(who: String) = "  " + Tr.t("prompt.reaction", "v" to Names.rule("Bodyguard"), "plain" to who) + " / " + Tr.pct(0.583)
            val alone = listOf(Lang.EN, Lang.ES).map { l -> Tr.readAs(l) { line(Tr.t("prompt.draw")) } }
            alone to Tr.forAll { line(Tr.t("prompt.draw")) }
        }
        assertTrue(plain[0] != plain[1] && marks.all { it in both })
        assertEquals(plain, listOf(Lang.EN, Lang.ES).map { Tr.read(both, it) })
        // handed to a text of one language, it goes in as that language has it
        for ((i, l) in Lang.entries.withIndex()) assertEquals(Tr.readAs(l) { Tr.t("prompt.reaction", "v" to "x", "plain" to plain[i]) }, Tr.readAs(l) { Tr.t("prompt.reaction", "v" to "x", "plain" to both) })
        assertEquals("plain", Tr.forAll { Tr.each { "plain" } }, "the same in both: no marks"); assertEquals("as it is", Tr.read("as it is"))
    }

    private companion object { val foreignLetters = Regex("[áéíóúñ]") }
}
