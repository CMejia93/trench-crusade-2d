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
| 1 (cloud; tests on the PC) | 2026-12-22T02:19:46-05:00 | 2026-12-22T02:20:56-05:00 | 1m | `APP: APP-176 rings for six more auras` | wait: another build on the PC |
| 2 (close-out, shared by the batch) | 2026-12-22T03:16:11-05:00 | 2026-12-22T03:16:34-05:00 | 1m | `DOCS: APP-158, APP-173, APP-176 close-out` | done (Opus, tagged Sonnet) |

Started 2026-12-22T02:19:46-05:00 · Resolved 2026-12-22T03:16:34-05:00 · Elapsed 57m · Active 2m

## Outcome (2026-12-22)
**Intent.** The six passive auras that had no ring show one.

**Applied solution.** Six radii in `AuraRadius`, a helper for each rule (`righteousPath`, `meridianumAt`, `sandstormOver`, `amassWealthHalves`, `amassWealthBlesses`, `hornHolds`, `wretchedChorus`) that the rule and the ring share, and seven kinds in `Auras.KINDS` (Amass Wealth is two). No rule changed. The Banner of Desert Wind shows none while its bearer is Down. In the app, auras of one model with the same reach share one ring (`AuraRing.notes`): a badge for each, side by side, and dashes in both colours when one helps and the other harms. Tests: `AurasTest` (every kind, plus the Castigator, the Saint, the Horn and the Chorister), `AuraRingsTest`.

**Differs from the plan.** The shared ring holds for any two equal circles of one model, not only Amass Wealth, so a Drowned Chorister's auras share one too. A Drowned Chorister shows the Wretched Chorus ring only when its side has Wretched with that rule. Not looked at on a phone.

**Left out.** Nothing. **Phone test.** None.
