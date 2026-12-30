# RULES-40, APP-287: Torture and Shoot in one Activation, and saying why a model cannot Shoot (plan)

Written against fbdd62ba (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

| Item | Model | Active | What |
|---|---|---|---|
| APP-287 | [Sonnet] | 40-60 min | A model that cannot Shoot because it Fought, Charged or Tortured says so: before the Torture, on a dimmed button, and when its Activation ends |
| RULES-40 | [Sonnet] | 15-25 min | Torture keeps the limits of the Fight ACTION it replaces: not after a Shoot, not after a Fight |

**Order:** either first; RULES-40 waits for Christian's reading (below), APP-287 does not. Same thread if both are clear.
**Collisions checked (fbdd62ba):** MOVE-28: `openActions` (charge lines), `HudActionBar.kt`, `HudTargets.kt` and `PROTOCOL`, other lines; ordered, APP-287 first, each raises `PROTOCOL` by one. APP-270 (finding): Commands, none. RULES-38, MOVE-25 (findings): none. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

## Christian's report (2026-12-30)
A Yoke Fiend of Pride failed a Torture ACTION, moved, dashed to where its Arquebus had a valid target, and its Activation ended by itself.

**What happened in the engine.** The failed roll did not end it: Torture is not a Risky roll, and Pride has no rule that makes it one.
1. `"torture"` in `doSpecial` (`GameSpecials.kt`) sets `act.fought = true`, hit or miss.
2. `openGuns` (`GameTurns.kt`) drops every gun without ASSAULT once `act.charged || act.fought`. The Arquebus is 2-Handed, 18"/Melee, CUMBERSOME (Court p.7): no ASSAULT.
3. With Move, Dash and Fight used and no gun open, `legalActions` holds only End; `pickAction` (`InteractiveSession.kt`) then answers End itself, and the log says the model "has taken all its ACTIONS".

**The books.**
- Rulebook p.17: "A model cannot take a Shoot ACTION and a Charge or Fight ACTION in the same Activation unless it uses a Weapon that has the ASSAULT Keyword." Ranged Attacks repeats it.
- Court p.9: a model "can take a Torture ACTION instead of a Fight ACTION in their Activation. If it does so, it can make a Melee Attack".
- Neither says whether an ACTION taken instead of a Fight counts as one for the Shoot limit. A web search found no official answer.

**Two readings.**
- **A (recommended; what the engine does now after a Torture):** it stands in for the Fight ACTION and keeps its limits, so no Shoot without ASSAULT, before or after. Rend the World (Court p.38, the same words) already works so both ways (`canRend`).
- **B (literal):** no Fight ACTION was taken, so the Shoot stays open. Then the report is a rules bug.

**Verdict.** Under A the end was right but unexplained, which is APP-287. The engine is wrong under A the other way round: Torture is still offered after an Arquebus shot, and under either reading after the first blow of a Fight with two Melee Weapons. That is RULES-40.

## APP-287: say why it cannot Shoot
Files: `GameTurns.kt`, `ActivationEnd.kt`, `GamePreviews.kt`, `InteractiveSession.kt`, `net/Protocol.kt`, `HudActionBar.kt`, `HudTargets.kt`, `GameScreen.kt`, `en.json`, `es.json`.
1. **Engine.** `GameState.shotsLost(): Map<Int, WeaponDef>` beside `chargeBlocks`: each enemy, not `hidden`, that the active model could Shoot now but for `(act.charged || act.fought) && !isAssault(w)`, with the first such weapon. Same range, sight and engaged tests as the Shoot lines of `openActions`: share them, do not copy them (`openGuns` gets a parameter that skips that one test). Empty when engaged, in a Command, after a Shoot, and when `act.ended`.
2. **At the end.** In `settleEnd`, NO_ACTIONS_LEFT with no Slothful detail and `shotsLost` not empty: record the weapon's id as the detail behind a constant prefix (`ActivationEnd.NO_SHOT`). `message` turns it into "{name} has no ACTIONS left: after a Charge or a Fight (or an ACTION instead of it) it cannot Shoot its {weapon}, which has no ASSAULT". It must read the state before the Activation is cleared (`endActivation`, line 382). Slothful wins over it.
3. **Before the Torture.** `actionRoll`, `"torture"`: when the model has a ranged weapon without ASSAULT that it could still use this Activation, the pass and fail texts both end with "It takes the place of the Fight ACTION: no Shoot with {weapon} this Activation". Skip this step if Christian chooses B.
4. **Button.** `PickAction.blockedShots: Map<Int, String>` (model id to the reason), built beside `blockedCharges`; `PROTOCOL` up by one, and a match saved with the number before still opens. In `barButtons`, with no attacks and no `ranges` but some `blockedShots`: the Attacks button with the Shoot icon, `dim = true`; a tap calls `refuse` with the nearest enemy's reason, as `whyNoCharge` does. `whyNotTarget` gives it for a tapped enemy when `t.kind` is ATTACKS.
5. **Texts**, en and es, short for the top row: "Fought or Charged: only an ASSAULT weapon can Shoot now".
6. **Tests.** `ActivationEndTest`: a Yoke Fiend with a Torture Instrument and an Arquebus tortures (a miss), moves, dashes, with an enemy in sight within 18": the end is NO_ACTIONS_LEFT with the new detail; the same with no enemy in reach: no detail; Slothful unchanged. A new `ShotsLostTest`: after a Fight, after a Charge, none with an ASSAULT weapon, none for a `hidden` enemy. `HudLayoutTest`: the dimmed button. `TargetRowTest`: its tap writes the reason. If Christian chooses B, the first case uses a Fight in place of the Torture.
7. **07:** smoke step 8 adds: after a Fight, with a gun without ASSAULT and an enemy in reach, the dimmed button says why.

## RULES-40: Torture and the Fight ACTION
**Gate: Christian picks A or B.** Files: `GameSpecials.kt`, `CourtTest.kt` (B: `GameState.kt` and `GameTurns.kt` too).
1. **Both readings.** Torture and Rend the World are not offered once a Fight ACTION has begun (`act.fightWeapons` not empty), except to a model that takes one Fight ACTION per weapon (`annihilator`, `armMelee`). One helper used by both lines, the Torture line in the list of specials (~398) and `canRend`.
2. **A:** the helper also asks for `!act.shotNonAssault`.
3. **B instead of 2:** a new flag `act.stoodIn` in `GameState.kt`, set by Torture and Rend beside `act.fought`; `openGuns` tests `act.charged || (act.fought && !act.stoodIn)`; `canRend` drops its `!act.shotNonAssault`. A Fight then stays closed after a Torture, a Shoot stays open.
4. **Tests** in `CourtTest`, citing Court p.9 and Rulebook p.17. Both: no Torture after the first of two blows. A: after an Arquebus shot no Torture is offered; after a Torture, hit or miss, no Arquebus Shoot; an ASSAULT weapon may Shoot before and after. B: the Arquebus may Shoot before and after a Torture, and no Fight follows it.
5. **AI.** Nothing to tune: it picks from `legalActions`.

## Execution log
APP-287:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|

RULES-40:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
