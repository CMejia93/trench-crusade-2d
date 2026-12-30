package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import tc.engine.dice.Keep
import tc.engine.dice.Pool
import tc.engine.dice.RollKind
import tc.engine.i18n.Tr
import tc.engine.play.GameDriver
import tc.engine.play.Prompt
import tc.engine.sim.RollText

/** APP-281: which of [dice] count, when [keep] of them are kept by [mode]. */
internal fun keptDice(dice: List<Int>, keep: Int, mode: Keep): List<Boolean> {
    if (mode == Keep.ALL || keep >= dice.size) return List(dice.size) { true }
    val order = dice.indices.sortedBy { dice[it] }
    val dropped = if (mode == Keep.HIGHEST) order.take(dice.size - keep) else order.takeLast(dice.size - keep)
    return List(dice.size) { it !in dropped }
}

/** APP-281: thrown dice for which the roll of [p] adds up to [sum]; null when the dice set aside as a 6 make that impossible. */
internal fun diceFor(p: Prompt.PickDice, sum: Int): List<Int>? {
    val dice = IntArray(p.rolled.size)
    fun search(i: Int, from: Int): Boolean {
        if (i == dice.size) return Pool.keepSum(IntArray(p.sixes) { 6 } + dice, p.keep, p.mode) == sum
        for (face in from..6) { dice[i] = face; if (search(i + 1, face)) return true }
        return false
    }
    return if (search(0, 1)) dice.toList() else null
}

/** APP-281, developer option: the dice of a roll as they fell; tap other faces to change them, then ✔. */
@Composable
internal fun PickDiceSheet(s: GameDriver, p: Prompt.PickDice, stale: () -> Boolean) {
    val chosen = remember(p) { mutableStateListOf<Int>().also { it.addAll(p.rolled) } }
    val all = List(p.sixes) { 6 } + chosen
    val kept = keptDice(all, p.keep, p.mode)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val kind = Tr.t(when (p.kind) { RollKind.SUCCESS -> "ui.dev.dice.successRoll"; RollKind.INJURY -> "ui.dev.dice.injury"; RollKind.D6 -> "ui.dev.dice.d6" })
        Text(kind.uppercase(), color = P.ash, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.06.em)
        if (p.title.isNotEmpty()) Text(RollText.title(p.title), color = P.bone, fontWeight = FontWeight.Bold, fontFamily = serifFont)
        all.forEachIndexed { i, value ->
            val fixed = i < p.sixes
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (face in if (fixed) 6..6 else 1..6) Box(
                    Modifier.testTag("dice.$i.$face").clickable(enabled = !fixed) { chosen[i - p.sixes] = face }.padding(2.dp),
                ) { DieIcon(face, 30.dp, ring = if (face == value) P.gold else null, faded = face != value || !kept[i]) }
            }
        }
        // ✔ beside the total: in landscape the sheet is low, and it must not be the line to scroll for
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Tr.t("ui.dev.dice.sum", "n" to Pool.keepSum(all.toIntArray(), p.keep, p.mode)), color = P.bone, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).testTag("dice.sum"))
            TacticalButton("✔", {
                if (!stale()) {
                    s.pickDice(chosen.toList())
                    // the next question may be this same one (the same dice for the same roll): it starts from the dice as they fell
                    chosen.clear(); chosen.addAll(p.rolled)
                }
            }, Modifier.width(72.dp).testTag("dice.ok"))
        }
        if (p.kind == RollKind.SUCCESS) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((tag, sum) in listOf("failure" to 2, "success" to 7, "critical" to 12)) {
                val dice = remember(p) { diceFor(p, sum) }
                TacticalButton(Tr.t("ui.dev.dice.$tag"), { dice?.forEachIndexed { i, d -> chosen[i] = d } }, Modifier.weight(1f).testTag("dice.$tag"), filled = false, enabled = dice != null)
            }
        }
    }
}
