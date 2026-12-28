# SCENARIOS-37: is the Command Post fair? (plan)

Written against b453c348 (main, 2026-12-27, the planner). No code changed or run.

**Lane, model, size:** [THREAD] [Opus], 45-75 min Active, most of it games running.
**Order:** after MOVE-26.
**Collisions checked (b453c348):** Every open 03 plan and 06 finding, PRs 146 and 147, and APP-249's thread. SCENARIOS-29 made this table (P3 done, Christian approved the look). SCENARIOS-33 and 34 do not touch it. The rest: none.

## What is known
In II the right side won 5.1% more over 1,200 AI games; the limit is 5%. Chance alone moves a figure from 1,200 games by about 2.8 points either way (one standard error), so 5.1 may be 2 or 8. The right side holds the north pillbox more (172 Turns to 104 in 100 games). The 5" lookout is on its side; the left's best place is the 3" dugout roof.
Tried before: 6.9% as it stood after MOVE-23; 11.6% with crates moved to the left; 6.6% with the lookout 2" further north; 5.1% as it is now.

## Steps
1. **Count again:** 4,800 games on new seeds, no change. The error is about 1.4 points.
   - **Under 5%: close.** Write the number in `docs/map-audit-v1.1.md`. No terrain moves.
   - **5% or more:** step 2.
2. Measure for each side the shortest way in inches from its zone into each pillbox, and how many Activations that is. If the left's way into the north pillbox is longer, move the one piece in its way (`Battlefields.kt` ~151, `commandPost`). 2,400 games.
3. Still 5% or more: raise the dugout roof at (8,23) from 3" to 4", with a way up that is as long as the lookout's. 2,400 games.
4. **Then stop.** Keep the best of the versions and report its number. The design is approved, so only these small moves; no bonus for a side, no change in the rules or the AI for one table.

After any move: no sight from zone to zone, `PlayableMapTest`, `PlacesTest`, the slow map classes, one picture from above in the report.
Commit: `SCENARIOS: SCENARIOS-37 the Command Post measured over 4,800 games`, or what moved.

## Amendment (2026-12-27, MOVE-26)
MOVE-26 stops FLYING models going through the pillboxes' roofs, so the first 1,200 games no longer count with new ones. Run after it, and step 1 plays 4,800 new games. If MOVE-26 is not done when this starts, wait.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Claude Code (PC) | 2026-12-28T06:21:50-05:00 | 2026-12-28T07:41:12-05:00 | 1h 20m, 1h 14m of it games | PR 342 | done; stale check: small drift |

Started 2026-12-28T06:21:50-05:00 · Resolved 2026-12-28T07:41:12-05:00 · Elapsed 1h 20m · Active 1h 20m

## Outcome (2026-12-28)
**Intent:** find out whether the Command Post really favours the right side in II, and move terrain only if it does by 5% or more.
**Applied:** step 1 only: 4,800 AI games on new seeds, the table unchanged, on a7f7fe4d (after MOVE-26, SIM-65 and SIM-66). The same list on both sides, edges swapped every game.

| Seed | Games | Left | Right | Draws | Right minus left |
|---|---|---|---|---|---|
| 3701 | 1,200 | 567 | 588 | 45 | +1.8% |
| 3702 | 1,200 | 551 | 604 | 45 | +4.4% |
| 3703 | 1,200 | 561 | 593 | 46 | +2.7% |
| 3704 | 1,200 | 538 | 591 | 71 | +4.4% |
| **All** | **4,800** | **2,217** | **2,376** | **207** | **+3.3%** (standard error 1.4) |

Under 5%, so the item closes and no terrain moves. All four parts lean to the right: a small lean is likely real, somewhere from 0.5% to 6% (two standard errors).
**Left out:** steps 2 and 3, not needed. No code or test changed.
**Phone test:** none.
