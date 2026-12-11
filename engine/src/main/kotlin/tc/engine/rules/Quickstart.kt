package tc.engine.rules

import tc.engine.dice.Injury
import tc.engine.dice.InjuryOutcome
import tc.engine.dice.RollResult
import tc.engine.dice.SuccessRoll

/**
 * The in-app Quickstart guide: a short, paraphrased walk through the game based on the official Quickstart Rules (v1.1).
 * The Digital Rulebook stays the authority; this is the one-page version a new player reads before a first match.
 *
 * The text is ours (a paraphrase, not a copy of the booklet). The two lookup tables are NOT typed in: they are read off the
 * engine's own [SuccessRoll.classify] and [Injury.classify], so what the guide shows can never drift from what the game does.
 */
sealed interface GuideBlock {
    data class Para(val text: String) : GuideBlock
    data class Bullets(val items: List<String>) : GuideBlock
    /** A small lookup table; [header] names the columns. */
    data class Table(val title: String, val header: List<String>, val rows: List<List<String>>) : GuideBlock
    /** A highlighted remark: how the rule shows up in this app. */
    data class InApp(val text: String) : GuideBlock
}

data class GuideSection(val id: String, val title: String, val blocks: List<GuideBlock>)

object Quickstart {
    /** Rows of "2-6 / 7-11 / 12+" built from the engine's thresholds. */
    fun successTable(): GuideBlock.Table {
        val rows = RollResult.entries.map { r ->
            val sums = (SuccessRoll.BASE..12).filter { SuccessRoll.classify(it) == r }
            val range = if (r == RollResult.CRITICAL) "${sums.first()}+" else "${sums.first()}-${sums.last()}"
            listOf(range, when (r) {
                RollResult.FAILURE -> "Failure"
                RollResult.SUCCESS -> "Success"
                RollResult.CRITICAL -> "Critical Success: +1 INJURY DICE on the attack"
            })
        }
        return GuideBlock.Table("Success Table", listOf("Roll", "Result"), rows)
    }

    /** Rows of "1 or less / 2-6 / 7-8 / 9+" built from the engine's thresholds. */
    fun injuryTable(): GuideBlock.Table {
        val order = listOf(InjuryOutcome.NO_EFFECT, InjuryOutcome.MINOR_HIT, InjuryOutcome.DOWN, InjuryOutcome.OUT_OF_ACTION)
        val totals = -3..16
        val rows = order.map { o ->
            val t = totals.filter { Injury.classify(it) == o }
            val range = when (o) {
                InjuryOutcome.NO_EFFECT -> "${t.last()} or less"
                InjuryOutcome.OUT_OF_ACTION -> "${t.first()}+"
                else -> "${t.first()}-${t.last()}"
            }
            listOf(range, when (o) {
                InjuryOutcome.NO_EFFECT -> "No effect"
                InjuryOutcome.MINOR_HIT -> "Minor Hit: 1 BLOOD MARKER"
                InjuryOutcome.DOWN -> "Down: 1 BLOOD MARKER (2 if already Down) and the model is Down"
                InjuryOutcome.OUT_OF_ACTION -> "Out of Action: the model is removed"
            })
        }
        return GuideBlock.Table("Injury Table", listOf("Total", "Result"), rows)
    }

