# SCENARIOS-17, RULES-22: smoke only from a Smokescreen (plan)

Written against 7d702afd (main, 2026-12-23, the planner). Read in the code only: nothing changed or run. Christian, 2026-12-23: "Smoke should only be used by new Antioch 'smoke screen' not on every map."

**Lane, model, size:** SCENARIOS-17 [CODE] [Sonnet], 60-75 min. RULES-22 [THREAD] [Opus], 2-3 h, after it.
**Collisions checked (7d702afd):** APP-228 (code on main, waits for a look): SCENARIOS-17 takes its smoke off the tables, so it needs no look; RULES-22 reuses its mesh. SIM-52/51, SIM-46, SIM-44, SIM-48: open sight lines change every game, so never land SCENARIOS-17 between one's "before" and "after" games; SIM-51/52's branches also edit `Ai.kt` (RULES-22). PR 222 edits `GameState.kt`, `InteractiveSession.kt`, `MatchRecord.kt` and the catalogs, APP-205's branch `Board.kt`, `HdBoard.kt` and the catalogs: other lines, rebase. APP-227 and APP-218 edit `TableRenderer.kt` (RULES-22): one thread at a time.

## Today
- All 11 tables place smoke that blocks sight at any height (`Maps.kt`, six built; `MapGenerator.buildStrip`, five generated). The rule is real (Rulebook p.31) and p.32 suggests smoke for No Man's Land, so leaving it out is Christian's house choice, not a rules fix.
- Smokescreen itself does nothing in a match: `UNMODELED`, "not simulated" on its card. Four New Antioch templates carry one.

## SCENARIOS-17: no smoke on any table
1. **Tests first:** in `NewTablesTest` and `MapGeneratorTest`, no table of `Maps.all` and no new `SQUARE_36` map (20 seeds) has a smoke cell. The archetype count for smoke becomes 0, with "Christian, 2026-12-23" beside it.
2. **Built tables:** remove the six `smokeCloud` placements. Nothing takes their place.
3. **Generated tables:** keep each one's other pieces exactly where they are. The smoke rolls come before the decks', so `buildStrip` still makes the same rolls, throws included, and only leaves out the placement. Test: before and after, every table's pieces other than smoke are equal (write the "before" list down first). Do the same for the older profiles' loop.
4. **Smoke Hollow** keeps its id (setup choices store it) and is renamed "Redoubt Hollow" (Spanish "Hondonada del Reducto"). Rewrite its blurb and scene, and the smoke words in the logic texts of Cinder Shelf, Forward Saps, Gallows Redoubt, Shattered Abbey and the generated tables, in both languages.
5. **Map Builder:** take the smoke piece and its group out of `PieceCatalog`, and its line out of the map legend. A saved map of the player's that has smoke loads without it (`MapIo`, a test with an old file). A saved match keeps the table it was saved with.
6. **Keep the engine's smoke** (`Board.isSmoke`, `Sight`, `SmokeMesh`, `smokeHides`): the rule and its tests stay, on boards the tests build. `SmokeMeshTest` "every smoke cell of the tables" and `SightTest`'s Cinder Shelf case get a board of their own.
7. **Sight without smoke:** run the validator on the 11 tables. If a hard check fails on one, stop and report it, with no new piece. Then 100 games of Scenario I and of Elimination, before and after: wins by side, shots per game, Turn of the first casualty. Report them; a lean above 60-40 goes to 06, not fixed here. Re-seed seeded tests that turn.
8. **Docs:** 07 step 3 loses its smoke sentence; `docs/map-audit-v1.1.md` smoke row; close APP-228 and drop SIM-54 (no table has a cell to stand in; its line can come back if smoke does).

Commit: `SCENARIOS: SCENARIOS-17 no smoke on the tables`.

## RULES-22: the Smokescreen works
**Rule** (Rulebook p.73, Swathed in Smoke; New Antioch, 4 Glory, Limit 1): after deployment its player may use it: the battlefield is split in 4 equal quarters and one is swathed in smoke. Ranged Attacks whose Line of Sight crosses any part of that quarter get -1 DICE. **It does not block sight**, and it counts for both sides' shots.

9. **Tests first** (`SmokescreenTest`): a shot across the quarter, from inside it, into it, and along its edge outside; both sides' shots; a melee attack and a charge unchanged; not used, no change; a side without one is never asked; the odds list names it.
10. **The choice:** in `Deployment.run`, after everything is placed (beside Explosive Charges): a `ChoiceCard` with "Do not use it" and the four quarters, through `AltarHooks.choose`. The quarters come from the battlefield inside the rim. The AI takes the quarter most enemy shots at its models would cross, less what its own shots lose, or none when that is not positive.
11. **The effect:** `GameState.smokeQuarters`, one per Smokescreen used. In `attackContext`, for a ranged attack, add "Smokescreen" -1 when the segment between the two bases' centres (the gun's for a battery) touches the quarter. Necrotic Gaze has its own list (`GameTurns.kt` ~115): add it there. Two players' Smokescreens count one each (house reading: the book does not say).
12. **Seen on the table:** `ViewState` carries the quarters. 2D: a light haze over the quarter with a dashed edge. 3D and Eye view: `SmokeMesh` for that area, knee high and faint (alpha about 0.15), with no wall in the Eye view, since it can be seen through. The odds breakdown already lists the -1.
13. **Online and saved matches:** the choice is answered and recorded like the other deployment cards; round trip in `ProtocolRoundTripTest`; raise `PROTOCOL` if a frame changes.
14. **Labels:** remove `UNMODELED` and "(not simulated)" in both languages; `NotSimulatedLabelsTest`, `docs/not-simulated-flags-v1.1.md`, and the notes of the four templates.

