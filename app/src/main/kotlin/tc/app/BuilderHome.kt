package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.roster.Format
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Template
import tc.engine.roster.Templates

/**
 * APP-115: the Builder home. A tap on a card opens it; ⋮ (or a long-press) lists Edit, Duplicate, Share, Export to Trench Companion and Delete.
 * The warbands are grouped by faction (or sorted by name or cost with the Sort drop-down) and each card shows the match format it fits. On a
 * wide screen the cards sit in two columns; the list scrolls as content, the buttons and Sort stay above it.
 */
@Composable
internal fun BuilderHome(
    data: GameData, saved: List<Roster>, returnLabel: String?, modifier: Modifier,
    onNew: () -> Unit, onTemplate: () -> Unit, onEdit: (Roster) -> Unit, onDuplicate: (Roster) -> Unit, onDelete: (Roster) -> Unit,
) {
    var sort by remember { mutableStateOf(WbSort.FACTION) }
    val groups = remember(saved, sort) {
        groupWarbands(saved, sort, { factionOf(data, it) }, { r -> runCatching { Rosters.cost(data, r) }.getOrDefault(0) }, { factionName(it) })
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth >= 640.dp
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (returnLabel != null) Text(Tr.t("ui.builder.editReturn", "place" to returnLabel), color = P.ash, fontSize = 12.sp)
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TacticalButton(Tr.t("ui.builder.newWarband"), onNew, Modifier.weight(1f))
                TacticalButton(Tr.t("ui.builder.fromTemplate"), onTemplate, Modifier.weight(1f), filled = false)
            } else {
                TacticalButton(Tr.t("ui.builder.newWarband"), onNew, Modifier.fillMaxWidth())
                TacticalButton(Tr.t("ui.builder.fromTemplate"), onTemplate, Modifier.fillMaxWidth(), filled = false)
            }
            if (saved.size > 1) ChoiceBox(
                Tr.t("ui.builder.sort"), Tr.t("ui.builder.sort.${sort.name.lowercase()}"),
                WbSort.entries.map { Choice(it, Tr.t("ui.builder.sort.${it.name.lowercase()}"), selected = it == sort) }, { sort = it },
                if (wide) Modifier.width(240.dp) else Modifier.fillMaxWidth(),
            )
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (saved.isEmpty()) Text(Tr.t("ui.builder.empty"), color = P.ash, fontSize = 13.sp)
                groups.forEach { g ->
                    if (sort == WbSort.FACTION) Text("${factionIcon(g.faction ?: "")} ${factionName(g.faction)}", color = P.gold, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    rowsOf(g.items, if (wide) 2 else 1).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { r -> Box(Modifier.weight(1f)) { HomeCard(data, r, wide, onEdit, onDuplicate, onDelete) } }
                            if (row.size == 1 && wide) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeCard(data: GameData, r: Roster, compact: Boolean, onEdit: (Roster) -> Unit, onDuplicate: (Roster) -> Unit, onDelete: (Roster) -> Unit) {
    val ctx = LocalContext.current
    val unknown = remember(r) { Rosters.unknown(data, r.models) }
    val ok = unknown.isEmpty()
    var menu by remember { mutableStateOf(false) }
    val format = remember(r) { Format.of(r) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        WarbandCard(
            data, r.takeIf { ok } ?: r.copy(models = emptyMap()), null, onClick = if (ok) ({ onEdit(r) }) else null, compact = compact,
            onLongClick = { menu = true },
            extra = {
                Pill(format?.label ?: Tr.t("ui.builder.format.none"), if (format != null) P.brass else P.amber)
                val more = Tr.t("ui.builder.more.desc")
                Box(Modifier.semantics { contentDescription = more }) {
                    IconBtn("⋮", { menu = true }, size = 36)
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        @Composable fun item(text: String, enabled: Boolean = true, color: androidx.compose.ui.graphics.Color = P.bone, run: () -> Unit) =
                            DropdownMenuItem(text = { Text(text, color = if (enabled) color else P.muted) }, enabled = enabled, onClick = { menu = false; run() })
                        item(Tr.t("ui.builder.act.edit"), ok) { onEdit(r) }
                        item(Tr.t("ui.builder.act.duplicate")) { onDuplicate(r) }
                        item(Tr.t("ui.builder.act.share"), ok) { shareWarband(ctx, data, r) }
                        item(Tr.t("ui.builder.act.export"), ok) { exportToCompanion(ctx, data, r) }
                        item(Tr.t("ui.delete"), color = P.crimson) { onDelete(r) }
                    }
                }
            },
        )
        if (!ok) Text(Tr.t("ui.builder.unknown", "list" to unknown.joinToString()), color = P.crimson, fontSize = 11.sp)
    }
}

private fun shareWarband(ctx: android.content.Context, data: GameData, r: Roster) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, Rosters.describe(data, r) + "\n" + Rosters.toJson(r))
    }
    ctx.startActivity(android.content.Intent.createChooser(send, Tr.t("ui.builder.share")))
}

