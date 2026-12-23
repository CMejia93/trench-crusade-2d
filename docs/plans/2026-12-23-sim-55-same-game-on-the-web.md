# SIM-55: a seed plays the same game in the browser and on the JVM (plan)

Written against f5a33b00f (main, 2026-12-23, the planner). No code changed. One throwaway Java program was run outside the repo (below).

**Lane, model, size:** [CODE] [Opus], 2-3 h.
**Collisions checked (f5a33b00f):** none. `JavaMaps.kt`, `Parity.kt` and `WasmSmokeTest.kt` are in no other plan, finding or unmerged branch. PR 222 (APP-211, APP-223) replays saved matches: this makes a match saved on one platform safer to open on the other, and changes no file of it. SIM-51 and SIM-52 change `Ai.kt`: game 41 may play another way after them, so take the "before" from main as it is when this starts.

## Cause (one difference proven, not yet tied to game 41)
`JavaMaps.kt` copies `java.util.HashMap` for the browser so that maps are walked in the same order. Its comment says Java's red-black buckets keep that order. They do not:
1. **Early growth.** When a bucket that already holds 8 entries gets another and the table has under 64 buckets, Java doubles the table at once. The copy waits until it is 3/4 full.
2. **Tree buckets.** From 64 buckets up such a bucket becomes a tree: its root moves to the front, and a new entry goes in right after its parent, not at the end.
3. **`putAll` on a map that has no table yet** sizes it from the other map first. The copy starts at 16 and grows.

`Pos` and `Pt` hash as `31x + y`, so in a small table the cells of a diagonal share one bucket. A set of cells on a straight diagonal of 10 or more is walked in another order. Measured with Java's own `HashSet` against the copy's rule:

| | The copy today | With 1. added |
|---|---|---|
| Straight diagonals that differ | 10 cells or more | 17 cells or more |
| 200,000 random routes of 2-41 cells that differ | 13,657 | 3,288 |
| 20,000 random areas of 5-304 cells that differ | 0 | not run |

That fits one game in 60. Ruled out by reading: `hypot`, `pow` and `sqrt` (Kotlin for Wasm uses fdlibm's, not the browser's), and hash collections without the platform's import (`TerrainFeature.kt:99`, `TableMesh.kt:451`: not walked).

## Steps
1. **Reproduce.** The job of the finding (first and last 700 template, scenario I, balanced, seed 77), game 41 alone, on the JVM and under Node, with the log of both; note the first line that differs. The harness is in project memory, "cloud gradle" (`speed-tools`). If game 41 alone is the same on both, the difference comes from the games before it (an `OddsCache` that changes an answer): stop, write that in 06 and plan again.
2. **Failing test first:** in `Parity.kt` new lines, walked by `HashMap` and by `HashSet`: diagonals of 8 to 48 cells both ways; 500 random routes; the same with removals between; `HashMap(other)` and `putAll` on a new map with 1, 12, 13 and 100 entries. `wasmJsNodeTest` must fail on them.
3. **`JavaMaps.kt`:** early growth, then `putAll`'s sizing, then tree buckets, running step 2's lines after each. Write the tree from its rules, do not copy OpenJDK's source (GPL). Two different keys with the same full hash (`Pos(x, y)` and `Pos(x + 1, y - 31)`) are ordered inside a tree by `identityHashCode` on the JVM, which nothing can copy: leave them out of the test and say so in the comment. Correct the comment at the top of the class.
4. **Game 41 again:** the same on both. If it is not, take the first line that differs and find its cause: this plan's cause was then real but not that one.
5. **Wider check, by hand, not in the suite:** 1,000 games on the JVM and under Node, four template pairs of different factions, every result compared. Put game 41 in `Parity.kt` if it adds under 5 s.
6. **Speed:** the 16-game Node run of BUILD-31 (54.5 s) must not get more than 5% slower.

The JVM's side does not change, so no golden value and no saved match on Android may change.

**Docs:** none but the log and 08. Commit: `SIM: SIM-55 the browser walks maps exactly as Java does`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
