package tc.engine.roster

import org.junit.jupiter.api.Assumptions.assumeTrue
import tc.engine.data.WeaponKind
import tc.engine.dice.Rng
import tc.engine.dice.SeededRng
import tc.engine.sim.Action
import tc.engine.sim.Game
import tc.engine.sim.GameState
import tc.engine.sim.HeuristicAi
import tc.engine.sim.Personality
import tc.engine.sim.Player
import tc.engine.sim.Simulator
import tc.engine.sim.TestShared
import tc.engine.sim.attackContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test

/** SIM-45: the ACTIONS and kit counted by side over all games, so a list that did not change can be told from one that never uses them. */
private val KIT_ACTIONS = setOf("set-mine", "fortify", "wind-amulet")

/**
 * BUILDER-22 (docs/plans/2026-12-15-builder-22-faction-wide-lows.md): what the models of a template do in its games, and how often each ACTION they could take is taken.
 * Never part of a suite: it runs only with -PtemplateReport=N (games) and -PtradeOnly=id,id. The games are EliteTradeProbe's (seed 11, or others as -PtradeOnly=12:id,id or 11+12:id,id, against the New Antioch horde of the
 * category). Writes engine/build/mechanics-probe.md, and the full log of the first three lost games of each list to engine/build/mechanics-<id>-<game>.txt.
 */
class MechanicsProbe {
    private val data = TestShared.data

    /** Counts, for every model of one side, the Activations in which an ACTION was offered and the ones in which it was taken, and the rules in [mods] that changed its attacks' dice. */
    private class Spy(val ai: HeuristicAi, val side: String, val mods: ConcurrentHashMap<String, Int>, val offered: ConcurrentHashMap<String, Int>, val taken: ConcurrentHashMap<String, Int>, val acts: ConcurrentHashMap<String, Int>, val dashes: ConcurrentHashMap<String, Int>, val kit: ConcurrentHashMap<String, Int>) : Player by ai {
        private var who = -1; private var turn = -1
        private var early = false; private var became = ""
        /** SIM-47: counts the last Dash taken with the Move unspent under what became of it: failed (the Move is lost too), or what the model did next. */
        fun closeDash() { if (early) dashes.merge(became, 1, Int::plus); early = false; closeScore(true) }
        /** SIM-51: the score of the last Dash, until the next ACTION shows whether its Risky roll passed. */
        private var dashScore: Double? = null
        init { ai.onDash = { dashScore = it } }
        private fun closeScore(failed: Boolean) {
            val s = dashScore ?: return; dashScore = null
            if (failed) dashes.merge("any Dash failed", 1, Int::plus)
            if (s < 0.1) { dashes.merge("gained nothing", 1, Int::plus); if (failed) dashes.merge("gained nothing and failed", 1, Int::plus) }
        }
        private val seen = HashSet<String>(); private val done = HashSet<String>()
        private fun kind(a: Action): String? = when (a) {
            is Action.Move -> "move"; is Action.Dash -> "dash"; is Action.Charge -> "charge"; is Action.Retreat -> "retreat"
            is Action.Shoot -> "shoot ${a.weaponId}"; is Action.Fight -> "fight ${a.weaponId}"; is Action.Cast -> "act ${a.spell}"; Action.End -> null
        }
        override fun pickAction(g: GameState, legal: List<Action>, rng: Rng): Action {
            val m = g.active!!; val name = "${m.slot} ${m.def.id}"
            if (m.id != who || g.turn != turn) { closeDash(); who = m.id; turn = g.turn; seen.clear(); done.clear(); acts.merge(name, 1, Int::plus) }
            for (k in legal.mapNotNullTo(HashSet()) { kind(it) }) if (seen.add(k)) offered.merge("$name|$k", 1, Int::plus)
            if (!g.act.ended) closeScore(false)
            val a = ai.pickAction(g, legal, rng)
            if (early && !g.act.ended) became = when { a is Action.Charge -> "charged"; became == "charged" -> became; a is Action.Move -> "moved"; became == "moved" -> became; else -> "neither" }
            if (a is Action.Dash && !g.act.dashed) dashes.merge("all", 1, Int::plus)
            if (a is Action.Dash && !g.act.dashed && !g.act.movedOrCharged && legal.any { it is Action.Move }) { early = true; became = "failed" }
            if (a is Action.Cast && a.spell in KIT_ACTIONS) kit.merge("$side ${a.spell}", 1, Int::plus)
            val hit = when (a) { is Action.Shoot -> if (a.at == null) a.weaponId to a.targetId else null; is Action.Fight -> a.weaponId to a.targetId; else -> null }
            if (hit != null) {
                val w = g.data.weapon(hit.first); val ctx = g.attackContext(m, w, g.model(hit.second)); val spec = g.cache.get(ctx).first.spec
                val how = "$side ${if (w.kind == WeaponKind.RANGED) "shots" else "blows"}"
                mods.merge(how, 1, Int::plus)
                if (spec.autoHit) mods.merge("$how: hit without a roll", 1, Int::plus) else mods.merge("$how: at ${"%+d".format(spec.hitNet)} DICE", 1, Int::plus)
                for ((label, _) in ctx.hitParts + ctx.injParts) mods.merge("$how: ${label.replace(Regex("[0-9]+ (model|other)"), "n $1")}", 1, Int::plus)
            }
            kind(a)?.let { if (done.add(it)) taken.merge("$name|$it", 1, Int::plus) }
            return a
        }
    }

