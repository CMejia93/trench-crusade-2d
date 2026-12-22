# APP-176: a ring for the six passive auras that have none (plan)

Written against 40e3855 (main, 2026-12-21, planning conversation). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 1-2 h. Follows APP-169's pattern: a radius and a helper in `sim/AuraRadius.kt`, a `Kind` in `Auras.KINDS`, a case in `AurasTest.cases()`.

| Aura | Rule applied at | Radius | Who | Book |
|---|---|---|---|---|
| Path of Righteousness | `GameMovement.kt` ~40 | 6" | friendly PILGRIM, not itself | Trench Pilgrims p.10 |
| Daemonium Meridianum | `GameMovement.kt` ~202 (`saintsWith`) | 6" | enemies | Court p.40 |
| Banner of Desert Wind (gear) | `GameTurns.kt` ~172 | 12" | enemies; not while the bearer is Down | Sultanate p.20 |
| Amass Wealth, enemies | `GameFactions.kt` ~70 | 8" | enemies | Court p.20 |
| Amass Wealth, friends | `GameTurns.kt` ~161 | 8" | friends | Court p.20 |
| Horn of Luxuria (gear) | `GameTurns.kt` ~205 | 4" | Down enemies that are not ARTIFICIAL | Court p.27 |
| A Wretched Chorus | `GameAttacks.kt` ~167 | 8" | friends with `wretched-chorus`, from the `drowned-chorister` | Naval Raiders p.36 |

## Steps
1. For each: the constant and the helper; the rule's inline `within(..., N)` calls the helper, so ring and rule cannot part. No behaviour change.
2. The `Kind`s, with names through `Names`/`Tr` in both languages. Amass Wealth is two kinds with one name. If a model would show two equal circles, draw one ring with both notes.
3. `AurasTest` cases. Its check that a Down source still projects needs an exception for the Banner.
4. `python tools/quicktest.py --run`, app compile, `:app:testDebugUnitTest`.

Commit: `APP: APP-176 rings for six more auras`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
