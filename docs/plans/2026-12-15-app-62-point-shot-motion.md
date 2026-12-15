# APP-62: a shot at a point is drawn once, and also when it catches no one (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 45-60 min (engine motion plus both views; APP-42's last session took 24 min).
**Order:** after SIM-23 (both change the shell's `landedAt`); before APP-61 (its looks build on this shell).

## What is wrong (3ba7847)
`GameAttacks.doShootPoint` (~311-376): the shot sends no Motion of its own. `flight(...)` records the `ShotFlight` (used by the follow camera), then each victim gets `resolveAttack(..., skipHit = true)`, which emits one `Motion.Strike` per model. So:
- no model caught → no Motion → neither the 2D map nor the 3D table draws the shell (only the followed camera shows it);
- several caught → the shell replays once per model.
`blastResolve` (a BLAST at a model that scatters) has the same shape: one Strike from the attack itself, then one per victim.

## Steps
1. **One Motion for the shot.** In `doShootPoint`, after the landing is known and before victims resolve, emit one `Motion.Strike` for the shot itself, with `target = -1` (or a new `Motion.Shot(actor, from, landedAt, weapon, fx)` if `target = -1` breaks the views; decide after reading `Motion` and its users, `tools/grep.sh -n "Motion.Strike" -- app engine`). It carries `landedAt` (`at` on a hit, the scatter point, or the last point on a miss with no scatter) and the hit dice.
2. **Victims only react.** The per-victim strikes made with `skipHit = true` from a point or blast shot get `fx.reactOnly = true` (new field on `StrikeFx`): the views draw no projectile, muzzle flash or kick for them, only the target's recoil, fall and roll. Same in `blastResolve` for the scattered victims.
3. **Views.** 2D (`FxDraw.kt`, `Board.kt`) and 3D (`TableRenderer.flyShots`, `Projectiles.launchAt`): draw the shell for the shot motion to its `landedAt`; for `reactOnly` strikes skip the flight. The roll strip keeps one roll card per Injury Roll.
4. **History.** The session's history line for the shot motion: "shoots <weapon> at a point: HIT/SCATTER/MISS"; per-victim lines stay.

## Tests
- Engine: `PointShotMotionTest`: a point shot into empty ground emits exactly one projectile motion with `landedAt`; a shot catching three models emits one projectile motion and three `reactOnly` strikes; a scattered BLAST at a model likewise.
- `ProjectilesTest`/`ShotFlightTest` still pass. App compile on the PC; a look at a Grenade into empty ground in both views (add one line to 07's smoke check only if the core flow changed; it should not).

Commit: `SIM: APP-62 one motion per point shot; victims only react`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
