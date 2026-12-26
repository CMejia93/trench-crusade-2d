# SCENARIOS-25: V Armoured Train (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 3.5-4.5 h active in three parts, a gate after part 1.
**Order:** ⛓ waits for SCENARIOS-23 part 1 (`Action.Task`). After SCENARIOS-24 by campaign need only.
**Collisions checked (75af02ec):** SCENARIOS-20/21: a train station or yard may use the same wagon pieces; whoever builds them first, the other reuses them. BUILD-1: reads Field Strength 15 (campaign only) from `ScenarioRules.force`.

## Part 1: the 48" table and the train (about 1.5 h), then a gate
1. A 48" square board with 12" zones. Check the generator's `SQUARE_48` profile, the cameras, the move search and the AI's time for a Turn on it; write the time beside the 36" one in the Outcome.
2. Pieces: embankment 12" x 20", 5" high, sides Open terrain (XI's cell flag); bridge 8" x 8" between them, walked under from the sides (a `Deck`); wagon 4" x 8", flat Open top, ladders on both long sides (no Risky roll), a door in the middle of each. Ours: wagons 3" high, bridge 8" wide so models pass the wagon.
3. The middle wagon stands on the bridge deck. `Pos.up` has one deck level for each cell: try the wagon as an obstacle on the deck first. If the engine cannot hold ground, deck and wagon roof in one cell, stop and report it (01, case 2); do not add a third level here.
4. **Gate:** Christian looks at the table in 2D and 3D.

## Part 2: crates and the gun (about 1.5 h)
1. Carried markers, general (`SceneState.carried`), since SCENARIOS-27 uses them: a model carrying a crate can only Move or Retreat, besides Drop and Escape; the crate falls within 1" when the model is chosen as the target of a Melee Attack, or goes Down or Out.
2. Tasks (p.84-85): Unlock Wagon (Success Roll; the first door opened puts D3 crates beside the wagon), Carry Crate, Destroy Crate and Draw Supplies (Success Roll; the book's text repeats "Carry Crate" inside both, read as each one's own name), Drop Crate (ends the Activation; a friend within 1" may take it), Escape With The Crate (at a table edge in either zone; the model leaves but does not count as lost for Morale).
3. The gun on the middle wagon: `GameBattery` with no owner, for a model within 1" that has not moved: 48", +2 INJURY MODIFIER, HEAVY, IGNORE ARMOUR; a model hit and not taken Out is pushed D6" straight back (`forcedLine`).

## Part 3: scoring, deeds, AI (about 1 h)
- At the end: 1 VP for each crate drawn from, 2 destroyed, 3 escaped with.
- Deeds: King of the Hill (three Activations in a row on an embankment or the bridge, within 3" of a wagon; not XI's deed of the same name, so give each its own key), Meat-Grinder, No Stone Left Unturned, Over the Enemy Line, Supply Run.
- AI: goals are doors, then crates, then the nearest edge in a zone for a carrier; it guards its carriers and fires the gun when the shot is worth more than its own.

## Tests
`ArmouredTrainTest`, one test for each rule with its page; `PlayableMapTest` and the validator on the 48" table; slow whole-game classes. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): unlock a wagon, carry a crate off the table, fire the gun, walk under the bridge; note whether the table is slow.

## Amendment (2026-12-26, SCENARIOS-30)
SCENARIOS-23 is done: nothing to wait for. A scenario ACTION is not a new `Action.Task`: it is an `Action.Cast` with an id of its own, and the marker (and weapon) in `cmd`, as `CLAIM_RELIC` and `DESTROY_CACHE` (`sim/ScenarioTasks.kt`). The app, the odds, the line and the replay carry it already. Each new one is added to: `specialOptions`, `doSpecial` or `doCast` and `castLabel` (`GameSpecials.kt`), `actionRoll` (`GamePreviews.kt`), `pickAction` (`Ai.kt`), `spellName` (`Sidebar.kt`), and its marker's kind to `SceneMarkerKind`. A marker's height and the steps to it come from the cells it touches (SIM-63), never from `at.cell`: on a corner that is another cell for each side.
Here: Unlock Wagon, Carry Crate, Destroy Crate, Draw Supplies, Drop Crate, Escape With The Crate and firing the gun are ids of this kind; wagon doors and crates are marker kinds. An ACTION with no roll gives `actionRoll` null.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (part 1) | 2026-12-26 11:45 | 2026-12-26 12:40 | about 1 h | the PR of part 1 | Table, embankments, bridge and wagons; waits at the gate |

### Part 1 notes (2026-12-26)
- **Stale check (75af02ec to 3f529de5):** steps hold with the Amendment above.
- **The wagon on the bridge fits in two levels:** `Deck.solid` is how much of a deck cell is a solid body under its top. The wagon is a deck at 8" with 3" of body (underside 4.75"), the bridge beside it a deck at 5"; the ground under both is walked. No third level.
- **Embankment sides:** `Dress.EMBANKMENT` gives `Board.openSides`, read by `GameState.openFaces` with XI's objective areas. Going up or down costs the height (5"), with no Risky roll and no Fall, as on a ladder.
- **Table:** `Maps.armouredTrain` (`derailed-train`), 48" x 48", 12" zones of bare ground (`digs = false`: no rim, no parapets). `MapProfile.SQUARE_48` was 54" wide with 3" zones; now 48" with 12" zones. Scenario V is in `Scenario.all` with Morale only, so quick matches and campaigns can draw it: do not merge part 1 without parts 2 and 3 unless Christian says so. `PROTOCOL` 20 (`solid`).
- **AI time for a Turn**, same two warbands (19 models), engine on the PC's JVM, five games each after one to warm up: 48" 159 ms (107-203), Factory 36" 205 ms (139-364), Burnt Convoy 36" 216 ms (128-375). Measured with V's Morale only: measure again with part 3's goals. Move search of 12": 3.6 ms on 48", 2.8 to 3.9 ms on 36".
- **Room:** gap between zones 24" on both. Bare flat ground in No Man's Land: 600 sq in on 48", 534 to 651 on the 36" tables (806 on Trench Line). Zones: 12" x 48" of open ground each, against a 6" x 36" trench.
- **Readings (ours):** wagons 3" high, bridge 8" wide, zones 12" deep (24" apart on a 48" table).
