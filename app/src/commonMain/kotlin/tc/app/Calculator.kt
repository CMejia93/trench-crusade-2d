package tc.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import tc.engine.data.GameData
import tc.engine.data.ModelDef
import tc.engine.data.Stat
import tc.engine.data.WeaponDef
import tc.engine.data.WeaponKind
import tc.engine.dice.AttackOdds
import tc.engine.i18n.Names
import tc.engine.i18n.Tr
import tc.engine.roster.Rosters
import tc.engine.rules.AttackContext
import tc.engine.rules.CalcResult
import tc.engine.rules.Calculator
import tc.engine.rules.Explain
import tc.engine.rules.ExplainRefs
import tc.engine.rules.RangeBand
import tc.engine.rules.Resolver
import tc.engine.sim.OddsCache
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.TimeSource

/** BUILD-24: what can be true of the attack; [kind]: only for that kind of attack (null: both). In melee, cover is a Defended Obstacle (Rulebook p.21). */
internal enum class Situation(val id: String, val kind: WeaponKind? = null) {
    LONG("long", WeaponKind.RANGED), COVER("cover"), TARGET_DOWN("targetDown"), TARGET_ACTIVATED("targetActivated"), ATTACKER_DOWN("attackerDown"),
    DIVING("diving", WeaponKind.MELEE), CHARGED("charged", WeaponKind.MELEE);

    fun fits(k: WeaponKind) = kind == null || kind == k
    val label: String get() = Tr.t("ui.calc.sit.$id")
    val tip: String get() = Tr.t("ui.calc.sit.$id.tip")
}

/** What the attacker does with the target's Blood Markers. */
internal enum class Spend(val id: String) { NONE("none"), DICE("dice"), BLOODBATH("bloodbath") }

/** The Blood Markers of a duel: [target] on the target and how they are spent, [attacker] of the attacker's own spent against its Success Roll. */
internal data class Blood(val target: Int = 0, val spend: Spend = Spend.NONE, val attacker: Int = 0)

/** The number the matchup grid shows. */
internal enum class Metric(val key: String, val of: (AttackOdds) -> Double) {
    OUT("explain.out_of_action_2", { it.pOutOfAction.toDouble() }), DOWN("explain.down_or_worse_2", { it.pDownOrWorse.toDouble() }),
    WOUND("explain.wound", { it.pWound.toDouble() }), HIT("explain.hit_label", { it.pHit.toDouble() }),
}

/** BUILD-24: the odds calculator's choices, and its numbers, all of them the engine's ([Resolver] and [OddsCache]). [arms]: what a model can buy, by its id ([Rosters.arms]). */
internal class CalculatorState(val data: GameData, private val arms: suspend (String) -> List<String> = { Rosters.arms(data, it) }) {
    class GridRow(val attacker: ModelDef, val weapon: WeaponDef)

    /** Every model, one faction after another. */
    val models: List<ModelDef> = data.models.values.groupBy { it.faction }.values.flatten()
    /** The models with a weapon in their profile, and those that buy theirs (APP-181): only a Mercenary with fixed kit buys none. */
    val attackers: List<ModelDef> = models.filter { weaponsOf(it).isNotEmpty() || !Rosters.fullyFixed(it) }
    /** The grid's rows: profile weapons only. */
    val rows: List<GridRow> = models.flatMap { m -> weaponsOf(m).map { GridRow(m, it) } }

    var grid by mutableStateOf(false)
    var metric by mutableStateOf(Metric.OUT)
    var on by mutableStateOf(emptySet<Situation>())
    var blood by mutableStateOf(Blood())
    var attacker by mutableStateOf(data.model("janissary"))
        private set
    var weapon by mutableStateOf(data.weapon("siege-jezzail"))
    var target by mutableStateOf(data.model("brazen-bull"))

