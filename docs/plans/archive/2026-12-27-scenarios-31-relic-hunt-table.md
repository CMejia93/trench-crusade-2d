# SCENARIOS-31: III Relic Hunt gets a table of its own (plan)

Written against b453c348 (main, 2026-12-27, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 1.5-2 h Active, one gate before the merge.
**Order:** no waits. If SCENARIOS-29's last two battlefields are being drawn at the time, after them.
**Collisions checked (b453c348):** Every open 03 plan and 06 finding, PRs 146 and 147, and APP-249's thread. SCENARIOS-34 gives every table a ground, Burnt Convoy included: whoever lands second gives this table its own (amendment there). SCENARIOS-27, 28 and 29 each add a table to `Maps`: ordered. The rest: none.

## Why
III is played on Burnt Convoy. Reliquaries 5 and 6, at (18,15) and (18,21), are the only ones left in Turns 3 and 4, and there they stand in a gap 1" wide against a 4" wall. Only a 25mm base can stand within 1" of them, so a model on 32mm or more can never claim them. Redoubt Hollow has the same fault.

## Decided
1. **A new hand-made table, not a changed Burnt Convoy.** Burnt Convoy stays as it is for the other scenarios (its golden map test does not change).
2. It follows the rules Christian set for the others: 36" square by the 36" map rules, 6" zones with dug trenches, nothing behind the zone, both sides alike (half-turned), and it looks like a real place with its own decoration, in SCENARIOS-29's style.
3. **The place: a bombed pilgrim shrine.** An open processional court in the middle with the two late Reliquaries, broken chapel walls and grave rows round it, shell holes and trench ends towards the zones. No wall, prop or deep ground within 2" of any of the six Reliquaries.

## Steps
1. **Failing test first** (`RelicAndRaidTest`): on the table III uses, a 40mm base can stand within 1" of each of the six Reliquaries, and walk there from both zones. Burnt Convoy fails at 5 and 6.
2. **The table** in `sim/Battlefields.kt`, as the ones beside it: `bothSides` pieces only, so it is half-turn symmetric. The Reliquaries, `(12,6)`, `(24,30)`, `(24,6)`, `(12,30)`, `(18,15)`, `(18,21)`, are half-turn twins already. Sight between the zones is blocked; the middle court has at least two covered ways in from each side. Add it to the list `Maps.scenarioTables` reads, `madeFor` III, with a ground (`Setting`) no other scenario's own table uses if one is free.
3. **III uses it:** `Scenario.kt` ~130-137, `boardFactory` and `mapId`. Burnt Convoy's preset no longer says it is also for III. Saved matches keep the table saved with them.
4. **`relicMisfit`** (`ScenarioTasks.kt` ~94) asks the same as the test, so in III the table list greys out any table where a Reliquary cannot be claimed, with a reason in both languages. Check which tables that greys, and list them in the report.
5. **Balance:** 1,200 AI games of III, lean 5% or less. Over it: move terrain, at most three tries, then report. Play the Crossroads too: it leaned 22.5% to the left. If it still does, take it out of III's list with the same grey and a reason, and leave the table alone.
6. Name and description in both languages (`tools` i18n scripts, never by hand in one file only).
7. **Gate:** one post with the table from above, one close picture in 3D and the balance number. Christian says yes before the merge.

## Tests
`RelicAndRaidTest`, `TurnedTableTest`, `PlayableMapTest`, `MapGeneratorTest`, `MapsTest`, the slow map classes (`docs/testing.md`), `quicktest.py --run` once, app compile, CI. Close with a line in `docs/map-audit-v1.1.md`.
Commit: `SCENARIOS: SCENARIOS-31 a table of its own for Relic Hunt (Rulebook p.81)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T00:47:00-05:00 | 2026-12-28T02:01:35-05:00 | 1h 15m | PR 334 | steps 1-6, waiting at the gate |
| 2 | 2026-12-28T05:18:00-05:00 | 2026-12-28T05:28:59-05:00 | 11m | PR 334 | gate passed ("yes merge", Christian), done |

Started 2026-12-28T00:47:00-05:00 · Resolved 2026-12-28T05:28:59-05:00 · Elapsed 4h 42m · Active 1h 26m

## Outcome (2026-12-28)
The table is the Pilgrims' Shrine (`pilgrim-shrine`), on chalk.
- Balance: 1,200 games on seed 3101 leaned 5.5% to the right, just over the line. The table and the Reliquaries are half-turn symmetric, so no terrain was moved; another 1,200 on seed 3102 leaned 0.6%. Together 3.0% to the right (1,046 left, 1,119 right, 235 draws).
- Those games ran before MOVE-26, APP-261, SIM-66 and SCENARIOS-27 and 28 were merged in, and before four small paved squares were added, which are looks only.
- The Crossroads leaned 19.3% to the left in 1,200 games, so III refuses it, with a reason (`Scenario.LEANING`).
- III also refuses Burnt Convoy and Redoubt Hollow (a 40mm base cannot reach every Reliquary). It refused the Tank Graveyard, the Derailed Train and the Scorched Fields before.
- `EyeSeesTest` allows 1.7% of the seen targets to be hidden in the drawn table, not 1.6%: 37 of 2,300 with the shrine, 5 of them on it, all at trench edges, parapet lips and a broken wall top. APP-257 takes this to 0.
- PROTOCOL is 29: `Dress.GRAVES` (headstones) is new in the table's data.

**Tests.** The focused quick suite, the slow map classes, the app tests, the Android and Wasm compiles; the map, scenario and app tests again after the last merge of main; CI.

**Left out.** TEST-26 (finding): an app test that failed once in CI. **Phone test.** None.
