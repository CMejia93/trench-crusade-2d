# RULES-30, 31, 32, 33, 35: five general rules of the Rulebook the game lacks (plan)

Written against 4fb08465 (main, 2026-12-25, the planner). No code changed or run. The pages were read by the planner after the first version (2026-12-25): the readings below are settled, and the books are not needed to build this.

**Lane, model, size:** [THREAD] [Opus], one thread, one commit each, 5-7 h. In this order: RULES-33 (30 min), RULES-31 (1 h), RULES-35 (45 min), RULES-30 (2-3 h), RULES-32 (1.5-2 h, the AI plays differently).
**Order:** after MOVE-22 is merged or closed: all five change games. Not beside another AI or movement item, nor beside RULES-34 (same files).
**Collisions checked (4fb08465):** SIM-59 and MOVE-22 have started (`Ai.kt`, `GameState.standAt`, geometry): wait for them. RULES-27: one block of `GameTurns.kt` and texts; before or after, not at the same moment. APP-237, APP-227, APP-103, APP-146: `app/` only. BUILDER-31: `Roster.kt`. TEST-23: tests and `tools/rule-tests.json`; rebase on it. Branches on GitHub: `claude/app-238` (display of roll parts), the rest merged.

**For every item:** log and card texts in English and Spanish. The rule's name goes into `tools/general-rules.json` with its page and its test into `tools/rule-tests.json` (`general/<name>`) if not there yet. The line in `docs/rules-audit-v1.1.md` says it is applied.