private fun exportToCompanion(ctx: android.content.Context, data: GameData, r: Roster) {
    val json = tc.engine.roster.TrenchCompanionExport.export(data, r)
    (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
        .setPrimaryClip(android.content.ClipData.newPlainText("Trench Companion warband", json))
    android.widget.Toast.makeText(ctx, Tr.t("ui.builder.tc.copied"), android.widget.Toast.LENGTH_SHORT).show()
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "application/json"; putExtra(android.content.Intent.EXTRA_TEXT, json); putExtra(android.content.Intent.EXTRA_SUBJECT, r.name)
    }
    ctx.startActivity(android.content.Intent.createChooser(send, Tr.t("ui.builder.tc.export")))
}

/**
 * APP-115 (amended for APP-122): the template picker, full screen. Faction, size, style and sublist are drop-downs ([ChoiceBox], APP-123); on a
 * wide screen they sit on the left and the cards (a grid that scrolls as content) on the right, on a narrow one they are above the cards.
 */
@Composable
internal fun TemplatePicker(data: GameData, onClose: () -> Unit, onPick: (Template) -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(P.bg)) {
            ScreenFrame(Tr.t("ui.builder.templateTitle"), onClose) {
                val all = remember { Templates.all(data) }
                val factions = remember { all.map { it.faction }.distinct().sorted() }
                var pick by remember { mutableStateOf(all.firstOrNull()?.faction) }
                val filter = remember { TemplateFilter() }
                val ofFaction = all.filter { it.faction == pick }
                val subs = ofFaction.map { it.variant ?: "" }.distinct()
                val shown = ofFaction.filter { filter.matches(it) }
                val sizeText = { c: Int? -> if (c == null) Tr.t("ui.setup.allSizes") else if (c == 900) "900 flex" else "$c" }
                val styleText = { s: String? -> if (s == null) Tr.t("ui.setup.anyStyle") else Tr.t("ui.template.$s") }
                val subText = { s: String? -> if (s == null) Tr.t("ui.setup.allLists") else tc.engine.roster.Variants.byId(s.ifEmpty { null })?.let { variantShort(it) } ?: Tr.t("ui.builder.standard") }
                val factionBox: @Composable (Modifier) -> Unit = { m ->
                    ChoiceBox(Tr.t("ui.setup.faction"), pick?.let { "${factionIcon(it)} ${factionName(it)}" } ?: "", factions.map { f -> Choice(f, "${factionIcon(f)} ${factionName(f)}", selected = f == pick) }, { f -> pick = f; filter.sub = null }, m)
                }
                val sizeBox: @Composable (Modifier) -> Unit = { m ->
                    ChoiceBox(Tr.t("ui.builder.tpl.size"), sizeText(filter.category), (listOf<Int?>(null) + Templates.CATEGORIES).map { c -> Choice(c, sizeText(c), selected = c == filter.category) }, { filter.category = it }, m)
                }
                val styleBox: @Composable (Modifier) -> Unit = { m ->
                    ChoiceBox(Tr.t("ui.builder.tpl.style"), styleText(filter.style), listOf<String?>(null, "elite", "horde").map { s -> Choice(s, styleText(s), selected = s == filter.style) }, { filter.style = it }, m)
                }
                val subBox: @Composable (Modifier) -> Unit = { m ->
                    ChoiceBox(Tr.t("ui.builder.tpl.list"), subText(filter.sub), (listOf<String?>(null) + subs).map { s -> Choice(s, subText(s), selected = s == filter.sub) }, { filter.sub = it }, m)
                }
                val cards: @Composable (Modifier) -> Unit = { m ->
                    LazyVerticalGrid(GridCells.Adaptive(300.dp), m, contentPadding = PaddingValues(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(shown, key = { it.id }) { t ->
                            WarbandCard(data, t.roster(), null, onClick = { onPick(t) }, badge = "${t.category}${if (t.category == 900) " flex" else ""} · ${Tr.t("ui.template.${t.style}").lowercase()}", compact = true)
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (maxWidth >= 640.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.width(260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            factionBox(Modifier.fillMaxWidth()); sizeBox(Modifier.fillMaxWidth()); styleBox(Modifier.fillMaxWidth())
                            if (subs.size > 1) subBox(Modifier.fillMaxWidth())
                        }
                        cards(Modifier.weight(1f).fillMaxHeight())
                    } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        factionBox(Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { sizeBox(Modifier.weight(1f)); styleBox(Modifier.weight(1f)) }
                        if (subs.size > 1) subBox(Modifier.fillMaxWidth())
                        cards(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}
