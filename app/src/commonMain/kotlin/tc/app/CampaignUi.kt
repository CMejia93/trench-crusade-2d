package tc.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tc.engine.campaign.Ask
import tc.engine.campaign.Campaign
import tc.engine.campaign.CampaignAi
import tc.engine.campaign.CampaignModel
import tc.engine.campaign.CampaignPhase
import tc.engine.campaign.CampaignTables
import tc.engine.campaign.CampaignWarband
import tc.engine.campaign.Campaigns
import tc.engine.campaign.Fixture
import tc.engine.campaign.LiveGames
import tc.engine.campaign.Outcome
import tc.engine.campaign.PhaseNote
import tc.engine.campaign.PhaseView
import tc.engine.campaign.Quartermaster
import tc.engine.campaign.RivalGame
import tc.engine.campaign.Rounds
import tc.engine.campaign.Stage
import tc.engine.campaign.Threshold
import tc.engine.campaign.def
import tc.engine.campaign.isElite
import tc.engine.campaign.patronsFor
import tc.engine.campaign.threshold
import tc.engine.campaign.shownName
import tc.engine.campaign.shownRule
import tc.engine.i18n.Tr
import tc.engine.roster.ForcePick
import tc.engine.roster.Roster
import tc.engine.roster.Rosters
import tc.engine.roster.Templates
import tc.engine.sim.HalvedForce
import tc.engine.sim.Personality
import tc.engine.sim.Scenario

/*
 * BUILD-1 C7 (docs/plans/2026-12-25-build-1-campaign-mode.md): the campaign's screens: the list, a new one, the camp, the choice of the Force and the
 * after-battle steps ([PhaseScreen]). What a warband may do is the engine's to say (tc.engine.campaign); these only ask and show.
 */

/** The person at this device among the players. */
internal val Campaign.me: Int get() = players.indexOfFirst { it.human }.coerceAtLeast(0)
internal val Campaign.mine: CampaignWarband get() = players[me].warband
private fun scenarioName(id: String) = Scenario.all.firstOrNull { it.id == id }?.let { shownName(it.name) } ?: id
internal fun patronName(id: String?) = id?.let { p -> Tr.t("campaign.patron.$p") } ?: Tr.t("ui.campaign.noPatron")

@Composable
internal fun CampaignScreen(onBack: () -> Unit, onStart: (NewMatch) -> Unit) {
    val device = rememberDevice()
    var making by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(Holder.campaign) }
    fun show(id: String?) { open = id; Holder.campaign = id }
    val version = CampaignStore.version
    val c = remember(open, version) { open?.let { CampaignStore.get(device, it) } }
    when {
        c != null -> CampScreen(c, { show(null) }, onStart)
        making -> NewCampaign({ making = false }) { making = false; if (CampaignStore.save(device, it)) show(it.id) else device.toast(Tr.t("ui.saves.noRoom"), long = true) }
        else -> CampaignList(remember(version) { CampaignStore.all(device) }, onBack, { show(it) }) { making = true }
    }
}

@Composable
private fun CampaignList(all: List<Campaign>, onBack: () -> Unit, onOpen: (String) -> Unit, onNew: () -> Unit) {
    val device = rememberDevice()
    var deleting by remember { mutableStateOf<Campaign?>(null) }
    ScreenFrame(Tr.t("ui.menu.campaign"), onBack) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp).testTag("campaign.list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (all.isEmpty()) item { Text(Tr.t("ui.campaign.none"), color = P.ash, fontSize = 13.sp) }
            items(all, key = { it.id }) { c ->
                Row(Modifier.fillMaxWidth().panel().clickable(role = Role.Button) { onOpen(c.id) }.padding(8.dp).testTag("campaign.card"), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.mine.name, color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(progress(c), color = P.brass, fontSize = 12.sp)
                        Text(c.players.filter { !it.human }.joinToString(" · ") { it.name }, color = P.ash, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconBtn("🗑", { deleting = c }, color = P.crimson)
                }
            }
        }
        TacticalButton(Tr.t("ui.campaign.new"), onNew, Modifier.fillMaxWidth().padding(16.dp).testTag("campaign.new"), enabled = all.size < CampaignStore.MAX)
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text(Tr.t("ui.campaign.delete")) }, text = { Text(c.mine.name + " · " + progress(c), color = P.ash) },
            confirmButton = { TextButton({ CampaignStore.delete(device, c.id); deleting = null }, Modifier.testTag("campaign.confirm")) { Text(Tr.t("ui.delete"), color = P.crimson) } },
            dismissButton = { TextButton({ deleting = null }) { Text(Tr.t("ui.keep")) } }, containerColor = P.slate,
        )
    }
}

