# APP-269: a Slavemaster Command uses the regular Move, Fight and Shoot (plan)

Written against 78b089a9 (planning conversation). Read in the code, not run. No code changed.

**Model, size:** [Opus], about 2 h 30 min, one pull request with two commits (engine, app), no gate. No book needed: Court p.9 and p.36 were read for this plan.
**Order:** any time. APP-268 changes other lines of `GameScreen.kt`; whichever comes second rebases.
**Collisions checked (78b089a9):** APP-268: `GameScreen.kt` ~930, other lines, ordered. MOVE-25, MOVE-27, RULES-38 (findings): `hazardNotes`, `flightPlan`, `dangerousTo`, not touched here. APP-262, APP-263 (findings): other functions. Old open PRs 146 (APP-164) and 147 (APP-167): `GameScreen.kt`, `InteractiveSession.kt`, the catalogs; they rebase on this work. Other unmerged branches: leftovers of merged work.

## Christian's finding (2026-12-29)
"when casting slavemaster and chosing "move" reuse regular movement method, same goes for fight and shoot actions"

## The rule (Court p.9)
The Yoke Fiend "carries out" a Fight ACTION, a Move ACTION (no Charge, no Retreat) or a Shoot ACTION. It is not Activated by it.

## Today
1. **Move:** a card of its own (`Prompt.PuppetMove`): cells light up, one tap and the Fiend goes there. No drag, ghosts, exact point, odds of the Risky rolls, steps or ✔.
2. **Fight, Shoot:** every pair of target and weapon is a separate way of the spell on the Fiend's entry in the Act row, not a target to pick.
3. **Not the whole ACTION:** `doCast` calls `resolveAttack` directly, not `applyAction`, so a commanded Fight has no Off-Hand attack, and what `doFight` and `doShoot` do is skipped. The offer reads `rangedWeapons`, not `openGuns`.
4. **Move missing:** the offer asks the Fiend's `legalActions()`. A Wrathful Fiend (Wrath, p.36) with an enemy in reach gets only its forced Charge there, so Move is not offered. That rule is about its first ACTION when Activated, which a Command is not.

## Decided
- The spell on the Fiend has at most four ways: Move, Fight, Shoot, Sacrifice. ✔ pays for it, as now.
- Then the Fiend is the acting model and the player gets the normal action bar, holding only that ACTION: the same `Prompt.PickAction`, so drag, ghosts, routes, target row, odds, aiming at a point and the Eye view come with it.
- No extra tap: Move starts with the movement button on; Fight and Shoot start with the target row open.
- The End button reads "Done" and closes the Command only. A Move can be spent in steps, and a Fight goes on to the second weapon, as usual. With nothing left it closes by itself, and the caster goes on.
- Undo steps back through the Fiend's choices, then the cast. "Done" with nothing done still spends the Sin Marker.
- The AI chooses as today, target and weapon with the cast, but through `applyAction` too.
- Hegemon's Will: its Move shares `commandedMove`, so it gets the same. Its Charge, Fight and Shoot stay as they are (APP-270 (finding)).

## Steps, commit 1: engine
1. **`ActivationFlags.command: Command?`** (`GameState.kt`; `enum class Command { MOVE, FIGHT, SHOOT }`). In `openActions` (`GameTurns.kt`), with a command set, return only that ACTION's entries (`Move`; `Fight` but not `trample`; `Shoot`) and `End`, before the rules about the first ACTION of an Activation (Possessed, Call of the Flesh, Target of Wrath, Wrathful) and before `castOptions`. Keep what applies to any ACTION (`avoidId`, `cherubNear`). `gunsReady` is empty unless SHOOT; `castBlocked` is empty.
2. **`commanded(by, f, command, rng)`** (`GameSpecials.kt`) in place of `commandedMove`: inside `asActive(f)` with the flag set, ask the chooser of `by.side` for an ACTION and `applyAction` it, until End, no ACTION left, the game over or `f` not ACTIVE (guard: `ActivationEnd.ACTION_LIMIT`). End is not applied. `endIfFallen` after it, as now.
3. **Chooser:** `commandAction(g, by, f, command, legal): Action?` replaces `commandMove`; default null. On null a Move goes to `autoCommandMove`, once, and a Fight or Shoot is over.
4. **Offer** (`castOptions`): "move", "fight", "shoot" when the Fiend's actions under that command hold one (`legalActions(points = true)` for "shoot"). For a human seat (`multiStep`, as Left-Hand Path does) the bare word; for the AI "move" and `fight:<id>:<weapon>` / `shoot:<id>:<weapon>` from the same list, without modes or points. `asActive` makes the Fiend the active model, so read `multiStep` outside or inside alike (same side).
5. **`doCast`:** a bare command runs `commanded`; one with a target applies that `Action.Fight` or `Action.Shoot` as the first ACTION, then for a Fight the Off-Hand attack on the same target when it is legal. An old saved match that holds such a cast still plays.
6. **Bare commands elsewhere:** `castLabel` ("Slavemaster: Yoke Fiend fights" / "shoots", new keys in both catalogs), `castAttack` and `castArea` (`GamePreviews.kt`; `p[1]` would crash: null).
7. **Session** (`InteractiveSession.kt`): `commandAction` calls `askAction` (End when only End is left). `Prompt.PickAction` gets `command: Command? = null` and `commandRule: String? = null`; with one, no `notSimulatedRolls`, `blockedCasts` or `switchTo`. `askAction` takes its actions from `legal`, so nothing else changes in it. Remove the `commandMove` override and the constants `HEGEMONS_WILL` and `SLAVEMASTER` if nothing else reads them. `PuppetMove` stays for Puppet Master.
8. **`PROTOCOL` 32**, with its line in `Protocol.kt` and 31 in `MatchRecord.READS`: a match saved with 31 opens when it comes back the same (one with a commanded Move may not).

