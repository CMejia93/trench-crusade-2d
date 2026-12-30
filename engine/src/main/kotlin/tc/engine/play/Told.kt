package tc.engine.play

import tc.engine.i18n.Lang
import tc.engine.i18n.Tr
import tc.engine.rules.Explanation
import tc.engine.sim.Motion
import tc.engine.sim.RollEvent

// APP-172: what the game of two people keeps or shows once for both, as the player who reads [Lang] sees it. The game makes these texts in every
// language ([Tr.forAll]); nothing leaves an [InteractiveSession] before one of these has taken out the seat's own.

private fun Explanation.told(l: Lang) = Explanation(Tr.read(title, l), Tr.read(headline, l), sections.map { s ->
    s.copy(title = Tr.read(s.title, l), result = s.result?.let { Tr.read(it, l) }, bars = s.bars.map { it.copy(label = Tr.read(it.label, l)) },
        lines = s.lines.map { it.copy(label = Tr.read(it.label, l), source = Tr.read(it.source, l)) })
})

/** Its title and outcome are ids, worded where they are shown, but may name a cause in words ("INJURY - Yoke Fiend (falls 4")"). */
internal fun RollEvent.told(l: Lang): RollEvent = copy(title = Tr.read(title, l), outcome = Tr.read(outcome, l), explain = explain?.told(l))

internal fun HistoryEntry.told(l: Lang): HistoryEntry = copy(text = Tr.read(text, l), weapon = Tr.read(weapon, l))

internal fun Fx.told(l: Lang): Fx = copy(text = Tr.read(text, l), motion = motion.let { if (it is Motion.Special) it.copy(label = Tr.read(it.label, l)) else it })

internal fun EndNote.told(l: Lang): EndNote = copy(name = Tr.read(name, l), text = Tr.read(text, l), end = end.copy(detail = end.detail?.let { Tr.read(it, l) }))

/**
 * The prompts that hold a text of the game's own, or the title of a roll (`what`), which may name its cause in words; the others hold ids and names, or
 * are made in the language of the seat they ask.
 */
internal fun Prompt.told(l: Lang): Prompt = when (this) {
    is Prompt.PickDice -> copy(title = Tr.read(title, l))
    is Prompt.Choose -> Prompt.Choose(card.copy(title = Tr.read(card.title, l), text = Tr.read(card.text, l), options = card.options.map { Tr.read(it, l) }))
    is Prompt.ChooseCell -> Prompt.ChooseCell(card.copy(title = Tr.read(card.title, l), text = Tr.read(card.text, l), stayText = Tr.read(card.stayText, l)))
    is Prompt.SpendOnAttack -> copy(incoming = incoming?.let { it.copy(explain = it.explain.told(l)) })   // from the attack the game is resolving
    is Prompt.BlessedIcon -> copy(what = Tr.read(what, l))
    is Prompt.SpendOnTest -> copy(what = Tr.read(what, l))
    is Prompt.SpendBlessingOnRoll -> copy(what = Tr.read(what, l))
    is Prompt.CastBlackHeart -> copy(what = Tr.read(what, l))
    is Prompt.TaediumOperandi -> copy(what = Tr.read(what, l))
    is Prompt.PaySin -> copy(what = Tr.read(what, l))
    is Prompt.PuppetMove -> copy(what = Tr.read(what, l))
    is Prompt.SarcophagusMine -> copy(what = Tr.read(what, l))
    is Prompt.MortalSuffering -> copy(rule = Tr.read(rule, l))
    is Prompt.MarkerTakes -> copy(spell = Tr.read(spell, l))
    is Prompt.MeatShield -> copy(rule = Tr.read(rule, l))
    is Prompt.MercurialBlade -> copy(options = options.map { Tr.read(it, l) })
    else -> this
}