private fun progress(c: Campaign): String =
    if (Rounds.stage(c).first == Stage.OVER) Tr.t("ui.campaign.over") else Tr.t("ui.campaign.round", "n" to c.round, "of" to c.length)

// ---------- a new campaign ----------
@OptIn(ExperimentalLayoutApi::class, kotlin.time.ExperimentalTime::class)
@Composable
private fun NewCampaign(onBack: () -> Unit, onDone: (Campaign) -> Unit) {
    val device = rememberDevice(); val data = Holder.data
    val own = remember { RosterStore.all(device) }
    val templates = remember { Templates.all(data).filter { it.category == Campaigns.START }.map { it.roster() } }
    val problems = remember { HashMap<String, String?>() }
    // ducats and Glory of a campaign start: 700 and none (Rulebook p.42)
    fun problem(r: Roster) = problems.getOrPut(r.name) { runCatching { Rosters.validate(data, r.copy(budget = Campaigns.START, glory = 0)).firstOrNull { it.severity == tc.engine.roster.Severity.ERROR }?.text }.getOrElse { it.message } }
    var faction by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<Roster?>(null) }
    var patron by remember { mutableStateOf<String?>(null) }
    var length by remember { mutableStateOf(12) }
    val factions = remember { templates.mapNotNull { factionOf(data, it) }.distinct().sortedBy { factionName(it) } }
    ScreenFrame(Tr.t("ui.campaign.new"), onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).testTag("campaign.setup"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(Tr.t("ui.campaign.new.note"), color = P.ash, fontSize = 13.sp)
            ChoiceBox(Tr.t("ui.campaign.faction"), faction?.let { factionName(it) } ?: Tr.t("ui.builder.chooseFaction"), factions.map { Choice(it, factionName(it), selected = it == faction) }, { faction = it; pick = null; patron = null }, Modifier.fillMaxWidth().testTag("campaign.faction"))
            val lists = remember(faction) { faction?.let { f -> own.filter { factionOf(data, it) == f }.map { it to problem(it) } + templates.filter { factionOf(data, it) == f }.map { it to null } }.orEmpty() }
            ChoiceBox(Tr.t("ui.campaign.warband"), pick?.name?.removePrefix(Templates.PREFIX) ?: Tr.t("ui.setup.pickMine"), lists.map { (r, why) ->
                Choice(r, r.name.removePrefix(Templates.PREFIX), note = priceText(Rosters.cost(data, r), Rosters.gloryCost(data, r)) + " · " + Tr.n("ui.n.model", r.size), enabled = why == null, reason = why?.let { "✖ $it" }, selected = r == pick)
            }, { pick = it; patron = null }, Modifier.fillMaxWidth().testTag("campaign.warband"), enabled = faction != null)
            pick?.let { r ->
                val patrons = remember(r) { patronsFor(data, r.models.keys.map { data.model(it) }, r.variant) }
                Label(Tr.t("ui.campaign.patron"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in patrons) Chip(patronName(p.id), patron == p.id, { patron = p.id }, modifier0 = Modifier.testTag("campaign.patron"))
                }
            }
            Label(Tr.t("ui.campaign.length"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (n in listOf(12, 6)) Chip(Tr.t("ui.campaign.games", "n" to n), length == n, { length = n }) }
        }
        val r = pick
        TacticalButton(Tr.t("ui.campaign.begin"), {
            val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
            onDone(Rounds.create(data, "c$now", kotlin.random.Random.nextLong(), r!!.copy(name = r.name.removePrefix(Templates.PREFIX)), patron, length))
        }, Modifier.fillMaxWidth().padding(16.dp).testTag("campaign.begin"), enabled = r != null && patron != null)
    }
}

