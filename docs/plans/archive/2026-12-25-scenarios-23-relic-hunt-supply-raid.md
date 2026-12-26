# SCENARIOS-23: III Relic Hunt and VII Supply Raid (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers, readings and the split with the maps and campaign plans: `2026-12-25-scenarios-22-scenario-rules-hunt-for-heroes-high-ground.md`.

**Lane, model, size:** [THREAD] [Opus]. 2.5-3.5 h active in three parts.
**Order:** ⛓ waits for SCENARIOS-22 part 1 (it adds to `ScenarioRules`, `SceneState` and the AI goals).
**Collisions checked (75af02ec):** SCENARIOS-22: same files, locked. SCENARIOS-20/21 and BUILD-1: as in SCENARIOS-22.

## Part 1: reinforcements and scenario ACTIONS (about 1-1.5 h)
1. `ScenarioRules.deployCap`: III: 6 for each side, a base of 40mm or more counting as 2 (p.81). VII: defender 6, attacker 6 + D3, every base counting as 1 (p.90). The player chooses who is held back by deploying the others; the AI holds back its slowest melee models.
2. Models held back get a flag of their own, `awaiting`. Do not use `reserve`: that is Secret Paths, which can be Activated from off the table. They cannot be Activated and are on no list of targets.
3. Start of each Turn (p.81, p.90): roll-off; the winner rolls a D3, the number each side may bring. Sides alternate from the winner, touching the battlefield edge, wholly in their zone, more than 8" from every enemy. It is compulsory while there is room. The edge is `fieldLeft`/`fieldRight`, inside the rim.
4. `checkElimination`: with these rules a side with nobody on the table loses only after the start-of-Turn reinforcements. In VII, awaiting models count as standing in Morale Checks (our reading; note it in the audit).
5. `Action.Task(id, target, at, weapon)`: a new ACTION for what a scenario adds. Compiler errors in each `when` show where it is handled (legal actions, preview and odds, AI, protocol, app buttons). One of each id per Activation, like any ACTION.
6. Attacker and defender (p.89): more models in the warband attacks; on a tie, a roll-off and the winner chooses. `SceneState.attacker`, shown in the brief and the match header.

## Part 2: III Relic Hunt (about 45 min)
- Six reliquary markers; 1 and 2 leave at the end of Turn 1, 3 and 4 at the end of Turn 2.
- Claim Reliquary: within 1", a Success Roll that is not Risky; once claimed, closed to both sides until the next Turn.
- Turns 1-3: 1 VP for each claimed, 4 at most a Turn. Turn 4: 2 VP each, no limit. No Morale Checks, no fleeing.
- Deeds: Blood Sacrifice, Implacable Control, Protect the Relic, Relic Hunter, Resist and Bite.

## Part 3: VII Supply Raid (about 1 h)
- The sides place six caches in turn, the defender first: more than 6" from every table edge and other marker, more than 1" from Impassable terrain, one at most in the defender's zone, none within 12" of the attacker's. Tap to place, with the legal cells lit; the AI defender spreads them behind cover, the AI attacker puts them near its own side.
- A cache is destroyed by a hit from a HEAVY Ranged Attack or any Melee Attack (`Task` with the weapon): range, sight and cover as for a small target; no Injury Roll.
- At the end: attacker 1 VP for each cache destroyed, defender 2 VP for each left, both 1 VP for each enemy Out of Action.
- Deeds: Daring Raid and Rampage (attacker), Save the Supplies! and Stop Them! (defender), Hold Your Ground.

## App
Marker tokens in 2D and 3D (reliquary with its number, cache), the ACTION buttons with their odds, a "waiting" count by each warband, reinforcement placement on the deployment screen's controls. All text in both languages.

## Tests
`ReinforcementsTest` (caps, the 40mm rule, 8" and edge, compulsory, no early loss) and one test for each rule of III and VII, with pages. Slow whole-game classes over both. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): in III hold back models, bring them on, claim a reliquary; in VII place caches and destroy one by shooting and one in melee.

## Amendment (2026-12-25, code)
Part 1 step 5: no new `Action.Task`. A scenario ACTION is an `Action.Cast` with an id of its own and the marker (and weapon) in `cmd`. The app's buttons and target list, the odds, the line and the replay carry such an ACTION already, so each needed a line or none; a new type would have needed all of them again. Finding SCENARIOS-30 tells the later plans.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-25T18:47:00-05:00 | 2026-12-25T23:40:00-05:00 | 4h 53m (2h 31m active) | PR 258: aabc0a66, a341aeaa | done, amended (part 1 step 5), all three parts |

## Outcome (2026-12-25)
- **Intent:** III Relic Hunt and VII Supply Raid, and with them reinforcements, attacker and defender, and markers that models act on, which later scenarios use.
- **Applied solution** (PR 258: aabc0a66, a341aeaa):
  - `sim/Reinforcements.kt`: roles, the deployment limit (`ScenarioRules.deployCap`, `ModelState.awaiting`), the arrivals at the start of each Turn, and the loss of a side with nobody on the table after them. `Deployment.run` and `Simulator.newGame` both use it.
  - `sim/ScenarioTasks.kt`: `SceneMarker` (Reliquaries, caches), claiming, attacking a cache with the odds of any attack, the Victory Points, the deeds, and what the AI wants of them.
  - III on Cinder Shelf and Gallows Redoubt, VII on Shattered Abbey and Barracks Row; III refuses a table with terrain on a Reliquary's place.
  - App: markers in 2D and 3D (numbered, in the colour of the side that has claimed them), the ACTIONS with their odds, ⚔ or 🛡 and "6+2" models on the scoreboard, the places left or reinforcements over the row of models to deploy. Protocol 15; matches saved with 14 still open.
  - Tests: `ReinforcementsTest`, `RelicAndRaidTest` (one per rule, with its page), whole games of both in `ScenarioTest` (slow) and over the line in `LoopbackMatchTest` (slow), `HudLayoutTest`.
- **Differences from the plan:** the amendment above. A player over the limit is also asked how many places to keep for models that deploy last.
- **Left out:** SIM-61 (finding), a smarter AI in both. Victory or Death is BUILD-1's.
- **Phone test:** smoke check, step 2.
