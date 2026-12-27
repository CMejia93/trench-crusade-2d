package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.i18n.Tr

/** APP-211: the saved matches and, APP-249, the autosaves, newest first: a tap goes on with one, 🗑 asks and deletes it. A new [version] reads the list again. */
@Composable
internal fun SavesScreen(version: Int, onBack: () -> Unit, onLoad: (Listed) -> Unit) {
    val device = rememberDevice()
    var refresh by remember { mutableIntStateOf(0) }
    val saved = remember(refresh, version) { MatchStore.listed(device) }
    var deleting by remember { mutableStateOf<Listed?>(null) }
    ScreenFrame(Tr.t("ui.menu.load"), onBack) {
        if (saved.isEmpty()) Text(Tr.t("ui.menu.load.none"), color = P.ash, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyVerticalGrid(
            GridCells.Adaptive(300.dp), Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).testTag("saves.list"), contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { items(saved, key = { "${it.set}.${it.m.id}" }) { l -> SavedCard(l, { onLoad(l) }) { deleting = l } } }
    }
    deleting?.let { l ->
        val rows = MenuModel.loadOf(l.m)
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(Tr.t("ui.saves.delete.title")) },
            text = { Text(listOf(rows.match, rows.mine, rows.theirs).joinToString("\n"), color = P.ash) },
            confirmButton = { TextButton(onClick = { MatchStore.delete(device, l.m.id, l.set); deleting = null; refresh++ }, modifier = Modifier.testTag("saves.confirm")) { Text(Tr.t("ui.delete"), color = P.crimson) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(Tr.t("ui.keep")) } },
            containerColor = P.slate,
        )
    }
}

@Composable
private fun SavedCard(l: Listed, onLoad: () -> Unit, onDelete: () -> Unit) {
    val m = l.m
    val rows = MenuModel.loadOf(m)
    Row(
        Modifier.fillMaxWidth().panel().clickable(role = Role.Button, onClickLabel = Tr.t("ui.menu.load.desc"), onClick = onLoad).padding(8.dp).testTag("saves.card"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            for (name in listOf(rows.mine, rows.theirs)) Text(name, color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(rows.match, color = P.brass, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.score.size == 2) Text(Tr.t("ui.saves.score", "a" to m.score[0], "b" to m.score[1]), color = P.ash, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (l.set == SaveSet.AUTO) Tr.t("ui.saves.auto") + " · " else "") + dateText(m.at), color = P.ash, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.refused) Text(Tr.t("ui.saves.refused"), color = P.crimson, fontSize = 12.sp)
        }
        val delete = Tr.t("ui.saves.delete.desc")
        Box(Modifier.testTag("saves.delete").semantics { contentDescription = delete }) { IconBtn("🗑", onDelete, size = 48) }
    }
}

/** Over the whole screen while a saved match is played again; ✕ and Back give it up. */
@Composable
internal fun LoadingMatch(onStop: () -> Unit) {
    BackHandler(onBack = onStop)
    Box(Modifier.fillMaxSize().background(P.bg.copy(alpha = 0.85f)).pointerInput(Unit) { detectTapGestures {} }.testTag("saves.loading"), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Tr.t("ui.saves.loading"), color = P.bone, fontSize = 16.sp)
            IconBtn("✕", onStop, size = 48)
        }
    }
}
