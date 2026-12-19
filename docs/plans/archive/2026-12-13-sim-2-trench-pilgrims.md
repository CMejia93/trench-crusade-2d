# SIM-2: simulate the Trench Pilgrims rules still marked "not simulated" (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM (engine `sim/`, `play/`; prompts need a screen: listed).
Source: `docs/trench-pilgrims-audit-v1.1.md`, rule texts in `rule-info.json` / `item-info.json` (from the Trench Pilgrims compendium V1.1).
Rule of the lane: write each rule from the book text first, test with `ScriptedRng` (exact rolls) / `SeededRng` (statistics), keep the AI's
odds in step with the resolver, remove the "not simulated" flag and keep `WarbandRulesTest` passing.

## Engine patterns to reuse (so each rule is small)
| Pattern | Where | Used by |
|---|---|---|
| **P1 Success-Roll ACTION** | `GameSpecials.kt` (`SPECIALS`, label, resolution) + `GamePreviews.kt` `r(...)` for the chance | Laying on of Hands, Loudspeakers, Enforced Orthodoxy, Detonate |
| **P2 Marker change** (remove/place BLOOD, BLESSING) | existing blood/blessing helpers (`GameRolls`, `GameTurns:169` REGENERATE) | Laying on of Hands, Blessed Stigmata, Dangerous, Overcharge |
| **P3 Injury-table substitution** | `GameAttacks` (Undead Fortitude pattern) | Memento Mori, Broken on the Wheel |
| **P4 Owner's choice with an AI default and a human prompt** | chooser hooks + `InteractiveSession` prompts (`MeatShield`, `Scourge`) | Bodyguard, Talisman, Loudspeakers (who moves), Whip of God (friendly target) |
| **P5 Forced move toward the nearest visible enemy** | `GameMovement` forced moves (`forcedStep` / `walkSteps`), Dash's "closest to a visible enemy" rule | Loudspeakers |
| **P6 Alternative weapon profile** offered as its own Shoot option | weapon profiles in `legalActions` (as Halberd-Gun's two profiles) | Punt Gun Overcharge |
| **P7 Morale count / roll modifier** | Morale in `GameTurns` | Awaited, Whip of God's set-aside dice |
| **P8 Before-deployment choice** | `Deployment` / Setup (like Sacrificial Lamb's "when you deploy") | Broken on the Wheel |

## The rules (texts in the data; page refs in the audit doc)
| Rule | Model / item | Summary | Pattern | Human prompt? | Est. |
|---|---|---|---|---|---|
| Laying on of Hands ACTION | War Prophet | Success Roll: remove 1 BLOOD MARKER from a friend within 6" (3 on a Critical) | P1+P2 | target pick (choose the friend: reuse the Cast/target list UI) | 2 h |
| Loudspeakers ACTION | War Prophet | Risky roll +2 DICE; friends within 8" may each make a forced 3" move toward the nearest visible enemy (Climb, Jump, Dangerous allowed); ending within 1" counts as charging | P1+P5+P4 | which friends move ("may"): default all that end closer; a multi-select prompt | 1 d |
| Memento Mori | War Prophet | first Out of Action → No Effect; cannot have TOUGH | P3 | — | 1 h |
| Bodyguard | Communicant | take a hit meant for a PILGRIM within 1" (not BLAST / Flame Cannon) | P4 (as Meat Shield) | yes, same screen as Meat Shield | 3 h |
| Enforced Orthodoxy ACTION | Castigator | Risky +1 DICE: Down friends within 8" stand up at no movement cost | P1 | — | 2 h |
| Path of Righteousness | Castigator | PILGRIMs starting a Dash within 6" are not forced toward a visible enemy | Dash rule flag | — | 1 h |
| Whip of God | Castigator | may Melee a friend within 1" with -1 INJURY DICE; each friend taken Out sets aside a D6 → +1 DICE to the next Morale Check | P4 target + P7 | the friendly target appears in the Fight list (AI: only when the Morale bonus matters: rare; may skip) | 4 h |
| Blessed Stigmata | Stigmatic Nun | each BLOOD MARKER removed by REGENERATE 1 places 1 BLESSING MARKER | P2 at `GameTurns:169` | — | 1 h |
| Martyrdom Device: Detonate ACTION | Ecclesiastic Prisoner | all other models within 3" in LoS hit by a SHRAPNEL Ranged Attack; +1 INJURY DICE within 1"; Seek Martyrdom: Prisoner's own 4D6 Injury Roll; one use | P1 (no roll) + area attack (`blastArea` pattern, centred on the Prisoner) | — (preview area like BLAST) | 4 h |
| Minenhelm Last Act | Prisoner | +1 more INJURY DICE within 1"; the Prisoner is killed | Detonate option | — | 1 h |
| Awaited | Prisoner | taken Out by its own Device: does not count for Morale | P7 | — | 30 min |
| Mad Dash | Prisoner | +1 DICE to its Dash Risky roll | roll modifier | — | 30 min |
| Broken on the Wheel | Anchorite Shrine | before deployment, remove a Trench Pilgrim or Prisoner; Shrine has Armour 0, no NEGATE SHRAPNEL/TOUGH, Down → Minor Hit until its first Out → No Effect, then Armour -3, NEGATE SHRAPNEL, TOUGH | P8 + P3 + state flag | yes: "Break one on the wheel?" + pick the model, at the start of the game (AI: decide by a simple value rule) | 1 d |
| Punt Gun Overcharge | Punt Gun (any, Anchorite too) | STRONG or in contact with a friend: BLAST 3" + RELOAD; then 1 BLOOD MARKER on the shooter and its Activation ends | P6 | — (a separate Shoot option "Punt Gun, Overcharged") | 3 h |
| Anti-Tank Hammer Dangerous | weapon | a successful Melee Attack places 1 BLOOD MARKER on the wielder | P2 | — | 30 min |
| Blessed Icon Talisman | item | once per game a failed Risky roll does not end the Activation | P4 (owner's choice; the AI always uses it the first time it matters) | yes, small: "Use the Blessed Icon?" | 2 h |
| Flail/Scourge Unwieldy | weapon | **text not in our data**: read the Trench Pilgrims armoury entry first, then pick the pattern | ? | ? | ? |

## Batches (one commit each)
1. **Simple modifiers:** Memento Mori, Path of Righteousness, Blessed Stigmata, Awaited, Mad Dash, Anti-Tank Hammer, Flail (after reading). ½ day.
2. **ACTIONs:** Laying on of Hands, Enforced Orthodoxy, Detonate + Last Act + Seek Martyrdom. 1 day.
3. **Choices with prompts:** Bodyguard, Talisman, Whip of God. 1 day (screens: tell Christian first, per 01).
4. **Movement:** Loudspeakers. 1 day.
5. **Overcharge** (profile + AI weighing). ½ day.
6. **Broken on the Wheel** (start-of-game choice + Shrine state). 1 day.
Procession shares Loudspeakers, Memento Mori, Bodyguard, Enforced Orthodoxy, Whip of God, Blessed Stigmata and the Prisoner/Shrine rules
(02): implement once by ability id, so the Procession plan only adds its own rules.

## Tests
One test class per batch (`PilgrimsSimTest`), each rule cited by page; AI odds equal the resolver's for the new ACTIONs (`GamePreviews`);
whole-game `slow` test with two Trench Pilgrims warbands; quick suite + slow classes; `WarbandRulesTest` with the flags removed.

## Size
About 5 days. `[THREAD]`, can be split by batch across conversations.

## Proposed backlog change
- **SIM-2** [THREAD]: six batches with the engine pattern for each rule; shared with Procession; prompts needed for Bodyguard, Talisman,
  Whip of God, Loudspeakers and Broken on the Wheel (ask before building screens); read Flail Unwieldy's text first:
  `docs/plans/archive/2026-12-13-sim-2-trench-pilgrims.md`.

## Outcome
All six batches done 2026-12-13 (batches 1-5 earlier, see 08). Batch 6, Broken on the Wheel: `wheelVictims`, `aiWheelVictim`, `breakOnWheel` and `onTheWheel` in `GameFactions.kt`; the Shrine's state is a profile token `on-the-wheel` (rules.json: SET-ARMOUR:0, UNKEYWORD:NEGATE SHRAPNEL, UNKEYWORD:TOUGH, DROP:tough) removed again at its first Out of Action; `Deployment.run` asks before the Pain Engine; tests `BrokenOnTheWheelTest`. The AI breaks the cheapest Ecclesiastic Prisoner and never a Pilgrim. A human side gets the same rule until a screen is built (SIM-22, finding). Saint Methodius is detected by the `mortal-sin` grant on its Shrines.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