    /** The weapons a model can attack with: it needs the Characteristic, unless the weapon hits by itself. */
    fun weaponsOf(m: ModelDef): List<WeaponDef> = data.weaponsOf(m).distinctBy { it.id }
        .filter { w -> (if (w.kind == WeaponKind.RANGED) m.ranged else m.melee) != null || w.effects.any { it.stat == Stat.AUTO_HIT } }

    private val buys = mutableStateMapOf<String, List<GridRow>>()
    /** APP-181: the weapons a model can buy, each with the model that carries it (`id+weapon`); none until they are known ([load]). */
    fun boughtBy(m: ModelDef): List<GridRow> = buys[m.id].orEmpty()
    /** Finds out what [m] can buy, the first time it attacks; then kept. */
    suspend fun load(m: ModelDef) {
        if (m.id !in buys) {
            val own = weaponsOf(m).map { it.id }.toSet()
            // a dual-purpose weapon brings its Melee profile too
            buys[m.id] = arms(m.id).flatMap { id -> data.model(Rosters.withKit(data, m.id, id)).let { armed -> weaponsOf(armed).filter { it.id !in own }.map { GridRow(armed, it) } } }
                .distinctBy { it.weapon.id }
        }
        if (attacker.id == m.id) settle()
    }
    /** APP-241: the picked weapon is none of the attacker's own, and whether it can buy it is not known yet. */
    val waiting: Boolean get() = attacker.id !in buys && weaponsOf(attacker).none { it.id == weapon.id }
    /** The attacker as it fights: with the picked weapon bought when its profile has none such. */
    val armed: ModelDef get() = if (weaponsOf(attacker).any { it.id == weapon.id }) attacker else boughtBy(attacker).firstOrNull { it.weapon.id == weapon.id }?.attacker ?: attacker

    /** Another attacker; the weapon stays when the new one has it or can buy it, which may take a moment to know ([waiting]). */
    fun pickAttacker(m: ModelDef) { attacker = m; if (!waiting) settle() }
    private fun settle() {
        val all = weaponsOf(attacker) + boughtBy(attacker).map { it.weapon }
        weapon = all.firstOrNull { it.id == weapon.id } ?: all.firstOrNull() ?: return
    }
    fun toggle(s: Situation) { on = if (s in on) on - s else on + s }
    /** A cell of the grid as a duel. */
    fun open(row: GridRow, d: ModelDef) { attacker = row.attacker; weapon = row.weapon; target = d; grid = false }

    /** The markers a Bloodbath takes: 6, or 3 from a target that is Down. */
    val bloodbathCost: Int get() = if (Situation.TARGET_DOWN in on) 3 else 6
    /** Why the duel cannot be worked out, or null. */
    val problem: String? get() = if (blood.spend == Spend.BLOODBATH && blood.target < bloodbathCost) Tr.t("ui.calc.blood.need", "n" to bloodbathCost) else null

    /** The attack as the engine takes it; a situation of the other kind of attack is left out. */
    fun context(a: ModelDef, w: WeaponDef, d: ModelDef, on: Set<Situation>, blood: Blood = Blood()): AttackContext {
        fun has(s: Situation) = s in on && s.fits(w.kind)
        val dice = when (blood.spend) { Spend.NONE -> 0; Spend.DICE -> blood.target; Spend.BLOODBATH -> blood.target - if (has(Situation.TARGET_DOWN)) 3 else 6 }
        return AttackContext(
            a.key, w.id, d.id, range = if (has(Situation.LONG)) RangeBand.LONG else RangeBand.SHORT, targetInCover = has(Situation.COVER),
            targetDown = has(Situation.TARGET_DOWN), attackerDown = has(Situation.ATTACKER_DOWN), attackerCharged = has(Situation.CHARGED),
            bloodbath = blood.spend == Spend.BLOODBATH, targetActivated = has(Situation.TARGET_ACTIVATED), divingCharge = has(Situation.DIVING),
            targetLiving = "DEMONIC" !in d.keywords && "BLACK GRAIL" !in d.keywords,
            hitAdjust = -blood.attacker, hitParts = if (blood.attacker == 0) emptyList() else listOf(Tr.t("ui.calc.blood.taken") to -blood.attacker),
            injParts = if (dice == 0) emptyList() else listOf(Tr.t("ui.calc.blood.added") to dice),
        )
    }
    /** The duel on the screen; only while there is no [problem]. */
    fun duel(): CalcResult = Calculator.duel(data, context(armed, weapon, target, on, blood))

