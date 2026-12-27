package tc.engine.campaign

import kotlinx.serialization.Serializable
import tc.engine.data.GameData
import tc.engine.i18n.Tr
import tc.engine.roster.ForcePick
import tc.engine.roster.Rosters
import tc.engine.sim.ABSOLVED
import tc.engine.sim.GameState
import tc.engine.sim.HalvedForce
import tc.engine.sim.ModelState
import tc.engine.sim.Scenario
import tc.engine.sim.Status
import tc.engine.sim.USED_AT_DEPLOYMENT

@Serializable enum class Outcome(val cvp: Int) { WIN(15), DRAW(10), LOSS(7) }   // Campaign Victory Points, Rulebook p.50

/** A Glorious Deed done in a game. [model]: the campaign model that did it, or null when the deed is the warband's (Hold Your Ground, Trench Raider, Victory or Death). */
@Serializable data class DeedDone(val name: String, val model: Int? = null) {
    /** The Glory Points it brings: 1 (Rulebook p.52), and 2 for Dragon Slayer (VI, p.88). */
    val glory get() = if (name == "Dragon Slayer") 2 else 1
}

/** What a campaign must know of one side of a game that is over, by the ids of its [CampaignModel]s. */
@Serializable
data class MatchReport(
    val outcome: Outcome,
    /** The warband on the other side (Dark Memory and Prominent Scar write its name down, Rulebook p.54). */
    val opponent: String,
    /** The models that played. */
    val force: List<Int>,
    val fled: Boolean = false,
    /** Taken Out of Action: they make their Trauma rolls. */
    val out: List<Int> = emptyList(),
    /** On the battlefield at the end: not Out of Action, in a warband that did not flee (our reading for Knighthood and Glory Hound). */
    val standing: List<Int> = emptyList(),
    /** Gone from the Warband Roster for good by a rule of the game, with their Battlekit: Broken on the Wheel, Law of Hell, a Martyrdom Device Marker detonated by a Writ of Absolution (Rulebook p.75). */
    val gone: List<Int> = emptyList(),
    /** Gone like [gone], but their Battlekit goes to the Arsenal: tortured on an Altar of Torment (Rulebook p.67). */
    val tortured: List<Int> = emptyList(),
    val deeds: List<DeedDone> = emptyList(),
    /** CONSUMABLE Battlekit used in the game, lost at its end (Rulebook p.24): model -> item ids. */
    val used: Map<Int, List<String>> = emptyMap(),
    /** Ducats a rule of the game put in the Strongbox (Fool's Reward). */
    val ducats: Int = 0,
    /** Glory Points a piece of kit earned: the Screaming Skull on a bearer neither Down nor Out of Action at the end (Rulebook p.62). */
    val glory: Int = 0,
) {
    companion object {
        /** Victory or Death (Rulebook pp.79-97): campaign only, for the winner of a scenario that has Glorious Deeds, and worth no Victory Points. */
        const val VICTORY = "Victory or Death"

        /** Side [side] of the finished game [g]: model n of that side is [force] n ([toWarband]). A Trench Companion, past the end of the list, is Battlekit and no model of the roster. */
        fun of(g: GameState, side: Int, force: List<Int>, opponent: String): MatchReport {
            check(g.over) { "the game is not over" }
            val mine = g.models.filter { it.side == side && it.slot in force.indices }
            fun ids(ms: List<ModelState>) = ms.map { force[it.slot] }
            val victims = g.altars.filter { it.owner == side }.mapNotNull { it.victim }
            val fled = g.fledSide == side
            val deeds = g.deeds[side].keys.map { d -> DeedDone(d, g.deedBy[side][d]?.let { id -> mine.firstOrNull { it.id == id } }?.let { force[it.slot] }) } +
                (if (g.winner == side && g.scenario.deedVp.isNotEmpty()) listOf(DeedDone(VICTORY)) else emptyList())
            return MatchReport(
                when (g.winner) { side -> Outcome.WIN; 1 - side -> Outcome.LOSS; else -> Outcome.DRAW }, opponent, force, fled,
                out = ids(mine.filter { !it.alive && !it.freed && ABSOLVED !in it.usedUp }),
                standing = if (fled) emptyList() else ids(mine.filter { it.alive && it.onTable }),
                gone = ids(mine.filter { it.freed && !it.benched && it !in victims || ABSOLVED in it.usedUp }), tortured = ids(mine.filter { it in victims }),
                deeds = deeds, used = mine.associate { force[it.slot] to usedBy(g.data, it) }.filterValues { it.isNotEmpty() }, ducats = g.pocketed[side],
                glory = if (fled) 0 else mine.count { it.status == Status.ACTIVE && it.onTable && "screaming-skull" in it.def.gear },
            )
        }

        private fun usedBy(data: GameData, m: ModelState): List<String> = (m.def.weapons + m.def.gear).distinct().filter { id ->
            val tags = data.weapons[id]?.tags ?: data.rules[id]?.tags ?: return@filter false
            // what is declared as the model is deployed is used in every game it plays (the match reads AMMUNITION and these that way)
            "CONSUMABLE" in tags && ("AMMUNITION" in tags || id in USED_AT_DEPLOYMENT || id in m.usedUp || (id == "shark-tooth-talisman" && "blood-frenzy" in m.usedUp))
        }
    }
}

/** The injury ids a Force must know (the Trauma Table, Rulebook p.54). */
const val EXPENSIVE_TREATMENT = "injury-expensive-treatment"
/** Ducats a model with Expensive Treatment costs each time it plays (Rulebook p.54); they do not count toward the Threshold. */
const val TREATMENT_COST = 10

/**
 * What the warband may send to its game number [game] of [scenario] (Rulebook pp.51-52): the Threshold Value and Field Strength of that game, less what the scenario
 * takes from the [attacker] or the defender. [halveModels]: which half the player chose, where one must be halved.
 */
fun CampaignWarband.forcePick(data: GameData, game: Int, scenario: Scenario, attacker: Boolean = false, halveModels: Boolean = false): ForcePick {
    val rules = scenario.rules.force
    val all = models.map { m ->
        val d = m.def(data, variant)
        val sick = EXPENSIVE_TREATMENT in m.injuries && strongbox < TREATMENT_COST
        ForcePick.Candidate(m.id, m.value, data.totalCost(d) + 30 * data.gloryCost(d), "ELITE" in d.keywords, data.isLeader(d),
            when { m.sitsOut -> Tr.t("force.sits_out", "m" to m.shownName(data, variant)); sick -> Tr.t("force.no_treatment", "m" to m.shownName(data, variant), "n" to TREATMENT_COST); else -> null })
    }
    val ducats = threshold(game); val most = if (rules.fieldStrength) Threshold.fieldStrength(game) else models.size
    val halved = rules.halved == (if (attacker) HalvedForce.ATTACKER else HalvedForce.DEFENDER)
    return when { !halved -> ForcePick(all, ducats, most, rules.eliteFirst); halveModels -> ForcePick.halvedModels(all, ducats, most, rules.eliteFirst); else -> ForcePick.halvedDucats(all, ducats, most, rules.eliteFirst) }
}

/** Ducats the Strongbox pays before the Force plays: the Expensive Treatments. Take them off as the game starts. */
fun CampaignWarband.treatment(force: Collection<Int>): Int = TREATMENT_COST * models.count { it.id in force && EXPENSIVE_TREATMENT in it.injuries }
