# APP-281: developer dice in a match: automatic successes and chosen results (plan)

Written against b8ca33da (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Sonnet], 2h to 2h 45m, one pull request (engine, then app), no gate.
**Order:** start after APP-279 and APP-280 are merged (both being built).
**Collisions checked (b8ca33da):** APP-279 and APP-280 (backlog, being built; APP-279's worktree has uncommitted changes): `GameScreen.kt`, `en.json`, `es.json`, ordered. APP-263 (finding): `RemoteSession.kt`, other functions. MOVE-25 (finding): `InteractiveSession.hazardNotes`, another function. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `InteractiveSession.kt`, the texts; they rebase on this. The other findings and 03 plans: none.

## Asked (2026-12-29)
"add a developer option that lets the developer inside a match disable/enable roll auto success, also another button to enable/disable to choose the dice roll result"

## Decided
| Matter | Decision |
|---|---|
| Option | Options > Developer > "Dice tools in a match", off at first, kept. On: two buttons in the match, in a row of their own under ☰ ↶ |
| Buttons | "✓ Auto" (automatic successes) and "🎲 Pick" (choose the dice), lit while on. Both off as a match starts; Undo and Restart keep them, a loaded match has them as saved. Turning the option off turns both off |
| When a change counts | From your next answer, as every option of a seat does; so also for the action you choose right after |
| Automatic success | Every Success Roll of your side that would fail becomes a 7: a Success, never a Critical. A roll that succeeds stays as rolled. The opponent's rolls, Injury Rolls and single D6 are left alone |
| Choosing | Before every roll of the game, yours and the opponent's (Success, Injury, any D6): a sheet with the dice as they fell; change any of them, then ✔. Nothing changed: the roll as it was |
| Both on | Choosing wins; what you choose is not lifted to a success |
| Honest log | A line "Developer: automatic success" or "Developer: dice chosen" with each roll changed |
| Odds shown | Not changed: they still show the real chance |
| Where | Against the AI and two players on one device, web page included. Never in a match over a network |
| Not covered | Dice between campaign games (`CampaignPhase`), simulations, the calculator |

## Steps
**Engine**
1. `dice/Rng.kt`: `enum RollKind { SUCCESS, INJURY, D6 }` and, in `Rng`, `fun dice(count: Int, kind: RollKind, keep: Int, mode: Keep, sixes: Int): IntArray` = `count` times `d6()`. `Pool.throwDice` takes the dice that are not set aside from it; `Pool.roll` and `rollDetailed` get a `kind` (default D6), given by `SuccessRoll` and `Injury`. Same order and number of draws as today.
2. `SeatOptions` and `OptionsDto`: `autoSuccess` and `pickDice`, both false by default; `applyTo`, the constructor and `copySettings` too. They then travel with each `Step`, so Undo, a saved match and the web's Worker play them again.
3. `GameState.autoSuccess: ((side: Int) -> Boolean)?`, null in simulations. `successDice` (`GameRolls.kt`): when it is true for `side` and the roll is a failure, the kept dice become 3 and 4, and the dropped ones `min(d, 3)` when the highest are kept, `max(d, 4)` when the lowest are; then the log line. The session answers from `inForce[side]`, false for the AI's side and while `pickDice` is on.
4. `InteractiveSession`: the `rng` given to `Deployment.run` and `Game.play` is a wrapper of the `SeededRng`. Its `dice` and `d6` always draw the real dice first (so `drawn`, `picks` and `MatchMark` stay right), then, with `pickDice` in force, ask `Prompt.PickDice(kind, rolled, sixes, keep, mode, title, actorId)` and return the answer: a list of the same length, each 1 to 6. `nextInt` (the AI's ties) passes through. The seat asked is `acting`. Title: the roll being made (`rollsSoFar`) or the action under way; the kind alone when there is none. Not an undo point: Undo takes back the whole action.
5. `Prompt.PickDice`, `GameDriver.pickDice(dice: List<Int>)`; the answer is `AnswerDto.Ids`, which exists. Every `when` over `Prompt` (`hudRoute`: SHEET; `told`; `CameraFocus`: the actor).
6. Network: `HostSeat` (~207) clears both flags when `session.seats.size == 2`; the host's own screen offers no buttons (step 8); `RemoteSession.agreed` returns null for a `Played` with either flag on in `options` or a step, or the dice check would pass a match with chosen dice.
7. `PROTOCOL` one up, its line in the KDoc, the number before it added to `MatchRecord.READS`.

**App**
8. `Settings.diceTools` (as `mapAnalysis`), its `SwitchRow` in "developer", and Reset. `GameScreen.kt` (~1645): the row under `hud-top`, measured with `hudRect` like it, when `Settings.diceTools && online == null`. A tap sets the option on every seat of this device (`SeatDriver`). With the setting off as the match screen opens or Options closes, both are cleared.
9. The sheet (`Sidebar.kt`, beside `Prompt.Choose`; the faces of `DiceUi.kt`): the title, one row for each die with its six faces, dropped dice dimmed as they change (`Pool.keepSum`), the sum of those kept, ✔. For a Success Roll also three buttons that fill the dice: Failure (2), Success (7), Critical (12); a silver die or Melt Armour's 6 is fixed, and a result it makes impossible is greyed.
10. Texts in `en.json` and `es.json`: the option and its note, the two buttons and their tips, the sheet, the two log lines.

## Tests (failing first)
- `DiceTest`: `dice` draws as `d6` did (the same seed gives the same rolls); `RollKind` reaches it from `SuccessRoll` and `Injury`.
- `DeveloperDiceTest` (new, `play/`), a small match with a fixed seed:
  - automatic: a failing Success Roll of yours is a 7 with +DICE, -DICE and none, with the right dice kept; a Critical stays; the AI's failure stays; an Injury Roll is untouched.
  - choosing: asked for the hit, the injury and a charge's D6, on the AI's turn too; the roll in the history has the chosen dice; a list of another length or a 7 is not taken; both on: a chosen failure stays a failure.
  - off again: no more questions. Off all along: the same match, dice for dice, as before.
  - Undo after chosen dice, then the same action: asked again. A `MatchRecord` with both, encoded, decoded and played again: `agrees`, the same rolls.
- `ProtocolRoundTripTest`: the prompt, the options; an `OptionsDto` without the new fields reads as off.
- `LoopbackMatchTest`: a client that sends the flags changes nothing; `checkDice` refuses a `Played` that has one. `SoloHostTest`: they work through the Worker's host.
- `OptionsTest`: the new row and Reset. `SelectionTest` or a class of its own: no buttons with the option off or online; with it on, "🎲 Pick", a shot, the sheet, Critical, and the strip shows two 6s.
- Run: `python tools/runtests.py --quick --focus`, `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI. Look once at the row and the sheet, landscape and portrait.

**07:** none; the tool may be named in a phone test that needs a certain result.

Commits: `SIM: APP-281 dice that a developer sets`, `APP: APP-281 the dice tools in a match`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | Dec 29 7:50 PM | 9:00 PM | | engine, app and tests on one branch | stale check: small drift (APP-279, APP-280). The match screen waited for APP-280 |

## Outcome (2026-12-29)
**Intent:** a developer can make their rolls succeed, or choose the dice of every roll, inside a match.
**Applied solution:** `Rng.dice` and `RollKind`, `GameState.autoSuccess`, `Prompt.PickDice` asked by the session's own dice, `SeatOptions.autoSuccess` and `pickDice`, `DevDice.kt`, the two buttons in `GameScreen`.
**Differences from the steps:** the second row is part of `hud-top`, so nothing is placed under it by hand; ✔ sits beside the total, so it shows in landscape; the sheet's dice are 30 dp; `HostFrame.Asked` also carries the two flags, or a match loaded on the web page would lose them; a match played again takes them back from its record.
**Looked at:** the row and the sheet in portrait and landscape, on the 2D map, in pictures from the screen tests. Not looked at on a phone or on the 3D table.
