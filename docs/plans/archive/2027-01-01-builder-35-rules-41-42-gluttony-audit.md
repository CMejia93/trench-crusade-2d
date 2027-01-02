# BUILDER-35, RULES-41, RULES-42: the Hungering Throne of Gluttony against the book (plan)

Written against a18be3c2 (planning conversation, 2027-01-01). Read in the books, the data and the code; nothing run, no code changed.

| Item | Model | Active | What |
|---|---|---|---|
| BUILDER-35 | [Sonnet] | 40-60 min | Up to 3 Sin Eaters, and each price shown as the variant charges it |
| RULES-41 | [Sonnet] | 45-60 min | Five rules that play wrong: BLOCK, Eater of the Flesh, Omnia Devoranda, Starving Masses, the Glory Muzzle |
| RULES-42 | [Opus] | 1h-1h 30m | Overindulgence: spend none or all, a Bloodbath Roll included. Reading settled (Christian, 2027-01-01) |

**Order:** BUILDER-35, then RULES-43 (`2027-01-01-rules-43-move-30-app-295-torture-falls-jump-line.md`), then RULES-41 (one thread can run the three, a commit each), then RULES-42.
**Collisions checked (a18be3c2):** BUILDER-24: `BuilderHome.kt` only, none. BUILDER-19: RULES-41 changes how the six Gluttony templates play; no list changes, note it in the Outcome. RULES-38, MOVE-25 (findings): `dangerousTo` and `planHazards` in `GameMovement.kt`, RULES-41 changes `dashDiceParts`; no overlap. APP-270 (finding): Commands, none. PR 147 (leftover of a finished item): `InteractiveSession.kt`, the texts. Branches of APP-146, BUILD-41 and APP-55b: none.

## Christian's report (2027-01-01)
1. **Only one Sin Eater can be chosen: confirmed.** Court p.32-33: "0-3 Hell Knights or Sin Eaters (and can have a mix of the two)". `Variants.kt` has the shared limit (`groupMax`, 3) but not the entry's own, so `validate` and the Builder's "+" keep the Mercenary entry's `max` of 1.
2. **They can cast Goetic Spells: the rule is in, one Goetic Power each.** p.33: "can have up to 1 Goetic Power". Customize has offered it since BUILDER-29, and `castOptions` reads the model's abilities. To be proved for 3 Sin Eaters (step 1).
3. **Ducats on top of Glory: confirmed, on the labels only.** p.33: "cost 140 ducats instead of their normal cost in Glory". The totals are right (`Rosters.gloryCost(data, r)` gives 0). The cards and the editor print `data.gloryCost(model)`, which knows no variant: "140 + 6 Glory". The entry's name, "Sin Eater (6 Glory)", says it again.

## The audit (Court pp.32-35; p.6 and Mercenaries pp.5, 14 where they apply)
| Rule | State |
|---|---|
| Praetor and/or Sorcerer, 0-1 each; 0-1 Hunter; 0-1 Saint; Yoke Fiends; Wretched outnumbered by DEMONIC; 0-4 Pit Locusts with Eater of the Flesh | right |
| 0-3 Hell Knights or Sin Eaters | **wrong:** 1 Sin Eater (BUILDER-35) |
| Sin Eater: 140 ducats; ELITE, THE COURT, LIMITED POTENTIAL, no MERCENARY; 1 Goetic Power; INNATE kit, no other | right; **labels wrong** (BUILDER-35) |
| At most 6 ELITE, Sin Eaters counted (Rulebook p.42) | right |
| Armoury, Limits and prices (p.34), no CONSUMABLE; the five items of p.35 | right |
| Gluttonous, only without a Muzzle | right; **wrong with the Glory Muzzle**, in all seven Sins (RULES-41) |
| Leeching Presence in place of Aura of Sin; Seek Exploration in a campaign | right |
| Conspicuous Consumption, Tawdry Finery | right |
| Omnia Devoranda | **incomplete:** not for a Torture (RULES-41) |
| Overindulgence | **wrong:** always spent, and never a Bloodbath Roll (RULES-42) |
| Starving Masses | **wrong** for Mercenaries (RULES-41) |
| Indolent Elites | D3 right; **BLOCK does nothing** (RULES-41) |
| Belly of the Beast; Uncaring Gluttony | right |
| Eater of the Flesh | **incomplete:** nothing when the target goes Out of Action (RULES-41) |

Known and left as they are (`docs/court-audit-v1.1.md`): the Lanx's pull stops at climbs, drops and Dangerous ground; Tawdry Finery does not count its wearer.

