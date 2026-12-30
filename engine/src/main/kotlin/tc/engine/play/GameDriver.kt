package tc.engine.play

import tc.engine.data.GameData
import tc.engine.sim.Action
import tc.engine.sim.DeployChoice
import tc.engine.sim.GameState
import tc.engine.sim.InjurySpend
import tc.engine.sim.MarkerTake
import tc.engine.sim.ModelState
import tc.engine.sim.Pos
import tc.engine.sim.Pt
import tc.engine.sim.RollEvent
import tc.engine.sim.Scenario
import tc.engine.sim.Warband
import tc.engine.sim.WrapOption

/**
 * APP-106: what a screen needs of a game, wherever it runs: [InteractiveSession] plays it on this device, [tc.engine.play.net.RemoteSession] follows one
 * that another device (or a Web Worker) plays. [humanSide] is the seat in front of the screen. The listeners are called on a thread of the driver's own.
 */
interface GameDriver {
    val data: GameData
    val scenario: Scenario
    val humanSide: Int
    /** The two warbands, by side. */
    val warbands: List<Warband>
    /**
     * The table. Remote: a copy built from both open lists and kept up to date from the views, for what a screen draws (the board, the models, deeds,
     * costs); it has no dice, no seed and nothing the other side keeps secret, and its rules are never asked.
     */
    val state: GameState
    val prompt: Prompt
    val view: ViewState
    var listener: ((Prompt) -> Unit)?
    var fxListener: ((Fx, Prompt, ViewState) -> Unit)?
    var endListener: ((EndNote, Prompt, ViewState) -> Unit)?
    var diceListener: ((ViewState) -> Unit)?
    /** APP-253: a roll with no animation is about to be shown ([diceListener]) and the game waits for the camera to reach it; [skipDice] ends that wait. */
    var lookListener: ((RollLook) -> Unit)?
    val pausing: Boolean
    var paused: Boolean
    val running: Boolean
    fun start()
    fun stop()
    fun skipPause()
    fun skipDice()
    fun skipFx(fxId: Int)
    /** APP-285: this screen plays the animation [fxId] [extraMs] longer than its own time (its camera follows the shot, slowed, or APP-288 the dice waited for the camera): the game waits for it. [extraMs] is all of it, not what is added. Nothing once it no longer plays. */
    fun holdFx(fxId: Int, extraMs: Int)
    fun rollHistory(): List<RollEvent>
    /** Undo and Restart; null where they are not offered (a match over the network). */
    val canUndo: Boolean
    fun undone(): GameDriver?
    fun restarted(): GameDriver?
    /** APP-210: the player at this screen gives the match up; it ends with its result ([Prompt.GameOver]), unlike [stop]. */
    fun concede()
    /** APP-117: what the game is busy with before its first prompt, to show as a note over a table nobody can use (an Undo that replays elsewhere); null: nothing. */
    val busy: String? get() = null

    // this seat's options (SeatOptions)
    var chargeWrapMode: WrapMode
    var askBloodOnTests: Boolean
    var askEvade: Boolean
    var askBloodFrenzy: Boolean
    var sufferingMode: SufferingMode
    var perversionMode: SufferingMode
    var askBlessing: Boolean
    var blessNext: Int
    var blackHeartNext: Boolean
    var silverNext: Boolean
    /** APP-281, developer options of this seat ([SeatOptions]). */
    var autoSuccess: Boolean
    var pickDice: Boolean

    /** Asks the game about what the player is aiming or dragging ([Ask]); [done] gets the answer, at once or later on the driver's thread, or never when a later question took its place. */
    fun <R> query(ask: Ask<R>, done: (R) -> Unit)