Commit: `RULES: RULES-22 the Smokescreen swathes a quarter in smoke`.

## Tests and docs
`python tools/quicktest.py --run`, `I18nCatalogTest`, app compile, `:app:testDebugUnitTest`. RULES-22 adds one line to 07: a New Antioch list with a Smokescreen asks for a quarter after deployment and shows it in 2D and 3D.

## Execution log (SCENARIOS-17)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T13:36:00-05:00 | 2026-12-23T14:14:00-05:00 | 38m | `SCENARIOS: SCENARIOS-17` | done (Opus, tagged Sonnet) |

Started 2026-12-23T13:36:00-05:00 · Resolved 2026-12-23T14:14:00-05:00 · Elapsed 38m · Active 38m

## Execution log (RULES-22)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud) | 2026-12-23T15:03:00-05:00 | 2026-12-23T15:35:00-05:00 | 32m | 7a57647d | done; stale check: no drift; rebased onto APP-216 and BUILD-31 |

Started 2026-12-23T15:03:00-05:00 · Resolved 2026-12-23T15:35:00-05:00 · Elapsed 32m · Active 32m

## Outcome (2026-12-23, SCENARIOS-17)
**Intent:** smoke comes only from New Antioch's Smokescreen, so no table blocks sight with it.

**Applied:** steps 1-8 as written. The generator still makes the smoke's rolls and uses up its ids. `generated-pieces.txt` holds the five presets' pieces, and those of three old-profile tables, as they were before (`leavingTheSmokeOutMovesNoOtherPiece`). A probe compared 102 tables (the eleven, 60 seeds of `SQUARE_36`, 20 with a trench, 20 of the 43" profile): every piece is where it was. One changed otherwise: on seed 46, not a table of the collection, a zone wall is thicker where the smoke had kept it thin.
- **Step 5:** `MapIo` leaves smoke out of files of schemas 2 to 4. A saved match holds its board (`BoardDto`), so it keeps its smoke.
- **Step 7:** all eleven tables pass every check, hard and soft; the scores moved by 0.5 at most. 100 games each, templates of 800 Ducats, every pairing played from both edges, wins by table edge:

| | Left / right / draw | Shots a game | First casualty (Turn) |
|---|---|---|---|
| Scenario I, before | 47 / 49 / 4 | 17.7 | 1.55 |
| Scenario I, after | 47 / 48 / 5 | 18.1 | 1.66 |
| Elimination, before | 55 / 42 / 3 | 15.6 | 2.11 |
| Elimination, after | 42 / 54 / 4 | 16.4 | 2.15 |

No lean above 60-40, so no finding; 100 games are too few to read anything into Elimination's swing.
- **For SIM-51, SIM-52, SIM-46, SIM-44, SIM-48:** no run of theirs was recorded when this landed. A "before" run made on a table with smoke no longer counts.

**Left out:** nothing. SIM-54 dropped, as planned. **Phone test:** none.

## Outcome (2026-12-23, RULES-22)
**Intent:** a New Antioch warband that pays 4 Glory for a Smokescreen gets what the book says: a quarter of the battlefield in smoke, and -1 DICE to the shots that cross it.

**Applied:** steps 9-14 (`GameSmoke.kt`, `SmokeHaze.kt`, `SmokescreenTest`, 11 tests).
- **The effect** is in `attackContext`, Necrotic Gaze's list and also `pointContext`, so a BLAST aimed at a point (and APP-216's Fire button) loses the die as well. A line that only touches the quarter's edge counts as crossing it.
- **The AI** counts each shooter once, by the share of its targets the smoke would lie before, its own shooters against it; it keeps the Smokescreen when no quarter helps.
- **Batches too:** `Simulator.newGame` (Warband vs warband, `BatchJob`), which does not go through `Deployment.run`, lets the AI use it after its random set-up, as it does the Altars and the gun batteries. Only lists with a Smokescreen play differently.
- **3D:** a mesh of its own instead of `SmokeMesh`, which is a wall on whole cells: a sheet 0.4" over each cell's ground (alpha 0.15) and a strip round the quarter's edge (0.3); the Eye view sees over it.
- **Wire:** `PROTOCOL` is 8. A match saved, or an online app from before this, is refused, as after every rise.

**Tests:** the 261 classes `quicktest.py` picks (2,000 tests), and the slow `AntiochTest`, `SimTest`, `FullGameStressTest`, `DeployRestEveryWarbandTest`, `LoopbackMatchTest`; after the rebase the 22 classes nearest to it, on Kotlin 2.4.21.

**Left out:** nothing. The haze's strength in 3D was set without seeing it on a device. **Phone test:** smoke check, step 3.
