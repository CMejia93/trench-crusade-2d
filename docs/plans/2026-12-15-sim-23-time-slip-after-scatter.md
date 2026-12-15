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
