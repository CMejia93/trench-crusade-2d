# SIM-3: simulate the Mercenaries still marked "not simulated" (plan)

Written against commit 9f8298d (PC offline on 2026-12-13). No code changed. Lane: SIM. Source: `docs/mercenaries-audit-v1.1.md`, rule texts in
`rule-info.json` (Mercenaries compendium V1.1, p.6-7 and the Mamluk Faris entry). Patterns as in `2026-12-13-sim-2-trench-pilgrims.md`.

## The rules
| Rule | Model | Summary | How | Prompt? | Est. |
|---|---|---|---|---|---|
| Dignified Conduct | Witchburner | no Dash; does not halve Movement when standing up; never makes a forced move | three flags: drop Dash from `legalActions`; skip the stand-up halving; every forced-move entry point (Loudspeakers, Puppet Master, Blow Back, Choking Gas, pushes) checks `canBeForced(m)` | — | 2 h |
| Divine Judgement ACTION | Witchburner | Ranged Attack 18", FIRE, IGNORE COVER, IGNORE LONG RANGE, **no Line of Sight needed**; Out of Action → Down | P1-style ACTION making an attack (`castAttack` pattern, as Hellfire Spit); a target list ignoring LoS within 18"; result mapping in the Injury step | target pick (existing attack-card UI) | 4 h |
| Elitist | Witchburner | non-ELITE enemies cannot free-strike it when it retreats; may Move or Charge while within 1" only of non-ELITE enemies | free-strike filter; `legalActions` engagement exception | — | 2 h |
| Found Guilty | Witchburner | after a Gavel or Divine Judgement Injury Roll against a Fallen Warband model, +1 BLOOD MARKER even on No Effect | post-injury hook; "Fallen Warband" = Court, Heretic Legions, Naval Raiders, Black Grail (check the Mercenaries/ Rulebook definition) | — | 1 h |
| Ammunition Sacrament ACTION | Ammo Monk | Risky roll: a friend within 1" in LoS gets one Sacrament until the end of its next Activation: IGNORE COVER + IGNORE LONG RANGE / BLAST 2" + SHRAPNEL on plain guns / +1 INJURY DICE | P1 + a timed buff on `ModelState` (expires at the end of the target's next Activation); attack context reads it | choose the friend and the Sacrament (one prompt with three buttons; AI: by expected value) | 1 d |
| Faithful Followers | Ammo Monk | Activating a model within 1" of the Monk can Activate the Monk too; the two act in any order, one ending does not end the other | **largest change: two models active at once.** Activation becomes a pair: `act.pair`, the action prompt lists both models' actions, End per model. Touches `InteractiveSession`, the AI's activation loop, Undo | the side panel shows both, with a switch between them | 2 d |
| Automaton Destrier | Mamluk Faris | when the scenario allows Infiltrator deployment: after them, deploy within 1" of any table edge and > 8" from enemies | `Deployment.allowedCells` branch after Infiltrators (pairs with SIM-8's AI scoring) | — (normal manual deploy, its own cells) | 3 h |
| Sworn Brethren | Mamluk Faris | when recruited, may form a FIRETEAM with 1 other ELITE model, beyond the warband's other Fireteams; with a New Antioch model only that model can use Concentrated Attack | roster: a `fireteam` pairing on the roster (the Builder already models New Antioch Fireteams? check `Roster.kt` FIRETEAM); play: Concentrated Attack rule (`GameAttacks` FIRETEAM) reads the pairing | Builder: pick the partner | 4 h |

## Batches
1. Witchburner (Dignified Conduct, Elitist, Found Guilty, Divine Judgement). 1 day.
2. Mamluk Faris (Automaton Destrier, Sworn Brethren). ½-1 day.
3. Ammo Monk Ammunition Sacrament. 1 day.
4. Ammo Monk Faithful Followers (paired Activation). 2 days; **[decide]** worth it for one Mercenary, or keep it "not simulated".

## Tests
`MercenariesSimTest` per batch, rules cited (Mercenaries p.6-7): Divine Judgement hits a target out of LoS within 18" and never takes it Out;
a forced move never moves a Witchburner; Sacrament buff lasts exactly until the end of the target's next Activation; paired Activation:
both act, either can end first; Undo across a paired Activation. Quick suite, slow classes, `WarbandRulesTest` with flags removed.

## Size
3-5 days depending on Faithful Followers. `[THREAD]`.

## Proposed backlog change
- **SIM-3** [THREAD]: four batches (Witchburner, Mamluk Faris, Sacrament, Faithful Followers last and only if wanted: it needs two models
  active at once): `docs/plans/2026-12-13-sim-3-mercenaries.md`.
