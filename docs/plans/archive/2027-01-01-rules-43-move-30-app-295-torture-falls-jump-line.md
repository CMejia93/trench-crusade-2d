# RULES-43, MOVE-30, APP-295: a second Torture, falls of 3", and the line of a jump (plan)

Written against 8c8c5a79 (planning conversation, 2027-01-01). Read in the books and the code; nothing run, no code changed.

| Item | Model | Active | What |
|---|---|---|---|
| RULES-43 | [Sonnet] | 15-25 min | A model that lies Down can be Tortured, so two Yoke Fiends can Torture the same Wretched |
| MOVE-30 | [Opus] | 45-75 min | No way down from 3" skips the Injury Roll by stepping on a crate; a trench wall says why it has none |
| APP-295 | [Sonnet] | 30-45 min | The movement line goes over the gap in an arc, not down and up again |

**Order:** RULES-43 before RULES-41 (its Torture test needs a Down target), in the same thread as BUILDER-35 and RULES-41. MOVE-30, then APP-295: another thread can run both, a commit each.
**Collisions checked (8c8c5a79):** RULES-41: `"torture"` in `doSpecial`, ordered; `dashDiceParts` in `GameMovement.kt`, other lines. RULES-42: also raises `PROTOCOL`; whichever lands second takes the next number. MOVE-25, RULES-38 (findings): MOVE-25 changes `hazardNotes`, as MOVE-30 step 4 does: whichever is second rebases. APP-146, BUILD-41, BUILDER-24, APP-36: none.

## Christian's report (2027-01-01)
1. "When jumping across a gap a trajectory line should be displayed; now a line going to the soil level and up again makes the player think that the unit will not jump but jump down and climb."
2. "When a unit jumps from a height of 3 inches no injury dice is rolled, check with rules."
3. "Can't torture the same unit twice": Yoke Fiend A Tortured a Wretched and B was not offered it; after an undo, B first and then A, the same.

## RULES-43: Torture a model that lies Down
**Rule (Court p.9):** the Torture ACTION is "a Melee Attack ... targeting a friendly model within 1" that does not have the DEMONIC Keyword"; on a success "the targeted model is taken Down". Nothing asks for a standing target, and nothing limits how often a model is Tortured.
**Cause:** a success leaves the Wretched Down, and `specials` (`GameSpecials.kt` ~399) offers only targets with `Status.ACTIVE`, or `gruesome` ones. **Verdict: a rules bug.**

1. Failing tests in `CourtTest`, citing Court p.9: two Yoke Fiends with Torture Instruments beside one Wretched: A succeeds, the Wretched is Down, B is offered it, and on a success gains 1 Sin Marker while the Wretched stays Down; the same with B first. One Yoke Fiend still Tortures once in an Activation. A DEMONIC model, and one Out of Action, are not offered.
2. `GameSpecials.kt` ~399: drop the condition on the status; `alliesOf` already leaves out models that are not on the table. `gruesome` stays for its extra marker.
3. Texts: where the target already lies Down, the preview (`GamePreviews.kt` ~132) and the log (`log.specials.is_put_down_by_torture`) must not say that it is taken Down. Two new lines, English and Spanish.
4. AI (`Ai.kt` ~692): it Tortures only `gruesome` targets, as a standing friend is a loss. A friend already Down costs nothing: value `ALTAR_SIN * chance`, with the `gruesome` marker added as now. A test in `CourtSpellAiTest`: with nothing to fight, it Tortures the Down Wretched, and never a standing one.

Run `CourtTest`, `CourtSpellAiTest`, then the quick focus run.
Commit: `RULES: RULES-43 a model that lies Down can be Tortured (Court p.9)`. Phone test: none.

## MOVE-30: every Jump Down of 3" is a Fall
**Rules.** p.20: "if a model Jumps Down 3” or more, it counts as Falling and you must make an Injury Roll", with +1 INJURY DICE for every 3". p.19: "Terrain up to 1” high, Trench Walls up to 3” high - and ladders, ramps, ropes, stairs ... are treated as Open terrain."

