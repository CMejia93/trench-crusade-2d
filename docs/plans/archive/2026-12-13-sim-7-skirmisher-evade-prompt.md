# SIM-7: let a human player decide SKIRMISHER evades (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lanes: SIM (session prompt) + APP (screen).
Per 01: "If a rule needs a screen for a human player's choice, tell me before building it": **screen approved by Christian 2026-12-13.**

## Rule (Keywords Glossary, SKIRMISHER; `docs/rules-audit-v1.1.md`)
A model with SKIRMISHER that is chosen as a charge target may evade before the charge move, if no enemy is within 1": roll a D3, move that
many inches, finish more than 1" from every enemy. If that leaves another model in the way, the charger must charge that one instead.

## Today
- Simulated (`SkirmisherTest`); the engine decides for both sides via `BloodChooser.evade(g, target, charger): Boolean` and
  `evadeTo(g, target, charger, options): Pos` (`GameState.kt:223-225`), with `autoEvade` / `autoEvadeCell` (evade a stronger fighter when it
  lowers the charger's chance by 15 points or more; stay on a scoring objective; compares the farthest and the farthest-beside-a-friend cells).
- `InteractiveSession` overrides several chooser hooks with prompts (Blessing, Black Heart, Scourge…), not these two.

## Design
1. **Session prompts** (same pattern as `ScourgeChoice`):
   - `Prompt.EvadeChoice(target, charger, odds: Pair<Double, Double> /* charger's chance if you stay / if you evade */, suggested: Boolean)`
     → Boolean. Asked only when the target is the human's and the evade is legal.
   - `Prompt.EvadeWhere(target, rolled: Int, options: List<Pos>, suggested: Pos)` → Pos. Asked after the D3 is rolled (the roll comes
     first, so the player picks among cells actually reachable).
   - Option **Options > In a match > "Ask me about Skirmisher evades"** (on by default); off = today's automatic choice. Same as
     `blessingPrompts`.
   - Recorded as `Step`s so Undo and Restart replay them.
2. **Screen (app):** the charge is paused with the charger's path drawn. A bottom card: "<Azeb> can evade (Skirmisher). Charger's chance:
   62% if you stay · 31% if you evade." Buttons **Evade** / **Stay** (the suggested one highlighted). After Evade: the D3 result, the reachable
   cells tinted, tap one (the suggested cell preselected; a second tap or ✔ confirms). If a model ends up in the way, the card says the charge
   now goes to that model.
3. **AI unchanged**; the odds shown come from `GameState.evadeOdds`, the same numbers the AI uses.

## Tests
- `SkirmisherPromptTest`: with prompts on, a human Azeb charged by the AI gets `EvadeChoice`; Stay → no move; Evade → `EvadeWhere` with only
  legal cells (all > 1" from enemies, D3 inches); the chosen cell is used; an interposed model becomes the charge target; Undo replays the
  same choice; prompts off → identical to today's automatic play (seeded comparison).
- PC app compile; phone check.

## Size
Session 0.5 day; screen 0.5 day. `[THREAD]`.

## Proposed backlog change
- **SIM-7** [THREAD] (screen approved 2026-12-13): `EvadeChoice` / `EvadeWhere` prompts with the charger's chance both ways,
  Options switch, recorded for Undo: `docs/plans/archive/2026-12-13-sim-7-skirmisher-evade-prompt.md`.

## Outcome (2026-12-13)
- **Intent:** when the AI charges one of your SKIRMISHER models, you decide whether it evades and where, seeing the charger's chance both ways.
- **Applied solution:** the session's chooser overrides `evade` / `evadeTo`: `Prompt.EvadeChoice(target, charger, stay, evade, suggested)` (Evade / Stay card, the suggested one highlighted; chances from `chargeChance` and `chanceAfterEvade`, the AI's own numbers) and, after the D3, `Prompt.EvadeWhere(target, charger, rolled, options, suggested)` (the cells tinted on the map, the suggested one picked out; tap one or "Use the suggested cell"). Options > "Ask me about Skirmisher evades" (on by default; off = the automatic choice). Answers are ordinary prompt steps, so Undo and Restart replay them. Tests: `SkirmisherPromptTest`. Commit: 06219a7.
- **Differences from the plan:** the D3 shown is worked out from the farthest offered cell; the charger's path is not drawn on the map while the card is up.
- **Left out (06 findings):** draw the charge path during the evade card.
- **Phone test:** SIM-7 in 07.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