// ---------- the camp ----------
@Composable
private fun CampScreen(c: Campaign, onBack: () -> Unit, onStart: (NewMatch) -> Unit) {
    val device = rememberDevice(); val data = Holder.data
    fun keep(n: Campaign) { if (!CampaignStore.save(device, n)) device.toast(Tr.t("ui.saves.noRoom"), long = true) }
    val (stage, game) = Rounds.stage(c)
    // a result noted at Game Over is taken over here
    if (c.live?.reports != null) { LaunchedEffect(c.live) { keep(LiveGames.finish(c)) }; return }
    if (stage == Stage.AFTER_BATTLE) { PhaseScreen(c, onBack, ::keep); return }
    var choosing by remember(c.round) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Int?>(null) }
    if (stage == Stage.RIVALS) LaunchedEffect(c.fixtures) {
        val (drawn, g) = withContext(Dispatchers.Default) { RivalGame.of(data, c, game) }
        if (g == null) { keep(Rounds.played(c, game, Rounds.forfeit(c, game, c.fixtures[game].pair.map { Rounds.force(data, c, game, it).auto() })!!)); return@LaunchedEffect }
        playRivals(data, g, { error = it }) { r -> if (CampaignStore.get(device, c.id) == c) keep(Rounds.played(drawn, game, r)) }
    }
    val shown = c.mine.models.firstOrNull { it.id == sheet }
    if (shown != null) ModelScreen(c.mine, shown, { sheet = null }) { name ->
        keep(c.copy(players = c.players.map { p -> if (!p.human) p else p.copy(warband = p.warband.copy(models = p.warband.models.map { if (it.id == shown.id) it.copy(name = name) else it })) }))
    } else if (choosing && stage == Stage.PLAY) ForceScreen(c, game, { choosing = false }) { force ->
        val ready = LiveGames.start(data, c, game, c.me, force); keep(ready)
        val side = LiveGames.side(ready, c.me); val f = c.fixtures[game]
        val foe = c.players[f.pair.first { it != c.me }].name
        onStart(NewMatch(Roster(c.mine.name, emptyMap()), Roster(foe, emptyMap()), Scenario.byId(f.scenario!!), ready.live!!.seed, side, Personality.BALANCED, manualDeploy = true,
            format = Tr.t("ui.campaign.game", "n" to c.round), bands = LiveGames.bands(data, ready), campaign = LiveGames.tag(ready)))
    } else ScreenFrame(c.mine.name, onBack) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val next = @Composable { NextGame(c, stage, game, error, ::keep) { choosing = true } }
            if (lobbyIsWide(maxWidth, maxHeight)) Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("camp.next"), verticalArrangement = Arrangement.spacedBy(8.dp)) { next(); Standings(c) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("camp.warband"), verticalArrangement = Arrangement.spacedBy(8.dp)) { WarbandCard(c) { sheet = it } }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).testTag("camp.next"), verticalArrangement = Arrangement.spacedBy(8.dp)) { next(); Standings(c); WarbandCard(c) { sheet = it } }
        }
    }
}

