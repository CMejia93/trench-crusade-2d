# SIM-42, SIM-43: a charge sets off mines; nobody defuses their own side's mine by themselves (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** both [THREAD] [Opus], one thread, 2 h. Opus: a rule inside the charge.

## The rules (re-read in `rules/`)
MINED (Rulebook p.26): a model that moves into contact with a mine sets it off; if it is not taken Down or Out of Action it goes on with its move; a FLYING model only when it finishes its move in contact; NEGATE MINED ignores it. Defuse Mine (New Antioch p.12, Sultanate p.14, Prussia p.29) is offered "when you move" the model into contact.

## The reading (settles the finding's question)
A Charge is a move, so both apply:
- Taken Down or Out by the mine: the model stays where it was hit and the charge fails.
- Unharmed or a Minor Hit: the charge goes on.
- Defuse Mine is offered. Stopping to defuse ends the move there: the charge succeeds only if that spot is already within reach of the target as `doCharge` tests it today.

## Steps
1. **Failing tests first** (`DefuseMineTest`, and a new `MineChargeTest`, citing the pages): a charge through a mine rolls for it; Down stops it short with no Fight; unharmed goes on to contact; FLYING over it does nothing and landing in contact does; NEGATE MINED ignores it; a Combat Engineer is offered Defuse and halts.
2. **SIM-42**, `doCharge` (`GameMovement.kt` 1008-1085): it sets `m.pos = route.last()` and never calls `checkMines`. Walk the route cell by cell as the other moves do (`checkMines` at ~1126-1164), stop on Down, Out or a halt, and take the reach, the trail and the Travel record from the cell where it ended. The wrap cells round the base go through the same walk.
3. **The preview:** the charge preview and the AI's charge value list the mines on the route, through `planHazards` as for a Move.
4. **SIM-43**, `autoDefuse`: the automatic choice (the AI, and a person's skipped prompt) spares every mine of its own side: compare the setter's side, not `setter == m.id`. The prompt's "it set the mine itself" line (`Prompt.DefuseMine.ownMine`) keeps its meaning. Both callers: `checkMines` (~1483) and the preview (`GamePreviews.kt` ~35). A person may still choose to defuse one.
5. `python tools/quicktest.py --run` and the slow charge classes in `docs/testing.md`.

Commits: `SIM: SIM-42 a charge sets off mines (Rulebook p.26)`, `SIM: SIM-43 the automatic choice spares its own side's mines`.

**Order:** after MOVE-18/19 (same file), not locked. **Phone test:** none.

## Amendment (2026-12-22, code)
Step 3 says the mines are listed "through `planHazards` as for a Move", but `planHazards` listed no mines for a Move either. It now does, for both: the route notes of a Move, Dash or Retreat name the mine, and the AI's value of a Move pays for it as its value of a charge does. No other step changes.

## Execution log
SIM-42:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T00:36:44-05:00 | 2026-12-22T00:58:21-05:00 | 22m | 07125261 | done; amended; stale check: small drift |

Started 2026-12-22T00:36:44-05:00 · Resolved 2026-12-22T00:58:21-05:00 · Elapsed 22m · Active 22m

SIM-43:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-22T00:42:00-05:00 | 2026-12-22T00:58:21-05:00 | 16m | f72416cb | done; stale check: small drift |

Started 2026-12-22T00:42:00-05:00 · Resolved 2026-12-22T00:58:21-05:00 · Elapsed 16m · Active 16m (alongside SIM-42)

## Outcome (2026-12-22)
**Intent.** A charge sets off the mines on its way like any other move, and nobody defuses their own side's mine unless a person says so.

**Applied solution.**
- SIM-42 (`GameMovement.kt`, `walkCharge` in `doCharge`): the charge walks its route, the way round the target included, and calls `checkMines` at each cell. Down or Out stops it there and the charge fails; otherwise it goes on. A FLYING model is checked only where it lands. Halting to defuse ends the move: the charge succeeds only within 1" of the target. A model stopped over a friend or in a gap its base only squeezes through goes back to the last cell where it can stand, as in a Move.
- Preview and AI: `minesOnRoute` lists the mines a route sets off (route notes, the charge's label and its calculation) and `haltStep` where a model is expected to halt (`routeTests`, `chargeTests`). The AI's value of a charge, and of a Dash that sets one up, is cut by the chance that a mine stops it and by the injury's cost; a charge that would halt out of reach is not taken.
- SIM-43 (`autoDefuse`): the automatic choice spares a mine set by any model of its own side. `ownMine` keeps its meaning and a person can still defuse one.
- Tests: `MineChargeTest` (11; 7 of them fail with the old charge), one new in `DefuseMineTest`. The quick suite and the slow classes that cover charges passed together: 2,207 passed, 0 failed, 6 skipped.

**Different from the plan.** The amendment above: a Move lists its mines too. The AI's `failChance` does not count the Defuse roll of a charge that halts within reach.

**Decisions taken** (Christian away, 2026-12-22: "always take your recomendations"): the way round the target is still chosen before the charge starts, so before a mine on the way goes off; the automatic Defuse choice uses the same rule in a charge as in a Move, so a friend within 6" of the mine makes it halt even if the charge fails.

**Left out.** Nothing. **Phone test:** none.
