# SIM-26 and MOVE-8: a model's cell and its base point fall out of step (plan)

Written against commit 0efaa78 (2026-12-15, Team account). No code changed, no Gradle run: the causes below come from reading the code and must be confirmed by the repro in step 1 of each item.

**SIM-26:** [CODE] [Opus], 30-45 min (one-line fix plus a pinned-seed test; SIM-22 took 24 min).
**MOVE-8:** [CODE] [Opus], 45-75 min (the cause is less certain: two candidates, one repro decides).

One plan for both because they were found together by the same slow test (`TerrainTest > games on the scenario boards keep their invariants...`), share the repro harness, and both are about `ModelState.pos` (the cell) and `ModelState.at` (the base's point) disagreeing. Run SIM-26 first: its fix may also clear MOVE-8.

## The failing games
`TerrainTest.kt` ~270-282: warbands `a` = yuzbasi, janissary x2, azeb-skirmisher; `b` = brazen-bull, azeb-skirmisher, azeb-flamer, lion-of-jabir; `rng = SeededRng(11L * 1_000_003 + i)`, `aOnLeft = i % 2 == 0`, two `HeuristicAi(BALANCED)`, `invariantViolations()` checked after every step.
- **SIM-26:** Scenario I, `i = 46` (a on the left). Turn 3: "two models share Pos(x=15, y=10)" (a Janissary of `a` and the Azeb Skirmisher of `b`).
- **MOVE-8:** Scenario XII (highlands), `i = 33` (b on the left). Turn 1: "Brazen Bull#4(B)'s base reaches into terrain at Pt(x=100, y=3150)". Correction to the finding: the Brazen Bull has a **60mm** base (`models.json`, `brazen-bull`), radius 1.18". At x = 1.00" it hangs 0.18" over the left table edge; the "terrain" in the message is the edge (`Geometry.place` "off the table edge"). Pt(100, 3150) is the left edge spot of cell (1,31), not a cell centre, so the point was chosen by `standAt`, not by the initial deployment.

## SIM-26: what the code does (0efaa78)
`Ai.kt` ~225-248, `dashChargeSetups`: for each candidate Dash cell it sets `m.pos = c` (the setter runs `placer`, which moves `m.at` too), scores a charge from there, and in `finally` restores **only** `m.at = startAt`. `m.pos` is never put back. Until 3ab2209 (tabletop movement P3a+P3b) the `finally` was `m.pos = start`; that commit swapped it for `m.at = startAt` instead of adding it.

So after the AI weighs Dash-then-charge set-ups, the model's cell is the last cell tried while its base is back where it stood. If the model then does not move (it shoots, or ends), its `pos` stays on that cell. Anything that checks bases by point (`crowded`, `standAt`'s `near`) sees the cell as free, so an enemy can move onto it, and the cell check reports two models sharing it. A Janissary (melee, Dash-charge candidate) fits this exactly.