**What the engine does (read):**
| Way down from 3" | Injury Roll | Verdict |
|---|---|---|
| The edge of a platform, crate stack, deck or stairs; a jump that lands 3" lower; a failed jump into a 3" gap | yes, +1 INJURY DICE (`falls`, `walkSteps`, `jumpGap`) | right |
| A trench wall or the side of a trench's bank, up to 3" | no (`openStep`) | right: Open terrain, p.19 (MOVE-21) |
| A ladder; the steps and handholds of scenario pieces | no | right |
| A Diving Charge that succeeds | no | right, p.22 |
| A model that levitates or flies | no | right |
| **Over a low piece nobody can stand on** (sandbags, barrels, crates, a fence, 1" or 2" high) at the foot of the edge | **no:** 3" to 1", then 1" to 0 | **wrong** |

The last one is the mirror of MOVE-29: going up, `riseOf` counts from the ground under such a piece; going down, `drop` stops at its top. The route search prefers ways with fewer falls, so it goes by the crate when there is one.
**Christian's jump was down a trench wall** (his answer, 2027-01-01): no Injury Roll is right by p.19, but the game never says why. Step 4 is the answer to his report; steps 1 to 3 mend the error found beside it.

1. **Failing tests** (`ClimbCostTest`, `JumpTest`). From a 3" platform over 1" sandbags to the ground: one Injury Roll with +1 INJURY DICE, in a Move, a Dash and a Retreat; over a 2" barrel the same; `hazardNotes` lists the fall; the clear charge route does not take it. A crate stack (a model can stand on it) 1" high at the foot: no roll, as now. Each other row of the table keeps its own test; add those that are missing.
2. **`GameMovement.kt`:** `fallOf(from, to, m)` beside `riseOf`: `drop`, but down onto a cell that is not `standableAt` it counts to `groundAt(to)`; a 60mm base standing at another height than its cell keeps `drop`, as in `riseOf`. `falls` and the depths given to `fallInjury` in `walkSteps` and `jumpGap` use it. `drop` itself does not change (Climbs Over, Diving Charges and the AI read it).
3. **Where it lands.** The roll is taken on a cell nobody stands on. A model taken Down there must lie at the foot of the edge (p.20: "the first flat surface that it can occupy directly beneath"), not go back up, which is what `walkTrail` does today: put it on the nearest cell below where its base fits, the next one of the route first. Test it.
   **Forced moves** (`ledge`) stop the model on the cell it falls to. Use `fallOf` there only if the landing above works for them too; else leave them as they are and write a finding.
4. **Say why there is no roll:** a step of 3" down an `openStep` adds a note to the preview ("Down a 3" trench wall: no Injury Roll") and a detail line to the log, English and Spanish. Once in a move.
5. The oracle (`MovementCostOracleTest`) gets the same rule, written on its own. Count, per map, the steps that change; a seeded test that moves is checked against the rule before its seed changes.

Run `ClimbCostTest`, `JumpTest`, `LadderClimbTest`, `MovementCostOracleTest`, the quick focus run, and the slow `HumanMoveStressTest`.
Commit: `MOVE: MOVE-30 stepping down over a low piece is still a Fall of 3" (Rulebook p.20)`.
**07:** smoke check on the table: a model walks down a 3" platform: the dice roll; down a trench wall: the note says why not.

## APP-295: the line of a jump
**Cause:** `PathDraw.ground` (`MoveDraw.kt`) gives every cell under the line its own ground height, so over a gap it goes down to the floor and up the far side. The figure already crosses at the height of the edge (`TravelWay`), and the route and its roll are right: only the line is wrong.

1. **Engine.** `PathView` gets `hops: List<Hop>` (`from`, `to`, `jump`), filled in `pathPreview` from each leg's `plan.cells`: every step of more than one cell that is not `climbsOver`. `jump` is `jumpsOver`: a gap as wide as the base, with its Risky roll; else the base just steps across. Empty by default. Raise `PROTOCOL` by one and add the number before it to `MatchRecord.READS`.
2. **The 3D line.** In `ground`, the cells between the two ends of a hop are left out. A jump: an arc of about 12 points from the near edge to the far one, from the height of one to the height of the other, its top 0.75" over the higher. A step across: a straight line between the edges. A landing 3" lower ends its arc on the landing, with no upright piece.
3. **The 2D map** has no heights: a jump's stretch is drawn as a low curve to one side (a fifth of its length) in place of the straight piece, so that it reads as a jump there too. A Dash keeps its dashes.
4. The Climbs Over line (up, over and down) stays as it is. Routes of a Charge (`RouteDraw`) already go straight from edge to edge.
5. **Tests.** Engine: a path over a wide gap has one hop with `jump`, over a narrow one without, round it none, and the second leg of a path has its own. App (`PathLayerTest`): `ground` never goes under the lower edge within a hop, and its top is over the higher one; on level ground nothing changes.

