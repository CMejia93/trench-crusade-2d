package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Prompt

/**
 * APP-139 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): where the tactical HUD answers each choice, now that it has no game
 * panel. [BAR]: your Activation's choices, the action bar (its Attack, Charge and Act choose a target in the row that takes its place, [HudTargetRow]); [BOARD]: picking a model, a tap on
 * the map and the bar's ▶ Activate; [SHEET]: the prompt sheet, at the bottom or (landscape) the left (the map beside it still takes taps: a cell to deploy on, a model to
 * pay Sin Markers); [ROW]: the deployment row at the bottom, a column at the left in landscape (APP-96: the models to place, dragged onto the table); [TARGETS]: the target row
 * (APP-182), for the questions that ask only for a target; [NONE]: nothing to answer
 * (the game is starting, or the opponent plays).
 */
internal enum class HudRoute { NONE, BAR, BOARD, SHEET, ROW, TARGETS }

/**
 * APP-139: the route of every prompt, an exhaustive `when` with no `else`, so a new prompt does not compile until it has one: a choice the
 * HUD cannot answer would lock the game. Every prompt the game panel alone answered (Game Over, a game stopped by an error) is [HudRoute.SHEET].
 */
internal fun hudRoute(p: Prompt): HudRoute = when (p) {
    Prompt.Starting, Prompt.Watching -> HudRoute.NONE
    is Prompt.PickAction -> HudRoute.BAR
    is Prompt.PickModel -> HudRoute.BOARD
    is Prompt.Deploy -> HudRoute.ROW
    is Prompt.StrayShot, is Prompt.AutomaticTarget -> HudRoute.TARGETS
    is Prompt.PuppetMove, is Prompt.SarcophagusMine, is Prompt.SelfSacrifice, is Prompt.LeaveMine, is Prompt.DefuseMine, is Prompt.FaithfulFollowers,
    is Prompt.Choose, is Prompt.PickDice, is Prompt.PickForce, is Prompt.ChooseCell, is Prompt.SpendOnAttack, is Prompt.SpendOnTest, is Prompt.SpendOnInjury, is Prompt.SpendBlessingOnRoll,
    is Prompt.SpendBlessingOnInjury, is Prompt.MortalSuffering, is Prompt.Perversion, is Prompt.FillPockets, is Prompt.ScourgeChoice, is Prompt.TemptFate,
    is Prompt.PainEngine, is Prompt.BreakOnWheel, is Prompt.RainingBloodTargets, is Prompt.RendDice, is Prompt.MarkerTakes, is Prompt.EvadeChoice, is Prompt.BloodFrenzy,
    is Prompt.EvadeWhere, is Prompt.RapidRedeploy, is Prompt.DeployAltar, is Prompt.WrackWithPain, is Prompt.PettyNoble, is Prompt.FavourOfTheLord,
    is Prompt.MeatShield, is Prompt.BlessedIcon, is Prompt.MercurialBlade, is Prompt.TaediumOperandi, is Prompt.MorpheanMind, is Prompt.Unsummon,
    is Prompt.CastBlackHeart, is Prompt.CastBloodMagic, is Prompt.PaySin, is Prompt.ChargeWrap, is Prompt.GoFirst, is Prompt.SoundRetreat,
    is Prompt.GameOver, is Prompt.Failed -> HudRoute.SHEET
}

/** APP-28 H4: the prompts that open in the prompt sheet ([hudRoute] is [HudRoute.SHEET]; since APP-139 Game Over and a failed game too). */
internal fun Prompt.inSheet(): Boolean = hudRoute(this) == HudRoute.SHEET

/**
 * APP-28 H4 (docs/plans/2026-12-12-contextual-unit-hud.md): the prompt sheet, over one edge of the map, so the models a question is about stay
 * in view and the rest of the map still takes taps (a cell to deploy on, a model to pay Sin Markers). It hosts the game panel's own choice list
 * ([body]) and its line and button ([footer]), so no prompt is written twice. ▾ folds it away ("Your choice" in the top row brings it back).
 * APP-139: no ☰ any more (the HUD has no game panel); the spell sheet uses the same frame with its own [title]. APP-180, APP-184: in
 * landscape both are a tall column at the left.
 */
@Composable
internal fun HudPromptSheet(onFold: () -> Unit, modifier: Modifier, title: String = Tr.t("ui.hud.choice"), body: @Composable () -> Unit, footer: @Composable () -> Unit) {
    val shape = RoundedCornerShape(6.dp)
    Column(modifier.clip(shape).background(P.iron.copy(alpha = 0.97f), shape).border(1.dp, P.gold, shape)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            MapButton("▾", onClick = onFold)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { body() }
        footer()
    }
}