    private val cache = OddsCache(data)
    fun cellOdds(row: GridRow, d: ModelDef, on: Set<Situation>): AttackOdds = cache.odds(Resolver.resolve(data, context(row.attacker, row.weapon, d, on)).spec)
    fun rowOdds(row: GridRow, on: Set<Situation>): List<AttackOdds> = models.map { d -> cellOdds(row, d, on) }

    private var table: Pair<Set<Situation>, SnapshotStateList<List<AttackOdds>?>>? = null
    /** The grid's numbers in the current situation, a row at a time (null: not worked out yet); kept until the situation changes. */
    fun table(): SnapshotStateList<List<AttackOdds>?> =
        table?.takeIf { it.first == on }?.second ?: mutableStateListOf<List<AttackOdds>?>().also { t -> t.addAll(rows.map { null }); table = on to t }
}

/** "58.3%"; a chance just short of certain never reads 100%. */
internal fun oddsPct(p: Double): String = Tr.pct(if (p < 1.0) minOf(p, 0.999) else p)

/** The same chance as "1 in 4.2". */
internal fun oneIn(p: Double): String = when {
    p <= 0.0 -> Tr.t("ui.calc.never")
    p >= 0.9995 -> Tr.t("ui.calc.always")
    else -> Tr.t("ui.calc.oneIn", "n" to (if (1 / p < 10) Tr.num(1 / p) else "${(1 / p).roundToInt()}"))
}

private fun signed(n: Int) = if (n >= 0) "+$n" else "$n"
/** A model in the grid, with its faction's mark: some are in several factions under one name. */
internal fun gridName(m: ModelDef) = factionIcon(m.faction) + " " + Names.model(m)
private fun kindName(k: WeaponKind) = Tr.t(if (k == WeaponKind.RANGED) "resolver.ranged" else "resolver.melee")

/**
 * BUILD-24: the odds calculator, on Android and the web alike: a duel (one weapon against one model, in a situation, with Blood Markers) and the matchup
 * grid (every weapon against every model). In landscape a duel's choices are on the left and its odds on the right, each scrolling in its own pane.
 */
@Composable
internal fun CalculatorScreen(onBack: () -> Unit) {
    val device = rememberDevice()
    HoldWorker(device)
    val st = remember { CalculatorState(Holder.data, device::armsOf) }
    CalculatorScreen(st, onBack)
}

@Composable
internal fun CalculatorScreen(st: CalculatorState, onBack: () -> Unit) {
    LaunchedEffect(st.attacker.id) { st.load(st.attacker) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = lobbyIsWide(maxWidth, maxHeight)
        val left = (maxWidth * 0.42f).coerceIn(260.dp, 420.dp)
        ScreenFrame(Tr.t("ui.menu.calc"), onBack, actions = {
            Chip(Tr.t("ui.calc.duel"), !st.grid, { st.grid = false }, modifier0 = Modifier.testTag("calc.tab.duel"))
            Chip(Tr.t("ui.calc.grid"), st.grid, { st.grid = true }, modifier0 = Modifier.testTag("calc.tab.grid"))
        }) {
            val body = Modifier.weight(1f).fillMaxWidth().padding(8.dp)
            when {
                st.grid -> GridView(st, body)
                wide -> Row(body, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.width(left).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("calc.setup"), verticalArrangement = Arrangement.spacedBy(6.dp)) { DuelFields(st) }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).testTag("calc.results"), verticalArrangement = Arrangement.spacedBy(8.dp)) { DuelResults(st) }
                }
                else -> Column(body.verticalScroll(rememberScrollState()).testTag("calc.page"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DuelFields(st)
                    Spacer(Modifier.height(4.dp))
                    DuelResults(st)
                }
            }
        }
    }
}

