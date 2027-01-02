package tc.engine.play

import kotlinx.serialization.Serializable
import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
import tc.engine.data.BookRef
import tc.engine.data.BookRefs
import tc.engine.data.ItemInfo
import tc.engine.data.ModelInfo
import tc.engine.data.RuleInfo
import tc.engine.sim.GameState
import tc.engine.sim.ModelState
import tc.engine.sim.bagpipesAura
import tc.engine.sim.bansheeAura
import tc.engine.sim.mawAura
import tc.engine.sim.shroudDoubling
import tc.engine.sim.urnWhispers
import tc.engine.sim.lustNegates
import tc.engine.sim.onwardAura
import tc.engine.sim.slothAura
import tc.engine.sim.underAuraOfSin
import tc.engine.sim.wrathAura
import tc.engine.platform.concurrentMap

/**
 * APP-43 (docs/plans/2026-12-13-3d-projectiles-and-status-effects.md, E0): what is on a model right now (markers, blessings that last, auras it
 * stands in), read from the engine's own state, so every way of gaining an effect shows without new hooks. The screens draw a row of icons above
 * the model (E1), a pop when an effect comes or goes (E2, [EffectPops]) and the list with its rule text in the unit panel (E3).
 */
@Serializable data class StatusEffect(
    /** Stable id, one per kind of effect ("blood", "aim", "aura-wrath" ...): a pop compares effects by it. */
    val id: String,
    val label: String,
    val kind: Kind,
    /** Markers: how many (0 for effects that are simply on). */
    val count: Int = 0,
    val until: Until = Until.GAME,
    /** Who or what gives it ("Desecrated Saint", "Wind Amulet" ...), empty when it is the model's own state. */
    val source: String = "",
    /** The small symbol drawn for it on the map, the table and in the unit panel. */
    val icon: String = "•",
    /** The rule's name and text as printed (rule-info.json, item-info.json or model-info.json); [text] is empty when none was found. */
    val ruleName: String = label,
    val text: String = "",
    /** APP-66: the page of the books that prints the rule. */
    val src: BookRef? = null,
) {
    enum class Kind { BUFF, DEBUFF, MARKER }
    enum class Until(val key: String) {
        GAME("effect.for_the_game"), TURN("effect.this_turn"), ACTIVATION("effect.this_activation"), NEXT_ACTIVATION("effect.until_the_end_of_its"),
        NEXT_ROLL("effect.until_its_next_success_roll"), NEXT_SHOT("effect.until_its_next_shot"), NEXT_MELEE("effect.until_its_next_melee_attack"),
        MOVE("effect.until_it_moves"), AURA("effect.while_in_range"), SPENT("effect.until_spent"), NEXT_SPELL("effect.until_its_next_spell");
        val words: String get() = Tr.t(key)
    }
    /** "🩸 Blood 3" for a list line. */
    val line: String get() = "$icon $label" + if (count > 0) " $count" else ""
}

object StatusEffects {
    /** Where an effect's rule text is printed: rule-info.json by id, item-info.json by item id (first rule, or the one named), or a model's printed ability. */
    internal sealed interface Src { val name: String? }
    internal data class Rule(val id: String, override val name: String? = null) : Src
    internal data class Item(val id: String, override val name: String? = null) : Src
    internal data class Printed(override val name: String) : Src

