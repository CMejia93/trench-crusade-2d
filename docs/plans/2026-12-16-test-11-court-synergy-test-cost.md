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
