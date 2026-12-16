# TEST-11: the Court synergy test costs less (plan)

Written against commit 3de5fee (2026-12-16, Team account). No code changed.

**Lane / model / size:** [CODE] [Sonnet], 1-1.5 h active (timing print, two local runs of the four Court synergy classes, one constant; mostly waiting on Gradle).
**Order:** before BUILD-17, which re-balances the slow shards from the times this item changes (BUILD-17 has a ⛓ on it).

## The finding (BUILD-16 thread)
`engine/src/test/kotlin/tc/engine/roster/TemplateSynergyBase.kt` plays `GAMES = 20` seeded games (seed 7, games 0-19) for every generated Court template against the New Antioch horde of its category, split over four classes (`TemplateSynergyTest`, `B`, `C`, `D`, template number mod 4). It was 864 s of the 3,281 s local slow total. On the old 2-core runners each part took about 19 minutes; on the 4-vCPU runners of BUILD-16 run 4 the shards took 10 to 18 minutes in all, so this is no longer urgent, but it is still the largest slow cost. The bars it checks: Sin Markers gained ≥ `GAMES`, spells cast in ≥ 50% of games, Sin spent ≥ 3% of gained.

## Decision (Team account, 2026-12-16)
The finding left the choice to the Team account. **Keep every template** (the point of the test is that every Court list makes and spends Sin; a sample would let a broken list through) and **play fewer games per template**: the smallest of 8, 10 or 12 games for which every template's verdict on games 0..n-1 equals its verdict on all 20, each passing template stays clear of all three bars by a margin (gained ≥ 1.25 × n, cast ≥ 60%, spent ≥ 4%), and the bars scale with n as they do now. If no count meets that, keep 20 and say so; then the per-template times decide whether a few heavy templates need their own look (a new finding).

## Steps
1. In `TemplateSynergyBase`, time each template's games (`System.nanoTime`) and add the seconds and the mean game length (Turns) to its report line. Also keep each game's three numbers (Sin gained, lost, spells cast) so prefix counts can be worked out from one run.
2. Run the four classes once at 20 games on the PC (`:engine:testAll --tests '*TemplateSynergy*'`, output to a file, `testsum.py --slowest 10`). Write a table in the Execution log: template, seconds, verdict at 20, and the verdict and margins at 8, 10 and 12 (from the per-game numbers, no second run needed).
3. Set `GAMES` to the count chosen by the rule above (or leave 20). Update the KDoc's numbers and the "BUILD-16" note.
4. Run the four classes once more at the new count to confirm the time and that all pass; note the new seconds per class (BUILD-17 uses them).
5. The `engine/slow-shards.txt` assignment is BUILD-17's job; only update its header's timing note if the classes moved by more than half.

## Tests
The test itself; `SlowShardsTest` (quick suite) stays green. Quick suite before delivering (this changes test code only).