@Composable
private fun NextGame(c: Campaign, stage: Stage, game: Int, error: String?, keep: (Campaign) -> Unit, onForce: () -> Unit) = Column(Modifier.fillMaxWidth().panel(true).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    var missing by remember { mutableStateOf(false) }
    Text(progress(c), color = P.brass, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    fun meeting(f: Fixture) = f.pair.joinToString(" – ") { c.players[it].name }
    when (stage) {
        Stage.CHOOSE_SCENARIO -> {
            Text(Tr.t("ui.campaign.choose"), color = P.bone, fontSize = 14.sp)
            for (id in c.fixtures[game].choices) OptionRow(scenarioName(id), Modifier.testTag("camp.scenario")) { keep(Rounds.choose(c, game, id)) }
        }
        Stage.PLAY -> {
            val f = c.fixtures[game]
            Text(meeting(f), color = P.bone, fontSize = 14.sp)
            Text(scenarioName(f.scenario!!), color = P.ash, fontSize = 13.sp)
            if (Scenario.byId(f.scenario!!).rules.force.roles) Text(Tr.t(if (f.attacker == c.me) "ui.campaign.attacker" else "ui.campaign.defender"), color = P.ash, fontSize = 13.sp)
            Text(Tr.t("ui.campaign.limits", "n" to c.players[c.me].warband.threshold(c.round), "m" to Threshold.fieldStrength(c.round)), color = P.ash, fontSize = 13.sp)
            if (c.live != null) Text(Tr.t("ui.campaign.left"), color = P.amber, fontSize = 13.sp)
            TacticalButton(Tr.t("ui.campaign.force"), onForce, Modifier.fillMaxWidth().testTag("camp.force"))
            TacticalButton(Tr.t("ui.campaign.miss"), { missing = true }, Modifier.fillMaxWidth().testTag("camp.miss"), filled = false)
        }
        Stage.RIVALS -> { Text(meeting(c.fixtures[game]), color = P.bone, fontSize = 14.sp); Text(error ?: Tr.t("ui.campaign.rivals"), color = if (error != null) P.crimson else P.ash, fontSize = 13.sp) }
        else -> Text(Tr.t("ui.campaign.winner", "who" to c.players[Rounds.standings(c)[0]].name), color = P.gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
    if (missing) AlertDialog(
        onDismissRequest = { missing = false }, title = { Text(Tr.t("ui.campaign.miss")) }, text = { Text(Tr.t("ui.campaign.miss.text"), color = P.ash) },
        confirmButton = { TextButton({ missing = false; keep(LiveGames.miss(Holder.data, c, game, c.me)) }, Modifier.testTag("camp.miss.yes")) { Text(Tr.t("ui.campaign.miss"), color = P.crimson) } },
        dismissButton = { TextButton({ missing = false }) { Text(Tr.t("ui.game.leave.stay")) } }, containerColor = P.slate,
    )
}

@Composable
private fun Standings(c: Campaign) = Column(Modifier.fillMaxWidth().panel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Label(Tr.t("ui.campaign.standings"))
    for ((n, i) in Rounds.standings(c).withIndex()) c.players[i].let { p ->
        val mine = c.results.mapNotNull { r -> r.pair.indexOf(i).takeIf { it >= 0 }?.let { r.outcomes[it] } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${n + 1}", color = P.ash, fontSize = 13.sp, modifier = Modifier.width(16.dp))
            Text(p.name, color = if (p.human) P.brass else P.bone, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(Outcome.entries.joinToString("-") { o -> "${mine.count { it == o }}" }, color = P.ash, fontSize = 13.sp)
            Text(Tr.t("ui.campaign.cvp", "n" to p.cvp), color = P.bone, fontSize = 13.sp)
        }
    }
    Text(Tr.t("ui.campaign.standings.note"), color = P.muted, fontSize = 11.sp)
}

@Composable
private fun WarbandCard(c: Campaign, onModel: (Int) -> Unit) {
    val w = c.mine; val data = Holder.data
    Column(Modifier.fillMaxWidth().panel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(Tr.t("ui.campaign.warband"))
        Text(patronName(w.patron), color = P.ash, fontSize = 13.sp)
        Text(purse(w), color = P.brass, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        for (m in w.models) ModelRow(w, m) { onModel(m.id) }
        if (w.arsenal.isNotEmpty()) { Label(Tr.t("ui.campaign.arsenal")); Text(w.arsenal.joinToString(", ") { shownRule(data, it.id) }, color = P.bone, fontSize = 13.sp) }
        if (w.journal.isNotEmpty()) { Label(Tr.t("ui.campaign.journal")); Text(w.journal.joinToString(", ") { Tr.t("campaign.loc.$it") }, color = P.bone, fontSize = 13.sp) }
    }
}

internal fun purse(w: CampaignWarband) = Tr.t("ui.campaign.purse", "n" to w.strongbox, "g" to w.glory)

/** One person of the warband: name, what it counts for, Experience and scars, and its kit. */
@Composable
internal fun ModelRow(w: CampaignWarband, m: CampaignModel, modifier: Modifier = Modifier, selected: Boolean = false, note: String? = null, onClick: () -> Unit) {
    val data = Holder.data
    Column(modifier.fillMaxWidth().panel(selected).clickable(role = Role.Button, onClick = onClick).padding(8.dp).testTag("camp.model")) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(m.shownName(data, w.variant), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (m.isElite(data, w.variant)) Text(Tr.t("ui.campaign.xp", "n" to m.xp), color = P.gold, fontSize = 12.sp)
            if (m.scars > 0) Text(Tr.t("ui.campaign.scars", "n" to m.scars), color = P.crimson, fontSize = 12.sp)
            Text(priceText(m.value, m.valueGlory), color = P.ash, fontSize = 12.sp)
        }
        val kit = (m.kit + m.upgrades).map { shownRule(data, it.id) } + m.skills.map { shownRule(data, it) }
        if (kit.isNotEmpty()) Text(kit.joinToString(", "), color = P.ash, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (note != null) Text(note, color = P.amber, fontSize = 12.sp)
    }
}

/** A model's sheet, a whole screen so that the keyboard leaves it room: its name, which the player can change, its kit, skills, injuries and scars; a tap on one opens its card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelScreen(w: CampaignWarband, m: CampaignModel, onClose: () -> Unit, onName: (String?) -> Unit) {
    val data = Holder.data; val entry = Rosters.displayName(data, w.variant, m.base)
    var name by remember(m.id) { mutableStateOf(m.name ?: "") }
    var card by remember { mutableStateOf<String?>(null) }
    fun done() { val n = name.trim().take(24).ifEmpty { null }; if (n != m.name) onName(n); onClose() }
    ScreenFrame(entry, ::done) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).testTag("camp.sheet"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth().testTag("camp.name"), label = { Text(Tr.t("ui.campaign.name")) }, singleLine = true)
                val d = m.def(data, w.variant)
                Text(Tr.t("ui.campaign.sheet", "cost" to priceText(m.value, m.valueGlory), "xp" to m.xp, "scars" to m.scars), color = P.brass, fontSize = 13.sp)
                @Composable fun group(label: String, ids: List<String>) {
                    if (ids.isEmpty()) return
                    Label(label)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { for (id in ids) Chip(shownRule(data, id), false, { card = id }) }
                }
                group(Tr.t("ui.campaign.kit"), (d.weapons + d.gear).distinct().filter { it in data.weapons || it in data.rules })
                group(Tr.t("ui.campaign.skills"), m.upgrades.map { it.id }.filter { it in data.rules } + m.skills)
                group(Tr.t("ui.campaign.injuries"), m.injuries)
                if (m.sitsOut) Text(Tr.t("ui.campaign.sitsOut"), color = P.amber, fontSize = 13.sp)
            }
            TacticalButton(Tr.t("ui.ok"), ::done, Modifier.fillMaxWidth().padding(16.dp).testTag("camp.sheet.ok"))
    }
    card?.let { ItemInfoDialog(data, it) { card = null } }
}

/** A choice as a row that shows its whole text; [info]: the rule whose card its ? opens. */
@Composable
internal fun OptionRow(text: String, modifier: Modifier = Modifier, info: String? = null, enabled: Boolean = true, note: String? = null, onClick: () -> Unit) {
    var card by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).panel().clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(text, color = if (enabled) P.bone else P.muted, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            if (note != null) Text(note, color = P.ash, fontSize = 12.sp)
        }
        if (info != null) IconBtn("?", { card = true }, size = 36)
    }
    if (card && info != null) ItemInfoDialog(Holder.data, info) { card = false }
}

// ---------- the Force ----------
@Composable
private fun ForceScreen(c: Campaign, game: Int, onBack: () -> Unit, onPlay: (List<Int>) -> Unit) {
    val data = Holder.data; val f = c.fixtures[game]; val scenario = Scenario.byId(f.scenario!!)
    val mustHalve = scenario.rules.force.halved == (if (f.attacker == c.me) HalvedForce.ATTACKER else HalvedForce.DEFENDER)
    var models by remember { mutableStateOf(false) }
    val rules: ForcePick = remember(c, models) { Rounds.force(data, c, game, c.me, halveModels = models) }
    var pick by remember(c, models) { mutableStateOf(rules.auto()) }
    val problems = rules.problems(pick)
    ScreenFrame(Tr.t("ui.campaign.force"), onBack) {
        Text(Tr.t("ui.campaign.force.sum", "cost" to rules.cost(pick), "max" to rules.ducats, "n" to pick.size, "most" to rules.models), color = P.brass, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp).testTag("force.sum"))
        if (mustHalve) Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(Tr.t("ui.campaign.halve.ducats"), !models, { models = false }); Chip(Tr.t("ui.campaign.halve.models"), models, { models = true })
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).testTag("force.list"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(c.mine.models, key = { it.id }) { m ->
                val out = rules.all.first { it.id == m.id }.out
                ModelRow(c.mine, m, selected = m.id in pick, note = out) { if (out == null) pick = if (m.id in pick) pick - m.id else c.mine.models.map { it.id }.filter { it in pick || it == m.id } }
            }
        }
        problems.firstOrNull()?.let { Text(it, color = P.crimson, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp)) }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TacticalButton(Tr.t("ui.campaign.force.auto"), { pick = rules.auto() }, Modifier.weight(1f), filled = false)
            TacticalButton(Tr.t("ui.campaign.force.play"), { onPlay(pick) }, Modifier.weight(1f).testTag("force.play"), enabled = problems.isEmpty())
        }
    }
}

