package tc.engine.play

import tc.engine.sim.InjurySpend

/**
 * TEST-2: a session for tests never holds the game thread after an Activation ends. [InteractiveSession.endPauseMs] (1 s by
 * default, APP-3) is not turned off by `pace = 0`, so a whole game of 40-80 Activations spent most of its time waiting.
 * Every session test uses this, except `ActivationEndSessionTest`, which tests the pause itself.
 */
fun InteractiveSession.noPause(): InteractiveSession = apply { endPauseMs = 0 }

/** Answers [p] the way a player who takes every suggestion would (no markers spent, the card's suggested pick); prompts not listed are left open. */
fun InteractiveSession.answerSuggested(p: Prompt) {
    val s = this
    when (p) {
        is Prompt.SpendOnTest -> s.spendOnTest(0)
        is Prompt.SpendOnAttack -> s.spendOnAttack(0)
        is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE)
        is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0)
        is Prompt.CastBlackHeart -> s.castBlackHeart(false)
        is Prompt.MortalSuffering -> s.mortalSuffering(true)
        is Prompt.Perversion -> s.perversion(true)
        is Prompt.FillPockets -> s.fillPockets(false)
        is Prompt.ScourgeChoice -> s.scourge(false)
        is Prompt.TemptFate -> s.temptFate(1)
        is Prompt.PainEngine -> s.painEngine(true)
        is Prompt.BreakOnWheel -> s.breakOnWheel(null)
        is Prompt.EvadeChoice -> s.evade(p.suggested)
        is Prompt.EvadeWhere -> s.evadeTo(p.suggested)
        is Prompt.RainingBloodTargets -> s.chooseIds(p.suggested)
        is Prompt.RendDice -> s.chooseIds(p.suggested)
        is Prompt.MarkerTakes -> s.markerTakes(p.suggested)
        is Prompt.RapidRedeploy -> s.rapidRedeploy(false)
        is Prompt.BloodFrenzy -> s.bloodFrenzy(true)
        is Prompt.FaithfulFollowers -> s.faithfulFollowers(true)
        is Prompt.PuppetMove -> s.puppetMove(p.suggested)
        is Prompt.SarcophagusMine -> s.triggerMine(p.suggested)
        is Prompt.SelfSacrifice -> s.selfSacrifice(p.suggested)
        is Prompt.LeaveMine -> s.leaveMine(p.suggested)
        is Prompt.DefuseMine -> s.defuseMine(p.suggested)
        is Prompt.Choose -> s.choose(p.card.suggested)
        is Prompt.ChooseCell -> s.chooseCell(p.card.suggested)
        is Prompt.PettyNoble -> s.pettyNoble(p.tied.first())
        is Prompt.FavourOfTheLord -> s.favourOfTheLord(p.options.first())
        is Prompt.MeatShield -> s.meatShield(true)
        is Prompt.BlessedIcon -> s.blessedIcon(true)
        is Prompt.MercurialBlade -> s.mercurialBlade(0)
        is Prompt.TaediumOperandi -> s.taediumOperandi(false)
        is Prompt.MorpheanMind -> s.morpheanMind(-1)
        is Prompt.Unsummon -> s.unsummon(false)
        is Prompt.DeployAltar -> s.deployAltar(p.anchors.first())
        is Prompt.WrackWithPain -> s.wrack(0, 0)
        is Prompt.GoFirst -> s.goFirst(true)
        is Prompt.StrayShot -> s.strayShot(p.options.first())
        is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested)
        is Prompt.SoundRetreat -> s.soundRetreat(false)
        is Prompt.PaySin -> s.paySinAuto()
        is Prompt.ChargeWrap -> s.stayPut()
        else -> {}
    }
}