    /** Every effect id and where its rule is printed (the test checks each has a text). */
    internal val SOURCES: Map<String, Src> = linkedMapOf(
        "blessing" to Rule("blessing-markers"), "blood" to Rule("blood-markers"), "infection" to Rule("infection-markers"), "sin" to Rule("sin-markers"),
        "aim" to Printed("Aim ACTION"), "blood-frenzy" to Item("shark-tooth-talisman", "Blood Frenzy"), "black-heart" to Rule("black-heart"),
        "sacrament" to Rule("ammunition-sacrament"), "acedia" to Rule("charm-of-acedia"), "fortified" to Printed("Fortify ACTION"), "dug-in" to Rule("dug-in"),
        "diving" to Rule("diving-charge"), "element" to Rule("mastery-of-elements"), "wind" to Item("wind-amulet"),
        "aura-wrath" to Rule("seething-heat"), "aura-onward" to Printed("Onward Christian Soldiers!"), "aura-bagpipes" to Rule("bagpipes-aura"),
        "undying" to Rule("undying"), "defiant" to Rule("defiant"), "tough-spent" to Rule("tough-keyword"), "sandstorm" to Item("banner-of-desert-wind", "Sandstorm"), "lured" to Rule("call-of-the-flesh"),
        "aura-lust" to Rule("penetrating-gaze"), "aura-sloth" to Rule("soporific-smog"), "aura-sin" to Rule("aura-of-sin"),
        "aura-banshee" to Rule("barbed-wire-banshee-aura"), "aura-whispers" to Item("urn-of-bitter-ashes", "Sinister Whispers"), "aura-maw" to Rule("maw-of-comparison"),
        "free-spell" to Item("brand-of-moloch", "Infanticide ACTION"), "double-spell" to Item("shroud-of-balak", "Weltschmerz Weave"),
    )

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** The printed name and rules text of effect [id], or null when none is found. */
    internal fun ruleText(id: String): Pair<String, String>? = when (val src = SOURCES[id]) {
        null -> null
        is Rule -> RuleInfo.text(src.id)?.let { (RuleInfo.name(src.id) ?: src.name ?: src.id) to it }
        is Item -> ItemInfo.text(src.id)?.rules?.let { rs -> rs.firstOrNull { r -> src.name != null && norm(r.name) == norm(src.name) } ?: rs.firstOrNull() }?.let { it.name to it.text }
        is Printed -> ModelInfo.find(src.name)?.let { it.name to it.text }
    }
    /** APP-66: the page that prints the rule of effect [id]. */
    internal fun source(id: String): BookRef? = when (val src = SOURCES[id]) {
        null -> null
        is Rule -> BookRefs.item(src.id)
        is Item -> BookRefs.item(src.id)
        is Printed -> ModelInfo.find(src.name)?.src
    }
    private val texts = concurrentMap<String, Pair<String, String>>()
    private val sources: Map<String, BookRef> by lazy { SOURCES.keys.mapNotNull { id -> source(id)?.let { id to it } }.toMap() }

    private fun eff(id: String, label: String, kind: StatusEffect.Kind, icon: String, count: Int = 0, until: StatusEffect.Until = StatusEffect.Until.GAME, source: String = ""): StatusEffect {
        val t = texts.getOrPut("${Tr.lang}:$id") { ruleText(id) ?: (label to "") }
        return StatusEffect(id, label, kind, count, until, source, icon, t.first, t.second, sources[id])
    }

    /** The Black Heart armed for the active model's next Success Roll (your side only: the AI decides at the roll, and its cast is a pop). */
    fun blackHeart(): StatusEffect = eff("black-heart", Tr.t("effect.armed", "rule" to Names.rule("Black Heart")), StatusEffect.Kind.BUFF, "♥", until = StatusEffect.Until.NEXT_ROLL)