    /** BUILDER-22: lists tried against the template they come from, `<template>~<name>`: the same models with some kit moved or changed, to see whether that kit is why the list is weak. */
    private val tries: Map<String, List<Pair<String, String>>> = mapOf(
        // the two HEAVY guns go from Choristers (RANGED -2) to Raiders (+0), whose Heavy Flamethrowers need no roll to hit
        "naval-choir-800-elite-of-the-deep~guns" to listOf(
            "drowned-chorister+hellblade+incendiary-grenade+machine-gun" to "drowned-chorister+hellblade+incendiary-grenade+heavy-flamethrower",
            "drowned-chorister+anti-materiel-rifle-hl+reinforced-armour" to "drowned-chorister+heavy-flamethrower+reinforced-armour",
            "heretic-raider+heavy-flamethrower+shark-tooth-talisman+unholy-relic" to "heretic-raider+machine-gun+shark-tooth-talisman+unholy-relic",
            "heretic-raider+heavy-flamethrower+unholy-relic" to "heretic-raider+anti-materiel-rifle-hl+unholy-relic"),
        // the Punt Gun goes from a Communicant (RANGED -3) to a Castigator (+1)
        "procession-flock-800-elite-shepherds~guns" to listOf(
            "lazarist-communicant+flail-scourge+holy-icon-armour+punt-gun" to "lazarist-communicant+flail-scourge+holy-icon-armour",
            "lazarist-castigator+flail-scourge+medi-kit+standard-armour+warcross" to "lazarist-castigator+trench-knife+medi-kit+standard-armour+punt-gun"),
        // the Communicant goes without the Punt Gun, and nobody else gets it
        "procession-flock-800-elite-shepherds~nogun" to listOf("lazarist-communicant+flail-scourge+holy-icon-armour+punt-gun" to "lazarist-communicant+flail-scourge+holy-icon-armour"),
        // the Automatic Shotgun goes from the Leviathal Chorus (RANGED -2) to a Raider (+0), whose Flamethrower needs no roll to hit
        "naval-choir-700-elite-of-the-deep~guns" to listOf(
            "drowned-chorister+automatic-shotgun+incendiary-grenade+leviathal-chorus+unholy-relic" to "drowned-chorister+flamethrower+incendiary-grenade+leviathal-chorus+unholy-relic",
            "heretic-raider+flamethrower+unseen-advance" to "heretic-raider+automatic-shotgun+unseen-advance"),
        // the Nuns wear Standard Armour, as in tp-700-elite-zealots, instead of Hyssop Weave and the Great Swords
        "tp-cavalcade-700-elite-anointed~armour" to listOf(
            "stigmatic-nun+great-sword-axe+hyssop-weave+martyrdom-pills" to "stigmatic-nun+standard-armour+trench-knife+martyrdom-pills",
            "stigmatic-nun+great-sword-axe+hyssop-weave+incendiary-ammunition" to "stigmatic-nun+standard-armour+trench-knife+incendiary-ammunition",
            "stigmatic-nun+gas-mask+hyssop-weave+misericordia" to "stigmatic-nun+standard-armour+misericordia",
            "stigmatic-nun+blessed-icon+gas-mask+musical-instrument+trench-club" to "stigmatic-nun+blessed-icon+standard-armour+trench-club"),
        // the Nuns (RANGED +1) carry rifles, which the rules do not allow: what more shooting would be worth
        "tp-cavalcade-700-elite-anointed~guns" to listOf(
            "stigmatic-nun+great-sword-axe+hyssop-weave+martyrdom-pills" to "stigmatic-nun+semi-automatic-rifle+martyrdom-pills",
            "stigmatic-nun+great-sword-axe+hyssop-weave+incendiary-ammunition" to "stigmatic-nun+semi-automatic-rifle+incendiary-ammunition",
            "stigmatic-nun+gas-mask+hyssop-weave+misericordia" to "stigmatic-nun+bolt-action-rifle+gas-mask+hyssop-weave",
            "stigmatic-nun+blessed-icon+gas-mask+musical-instrument+trench-club" to "stigmatic-nun+blessed-icon+bolt-action-rifle+musical-instrument"),
        // legal: the Nuns carry Pistols
        "tp-cavalcade-700-elite-anointed~pistols" to listOf(
            "stigmatic-nun+great-sword-axe+hyssop-weave+martyrdom-pills" to "stigmatic-nun+pistol+trench-knife+standard-armour+martyrdom-pills",
            "stigmatic-nun+great-sword-axe+hyssop-weave+incendiary-ammunition" to "stigmatic-nun+pistol+trench-knife+standard-armour+incendiary-ammunition",
            "stigmatic-nun+gas-mask+hyssop-weave+misericordia" to "stigmatic-nun+pistol+gas-mask+hyssop-weave+misericordia"),
        // legal: two of the Nuns are three Pilgrims with rifles
        "tp-cavalcade-700-elite-anointed~rifles" to listOf(
            "stigmatic-nun+great-sword-axe+hyssop-weave+martyrdom-pills" to "trench-pilgrim+bolt-action-rifle",
            "stigmatic-nun+great-sword-axe+hyssop-weave+incendiary-ammunition" to "trench-pilgrim+bolt-action-rifle+standard-armour",
            "" to "trench-pilgrim+bolt-action-rifle+trench-knife"),
        // three Dervishes keep their Siege Jezzails, paid for by leaving out the Assassin and the Wind Amulet
        "sultanate-fidai-700-horde-acolyte-swarm~jezzails" to listOf(
            "sultanate-assassin+trench-club" to "", "azeb-skirmisher+sword-axe+wind-amulet" to "azeb-skirmisher+sword-axe",
            "dervish+~siege-jezzail" to "dervish+~great-sword-axe", "dervish+~siege-jezzail" to "dervish+~great-sword-axe", "dervish+~siege-jezzail" to "dervish+~great-sword-axe"),
    )