Commit: `TEST: TEST-11 Court synergy test plays <n> games per template (was 20)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-16T16:03:10-05:00 | 2026-12-16T16:29:07-05:00 | 25m | 417c573 | done; stale check: small drift |

Started 2026-12-16T16:03:10-05:00 · Resolved 2026-12-16T16:29:07-05:00 · Elapsed 25m · Active 25m

Times at 20 games (seconds per template at 4 forks), and each verdict as Sin gained a game / spells cast in / Sin spent:

| Template | s | turns | 20 | 8 | 10 | 12 |
|---|---|---|---|---|---|---|
| court-envy-700-elite-knightly | 22 | 5.0 | pass 6.2/95%/61% | pass 5.4/88%/49% | pass 6.1/90%/51% | pass 6.1/92%/53% |
| court-envy-700-horde-covetous-host | 46 | 5.0 | pass 7.0/100%/72% | pass 7.1/100%/74% | pass 7.5/100%/72% | pass 7.3/100%/72% |
| court-envy-800-elite-knightly | 29 | 5.0 | pass 7.2/100%/85% | pass 6.5/100%/85% | pass 7.0/100%/86% | pass 6.8/100%/85% |
| court-envy-800-horde-covetous-host | 22 | 5.0 | pass 8.0/100%/81% | pass 7.0/100%/82% | pass 7.2/100%/79% | pass 8.1/100%/82% |
| court-envy-900-elite-knightly | 42 | 5.0 | pass 8.3/100%/73% | pass 9.8/100%/68% | pass 9.8/100%/64% | pass 9.5/100%/68% |
| court-envy-900-horde-covetous-host | 71 | 5.0 | pass 9.4/100%/61% | pass 8.9/100%/69% | pass 8.9/100%/64% | pass 8.7/100%/60% |
| court-gluttony-700-elite-indolent | 34 | 5.0 | pass 9.4/100%/77% | pass 10.5/100%/76% | pass 10.1/100%/76% | pass 9.8/100%/77% |
| court-gluttony-700-horde-starving-host | 18 | 5.0 | pass 12.1/100%/76% | pass 11.0/100%/80% | pass 12.0/100%/83% | pass 12.3/100%/80% |
| court-gluttony-800-elite-indolent | 37 | 4.9 | pass 8.8/100%/90% | pass 7.6/100%/84% | pass 7.8/100%/87% | pass 8.2/100%/88% |
| court-gluttony-800-horde-starving-host | 58 | 5.0 | pass 7.7/100%/91% | pass 6.9/100%/89% | pass 7.0/100%/86% | pass 6.8/100%/88% |
| court-gluttony-900-elite-indolent | 45 | 5.0 | pass 11.6/100%/77% | pass 11.6/100%/81% | pass 11.4/100%/81% | pass 11.1/100%/81% |
| court-gluttony-900-horde-starving-host | 22 | 5.0 | pass 10.8/100%/62% | pass 10.2/100%/56% | pass 10.6/100%/56% | pass 10.6/100%/56% |
| court-greed-700-elite-gilded | 26 | 5.0 | pass 12.6/100%/81% | pass 14.4/100%/71% | pass 13.2/100%/75% | pass 13.4/100%/76% |
| court-greed-700-horde-audited-host | 38 | 5.0 | pass 11.4/100%/67% | pass 10.6/100%/72% | pass 11.2/100%/69% | pass 10.8/100%/70% |
| court-greed-800-elite-gilded | 24 | 5.0 | pass 12.9/100%/20% | pass 11.8/100%/22% | pass 11.6/100%/24% | pass 11.5/100%/22% |
| court-greed-800-horde-audited-host | 22 | 5.0 | pass 17.1/100%/58% | pass 17.6/100%/55% | pass 16.8/100%/61% | pass 16.9/100%/58% |
| court-greed-900-elite-gilded | 48 | 5.0 | pass 14.3/100%/76% | pass 13.9/100%/75% | pass 15.5/100%/72% | pass 14.4/100%/73% |
| court-greed-900-horde-audited-host | 70 | 5.0 | pass 20.7/100%/67% | pass 20.2/100%/65% | pass 22.3/100%/62% | pass 20.2/100%/64% |
| court-lust-700-elite-divan | 27 | 4.9 | pass 5.3/100%/229% | pass 5.0/100%/220% | pass 5.0/100%/232% | pass 5.1/100%/248% |
| court-lust-700-horde-pleasure-host | 15 | 5.0 | pass 4.3/95%/78% | pass 4.6/100%/76% | pass 4.2/100%/74% | pass 4.3/100%/79% |
| court-lust-800-elite-divan | 37 | 5.0 | pass 4.5/100%/81% | pass 4.2/100%/82% | pass 4.4/100%/80% | pass 4.3/100%/83% |
| court-lust-800-horde-pleasure-host | 54 | 5.0 | pass 4.8/100%/72% | pass 5.0/100%/78% | pass 5.0/100%/78% | pass 5.0/100%/68% |
| court-lust-900-elite-divan | 46 | 5.0 | pass 6.0/100%/87% | pass 6.0/100%/81% | pass 6.1/100%/84% | pass 5.9/100%/83% |
| court-lust-900-horde-pleasure-host | 26 | 5.0 | pass 5.2/100%/98% | pass 5.1/100%/100% | pass 5.0/100%/98% | pass 5.2/100%/98% |
| court-pride-700-elite-exalted | 28 | 5.0 | pass 23.6/100%/84% | pass 25.1/100%/84% | pass 25.1/100%/82% | pass 24.7/100%/83% |
| court-pride-700-horde-ranked-host | 42 | 5.0 | pass 26.6/100%/55% | pass 27.6/100%/57% | pass 26.8/100%/58% | pass 27.2/100%/58% |
| court-pride-800-elite-exalted | 40 | 5.0 | pass 40.5/100%/60% | pass 40.2/100%/64% | pass 40.3/100%/65% | pass 40.9/100%/62% |
| court-pride-800-horde-ranked-host | 20 | 5.0 | pass 27.2/100%/61% | pass 25.9/100%/67% | pass 25.5/100%/65% | pass 26.7/100%/67% |
| court-pride-900-elite-exalted | 44 | 5.0 | pass 37.2/100%/69% | pass 36.5/100%/65% | pass 37.1/100%/66% | pass 37.2/100%/68% |
| court-pride-900-horde-ranked-host | 24 | 5.0 | pass 29.4/100%/45% | pass 29.5/100%/43% | pass 29.3/100%/48% | pass 29.2/100%/47% |
| court-sloth-700-elite-dreaming | 37 | 5.0 | pass 15.2/100%/87% | pass 13.6/100%/87% | pass 14.7/100%/88% | pass 15.3/100%/84% |
| court-sloth-700-horde-languid-host | 17 | 5.0 | pass 14.2/100%/72% | pass 14.2/100%/67% | pass 13.9/100%/68% | pass 14.4/100%/72% |
| court-sloth-800-elite-dreaming | 42 | 5.0 | pass 18.5/100%/73% | pass 17.4/100%/78% | pass 17.6/100%/78% | pass 19.0/100%/76% |
| court-sloth-800-horde-languid-host | 25 | 5.0 | pass 13.4/100%/72% | pass 13.2/100%/72% | pass 13.4/100%/72% | pass 13.9/100%/75% |
| court-sloth-900-elite-dreaming | 53 | 5.0 | pass 14.8/100%/57% | pass 14.2/100%/47% | pass 14.3/100%/51% | pass 14.5/100%/53% |
| court-sloth-900-horde-languid-host | 25 | 5.0 | pass 9.8/100%/75% | pass 9.2/100%/70% | pass 9.8/100%/76% | pass 10.2/100%/76% |
| court-wrath-700-elite-burning | 30 | 5.0 | pass 13.3/100%/77% | pass 14.1/100%/80% | pass 14.0/100%/79% | pass 13.9/100%/79% |
| court-wrath-700-horde-fire-swarm | 17 | 5.0 | pass 10.1/100%/75% | pass 11.1/100%/73% | pass 10.7/100%/72% | pass 11.0/100%/73% |
| court-wrath-800-elite-burning | 38 | 5.0 | pass 13.2/100%/81% | pass 12.5/100%/79% | pass 12.3/100%/80% | pass 12.6/100%/83% |
| court-wrath-800-horde-fire-swarm | 20 | 5.0 | pass 11.6/100%/71% | pass 10.6/100%/68% | pass 11.1/100%/65% | pass 11.1/100%/71% |
| court-wrath-900-elite-burning | 39 | 5.0 | pass 12.4/100%/83% | pass 13.0/100%/88% | pass 12.2/100%/85% | pass 11.9/100%/84% |
| court-wrath-900-horde-fire-swarm | 24 | 5.0 | pass 7.1/100%/78% | pass 6.9/100%/75% | pass 6.2/100%/74% | pass 6.4/100%/78% |

## Outcome (2026-12-16)
**Intent.** Make the largest slow test cheaper without letting a broken Court list through.

**Applied solution** (417c573). All 42 templates gave the same verdict at 8, 10 and 12 games as at 20, each clear of the margins, so `GAMES` is 8. The report now shows each template's time and mean Turns. Class times on the PC went from 440 / 529 / 432 / 231 s to 210 / 266 / 195 / 145 s (parts 1 to 4). Quick suite and the four classes green. As planned. No phone test.