## RULES-33: no markers against a roll an ability forces (p.15)
1. **The page:** when an ability forces an enemy to do something that needs a Success Roll, no markers may be spent to add -DICE, unless the ability says otherwise. Blessing Markers (+DICE) stay allowed. The same paragraph lets a model used outside its Activation keep its own abilities, but none that are "once per Activation": if one is offered on a forced roll today, a finding.
2. `testDice` (`GameRolls.kt`) gets `forced: Boolean = false`; when true it skips `bloodOnTest` (Overindulgence too). Fixed penalties (Lustful, Leeching Presence, Unholy Hymns) are not markers and stay.
3. Pass `forced = true` in `forcedClimb` and in `forcedPath`'s Dangerous Terrain roll (`GameMovement.kt`), but only when the ability belongs to the other side: a model moved by a friend is not an enemy. `forcedPath` does not know who moves the model: add the mover's side to it and give it at every caller.
4. Not touched, by the planner's reading: KNEEL BEFORE ME (the charger's own Activation), RAPT IN PLEASURE and POWER OF THE BLACK GRAIL (the model's own rule).  The page agrees.
5. What is shown: where a preview counts markers for such a roll, the same.
6. Tests: a model with 3 Blood Markers pushed up a step and into wire by an enemy: `spendOnTest` is never asked; the same climb in its own Move: it is.

Commit: `RULES: RULES-33 no markers against a roll an enemy ability forces`

## RULES-31: ☼ count for Victory Points in the Great War (p.98)
1. **The page:** ducats divided by 10, rounded up, plus 3 per ☼, worked out apart. Battlekit, Glory Items and upgrades count in both. Its example is a test: 100 ducats and 6 ☼ give 28 VP.
2. `GameState.gloryOf(m)`: the variant's own price (`warbandGlory`, now used by the AI only; correct its comment), else `data.gloryCost(m.def)`. `GameState.takenVp(m)` = `(cost(m) + 9) / 10 + 3 * gloryOf(m)`.
3. The six places call it: `GameAttacks.kt:929`, `GameRolls.kt:161`, `GameSpecials.kt:416, 429, 577`, `GameFactions.kt:239`. Best as one `scoreTaken(m)` that also holds the scenario check. Make sure a restored match and an online one have `warbandGlory` as they have `warbandCosts`.
4. **Elimination is not part of this:** it is won by value, each ☼ worth 30 ducats (SCENARIOS-19, which should be in first; use its `worth` helpers). This item is XII only.
5. Texts: `scenario.brief.vpPerTen` (EN, ES) and the comments of `Scenario.kt`; search `docs/` and the app for other words of the sum. **The AI:** `GLORY_DUCATS` (`Ai.kt:24`) counts a ☼ as 10 ducats, while XII and Elimination now score it as 30. Set it to 30 in those two, 10 elsewhere, and measure the lists with ☼ (seeds 11 and 12); keep 10 if they lose clearly.
6. Tests: a Mercenary with a ☼ price and one ducat-only model, in XII, by an attack, a fall and Unsummon; Scenario I unchanged.

Commit: `RULES: RULES-31 a model's ☼ score Victory Points in XII`

## RULES-35: the holder of the Initiative orders simultaneous tasks (pp.16, 23, 77)
1. **The pages:** first the Initiative, then the start-of-turn tasks, in the order its holder chooses; the end-of-turn tasks, after the Morale Phase, and things that happen at once likewise. In `startTurn` (`GameTurns.kt`) work out the Initiative first (the count, the roll-off, Morphean Mind), then the start-of-turn tasks: `pettyNobleSin`, `favourOfTheLord`, and `elementalObstacles` on Turn 1 if its own text says "start of the turn". Neither of the first two rolls dice, so the seeds stay the same; check `elementalObstacles`.
2. Every loop `for (side in 0..1)` over such tasks goes in the order `initiative, 1 - initiative`, as `morale` does. The same in `endTurn` and `endOfGame` where the order can matter.
3. **No question to the player:** the holder's own tasks go first. List each pair of tasks that can meet; if for one of them the order changes the result, add a prompt for that pair only (through `BloodChooser`, default: own first). Planner's reading: there is none today. Write the list in `docs/rules-audit-v1.1.md`.
4. Tests: with side B holding the Initiative its Petty Noble and Favour come first in the log; a prompt inside a task sees the right `initiative`.

Commit: `RULES: RULES-35 start-of-turn tasks come after the Initiative, its holder's first`

## RULES-30: taken Down beside a ledge (p.23)
1. **The page:** a model that *would be* taken Down within 1" of a ledge takes a plain Success Roll **before** it is Down, so without the -1 DICE of a Down model. Success: Down where it is. Failure: it Falls from the **nearest** ledge, no choice, and is **then** taken Down. Falling (p.20): to the first flat surface it can occupy beneath; the Injury Roll only from 3"; no free strikes. p.78 (Glorious Deeds): a model that an attack takes Down and that dies of the Fall was taken Out of Action **by the attacker**. Planner's readings: "ledge" is a drop of 3" or more, as for the Lightbringer Rifle; a model already Down does not roll.
2. One function in `GameMovement.kt`, `ledgeCheck(m, rng)`: nothing for a model off the table, inside another, FLYING or levitating (`levitates`). It finds the nearest free cell that `falls` within 1" of the base, measured in inches between base and edge, not in cells: take the search of `pushOverLedge` and give it the reach (2" there, 1" here; keep `deckBars`). No such cell: no roll. Else `testDice` and `blessRoll`, the roll's card ("LEDGE", EN and ES), and on a Failure the model moves there, drawn with `Motion` as the other falls are, takes `fallInjury`, and is Down if still alive.
3. **Call it once per time a model goes from standing to Down**, after the card of the roll that did it and before the status is set. In the game the Blood Marker of the Down result is placed as today; a Down from the Fall itself then counts as a model not yet Down.
   **The kill is the attacker's:** `fallInjury` sets Out of Action without a killer. Give it an optional attacker, and take the counting at `GameAttacks.kt:914-945` (kills, deeds, melee kills of the Turn) into a function both call. Sharpshooter does not count then (p.78 says so). The places (4fb08465): `GameAttacks.kt:912`, `GameRolls.kt:158` (from falls and Dangerous Terrain: a model that has just fallen lies at the foot, so this seldom matters), `placeDown` (`GameTurns.kt:98`; its callers must hand over `rng`), `GameMovement.kt:1282` and `1294`, `GameSpecials.kt:745, 835, 879, 881`. Not `GameSpecials.kt:717` and `GameTurns.kt:188` (inside a Sin Eater). Better: a single `takeDown(m, rng)` for all of them, so none is forgotten.
4. **Traps:** the model may be gone or somewhere else afterwards. A second attack of the same ACTION must ask again whether it is still in reach (the CLEAVE loop does, `near(m, t)`); the end of a move that stops on the way (`walkTrail` moves a model back to where it can stand) must not pull it back up; a mine or Dangerous Terrain at the foot; `endAct` for the active model; Lightbringer's own push must not fall twice. A model that is already Down does not roll.
5. Undo, a saved match and online play repeat rolls in order: the new roll goes through the same `rng` and `emit`, so nothing else is needed. Matches saved before may come back different (`MatchMark` says so).
6. AI: no change now; its odds leave out the extra injury, as they leave out other small things. A finding if it matters.
7. Tests, on a table with a platform 3" high: Down at the edge with a failed roll falls and takes the Injury Roll; with a passed one stays; 1.5" from the edge no roll; FLYING no roll; an already Down model hit again no roll; a charge's Diving failure; the second CLEAVE swing does not follow it down; the roll has no Down penalty; an ELITE killed by the Fall counts for its attacker's Elite Hunter.

Commit: `RULES: RULES-30 a model taken Down beside a ledge may Fall`

## RULES-32: moving while engaged (p.17)
**Rule:** a model that starts within 1" of enemies may Move or Dash if it stays within 1" of every one of them for the whole move. `docs/tabletop-movement-v1.1.md` line 112 has it.
1. **The page:** the model stays within 1" of every enemy it started within 1" of during the whole move, or it retreats. Only a Charge may bring it within 1" of another enemy, so not here. Down enemies are enemies too: they count, as `near` does today. The same for a Dash, after its Risky Success Roll.
2. `engagedSearch(m, allowance)` beside `moveSearch`: the same walk, but a cell is free only if the base is within 1" (`touch`) of every enemy it started with, and of no other. FLYING: the same condition along the whole line, not only at the end. Not across a Jump or a climb over whose middle leaves an enemy.
3. `legalActions` (`GameTurns.kt`): an engaged model that is `held` gets these cells as `Action.Move`, and as `Action.Dash` with the Dash's own limits (`dashCells`, `noDash`). Models that may leave anyway (Elitist, Grand Anchorite, Amalgam) keep what they have plus these. `apply`, `movePlanH` and the route drawn must use the same search: find every reader of `moveSearch` and `moveCellsH`. No free strike: the model never leaves anyone.
4. A model within 1" of a Saint with Wrathful Cherub Face, or held by the Tormentor Chain, keeps those rules (`act.cherub`, `retreatCellsH`).
5. App: Move and Dash are now lit for an engaged model with somewhere to go; the reason shown on a grey button must stay true. No new control.
6. **AI:** the new cells cost time and may tempt it to shuffle. Score them as any Move (`Ai.kt:825`); check that the threat and free-strike terms do not count the enemies it stays beside twice. Time 100 games before and after (under 3% slower), then the usual measure (`tools/` of SIM-51/52, memory "ai-measuring"): ten lists, seeds 11 and 12. No list may lose clearly beyond the noise written there; if one does, the AI does not offer itself the move unless it reaches an objective, cover or height, and players keep it.
7. Tests: turn round the two that say otherwise (`SimTest` "an engaged model can fight or retreat but not move, charge or shoot": now not charge or shoot, and moves only within 1"; `DashTest` "no dash while engaged"); a model between two enemies; one that would brush a third; a FLYING one. New seeds for `SkirmisherPromptTest` and `TwoSeatSessionTest` only if they no longer reach their moment.

Commit: `RULES: RULES-32 an engaged model may Move or Dash within 1" of its enemies`

## Checks
After each item its own tests. At the end `python tools/quicktest.py --run` and the slow classes of `docs/testing.md` that play whole games. Seeded games change: golden values move in the commit that changes them, and it says so. CI judges the rest.
**Phone test:** one line in 07 for RULES-32 (a model next to an enemy: tap Move, only the cells beside it light up).

## Amendment (2026-12-25, code)
- **RULES-35, a pair that does meet:** with Chemistry & Alchemy on both sides, each sets up its Elemental Obstacle at the start of the first Turn, and the second may not use the piece the first took. So its Initiative holder is asked who goes first (`ChoiceCard`, own first by default). No other pair can change the other's result.
- **RULES-30, more places:** the Lance's New Sensations, the Murad Bombard's echo and the Eye of God also take models Down. `ledgeSpot` measures from the base to the edge, so the Lightbringer Rifle's 2" is now a true 2".
- **RULES-32, the Retreat button:** the app took a drag for a Retreat only when no Move was open, so with both open nobody could have dragged a Retreat. The bar's Retreat button (and its key) now chooses which one a drag means; a tap goes by the cell, since no cell is in both.
- **RULES-32, measured another way:** instead of ten lists before and after, every template played itself, one side's AI offered the new moves and the other's not. That answers the question directly, with less noise.

## Execution log
RULES-33:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T02:16:00-05:00 | 2026-12-25T02:18:00-05:00 | 2m | 1464531f | done |

RULES-31:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T02:18:00-05:00 | 2026-12-25T02:23:00-05:00 | 5m | 5d4c1734 | done, amended |

RULES-35:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T02:23:00-05:00 | 2026-12-25T02:25:00-05:00 | 2m | fd77ab0a | done, amended |

RULES-30:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T02:25:00-05:00 | 2026-12-25T02:30:00-05:00 | 5m | aae19ba1 | done, amended |

RULES-32:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| secondary account, cloud (Opus) | 2026-12-25T02:30:00-05:00 | 2026-12-25T03:25:00-05:00 | 55m | 11c4e720 | done, amended |

## Outcome (2026-12-25)
**Intent.** Play five general rules of the Rulebook the game lacked or did differently.

**Applied solution** (pull request 243).
- **RULES-33** (1464531f): `testDice(forced)`, and the mover's side handed to `forcedPath`, `forcedClimb` and `blowBack`. `ForcedRollMarkersTest`.
- **RULES-31** (5d4c1734): `gloryOf`, `takenVp` and `scoreTaken`, read by the six places. `GreatWarGloryTest`. The AI counts a ☼ as 30 ducats in XII and Elimination: against itself at 10 it won 751 to 737 in XII and 976 to 981 in Elimination, so nothing is lost; kept, as the scores count it.
- **RULES-35** (fd77ab0a): `taskOrder` and `startOfTurnTasks`, after the Initiative. `TaskOrderTest`. The list of pairs is in `docs/rules-audit-v1.1.md`.
- **RULES-30** (aae19ba1): `ledgeCheck` after `placeDown`, `takeDown`, an attack's Down and a hazard's; while a move is under way it waits for its end (`holdLedges`, `settleLedges`). A model that a Fall put Down and the table has no room for goes back up without falling again. `creditKill` counts the attacker's kill for both. `LedgeDownTest`. The AI's odds leave out the Fall.
- **RULES-32** (11c4e720): `moveSearch` gives a model with enemies within 1" the cells beside all of them (`engagedSearch`); one they do not hold (Elitist, Grand Anchorite, Amalgam) keeps its free Move too, but a Dash leaves nobody. Points, ghosts, routes and ranges follow. `EngagedMoveTest`. An AI offered these moves won 373 to 353 in Scenario I and 298 to 286 in Elimination against one that was not (195 warbands, each against itself). 100 games take 1.7% longer than just before it.

**Left out** (RULES-36). The Herodic Hammer's second attack (Press Down) is worked out before the Fall. The Slavemaster's "move" is still not offered for a Yoke Fiend beside an enemy, since the game picks that move's cell itself.

**Phone test:** smoke check step 5.
