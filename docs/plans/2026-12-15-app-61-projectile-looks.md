# APP-61: the three projectile looks APP-42 left out (plan)

Written against commit 3ba7847 (2026-12-15, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus], 2-3 h (3D rendering in Filament plus the 2D twin; APP-42 P1 sessions took under an hour each).
**Waits for:** APP-62 (one motion per point shot; the blast ring and the miss puff hang off that motion's landing).

## What is missing (APP-42 close-out, `TableRenderer.flyShots` ~858-885)
1. **Turned along their flight.** Tracers, lashes and arrows are drawn as wide upright pictures. `Projectiles.heading(shot, ms)` (`Projectiles.kt:131`) is tested but unused.
2. **Blast ring.** No expanding ring of the blast radius where a BLAST lands.
3. **Miss puff.** No puff of dust where a miss hits a wall or the ground.

## Steps
1. **Heading.** In `flyShots`, for shots whose style is a streak (tracer, lash, arrow; `FxStyle`), build the quad along `heading` instead of facing the camera: a camera-facing ribbon around the flight direction (cross(heading, toCamera) gives the width axis). Shells and orbs stay billboards. 2D: `FxDraw` rotates the same pictures by the projected heading.
2. **Blast ring.** When a projectile with a BLAST radius lands (`landedAt` from APP-62's shot motion), spawn a flat ring entity on the ground at the landing height: radius from 0 to the blast radius over 350 ms, then fade over 250 ms. One pooled entity with an unlit material (as the pooled flash light of APP-30 A3). 2D: an expanding circle on the map at the same times.
3. **Miss puff.** A miss that stops at a wall or the ground (`Projectiles.offTarget` already finds that point): a short burst of 6-10 small dust billboards (pooled) that rise and fade over 400 ms; colour from the terrain under it (stone grey, earth brown). 2D: a small puff picture.
4. Respect Options (animation speed `pace`, effects off) like the other effects, and the frame-time budget: no allocation per frame (pools only).

## Tests
`ProjectilesTest`: `heading` is used for streaks (the quad's long axis within 5 degrees of the flight direction at three times); ring timing helper (radius at 0, 175, 350 ms); puff spawned only for misses that hit something. App compile on the PC. **Phone:** the 3D fps check of APP-30 A5 covers the cost; add one smoke-check line ("a Grenade's ring and a miss's dust show") only if Christian wants it.

Commit: `UI: APP-61 streaks turned along their flight, blast ring, miss dust`.

## Amendment (2026-12-16, APP-70)
Written against commit 3de5fee by the Team account, when APP-70 (backlog) was planned and placed above this item with a ⛓ on it.

**What changes.** APP-70 adds two kinds of point-shot motion for the Infernal Mine: a `StrikeFx.burstOnly` strike (an explosion at `landedAt` with nothing flying, when a mine goes off) and a strike with the result `"MINE"` (a bomb that flies, lands and stays as a marker: `goesOff` false). Step 2's blast ring plays on a `burstOnly` strike too (it has a BLAST radius and a `landedAt` but no projectile), and plays on no `"MINE"` strike. Step 3's miss dust is not spawned for a `"MINE"` landing. Add one case for each to `ProjectilesTest` (or the ring timing helper's test). Re-read APP-70's Outcome first: use the names it actually shipped.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). No session yet. APP-62 is done (08): the plan's "Waits for: APP-62" no longer holds; the only wait is APP-70 (03). At f8a83db `TableRenderer.flyShots` is at ~1060 and `Projectiles.heading` at ~134 (still unused in the app).

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
