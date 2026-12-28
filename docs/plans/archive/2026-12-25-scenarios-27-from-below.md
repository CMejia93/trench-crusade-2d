# SCENARIOS-27: VIII From Below (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 1.5-2.5 h active, one sitting.
**Order:** ⛓ waits for SCENARIOS-24 part 1 (the halved Force) and SCENARIOS-25 part 2 (carried markers).
**Collisions checked (75af02ec):** SCENARIOS-20/21: a 40" table with three pits. Otherwise none.

## Steps
1. Both sides halve their ducats or their models (p.91): `ForcePick` for each side.
2. Ichor Pit piece: 4" across, DIFFICULT TERRAIN, nothing else within 1" of it (validator check), not removable. Six samples in each.
3. Volatile Reaction, while the pit has samples: 1 BLOOD MARKER after each ACTION taken in contact with it; an Injury Roll for a model that ends its Activation in contact or is forced into it.
4. Tasks, none with a roll (p.91): Take Sample (one from a pit, or any number lying loose in contact), Trade Samples (with a friend in contact), Steal Samples (from a Down enemy in contact), Secure Samples (in contact with the table's outer edge in either zone; on a square table the book's "longest edge" is read as that one). A model taken Out drops its samples where it was. Carrying samples does not limit other ACTIONS, unlike a crate.
5. At the end 1 VP for each sample secured. Deeds: For Science, Ichor Frenzy, Sadistic Wretch, Splash Back, Vial Thief.
6. AI goals: a pit with samples when healthy enough for the markers; home with two or more, or when hurt; a Down carrier to rob. It weighs a second Take against the BLOOD MARKER.
7. App: the pit and its count, a count on the carrier, the four buttons; both languages.

## Tests
`FromBelowTest`, one test for each rule with its page; slow whole-game classes. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): take samples from a pit, hand some over, steal from a Down enemy, secure them.

## Amendment (2026-12-26, SCENARIOS-30 and BUILD-1)
A scenario ACTION is not a new `Action.Task`: it is an `Action.Cast` with an id of its own, and the marker (and weapon) in `cmd`, as `CLAIM_RELIC` and `DESTROY_CACHE` (`sim/ScenarioTasks.kt`). The app, the odds, the line and the replay carry it already. Each new one is added to: `specialOptions`, `doSpecial` or `doCast` and `castLabel` (`GameSpecials.kt`), `actionRoll` (`GamePreviews.kt`), `pickAction` (`Ai.kt`), `spellName` (`Sidebar.kt`), and its marker's kind to `SceneMarkerKind`. A marker's height and the steps to it come from the cells it touches (SIM-63), never from `at.cell`: on a corner that is another cell for each side.
Here: Take, Trade, Steal and Secure Samples, none with a roll (`actionRoll` null); for Trade and Steal the other model goes in `targetId`. Pits and loose samples are marker kinds.
Step 1: `ForcePick` exists since BUILD-1; use the Force sheet SCENARIOS-24 makes, once for each side.

## Amendment (2026-12-27, SCENARIOS-32 folded in; the waits are over)
SCENARIOS-24 part 1 and SCENARIOS-25 part 2 are on main: nothing holds this item. Add about 20-30 min. Do this in place of step 1, and before the rest:
1. `HalvedForce` gets a value `BOTH`. VIII has no attacker, so no roll for roles.
2. `settleForce` (`sim/TrenchWarfare.kt`) asks each side in turn, side A first: its card, its answer, who is left out, the silver, its line in the log. With one side to ask, IV works exactly as now.
3. The Force sheet stays the first prompt of the match (`Prompt.PickForce`), not a step of the match setup: it already works online and in saved matches.
4. The second side does not learn the first's choice before its own: both log lines, and the models left out, come after both answers. On one device, the second sheet names its side and shows nothing of the first's, with the "Pass the phone" screen (`ui.pass.title`) between them unless the player turned it off. Online, the one who waits sees that the other is choosing.
5. The AI answers for its side with no sheet. A campaign Force that was already halved (BUILD-1) is not halved again.

Tests, failing first: both sides halved, by ducats and by models; one person and one AI; an online match over the loopback, where the second player's view does not show the first's choice; a match saved between the two answers goes on; IV unchanged.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-28T01:21:00-05:00 | 2026-12-28T02:08:00-05:00 | 47m | PR 335 | done, SCENARIOS-32 included |

Started 2026-12-28T01:21:00-05:00 · Resolved 2026-12-28T02:08:00-05:00 · Elapsed 47m · Active 47m

## Outcome (2026-12-28)
- **Intent:** VIII From Below, where both sides halve their Force and fetch Ichor Samples from three pits (SCENARIOS-32 folded in).
- **Applied solution** (PR 335):
  - `sim/FromBelow.kt`: the pits, Volatile Reaction, the four ACTIONS (Take, Trade, Steal, Secure), the Victory Points, five new deeds and the AI. It hangs on `ScenarioRules.pits`; pits and samples are scene markers with a `count`.
  - `HalvedForce.BOTH`: `settleForce` asks each side in turn and applies both answers together, so the second side sees neither the log line nor the models left out.
  - Table Weeping Quarry (`Maps.weepingQuarry`), 40" x 40" with 6" zones and dug zone trenches. No row of it is open from zone to zone. On a 40" table the gaps of the zone trench lie 1" further in, so that the middle bank is 12".
  - App: the ring and count of a pit, the vial of a carrier or a pile, red ichor in 2D and 3D, the Force sheet that names its side. `PROTOCOL` 26; matches saved with 25 still open.
  - Tests: `FromBelowTest` (one per rule, with its page, and the two Force sheets), VIII in `LoopbackMatchTest`, a match saved between the two answers in `SavedMatchTest`, both sheets with the curtain in `PassAndPlayTest`. Focused quick suite 1,462 passed, slow classes of the feature 67, app tests 582.
- **Measured, games between the AIs with sides swapped:** the first weights secured 10 samples in 48 games and left 26 draws. With the weights chosen (160 games a run) they secure about 1.5 to 2 a game, and the two sides win alike.
- **Differences from the plan:** the AI heads home with one sample, not two, since 5 Turns seldom leave time for a second trip. The whole-game test is in the quick suite (two games), with no slow class of its own.
- **Left out:** the AI often stays beside a pit after taking a sample (SIM-67, finding). The 3D view was not looked at, only 2D.
- **Phone test:** smoke check, step 2.
