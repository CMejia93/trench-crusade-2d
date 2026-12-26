package tc.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tc.engine.campaign.CampaignModel
import tc.engine.campaign.GIFT
import tc.engine.campaign.Item
import tc.engine.campaign.Quartermaster
import tc.engine.campaign.Quartermaster.Act
import tc.engine.campaign.def
import tc.engine.campaign.shownName
import tc.engine.campaign.shownRule
import tc.engine.i18n.Tr
import tc.engine.roster.Block
import tc.engine.roster.Rosters

/** A list to pick from, over the desk: [title], and each choice with what it does. */
private class Picking(val title: String, val options: List<Pair<String, () -> Unit>>)

/**
 * BUILD-1 C7: the Quartermaster Step (Rulebook pp.63-64), and with [recruiting] the Reinforcements (p.58), which buy for models only. Each tab lists what
 * the engine offers ([Quartermaster]); [act] does it at once and says why when it cannot.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeskView(desk: Quartermaster.Desk, recruiting: Boolean, busy: Boolean, last: String?, onDone: () -> Unit, act: (Act, (String) -> Unit) -> Unit) {
    val data = Holder.data; val w = desk.band
    var tab by remember { mutableStateOf("people") }
    var who by remember { mutableStateOf<Int?>(null) }
    var why by remember(desk) { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<Picking?>(null) }
    var card by remember { mutableStateOf<String?>(null) }
    fun go(a: Act) { if (!busy) act(a) { why = it } }
    fun name(m: CampaignModel) = m.shownName(data, w.variant)
    fun tags(id: String) = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: emptyList()
    fun give(i: Item) { picking = Picking(Tr.t("ui.campaign.give", "item" to shownRule(data, i.id)), w.models.map { m -> name(m) to { go(Act.Move(i.uid, m.id)) } }) }
    fun heal(i: Item) {
        picking = Picking(shownRule(data, i.id), w.models.filter { it.scars > 0 }.flatMap { m ->
            val wounds = m.injuries.filter { it != "injury-hardened" && it != "injury-prominent-scar" }
            if (i.id == "salvaged-resurrection-machine" && wounds.isNotEmpty()) wounds.map { x -> name(m) + ": " + shownRule(data, x) to { go(Act.Heal(i.uid, m.id, x)) } } else listOf(name(m) to { go(Act.Heal(i.uid, m.id)) })
        })
    }

    @Composable fun Piece(i: Item, m: CampaignModel?) = Column(Modifier.fillMaxWidth().panel().padding(8.dp).testTag("desk.piece"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(shownRule(data, i.id), color = P.bone, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val fixed = m != null && Quartermaster.stuck(data, w, i)
            if (!fixed) Chip(Tr.t("ui.campaign.sell", "cost" to Quartermaster.sale(data, w, i).shown()), false, { go(Act.Sell(i.uid)) }, modifier0 = Modifier.testTag("desk.sell"))
            if (!fixed && Quartermaster.trades(desk)) Quartermaster.sale(data, w, i, full = true).takeIf { it.ducats > 0 }?.let { p -> Chip(Tr.t("ui.campaign.sellFull", "cost" to p.shown()), false, { go(Act.Sell(i.uid, full = true)) }) }
            if (m != null && !fixed && !i.bound && !recruiting) Chip(Tr.t("ui.campaign.store"), false, { go(Act.Move(i.uid)) }, modifier0 = Modifier.testTag("desk.store"))
            if (!fixed && !i.bound && "ARSENAL" !in tags(i.id)) Chip(Tr.t("ui.campaign.hand"), false, { give(i) }, modifier0 = Modifier.testTag("desk.give"))
            if (m == null && (i.id == "curative-fluids" || i.id == "salvaged-resurrection-machine") && w.models.any { it.scars > 0 }) Chip(Tr.t("ui.campaign.use"), false, { heal(i) })
            if (i.id == "battlefield-title" && i.mark == null) Chip(Tr.t("ui.campaign.use"), false, { picking = Picking(shownRule(data, i.id), Quartermaster.titles(data, w).map { id -> shownRule(data, id) to { go(Act.Title(i.uid, id)) } }) })
            Chip("?", false, { card = i.id })
        }
    }

    fun LazyListScope.buying(ids: List<String>, model: Int?) = items(ids, key = { it }) { id ->
        val p = Quartermaster.price(data, w, id)
        val short = p.ducats > w.strongbox || p.glory > w.glory
        OptionRow(shownRule(data, id.substringBefore('@')), Modifier.testTag("desk.buy"), info = id.substringBefore('@').takeIf { it in data.rules || it in data.weapons }, enabled = !busy && !short, note = p.shown()) { go(Act.Buy(id, model)) }
    }

    val m = w.models.firstOrNull { it.id == who }
    if (who != null) BackHandler { who = null }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(purse(w), color = P.brass, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("desk.purse"))
        (why ?: last)?.let { Text(it, color = if (why != null) P.crimson else P.ash, fontSize = 12.sp, maxLines = 2, modifier = Modifier.testTag("desk.note")) }
        if (m == null) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (t in listOf("people", "hire") + (if (recruiting) emptyList() else listOf("arsenal", "buy"))) Chip(Tr.t("ui.campaign.tab.$t"), tab == t, { tab = t }, modifier0 = Modifier.testTag("desk.tab.$t"))
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("←", false, { who = null }, modifier0 = Modifier.testTag("desk.back"))
            Text(name(m) + " · " + priceText(m.value, m.valueGlory), color = P.bone, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp).weight(1f), maxLines = 1)
        }
        // what a model may buy asks the rules about every piece: only when something changed
        val offers = remember(desk, who) { m?.let { x -> Quartermaster.options(data, w, x.id, desk.game).filter { !it.has && (it.allowed || it.kind == Block.NOW) } }.orEmpty() }
        val stock = remember(desk, tab) { if (tab == "buy") Quartermaster.stock(data, w) else emptyList() }
        val entries = remember(desk, tab) { if (tab == "hire") Quartermaster.entries(data, w) else emptyList() }
        LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("desk.list"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                m != null -> {
                    items(m.kit, key = { it.uid }) { Piece(it, m) }
                    if (!recruiting) items(w.arsenal.filter { "ARSENAL" !in tags(it.id) }, key = { it.uid }) { i -> OptionRow(Tr.t("ui.campaign.take", "item" to shownRule(data, i.id)), Modifier.testTag("desk.take"), info = i.id, enabled = !busy) { go(Act.Move(i.uid, m.id)) } }
                    if (m.scars >= 2 && !recruiting) item { OptionRow(Tr.t("ui.campaign.retire"), Modifier.testTag("desk.retire"), enabled = !busy) { picking = Picking(Tr.t("ui.campaign.retire"), listOf(name(m) to { who = null; go(Act.Retire(m.id)) })) } }
                    if (!recruiting) Quartermaster.chattelPrice(data, w, m)?.let { p -> item { OptionRow(Tr.t("ui.campaign.sellModel"), enabled = !busy, note = p.shown()) { picking = Picking(Tr.t("ui.campaign.sellModel"), listOf(name(m) to { who = null; go(Act.Chattel(m.id)) })) } } }
                    if (!recruiting) items(Quartermaster.loadouts(data, w, m), key = { it }) { id ->
                        val kit = data.models.getValue(id).let { d -> (d.weapons + d.gear).filter { k -> k !in m.def(data, w.variant).let { it.weapons + it.gear } } }
                        OptionRow(Tr.t("ui.campaign.loadout", "kit" to kit.joinToString(", ") { shownRule(data, it) }), enabled = !busy) { go(Act.Loadout(m.id, id)) }
                    }
                    items(offers.filter { o -> o.id.startsWith("fireteam") }, key = { it.id }) { o -> OptionRow(shownRule(data, o.id), info = o.id, enabled = o.allowed && !busy) { go(Act.Team(m.id, o.id)) } }
                    if (m.upgrades.any { it.id.startsWith("fireteam") }) item { OptionRow(Tr.t("ui.campaign.noTeam"), enabled = !busy) { go(Act.Team(m.id)) } }
                    buying(offers.filter { it.allowed && !it.id.startsWith("fireteam") }.map { it.id }, m.id)
                    items(offers.filter { !it.allowed && !it.id.startsWith("fireteam") }, key = { it.id }) { o -> OptionRow(shownRule(data, o.id.substringBefore('@')), enabled = false, note = o.reason) {} }
                }
                tab == "hire" -> items(entries, key = { it }) { id ->
                    val p = remember(desk, id) { Quartermaster.hirePrice(data, w, id) }
                    OptionRow(Rosters.displayName(data, w.variant, id), Modifier.testTag("desk.hire"), enabled = !busy && p.ducats <= w.strongbox && p.glory <= w.glory, note = p.shown()) { go(Act.Hire(id)) }
                }
                tab == "arsenal" -> { if (w.arsenal.isEmpty()) item { Text(Tr.t("ui.campaign.arsenal.none"), color = P.ash, fontSize = 13.sp) }; items(w.arsenal, key = { it.uid }) { Piece(it, null) } }
                tab == "buy" -> {
                    if (GIFT in w.perks) item { OptionRow(Tr.t("ui.campaign.gift"), Modifier.testTag("desk.gift")) {
                        picking = Picking(Tr.t("ui.campaign.gift"), stock.filter { "GLORY" in tags(it) }.map { id -> shownRule(data, id) to { go(Act.Buy(id, gift = true)) } })
                    } }
                    buying(stock, null)
                }
                else -> {
                    if (!recruiting) items(w.fallen, key = { it.id }) { f ->
                        val p = Quartermaster.returns(data, w, f) ?: return@items
                        OptionRow(Tr.t("ui.campaign.raise", "m" to name(f)), Modifier.testTag("desk.raise"), enabled = !busy && p.ducats <= w.strongbox, note = p.shown()) { go(Act.Raise(f.id)) }
                    }
                    items(w.models, key = { it.id }) { x -> ModelRow(w, x) { who = x.id } }
                }
            }
        }
        TacticalButton(Tr.t("campaign.opt.done"), onDone, Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("desk.done"), enabled = !busy)
    }
    picking?.let { p ->
        AlertDialog(
            onDismissRequest = { picking = null }, title = { Text(p.title) }, containerColor = P.slate,
            text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) { for ((t, f) in p.options) OptionRow(t, Modifier.testTag("desk.pick")) { picking = null; f() } } },
            confirmButton = { TextButton({ picking = null }) { Text(Tr.t("ui.close")) } },
        )
    }
    card?.let { ItemInfoDialog(data, it) { card = null } }
}
