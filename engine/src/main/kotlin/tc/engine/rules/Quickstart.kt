package tc.engine.rules

import tc.engine.i18n.Tr
import tc.engine.i18n.Names
import tc.engine.i18n.NameKind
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
                RollResult.FAILURE -> Tr.t("guide.failure")
                RollResult.SUCCESS -> Tr.t("guide.success")
                RollResult.CRITICAL -> Tr.t("guide.critical_success_injury_dice_on")
            })
        }
        return GuideBlock.Table(Tr.t("guide.success_table"), listOf(Tr.t("guide.roll"), Tr.t("guide.result")), rows)
    }

    /** Rows of "1 or less / 2-6 / 7-8 / 9+" built from the engine's thresholds. */
    fun injuryTable(): GuideBlock.Table {
        val order = listOf(InjuryOutcome.NO_EFFECT, InjuryOutcome.MINOR_HIT, InjuryOutcome.DOWN, InjuryOutcome.OUT_OF_ACTION)
        val totals = -3..16
        val rows = order.map { o ->
            val t = totals.filter { Injury.classify(it) == o }
            val range = when (o) {
                InjuryOutcome.NO_EFFECT -> Tr.t("guide.or_less", "v" to t.last())
                InjuryOutcome.OUT_OF_ACTION -> "${t.first()}+"
                else -> "${t.first()}-${t.last()}"
            }
            listOf(range, when (o) {
                InjuryOutcome.NO_EFFECT -> Tr.t("guide.no_effect")
                InjuryOutcome.MINOR_HIT -> Tr.t("guide.minor_hit_blood_marker")
                InjuryOutcome.DOWN -> Tr.t("guide.down_blood_marker_if_already")
                InjuryOutcome.OUT_OF_ACTION -> Tr.t("guide.out_of_action_the_model")
            })
        }
        return GuideBlock.Table(Tr.t("guide.injury_table"), listOf(Tr.t("guide.total"), Tr.t("guide.result")), rows)
    }

    val sections: List<GuideSection> get() {
        return listOf(
            GuideSection("overview", Tr.t("guide.the_game"), listOf(
                GuideBlock.Para(Tr.t("guide.trench_crusade_is_a_skirmish")),
                GuideBlock.Para(Tr.t("guide.a_match_is_a_series")),
                GuideBlock.Bullets(listOf(Tr.t("guide.initiative_decide_who_activates_first"), Tr.t("guide.activation_the_players_take_turns"), Tr.t("guide.morale_a_battered_warband_may"))),
                GuideBlock.Para(Tr.t("guide.this_guide_is_a_summary")),
            )),
            GuideSection("turn", Tr.t("guide.a_turn"), listOf(
                GuideBlock.Para(Tr.t("guide.initiative_the_warband_with_fewer")),
                GuideBlock.Para(Tr.t("guide.activation_the_side_that_goes")),
                GuideBlock.Para(Tr.t("guide.an_activation_ends_when_you")),
                GuideBlock.Para(Tr.t("guide.morale_after_the_last_activation")),
                GuideBlock.InApp(Tr.t("guide.when_you_hold_the_initiative")),
            )),
            GuideSection("actions", Tr.t("guide.actions"), listOf(
                GuideBlock.Para(Tr.t("guide.an_activated_model_may_take")),
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.move_walk_up_to_your"),
                    Tr.t("guide.charge_pick_a_visible_enemy"),
                    Tr.t("guide.retreat_the_only_way_to"),
                    Tr.t("guide.dash_an_extra_move_of"),
                    Tr.t("guide.shoot_a_ranged_attack_from"),
                    Tr.t("guide.fight_a_melee_attack_against"),
                    Tr.t("guide.other_some_models_have_special"),
                )),
                GuideBlock.Para(Tr.t("guide.you_can_only_take_one")),
                GuideBlock.InApp(Tr.t("guide.tap_your_model_then_a")),
            )),
            GuideSection("rolls", Tr.t("guide.success_rolls"), listOf(
                GuideBlock.Para(Tr.t("guide.whenever_the_rules_ask_for")),
                successTable(),
                GuideBlock.Para(Tr.t("guide.dice_and_dice_each_dice")),
                GuideBlock.Para(Tr.t("guide.when_a_roll_has_both")),
                GuideBlock.Para(Tr.t("guide.risky_success_roll_if_you")),
                GuideBlock.InApp(Tr.t("guide.before_most_rolls_the_sidebar")),
            )),
            GuideSection("ranged", Tr.t("guide.ranged_attacks"), listOf(
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.choose_a_ranged_weapon_and"),
                    Tr.t("guide.make_a_success_roll_for"),
                    Tr.t("guide.a_success_hits_so_the"),
                )),
                GuideBlock.Para(Tr.t("guide.shooting_into_melee_if_the")),
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.elevated_dice_if_the_shooter"),
                    Tr.t("guide.cover_dice_if_the_target"),
                    Tr.t("guide.long_range_dice_if_the"),
                )),
                GuideBlock.InApp(Tr.t("guide.if_a_shot_strays_you")),
            )),
            GuideSection("melee", Tr.t("guide.melee_attacks"), listOf(
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.choose_a_melee_weapon_and"),
                    Tr.t("guide.make_a_success_roll_for_2"),
                    Tr.t("guide.a_success_hits_so_the_2"),
                )),
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.two_melee_weapons_you_may"),
                    Tr.t("guide.fear_dice_if_the_opponent"),
                    Tr.t("guide.defended_obstacle_dice_if_the"),
                    Tr.t("guide.diving_charge_a_model_may"),
                )),
            )),
            GuideSection("injury", Tr.t("guide.injuries"), listOf(
                GuideBlock.Para(Tr.t("guide.to_make_an_injury_roll")),
                injuryTable(),
                GuideBlock.Para(Tr.t("guide.what_changes_the_roll_all")),
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.spent_blessing_markers_injury_dice"),
                    Tr.t("guide.spent_blood_markers_injury_dice"),
                    Tr.t("guide.critical_success_on_the_attack"),
                    Tr.t("guide.melee_attack_against_a_down"),
                    Tr.t("guide.abilities_and_keywords_that_add"),
                    Tr.t("guide.the_target_s_armour_and"),
                )),
                GuideBlock.Para(Tr.t("guide.falling_a_model_that_jumps")),
            )),
            GuideSection("markers", Tr.t("guide.blood_bloodbath_and_blessings"), listOf(
                GuideBlock.Para(Tr.t("guide.blood_markers_record_wounds_a")),
                GuideBlock.Para(Tr.t("guide.the_enemy_can_spend_a")),
                GuideBlock.Para(Tr.t("guide.bloodbath_when_you_make_an")),
                GuideBlock.Para(Tr.t("guide.blessing_markers_work_the_other")),
                GuideBlock.InApp(Tr.t("guide.the_game_offers_to_spend")),
            )),
            GuideSection("down", Tr.t("guide.down"), listOf(
                GuideBlock.Para(Tr.t("guide.lay_a_model_on_its")),
                GuideBlock.Bullets(listOf(
                    Tr.t("guide.ends_its_activation_at_once"),
                    Tr.t("guide.rolls_with_dice_on_everything"),
                    Tr.t("guide.is_easier_to_hurt_in"),
                    Tr.t("guide.cannot_be_moved_for_any"),
                    Tr.t("guide.stands_up_the_next_time"),
                )),
            )),
            GuideSection("morale", Tr.t("guide.morale_and_shaken"), listOf(
                GuideBlock.Para(Tr.t("guide.in_the_morale_phase_if")),
                GuideBlock.Para(Tr.t("guide.a_shaken_warband_treats_every")),
                GuideBlock.InApp(Tr.t("guide.after_a_first_failed_morale")),
            )),
            GuideSection("principles", Tr.t("guide.good_habits"), listOf(
                GuideBlock.Para(Tr.t("guide.line_of_sight_a_model")),
                GuideBlock.Para(Tr.t("guide.placing_models_a_base_may")),
                GuideBlock.Para(Tr.t("guide.measuring_you_may_measure_at")),
                GuideBlock.Para(Tr.t("guide.roll_offs_both_roll_a")),
                GuideBlock.InApp(Tr.t("guide.the_app_applies_line_of")),
            )),
        )
    }
}
