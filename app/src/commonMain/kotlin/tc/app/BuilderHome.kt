package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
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
    empty: String = Tr.t("ui.builder.empty"),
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
            Column(Modifier.weight(1f).testTag("builder.list").verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (saved.isEmpty()) Text(empty, color = P.ash, fontSize = 13.sp)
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
    val device = rememberDevice()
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
                        item(Tr.t("ui.builder.act.share"), ok) { shareWarband(device, data, r) }
                        item(Tr.t("ui.builder.act.export"), ok) { exportToCompanion(device, data, r) }
                        item(Tr.t("ui.delete"), color = P.crimson) { onDelete(r) }
                    }
                }
            },
        )
        if (!ok) Text(Tr.t("ui.builder.unknown", "list" to unknown.joinToString()), color = P.crimson, fontSize = 11.sp)
    }
}

/** BUILDER-34: why [r] cannot be a campaign warband (700 ducats and no Glory, Rulebook p.42), or null when it can. */
internal fun whyNotCampaign(data: GameData, r: Roster): String? {
    val unknown = Rosters.unknown(data, r.models)
    if (unknown.isNotEmpty()) return Tr.t("ui.builder.unknown", "list" to unknown.joinToString())
    return runCatching { legality(data, r, Format.F700).first.firstOrNull() }.getOrElse { it.message }
}

/** A warband's compact card, greyed with the reason when [why] says it cannot be used. */
@Composable
internal fun CampaignCard(data: GameData, r: Roster, why: String?, onClick: (() -> Unit)?, selected: Boolean = false, badge: String? = null) {
    Column(Modifier.testTag("campaign.warband"), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.alpha(if (why == null) 1f else 0.5f)) {
            val shown = if (Rosters.unknown(data, r.models).isEmpty()) r else r.copy(models = emptyMap())
            WarbandCard(data, shown, Format.F700, selected = selected, onClick = onClick.takeIf { why == null }, badge = badge, compact = true)
        }
        if (why != null) Text("✖ $why", color = P.crimson, fontSize = 11.sp)
    }
}

/** BUILDER-34: the Builder's warbands, to copy into the campaign's list; those that can come are first. The originals stay as they are. */
@Composable
internal fun BringWarbands(data: GameData, onBack: () -> Unit, onBrought: () -> Unit) {
    val device = rememberDevice()
    var here by remember { mutableStateOf(CampaignRosters.all(device)) }
    val all = remember { RosterStore.all(device).map { it to whyNotCampaign(data, it) }.sortedBy { it.second != null } }
    ScreenFrame(Tr.t("ui.campaign.bring"), onBack) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).testTag("bring.list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (all.isEmpty()) item { Text(Tr.t("ui.campaign.bring.empty"), color = P.ash, fontSize = 13.sp) }
            items(all) { (r, why) ->
                val there = why == null && here.any { it.copy(name = r.name) == r }
                CampaignCard(data, r, why, badge = if (there) Tr.t("ui.campaign.here") else null, onClick = if (there) null else ({
                    val copy = CampaignRosters.bring(device, r)
                    here = CampaignRosters.all(device); onBrought()
                    device.toast(Tr.t("ui.campaign.brought", "name" to copy.name))
                }))
            }
        }
    }
}

private fun shareWarband(device: Device, data: GameData, r: Roster) {
    val json = Rosters.toJson(r)
    device.share(Shared(Tr.t("ui.builder.share"), Rosters.describe(data, r) + "\n" + json, "text/plain", null, r.name, json))
}

private fun exportToCompanion(device: Device, data: GameData, r: Roster) {
    val json = tc.engine.roster.TrenchCompanionExport.export(data, r)
    device.copy(json)
    // BUILDER-24: say what the file does not carry
    val missing = tc.engine.roster.TrenchCompanionExport.leftOut(data, r)
    val copied = Tr.t("ui.builder.tc.copied")
    if (missing.isEmpty()) device.toast(copied)
    else device.toast(copied + "\n" + Tr.t("ui.builder.tc.leftOut", "list" to missing.joinToString()), long = true)
    device.share(Shared(Tr.t("ui.builder.tc.export"), json, "application/json", r.name, r.name + "-trench-companion", json))
}

/**
 * APP-115 (amended for APP-122): the template picker, full screen. Faction, size, style and sublist are drop-downs ([ChoiceBox], APP-123); on a
 * wide screen they sit on the left and the cards (a grid that scrolls as content) on the right, on a narrow one they are above the cards.
 */
@Composable
internal fun TemplatePicker(data: GameData, onClose: () -> Unit, category: Int? = null, onPick: (Template) -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(P.bg)) {
            ScreenFrame(Tr.t("ui.builder.templateTitle"), onClose) {
                val all = remember { Templates.all(data) }
                val factions = remember { all.map { it.faction }.distinct().sorted() }
                var pick by remember { mutableStateOf(all.firstOrNull()?.faction) }
                val filter = remember { TemplateFilter(category) }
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
                        gridItems(shown, key = { it.id }) { t ->
                            WarbandCard(data, t.roster(), null, onClick = { onPick(t) }, badge = "${t.category}${if (t.category == 900) " flex" else ""} · ${Tr.t("ui.template.${t.style}").lowercase()}", compact = true)
                        }
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (maxWidth >= 640.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.width(260.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            factionBox(Modifier.fillMaxWidth()); if (category == null) sizeBox(Modifier.fillMaxWidth()); styleBox(Modifier.fillMaxWidth())
                            if (subs.size > 1) subBox(Modifier.fillMaxWidth())
                        }
                        cards(Modifier.weight(1f).fillMaxHeight())
                    } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        factionBox(Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (category == null) sizeBox(Modifier.weight(1f)); styleBox(Modifier.weight(1f)) }
                        if (subs.size > 1) subBox(Modifier.fillMaxWidth())
                        cards(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            }
        }
    }
}