@Composable
private fun ModelField(st: CalculatorState, label: String, picked: ModelDef, from: List<ModelDef>, tag: String, onPick: (ModelDef) -> Unit) = ChoiceBox(
    label, Names.model(picked),
    from.map { m -> Choice(m, Names.model(m), note = priceText(st.data.totalCost(m), st.data.gloryCost(m)), group = factionName(m.faction), selected = m.id == picked.id) },
    onPick, Modifier.fillMaxWidth().testTag(tag),
)

@Composable
private fun DuelFields(st: CalculatorState) {
    ModelField(st, Tr.t("ui.calc.attacker"), st.attacker, st.attackers, "calc.attacker") { st.pickAttacker(it) }
    fun nameOf(w: WeaponDef) = Names.weaponNamed(w.name) + " · " + kindName(w.kind) + if (w.kind == WeaponKind.RANGED && w.range != null) " ${w.range}\"" else ""
    ChoiceBox(
        Tr.t("ui.calc.weapon"), nameOf(st.weapon),
        listOf("ui.calc.weapon.own" to st.weaponsOf(st.attacker), "ui.calc.weapon.buy" to st.boughtBy(st.attacker).map { it.weapon })
            .flatMap { (group, list) -> list.map { Choice(it, nameOf(it), group = Tr.t(group), selected = it.id == st.weapon.id) } },
        { st.weapon = it },
        Modifier.fillMaxWidth().testTag("calc.weapon"),
    )
    ModelField(st, Tr.t("ui.calc.target"), st.target, st.models, "calc.target") { st.target = it }
    Label(Tr.t("ui.calc.situation"))
    SituationChips(st, st.weapon.kind)
    val tips = Situation.entries.filter { it in st.on && it.fits(st.weapon.kind) }.map { it.tip }
    Text(tips.ifEmpty { listOf(Tr.t(if (st.weapon.kind == WeaponKind.RANGED) "ui.calc.hint.ranged" else "ui.calc.hint.melee")) }.joinToString("\n"), color = P.ash, fontSize = 12.sp, lineHeight = 15.sp)
    Label(Tr.t("ui.calc.blood"))
    val counts = 0..6
    val b = st.blood
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceBox(Tr.t("ui.calc.blood.target"), "${b.target}", counts.map { Choice(it, "$it", selected = it == b.target) }, { st.blood = b.copy(target = it) }, Modifier.weight(1f).testTag("calc.blood.target"))
        ChoiceBox(
            Tr.t("ui.calc.blood.spend"), Tr.t("ui.calc.blood.spend.${b.spend.id}"), Spend.entries.map { Choice(it, Tr.t("ui.calc.blood.spend.${it.id}"), selected = it == b.spend) },
            { st.blood = b.copy(spend = it) }, Modifier.weight(2f).testTag("calc.blood.spend"),
        )
    }
    ChoiceBox(Tr.t("ui.calc.blood.attacker"), "${b.attacker}", counts.map { Choice(it, "$it", selected = it == b.attacker) }, { st.blood = b.copy(attacker = it) }, Modifier.fillMaxWidth().testTag("calc.blood.attacker"))
    Text(Tr.t("ui.calc.blood.note"), color = P.ash, fontSize = 12.sp, lineHeight = 15.sp)
}

