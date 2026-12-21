package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tc.engine.i18n.Tr
import tc.engine.rules.GuideBlock
import tc.engine.rules.GuideSection
import tc.engine.rules.Quickstart

/** One block of a guide section: a paragraph, a bullet list, a lookup table, or a remark about this app. */
@Composable
private fun BlockView(b: GuideBlock) {
    when (b) {
        is GuideBlock.Para -> Text(b.text, color = P.bone, fontSize = 14.sp, lineHeight = 20.sp)
        is GuideBlock.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            b.items.forEach { item ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", color = P.brass, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(item, color = P.bone, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f))
                }
            }
        }
        is GuideBlock.Table -> Column(Modifier.fillMaxWidth().panel(false).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(b.title.uppercase(), color = P.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                b.header.forEachIndexed { i, h -> Text(h, color = P.ash, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = if (i == 0) Modifier.width(78.dp) else Modifier.weight(1f)) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
            b.rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                    r.forEachIndexed { i, c ->
                        Text(c, color = if (i == 0) P.gold else P.bone, fontSize = 13.sp, fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                            modifier = if (i == 0) Modifier.width(78.dp) else Modifier.weight(1f))
                    }
                }
            }
        }
        is GuideBlock.InApp -> Row(Modifier.fillMaxWidth().panel(false)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(P.blue))
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(Tr.t("ui.guide.inApp"), color = P.blue, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.em)
                Text(b.text, color = P.bone, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}

/** The Quickstart guide: a Section drop-down on top (APP-125), the chosen section below, previous/next at the foot. Used full-screen and as a dialog. */
@Composable
internal fun GuideBody(modifier: Modifier = Modifier, sections: List<GuideSection> = Quickstart.sections) {
    var idx by rememberSaveable { mutableIntStateOf(0) }
    val sec = sections[idx.coerceIn(0, sections.lastIndex)]
    Column(modifier) {
        // APP-125: the sections in a drop-down, not a sideways-scrolling chip row
        ChoiceBox(
            Tr.t("ui.guide.section"), sec.title, sections.mapIndexed { i, s -> Choice(i, s.title, selected = i == idx) }, { idx = it },
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("guide.section"),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("guide.text").padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(sec.title, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif)
            sec.blocks.forEach { BlockView(it) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(P.hair))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { idx-- }, enabled = idx > 0) { Text("< ${sections.getOrNull(idx - 1)?.title ?: ""}", maxLines = 1) }
            Spacer(Modifier.weight(1f))
            Text("${idx + 1} / ${sections.size}", color = P.ash, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { idx++ }, enabled = idx < sections.lastIndex) { Text("${sections.getOrNull(idx + 1)?.title ?: ""} >", maxLines = 1) }
        }
    }
}

/** The guide as a menu screen. */
@Composable
fun GuideScreen(onBack: () -> Unit) {
    ScreenFrame(Tr.t("ui.menu.guide"), onBack) {
        GuideBody(Modifier.weight(1f).fillMaxWidth())
    }
}

/** The guide over a running match, so a rule can be looked up without leaving the game. */
@Composable
internal fun GuideDialog(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(P.bg).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(Tr.t("ui.menu.guide"), style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif, modifier = Modifier.weight(1f).padding(start = 16.dp))
                TextButton(onClick = onClose) { Text(Tr.t("ui.close")) }
            }
            GuideBody(Modifier.weight(1f).fillMaxWidth())
        }
    }
}
