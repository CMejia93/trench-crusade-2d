# SIM-4: simulate the Cavalcade of the Tenth Plague rules (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lane: SIM. Source: Trench Pilgrims p.14, `faction-rules.json`
`variants.cavalcade`, `Variants.kt` (`notSimulated`). Patterns as in `2026-12-13-sim-2-trench-pilgrims.md`.

| Rule | Summary | How | Prompt? | Est. |
|---|---|---|---|---|
| Day of His Wrath ACTION | War Prophet (replaces Laying on of Hands): Risky roll; Success: IGNORE ARMOUR Injury Roll on 1 enemy within 3"; Critical: +1 INJURY DICE too | P1 ACTION; an Injury Roll without an attack roll (`samaelOdds`-style direct injury, as Light of Samael); preview chance = P(Success) × injury odds | target pick (existing list) | 3 h |
| Favour of the Lord | at the start of each Turn, may place 1 BLESSING MARKER next to a model of this warband | Turn-start hook in `GameTurns`; AI: the model most likely to need a reroll (ELITE first, nearest the enemy) | yes: "Favour of the Lord: pick a model" at the start of each Turn (default the AI's pick, one tap) | 3 h |
| Hyssop Weave: Purifying Rite ACTION | a model with the Weave and BLESSING MARKERS moves 1 marker to another PILGRIM within 6" in LoS | ACTION without a roll; marker transfer | target pick | 2 h |
| Sacrificial Lamb: Warded by Blood | when deployed, may sacrifice it: ignore the first BLOOD MARKER placed on the model | flag set at deployment; first-marker filter in the marker-placing helper | "Use the Sacrificial Lamb?" when the model is deployed (AI: always) **Decided 2026-12-13: always on, no prompt** (the choice has no downside in a single game) | 1 h |
| Blood of the Lamb: Castigator extra Battle Scar | campaign rule | out of scope (campaign group, see `2026-12-13-build-1-campaign-costs.md`); keep its text, drop it from `notSimulated` once the rest is in | — | — |

Depends on: Laying on of Hands from SIM-2 (Day of His Wrath replaces it: the War Prophet's ACTION list must swap by variant, as `Variants`
already swaps abilities with `grants`).

## Tests
`CavalcadeTest`: Day of His Wrath: Success → IGNORE ARMOUR injury on the chosen enemy within 3"; Critical adds +1 INJURY DICE; Failure ends
the Activation (Risky). Favour of the Lord places exactly one marker per Turn. Purifying Rite moves one marker. Warded by Blood ignores only
the first marker. Remove the variant's `notSimulated` entries except the campaign one; `WarbandRulesTest`, quick suite, slow classes.

## Size
About 1 day. `[THREAD]` (two small prompts).

## Proposed backlog change
- **SIM-4** [THREAD] (after SIM-2's Laying on of Hands): Day of His Wrath, Favour of the Lord (turn-start prompt), Purifying Rite, Warded by
  Blood (always on, decided 2026-12-13); Battle Scar stays campaign: `docs/plans/archive/2026-12-13-sim-4-cavalcade.md`.

## Outcome (2026-12-13)
- **SIM-4.** Intent: the Cavalcade of the Tenth Plague plays its own rules. Applied: Day of His Wrath, Favour of the Lord (a turn-start card), Purifying Rite and Warded by Blood (always on); Blood of the Lamb stays campaign. Commits: a7bf7ae. Left out: nothing. Phone test: SIM-4.
Run in the PLAN-CHAIN thread; details in fixed-bugs.md (these items closed before the 08 rule existed).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
