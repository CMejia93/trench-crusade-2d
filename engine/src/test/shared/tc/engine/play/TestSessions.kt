package tc.engine.play

import tc.engine.sim.InjurySpend

/**
 * TEST-2: a session for tests never holds the game thread after an Activation ends. [InteractiveSession.endPauseMs] (1 s by
 * default, APP-3) is not turned off by `pace = 0`, so a whole game of 40-80 Activations spent most of its time waiting.
 * Every session test uses this, except `ActivationEndSessionTest`, which tests the pause itself.
 */
fun InteractiveSession.noPause(): InteractiveSession = apply { endPauseMs = 0; aiBeatMs = 0 }

/** Answers [p] the way a player who takes every suggestion would (no markers spent, the card's suggested pick); prompts not listed are left open. */
fun GameDriver.answerSuggested(p: Prompt, seat: Int = humanSide) {
    val s = this
    when (p) {
        is Prompt.SpendOnTest -> s.spendOnTest(0, seat)
        is Prompt.SpendOnAttack -> s.spendOnAttack(0, seat)
        is Prompt.SpendOnInjury -> s.spendOnInjury(InjurySpend.NONE, seat)
        is Prompt.SpendBlessingOnRoll, is Prompt.SpendBlessingOnInjury -> s.spendBlessing(0, seat)
        is Prompt.CastBlackHeart -> s.castBlackHeart(false, seat)
        is Prompt.CastBloodMagic -> s.castBloodMagic(false, seat)
        is Prompt.MortalSuffering -> s.mortalSuffering(true, seat)
        is Prompt.Perversion -> s.perversion(true, seat)
        is Prompt.FillPockets -> s.fillPockets(false, seat)
        is Prompt.ScourgeChoice -> s.scourge(false, seat)
        is Prompt.TemptFate -> s.temptFate(1, seat)
        is Prompt.PainEngine -> s.painEngine(true, seat)
        is Prompt.BreakOnWheel -> s.breakOnWheel(null, seat)
        is Prompt.EvadeChoice -> s.evade(p.suggested, seat)
        is Prompt.EvadeWhere -> s.evadeTo(p.suggested, seat)
        is Prompt.RainingBloodTargets -> s.chooseIds(p.suggested, seat)
        is Prompt.RendDice -> s.chooseIds(p.suggested, seat)
        is Prompt.MarkerTakes -> s.markerTakes(p.suggested, seat)
        is Prompt.RapidRedeploy -> s.rapidRedeploy(false, seat)
        is Prompt.BloodFrenzy -> s.bloodFrenzy(true, seat)
        is Prompt.FaithfulFollowers -> s.faithfulFollowers(true, seat)
        is Prompt.PuppetMove -> s.puppetMove(p.suggested, seat)
        is Prompt.SarcophagusMine -> s.triggerMine(p.suggested, seat)
        is Prompt.SelfSacrifice -> s.selfSacrifice(p.suggested, seat)
        is Prompt.LeaveMine -> s.leaveMine(p.suggested, seat)
        is Prompt.DefuseMine -> s.defuseMine(p.suggested, seat)
        is Prompt.Choose -> s.choose(p.card.suggested, seat)
        is Prompt.ChooseCell -> s.chooseCell(p.card.suggested, seat)
        is Prompt.PickDice -> s.pickDice(p.rolled, seat)
        is Prompt.PickForce -> s.pickForce(p.card.suggested, p.card.halves[p.card.suggested].suggested, seat)
        is Prompt.PettyNoble -> s.pettyNoble(p.tied.first(), seat)
        is Prompt.FavourOfTheLord -> s.favourOfTheLord(p.options.first(), seat)
        is Prompt.MeatShield -> s.meatShield(true, seat)
        is Prompt.BlessedIcon -> s.blessedIcon(true, seat)
        is Prompt.MercurialBlade -> s.mercurialBlade(0, seat)
        is Prompt.TaediumOperandi -> s.taediumOperandi(false, seat)
        is Prompt.MorpheanMind -> s.morpheanMind(-1, seat)
        is Prompt.Unsummon -> s.unsummon(false, seat)
        is Prompt.DeployAltar -> s.deployAltar(p.anchors.first(), seat)
        is Prompt.WrackWithPain -> s.wrack(0, 0, seat)
        is Prompt.GoFirst -> s.goFirst(true, seat)
        is Prompt.StrayShot -> s.strayShot(p.options.first(), seat)
        is Prompt.AutomaticTarget -> s.automaticTarget(p.suggested, seat)
        is Prompt.SoundRetreat -> s.soundRetreat(false, seat)
        is Prompt.PaySin -> s.paySinAuto(seat)
        is Prompt.ChargeWrap -> s.stayPut(seat)
        else -> {}
    }
}