## Steps, commit 2: app
1. **`GameScreen.kt`, `LaunchedEffect(prompt)` ~445:** on a `PickAction` with a command and no `lastStep` of that model: MOVE sets `moveCtl` and `moveIntent`; FIGHT and SHOOT call `openTargets(TargetKind.ATTACKS)` after the reset (`pointActs` may come later: open the row once it is there if the only shot is at a point).
2. **`barButtons`** (`HudActionBar.kt`): with a command, ⓘ, the one ACTION, the roll boosts and "Done" (new key `ui.hud.commandDone`, en and es). A line says what goes on, "Slavemaster: the Yoke Fiend moves", where the foot text is (`Sidebar.kt` ~694); keyboard End does the same as the button.
3. **`Sidebar.kt` ~1171:** drop the command branch of the PuppetMove card and its two texts, if unused.
4. **Camera:** nothing to add. `CameraFocus.starts` sees another active model, so it goes to the Fiend and back to the caster.

## Tests
- `CourtSpellAiTest`, `CourtTest`: the Move tests of RULES-36 through `commandAction` (cells, engaged Fiend, mine); no Charge, Retreat, Dash or spell among the choices (p.9); a Wrathful Fiend with an enemy within 12" is offered "move" (p.36); a Fiend with two Melee Weapons makes both attacks; a used-up one-shot weapon is not offered; the caster goes on, the Fiend not `activated`; the AI's fight and shoot casts as before.
- `SessionTest`: "the player picks where..." answers a `PickAction` with `command == MOVE` in two steps, with a ghost; the same for Fight and Shoot; then the caster's `PickAction`. Undo after the first step comes back to the Fiend's choice, a second one to before the cast with the Sin Marker back.
- `CastRangeTest`, `AreaPreviewGapsTest` G4: the human's way is bare, the AI's keeps its area.
- `MatchRecord` and `SoloHostTest`: a match saved after a commanded Move plays again the same; the same Command over the wire.
- App (`TargetRowTest` or a new `CommandTest`): Move shows the range with the button on; Fight opens the row with the Fiend's targets; "Done" gives the caster's bar back.
- `BlackGrailRulesTest` for Hegemon's Will, `TwoLanguagesTest`. Then `--quick --focus`, `:app:compileDebugKotlin`, `:app:testAndroidHostTest`, CI.

**07:** rewrite the test RULES-36: cast it, choose Move: the camera goes to the Fiend, drag it, ✔, "Done", and the caster goes on; the same with Fight and Shoot from the target row. Step 2 stays.

Commits: `SIM: APP-269 a Slavemaster Command is the whole ACTION, chosen as any other`, `APP: APP-269 the Yoke Fiend moves, fights and shoots from the normal bar`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-29T07:17:00-05:00 | 2026-12-29T07:52:00-05:00 | 35m | bb5018e5, f0eea890 | done |

Started 2026-12-29 07:17 · Resolved 2026-12-29 07:52 · Elapsed 35m · Active 35m

## Outcome (2026-12-29)
**Intent.** A Slavemaster Command is played with the controls of any other ACTION, by the Yoke Fiend, and is the whole ACTION.

**Applied.** Steps as written. Both rules bugs are gone: a commanded Fight has its Off-Hand attack, and a Wrathful Fiend is offered Move. Beyond the plan:
- `ActivationFlags.commandRule` carries the rule's name to the prompt, for the text line.
- Call of the Flesh (`lured`) is set aside during a Command, since it binds the first ACTION of the Fiend's own Activation.
- `OffTurn.COMMANDED` and its text are removed: nothing used them any more.
- The text line is a tag of its own under the score (`hud-command`), not the foot text, so it shows with the target row open too.

Tests: `CommandTest`, `CommandSessionTest` (in place of the RULES-36 test in `SessionTest`), one in `SoloHostTest`, two in `TargetRowTest`. The bar and the row were looked at in rendered test screens, portrait and landscape; the 3D camera going to the Fiend and back was not looked at.

**Left out.** Hegemon's Will's Charge, Fight and Shoot: APP-270 (finding).

**Phone test.** 07, RULES-36.
