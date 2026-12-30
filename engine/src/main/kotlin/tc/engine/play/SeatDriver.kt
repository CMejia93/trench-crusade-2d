package tc.engine.play

import kotlin.concurrent.Volatile

/**
 * APP-161: one seat of a [session] that two people play on this device: what the screen shows while the player of side [humanSide] holds it. The view, the
 * prompt, the options and the answers are that seat's; animations and notes come turned to it as for a seat on another device ([InteractiveSession.Watcher]).
 * It follows the game while it has a [listener]; with none (nobody's table is on the screen) the game shows nothing and waits for nothing.
 * [shared]: both people look at this screen, so the end is told to both; false when the other one has a screen elsewhere (APP-108: the host of a match).
 */
class SeatDriver(val session: InteractiveSession, override val humanSide: Int, private val shared: Boolean = true) : GameDriver by session, InteractiveSession.Watcher {
    override val seat: Int get() = humanSide
    /** The other player saw the dice of the rolls made before this seat took the screen: they do not roll again. */
    private val settled = session.rollHistory().maxOfOrNull { it.id } ?: 0
    private val options = session.options(humanSide)

    /** The seat's own prompt; the end of a [shared] match is told to both at once ([InteractiveSession.sharedSummary]). */
    override val prompt: Prompt get() = if (shared && session.prompt is Prompt.GameOver) Prompt.GameOver(session.sharedSummary()) else session.promptFor(humanSide)
    override val view: ViewState get() = session.viewFor(humanSide).let { if (it.rollsSettled < settled) it.copy(rollsSettled = settled) else it }

    @Volatile override var listener: ((Prompt) -> Unit)? = null
        set(l) {
            val before = field
            field = l
            if (before == null && l != null) session.watch(this) else if (before != null && l == null) session.unwatch(this)
        }
    @Volatile override var fxListener: ((Fx, Prompt, ViewState) -> Unit)? = null
    @Volatile override var endListener: ((EndNote, Prompt, ViewState) -> Unit)? = null
    @Volatile override var diceListener: ((ViewState) -> Unit)? = null
    @Volatile override var lookListener: ((RollLook) -> Unit)? = null

    override fun asked() { listener?.invoke(prompt) }
    override fun fx(fx: Fx) { fxListener?.invoke(fx, prompt, view) ?: session.fxDone(fx.id, humanSide) }
    override fun ended(note: EndNote) { endListener?.invoke(note, prompt, view) ?: session.pauseDone(note.id, humanSide) }
    override fun look(look: RollLook) { lookListener?.invoke(look) ?: session.diceDone(humanSide) }
    override fun dice() { diceListener?.invoke(view) ?: session.diceDone(humanSide) }

    /** The seat at the screen gives up, not the side that set the match up. */
    override fun concede() = session.concede(humanSide)
    override fun undone(): GameDriver? = null
    override fun restarted(): GameDriver = SeatDriver(session.restarted(), humanSide, shared)
    override fun <R> query(ask: Ask<R>, done: (R) -> Unit) = done(ask.read(session.reply(ask.query, humanSide)))

    override var chargeWrapMode by options::chargeWrapMode
    override var askBloodOnTests by options::askBloodOnTests
    override var askEvade by options::askEvade
    override var askBloodFrenzy by options::askBloodFrenzy
    override var sufferingMode by options::sufferingMode
    override var perversionMode by options::perversionMode
    override var askBlessing by options::askBlessing
    override var blessNext by options::blessNext
    override var blackHeartNext by options::blackHeartNext
    override var silverNext by options::silverNext
    override var autoSuccess by options::autoSuccess
    override var pickDice by options::pickDice
}
