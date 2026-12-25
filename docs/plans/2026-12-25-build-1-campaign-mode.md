# BUILD-1: campaign mode (plan)

Written against 75af02ec (main, 2026-12-25, the planner). No code changed or run. It replaces step 2 of `2026-12-13-build-1-campaign-costs.md`.

**Lane, model, size:** [THREAD] [Opus], nine phases, a commit or more each, about 19 h of thread work in all (measured against RULES-34, 16 pieces of kit in 2h 28m, and SCENARIOS-7, 3h 46m). Playable after C7, about 13 h in.
**Gate:** none; Christian said yes to the three recommendations on 2026-12-25 ("Decisions" below).
**Order:** C1 to C9 as written. RULES-37 (the missing Glory Items) runs beside it, before C5 is closed. The missing scenarios are their own plan (SCENARIOS-22 on); C6 plays whatever `Scenario.all` holds.
**Collisions checked (75af02ec):** APP-28 H7 and branch `claude/project-thread-v0dg5i`: `GameScreen.kt`, C7 adds only a button at Game Over, no lock. APP-146 branches: sprites only, none. SCENARIOS-22 to 28 (missing scenarios, planned the same day): C2 reads `ScenarioRules.force` (SCENARIOS-22) and reuses `ForcePick` (SCENARIOS-24 part 1); see C2. SCENARIOS-20/21 (maps): `Scenario.kt`, ordered by whoever lands first. RULES-37: `rules.json`, `weapons.json`, `GameAttacks.kt`, not side by side with C4 or C8. No open finding in 06.

## Decisions (Christian, 2026-12-25: yes to all three)
1. **Opponents.** One player against 3 AI warbands that run their own campaign by the same rules. Pass and play and online campaigns later, as their own plan; the save format below already allows several people.
2. **Length.** 12 games as the book, and a short campaign of 6 (the book lets the players change the number, p.51). The short one uses rows 1 to 6 of the Threshold table and ends with XII.
3. **When to release.** Build now, but show it in the menu only once II, III, VII and XI are in. Until then every game up to the eighth would be scenario I.

## What the book asks (Rulebook pp.45-75)
A campaign is 12 linked games. Before it, a 700-ducat warband and a Patron (pp.42-50). Before each game a scenario is rolled by game number (p.51) and a Force is picked within the Threshold Value and Field Strength (p.52). After each: Trauma, Promotions & Experience, Reinforcements (optional, no Exploration then), Exploration, Quartermaster, Roster (pp.52-64). Win 15, draw 10, loss 7 Campaign Victory Points (p.50).

## What the app has, and what stands in the way
- `Roster` is a count of model keys (`Map<String, Int>`). A campaign needs each model as a person: name, experience, scars, kit bought at different prices.
- `Warband` is already a list with a cost and a name per slot: a campaign can fill it directly, and slot n of the match is model n of the Force.
- `GameData.model(key)` turns `+token` parts into abilities and keywords. Skills and injuries can be tokens too, so the match, the saves, the replay and the online protocol need no new fields.
- `GameState.deed(side, name)` does not say which model did it; experience needs that.
- No skill, injury or Patron exists in the data. "Victory or Death" is left out as campaign only (`Scenario.kt`).
- 15 Glory Items are missing (Pilgrims, Heretics, Black Grail) and some shared ones lack those armouries' tags: RULES-37.
- `Rosters.validate` ties the size of the warband to `budget`; in a campaign the warband may be bigger than the Threshold and only the Force is held to it.

## Shape
New package `tc.engine.campaign` in `:engine`, pure Kotlin, no UI, serializable, every die from the campaign's own seeded `Rng` so a save cannot be rolled again.
```
Campaign(id, seed, rolls, length, round, players: List<Player>, stage)
Player(name, human, warband: CampaignWarband, cvp, played)
CampaignWarband(faction, variant, patron, strongbox, glory, models, arsenal, journal, perks, limitRaises, nextId)
CampaignModel(id, name, base, tokens, kit: List<Item>, elite, xp, skills, injuries, scars, promotionFails, sitsOut)
Item(uid, itemId, paidDucats, paidGlory, free, bound)
```
`Item` is one physical piece: found kit does not count toward the Threshold (p.59), discounted kit cannot change hands (p.64), and a sale pays half (p.63). The model's key is derived: base + kit + `skill-*` + `injury-*` + `promoted`.

