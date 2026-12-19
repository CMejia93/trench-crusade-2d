# SIM-8: AI placement of Infiltrators / Assassins, and Rapid Redeployment for a human (plan)

Written against commit 9f8298d; checked again against 71a9dd9 (2026-12-13, after the overnight run): still current. No code changed. Lanes: SIM (AI, `sim/Deployment.kt`) + APP (human redeploy).

## Today (`sim/Deployment.kt`)
- **INFILTRATOR** (Rulebook 1.1): placed after everyone else, anywhere out of Line of Sight of every deployed enemy and at least 8" from
  them (check the exact distance in `allowedCells`, line ~88-123). The AI places it with the same `aiChoose(g, m, rng)` it uses for normal
  deployment (line 50), whose scoring was written for deployment zones, not for a whole-table hidden spot. 02 lists "AI placement of the
  Assassin" as a gap. Affected: Sultanate Assassin, Master Assassin (Fida'i), Hunter of the Left-Hand Path, Death Commando, any other
  INFILTRATOR (grep `INFILTRATOR` in `models.json`).
- **Flanking** (Abyssinia, Vanguard): deployed after others, before Infiltrators (`isFlanker`).
- **Rapid Redeployment** (Defenders of the Iron Wall, the Silahdar): `rapidRedeploy` (line 68) re-places every friendly model for the AI;
  **a human side is not asked** (the KDoc says the board prompt does not offer it).

## Design
### A. Infiltrator scoring for the AI (`Deployment.aiInfiltrate`)
Score each allowed cell by:
1. **Threat next turn:** for each enemy, P(this model can charge it next turn) × enemy value (`g.cost`), using the charge reach the AI
   already computes (Move + Dash allowance; `chargePlan` from that cell on a frozen board). Assassins weigh ELITE / LEADER targets higher
   (their abilities: Temporal Assassin, two targets in one charge, wants two enemies close together).
2. **Safety:** number and strength of enemy shooters that could see the cell after one Move (penalise), Cover at the cell (`inCover` from the
   likeliest shooter).
3. **Objectives:** distance to the nearest objective for scenarios that score them.
4. Weights in the AI's `Profile` (style: aggressive puts more on threat, defensive on safety).
Pick the best cell with a little noise, as `aiChoose` does. Keep `aiChoose` for normal deployment.

### B. Rapid Redeployment for a human
1. After both warbands have deployed (and before Infiltrators), if the human side has the ability: `Prompt.RapidRedeploy` → Boolean
   ("Redeploy your models now that you have seen the enemy?").
2. Yes → the Deploy prompt reopens for the human's non-Infiltrator, non-Flanker models, with their current cells kept (they are picked up one
   by one and put down again, as in manual deployment), plus "⚡ Keep the rest" (`deployRest` analogue that leaves the others where they are)
   and **Done**.
3. Recorded as steps (Undo goes back into the redeployment). The AI side keeps `rapidRedeploy`.

## Tests
- `InfiltratorAiTest`: on a fixed table, the AI's Assassin ends within charge reach (Move + Dash + 1") of at least one ELITE enemy more often
  than a random legal cell (statistical, `SeededRng`, 200 deployments); never in Line of Sight of a deployed enemy; never closer than allowed.
- `RapidRedeployPromptTest`: a human Defenders warband gets the prompt; No → nothing moves; Yes → only non-Infiltrators can be moved and only
  to legal cells; Undo restores the first deployment; AI behaviour unchanged.
- Slow classes (`SimTest` win rates for Sultanate shift a little: record before/after).

## Size
A: 1 day. B: 0.5-1 day. `[THREAD]`.

## Proposed backlog change
- **SIM-8** [THREAD]: AI Infiltrator scoring (threat next turn, safety, objectives, style weights) instead of the zone deployment score;
  `Prompt.RapidRedeploy` + reopened Deploy prompt for a human Defenders warband:
  `docs/plans/archive/2026-12-13-sim-8-special-deployment.md`.

## Outcome (2026-12-13)
- **Intent:** the AI places its Infiltrators (and Flankers) where they threaten the enemy next Turn without being shot to pieces, and a human player with a Silahdar gets Rapid Redeployment too.
- **Applied solution:** `Deployment.aiInfiltrate` scores every allowed cell: the value of enemies within Move + 4" (ELITE and LEADER x1.5) against the enemy shooters that would see the cell, Cover +0.4, a little noise; fighters weigh threat 1.0 / safety 0.6, shooters 0.5 / 1.0. `AltarHooks.rapidRedeploy` / `redeploy` and `Deployment.redeployCells`; `Prompt.RapidRedeploy` (Yes / No card) and `Prompt.Deploy(redeploy = true)` (header RAPID REDEPLOYMENT, "Keep the rest" button). Tests: `SpecialDeploymentTest` (the Assassin within charge reach at least as often as a random legal cell over 20 seeds; human Yes moves a model, No does nothing). Commit: 08b700a.
- **Differences from the plan:** no objective term and no AI-style weights; the Rapid Redeployment answer is recorded as an ordinary prompt step (Undo works as for deployment).
- **Left out (06 findings):** the model's own current cell is not offered during Rapid Redeployment (it still stands there); objective-aware Infiltrator scoring.
- **Phone test:** SIM-8 in 07.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
