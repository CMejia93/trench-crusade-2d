# RULES-40, APP-287: Torture and Shoot in one Activation, and saying why a model cannot Shoot (plan)

Written against fbdd62ba (planning conversation, 2026-12-30). Read in the code, not run. No code changed.

| Item | Model | Active | What |
|---|---|---|---|
| RULES-40 | [Sonnet] | 20-35 min | Torture and Rend the World take the place of the Fight ACTION only: a Shoot stays open before and after |
| APP-287 | [Sonnet] | 40-60 min | A model that cannot Shoot because it Fought or Charged says so: on a dimmed button, and when its Activation ends |

**Order:** RULES-40 first, then APP-287 (both change `openGuns`); one thread can run both.
**Collisions checked (fbdd62ba):** MOVE-28: `openActions` (charge lines), `HudActionBar.kt`, `HudTargets.kt` and `PROTOCOL`, other lines; ordered, these two first; APP-287 and MOVE-28 each raise `PROTOCOL` by one. APP-270 (finding): Commands, none. RULES-38, MOVE-25 (findings): none. APP-146, APP-36, APP-103: none. Open PRs 146 and 147: leftovers of finished items.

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

**The reading (Christian, 2026-12-30):** a unit can Torture and Shoot in the same Activation if its action economy allows both, because Torture is a separate ACTION taken instead of a Fight ACTION. So it uses up the Fight, and it is not a Fight for the Shoot limit. Rend the World (Court p.38) has the same words, so the planner gives it the same reading; Christian was not asked about it.

**Verdict: a rules bug.** After the Torture, the Move and the Dash, the Arquebus should have been able to Shoot. RULES-40 fixes it. The end with no reason given stays true after a real Fight or Charge: APP-287.

