# RULES-20: Non Pavebo gives its Sin Markers when its conditions are met (plan)

Written against 760b29a (main, 2026-12-22, the planner). No code changed.

**Lane, model, size:** [CODE] [Sonnet], 45-60 min. The book reading is settled below.

## Christian's finding (2026-12-22)
"Pride Non Pavebo not working when conditions met."

## The rule (Court p.17)
"...whenever a friendly model with the ELITE Keyword Activates in Open terrain and is not in contact with a terrain piece that is at least 1/2" high and as wide as the model's base in such a way that it would have the COVER Keyword, place 2 SIN MARKERS next to that model. In addition, when a model in a High Cathedra of Pride Warband casts a spell, it cannot spend SIN MARKERS next to other friendly models that have any Goetic Powers to do so."

**Reading:** trench floors are Open terrain (Rulebook pp.19, 30 and the scenarios: "Trench sections are areas of Open terrain"). Only a terrain piece takes the markers away: a shield with COVER or Fortify does not. A model touching a trench wall gets none; one standing clear in the corridor does.

## Today (`GameState.exposed`, GameFactions.kt:148; called in `beginActivation`, GameTurns.kt:161)
1. Only `Terrain.OPEN` counts, never `TRENCH`: every deployment zone is a trench, so a model Activating in one never gets the markers. The likely cause of the report.
2. Any cover cell next to the model's middle cell blocks the rule, even a piece narrower than the base (a barrel beside a 50 mm Praetor) or one it does not touch.
3. A wall or raised ground it does touch is not looked at.
4. `coverKeyword` (shield, Fortify) blocks it.
5. The last sentence, on paying for spells, is not simulated: `spellUnits` offers every DEMONIC friend.

## Steps
1. `Sight.sheltered(board, at, h, mm)`: true when the base touches (`Geometry.baseToCell` within `CONTACT`) a cell that `rises` at least 1/2" above its feet and whose `runWidth`, across the line from the base's centre to that cell, is at least the base's width; or when more than half the base is `under` a deck. It reuses the private helpers `cover` uses, so the two cannot drift apart.
2. `exposed(m)`: more than half the base over OPEN or TRENCH cells that are neither difficult, dangerous nor ablaze (`Geometry.fractionIn`), and not `sheltered`. Drop `coverKeyword` from it.
3. Paying: `spellUnits`, `spellPool`, `spellBlood` and `payBlood` take the caster. With `non-pavebo` on the side, a friend other than the caster that has a Goetic Power (`PowerClass.boughtGoetic` on its abilities) offers none. The Altar of Torment is unchanged. Pass the caster at every call that casts a Goetic Spell, the previews and `Prompt.CastBlackHeart` included, so the number shown is the number that can be paid.
4. No model can have more than 6 Sin Markers (Court, SIN MARKERS): cap the gain here, and those of Superior, Beacon of Corruption and Totemic beside it, which add without a limit today.
5. Texts: `rule-info.json`, `rule-info.es.json` (with its hash) and `faction-rules.json` gain the sentence on paying.

## Tests
`PrideTest`, citing Court p.17: a Praetor in the middle of a trench corridor gains 2; touching the trench wall 0; beside one barrel 2; touching sandbags as wide as its base 0; with an obstacle one cell away but not touched 2; carrying a COVER shield in the open 2; on Difficult ground 0; a model that is not ELITE 0; one with 5 markers ends at 6. A Sorcerer cannot pay with a Hell Knight's markers when that Knight has a Goetic Power, can with its own, and can with a Yoke Fiend's. `CourtSinTest` stays green. `python tools/quicktest.py --run`, then slow `CourtSinTest` and `CourtTest`.

Commit: `RULES: RULES-20 Non Pavebo in trenches and beside narrow pieces`. **Phone test:** none.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| thread (cloud) | 2026-12-22T20:03:00-05:00 | 2026-12-22T20:33:00-05:00 | 30m | 3079b68 (PR 195) | done |

Resolved · Started Dec 22 8:03 PM · Resolved 8:33 PM Lima · Elapsed 30m · Active 30m. Stale check: no drift.

## Outcome (2026-12-22)
**Intent:** Non Pavebo (Pride) gives its Sin Markers whenever its conditions are met (Court p.17).

**Applied:** `Sight.sheltered` and a rewritten `GameState.exposed` count trench floors as Open and let only a touched terrain piece as wide as the base take the markers away. A Pride spell cannot be paid with the markers of another friend that has a Goetic Power (`spellUnits` takes the caster). Non Pavebo, Superior, Beacon of Corruption and Totemic stop at 6. Texts updated in English and Spanish. Commit 3079b68 (PR 195); tests in `PrideTest`; CI and the four slow shards green.

**Differences from the plan:** the tests use a Praetor without Beacon of Corruption, which would add a marker of its own. Built and tested only on CI (cloud thread).

**Left out:** nothing. **Phone test:** none.
