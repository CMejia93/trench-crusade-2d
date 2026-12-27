# SCENARIOS-26: VI Dragon Hunt (plan)

Written against 75af02ec (main, 2026-12-25). No code changed. Numbers and readings: the SCENARIOS-22 plan.

**Lane, model, size:** [THREAD] [Opus]. 4-6 h active in four parts: the largest of the seven.
**Order:** ⛓ waits for SCENARIOS-24 part 1 (`endRoll`). SCENARIOS-27 and 28 do not wait for it.
**Collisions checked (75af02ec):** APP-146 (figures, paused): the Dragon needs a figure; a drawn token stands in until then. SCENARIOS-20/21: a 40" table.

## Part 1: a third side (about 1.5 h)
1. The Dragon is `ModelState.side = NEUTRAL` (2), an enemy of both. `enemiesOf` already works by `side != m.side`. The risk is code that indexes an array by side or writes `1 - side` (about 150 places in `sim/` and `play/`): list them first with `tools/grep.sh`, and give each a rule for side 2 or show it cannot get there. A test plays whole games with the Dragon and fails on any index error.
2. It never counts for Morale, elimination, Initiative or roster size.

## Part 2: a 120mm base (about 1 h)
The largest base today is 60mm. 120mm, the smallest the book allows (p.86), is about 5 cells. Check `Geometry`, `ClearanceMap`, the move search, sight, cover and both views at that size. Siege Weapon (p.87): it crosses pieces up to 4" x 4" as Open terrain and removes them (`board` without the piece, as an Altar changes it); models on top Fall.

## Part 3: its rules (about 1.5-2 h)
- Arrival at the start of Turn 2, at the middle of a table edge outside the zones: roll-off, the winner chooses which edge.
- From Turn 2, after each Activation the player rolls a D6; on a 6 the Dragon Activates, more than once a Turn if it comes up. If it has not gone when both sides are done, it Activates once. The player who rolled makes its open choices (ties); the AI for its own side.
- Prey (p.86): the nearest model that attacked it this Turn or the last, else the nearest model. It moves toward it, then attacks: teeth and claws within 1", Fire Breath within 10", else nothing. If it starts within 1" it attacks first.
- Profile and abilities (p.87-88) in `models.json`, `weapons.json` and `rules.json`, each with its `rule-info.json` text: Crushed, Inexorable, Living Battlefield, Siege Weapon, Tail Swipe, Undying (three markers), then Defiant (until the sixth BLOOD MARKER), FEAR, REGENERATE 1, Clear the Field. Keep it out of the Builder and every faction list.
- Living Battlefield: models can stand on it: a deck that moves with it. After each of its moves each rider rolls or Falls. If a moving deck does not fit the board, ours is a "riding" flag on the model with the Dragon's position and height.
- The last Turn: end of Turn 4, D6, 1-2 ends the game. The book says the attacker rolls, but there is none here: the holder of the Initiative rolls.

## Part 4: scoring, deeds, AI (about 1 h)
- Running tally: 4 VP for causing an Undying Marker, 6 VP for taking the Dragon Out, 1 VP for each enemy model taken Out, 4 at most a Turn.
- Deeds: Dragon Slayer, Fire with Fire, Off My Back, Skewed Priorities, The Other Dragon (its code is in `GameAttacks`).
- AI: the value of an attack on the Dragon is the VP it can bring, less the risk of becoming its prey. Report how often the Dragon dies in 400 games; if it is almost never or almost always, write a finding, do not change its profile.

## Tests
`DragonTest`, one test for each rule with its page; the whole-game test of part 1 (slow); `BuilderOptionsTest` and `ModelProfileTest` stay green. App compile, `:app:testAndroidHostTest`, `:engine:compileKotlinWasmJs`. `PROTOCOL` up by one.
Smoke line (07, replacing one if A is full): the Dragon arrives, Activates on a 6, crushes a model and a small piece of terrain; climb on it and strike it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| Thread, Opus | 2026-12-26T18:00:00-05:00 | 2026-12-26T23:50:00-05:00 | 5h 50m | PR 290 | done, all four parts (stale check: small drift, `PROTOCOL` was at 19) |

Started 2026-12-26T18:00:00-05:00 · Resolved 2026-12-26T23:50:00-05:00 · Elapsed 5h 50m · Active 5h 5m

## Outcome (2026-12-26)
- **Intent:** VI Dragon Hunt, with the first model that belongs to neither side and the first base bigger than 60mm.
- **Applied solution** (PR 290):
  - `sim/DragonHunt.kt`: the arrival, the D6 after each Activation, the prey, the Move, what it smashes and runs over, Undying and Defiant, its Victory Points and four new deeds (The Other Dragon was there). It hangs on `ScenarioRules.dragon`; its state is `SceneState.hunt`.
  - The third side: `NEUTRAL` (2) in `GameState.kt`. Arrays by side hold three; the Dragon is the last of `models` and counts for no roster, Morale Check or elimination.
  - Living Battlefield: no flag, but the position itself: a model whose centre is over the Dragon's base is on its back (`onBack`, `rides`), 3" up.
  - Its profile is under `kept` in `models.json`: `GameData.model("dragon")` finds it, the Builder and the faction lists do not.
  - Table Scorched Fields (`Maps.scorchedFields`), 40" x 40" with 6" zones that are not dug, since a 120mm base does not fit in a zone trench.
  - App: a drawn token in gold in both views until it has a figure (APP-146), and models on its back drawn on top of it. `PROTOCOL` 20; matches saved with 19 still open.
  - Dragon Slayer is worth 2 Glory Points in a campaign (Rulebook p.88).
  - Tests: `DragonTest` (one per rule, with its page, and 24 whole games, slow), VI in `ScenarioTest` and `LoopbackMatchTest`. App tests 512 passed. The quick engine suite ran whole once: 2,971 passed, 8 failed, fixed and their classes green. The slow Dragon and network matches are green after one fix (a client had the Dragon on the table before it arrived). Side by side with main, games of I take the same processor time (within about 1%, three pairs).
- **Measured, 400 games between the AIs:** the Dragon never went Out of Action and never had an Undying Marker. It was Activated 7.8 times a game and attacked 5.6 times; 43 attacks reached a Bloodbath Roll, and it never held more than 4 BLOOD MARKERS. It crushed 199 models and smashed 989 pieces of terrain. Side A won 178, side B 192, 30 draws; 233 games went to Turn 5. Left as it is, with SIM-65 (finding). A game of VI takes about 20% longer to simulate than one of I.
- **Differences from the plan:** none of substance. The readings of the book are in `docs/rules-audit-v1.1.md`, "Readings of the scenarios".
- **Left out:** the Dragon's figure (APP-146).
- **Phone test:** smoke check, step 2.