    /** The roster of [t], or of the try [id] of it. */
    private fun rosterOf(t: Template, id: String): Roster {
        val r = t.roster(); val swaps = tries[id] ?: return r
        val models = LinkedHashMap(r.models)
        for ((old, new) in swaps) {
            if (new != "") models.merge(new, 1, Int::plus)
            if (old == "") continue
            val key = models.keys.firstOrNull { it.split('+').toSet() == old.split('+').toSet() } ?: error("$id: no $old in ${r.models.keys}")
            if (models.merge(key, -1, Int::plus) == 0) models.remove(key)
        }
        return r.copy(models = models)
    }

    @Test fun probe() {
        val games = System.getProperty("tc.templateReport")?.toIntOrNull(); val only = System.getProperty("tc.tradeOnly")
        assumeTrue(games != null && only != null, "run with -PtemplateReport=N -PtradeOnly=ids")
        val every = Templates.all(data); val sb = StringBuilder()
        val seeds = only!!.substringBefore(':', "11").split('+').map { it.toLong() }
        for (id in only.substringAfter(':').split(',')) for (seed in seeds) {
            val t = every.first { it.id == id.trim().substringBefore('~') }; val roster = rosterOf(t, id.trim())
            val ref = every.first { it.faction == "New Antioch" && it.variant == null && it.category == t.category && it.style == "horde" }
            val offered = ConcurrentHashMap<String, Int>(); val taken = ConcurrentHashMap<String, Int>(); val acts = ConcurrentHashMap<String, Int>(); val mods = ConcurrentHashMap<String, Int>(); val took = ConcurrentHashMap<String, Int>(); val dashes = ConcurrentHashMap<String, Int>(); val kit = ConcurrentHashMap<String, Int>()
            val rs = (0 until games!!).toList().parallelStream().map { i ->
                val a = Rosters.warband(data, roster, "A"); val b = Rosters.warband(data, ref.roster(), "B"); val me = if (i / 2 % 2 == 1) 1 else 0
                val rng = SeededRng(seed * 1_000_003L + i); val log = ArrayList<String>()
                val st = Simulator.newGame(data, TestShared.cache, if (me == 1) b else a, if (me == 1) a else b, aOnLeft = i % 2 == 0, rng = rng, log = log)
                val mine = Spy(HeuristicAi(Personality.BALANCED), "own", mods, offered, taken, acts, dashes, kit)
                val foe = Spy(HeuristicAi(Personality.BALANCED), "enemy", mods, ConcurrentHashMap(), ConcurrentHashMap(), ConcurrentHashMap(), dashes, kit)
                Game(st, if (me == 1) arrayOf(foe, mine) else arrayOf(mine, foe)).play(rng); mine.closeDash(); foe.closeDash()
                st.models.filter { it.side == me }.forEach { took.merge("${it.slot} ${it.def.id}", it.valueTaken, Int::plus) }
                val end = st.models.filter { it.side == me }.joinToString("; ") { "${it.slot} ${it.def.id}: ${if (it.alive) it.status.name else "OUT"}, took ${it.valueTaken}" }
                arrayOf(if (st.winner < 0) 0 else if (st.winner == me) 1 else -1, st.score(1 - me), st.score(me), i, "side $me\n$end\n\n" + log.joinToString("\n"))
            }.toList()
            rs.filter { it[0] == -1 }.take(3).forEach { File("build/mechanics-${id.trim()}-${it[3]}.txt").writeText(it[4] as String) }
            if ('~' in id) sb.append("kit: ${Rosters.cost(data, roster)} ducats (template ${Rosters.cost(data, t.roster())}), ${Rosters.validate(data, roster).filter { it.severity == Severity.ERROR }.ifEmpty { "legal" }}\n")
            fun f(x: Double) = "%.1f".format(Locale.ROOT, x)
            sb.append("## $id vs ${ref.id}: ${rs.count { it[0] == 1 }}-${rs.count { it[0] == 0 }}-${rs.count { it[0] == -1 }}, lost ${rs.sumOf { it[1] as Int } / rs.size}, taken ${rs.sumOf { it[2] as Int } / rs.size} (seed $seed)\n")
            for ((m, n) in acts.entries.sortedBy { it.key.substringBefore(' ').toInt() }.map { it.key to it.value }) {
                val ks = offered.keys.filter { it.substringBefore('|') == m }.sortedByDescending { offered[it] }
                sb.append("$m: ${f(n.toDouble() / games)} Activations a game, took ${f((took[m] ?: 0).toDouble() / games)} ducats; " + ks.joinToString("; ") { "${it.substringAfter('|')} ${f(100.0 * (taken[it] ?: 0) / n)}% (could ${f(100.0 * offered[it]!! / n)}%)" } + "\n")
            }
            sb.append("attacks a game: " + mods.entries.sortedWith(compareBy({ it.key.substringBefore(':') }, { -it.value })).joinToString("; ") { "${it.key} ${f(it.value.toDouble() / games)}" } + "\n")
            sb.append("Dashes, both sides, and what became of those taken with the Move unspent: " + dashes.entries.sortedByDescending { it.value }.joinToString("; ") { "${it.key} ${it.value}" } + "\n")
            sb.append("Uses in all games: " + kit.entries.sortedBy { it.key }.joinToString("; ") { "${it.key} ${it.value}" }.ifEmpty { "none" } + "\n")
            sb.append("\n"); File("build/mechanics-probe.md").writeText(sb.toString())
        }
    }
}