## BUILDER-35: steps
1. **Failing tests first.** `CourtSinTest`: in Gluttony 3 `sin-eater` are legal, 1 Hell Knight and 2 Sin Eaters too; 4, or 2 and 2, are refused; without a variant 2 are refused. Three Sin Eaters with a Goetic Power each (`raining-blood`) are legal, and two powers on one are not. `BuilderOptionsTest`: the second and third Sin Eater are offered powers. In a match a Sin Eater with `raining-blood` has it in `castOptions`.
2. **`Variants.kt`, `gluttony`:** `max = mapOf("pit-locust" to 4, "sin-eater" to 3)`. `groupMax` stays.
3. **`Roster.kt`:** `marginalGlory(data, variant, others, key)` beside `marginalCost`, and `lineGlory(data, r)` beside `lineCosts`, both from the variant-aware `gloryCost` and `modelGlory`. Tests: a Gluttony Sin Eater 0, without a variant 6; a Sloth Hunter 5; Greed's first Warlock 0 and the second 4; lines sum to `gloryCost`.
4. **`Builder.kt`:** these replace `data.gloryCost(...)` in the editor's header (~182) and button (~332), the warband's lines (~715), the catalogue (~761) and its presets (~776). The preset dialog (~850) uses the two marginal prices with no other models. This also mends the Sloth Hunter (its 5 Glory is not shown), Greed's Warlock and every other `modelPrice` or `kitCost` with Glory.
5. **The name:** `Rosters.displayName` drops a final " (N Glory)" when the variant has a `modelPrice` for the entry. The editor's header (~181) must not then print both names. The `groupMax` error (`roster.at_most_of_together_you`) uses `displayName` too. Check the Spanish name still comes out ("Devorador de Pecados").
6. **`repairForVariant`:** a warband leaving Gluttony keeps 3 Sin Eaters with powers that the new list refuses. The limit loop takes `nv?.max?.get(id) ?: entry.max` for every entry in the warband, not only those in `nv.max`; a model with no slot left in the new variant loses its bought Goetic Powers (listed in `removed`). Test: Gluttony to the standard list leaves 1 Sin Eater, without its power.
7. **`CampaignAi.recruits`, `fits`:** price with `Quartermaster.hirePrice` for a bare entry, so that the AI hires a Sin Eater for 140 ducats and no Glory; a ready-made key adds its kit as now.

Tests to run: `CourtSinTest`, `BuilderOptionsTest`, `CourtBuilderTest`, `LoadoutTest`, `TemplatesTest`, the campaign's AI and Quartermaster tests, the app compile and `BuilderListTest`.
Docs: smoke step 19 of 07 gets "in Gluttony, three Sin Eaters at 140 ducats and no Glory".
Commit: `BUILDER: BUILDER-35 up to 3 Sin Eaters in Gluttony, and prices shown as the variant charges them (Court p.33)`.