    // ---------- answers from the UI ----------
    // APP-105: `seat` is the side that answers; an answer from a seat that is not asked is ignored
    /** Gives [a] (what the functions below pass) as the answer of [seat]. Never blocks; an answer the open prompt does not accept is ignored. */
    fun answer(a: Any, seat: Int = humanSide)
    /** [pt]: MOVE-2, an exact ¼" point inside cell [at] for the base (null: the cell's best spot). */
    fun deploy(model: ModelState, at: Pos, pt: Pt? = null, seat: Int = humanSide) = answer(DeployChoice.Place(model, at, pt), seat)
    /** SIM-25: puts one of your gun batteries down, its top-left cell on [at] (one of [Prompt.Deploy.batteryAnchors]). */
    fun deployBattery(at: Pos, seat: Int = humanSide) = answer(DeployChoice.PlaceBattery(at), seat)
    fun deployRest(seat: Int = humanSide) = answer(DeployChoice.Auto, seat)
    fun chooseModel(m: ModelState, seat: Int = humanSide) = answer(m, seat)
    fun act(a: Action, seat: Int = humanSide) = answer(a, seat)
    fun endActivation(seat: Int = humanSide) = answer(Action.End, seat)
    fun spendOnAttack(n: Int, seat: Int = humanSide) = answer(n, seat)
    fun spendOnInjury(s: InjurySpend, seat: Int = humanSide) = answer(s, seat)
    /** Answers a [Prompt.SpendOnTest]: how many of the model's Blood Markers to spend. */
    fun spendOnTest(n: Int, seat: Int = humanSide) = answer(n, seat)
    /** Answers a Blessing Marker prompt: how many to spend. */
    fun spendBlessing(n: Int, seat: Int = humanSide) = answer(n, seat)
    fun castBlackHeart(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.CastBloodMagic]: true pays 1 Sin Marker for +1 INJURY DICE on every Injury Roll of the attack. */
    fun castBloodMagic(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.MortalSuffering]: true takes the Sin Marker for the model, false places the Blood Marker on the enemy. */
    fun mortalSuffering(sin: Boolean, seat: Int = humanSide) = answer(sin, seat)
    /** Answers a [Prompt.Perversion]: true removes one of the model's Sin Markers, false places the Blood Marker. */
    fun perversion(removeSin: Boolean, seat: Int = humanSide) = answer(removeSin, seat)
    /** Answers a [Prompt.FillPockets]. */
    fun fillPockets(fill: Boolean, seat: Int = humanSide) = answer(fill, seat)
    /** Answers a [Prompt.ScourgeChoice]. */
    fun scourge(ignoreArmour: Boolean, seat: Int = humanSide) = answer(ignoreArmour, seat)
    /** Answers a [Prompt.TemptFate]: -1 less than 7, 0 exactly 7, 1 more than 7. */
    fun temptFate(bet: Int, seat: Int = humanSide) = answer(bet, seat)
    /** Answers a [Prompt.PettyNoble]: the Hell Knight that gains the Sin Marker. */
    fun pettyNoble(m: ModelState, seat: Int = humanSide) = answer(m, seat)
    /** Answers a [Prompt.FavourOfTheLord]: the model that gains the Blessing Marker, or null for none. */
    fun favourOfTheLord(m: ModelState?, seat: Int = humanSide) = answer(m ?: NO_FAVOUR, seat)
    /** Answers a [Prompt.MeatShield]: true lets the Wretched take the hit. */
    fun meatShield(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.BlessedIcon]: true uses the Icon or the Trinket. */
    fun blessedIcon(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.TaediumOperandi]. */
    fun taediumOperandi(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.MorpheanMind]: the id of the enemy to bar, or -1 to keep the Initiative. */
    fun morpheanMind(id: Int, seat: Int = humanSide) = answer(id, seat)
    /** Answers a [Prompt.Unsummon]. */
    fun unsummon(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.MercurialBlade]: the index of the keyword to borrow, or -1 for none. */
    fun mercurialBlade(i: Int, seat: Int = humanSide) = answer(i, seat)
    /** Answers a [Prompt.PainEngine]: true tortures a Wretched on the Altar. */
    fun painEngine(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.BreakOnWheel]: the id of the model to break on the wheel, or null for none. */
    fun breakOnWheel(id: Int?, seat: Int = humanSide) = answer(id ?: -1, seat)
    /** Answers a [Prompt.RainingBloodTargets] or a [Prompt.RendDice]: model ids (for Rend the World, in the dice's order). */
    fun chooseIds(ids: List<Int>, seat: Int = humanSide) = answer(ids.toList(), seat)
    /** Answers a [Prompt.MarkerTakes]: the markers to take (an empty list takes none). */
    fun markerTakes(takes: List<MarkerTake>, seat: Int = humanSide) = answer(takes.toList(), seat)
    /** Answers a [Prompt.EvadeChoice]. */
    fun evade(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.PuppetMove] with one of its cells, or the target's own cell to leave it. */
    fun puppetMove(p: Pos, seat: Int = humanSide) = answer(p, seat)
    /** Answers a [Prompt.SelfSacrifice]. */
    fun selfSacrifice(n: Int, seat: Int = humanSide) = answer(n, seat)
    /** Answers a [Prompt.LeaveMine]: true leaves the mine. */
    fun leaveMine(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.DefuseMine]: true halts and tries to defuse it. */
    fun defuseMine(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.SarcophagusMine]. */
    fun triggerMine(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.Choose]. */
    fun choose(i: Int, seat: Int = humanSide) = answer(i, seat)
    /** Answers a [Prompt.PickDice]: its thrown dice, in order, changed or not. */
    fun pickDice(dice: List<Int>, seat: Int = humanSide) = answer(dice, seat)
    /** Answers a [Prompt.ChooseCell]. */
    fun chooseCell(p: Pos, seat: Int = humanSide) = answer(p, seat)
    /** Answers a [Prompt.PickForce]: the place of the half taken in its card, and the ids of the models that play. */
    fun pickForce(half: Int, ids: Collection<Int>, seat: Int = humanSide) = answer(listOf(half) + ids, seat)
    /** Answers a [Prompt.FaithfulFollowers]: true Activates the Ammo Monk (or the other member of the Fireteam) too. */
    fun faithfulFollowers(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.BloodFrenzy]: true invokes it now, false keeps it for later. */
    fun bloodFrenzy(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.EvadeWhere] with one of its cells. */
    fun evadeTo(p: Pos, seat: Int = humanSide) = answer(p, seat)
    /** Answers a [Prompt.RapidRedeploy]. */
    fun rapidRedeploy(yes: Boolean, seat: Int = humanSide) = answer(yes, seat)
    /** Answers a [Prompt.DeployAltar] with the top-left cell of the Altar. */
    fun deployAltar(at: Pos, seat: Int = humanSide) = answer(at, seat)
    /** Answers a [Prompt.WrackWithPain]: INJURY DICE added (0 to 3) and Blood Markers spent for further INJURY DICE. */
    fun wrack(dice: Int, blood: Int, seat: Int = humanSide) = answer(dice to blood, seat)
    /** Answers a [Prompt.PaySin]: Sin Markers taken from each model, by model id (amounts add up to the cost). */
    fun paySin(take: Map<Int, Int>, seat: Int = humanSide) = answer(SinPayment(take), seat)
    /** Answers a [Prompt.PaySin]: let the game take them from the models holding most. */
    fun paySinAuto(seat: Int = humanSide) = answer(AutoSin, seat)
    /** Answers a [Prompt.GoFirst]: true makes the first Activation of the turn, false lets the opponent make it. */
    fun goFirst(first: Boolean, seat: Int = humanSide) = answer(first, seat)
    /** Answers a [Prompt.StrayShot]: the model of yours that takes the shot. */
    fun strayShot(m: ModelState, seat: Int = humanSide) = answer(m, seat)
    /** Answers a [Prompt.AutomaticTarget]: the enemy the next shot goes at. */
    fun automaticTarget(m: ModelState, seat: Int = humanSide) = answer(m, seat)
    /** Answers a [Prompt.SoundRetreat]: true flees (the game is lost), false becomes Shaken. */
    fun soundRetreat(flee: Boolean, seat: Int = humanSide) = answer(flee, seat)
    /** Answers a [Prompt.ChargeWrap]: finish the charge on this option's cell. */
    fun chargeWrap(o: WrapOption, seat: Int = humanSide) = answer(WrapChoice(o.to), seat)
    /** Answers a [Prompt.ChargeWrap]: stop at the first contact. */
    fun stayPut(seat: Int = humanSide) = answer(NoWrap, seat)
}