Run those, `JumpTest`, the app compile and `:app:testAndroidHostTest`. One screenshot of the 3D table and one of the map at the end.
Commit: `APP: APP-295 the movement line arcs over a gap that is jumped`.
**07:** the smoke check on moving adds: over a gap the line arcs across.

## Outcome (2027-01-01): RULES-43
- **Intent:** a model that lies Down can be Tortured.
- **Applied:** as the steps say. The preview in Gluttony still says 1 Sin Marker where Omnia Devoranda adds another (finding RULES-44).

## Execution log
**RULES-43**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T18:23:34-05:00 | 2027-01-01T19:02:00-05:00 | 39m (with BUILDER-35 and RULES-41) | 9ce47a27 | done |

**MOVE-30**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T18:23:25-05:00 | 2027-01-01T18:50:17-05:00 | 27m | de7f65b4 | done; amended |

Started 2027-01-01T18:23:25-05:00 · Resolved 2027-01-01T18:50:17-05:00 · Elapsed 27m · Active 27m

**APP-295**
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2027-01-01T18:50:17-05:00 | 2027-01-01T19:10:37-05:00 | 20m | 0a84bde3 | done (Opus, tagged Sonnet) |

Started 2027-01-01T18:50:17-05:00 · Resolved 2027-01-01T19:10:37-05:00 · Elapsed 20m · Active 20m

## Outcome: MOVE-30 and APP-295 (2027-01-01)

**Intent.** Every way down of 3" that the book calls a Fall takes its Injury Roll, and a trench wall says why it takes none. The line of a move shows a jump as a jump.

**Applied solution.**
- MOVE-30 (de7f65b4): `fallOf` counts a step down onto a piece nobody can stand on to the ground under it. Move, Dash, Retreat, Charge, jumps and forced moves all use it. A model taken Down there lies at the foot of the edge (`landAtFoot`). A step down a 3" trench wall is named in the preview and in the log, English and Spanish.
- APP-295 (0a84bde3): `PathView.hops`; `PathDraw` draws an arc over a jumped gap on the 3D table, a straight line over a narrow one, and a side curve on the 2D map.

**Different from the plan.**
- MOVE-30 raises `PROTOCOL` too (44), so APP-295 is 45 and RULES-42 takes the next number.
- Forced moves use `fallOf` as well: the landing works for them, so there is no finding.
- A Diving Charge needs room for the base where it lands. A Fall already counted to the ground is not counted again on the next step.
- `BloodFrenzyPromptTest` moved from seed 14 to 15. Checked first: the games part at a Charge whose clear route had gone 3" down over a low piece, which is this rule.
- Steps that are a Fall now, by map: crossroads 46, villa 56, town-square 64, factory 36, train-station 28, canal-docks 3, gun-line 21, command-post 33, tank-graveyard 2, broken-fort 19, mine-crater 10, pilgrim-shrine 8, trench-line 28, derailed-train 34, scorched-fields 28, weeping-quarry 40, gas-line 56, burnt-convoy 28, angels-rest 28, four-towers 54, buried-sap 60, smoke-hollow 26.

**Checked.** The quick focus run on MOVE-30: 3,304 passed and the one seed above failed, mended since. Then, with both items, the classes touched, the slow `HumanMoveStressTest` and all the app host tests: 762 passed. Emulator, The Broken Fort: a jump from a 5" tower to a 3" bank, as an arc in 3D and a side curve in 2D; the model was put beside the gap by a throwaway build. The trench wall note was not looked at on screen, only tested.

**Left out.** Nothing.

**Phone test.** None (smoke step 5).
