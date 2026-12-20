# SIM-33, SIM-32, APP-78: every forced move through `forcedPath`, mines on forced moves, and how a thrown model is drawn (plan)

Written against commit 5bb2c2b (2026-12-18, Claude Code project, planning conversation). No code changed. Three items found by SIM-29 (`docs/plans/archive/2026-12-16-sim-29-blow-back-falls-and-hazards.md`, Outcome). Each is its own 03 entry with its own Execution log; run them in the order SIM-33, SIM-32, APP-78 (03 orders them; no lock: SIM-32 edits `forcedPath` itself and SIM-33 its callers, but SIM-32's test is stronger once SIM-33 has routed every forced move through it, and APP-78 draws what `forcedPath` emits).

Shared background: `forcedPath(t, cells, rng)` (`GameMovement.kt` ~903) walks a forced move cell by cell through `forcedStep` (free strikes as it leaves an enemy, Rulebook p.18; `cannotBeMoved`), rolls Risky for the first Dangerous terrain (p.25; FLYING only at the end), ends on a Fall of 3" or more with its Injury Roll (p.20), ends Fortify, and emits `Motion.Travel(t.id, trail, "move")`. `staysDown(t)` (~944) is the Rulebook p.11 check ("Until a model that is Down stands back up, it cannot be moved for any reason unless it falls").

---

## SIM-33: the forced moves that bypass `forcedPath`
**Lane / model / size:** [CODE] [Opus], 60-90 min (four rules, each read on its page; tests for each).

**What each rule says (checked) and what changes.**
| Move | Rule | Down? | Today | Change |
|---|---|---|---|---|
| Light of Samael (`GameSpecials.kt` ~985) | Court p.17: target of 40mm or smaller, not Out of Action, forced move D6" straight away from the caster, "even if it is Down" | moves | own loop: sets `t.pos`, no free strikes, Fall, Dangerous terrain, or drawing | build the straight-line cells like `blowBack` (stop at a wall, a model, Impassable or a climb) and call `forcedPath`. Simplest: reuse `blowBack(t, m, d, rng)` if its stopping rules match; it does not ask `staysDown` |
| Tormentor Chain, Dragged Forwards (`GameAttacks.kt` ~689) | Rulebook p.36: target on a 40mm base or smaller; "you can" make a forced move up to 12" straight, ending as close as possible to the attacker; may move within 1" of an enemy, retreat, Climb, Jump, Jump Down; no Diving Charge | p.11: cannot be moved | own `forcedStep` loop, diagonal steps, no Fall, no Dangerous terrain, no drawing; no base-size check; always drags | gather the cells first, then `forcedPath`; add the 40mm check and `staysDown`. "You can": the AI and the human always drag for now (a prompt is not worth it; note it as not simulated in the Outcome if the player cannot decline) |
| Lance of Asmoday, Yours to Take (`GameAttacks.kt` ~705) | Court p.27: before the Injury Roll, "you can" make a forced move up to D6" straight, ending as close as possible to the attacker; if it must move within 1" of an enemy, retreat, go through Dangerous terrain, Climb, Jump or Jump Down to get closer, it must | p.11: cannot be moved | own `forcedStep` loop, no Fall, no Dangerous terrain, no drawing | gather the cells, then `forcedPath`; add `staysDown` |
| Puppet Master (`forcedLine`, GameMovement ~888) | Heretic Legions p.8: a model in 12" and Line of Sight, forced move up to D6" straight, any direction; may move within 1" of an enemy, retreat, Climb, Jump, Jump Down | p.11: cannot be moved | already `forcedPath`; no Down check | do not offer a Down model as a target (GameSpecials ~279, the Puppet Master and Terrifying Hallucinations options); `staysDown` in `forcedLine` as the backstop |

Climbing during a forced move (Tormentor Chain, Lance, Puppet Master allow or require it) stays out: every forced line still stops at a climb. Write it to 06 as a new finding (next free SIM number) if it is not already there.

Also check the Sultanate's Othismos push (`GameSultanate.kt` ~100, its own loop) against its page: if its rule asks for free strikes or the Down check and the loop lacks them, add them here when the change is small; otherwise a 06 finding.

**Steps.**
1. Failing tests first, one per rule (new `ForcedMovesTest`, cite each page): Light of Samael pushes a model over a 3" ledge (it Falls and takes the Injury Roll) and through a free strike when it starts within 1" of an enemy; the Tormentor Chain does not drag a Down model or a model on a 50mm base; Yours to Take does not move a Down target; Puppet Master offers no Down model; each of these moves emits one `Motion.Travel` for the moved model.
2. Change each in turn as the table says. Keep each rule's own log line.
3. AI: `Ai.kt` ~352 (Light of Samael's value) and the Puppet Master value (~491) may add the fall and free-strike harm `puppetWorth` already counts; only if cheap, else leave as is and say so.

**Tests.** `ForcedMovesTest` (new, quick), `BlowBackTest` or the SIM-29 class, `CourtTest`, `CourtAbilityKitTest`, `HereticLegionsVariantsV11Test`. Quick suite and slow classes. Commit: `SIM: SIM-33 every forced move goes through forcedPath; Down models stay put (Rulebook p.11, p.36; Court p.17, p.27; Heretic Legions p.8)`.

### Execution log (SIM-33)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code) | 2026-12-18T19:56:21+00:00 | 2026-12-18T20:29:35+00:00 | 33m | 77c63c4 | done; stale check: small drift |

Started 2026-12-18T19:56:21+00:00 · Resolved 2026-12-18T20:29:35+00:00 · Elapsed 33m · Active 33m (about 20m of it test runs)

### Outcome (SIM-33, 2026-12-18)
- **Intent:** the forced moves that set `t.pos` in their own loops (Light of Samael, Dragged Forwards, Yours to Take) get free strikes, Falls, Dangerous terrain and drawing like every other forced move, and no Down model is dragged or Puppet-Mastered (Rulebook p.11).
- **Applied solution (77c63c4):** `GameMovement.kt`: the blow-back line is now `awayCells` (shared by `blowBack` and the new `driveBack`, Light of Samael, Court p.17, still "even if it is Down"); new `pullToward` (Dragged Forwards, Rulebook p.36, and Yours to Take, Court p.27): a straight line toward the attacker, ending in base contact, through `forcedPath`; `forcedLine` (Puppet Master, Terrifying Hallucinations) asks `staysDown`. `GameAttacks.kt`: Dragged Forwards only for a target on a 40mm base or smaller and not Down; Yours to Take rolls its D6 only for a target that is not Down. `GameSpecials.kt`: Light of Samael calls `driveBack`; Puppet Master offers no Down model. Tests: `ForcedMovesTest` (9, quick): Light of Samael over a 3" ledge standing and Down, with a free strike; the cast drawn once; the Chain into contact and through Dangerous terrain, not for a Down or 50mm model; Yours to Take pulled 3" and not when Down; Puppet Master. Quick suite 1,715 green (one timing test, `ActivationEndSessionTest`, failed once under load and passed alone); the 14 slow classes 171 green.
- **Differences from the plan:** the Chain now moves in a straight line (it stepped diagonally), and Yours to Take now ends in base contact, as "as close as possible" reads, where it stopped within 1". The free strikes are made by the attacker's friends as the target leaves them. "You can" (Chain, Lance) is not simulated: the player cannot decline the move, the AI always takes it. AI values (`Ai.kt` Light of Samael, Puppet Master) left as they were: they do not need the new moves to choose well, and the fall and free-strike value is already in `puppetWorth`.
- **Left out:** Climbing during a forced move: SIM-38 (finding). Othismos (Sultanate p.20) checked: its page calls it a push, not a forced move, so no free strikes; it still pushes a Down model: SIM-39 (finding).
- **Phone test:** none.

---

## SIM-32: a forced move into contact with a mine sets it off
**Lane / model / size:** [CODE] [Opus], 30-45 min.

**The rule (checked).** Rulebook p.26, MINED: "When a model moves into contact with a Marker or terrain piece with the MINED Keyword, the mine will detonate unless the model has the NEGATE MINED Keyword": SHRAPNEL Injury Roll, the mine is spent, and a model not taken Down or Out of Action "can then continue its move". FLYING models only detonate one they finish a move in contact with. A forced move is a move (only redeploys are not, p.15).

**Today.** `checkMines` (`GameMovement.kt` ~1010, private) is called only from `walkSteps` (a model's own walk, jump and FLYING end).

**Steps.**
1. Failing test first (`ForcedMovesTest` or the class holding the mine tests; grep `sets_off_a_mine`): a model blown back (Infernal Bomb or a Grand Cannon hit) into contact with a mine sets it off; a FLYING model blown across one does not, and does when it stops next to it; a model taken Down by the mine stops there.
2. In `forcedPath`, after each step (FLYING: only after the last), call `checkMines(t, rng)` when `mines` is not empty; a false return stops the move. Make `checkMines` `internal` if needed.
3. **The defuse branch** (Combat Engineers, Prussia p.29) ends the moving model's Activation on a failed Risky roll (`endAct`). In a forced move the moved model is usually not the active one: on a failure, stop the forced move but call `endAct` only when `t` is the active model. Read Prussia p.29 first; if the page says something else about forced moves, follow it and note it in the Outcome.
4. Every caller of `forcedPath` gets this (blow-backs, Puppet Master, and SIM-33's moves).

**Tests.** The new tests, the mine tests (grep `MINED` under `engine/src/test`), `PrussiaTest` (or the Combat Engineer class). Quick suite and slow classes. Commit: `SIM: SIM-32 forced moves set off mines (Rulebook p.26)`.

### Execution log (SIM-32)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code) | 2026-12-18T17:22:41-05:00 | 2026-12-18T17:57:00-05:00 | 34m | c7516b8 | done; stale check: small drift |

Started 2026-12-18T17:22:41-05:00 · Resolved 2026-12-18T17:57:00-05:00 · Elapsed 34m · Active 34m (about 28m of it test runs)

### Outcome (SIM-32, 2026-12-18)
- **Intent:** a model made to move by a blow-back, a drag or Puppet Master sets off a mine it moves into contact with, as on its own move (Rulebook p.26).
- **Applied solution (c7516b8):** `GameMovement.kt` `forcedPath` calls `checkMines` after each step, after the Dangerous terrain roll and the Fall; a model taken Down or Out of Action stops there, one still standing goes on. A FLYING model is checked once, where the move ends, if it is still standing. `checkMines` takes `forced`: a Combat Engineer that fails to defuse on a forced move stops, and `endAct` runs only when it is the Activated model. Every caller of `forcedPath` gets it (blow-backs, `driveBack`, `pullToward`, Puppet Master). Tests: `BlowBackTest` (4, quick, each failed before the fix): blown into contact and goes on; taken Down by the mine and stops; FLYING across a mine leaves it, ending beside one sets it off; a Combat Engineer's failed defuse stops it and the shooter's Activation goes on. Quick suite 1,743 green; the 14 slow classes green.
- **Differences from the plan:** none. Prussia p.29 (Defuse Mine) says nothing about forced moves, so step 3 was built as written. Run ahead of RULES-12 and MOVE-10 (both ranked above it) at the coordinator's request: MOVE-10 touches the movement code the running MOVE-14 thread is on.
- **Left out:** Defuse Mine says the Engineer "will halt and try to defuse", by the player's choice; the engine always tries and carries on after a success: SIM-40 (finding).
- **Phone test:** none.

---

## APP-78: a model thrown by a forced move looks thrown
**Lane / model / size:** [CODE] [Sonnet], 30-45 min (engine motion kind, sprite row choice, pose; tests in the engine; app compile).

**The finding.** `forcedPath` (and Othismos, `GameSultanate.kt` ~119) emit `Motion.Travel(..., "move")`, so `SpriteRows.during` (`play/SpriteRows.kt` ~97) plays the walking row, also for a Down model, and `FxPose.pose` (~211) lifts and bobs it as if walking.

**Steps.**
1. Failing tests first in `SpriteRowsTest` and `FxPoseTest`: a `Motion.Travel` of kind `"forced"` plays the `hit` row (or `down`, held on its last frame, when the model is Down), never `move`; `FxPose` gives it no walking lift or bob, and a fast ease (thrown, not walked).
2. Emit `"forced"` from `forcedPath` and Othismos's target trail (the Bull's own trail stays `"move"`). The row choice needs the model's status: pass it in the motion (`Motion.Travel(..., kind = "forced-down")` when `t.status == DOWN` at the start) or let `during` read it from the caller's snapshot; pick the one that keeps `during` pure, and say which in the Outcome.
3. `SpriteRows.during`: `"forced"` -> `play("hit")` (fallback `idle`); `"forced-down"` -> the `down` row held at its last frame (fallback `hit`). `FxPose`: no lift for either; `travelEase` gives them an ease-out.
4. Check the app callers that switch on `Motion.Travel` kinds (`Board.kt` ~653 `drawTravelFx`, `HdBoard.kt` ~629/653, `TableRenderer.kt` ~132, `Notes.kt` ~30): the 2D trail is drawn for any kind; if one draws a footstep trail only for `"move"`, extend it. `gradlew :app:compileDebugKotlin`.

**Tests.** `SpriteRowsTest`, `FxPoseTest`, `SpriteAtlasTest`, the SIM-29 blow-back tests (they may assert the `"move"` kind: update them). Quick suite and the app compile; slow classes since `GameMovement.kt` changes. Commit: `APP: APP-78 forced moves drawn as thrown, not walked`. Phone test: none (07 smoke check covers the table; a look on the phone is optional).

## Amendment (2026-12-18, APP-144)
APP-144 (backlog, `docs/plans/archive/2026-12-18-app-143-calm-idles-and-upright-down.md`) stops using the `down` row: a Down model stands upright and still on its idle row's frame 0, with a prone badge. So in steps 1 and 3, `"forced-down"` holds the idle row still (`SpritePlay("idle", ..., speed = 0f)`, the same play `SpriteRows.atRest` gives a Down model after APP-144), not the `down` row's last frame; its fallback stays `hit`. Nothing else changes; APP-78 runs after APP-144 in 03 order.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). APP-78 has no session yet. SIM-33 and SIM-32 are done (08). APP-78 now runs after SIM-38 (backlog, ordered, no lock), which lets `forcedPath` and `pullToward` Climb: a climbing forced move is still a forced move and gets the same `"forced"` / `"forced-down"` kind (no climbing row). Line numbers at f8a83db: the forced motion in `forcedPath` is `GameMovement.kt` ~1270; Othismos's target trail is `GameSultanate.kt` ~153 (the Bull's own trail, ~152, stays `"move"`).

### Execution log (APP-78)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (PC) | 2026-12-20T06:11:00-05:00 | 2026-12-20T06:18:00-05:00 | 7m | see 08 | done (stale check: small drift) |

Started 2026-12-20T06:11:00-05:00 · Resolved 2026-12-20T06:18:00-05:00 · Elapsed 7m · Active 7m

### Outcome (APP-78, 2026-12-20)
**Intent.** A model moved by force (Light of Samael, the Tormentor Chain, the Lance's Yours to Take, Puppet Master, Othismos, a Brazen Bull's push) played the walking row and bobbed; it should look thrown.

**Applied solution.** `forcedPath` and Othismos's target trail emit `Motion.Travel(..., kind)` with `forcedKind(wasDown)`: `"forced"`, or `"forced-down"` when the model was Down when the move began (a forced climb, SIM-38, is the same kind). The kind carries the status, so `SpriteRows.during` stays pure: `"forced"` plays `hit` (idle when the sheet has none, also for a flyer), `"forced-down"` holds the idle row's first frame (`speed = 0`, as `atRest` shows a Down model; fallback `hit`). `FxPose`: no walking bob for either, and `travelEase` gives them the Dash's cubic ease-out. The Brazen Bull's own trail stays `"move"`; the 2D trail and the log read any other kind as a move. Tests: `SpriteRowsTest`, `FxPoseTest`, `ForcedMovesTest` (both kinds through `driveBack`). Quick suite passes.

**Differs from the plan.** Othismos's trail uses the same `forcedKind`; Lotus Eater's pull (`GameSpecials`, kind `"charge"`) is left as it was, since the plan did not name it. No slow class run: nothing outside the forced moves' own tests reads the kind.

**Left out.** Nothing.

**Phone test.** None (07 smoke check covers the table).