## RULES-40: Torture leaves the Shoot open
Files: `GameState.kt`, `GameTurns.kt`, `GameSpecials.kt`, `GameBattery.kt`, `CourtTest.kt`, `WrathTest.kt`.
1. **State.** `act.stoodIn` in `GameState.kt`, beside `fought`: the Fight ACTION was given up for another ACTION. `"torture"` in `doSpecial` and `rendTheWorld` set it beside `act.fought = true`, which stays: no Fight follows, and neither is taken twice.
2. **One helper**, `GameState.foughtForShoot()`: `act.fightWeapons.isNotEmpty() || (act.fought && !act.stoodIn)`. `openGuns` tests `(act.charged || foughtForShoot()) && !isAssault(w)`; `batteryGuns` uses it in place of `act.fought`. The first half also closes a gap read in the code: after the first of two blows, with its enemy gone, `act.fought` is still false and a gun without ASSAULT is offered.
3. **A Shoot first.** Torture is already offered after an Arquebus shot: keep it. `canRend` drops its `!act.shotNonAssault`.
4. **A Fight first.** Neither is offered once a Fight ACTION has begun (`act.fightWeapons` not empty), except to a model that takes one Fight ACTION per weapon (`annihilator`, `armMelee`): today Torture and Rend are still offered after the first of two blows.
5. **Unchanged:** a Charge still closes the Shoot without ASSAULT, with a Torture after it or not; after a Torture and an Arquebus shot no Charge and no Fight.
6. **Tests**, citing Court p.9, p.38 and Rulebook p.17. `CourtTest`: a Yoke Fiend with a Torture Instrument and an Arquebus tortures, hit and miss, moves, dashes, and the Arquebus Shoot is legal (Christian's case; fails before the fix); it shoots, then tortures; no Fight after a Torture; no Torture after the first of two blows; no Arquebus after that blow when its enemy is gone; Charge, Torture, no Arquebus. `WrathTest`: Rend before and after a Shoot without ASSAULT.
7. **AI.** It picks from `legalActions`: nothing to tune. Run `CourtSpellAiTest` with the rest.

## APP-287: say why it cannot Shoot
Files: `GameTurns.kt`, `ActivationEnd.kt`, `InteractiveSession.kt`, `net/Protocol.kt`, `HudActionBar.kt`, `HudTargets.kt`, `GameScreen.kt`, `en.json`, `es.json`.
1. **Engine.** `GameState.shotsLost(): Map<Int, WeaponDef>` beside `chargeBlocks`: each enemy, not `hidden`, that the active model could Shoot now but for `(act.charged || foughtForShoot()) && !isAssault(w)`, with the first such weapon. Same range, sight and engaged tests as the Shoot lines of `openActions`: share them, do not copy them (`openGuns` gets a parameter that skips that one test). Empty when engaged, in a Command, after a Shoot, and when `act.ended`.
2. **At the end.** In `settleEnd`, NO_ACTIONS_LEFT with no Slothful detail and `shotsLost` not empty: record the weapon's id as the detail behind a constant prefix (`ActivationEnd.NO_SHOT`). `message` turns it into "{name} has no ACTIONS left: after a Charge or a Fight it cannot Shoot its {weapon}, which has no ASSAULT". It must read the state before the Activation is cleared (`endActivation`, line 382). Slothful wins over it.
3. **Button.** `PickAction.blockedShots: Map<Int, String>` (model id to the reason), built beside `blockedCharges`; `PROTOCOL` up by one, and a match saved with the number before still opens. In `barButtons`, with no attacks and no `ranges` but some `blockedShots`: the Attacks button with the Shoot icon, `dim = true`; a tap calls `refuse` with the nearest enemy's reason, as `whyNoCharge` does. `whyNotTarget` gives it for a tapped enemy when `t.kind` is ATTACKS.
4. **Texts**, en and es, short for the top row: "Fought or Charged: only an ASSAULT weapon can Shoot now".
5. **Tests.** `ActivationEndTest`: a Yoke Fiend with an Arquebus fights, its enemy goes Out of Action, it moves and dashes with another enemy in sight within 18": the end is NO_ACTIONS_LEFT with the new detail; the same with no enemy in reach: no detail; Slothful unchanged. A new `ShotsLostTest`: after a Fight, after a Charge, none after a Torture alone, none with an ASSAULT weapon, none for a `hidden` enemy. `HudLayoutTest`: the dimmed button. `TargetRowTest`: its tap writes the reason.
6. **07:** smoke step 8 adds: after a Fight, with a gun without ASSAULT and an enemy in reach, the dimmed button says why.

## Amendment (2026-12-30, RULES-40)
No session had started, so the text above was corrected in place. The first version recommended the opposite reading (Torture counts as the Fight ACTION for the Shoot limit) behind a gate. Christian chose this one: the gate is gone, RULES-40 goes first, and APP-287 no longer warns before a Torture.

## Execution log
RULES-40:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T11:05:54-05:00 | 2026-12-30T11:10:41-05:00 | 5m | f85b8737 | done; stale check: small drift |

Started 11:05 · Resolved 11:10 · Elapsed 5m · Active 5m

APP-287:

| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-30T11:10:41-05:00 | 2026-12-30T11:25:00-05:00 | 14m | 9bdb303f | done |

Started 11:10 · Resolved 11:25 · Elapsed 14m · Active 14m

## Outcome (2026-12-30)
**RULES-40** (f85b8737). Intent: a Torture or Rend the World takes the place of the Fight only. Applied as planned: `act.stoodIn`, `foughtForShoot()`, `fightBegun(m)`; tests in `CourtTest` and `WrathTest` (Court p.9, p.38, Rulebook p.17). Differences: none. Left out: nothing. Phone test: none.
**APP-287** (9bdb303f). Intent: a model that cannot Shoot after a Fight or Charge says why. Applied: `shotsLost`, a dimmed Attacks button, the reason on a tapped enemy and at the end of the Activation; `PROTOCOL` 40. Differences: the end detail holds the weapon name, not its id, like RELOAD; an enemy an ASSAULT weapon still reaches is not listed. Tests: `ShotsLostTest`, `ActivationEndTest`, `HudLayoutTest`, `TargetRowTest`. Left out: nothing. Phone test: none (smoke step 8).