### Steps
1. **Repro first.** Add `PlacementReproTest` (not slow): play Scenario I game 46 with the exact set-up above, stopping at the first invariant violation, and assert the list is empty. Confirm it fails with the same message. If `Simulator.playOne` and the test's own loop give different games, copy the test's loop (`newGame` + `Game(...).play(rng) { ... }`), not `playOne`.
2. Confirm the cause: log `m.pos` and `m.at.cell` for the Janissary after its activation in turn 3 (or assert `m.pos == m.at.cell` for every model in the repro's per-step hook). Expected: they differ right after a `dashChargeSetups` call. If they don't, stop and write what you found in the Execution log, then follow 01 "A finding that disrupts the plan" (`[BLOCKER]` on SIM-26).
3. Fix: in `dashChargeSetups`, `finally { m.pos = start; m.at = startAt }` (in that order: the setter moves `at`, then `at` is put back exactly). Grep for other trial moves of the same shape (`tools/grep.sh -n "finally { .*\.at = " -- engine/src/main`; also the `t.at = home` in `GameMovement.kt` ~536 and `Ai.kt` ~244) and make sure each restores both fields.
4. Guard: add a `pos`/`at` agreement line to `invariantViolations()` (`GameState.kt` ~756): `if (m.at.cell != m.pos) v += "${name(m)} stands at ${m.at} outside its cell ${m.pos}"`. Before keeping it, check that no legitimate state puts a base point outside its own cell (edge spots of `ClearanceMap.EDGE_SPOTS` are inside the cell; a point exactly on the far edge is `UNIT - 1`). If the quick suite or the slow classes turn red on it for a reason that is not this bug, drop the line and write a TEST finding instead of chasing it inside SIM-26.

### Tests
- `PlacementReproTest > scenario I game 46 keeps its invariants` (the pinned seed, one game, a few seconds: stays in the quick suite).
- A small unit test on the AI: a Janissary 14" from an enemy it cannot charge yet; after `pickAction`, `m.pos` and `m.at` are what they were before. Cite no book page (AI, not a rule).
- Then the quick suite, the 13 slow classes, and `TerrainTest` in full (it is slow).

Commit: `SIM: SIM-26 the AI puts the model back on its cell after weighing Dash-charge set-ups`.

## MOVE-8: two candidates (0efaa78)
1. **The AI desync above.** If the Bull's `pos` is left on a trial cell, the next `pos` change (a move from the wrong cell, or `placer` re-running) can pick a bad spot. SIM-26's fix may clear MOVE-8 by itself.
2. **The placer's no-terrain fallback.** `GameState.kt` ~426: `placer = { m, p -> standAt(p, m) ?: standAt(p, m, terrain = false) }`. When every spot of the cell that fits the terrain overlaps another base, the fallback drops the terrain test and takes a spot that only avoids the other bases. For a 60mm base in column 1 that is the left edge spot x = 1.00", 0.18" off the table. A crowded zone makes this likely: `Simulator.newGame`'s `deploy` (`Simulator.kt` ~74-88) keeps models on different **cells** (`taken`) but never checks that the **bases** clear each other, so a 60mm Bull can be set up overlapping a neighbour one cell away. It also accepts any free passable cell after 200 tries without the clearance test (`tries < 200 && ...`); unlikely to matter on a 3-column zone, but it is the same kind of hole.

### Steps
1. Run the MOVE-8 game (Scenario XII, `i = 33`) in `PlacementReproTest` **after** SIM-26's fix. If it now keeps its invariants, keep the test as MOVE-8's regression test, write "cleared by SIM-26" in the Outcome, and skip to step 5.
2. If it still fails: find the step that moves the Bull's point to Pt(100, 3150) (assert `standsClear` for every model in the per-step hook and print the last Action and the models within 3" of the Bull). Confirm which candidate it is.
3. Fix at the source, deployment: in `Simulator.newGame`'s `deploy`, reject a cell whose base would overlap a model already placed (`Geometry.gap(Pt.centreOf(p), radius, o.at, radius(o)) < -EPS`), and replace the 200-tries fallback with a scan of every zone cell in order (first one that fits terrain and bases), throwing if none fits (a warband too big for its zone is a test bug, not something to hide). Keep the RNG calls the same up to the first rejection where possible so other seeded tests keep their games; if many seeded tests change their outcome, say so in the Execution log rather than re-tuning them.
4. Fix the fallback: change the placer to `standAt(p, m) ?: standAt(p, m, only = { false }) ?: standAt(p, m, terrain = false)`: first a spot clear of terrain and bases, then a spot clear of terrain that may overlap a base (a legal table position, the bases are pulled apart the next time either moves), and only then the old no-terrain spot. Check `standAt`'s `only` parameter really skips every other model when it returns false; if `standAt` treats it differently, add a `bases: Boolean = true` flag instead. Run the movement classes (`quicktest.py --run`) before the suites: MOVE-3/MOVE-4/MOVE-5 tests lean on `standAt`.
5. Note in `docs/tabletop-movement-v1.1.md` (the section on `standAt`, one sentence) the fallback order.

### Tests
- `PlacementReproTest > scenario XII game 33 keeps its invariants` (pinned seed).
- `newGame` deployment: a 60mm base and three 25mm bases on a 3-column zone with 200 seeds: every base clears the table edge and every other base (Rulebook p.15, bases on the table; cite the page in the test name's comment).
- The placer: a 60mm model set onto a column-1 cell beside an ally whose base covers the cell's terrain-legal spots stays on the table (`standsClear` true).
- Then the quick suite, the 13 slow classes, `TerrainTest` in full, and `MovementCostOracleTest` (slow).

Commit: `Move: MOVE-8 bases set up clear of each other and the table edge; the placer keeps a base on the table`.

## Both
- If SIM-26's step 2 shows a different cause, or MOVE-8's step 2 shows neither candidate, pause that item with a `[BLOCKER]` finding naming the step that moved the model (01, "A finding that disrupts the plan").
- After both are done, BUILD-15 still needs BUILD-16 (the timeout) before Slow tests can go green; do not start BUILD-16 work here.

## Amendment (2026-12-15, SIM-27)
Christian chose option A (2026-12-15): two models may share a cell; only overlapping bases are illegal (Rulebook p.15). Plan: `docs/plans/archive/2026-12-15-sim-27-shared-cells.md`.
- **SIM-26:** steps 3 and 4 are dropped (`pos` is derived from `at`, so there is nothing to restore and nothing to guard). The repro (step 1) becomes SIM-27's regression test. SIM-26 is closed by SIM-27's executing session: Outcome "no engine bug, cleared by SIM-27" and an 08 entry. Do not run SIM-26 on its own.
- **MOVE-8:** delivered with SIM-27: SIM-27 is built on `move-8-placement` rebased on main, and both are pushed together once SIM-27's suites pass ("To finish" above is done by SIM-27's step 0 and step 6). The placer's second fallback (a terrain-clear spot that may overlap a base) stays, but SIM-27's overlap check will show whether anything still reaches it.

## Execution log
### SIM-26
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T13:52:06-05:00 | 2026-12-15T13:53:33-05:00 | 1m | none | paused: SIM-27 (stale check: only docs changed since 0efaa78) |
| 2 | 2026-12-15T14:45:58-05:00 | 2026-12-15T15:34:22-05:00 | in SIM-27 | eb0d72b, 0b4caf7, aec5397 | done (closed by SIM-27) |

Started 2026-12-15T13:52:06-05:00 · Resolved 2026-12-15T15:34:22-05:00 · Elapsed 1h 42m · Active 1m, plus SIM-27's session

**Step 2 found a different cause.** `ModelState.pos` has no field of its own (`get() = at.cell`, since 3ab2209), so `m.at = startAt` in `dashChargeSetups` does put the cell back, and `pos` and `at` can never disagree: the fix in step 3 and the guard in step 4 would do nothing. Game 46, turn 3: Janissary#2(A) ends a move 17,10 -> 15,10 (`walkSteps`, spot from `standAt`) at Pt(1599, 1000); its friend Azeb (Skirmisher)#3(A) (not the enemy Azeb) stands at Pt(1500, 1075) in the same cell. Gap between the bases +0.12": a legal stand (Rulebook p.15, Model Placement). Only the one-model-per-cell line of `invariantViolations()` objects, left over from the grid. See SIM-27 (finding).

### MOVE-8
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T13:53:33-05:00 | 2026-12-15T14:21:49-05:00 | 28m | 8fc4995 (branch `move-8-placement`, not on main) | paused at delivery: SIM-27 |
| 2 | 2026-12-15T14:45:58-05:00 | 2026-12-15T15:34:22-05:00 | in SIM-27 | f373b9c (8fc4995 rebased, on main) | done (delivered with SIM-27) |

Started 2026-12-15T13:53:33-05:00 · Resolved 2026-12-15T15:34:22-05:00 · Elapsed 1h 40m · Active 28m, plus SIM-27's session

**Candidate 2 confirmed.** The Bull was set up at (1,31) overlapping the Azeb (Flamer) at (2,31) by 0.67"; its move went to (1,32) and `walk` backed it up to (1,31), where no spot was clear, so the placer's no-terrain fallback chose Pt(100, 3150). Steps 1-5 are done on the branch: `newGame` sets up bases clear of each other, the placer tries a terrain-clear spot before the no-terrain one, three tests in `PlacementReproTest` (all failed before the fix, pass after it), one sentence in `docs/tabletop-movement-v1.1.md`.

**Why it is not on main.** The new set-ups change some seeded games, and the one-model-per-cell check now also fails `CavalcadeV11Test` (full legal warband) and `MapGeneratorTest` (gamesPlayThroughOnGeneratedTables) in the quick suite, so CI would be red. `TerrainTest` still fails on Scenario I game 46 (SIM-26). Measured with that check temporarily reporting a shared cell only when the two bases overlap (not committed): those classes, all 240 TerrainTest games, the 13 slow classes and `MovementCostOracleTest` pass, so no pair sharing a cell overlapped. Overlaps between neighbouring cells were not measured (TEST-10).

**To finish:** once SIM-27 is settled, rebase `move-8-placement` on main, run the quick suite and the slow classes, push, then write the Outcome.

## Outcome (2026-12-15)
**SIM-26.** Intent: stop two models ending on one cell. Applied: no engine bug in the reported game: two bases legally shared a cell and the invariant said one per cell; cleared by SIM-27. The repro is kept as `PlacementReproTest > scenario I game 46 keeps its invariants`. Left out: steps 3 and 4 (dropped by the amendment). Phone test: none.

**MOVE-8.** Intent: keep every base on the table and clear of the others. Applied (f373b9c): `Simulator.newGame` sets bases up clear of each other, scanning the whole zone when 200 random tries fail and throwing when nothing fits; the placer tries a spot that fits the terrain but may overlap a base before one that does not fit the terrain. Tests: `PlacementReproTest` (Scenario XII game 33, 200 crowded deployments, a base put back beside an ally). Left out: nothing. Phone test: none.
