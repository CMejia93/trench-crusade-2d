package tc.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr
import tc.engine.play.Prompt

/**
 * APP-139 (docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md): where the tactical HUD answers each choice, now that it has no game
 * panel. [BAR]: your Activation's choices, the action bar (its Attack, Charge and Act choose a target in the row that takes its place, [HudTargetRow]); [BOARD]: picking a model, a tap on
 * the map and the bar's ▶ Activate; [SHEET]: the question, at the top or (landscape) the left (the map beside it still takes taps: a cell to deploy on, a model to
 * pay Sin Markers); [ROW]: the units to deploy, at the bottom or (landscape) the right (APP-96: the models to place, dragged onto the table); [TARGETS]: the target row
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
 * APP-28 H4 (docs/plans/2026-12-12-contextual-unit-hud.md): the question, on the information's side (APP-284), so the models it is about stay
 * in view and the rest of the map still takes taps (a cell to deploy on, a model to pay Sin Markers). It hosts the game panel's own choice list
 * ([body]) and its line and button ([footer]), so no prompt is written twice. ▾ folds it away ("Your choice" in the bottom row brings it back).
 * As high as its choices need; a longer list scrolls. [modifier] frames it.
 */
@Composable
internal fun HudPromptSheet(onFold: () -> Unit, modifier: Modifier, title: Pair<String, androidx.compose.ui.graphics.Color>, body: @Composable () -> Unit, footer: @Composable () -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title.first, color = if (title.second == P.ash) P.gold else title.second, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            SmallButton("▾", "prompt.fold", Modifier.size(34.dp, 24.dp), Tr.t("ui.hud.fold"), up = 8.dp, down = 8.dp, side = 4.dp, onClick = onFold)
        }
        // small enough for a side panel in landscape, and for few lines in portrait
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.copy(fontSize = 12.sp, lineHeight = 15.sp, letterSpacing = 0.sp)) {
            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { body() }
            footer()
        }
    }
}
