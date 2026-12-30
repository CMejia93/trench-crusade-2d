package tc.engine.play

import tc.engine.sim.ModelState
import tc.engine.platform.Math

/**
 * APP-98 (docs/plans/2026-12-17-app-97-camera-behaviour.md): the model the camera goes to when the player is asked something: one that can activate
 * when the turn passes to them, or the one a decision is about. Pure, so it is tested without a screen; the app glides there with
 * [CameraDirector.forPrompt].
 */
object CameraFocus {
    /**
     * The id of the model [prompt] is about; null when it is about none, or for [Prompt.PickAction], to whose model the
     * camera goes only as its Activation starts ([starts]). For [Prompt.PickModel] the candidate nearest ([fromX], [fromY]), where the camera looks now, in inches.
     * The `when` has no `else`, so a new prompt does not compile until it says here which model it is about.
     */
    fun focusOf(prompt: Prompt, view: ViewState, fromX: Double, fromY: Double): Int? {
        fun nearest(ms: List<ModelState>): Int? = ms.mapNotNull { m -> view.models.firstOrNull { it.id == m.id && it.alive && it.pos.x >= 0 } }
            .minByOrNull { Math.hypot(it.atX - fromX, it.atY - fromY) }?.id
        val id = when (prompt) {
            Prompt.Starting, Prompt.Watching, is Prompt.Deploy, is Prompt.PickAction, is Prompt.Choose, is Prompt.PickForce, is Prompt.BreakOnWheel, is Prompt.RapidRedeploy,
            is Prompt.DeployAltar, is Prompt.GoFirst, is Prompt.SoundRetreat, is Prompt.GameOver, is Prompt.Failed -> null
            is Prompt.PickModel -> nearest(prompt.candidates)
            is Prompt.PettyNoble -> nearest(prompt.tied)
            is Prompt.FavourOfTheLord -> nearest(prompt.options)
            is Prompt.MorpheanMind -> nearest(prompt.enemies)
            is Prompt.PuppetMove -> prompt.target.id
            is Prompt.SarcophagusMine -> prompt.bearer.id
            is Prompt.SelfSacrifice -> prompt.target.id
            is Prompt.LeaveMine -> prompt.hag.id
            is Prompt.DefuseMine -> prompt.engineer.id
            is Prompt.FaithfulFollowers -> prompt.monk.id
            is Prompt.ChooseCell -> prompt.card.m.id
            is Prompt.PickDice -> prompt.actorId
            is Prompt.SpendOnAttack -> prompt.target.id
            is Prompt.SpendOnTest -> prompt.model.id
            is Prompt.SpendOnInjury -> prompt.target.id
            is Prompt.SpendBlessingOnRoll -> prompt.model.id
            is Prompt.SpendBlessingOnInjury -> prompt.target.id
            is Prompt.MortalSuffering -> prompt.target.id
            is Prompt.Perversion -> prompt.target.id
            is Prompt.FillPockets -> prompt.target.id
            is Prompt.ScourgeChoice -> prompt.target.id
            is Prompt.TemptFate -> prompt.target.id
            is Prompt.PainEngine -> prompt.carrier.id
            is Prompt.RainingBloodTargets -> prompt.caster.id
            is Prompt.MarkerTakes -> prompt.caster.id
            is Prompt.RendDice -> prompt.caster.id
            is Prompt.EvadeChoice -> prompt.target.id
            is Prompt.BloodFrenzy -> prompt.model.id
            is Prompt.EvadeWhere -> prompt.target.id
            is Prompt.WrackWithPain -> prompt.victim.id
            is Prompt.MeatShield -> prompt.target.id
            is Prompt.BlessedIcon -> prompt.model.id
            is Prompt.MercurialBlade -> prompt.target.id
            is Prompt.TaediumOperandi -> prompt.model.id
            is Prompt.Unsummon -> prompt.model.id
            is Prompt.CastBlackHeart -> prompt.model.id
            is Prompt.CastBloodMagic -> prompt.target.id
            is Prompt.PaySin -> prompt.caster.id
            is Prompt.ChargeWrap -> prompt.model.id
            is Prompt.StrayShot -> prompt.original.id
            is Prompt.AutomaticTarget -> prompt.suggested.id
        }
        return id?.takeIf { i -> view.models.any { it.id == i && it.pos.x >= 0 } }
    }

    /**
     * APP-253: whether the camera goes to the model of a [Prompt.PickAction]: once as its Activation starts ([now], its number and its model, is not the
     * [last] one), so it is free from then on (APP-237); not when it stands on that model already ([locked]: the unit you had selected).
     */
    fun starts(now: Pair<Int, Int>, last: Pair<Int, Int>?, locked: Int?): Boolean = now != last && now.second != locked

    /**
     * Whether the camera goes to [prompt]'s model: a decision of another kind than the [last] question asked, or the choice of a model to activate
     * once the turn has passed to the player ([turnPassed]); never again for the same kind, so it does not move at every click.
     */
    fun moves(prompt: Prompt, last: Prompt?, turnPassed: Boolean): Boolean =
        if (prompt is Prompt.PickModel) turnPassed else last == null || prompt::class != last::class
}