    /**
     * Everything on [m] now, buffs first, then markers, then debuffs. [blackHeartArmed]: your Black Heart is armed for this (active) model.
     * Reads only state, so it is cheap enough to fill every snapshot.
     */
    fun of(g: GameState, m: ModelState, blackHeartArmed: Boolean = false): List<StatusEffect> {
        if (!m.alive || m.inside) return emptyList()
        val B = StatusEffect.Kind.BUFF; val D = StatusEffect.Kind.DEBUFF; val M = StatusEffect.Kind.MARKER
        val active = g.active?.id == m.id
        val out = ArrayList<StatusEffect>()
        // markers (Rulebook p.14; Black Grail p.6; Court p.6)
        if (m.blessing > 0) out += eff("blessing", Tr.t("effect.blessing"), B, "✦", m.blessing, StatusEffect.Until.SPENT)
        if (m.blood > 0) out += eff("blood", Tr.t("effect.blood"), D, "🩸", m.blood, StatusEffect.Until.SPENT)
        if (m.infection > 0) out += eff("infection", Tr.t("effect.infection"), D, "☣", m.infection, StatusEffect.Until.SPENT)
        if (m.sin > 0) out += eff("sin", Tr.t("effect.sin"), M, "☠", m.sin, StatusEffect.Until.SPENT)
        // the active model's own Activation (Aim: +2 DICE on its Ranged Attacks for the rest of the Activation, New Antioch p.21 Sniper Priest)
        if (active && g.act.aimed) out += eff("aim", Tr.t("effect.aim"), B, "⌖", until = StatusEffect.Until.ACTIVATION)
        if (active && g.act.bloodFrenzy) out += eff("blood-frenzy", Tr.t("effect.blood_frenzy"), B, "🦈", until = StatusEffect.Until.ACTIVATION, source = Tr.t("effect.text", "rule" to Names.rule("Shark Tooth Talisman")))
        if (active && blackHeartArmed) out += blackHeart()
        // blessings that last
        m.sacrament?.let { s -> out += eff("sacrament", Tr.t("effect.sacrament", "s" to s), B, "✝", until = StatusEffect.Until.NEXT_ACTIVATION, source = Names.modelNamed("Ammo Monk")) }
        if (m.acedia) out += eff("acedia", Tr.t("effect.text", "rule" to Names.rule("Charm of Acedia")), B, "☾", until = StatusEffect.Until.NEXT_ROLL)
        if (m.fortified) {
            val dug = g.data.weaponsOf(m.def).any { it.id.startsWith("shovel") || it.id == "marid-shovel" }
            out += eff(if (dug) "dug-in" else "fortified", Tr.t("effect.fortified_cover"), B, "⛨", until = StatusEffect.Until.MOVE)
        }
        if (m.divingBonus) out += eff("diving", Tr.t("effect.diving_charge"), B, "⤓", until = StatusEffect.Until.NEXT_MELEE)
        m.element?.let { e -> out += eff("element", Tr.t("effect.element", "v" to (e.lowercase().replaceFirstChar { it.uppercase() })), B, "🜂") }
        if (m.windActive) out += eff("wind", Tr.t("effect.text", "rule" to Names.rule("Wind Amulet")), B, "≋", until = StatusEffect.Until.ACTIVATION, source = Tr.t("effect.text", "rule" to Names.rule("Wind Amulet")))
        // auras the model stands in (the same helpers the resolver uses)
        if (g.wrathAura(m) != 0) out += eff("aura-wrath", Tr.t("effect.text", "rule" to Names.rule("Seething Heat")), B, "▲", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Desecrated Saint")))
        if (g.onwardAura(m)) out += eff("aura-onward", Tr.t("effect.text", "rule" to Names.rule("Onward Christian Soldiers!")), B, "✠", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Trench Cleric")))
        if (g.urnWhispers(m)) out += eff("aura-whispers", Tr.t("effect.text", "rule" to Names.rule("Sinister Whispers")), B, "☽", until = StatusEffect.Until.AURA, source = Tr.t("effect.text", "rule" to Names.rule("Urn of the Bitter Ashes")))
        // the active model's spells: Brand of Moloch (the next Goetic Spell costs no Sin) and the Shroud of Balak (one spell may be cast twice)
        if (active && g.act.freeSpell) out += eff("free-spell", Tr.t("effect.free_spell", "rule" to Names.rule("Brand of Moloch")), B, "✧", until = StatusEffect.Until.NEXT_SPELL, source = Tr.t("effect.text", "rule" to Names.rule("Brand of Moloch")))
        if (active && g.shroudDoubling(m)) out += eff("double-spell", Tr.t("effect.double_spell", "rule" to Names.rule("Shroud of Balak")), B, "⟳", until = StatusEffect.Until.ACTIVATION, source = Tr.t("effect.text", "rule" to Names.rule("Shroud of Balak")))
        if (g.bagpipesAura(m)) out += eff("aura-bagpipes", Tr.t("effect.text", "rule" to Names.rule("Bagpipes")), B, "♪", until = StatusEffect.Until.AURA, source = Tr.t("effect.text", "rule" to Names.rule("Bagpipes")))
        // spent or harmful
        if (m === g.dragon) {   // VI (Rulebook p.87-88)
            val h = g.scene.hunt
            if (h.undying > 0) out += eff("undying", Tr.t("effect.undying", "rule" to Names.rule("Undying")), M, "♾", h.undying)
            if (h.defiant) out += eff("defiant", Tr.t("effect.text", "rule" to Names.rule("Defiant")), B, "♜")
        }
        if (m.toughUsed) out += eff("tough-spent", Tr.t("effect.tough_spent"), M, "✚", until = StatusEffect.Until.GAME)
        if (m.sandstorm) out += eff("sandstorm", Tr.t("effect.sandstorm"), D, "≈", until = StatusEffect.Until.ACTIVATION, source = Tr.t("effect.text", "rule" to Names.rule("Banner of Desert Wind")))
        m.lured?.let { c -> out += eff("lured", Tr.t("effect.lured"), D, "⇢", until = StatusEffect.Until.TURN, source = c.def.name) }
        if (g.lustNegates(m)) out += eff("aura-lust", Tr.t("effect.text", "rule" to Names.rule("Penetrating Gaze")), D, "◉", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Desecrated Saint")))
        if (g.slothAura(m)) out += eff("aura-sloth", Tr.t("effect.text", "rule" to Names.rule("Soporific Smog")), D, "☁", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Desecrated Saint")))
        if (g.bansheeAura(m)) out += eff("aura-banshee", Tr.t("effect.text", "rule" to Names.rule("Barbed Wire Banshee")), D, "⚡", until = StatusEffect.Until.AURA, source = Tr.t("effect.text", "rule" to Names.rule("Barbed Wire Banshee")))
        if (g.mawAura(m)) out += eff("aura-maw", Tr.t("effect.text", "rule" to Names.rule("Maw of Comparison")), D, "◔", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Desecrated Saint")))
        if (g.underAuraOfSin(m)) out += eff("aura-sin", Tr.t("effect.text", "rule" to Names.rule("Aura of Sin")), D, "⛧", until = StatusEffect.Until.AURA, source = Tr.t("effect.text_2", "model" to Names.modelNamed("Desecrated Saint")))
        return out.sortedBy { it.kind.ordinal }
    }

    /**
     * The view with your armed Black Heart shown (or no longer shown) on your active model: arming it is a tap that takes no snapshot, so the
     * screen applies it to the view it has. Returns [v] itself when nothing changes.
     */
    fun withBlackHeart(v: ViewState, armed: Boolean): ViewState {
        val a = v.models.firstOrNull { it.id == v.activeId } ?: return v
        val has = a.effects.any { it.id == "black-heart" }
        if (!a.mine || has == armed) return v
        val e = if (armed) (a.effects + blackHeart()).sortedBy { it.kind.ordinal } else a.effects.filter { it.id != "black-heart" }
        return v.copy(models = v.models.map { if (it.id == a.id) it.copy(effects = e) else it })
    }

    /**
     * APP-60: the icons to draw over [m] while [anim] plays at progress [t]. A model hit by the playing Strike keeps the row it had ([held], the
     * effects of the view before the blow) until the blow lands ([FxPose.impactAt]), so an icon never shows before the hit that gives it; every
     * other model, and the target once the blow has landed, shows its current effects.
     */
    fun rowFor(m: ModelView, held: List<StatusEffect>?, anim: tc.engine.sim.Motion?, t: Float): List<StatusEffect> =
        if (held != null && anim is tc.engine.sim.Motion.Strike && anim.target == m.id && t < FxPose.impactAt(anim.fx)) held else m.effects

    /** At most [max] icons for the row over a model, buffs first; the rest is counted for a "+n". */
    fun shown(effects: List<StatusEffect>, max: Int = 4): Pair<List<StatusEffect>, Int> =
        if (effects.size <= max) effects to 0 else effects.take(max - 1) to effects.size - (max - 1)

    /** One change between two lists of a model's effects: gained (or its count went up) or lost (or its count went down). */
    data class Change(val effect: StatusEffect, val gained: Boolean, val delta: Int) {
        /** The pop's text: "+1 🩸", "⌖ Aim", "-2 ✦". */
        val text: String get() = when {
            effect.count > 0 || delta != 0 && !gained -> (if (gained) "+" else "-") + "${maxOf(1, kotlin.math.abs(delta))} ${effect.icon}"
            else -> "${effect.icon} ${effect.label}"
        }
    }

    /** What changed from [old] to [new] (one model): new ids and higher counts are gains, missing ids and lower counts are losses. */
    fun changes(old: List<StatusEffect>, new: List<StatusEffect>): List<Change> {
        val before = old.associateBy { it.id }; val after = new.associateBy { it.id }
        val out = ArrayList<Change>()
        for (e in new) {
            val o = before[e.id]
            if (o == null) out += Change(e, true, e.count)
            else if (e.count > o.count) out += Change(e, true, e.count - o.count)
            else if (e.count < o.count) out += Change(e, false, o.count - e.count)
        }
        for (o in old) if (o.id !in after) out += Change(o, false, o.count)
        return out
    }
}

/**
 * APP-43 E2: the pops played once over a model when an effect comes or goes. The screen hands it every new [ViewState] ([see]); it diffs each
 * model's effects with the last view it saw and starts one pop per change. A view seen again, or a later view with the same effects, starts
 * nothing, so a change never plays twice. The first view only sets the baseline. A model hit by the attack playing gets its pops when the blow
 * lands (APP-51's dice timeline, [FxPose.impactAt]); an AI or player Black Heart cast (seen only as its `Motion.Special`) gives its model a pop.
 */
class EffectPops(val popMs: Long = POP_MS) {
    data class Pop(val id: Int, val modelId: Int, val text: String, val kind: StatusEffect.Kind, val gained: Boolean, val startMs: Long)

    private var last: Map<Int, List<StatusEffect>>? = null
    private val pops = ArrayList<Pop>()
    private var nextId = 1
    private var lastFx = -1
    /** APP-60: the effects a model hit by the Strike [heldFx] had before the blow, drawn until it lands ([row]). */
    private var heldFx = -1
    private var heldModel = -1
    private var heldEffects: List<StatusEffect>? = null
    /** Bumped whenever a pop is added: a screen restarts its frame clock on it. */
    var version = 0; private set

    fun see(view: ViewState, fx: Fx? = null, fxStartMs: Long? = null, nowMs: Long) {
        val now = view.models.associate { it.id to it.effects }
        val before = last
        last = now
        val firstId = nextId
        fun add(model: Int, c: StatusEffects.Change, at: Long) { pops += Pop(nextId++, model, c.text, c.effect.kind, c.gained, at) }
        if (fx != null && fx.id != lastFx) {
            lastFx = fx.id
            val mo = fx.motion
            if (mo is tc.engine.sim.Motion.Special && mo.spell == "black-heart" && !mo.failed)
                pops += Pop(nextId++, mo.actor, Tr.t("effect.text_3", "rule" to Names.rule("Black Heart")), StatusEffect.Kind.BUFF, true, fxStartMs ?: nowMs)
        }
        if (before != null) for ((id, effs) in now) {
            val cs = StatusEffects.changes(before[id].orEmpty(), effs)
            if (cs.isEmpty()) continue
            val mo = fx?.motion
            // APP-93: nothing an action changes shows before its dice are done; the target of a Strike also waits for the blow
            val begins = if (fx != null && fxStartMs != null && fx.waitMs > 0) maxOf(nowMs, fxStartMs + fx.waitMs) else nowMs
            val at = if (mo is tc.engine.sim.Motion.Strike && mo.target == id && fxStartMs != null)
                fxStartMs + fx.realAt(fx.waitMs + (FxPose.impactAt(mo.fx) * fx.actMs).toInt()) else begins
            if (mo is tc.engine.sim.Motion.Strike && mo.target == id && fx.id != heldFx) { heldFx = fx.id; heldModel = id; heldEffects = before[id].orEmpty() }
            // an armed Black Heart that was just cast is shown by the cast's own pop, not a second "-♥"
            cs.filterNot { !it.gained && it.effect.id == "black-heart" }.forEach { add(id, it, at) }
        }
        pops.removeAll { nowMs - it.startMs > popMs }
        if (nextId != firstId) version++
    }

    /** APP-285: the action playing goes on at another speed: each pop still to come at [nowMs] comes at [at] of its moment instead. */
    fun retime(nowMs: Long, at: (Long) -> Long) {
        for (i in pops.indices) if (pops[i].startMs > nowMs) { pops[i] = pops[i].copy(startMs = at(pops[i].startMs)); version++ }
    }

    /** The icon row to draw over [m] while [fx] plays at progress [t]: the old row until the blow lands ([StatusEffects.rowFor]). */
    fun row(m: ModelView, fx: Fx?, t: Float): List<StatusEffect> =
        if (fx != null && fx.id == heldFx && m.id == heldModel) StatusEffects.rowFor(m, heldEffects, fx.motion, t) else m.effects

    /** The pops showing at [nowMs], each with how far it has played (0..1). */
    fun live(nowMs: Long): List<Pair<Pop, Float>> =
        pops.filter { nowMs >= it.startMs && nowMs - it.startMs <= popMs }.map { it to ((nowMs - it.startMs).toFloat() / popMs) }

    /** Whether a pop is still to play or playing at [nowMs] (the screen keeps redrawing until this is false). */
    fun busy(nowMs: Long): Boolean = pops.any { nowMs - it.startMs <= popMs }

    companion object { const val POP_MS = 600L }
}