## RULES-41: steps
Each with its failing test first, in `GluttonyTest` unless said.
1. **BLOCK (p.33; Rulebook p.24: -1 DICE for Melee Attacks against the model if the attacker made a Charge ACTION before the attack this Turn).** `starving-elite` has `KEYWORD:BLOCK`, but the engine reads BLOCK only from weapons and from `necromantic-ward` (`campaignParts`, `GameAttacks.kt` ~266). Condition there: `necromantic-ward` **or** `indolent(t)`, never added to a weapon's BLOCK. `indolent` covers a promoted Pit Locust or Saint as well, which `starving-elite` (granted by entry) does not. Tests: a charged Hell Knight of Gluttony takes -1 DICE, with a BLOCK weapon still -1, uncharged 0, a Yoke Fiend 0; the preview shows the line.
2. **Eater of the Flesh (p.33: "If the target model is taken Out of Action, remove up to 3 BLOOD MARKERS from the attacking model instead").** The block at `GameAttacks.kt` ~1203 runs only while the target is alive. Add the other half: a Melee Attack, outcome Out of Action, target without DEMONIC or BLACK GRAIL: remove `min(3, a.blood)`, not if `presenceBlocks(a)`. Tests: 4 markers become 1; a DEMONIC target gives nothing; a TOUGH target that goes Down instead gives the first half only.
3. **Omnia Devoranda and Torture (p.33: "takes another model (friend or foe) Down"; p.9: Torture is a Melee Attack on a friendly model that is then "taken Down").** In `"torture"` (`GameSpecials.kt` ~958) add what the attack code does (~890 and ~1171), in one shared helper: +1 Sin Marker for the first Melee Attack of the Activation at a model already Down, hit or miss; +1 when a standing model is taken Down. Both are on top of Torture's own marker. Tests: a success on a standing Wretched gives 2, one on a Down Wretched 2, a failure on a standing one 0; in another Sin a success gives 1.
4. **Starving Masses and Mercenaries (Mercenaries p.5: they do not benefit from rules for "models in a [Faction] Warband", a variant's included).** `dashDiceParts` (`GameMovement.kt` ~31) and `indolent` (`GameState.kt` ~890) leave out a model with MERCENARY. The Sin Eater has lost that Keyword and keeps both. Test: a Goetic Warlock of Gluttony gets no +1 DICE to Dash; a Wretched does; a Sin Eater has BLOCK and the D3.
5. **The Glory Muzzle (p.32, and the same words in the other Sins: "not wearing Restraining Muzzles").** `Variants.granted` (~383) looks for `restraining-muzzle` only. Count `restraining-muzzle-glory` (Rulebook p.66) too. Test in `CourtAbilityKitTest`, beside the one for the other Muzzle, for all seven Sins.

Tests to run: `GluttonyTest`, `CourtTest`, `CourtSimV11Test`, `CourtAbilityKitTest`, `PatronSkillsFallenTest`, then the quick focus run and the slow `CourtSinTest`. A test that fixes dice against an ELITE of Gluttony may move by 1: check it against the rule.
Docs: a dated entry in `docs/court-audit-v1.1.md`, "Later findings".
Commit: `RULES: RULES-41 Gluttony's BLOCK, Eater of the Flesh, Omnia Devoranda, Starving Masses and the Glory Muzzle (Court pp.32-33)`.

## RULES-42: Overindulgence, none or all
**Rule (p.33):** "When you would spend any BLOOD MARKERS next to enemy models, you must spend the maximum amount possible." Spending is a choice (Rulebook p.14: the opponent "can declare that they are spending one or more").
**The reading (Christian, 2027-01-01):** none or all, with the Bloodbath Roll allowed. The side may spend none; if it spends, it spends all it can. Today the engine spends all at every roll and never asks, and it can never pay for a Bloodbath Roll (Rulebook p.22: 6 markers, 3 if the target is Down).
**Is the Bloodbath Roll mandatory?** The explanation Christian sent, from web pages, says so when there are enough markers. The V1.1 books do not: Rulebook p.22 says "you can spend 6 BLOOD MARKERS (or 3 ...) to convert the Injury Roll", and every marker spent as +1 INJURY DICE (p.14, no upper limit) is already "the maximum amount possible". So both ways of spending all are offered, and the player picks. Christian was told; if he wants it mandatory, step 3 drops the answer "all as INJURY DICE" whenever a Bloodbath Roll can be paid.

1. Failing tests first: change the two Overindulgence tests of `GluttonyTest` (a chooser that wants none spends none; one that wants 1 of 3 spends 3), and add the Bloodbath one. `ForcedRollMarkersTest` stays green.
2. **Hit and Success Rolls.** `forcedBloodSpend` (`GameAttacks.kt` ~769, used at ~533 and ~905) and `bloodOnTest` (`GameRolls.kt` ~112): ask the chooser; any answer above 0 becomes the most allowed.
3. **Injury Rolls** (`GameAttacks.kt` ~1029): the answers are none, all as INJURY DICE, or a Bloodbath Roll with the rest as INJURY DICE. With `bathOnly`: none or the Bloodbath Roll.
4. **The player:** `Prompt.SpendOnAttack`, `SpendOnTest` and `SpendOnInjury` get `allOrNone: Boolean = false`; `InteractiveSession` accepts only those answers and `Sidebar.kt` (~399, ~461, ~502) draws only them, naming the rule. Raise `PROTOCOL`.
5. **The AI** (`Ai.kt` ~469-512): with the rule it compares only the allowed answers.
6. **Texts:** `withBlood` (`GamePreviews.kt` ~619) says "none or all N" in place of "must spend all", in English and Spanish; the reading in `docs/court-audit-v1.1.md` ("the player is never asked") is corrected.

Tests to run: `GluttonyTest`, `ForcedRollMarkersTest`, the slow `BloodTest` and `CourtSinTest`, the quick focus run, the app compile.
Commit: `RULES: RULES-42 Overindulgence spends none or all, a Bloodbath Roll included (Court p.33)`.

## Outcome (2027-01-01): BUILDER-35 and RULES-41
- **Intent:** up to 3 Sin Eaters at their Gluttony price, and five rules that played wrong.
- **Applied:** as the steps say. The AI's recruit order also reads the variant's price, so a Sin Eater is not sorted as free. The six Gluttony templates keep their lists and now play with the five fixes (BUILDER-19).
- **Left out:** nothing.

## Outcome (2027-01-01): RULES-42
- **Intent:** a Gluttony side may keep an enemy's Blood Markers, and may pay for a Bloodbath Roll with them.
- **Applied:** as the steps say. `injurySpends` (`GameAttacks.kt`) lists the allowed ways of every warband, and the resolver, the prompt and the AI all read it. An answer that would spend some of the markers spends them all. With Overindulgence the injury sheet has one tap for each answer and no "Injury" button. The preview's "if the opponent spends" lines show only all. With the option to be asked on Success Rolls off, the side now spends none there.
- **Left out:** nothing. Phone test: none.

## Execution log
**BUILDER-35**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T18:23:34-05:00 | 2027-01-01T19:02:00-05:00 | 39m (with RULES-43 and RULES-41) | 202fc944 | done; stale check: none |

**RULES-41**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T18:23:34-05:00 | 2027-01-01T19:02:00-05:00 | 39m (with BUILDER-35 and RULES-43) | 4e967a14 | done |

**RULES-42**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T20:10:00-05:00 | 2027-01-01T20:42:23-05:00 | 32m | 9d89ee84 | done; stale check: small drift |

Started 2027-01-01T20:10:00-05:00 · Resolved 2027-01-01T20:42:23-05:00 · Elapsed 32m · Active 32m