    val sections: List<GuideSection> by lazy {
        listOf(
            GuideSection("overview", "The game", listOf(
                GuideBlock.Para("Trench Crusade is a skirmish game set in a 1914 where Heaven and Hell are at war. Each player leads a small warband across a cratered no man's land, fighting over relics, ground and each other's lives."),
                GuideBlock.Para("A match is a series of Turns. Every Turn has three phases, always in this order:"),
                GuideBlock.Bullets(listOf("Initiative: decide who activates first.", "Activation: the players take turns moving and fighting with one model at a time.", "Morale: a battered warband may lose its nerve.")),
                GuideBlock.Para("This guide is a summary. When something is unclear, the Digital Rulebook v1.1 is the final word."),
            )),
            GuideSection("turn", "A Turn", listOf(
                GuideBlock.Para("Initiative. The warband with fewer models holds the Initiative and decides whether to activate first or let the enemy go first. With equal numbers, both roll a die and the higher roll takes it."),
                GuideBlock.Para("Activation. The side that goes first picks one of its models and activates it. Then the other side activates one, and so on, back and forth. No model activates twice in a Turn. When one side has run out of models, the other activates what it has left, one after another."),
                GuideBlock.Para("An activation ends when you have taken every action you want, when the model is taken Down, or when it fails a Risky Success Roll. Then it is the opponent's go."),
                GuideBlock.Para("Morale. After the last activation both warbands check Morale (see Morale), and then the next Turn begins."),
                GuideBlock.InApp("When you hold the Initiative the game asks whether you want to activate first or hand it over. The AI always goes first."),
            )),
            GuideSection("actions", "Actions", listOf(
                GuideBlock.Para("An activated model may take each of these actions once, in any order:"),
                GuideBlock.Bullets(listOf(
                    "Move: walk up to your Movement in inches, in any direction, with no roll. Obstacles up to 1\" high are crossed freely. Taller sheer surfaces can be climbed after a Risky Success Roll. Difficult terrain costs double. A Move may not end within 1\" of an enemy: that needs a Charge.",
                    "Charge: pick a visible enemy within 12\". Roll one die and add it to your Movement, then move towards the target. If you finish within 1\" of it you may Fight.",
                    "Retreat: the only way to move a model that starts within 1\" of an enemy. You move up to your Movement and must finish more than 1\" from every enemy. Before you move, the enemy gets a free Fight action with one Melee Weapon. If that takes the retreating model Down or Out of Action, it does not move.",
                    "Dash: an extra move of up to your Movement, taken in addition to a Move, Charge or Retreat. Make a Risky Success Roll first. On a success you move (a dash never charges or retreats). On a failure the activation ends.",
                    "Shoot: a Ranged Attack, from more than 1\" away from any enemy, with a Ranged Weapon. A model cannot Shoot and also Charge or Fight in the same activation, unless the weapon has ASSAULT.",
                    "Fight: a Melee Attack against an enemy within 1\", with a Melee Weapon.",
                    "Other: some models have special actions of their own.",
                )),
                GuideBlock.Para("You can only take one of Move, Charge or Retreat in an activation."),
                GuideBlock.InApp("Tap your model, then a highlighted cell or an action button. A route that crosses danger or Difficult ground is flagged before you confirm, and ↶ takes back the last action."),
            )),
            GuideSection("rolls", "Success Rolls", listOf(
                GuideBlock.Para("Whenever the rules ask for a Success Roll, roll two dice, add them up and read the result off the table."),
                successTable(),
                GuideBlock.Para("+DICE and -DICE. Each +DICE adds one die to the roll, and you keep the two highest. Each -DICE also adds one die, but you keep the two lowest. So +1 DICE is three dice keep high, -2 DICE is four dice keep low."),
                GuideBlock.Para("When a roll has both, cancel them in pairs. +2 and -1 leaves +1."),
                GuideBlock.Para("Risky Success Roll. If you fail one, your model's activation ends immediately and the enemy activates next."),
                GuideBlock.InApp("Before most rolls the sidebar shows the exact modifiers, and the chance of each result, so you can judge the risk first."),
            )),
            GuideSection("ranged", "Ranged attacks", listOf(
                GuideBlock.Bullets(listOf(
                    "Choose a Ranged Weapon and a target that is visible and within the weapon's range.",
                    "Make a Success Roll for the attacker. A failure misses and nothing happens.",
                    "A success hits, so the target takes an Injury Roll. A Critical Success adds +1 INJURY DICE.",
                )),
                GuideBlock.Para("Shooting into melee. If the target is within 1\" of any friendly model, roll a die. On 1-3 the shot must go at one of your own models. On 4-6 you may fire at the enemy. Then the Success Roll is made as usual against whoever was picked."),
                GuideBlock.Bullets(listOf(
                    "Elevated: +1 DICE if the shooter stands at least 3\" higher than the target.",
                    "Cover: -1 DICE if the target is in cover. That means touching a terrain piece at least ½\" high and as wide as its base, lying between it and the shooter.",
                    "Long range: -1 DICE if the target is further than half the weapon's maximum range.",
                )),
                GuideBlock.InApp("If a shot strays you choose which of your own models takes it, among those the weapon could reach. If none can, the attack fails."),
            )),
            GuideSection("melee", "Melee attacks", listOf(
                GuideBlock.Bullets(listOf(
                    "Choose a Melee Weapon and a target within 1\".",
                    "Make a Success Roll for the attacker. A failure misses.",
                    "A success hits, so the target takes an Injury Roll, with +1 INJURY DICE on a Critical Success.",
                )),
                GuideBlock.Bullets(listOf(
                    "Two Melee Weapons: you may attack with both, one after the other, in the order you choose. The second attack is at -1 DICE.",
                    "Fear: -1 DICE if the opponent has the FEAR keyword. If both sides cause FEAR, they cancel out.",
                    "Defended Obstacle: -1 DICE if the target is in cover, using the same cover test as shooting.",
                    "Diving Charge: a model may charge enemies at least 3\" below it. Make a Risky Success Roll. On a failure the model goes Down and takes a Falling Injury Roll. On a success it skips the Falling Roll and gets +1 DICE on its next Melee Attack.",
                )),
            )),
            GuideSection("injury", "Injuries", listOf(
                GuideBlock.Para("To make an Injury Roll, roll two dice and add +INJURY DICE or -INJURY DICE the same way as Success Rolls (keep the two highest, or the two lowest when any -INJURY DICE apply). Then add any INJURY MODIFIERS to the total and read the table."),
                injuryTable(),
                GuideBlock.Para("What changes the roll (all add together):"),
                GuideBlock.Bullets(listOf(
                    "Spent BLESSING MARKERS: -1 INJURY DICE each.",
                    "Spent BLOOD MARKERS: +1 INJURY DICE each.",
                    "Critical Success on the attack: +1 INJURY DICE.",
                    "Melee attack against a Down target: +1 INJURY DICE.",
                    "Abilities and keywords that add or remove dice or modifiers.",
                    "The target's Armour and Battlekit, as a minus on the total. The total reduction can never be worse than -3.",
                )),
                GuideBlock.Para("Falling. A model that Jumps, Dives or Falls 3\" or more takes an Injury Roll with +1 INJURY DICE for every full 3\" of the fall."),
            )),
            GuideSection("markers", "Blood, Bloodbath and Blessings", listOf(
                GuideBlock.Para("Blood Markers record wounds. A model can carry at most 6. Each wound puts one beside the model."),
                GuideBlock.Para("The enemy can spend a wounded model's markers against it, removing them as they are spent. Each marker spent adds -1 DICE to a Success Roll made for that model. Each marker spent on an Injury Roll against that model adds +1 INJURY DICE, which makes a serious injury much likelier."),
                GuideBlock.Para("Bloodbath. When you make an Injury Roll against an enemy you may spend 6 of its Blood Markers (only 3 if it is Down) to turn it into a Bloodbath Roll. Roll three dice and add all three, then read the Injury Table."),
                GuideBlock.Para("Blessing Markers work the other way. A model gets one whenever it is blessed. Its owner may spend them for +1 DICE on a Success Roll, or for -1 INJURY DICE on an Injury Roll against it."),
                GuideBlock.InApp("The game offers to spend markers at the moment they matter. The Options screen decides how often it asks."),
            )),
            GuideSection("down", "Down", listOf(
                GuideBlock.Para("Lay a model on its side to show it is Down. A Down model:"),
                GuideBlock.Bullets(listOf(
                    "ends its activation at once if it goes Down during it;",
                    "rolls with -1 DICE on everything;",
                    "is easier to hurt in melee (+1 INJURY DICE against it);",
                    "cannot be moved for any reason, unless it falls;",
                    "stands up the next time it is activated, and then has its Movement halved for that activation, charge bonus included.",
                )),
            )),
            GuideSection("morale", "Morale and Shaken", listOf(
                GuideBlock.Para("In the Morale Phase, if at least half of a warband (rounded up) is Down or Out of Action, it makes a Success Roll. Pass and it carries on. Fail and it becomes Shaken."),
                GuideBlock.Para("A Shaken warband treats every Success Roll as Risky. At the end of the next Turn it must roll again, even if fewer than half its models are Down or Out. Pass and it recovers (it can be Shaken again later). Fail and it flees: the game is lost on the spot."),
                GuideBlock.InApp("After a first failed Morale Check you may instead choose to sound the retreat yourself and concede the match."),
            )),
            GuideSection("principles", "Good habits", listOf(
                GuideBlock.Para("Line of sight. A model sees all around itself. To check a line, look from behind the attacker: if any part of the target (not its base, hands, feet or carried gear) or of a target terrain piece is visible, there is line of sight."),
                GuideBlock.Para("Placing models. A base may not overlap impassable terrain or another base. A base may overhang an edge as long as more than half of it is supported."),
                GuideBlock.Para("Measuring. You may measure at any time, unless a rule says otherwise."),
                GuideBlock.Para("Roll-offs. Both roll a die and the higher wins. Nothing can modify or re-roll it, and a tie is rolled again."),
                GuideBlock.InApp("The app applies line of sight, placement and measuring for you."),
            )),
        )
    }
}