// ---------- after the battle ----------
/** The Campaign Phase: what happened so far with its dice, and what it asks. Every answer is saved at once. */
@Composable
private fun PhaseScreen(c: Campaign, onBack: () -> Unit, keep: (Campaign) -> Unit) {
    val data = Holder.data; val scope = rememberCoroutineScope(); val device = rememberDevice()
    HoldWorker(device)
    var view by remember(c.id, c.round) { mutableStateOf<PhaseView?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** Rules and rivals are worked out beside the screen; the campaign is saved as it comes out. */
    fun work(f: () -> PhaseView) { if (busy) return; busy = true; scope.launch { val at = withContext(Dispatchers.Default) { f() }; val v = if (CampaignAi.idle(at)) at else device.playPhase(at.campaign); view = v; busy = false; keep(v.campaign) } }
    LaunchedEffect(c.id, c.round) { if (view == null) work { CampaignPhase.view(data, c) } }
    val v = view
    var rivals by remember { mutableStateOf(false) }
    ScreenFrame(v?.prompt?.let { Tr.t("ui.campaign.step." + stepOf(it.ask)) } ?: Tr.t("ui.campaign.after"), onBack, actions = { Chip(Tr.t("ui.campaign.showRivals"), rivals, { rivals = !rivals }) }) {
        if (v == null) { Text(Tr.t("ui.campaign.working"), color = P.ash, modifier = Modifier.padding(12.dp)); return@ScreenFrame }
        val notes = v.notes.filter { rivals || c.players[it.player].human }
        val desk = v.prompt?.takeIf { it.ask == Ask.QUARTERMASTER || it.ask == Ask.RECRUIT }?.let { CampaignPhase.desk(v) }
        val ask: @Composable ColumnScope.() -> Unit = {
            val q = v.prompt
            if (q == null) TacticalButton(Tr.t("ui.campaign.continue"), { if (!busy) keep(Rounds.afterPhase(v.campaign)) }, Modifier.fillMaxWidth().testTag("phase.end"))
            else {
                Text(q.text, color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("phase.ask"))
                val w = v.now.players[q.player].warband
                for (o in q.options) OptionRow(o.text, Modifier.testTag("phase.option"), info = o.id.takeIf { it in data.rules || it in data.weapons }, enabled = !busy,
                    note = w.models.firstOrNull { "${it.id}" == o.id }?.let { m -> (m.kit.map { shownRule(data, it.id) } + m.skills.map { shownRule(data, it) }).joinToString(", ").ifEmpty { null } }) { work { CampaignPhase.answer(data, v.campaign, o.id) } }
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
            val wide = lobbyIsWide(maxWidth, maxHeight); val half = maxHeight / 2
            if (desk != null) DeskView(desk, v.prompt!!.ask == Ask.RECRUIT, busy, v.notes.lastOrNull { c.players[it.player].human }?.text(data), { work { CampaignPhase.answer(data, v.campaign, CampaignPhase.DONE) } }) { act, refused ->
                val r = CampaignPhase.act(data, v.campaign, act)
                r.first?.let { view = it; keep(it.campaign) } ?: refused(r.second.orEmpty())
            } else if (wide) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NoteList(notes, c, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("phase.pane"), verticalArrangement = Arrangement.spacedBy(6.dp), content = ask)
            } else Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NoteList(notes, c, Modifier.weight(1f).fillMaxWidth())
                Column(Modifier.fillMaxWidth().heightIn(max = half).verticalScroll(rememberScrollState()).padding(bottom = 12.dp).testTag("phase.pane"), verticalArrangement = Arrangement.spacedBy(6.dp), content = ask)
            }
        }
    }
}

