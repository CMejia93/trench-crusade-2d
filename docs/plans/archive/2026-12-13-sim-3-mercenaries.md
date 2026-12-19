# SIM-3: simulate the Mercenaries still marked "not simulated" (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM. Source: `docs/mercenaries-audit-v1.1.md`, rule texts in
`rule-info.json` (Mercenaries compendium V1.1, p.6-7 and the Mamluk Faris entry). Patterns as in `2026-12-13-sim-2-trench-pilgrims.md`.

## The rules
| Rule | Model | Summary | How | Prompt? | Est. |
|---|---|---|---|---|---|
| Dignified Conduct | Witchburner | no Dash; does not halve Movement when standing up; never makes a forced move | three flags: drop Dash from `legalActions`; skip the stand-up halving; every forced-move entry point (Loudspeakers, Puppet Master, Blow Back, Choking Gas, pushes) checks `canBeForced(m)` | — | 2 h |
| Divine Judgement ACTION | Witchburner | Ranged Attack 18", FIRE, IGNORE COVER, IGNORE LONG RANGE, **no Line of Sight needed**; Out of Action → Down | P1-style ACTION making an attack (`castAttack` pattern, as Hellfire Spit); a target list ignoring LoS within 18"; result mapping in the Injury step | target pick (existing attack-card UI) | 4 h |
| Elitist | Witchburner | non-ELITE enemies cannot free-strike it when it retreats; may Move or Charge while within 1" only of non-ELITE enemies | free-strike filter; `legalActions` engagement exception | — | 2 h |
| Found Guilty | Witchburner | after a Gavel or Divine Judgement Injury Roll against a Fallen Warband model, +1 BLOOD MARKER even on No Effect | post-injury hook; "Fallen Warband" = Court, Heretic Legions, Naval Raiders, Black Grail (check the Mercenaries/ Rulebook definition) | — | 1 h |
| Ammunition Sacrament ACTION | Ammo Monk | Risky roll: a friend within 1" in LoS gets one Sacrament until the end of its next Activation: IGNORE COVER + IGNORE LONG RANGE / BLAST 2" + SHRAPNEL on plain guns / +1 INJURY DICE | P1 + a timed buff on `ModelState` (expires at the end of the target's next Activation); attack context reads it | choose the friend and the Sacrament (one prompt with three buttons; AI: by expected value) | 1 d |
| Faithful Followers | Ammo Monk | see the section below (decided: simulate it) | **largest change: two models active at once** | the side panel shows both, with a switch between them | 2 d |
| Automaton Destrier | Mamluk Faris | when the scenario allows Infiltrator deployment: after them, deploy within 1" of any table edge and > 8" from enemies | `Deployment.allowedCells` branch after Infiltrators (pairs with SIM-8's AI scoring) | — (normal manual deploy, its own cells) | 3 h |
| Sworn Brethren | Mamluk Faris | when recruited, may form a FIRETEAM with 1 other ELITE model, beyond the warband's other Fireteams; with a New Antioch model only that model can use Concentrated Attack | roster: a `fireteam` pairing on the roster (the Builder already models New Antioch Fireteams? check `Roster.kt` FIRETEAM); play: Concentrated Attack rule (`GameAttacks` FIRETEAM) reads the pairing | Builder: pick the partner | 4 h |

## Batches
1. Witchburner (Dignified Conduct, Elitist, Found Guilty, Divine Judgement). 1 day.
2. Mamluk Faris (Automaton Destrier, Sworn Brethren). ½-1 day.
3. Ammo Monk Ammunition Sacrament. 1 day.
4. Ammo Monk Faithful Followers (paired Activation). 2 days. **Decided 2026-12-13: simulate it** (section below).

## Faithful Followers in detail (decided 2026-12-13)
Rule as Christian summarised it (Mercenaries p.7; **check the wording against `rules/Mercenaries-Compendium.md` before coding**, the V1.1
book is the source of truth):
- **Trigger:** when you Activate a friendly model within 1" of the Ammo Monk, you may Activate the Monk at the same time, if the Monk has not
  Activated this Turn.
- **Order:** the two take their ACTIONS in any order, switching back and forth freely.
- **Ending:** if one Activation ends early (a failed Risky roll, e.g. the Monk's Ammunition Sacrament), the other is unaffected and finishes.
- **Activation count:** it uses **two** Activations in one go, so the opponent may end the Turn with several Activations in a row
  (the existing "the side with models left keeps activating" logic in `GameTurns` must count the Monk as activated).

Engine design:
1. `ActivationState` gains `partner: ModelState?` with its own flags (moved, dashed, shot, fought, ACTIONS used, `ended`). Today's single
   `act` becomes "the activation of model X"; a pair is two of them sharing one turn slot.
2. `Prompt.PickModel` → after choosing a model within 1" of an un-activated Monk (or the Monk next to a friend): `Prompt.FaithfulFollowers
   (model, monk)` → Boolean ("Activate the Ammo Monk too?"). Also offered when the Monk itself is chosen and a friend is within 1".
3. `Prompt.PickAction` lists **the actions of both models**, grouped by model, with the active one selected; a "switch to the Monk / to
   <friend>" control; **End** ends only the selected model. The pair is over when both have ended.
4. Effects that end "the Activation" (Risky failure, Overcharge, Time Slip…) end only the model's own half.
5. Ammunition Sacrament given to the partner applies at once ("until the end of its next Activation" counts the current one as that
   Activation if it is still running: **[check]** the Sacrament wording; the Takeaways read it as usable immediately).
6. **AI:** activates the Monk with a partner when it has a shooter within 1" that benefits; plans Sacrament first, then the partner's Shoot.
7. **Undo:** each half's actions are steps in one list; undoing past the Faithful Followers answer returns to `PickModel`.
8. **App:** the side panel / HUD unit panel shows both models (two tabs or a switch), the map rings both.

## Tests
`MercenariesSimTest` per batch, rules cited (Mercenaries p.6-7): Divine Judgement hits a target out of LoS within 18" and never takes it Out;
a forced move never moves a Witchburner; Sacrament buff lasts exactly until the end of the target's next Activation; paired Activation:
both act in any interleaving, either can end first without ending the other, a failed Sacrament roll leaves the partner active, the turn
counts two Activations (the opponent then activates twice in a row at the end); Undo across a paired Activation. Quick suite, slow classes, `WarbandRulesTest` with flags removed.

## Size
About 5 days with Faithful Followers. `[THREAD]`.

## Proposed backlog change
- **SIM-3** [THREAD]: four batches (Witchburner, Mamluk Faris, Sacrament, then Faithful Followers, decided 2026-12-13: two models active
  at once, any order, either ending independently, counts as two Activations): `docs/plans/archive/2026-12-13-sim-3-mercenaries.md`.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log (SIM-3)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T03:46:26-05:00 | 2026-12-15T04:17:09-05:00 | 31m | 162545b | done |

Started 2026-12-15T03:46:26-05:00 · Resolved 2026-12-15T04:17:09-05:00 · Elapsed 31m · Active 31m

## Outcome (2026-12-15): SIM-3
- **Intent:** the player can use Faithful Followers, not only the engine.
- **Applied solution (162545b):** when you Activate a model within 1" of an Ammo Monk that has not been Activated, the app asks whether to Activate both; a Switch button changes between the two, and both are marked on the map.
- **Tests:** `FaithfulFollowersPromptTest`; full run with SIM-15: 1621 tests, 0 failed.
- **Choices made while Christian was away:** the switch is a button of its own, not a line among the ACTIONs, because switching is not an ACTION.
- **Left out:** nothing. **Phone test:** none.
