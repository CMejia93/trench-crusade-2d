# SIM-23: Time Slip against a SCATTER weapon happens after the scatter (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 30-45 min (rules order in the attack code, one test; SIM-22 took 24 min).

## The rule (checked)
Sultanate PDF p.13, Sultanate Assassin, Time Slip. The text copy is cut off; Christian read the PDF on 2026-12-15: "If the failed attack has the SCATTER Keyword, redeploy the Sultanate Assassin after the attack scatters, but before determining who is hit by the blast." Our `rule-info.json` `time-slip` text already says this. `model-info.json` (`sultanate-assassin`, `master-assassin`) stops before that sentence: add it there too.

## What the engine does (3ba7847)
`GameAttacks.kt` ~593-598, the FAILURE branch of the attack: `slips` is worked out, the Strike motion is sent with `landedAt = null` when the target slips, then `timeSlip(t)` moves the Assassin. Only after that does `blastResolve` (~382) call `scatterPoint(a, w, t.pos, radius)`, so the scatter is measured from the Assassin's new place. It must be measured from where it stood when the attack was made.

## Steps
1. Read `blastResolve`, `scatterPoint`, `scatterLanding` and `timeSlip` (`GameTurns.kt` ~649) with `codemap`.
2. Keep the original point: in `blastResolve`, take `val origin = t.pos` **before** `resolveAttack`, and scatter from `origin`, not `t.pos`.
3. Move the slip after the scatter for SCATTER weapons only: in the FAILURE branch, when the weapon has SCATTER and a scatter radius is set, do not call `timeSlip(t)` there; set a flag (e.g. `pendingSlip = t.id` in `GameState.kt`, new state goes there) and let `blastResolve` call `timeSlip` after `scatterPoint` and before `blastVictims`. Other weapons keep the current order (slip at once).
4. The motion: the Strike now gets its real `landedAt` (drop the `!slips` exception), and the slip's portal motion plays after it, as today.
5. A slipped Assassin is then judged by where it now stands: if its new place is inside the blast it is hit (the book puts the slip before "who is hit"). The AI's `timeSlip` choice of where to go should avoid the landing point's blast radius: pass the landing point to `timeSlip` and prefer cells outside it.
6. `model-info.json`: append the SCATTER sentence to Time Slip for both Assassins (script, round-trip format), and regenerate the calculator pages in the same commit (01 "Data").

## Tests
New `TimeSlipScatterTest` (Sultanate p.13): a SCATTER BLAST at an Assassin with `ScriptedRng` forcing a Failure: (a) the scatter is measured from the Assassin's starting cell (landing point fixed by the scripted roll); (b) the Assassin's new cell is chosen after it and is outside the blast when one is free; (c) a non-SCATTER miss still slips at once (retreat case: the retreat ends, as today). Run with the Sultanate classes (`quicktest.py --run`), then the quick suite and slow classes before delivering.

Commit: `SIM: SIM-23 Time Slip after the scatter (Sultanate p.13)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T21:15:19-05:00 | 2026-12-15T21:34:04-05:00 | 19m | 2772065 | done (stale check: small drift, SIM-27 changed the direct-hit lines) |

Started 2026-12-15T21:15:19-05:00 · Resolved 2026-12-15T21:34:04-05:00 · Elapsed 19m · Active 19m (incl. waiting on tests)

## Outcome (2026-12-15)
**Intent.** When a SCATTER attack fails against a Sultanate Assassin, the blast scatters from where the Assassin stood, then the Assassin slips, then who is hit is worked out (Sultanate p.13).
**Applied solution** (2772065).
- `blastResolve` keeps the aimed cell from before the attack, scatters from it and reports it as the flight's aim. The slip waits in `GameState.pendingSlip` until the landing point is known. A scatter that finds no point still lets the Assassin slip.
- `timeSlip(t, blast, radius)` prefers cells outside the blast (measured from the base, or with no Line of Sight to the point). With none free it slips inside the blast and is hit there.
- The miss's `Motion.Strike` carries the real `landedAt` for a slipping target too; the portal motion plays after it.
- `model-info.json`: the SCATTER sentence added to Time Slip for both Assassins. The calculator pages were regenerated and did not change.
**Differences from the plan.** None that APP-62 relies on: a scattered BLAST still sends one Strike for the attack and one per victim, as its plan says.
**Tests.** `TimeSlipScatterTest` (5: order and landing point, out of the blast, hit when only blast cells are free, a miss without SCATTER, a retreat ended by a missed free strike). Quick suite and the slow classes green on the PC.
**Left out.** SIM-28 (finding): the shot preview does not know about Time Slip.
**Phone test:** none.
