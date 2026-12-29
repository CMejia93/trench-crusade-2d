# SCENARIOS-38: a third of the games on the Old Front Line are drawn (plan)

Written against fe7a16d3 (main, planning conversation, 2026-12-27). No code changed or run. Rule read in the Rulebook, p.93.

**Lane, model, size:** [THREAD] [Opus], 1-1.5 h Active, much of it games running. No gate: looks do not change.
**Order:** after MOVE-26 (its games count climbs and roofs). Not beside an AI item (SIM-65, SIM-66, SCENARIOS-27, 28) or SCENARIOS-37: all play thousands of games.
**Collisions checked (fe7a16d3):** SCENARIOS-37: `Battlefields.kt`, another table, ordered. SCENARIOS-31: `Maps.kt`, a table of its own, ordered. SCENARIOS-33, 34: looks of other tables; `Maps.kt` possible, whoever merges second rebases. MOVE-26 (being built): `Board.kt` of the engine, ordered. The rest: none.

## What is known
In IX a side scores only at the end, from Glorious Deeds; with none on either side the game is drawn. On the Old Front Line 402 of 1,200 AI games were drawn; the other battlefields, in other scenarios, draw 2 to 9%. The sides are even (+2.7%).

**A fault found in the code.** Trench Raider, the dearest deed (3 VP), asks for "a Trench section that is at least 6" long and is wholly within 8" of the enemy Deployment Zone" (p.93). `Board.trenchSections` holds only what a piece names as its section. `works` (`Battlefields.kt` ~25), which digs this table's fire and support trenches, names none for its two pieces. So on the table made of trenches only the trenches inside the zones count, for the deed and for the AI, which goes to `raidSections` (`ScenarioPlay.kt` ~166). By their drawings the west trench has straight runs of 9" and 8" at x = 11, 6" from the left zone, and the east one a run of 16" at x = 23, 7" from the right zone. All should count.

**Reading (settled):** in trenches that join, a section is a straight run of at least 6" of dug trench, along one column or row, also across two pieces that meet. Capturing is as now: a model in it and no enemy within 1" of it.

## Steps
1. **Measure as it is:** 1,200 games of IX on the Canal Docks and 1,200 on the Old Front Line, same lists and seeds, run side by side. For each: draws at 0-0 and draws at equal VP, and how often each deed was scored.
2. **Failing test** (`PlacesTest`): on the Old Front Line `raidSections` gives each side a section outside the zones, and every cell of a section is dug trench.
3. **Fix:** `Maps.board` adds the straight runs of the cells dug by `works` pieces after the table is painted. `sectionCol` cannot do it: it takes the whole column of a piece, gaps included. Other tables' sections stay as they are, except those with `works` pieces: list what changes there (the Command Post's headquarters trench).
4. **Measure the Old Front Line again,** 1,200 games on new seeds.
   - Draws no more than 5 points over the Canal Docks': done.
   - Still more: count where the models end the game and how many Activations go by with nothing in sight, and write the finding in 06 with the numbers. No change of terrain, AI or scoring in this item.
   - The Canal Docks draw as often from the start: it is how IX scores, as the book has it. Keep step 3 and write that down.
5. The sides must stay under 5% apart. If step 3 breaks that, report the numbers before merging.
6. `docs/map-audit-v1.1.md`: the reading, with its page, and the two tables' numbers.

## Checks
`PlacesTest`, `MapsTest`, `ZoneTrenchTest`, `DugTrenchTest`, `MapIoTest`, `ScenarioZonesTest`, `python tools/runtests.py --quick --focus`, the slow `ScenarioTest`. A saved match keeps the sections it was saved with.
**Phone test:** none.

Commit: `SCENARIOS: SCENARIOS-38 the Old Front Line's own trenches count for Trench Raider (Rulebook p.93)`

## Amendment (2026-12-28, SIM-70)
Runs after SIM-70 (backlog): solid parts of terrain will block sight, so games measured before it would not compare. Both tables of step 1 are measured with SIM-70 in. The waits on MOVE-26 and SIM-68 are over.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T21:30:37-05:00 | 2026-12-28T22:17:58-05:00 | 47m | PR 359 | done; stale check: small drift |

Started 2026-12-28T21:30-05:00 · Resolved 2026-12-28T22:17-05:00 · Elapsed 47m · Active 47m

## Outcome (2026-12-28)
**Intent:** fewer drawn games of IX on the Old Front Line, by counting the trenches the table is made of for Trench Raider (Rulebook p.93).
**Applied solution:** `Maps.board` adds every straight run of 6" or more of dug trench (`Maps.straightRuns`), along a column or a row and across pieces that meet, for the trenches that name no section of their own. Test: `PlacesTest`, run failing first.
**Measured:** 1,200 AI games of IX each, six 700-ducat templates of six factions, each against itself, 200 games a list, sides swapped every other game. A deed is counted once for each side that scored it (2,400 sides).

| Table | Seed | Draws | At 0-0 | At equal VP | Left, right | Trench Raider | Risk It All | No Escape | Elite Hunter | Reaper | The Real Killer | Personal Revenge | Death From Above |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Canal Docks | 3801 | 530 (44.2%) | 59 | 471 | 365, 305 | 563 | 1,609 | 90 | 111 | 82 | 59 | 16 | 0 |
| Old Front Line, before | 3801 | 497 (41.4%) | 96 | 401 | 345, 358 | 529 | 1,383 | 125 | 108 | 55 | 111 | 7 | 0 |
| **Old Front Line, after** | 3802 | **331 (27.6%)** | 41 | 290 | 426, 443 | 1,366 | 1,313 | 172 | 109 | 64 | 100 | 23 | 0 |

Draws are 16.6 points under the Canal Docks', and the sides 1.4% apart (right minus left), so step 4 ends here. The third drawn in SCENARIOS-29 came from another list, which it does not name; only the rows above compare with each other.
**Differs from the plan:**
- The plan's distances left out the 2" parapet between a zone and No Man's Land. The 16" run at x = 23 is 9" from the right zone, so it does not count; the 8" run beside it, at x = 24 (rows 12 to 19), is 8" away and does. On the left the two runs at x = 11 (9" and 8") count, 8" away.
- The pieces that change are all the `works` ones, but no other table has a run within 8" of a zone, so what can be raided there is as before (checked: Command Post, Broken Fort, Mine Crater). The Mine Crater's cut trenches named their first column, gaps included; now they have their straight runs.
- Most draws are at equal VP, not at 0-0: both sides score the same deeds.
**Left out:** the Canal Docks, IX's own table, draws 44% of its games: SCENARIOS-40 (finding).
**Phone test:** none.
