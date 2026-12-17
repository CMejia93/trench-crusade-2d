# SIM-36: Charge and Shoot a model already in range without moving first (plan)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [CODE] [Opus], 30-60 min (a rules bug: find the cause, one test; APP-73 took 21m). First of the Match screen review plans (Christian, 2026-12-17: these come first, for his debugging).

## The problem (Christian, Match screen review 2026-12-17)
At the start of an Activation a model with an enemy in Charge range, or in range and Line of Sight of a ranged weapon, is not offered the Charge or the Shoot ACTION; after a Move or a Dash it is. The Rulebook needs no move first: Charge is an ACTION of its own (p.17-18), and so is a Ranged Attack (p.20).

## Steps
1. **Reproduce in the engine first.** In an `InteractiveSession` test (`ScriptedRng`, `Board.open`), put a model with a pistol 6" from an enemy it sees and start its Activation: assert `Prompt.PickAction.shoots` and `.charges` are not empty before any move. Repeat after a Move to compare.
2. **If the engine lists them:** the cause is in the app. Check `HudActionBar` (it shows a button only when the count is above 0), the drawer's lists (`Sidebar.kt`), and the tap handling in `GameScreen.tap` for a mode that hides attacks until the move overlay is closed (`dashOn`, `moveMode`). Fix there.
3. **If the engine leaves them out:** find the filter (`tools/grep.sh -n "movedOrCharged\|fun legalActions\|fun options" -- engine/src/main/kotlin/tc/engine/sim`), likely a condition on `act.moved` or a range measured from a stale position. Fix it and check the AI's list (`Ai.kt`) uses the same function.
4. Tap test on the phone is Christian's: smoke check step for activating a model (07) gains "Charge and Shoot offered before moving".

## Tests
`ActionsBeforeMoveTest` (new, engine): Shoot and Charge offered at the start of the Activation, cites Rulebook p.17-18 and p.20; the quick suite and the slow classes. App compile and app tests if step 2.

Commit: `SIM: SIM-36 Charge and Shoot offered before moving (Rulebook p.17-18, p.20)`.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-17T03:17:34-05:00 | 2026-12-17T03:49:12-05:00 | 31m | 36131a3 | done |

Started 2026-12-17T03:17:34-05:00 · Resolved 2026-12-17T03:49:12-05:00 · Elapsed 31m · Active 31m (mostly test runs).

## Outcome (2026-12-17)
- **Intent:** a model with an enemy already in range can Charge or Shoot it without moving first.
- **Found:** Shoot was always offered: in 60 games with all the template warbands (1,834 fresh Activations) the attacks listed at the start of an Activation are the same as after a Dash from the same spot, and the action bar and the drawer show whatever the engine lists. Charge was the fault: `chargeSearch` only accepted a route ending in base contact, at one of the few stand spots of each cell. A target on a 1" crate could never be touched from the ground (the height counts in the distance), and one beside a wall or behind friends only from its far side, so the route went round it and past 12" the charge was not offered. From another spot it was, which is why moving first seemed to help.
- **Applied solution:** `GameMovement.kt`: a charge ends within 1" of its target (a completed charge, Rulebook p.18) when no base contact is reachable, or when contact costs over 2" more than getting within 1"; the same for FLYING models. Wrapping round the target still starts only from base contact. The player, the previews and the AI use the same function. In the same 40 games, 388 charges were offered instead of 312; the close refusals that remain are interposing enemies, no free room by the target, or a real way round of over 12".
- **Tests:** `ActionsBeforeMoveTest` (4 tests; the crate and the friends cases fail without the fix), quick suite and slow classes green.
- **Differences from the plan:** the cause was neither `act.moved` nor the app, so no app change. The AI now has more charges to pick from too, so win rates measured before this commit may shift a little.
- **Left out:** nothing. **Phone test:** smoke check step 4.