private fun stepOf(a: Ask) = when (a) {
    Ask.RANSOM_ASK, Ask.RANSOM_PAY, Ask.TRAUMA_REROLL, Ask.ENGINE, Ask.HOSPITAL, Ask.BARGAIN -> "trauma"
    Ask.PROMOTION_DIE, Ask.TABLE, Ask.SKILL, Ask.EXPERTISE, Ask.DEED_XP, Ask.WAR_STORIES, Ask.SKILL_ITEM, Ask.FREE_SKILL, Ask.PARTNER, Ask.WORM, Ask.SWAP, Ask.SWAP_FOR, Ask.CURSE -> "promotions"
    Ask.REINFORCE, Ask.RECRUIT -> "reinforcements"
    Ask.QUARTERMASTER -> "quartermaster"
    else -> "exploration"
}

/** What happened, oldest first and scrolled to the newest, each line with its dice. */
@Composable
private fun NoteList(notes: List<PhaseNote>, c: Campaign, modifier: Modifier) {
    val state = rememberLazyListState()
    LaunchedEffect(notes.size) { if (notes.isNotEmpty()) state.scrollToItem(notes.lastIndex) }
    LazyColumn(modifier.testTag("phase.notes"), state, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(notes) { n ->
            Column(Modifier.fillMaxWidth()) {
                if (!c.players[n.player].human) Text(c.players[n.player].name, color = P.muted, fontSize = 11.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (d in n.dice.take(8)) if (d in 1..6) DieIcon(d, size = 18.dp)
                    Text(n.text(Holder.data), color = if (c.players[n.player].human) P.bone else P.ash, fontSize = 13.sp, modifier = Modifier.padding(start = 2.dp).weight(1f))
                }
            }
        }
    }
}
