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

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