## Phases
**C1. Warband and save (1 h 30).** The classes above, `Campaigns.create(roster, patron)`, `key(model)`, `toRoster()`, `toWarband(force)`. `Rosters.validate` and `options` take an optional `CampaignRules` (Elite limit 6 or 7, raised limits, no ducat cap, Glory Items only with a discovery, a dead leader need not be replaced); without it nothing changes. `promoted` adds ELITE: `Roster.kt:650` reads the base entry's keywords and must read the model's. Versioned JSON with a `migrate`. Tests: every template goes roster to campaign and back at the same cost; `BuilderOptionsTest` unchanged.
**C2. Before and after a match (45 min).** `ForcePicker`: Threshold, Field Strength, the scenario's own Force rules (read from `ScenarioRules.force`, SCENARIOS-22, with Armoured Train's Field Strength 15; halving goes through `ForcePick` in `roster/`, SCENARIOS-24 part 1; if either has not landed, C2 builds that piece under the same name and the scenario plan reuses it), models that must sit out, the 10 ducats of Expensive Treatment. `deed(...)` takes the model that did it, or none (Hold Your Ground, Trench Raider and the like); the view keeps its present shape, so `PROTOCOL` stays. `MatchReport.of(GameState)`: by slot, Out of Action, on the table at the end, deeds; by side, result, fled, ducats gained (`GameState.kt:888`), pieces used up, models removed for good (Broken on the Wheel, the Altar). Victory or Death is added here, with no VP. Tests: `DeedsTest` names the model for each deed.
**C3. The first three steps (1 h 30).** `CampaignPhase`, a state machine that asks one `CampaignPrompt` at a time, as `InteractiveSession` does. Trauma (pp.53-54): survival rolls, the D66 table, scars, Unfit for Duty, ransom, kit lost or kept. Promotions (p.55): the pool, the even spread, the sixth die that always works, UNPROMOTABLE, the Elite limit. Experience: 1 for playing, 1 for deeds, rolls at 2, 4, 7, 10, 13, 17. Reinforcements (p.58). Tests: scripted dice for every row of the table; a whole phase saved and reloaded at each prompt gives the same result.
**C4. Injuries and the 36 general skills in the match (3 h).** New `campaign.json` for the tables, `rules.json` entries for each effect, tagged `SKILL` or `INJURY` and kept out of `Rosters.candidates`. Many are plain effects (Hunter, Sharp Eyes, Melee Proficiency); the rest need code where the like is resolved now. Card text in English and Spanish. The AI must count them: attack odds do by themselves, the others get a check. A test each, with the page.
**C5. Exploration, Quartermaster and Glory Items (2 h).** Exploration (pp.58-63): dice by games played, re-rolls, the seven Exploration Skills, 11 Common, 11 Rare and 12 Legendary locations, each found once. Quartermaster (pp.63-64): retire, hire, buy, sell, move kit, Fireteams, and Goetic Powers at `PowerClass.quartermasterGlory`. The Glory Items that act between games: Knighthood, Battlefield Title, Field Hospital, Resurrection Engine, Salvage Golem. Every change goes through `validate`; a test buys and sells at random and the warband stays legal with no ducat made or lost.
**C6. The rivals and the rounds (1 h 30).** Rivals start from the 700-ducat templates, each from another faction where possible. `CampaignAi` answers the same prompts: promotes the dearest, picks skills by the model's best weapon, refills losses, then buys. Each round pairs the players, rolls the scenario from the book's table among those the app has, and plays the rivals' own games with `Simulator.playOne`. Standings and the end of the campaign. Test (slow): 20 campaigns of four AI warbands run to the end, always legal; print average ducats, Glory and scars by round to see that nobody snowballs or dies out.
**C7. The app (3 h).** Menu button "Campaign", up to 3 campaigns (`CampaignStore`, written like `MatchStore`). Screens: new campaign (warband, Patron, length); the camp (standings, next game, warband, journal); pick the Force; the after-battle steps, one page per step with its dice shown; Quartermaster, which reuses the Builder's kit list; a model's sheet with skills, injuries and scars. The match opens as any other and "Continue" at Game Over leads to the after-battle steps; a saved match keeps its campaign's id. Both languages, portrait and landscape, Android and web. App tests for each screen.
**C8. The ten Patrons' 60 skills (4 h).** Patrons limited by faction and variant (pp.45-50). Until C8 a Patron Skill roll offers only the ones that act between games, plus those already played. Two commits: Faithful, then Fallen. Same rules as C4.
**C9. The factions' own campaign rules (1 h 30).** Specialist Force (Papal States), Followers of Saints Patrick, Methodius and Lazarus, Worship Mammon and The Prince of Greed, Mammonite Trade Network, Blood of the Lamb, Hallowed Anchorite, Martyr Penitent, Chattel, Curse on Creation, Re-creation, Esau's Bargain, Seek Exploration, Tormentor Chains (Naval Raiders), Iscariot's Rope, the Sniper Priest's eye, kit "bought again if lost". Then clear their `"sim": false` and `notSimulated` marks.

## Readings to confirm (the book is unclear or needs a table of people)
- Ranged Weapon Procurement (p.49) prints "Melee Weapon or Grenade"; read as Ranged Weapon or Grenade.
- "On the battlefield at the end of the game" (Knighthood, Glory Hound): not Out of Action, and the warband did not flee.
- Ransom (p.54) is a bargain between players: the AI asks half the model's cost, kit included, and pays the same if it can.
- A scenario the app lacks is rolled again.

## Tests and docs at each phase
`python tools/quicktest.py --run`, the new classes, `:engine:compileKotlinWasmJs`; for C7 the app compile and `:app:testAndroidHostTest`. `BuilderOptionsTest` (slow) after C1 and C5. One phone test in 07 at C7: play a game, go through the after-battle steps, close the app in the middle and come back.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
