# Actions lag behind the tap; an opponent's model acts during your Activation (plan)

Written against commit 0243bc4 (2026-12-13; rebased onto 951c850). No code changed. Lanes: APP-39 (APP, also SIM: lag) and SIM-16 (SIM, also APP: off-turn actions).
The PC had uncommitted changes in `Ai.kt`, `GameState.kt`, `GameTurns.kt`, `GameAttacks.kt`, `GameSpecials.kt`, `GamePreviews.kt` and `FxStyle.kt`
when this was written (another thread's work, probably SIM-3 batch 2). They are not in this reading; the thread that runs this plan starts after
they are committed, and re-checks step S1 against them first.

## What Christian reported (2026-12-13)
1. When he Dashes, the model takes a while before it starts to move.
2. After a Dash, the Dash option stays on for a while before it turns off and the charge or shoot targets appear.
3. While one of his models is activated, an opponent's model also takes an action. Only the active model acts, unless a rule says otherwise.

## Part 1: the lag (APP-39)

### What happens after ✔, read from the code
1. `GameScreen` ✔ → `s.act(Action.Dash)` (`GameScreen.kt:535`). The game thread takes the answer and runs `applyAction` (`GameTurns.kt:429`).
2. First Dash step: `riskySuccess(... "RISKY DASH")` (`GameRolls.kt`) runs before any movement. It can open prompts (the opponent's Blood Marker
   window `askBloodOnTests`, Blessing Markers `askBlessing`, Black Heart, Black Serenade), and each prompt calls `publish` → `snapshot()`.
3. `walk(...)` emits `Motion.Travel` → `InteractiveSession.onMotion` (`InteractiveSession.kt:619`): **`snapshot()`**, the listener, then the
   game thread **waits** `(300 + 140 × inches) × 1.375 × pace` ms: about **1.6 s for a 6" Dash** of your own. The 3D view cuts this to 250 ms
   (APP-25, `GameScreen.kt:122-128`); **the 2D view waits all of it**.
4. Only after the wait does the engine build the next prompt: `legalActions()` (Move/Dash cells by the hundredths planner), then in
   `Human.pickAction` (`InteractiveSession.kt:1053`) for every target: an `attackContext` and odds for each shot and fight; for each charge,
   `chargePlan`, `chargeOdds`, `chargeTests` and the explanations; then `publish` → **`snapshot()` again**.
5. `snapshot()` (`InteractiveSession.kt:769`) rebuilds **every** model's `ModelView` each time, including `ModelInfo.profile(...)`, the
   weapon/gear/ability lists and `Resolver.armourOf`, plus `coverAgainst` (Line of Sight from every enemy). It runs at every prompt **and** every
   motion.
6. Back in `GameScreen`, `LaunchedEffect(prompt)` resets `dashMode` from `lastDashFor` (`GameScreen.kt:160-162`): it turns off only when the new
   prompt arrives. So "the Dash option stays on" (report 2) is the same wait as report 1, plus the time to build the prompt. It is not a separate
   state bug.

So the time from ✔ to the next set of buttons is: the RISKY roll's prompts and snapshots, plus the full animation wait in 2D, plus building the
next prompt (planner, odds and charge plans for every enemy), plus one more full snapshot. Steps 4 and 5 are the likely cost on a 2 GB phone,
but they have not been measured; measure them first (L1).

### L1. Measure first (engine + a debug readout)
- Add `SessionTimings` to `InteractiveSession`: for each answered action, how long from the answer to the first motion, each `snapshot()`, the
  prompt build (`legalActions` and `pickAction` separately) and the animation waits. Keep the last 20 in a ring buffer; no cost when off.
- Options > "Show timings" (off by default) prints the last action's numbers in small type under the top bar.
- Engine benchmark test (`SessionTimingTest`, tagged `slow`): a 700-ducat game on the largest map, a 6" Dash and a Move with 6 enemies in
  range, and the milliseconds of each step on the JVM. A phone is about 5-10 × slower; the phone numbers come from the Options readout.
- **Stop here and report the numbers to Christian** before choosing among L3-L5: only the steps that cost more than about 50 ms on the phone are
  worth the work.

### L2. Do not hold the game for your own animations (both views)
The 3D fix of APP-25 applied to 2D, done in the engine instead of the screen:
- In `onMotion`, a motion of the **human's active model during its own Activation** (`!byAi`, any `Travel`, `Strike` or `Special`) no longer
  waits. The session hands the fx to the screen and carries on at once, so the next prompt is built **while** the animation plays.
- `GameScreen` keeps a short queue of fx (`FxQueue`): it plays them in order; a new prompt that arrives while one plays is shown as soon as the
  queue is empty, or at once if it is a choice that needs the player (a RISKY prompt, a ChargeWrap).
- The AI's motions, and any motion by a model that is not the active one (Part 2), keep their full wait, so the player can follow them.
- Speed up your own 2D moves a little: `(200 + 90 × inches)` ms (about 0.9 s for 6"), as walking pace, not a wait.
- Taps during the animation act on the new prompt, which already matches the model's new place (the engine has moved it). A tap on the map
  while the token is still gliding uses the new position; no stale area is ever drawn (APP-25 hides it).

### L3. Build `snapshot()` cheaply (if L1 shows it costs)
- Cache the static part of each `ModelView` (profile text, weapon, gear and ability lists, armour, refs), keyed by model id and `def.key`.
  Recompute only position, status, markers and flags per snapshot. The profile changes only when `def` changes (variants, upgrades in-game).
- Compute `coverMarks` lazily: only when the cover option is on, or when the active model or a position changed since the last snapshot.
- `onMotion` takes one snapshot; `publish` for the prompt that follows reuses it when nothing changed in between (a version counter on
  `GameState`, bumped by every state change that a view shows).

### L4. Build the next prompt in two steps (if L1 shows it costs)
- Publish the `PickAction` with its cells and target lists first: the Move/Dash area and the target markers are what the player waits for.
- Fill the odds, charge plans, tests and explanations afterwards, on the game thread, and publish them as a second update of the same prompt
  (same prompt object identity in `GameScreen`, so `LaunchedEffect(prompt)` does not reset the player's choices). The attack cards show "…"
  until their numbers arrive.
- The AI is unchanged: it never builds `Option`s.

### L5. The RISKY roll before the Dash (if L1 shows it costs)
- Ask the RISKY-roll prompts (Blood Markers, Blessing, Black Heart) only when there is a real choice: when the side has no markers or the rule
  does not apply, do not publish a prompt at all (check each `ask` caller in the Dash path).
- Show the RISKY DASH roll in the roll toast while the token starts to move, instead of before.

### Tests
- `FxSkipTest`-style: with L2 on, the human's Dash, Move, Retreat, Charge, Shoot and Fight never wait; the AI's do; the game log, the dice and the
  final state are identical with and without the waits (same seed).
- `SessionTimingTest` (L1, slow) records before and after; it asserts only that L3/L4 are not slower than before.
- PC app compile, then phone checks (below).

## Part 2: an opponent's model acts during your Activation (SIM-16)

### What the engine allows today, read from the code
Rulebook V1.1: only the active model takes ACTIONs; other models act only when a rule says so. The engine has these off-turn actions, each emitted
as a `Motion` whose actor is **not** the active model:
- **Free strikes when a model Retreats** (`GameMovement.kt:~795`; check the Rulebook page before a test cites it): each enemy within 1" makes one free strike.
- **Free strikes during a forced move** (`forcedStep`, `GameMovement.kt:742`): enemies within 1" strike as the moved model is taken away.
- **SKIRMISHER evade** (`tryEvade`, `GameMovement.kt:553`): the charged enemy moves away D3".
- **Flower of Lytos** (`GameSpecials.kt:340`): the enemy is drawn to the eater.
- **Time Slip** (`GameTurns.kt:532`), **Temporal Assassin**, **Slavemaster** (a friendly model is moved or fights).
- **Friendly models caught in BLAST or Greek Fire** (the attacker is still the active model; only the victims differ).

`onMotion` marks any motion by the AI's side as `byAi`. It then **switches the prompt to `Watching`** and holds it for the AI's long timings
(2.4 s for a strike), and the 3D view shows the AI caption. During your Retreat or Charge, this looks like the opponent taking a turn in the
middle of yours, with no word of the rule that allows it.

There are two possible causes, and the report does not say which one Christian saw:
(a) a rule-backed reaction from the list above that the screen does not explain; or
(b) a real out-of-turn action: an AI model making an ACTION that no rule allows, or a reaction that fires when its rule's conditions are not met
(for example a free strike after a Move that is not a Retreat, or an evade by a model without SKIRMISHER).

### S1. Make "who may act now" an engine rule with a test
- Give every off-turn `Motion` a `cause: OffTurn?` (rule name and book page), set by the code that emits it: `FREE_STRIKE_RETREAT`,
  `FREE_STRIKE_FORCED`, `EVADE` (SKIRMISHER), `LYTOS`, `TIME_SLIP`, `TEMPORAL_ASSASSIN`, `SLAVEMASTER`, and the others S1's test finds.
- In `GameState`, one check, `checkActor(m: Motion)`: a motion whose actor is not the active model must carry a cause. Off in production (a log
  line); on in tests (it throws).
- `OffTurnActionTest` (slow): 200 seeded AI vs AI games across all factions and scenarios, plus the existing `FullGameStressTest` seeds, with the
  check on. Every failure is case (b): a real bug, to be fixed at its cause and listed in `docs/fixed-bugs.md`.
- For each cause, a test with `ScriptedRng` and `Board(w,h,cells)` that cites the rule: a free strike happens on a Retreat and not on a Move
  that ends out of contact; an evade only by SKIRMISHER and only against a Charge; and so on.

### S2. Show the reason on screen
- `Fx.text` for an off-turn motion starts with the rule: "Free strike (Retreat, p.N): Heretic Trooper strikes your Yeoman".
- While **your** model is active, an off-turn motion by the AI's model does **not** switch the prompt to `Watching` and does not show the AI's turn
  caption; it shows a small "Reaction" banner with the rule name and keeps the AI's longer timing so it can be followed.
- The history log (`HistoryEntry`) records the cause.

### S3. Christian's case
Before S1, ask Christian one question: which model was active, what it did (Move, Dash, Retreat, Charge, Shoot, a special ACTION), and which enemy
did what. If it is one of the rule-backed reactions, S2 is the fix and S1 is the safety net. If not, write its failing test first (with the
`2b. Simulation: bug fix` method in `04-starter-prompts.md`) and fix that cause before S1.

**Answer (Christian, 2026-12-13 09:03): his model had just declared a Charge.** In `doCharge` (`GameMovement.kt:579`) the only thing an enemy
does during a charge is the **SKIRMISHER evade** (`tryEvade`, `GameMovement.kt:553`): before the charge move, the target moves away D3"
(`Motion.Travel`, kind "move", actor = the AI's model). `onMotion` then marks it `byAi`, switches the prompt to `Watching`, shows the AI caption
and waits the AI's travel time (`(700 + 260 × inches) × 1.375` ms), before your charger moves. If it moved somewhere new, your charge may also
switch to a model left in the way. That is a rule (SKIRMISHER, quoted above `canEvade`), shown as if it were the AI's turn. SKIRMISHER models in
the data: Azeb (Skirmisher), Azeb Kavass (Skirmisher), Herald of Beelzebub (and any upgrade that grants the Keyword). So:
- **First step:** a test with `ScriptedRng`: charge a SKIRMISHER that is not within 1" of an enemy → one evade `Travel` by the target, then the
  charge; charge a model without SKIRMISHER, or a SKIRMISHER already within 1" of an enemy, or a Down one → no motion by the target.
- If Christian's target was **not** one of those models, the second case fails: that is case (b), and it is fixed first.
- If it was, S2 is the fix for this report: the banner reads "Reaction: SKIRMISHER evade (D3\")", the prompt stays yours, and the evade is
  played at the human pace, so the charge follows at once. S1 still runs as the safety net for the other reactions.

## Order and size
1. S3 question (a message) and L1 measuring: 2-3 hours. `[THREAD]`.
2. L2 (no wait for your own actions): 2-3 hours with tests. Fixes most of reports 1 and 2 in 2D.
3. S1 + S2: about a day, depending on what the 200 games find.
4. L3 / L4 / L5 only where L1's phone numbers say they cost: half a day each.

## Phone checks (for `07-phone-tests.md` when done)
- 2D and 3D: Dash 6" with a model of your own: the token starts to move within about a quarter second of ✔; the shoot and charge targets are
  shown by the time it stops; no Dash area remains.
- Move then Dash with a split allowance: the remaining Dash area appears as soon as the token stops.
- Retreat out of melee: the enemy's free strike shows "Free strike (Retreat, p.N)" and the game stays on your turn.
- Options > "Show timings": note the numbers for a 6" Dash before and after.

## Proposed backlog items
- **APP-39** [THREAD] (also SIM): actions lag behind the tap (Dash starts late; the Dash option stays on before the targets appear): measure
  (`SessionTimings`, Options readout), no wait for your own animations in either view, then cheaper `snapshot()` and a two-step prompt if the
  numbers call for them: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1.
- **SIM-16** [THREAD] (also APP): an opponent's model acts during your Activation: every off-turn motion must name the rule that allows it
  (checked by a 200-game test), the screen shows that rule instead of the AI's turn, and Christian's case is reproduced first: same plan, Part 2.

## Amendment (2026-12-16, APP-73)
APP-73 (backlog, plan `docs/plans/archive/2026-12-16-app-73-75-success-roll-before-action.md`) changes Part 1 for actions with a Success Roll (Christian, 2026-12-16): a Dash and any other ACTION with a Success Roll now waits for its dice (about 3 s with APP-75) before it moves, and your next choice comes after they land. What no longer holds:
- L2: "your own Dash ... never wait" holds only for actions without a Success Roll; the 250 ms beat applies after the dice have landed.
- L5, second bullet ("show the RISKY DASH roll ... while the token starts to move"): dropped. The first bullet (no RISKY prompt when there is no real choice) stands.
- The lag numbers Christian sends for L3-L5 (phone check APP-39) count from the moment the dice land for a Dash, not from the tap; the deliberate dice wait is not lag. When APP-73 is done before the phone check, the check's text in 07 says so.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-25, APP-239)
The lag Christian reported on the web page (two phones, 2026-12-25) is APP-239 (backlog): the page's drawing, not L3-L5. "Show timings" is empty on the web until APP-239 P1, so phone check APP-39 needs the Android app. L3-L5 still wait for its numbers.

## Progress (moved from the 03 entry on 2026-12-18, verbatim)
- **APP-39** [THREAD] [Opus] (🔒 waits for phone check APP-39: L3-L5 start only after Christian sends the lag numbers; nothing else of APP-39 is left) (from 06; plan 2026-12-13) (L1 done 2026-12-13: `ActionTiming`, Options > Show timings, `SessionTimingTest`; on the PC a snapshot takes about 0.2 ms and a prompt build up to 6 ms, so the 2D animation wait is the main cost; phone numbers wanted before L3-L5; L2 done 2026-12-13: your own actions no longer hold the game in 2D or 3D, own moves at walking pace; left: L3-L5 only if the phone numbers call for them): actions lag behind the tap: a Dash starts late, and after it the Dash option stays on before the shoot and charge targets appear. Likely: the 2D view waits out your own animation (about 1.6 s for 6"), and the next prompt (odds and charge plans for every enemy) and a full `snapshot()` are built only after it. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1, and "Amendment (2026-12-16, APP-73)" (a Dash now waits for its dice; L5's second bullet dropped).

## Phone numbers and amendment (2026-12-28, code)
Christian's numbers (Android app, phone check APP-39):

| | first motion | waits | snapshots | next choice | built in |
|---|---|---|---|---|---|
| 3D Move | 20 ms | 287 ms | 1, 2.4 ms | 481 ms | 166 ms |
| 3D Dash | 41 ms | 1178 ms | 2, 4.6 ms | 1223 ms | 0 ms |
| 3D Shoot | 3 ms | 4162 ms | 2, 3.9 ms | 4169 ms | 0 ms |
| 2D Move | 19 ms | 280 ms | 1, 2.1 ms | 449 ms | 143 ms |
| 2D Dash | 39 ms | 1175 ms | 2, 3.9 ms | 1217 ms | 0 ms |
| 2D Shoot | 3 ms | 2920 ms | 2, 3.1 ms | 2925 ms | 0 ms |

Against the plan's line of about 50 ms:
- **L3 (cheaper `snapshot()`): not needed**, 2 to 5 ms an action.
- **L5 (the RISKY prompts): not needed**, a Dash starts 39 to 41 ms after the tap; the rest of its wait is its dice.
- **L4 (the next choice in two steps): the cost is real** (143 to 166 ms after a Move), but it is hidden another way. The game waited out the 250 ms beat in which
  your model starts to move, and only then worked out the next choice. Now it works during the beat, so the two waits run together. The prompt still arrives whole:
  no cards that show "…" first, and no second update of a prompt.

## Execution log (SIM-16)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:36:31-05:00 | 2026-12-15T05:04:13-05:00 | 28m | 63e01fe | done |

Started 2026-12-15T04:36:31-05:00 · Resolved 2026-12-15T05:04:13-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-15): SIM-16
- **Intent:** prove that no model acts outside its Activation unless a rule lets it, and name that rule on the screen.
- **Applied solution (63e01fe):** every movement or strike now passes one check: the model is the active one, or the code names a reason (`OffTurn`). Tests turn the check into an error. The screen starts each such event with its rule, for example "Reaction: SKIRMISHER evade".
- **Result of the 200 games** (every faction template and every scenario, 2026-12-15): no model acted out of turn. What Christian saw was a rule-backed reaction shown without its name. The slow suite keeps 60 of those games (200 take about 10 minutes), the quick suite 8.
- **Tests:** `OffTurnActionTest`, `ReactionFxTest`; full run: 1661 engine tests (quick and slow) and the app tests, 0 failed. **Phone test:** none.

## Execution log (APP-39)
L1 and L2 (b332c0df, 2026-12-13) were done before this log was kept.

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-28T13:17:00-05:00 | 2026-12-28T13:27:45-05:00 | 10m | e1063246 | done; amended |

Started 2026-12-28T13:17:00-05:00 · Resolved 2026-12-28T13:27:45-05:00 · Elapsed 10m · Active 10m (L3-L5 only)

## Outcome (2026-12-28): APP-39
- **Intent:** your next choice comes without a visible wait after your own action.
- **Applied solution (e1063246):** `InteractiveSession.goOn(fxId)`: the game goes on thinking behind your own animation, and `settle()` holds everything it would show (a prompt, dice, a note, another animation) until `skipFx` or the end of the animation's time. `GameScreen` calls it once the dice have landed, 250 ms before `skipFx`. By the phone's numbers the next choice after a Move should come after about 290 ms instead of 450 to 480 (worked out, not measured on the phone again).
- **Differs from the plan:** L4's two-step prompt was not built; L3 and L5 were not needed (amendment above). A match played elsewhere (the web page, online) keeps the old timing: `goOn` is only for a game on this device.
- **Tests:** `FxSkipTest`, two new: the game, its dice and its log are the same with `goOn`, and nothing new is shown before the animation is skipped or over.
- **Left out:** nothing. In 3D a shot is still watched to its end by design (APP-39 L2, APP-73). **Phone test:** none.