/** The situation's chips; those of the other [kind] of attack are off (null: every chip, for the grid). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SituationChips(st: CalculatorState, kind: WeaponKind?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (s in Situation.entries) {
            val fits = kind == null || s.fits(kind)
            Chip(s.label, s in st.on && fits, { st.toggle(s) }, enabled = fits, modifier0 = Modifier.testTag("calc.sit.${s.id}"))
        }
    }
}

@Composable
private fun DuelResults(st: CalculatorState) {
    val problem = st.problem
    if (problem != null) { Text(problem, color = P.amber, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("calc.problem")); return }
    if (st.waiting) { Text(Tr.t("ui.campaign.working"), color = P.ash, fontSize = 14.sp, modifier = Modifier.testTag("calc.waiting")); return }
    val r = remember(st.armed.key, st.weapon, st.target, st.on, st.blood, Tr.lang) { st.duel() }
    val spec = r.resolved.spec
    val a = Names.model(st.attacker); val d = Names.model(st.target); val w = Names.weaponNamed(st.weapon.name)
    val dice = if (spec.autoHit) Tr.t("ui.calc.autoHit") else Tr.t("ui.calc.hitDice", "n" to signed(spec.hitNet))
    Text(
        Tr.t("ui.calc.headline", "attacker" to a, "weapon" to w, "target" to d, "dice" to dice, "injury" to signed(spec.injDice), "mod" to signed(spec.injMod)),
        color = P.bone, fontSize = 14.sp, modifier = Modifier.testTag("calc.headline"),
    )
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Meter(Metric.HIT, r.odds, P.moss, Modifier.weight(1f).fillMaxHeight())
        Meter(Metric.WOUND, r.odds, P.moss, Modifier.weight(1f).fillMaxHeight(), Tr.t("ui.calc.woundNote"))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Meter(Metric.DOWN, r.odds, P.amber, Modifier.weight(1f))
        Meter(Metric.OUT, r.odds, P.crimson, Modifier.weight(1f))
    }
    if (r.resolved.targetHasTough) Text(
        Tr.t("ui.calc.tough", "target" to d, "p" to oddsPct(Metric.DOWN.of(r.odds))), color = P.amber, fontSize = 13.sp,
        modifier = Modifier.fillMaxWidth().panel().padding(8.dp).testTag("calc.tough"),
    )
    listOf(st.attacker, st.target).distinctBy { it.id }.filter { it.unmodeled.isNotEmpty() }.forEach {
        Text(Tr.t("roster.not_simulated", "dName" to it.name, "v" to it.unmodeled.joinToString("; ")), color = P.ash, fontSize = 12.sp)
    }
    var info by remember { mutableStateOf<String?>(null) }
    val how = remember(r) {
        val on = Situation.entries.filter { it in st.on && it.fits(st.weapon.kind) }.map { it.label }
        ExplainRefs(st.data).fill(Explain.attack(Tr.t("ui.info.how.title"), on, r.resolved, r.odds))
    }
    ExplanationView(how, Modifier.testTag("calc.how")) { info = it }
    Text(Tr.t("ui.menu.rules") + " · " + Tr.n("ui.n.model", st.models.size) + ". " + Tr.t("ui.calc.about"), color = P.ash, fontSize = 12.sp, lineHeight = 15.sp)
    info?.let { ItemInfoDialog(st.data, it) { info = null } }
}

/** One of a duel's four chances: the percentage, the same as "1 in N", and a bar. */
@Composable
private fun Meter(m: Metric, odds: AttackOdds, color: Color, modifier: Modifier, note: String? = null) {
    val p = m.of(odds)
    Column(modifier.panel().padding(horizontal = 10.dp, vertical = 6.dp).testTag("calc.meter.${m.name.lowercase()}")) {
        FitText(Tr.t(m.key).uppercase(), maxSp = 11.sp, minSp = 8.sp, color = P.ash, fontWeight = FontWeight.Bold, style = TIGHT)
        Text(oddsPct(p), color = if (m == Metric.OUT) P.gold else P.bone, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(oneIn(p) + if (note != null) " · $note" else "", color = P.ash, fontSize = 11.sp, lineHeight = 13.sp)
        Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(P.hair)) {
            Box(Modifier.fillMaxWidth(p.toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(color))
        }
    }
}

private val CELL_W = 76.dp
private val CELL_H = 40.dp

@Composable
private fun GridView(st: CalculatorState, modifier: Modifier) {
    val table = remember(st.on) { st.table() }
    // Off the UI thread on Android; on the web, which has one, the page gets a turn after every few cells.
    LaunchedEffect(table) {
        val on = st.on
        var began = TimeSource.Monotonic.markNow()
        st.rows.forEachIndexed { i, row ->
            if (table[i] == null) table[i] = if (!ONE_THREAD) withContext(Dispatchers.Default) { st.rowOdds(row, on) }
            else st.models.map { d -> if (began.elapsedNow() > WORK_SLICE) { delay(1); began = TimeSource.Monotonic.markNow() }; st.cellOdds(row, d, on) }
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SituationChips(st, null)
        ChoiceBox(
            Tr.t("ui.calc.show"), Tr.t(st.metric.key), Metric.entries.map { Choice(it, Tr.t(it.key), selected = it == st.metric) }, { st.metric = it },
            Modifier.widthIn(max = 320.dp).testTag("calc.metric"),
        )
        Text(Tr.t("ui.calc.grid.hint") + " " + Tr.t("ui.calc.grid.own"), color = P.ash, fontSize = 12.sp, lineHeight = 15.sp)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().panel()) {
            val side = if (maxWidth < 600.dp) 132.dp else 240.dp
            val across = rememberScrollState()
            val cell = with(LocalDensity.current) { CELL_W.toPx() }
            // only the columns in view are composed: the whole grid has more than 16,000 cells
            val first by remember(cell) { derivedStateOf { (across.value / cell).toInt() } }
            val inView = ceil((maxWidth - side) / CELL_W).toInt() + 1

            @Composable
            fun line(height: Dp, name: String, content: @Composable (Int) -> Unit) = Row(Modifier.fillMaxWidth().height(height)) {
                Box(Modifier.width(side).fillMaxHeight().background(P.iron).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                    FitText(name, maxSp = 12.sp, minSp = 9.sp, maxLines = 3, color = P.bone, fontWeight = FontWeight.Bold, style = TIGHT)
                }
                Box(Modifier.weight(1f).fillMaxHeight().clipToBounds().wheelAcross(across).horizontalScroll(across)) {
                    Box(Modifier.width(CELL_W * st.models.size).fillMaxHeight()) {
                        for (c in first until minOf(first + inView, st.models.size)) key(c) {
                            Box(Modifier.offset(x = CELL_W * c).width(CELL_W).fillMaxHeight().padding(1.dp), contentAlignment = Alignment.Center) { content(c) }
                        }
                    }
                }
            }
            Column {
                line(52.dp, Tr.t("ui.calc.grid.corner")) { c ->
                    FitText(gridName(st.models[c]), maxSp = 11.sp, minSp = 8.sp, maxLines = 4, color = P.bone, textAlign = TextAlign.Center, style = TIGHT)
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("calc.grid")) {
                    itemsIndexed(st.rows) { i, row ->
                        val name = gridName(row.attacker) + " · " + Names.weaponNamed(row.weapon.name)
                        line(CELL_H, name) { c -> GridCell(st, row, name, st.models[c], table[i]?.get(c)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GridCell(st: CalculatorState, row: CalculatorState.GridRow, name: String, target: ModelDef, odds: AttackOdds?) {
    val p = odds?.let { st.metric.of(it) }
    val says = Tr.t("ui.calc.grid.cell", "attacker" to name, "target" to gridName(target), "p" to (p?.let { oddsPct(it) } ?: "–"))
    Box(
        Modifier.fillMaxSize().clip(RoundedCornerShape(3.dp)).background(P.crimson.copy(alpha = 0.85f * (p ?: 0.0).toFloat().coerceIn(0f, 1f)))
            .clickable(role = Role.Button) { st.open(row, target) }.semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { Text(p?.let { Tr.pct(it, 0) } ?: "–", color = if (p == null) P.muted else P.bone, fontSize = 13.sp, maxLines = 1) }
}
