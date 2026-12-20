# SCENARIOS-4 and APP-126: Elimination, Glorious Deeds for every scenario, and a deeds table (plan)

Written against commit d489573 (2026-12-18, Claude Code project, planning conversation). No code changed.

**What Christian asked** (2026-12-18, after phone checks APP-111 to APP-113): (1) rename the "Skirmish" scenario to **Elimination**; (2) give all the other scenarios Glorious Deeds; (3) wherever Glorious Deeds are shown, add a table telling the player how to complete each one and how many VP it is worth.

**Items, lanes, models, sizes** (Active-time estimates, compared with APP-113's 23 m on Opus and RULES-9's follow-ups):
| ID | Lane / model | Size | What |
|---|---|---|---|
| SCENARIOS-4 | [CODE] [Opus] | 1.5-2 h | Engine: Elimination's scoring, its deed list, Scenario I and IX deeds corrected against V1.1, a deed description per deed (en / es) and one engine list of deed rows for the app and the CLI; tests citing the pages |
| APP-126 | [CODE] [Sonnet] | 1-1.5 h | App: one `DeedsTable` (Deed · How to complete it · VP) opened from every place that names Glorious Deeds: the Skirmish screen's scenario brief, the Quick match briefing, the match (scenario pill / game menu, with who has completed what) and the end-of-game summary |

SCENARIOS-4 is [Opus]: it changes scored rules, reads the book pages below and touches the deed triggers in `GameAttacks.kt`. APP-126 is a well-specified panel over an engine list: [Sonnet].

## What the books say (Trench Crusade Digital Rulebook V1.1, PDF pages, read 2026-12-18 from `rules/`)
- **p.78, Glorious Deeds:** each scenario has its own set; a deed is completed the first time its condition is met; unless stated otherwise each can be completed once per game, by whichever side does it first ("whichever player completes a Deed first gets the glory!"); a single model can complete several at once. "Rewards For Carrying Out Glorious Deeds": 1 VP, plus campaign rewards (Promotion Pool die, 1 XP for an ELITE, 1 ☼). Each scenario's own Victory Points list says what a deed is worth.
- **p.79, I Claim No Man's Land:** Bloodletting, Hold Your Ground, Lord of War, Resist and Bite, Suicidal Bravery, Victory or Death (campaign only, 0 VP). 1 VP per deed at the end of the game.
- **p.93, IX Fields of Glory:** Death From Above, Elite Hunter, No Escape, Personal Revenge, Reaper, Risk It All, The Real Killer, Trench Raider, Victory or Death (campaign only). 1 VP each, +1 for Elite Hunter, Personal Revenge and Risk It All, +2 for Trench Raider.
- **p.98, XII Great War:** "There are no Glorious Deeds in this scenario, just victory or death!"
- **Elimination** (today "Skirmish (ducats taken)", id `skirmish`) is not a book scenario: the prototype's own game (5 Turns, Morale on, no objectives, the side that took more enemy ducats Out of Action wins). The book gives it no deeds; it has to borrow them.
- The quickstart rules have no scenario deeds.

### Gaps the check found in today's code (fixed by SCENARIOS-4)
1. **Scenario I scores a deed V1.1 does not have.** `Scenario.I.deedVp` holds "Sniper" (an ELITE target in cover hit at Long Range, `GameAttacks.kt` ~846); no V1.1 scenario has a Sniper deed (`tools/book.py rulebook -g Sniper` finds only the weapon, skill and Glory Item). The nearest book deed is **Sharpshooter** (II Hunt for Heroes, p.80: "A friendly model **in cover** takes an enemy ELITE model Out of Action with a Ranged Attack with the Long Range modifier": the shooter is in cover, not the target). Remove Sniper from I.
2. **Scenario IX lacks The Real Killer** (p.93: "A friendly model takes an enemy model that is on Dangerous or Difficult terrain Out of Action", 1 VP). Add it.
3. **Suicidal Bravery** (I, p.79: "A friendly model successfully charges two models with the same charge move") is not simulated (a charge here engages one target). It stays out of the scored list; the table lists it as "not in this app" so the player sees the book's full list. `docs/sim-prototype.md` also names "Cast Them Down", which is not a V1.1 deed: drop it there.
4. **No Escape** (IX) is in the list but cannot trigger while charges need Line of Sight (`docs/sim-prototype.md`); unchanged here, shown normally (the engine has the trigger, `GameMovement.kt` ~706).

## Decisions taken (planner, 2026-12-18; Christian may overrule)
1. **Name:** the scenario's shown name is **"Elimination"** / **"Eliminación"** (`Scenario.SKIRMISH` name, `names.es.json` key `skirmish`). The id `skirmish` stays, so saved setups and `--scenario=skirmish` still work; also accept `--scenario=elimination` in `Scenario.byId`. This replaces APP-122's decision 5 ("Prototype (ducats taken)"), see the amendment in `docs/plans/2026-12-18-app-122-menus-without-scrolling.md`.
2. **Elimination scores Victory Points** so its deeds can count: every enemy model taken Out of Action is worth ceil(cost / 10) VP, as in XII (the same `vpPerTenDucatsTaken` path, so the old "ducats taken" winner is the same winner unless deeds swing it), and **each Glorious Deed is worth 5 VP** (a house value: the book's 1 VP would be lost against kill points worth 30 to 80 VP in a game; 5 VP is about one cheap infantry model). Morale stays on, 5 Turns, an immediate win when the enemy is gone or flees. Its brief and table say these are this app's values, not the book's.
3. **Elimination's deeds**, eight book deeds that need no scenario markers and that the engine can score, each shown with the scenario page it comes from:

   | Deed | How to complete it | VP | From |
   |---|---|---|---|
   | Bloodletting | An attack by one of your models puts the 6th BLOOD MARKER (or 6th INFECTION MARKER) on an enemy model | 5 | I, p.79 |
   | Hold Your Ground | Your warband is the first to pass a Morale Check | 5 | I, p.79 |
   | Lord of War | One of your models takes two enemy models Out of Action with Melee Attacks in one Turn | 5 | I, p.79 |
   | Resist and Bite | One of your models that began its Activation Down takes an enemy model Out of Action in that Activation | 5 | I, p.79 |
   | Reaper | One of your models takes three enemy models Out of Action during the game | 5 | IX, p.93 |
   | Elite Hunter | One of your models takes two enemy ELITE models Out of Action | 5 | IX, p.93 |
   | Sharpshooter | One of your models, in cover, takes an enemy ELITE model Out of Action with a Long Range Ranged Attack | 5 | II, p.80 |
   | The Other Dragon | One of your models takes an enemy model with ELITE and LEADER Out of Action | 5 | VI, p.88 |

4. **XII Great War keeps the book: no Glorious Deeds** (p.98; Christian chose "Keep the book: no deeds" on the decision card, 2026-12-18). Its table shows one line, "No Glorious Deeds in this scenario: victory or death (Rulebook p.98)".
5. **Deed text is the app's own short wording** (the "How to complete it" column above and below), not quoted from the book, like `ScenarioBrief` (APP-113). Deed **names stay in English** in both languages, as in the game log; the "how" text is translated (`docs/i18n-glossary-es.md`: "la hazaña gloriosa", PV).
6. **Warband deeds** (Petty Noble, Court Envy: 1 VP, `EXTRA_DEEDS`) appear as an extra row when a side's warband has them, in scenarios that have deeds (unchanged rule: none in XII).

**Deed rows for I and IX** (the "how" text; VP from p.79 and p.93):
- I: Bloodletting 1, Hold Your Ground 1, Lord of War 1, Resist and Bite 1 (texts as in decision 3); Suicidal Bravery, "One of your models charges two enemy models with the same charge move", shown as not in this app (0, greyed).
- IX: Death From Above 1, "One of your models takes an enemy model Out of Action with a Melee Attack made with a Diving Charge"; Elite Hunter 2; No Escape 1, "One of your models charges an enemy model it could not see at the start of its Activation"; Personal Revenge 2, "One of your models takes Out of Action, with a Bloodbath Roll, an enemy model that had taken one of your models Out of Action earlier"; Reaper 1; Risk It All 2, "One of your models makes two Risky Success Rolls in one Activation and both succeed"; The Real Killer 1, "One of your models takes Out of Action an enemy model standing on Dangerous or Difficult terrain"; Trench Raider 3, "Your models hold a trench section at least 6\" long lying wholly within 8\" of the enemy deployment zone, with no enemy within 1\" of it".
- Victory or Death (campaign only, 0 VP) is left out everywhere: there is no campaign.

## Today (d489573)
- `engine/.../sim/Scenario.kt`: `Scenario(id, name, turns, morale, objectives, vpPerObjectiveEachTurn, deedVp: Map<String, Int>, vpPerTenDucatsTaken, usesVp, …)`; `SKIRMISH` (`usesVp = false`), `I` (deeds incl. Sniper), `IX` (no Real Killer), `XII` (no deeds); `withMap` copies every field (keep it in step with any new field).
- `GameTurns.kt` ~696-735: `EXTRA_DEEDS`, `deed(side, name)` (scores only names in `scenario.deedVp`, once per side), `endOfGame` (the `!usesVp` ducats branch, then deed VP).
- Triggers: `GameAttacks.kt` ~836-847 (Personal Revenge, Resist and Bite, Lord of War, Elite Hunter, Reaper, Death From Above, Sniper; the kill VP for XII at ~837), ~922 (Bloodletting); `GameRolls.kt` ~76, ~87 and `GameFactions.kt` ~169 (Risk It All); `GameMovement.kt` ~706 (No Escape); `GameTurns.kt` ~284-290 (Trench Raider), ~764 (Hold Your Ground).
- `ScenarioBrief.kt` (APP-113): `lines(s)`, one "Glorious Deeds: name n VP, …" line. Shown by `Setup.kt` `ScenarioBriefText` (three lines, then More).
- Where deeds are named in the app today: the Skirmish screen's brief (`Setup.kt`), the game log ("Glorious Deed for side A: …"), the end-of-game summary (`InteractiveSession.summary()`, names only), `PlayCli` (names only). The Quick match briefing (`QuickMatchUi.kt` `Briefing`) and the match HUD (`Board.kt` `ScenarioPill`: turn and VP) do not name them.
- Tests naming these: `ScenarioBriefTest` (expects "Sniper 1 VP" / "Sniper 1 PV"), `ScenarioTest` (a deed seen in 200 games), `EnvyTest` (Petty Noble), `QuickMatchTest`, `MapPickerTest`, `SimTest`.

## SCENARIOS-4: the engine
1. **Elimination** (decisions 1-2): the name "Elimination" / "Eliminación" already shipped with APP-122 (7bded96); here `SKIRMISH` gets `usesVp = true`, `vpPerTenDucatsTaken = true`, `deedVp` = decision 3 at 5 VP; `byId` also takes "elimination"; check the `docs/i18n-names-es.md` row says Eliminación. If no scenario has `usesVp = false` any more, remove the ducats-taken branch of `endOfGame` and the `usesVp` field with its uses (`InteractiveSession`, `PlayCli`, `Simulator`, `Board.kt`, `GameScreen.kt`) and the catalog keys `scenario.brief.ducatsTaken` and `card.turns.turn_limit_ducats_taken_a` (en and es); if that grows past the app's two lines, keep the field and leave a DOCS finding. The brief gains "Glorious Deeds and their VP are this app's own for Elimination" (en / es).
2. **Scenario I** (gap 1): drop "Sniper" from `deedVp`. Replace the Sniper trigger with **Sharpshooter** (p.80): Ranged, target ELITE, Long Range, and the **attacker** in cover from the target (`coverFor`/the same cover test the target's cover uses, run from the target's side; read `GameAttacks.kt` and `Sight.kt` with `codemap.py` first). It scores only where a scenario lists it (Elimination).
3. **The Other Dragon** (VI, p.88): an enemy with ELITE and LEADER taken Out of Action by a friendly model's attack, in the same `t.side != a.side` block (`isLeader(t)` and "ELITE" in keywords).
4. **The Real Killer** (gap 2): add to IX at 1 VP; trigger in the same block when the target stood on DANGEROUS or DIFFICULT terrain when it was taken Out of Action (use the target's cell before it is removed; `Board` terrain kinds; a model inside wire or on rubble counts).
5. **Deed rows for the app:** `data class DeedRow(val name: String, val how: String, val vp: Int, val source: String, val scored: Boolean)` and `ScenarioBrief.deeds(s: Scenario, extra: Collection<String> = emptyList()): List<DeedRow>`, in the order of decision 3 / the book; `how` from catalog keys `deed.<slug>.how` (en and es, texts above), `source` like "Rulebook p.79" (Elimination rows "from II, p.80"); I adds the Suicidal Bravery row with `scored = false`; `extra` adds warband deeds (Petty Noble 1 VP, `deed.petty-noble.how` from its rule text in `rule-info.json`). Scenario XII returns an empty list and `ScenarioBrief.noDeedsLine(s)` gives the p.98 line. `ScenarioBrief.lines` keeps its short "Glorious Deeds: …" line (the app turns it into the link, APP-126). `PlayCli` prints the table at the start and the deeds with VP at the end.
6. **Docs:** `docs/sim-prototype.md` scenario table and deed lines (Elimination row; I without Sniper; IX with The Real Killer; drop "Cast Them Down").
7. **Tests** (each citing its page): `ScenarioBriefTest` (no Sniper; Elimination's rows and 5 VP; XII's empty list and p.98 line; every scored deed has en and es `how` text); a new `DeedsTest` with scripted games: Sharpshooter scores only with the shooter in cover (p.80), The Other Dragon on an ELITE LEADER (p.88), The Real Killer on Difficult and Dangerous ground (p.93), Elimination's kill VP plus 5 per deed decides the winner, no deed scores in XII (p.98); the existing deed tests stay green. Run the quick suite, then the slow classes of the "Before a commit" list (engine code changed): `ScenarioTest`, `QuickMatchTest`, `MapPickerTest` and `SimTest` exercise the scenarios.

## APP-126: the deeds table in the app (⛓ waits for SCENARIOS-4: its `DeedRow` list; ⛓ waits for APP-114: same Quick match briefing, after APP-123 and APP-124 rework the Skirmish and Quick match screens)
1. **`DeedsTable(rows, done)`** (`app/.../InfoUi.kt` or a new `Deeds.kt`): a three-column table, Deed (bold), How to complete it (wraps), VP (right-aligned, gold), the source page small under the name; rows with `scored = false` greyed with "not in this app"; an optional fourth column, ✓ You / ✓ AI with the Turn, when `done` is given. Opened as a dialog/sheet titled "Glorious Deeds · <scenario>" that scrolls inside itself only (APP-122 decision 1). XII shows the p.98 line instead of a table. Text never ends in "…" (APP-122 decision 4).
2. **Skirmish screen** (the scenario brief, as APP-123 leaves it): the "Glorious Deeds: …" line becomes a link, "Glorious Deeds (n) ▸", that opens the table.
3. **Quick match briefing** (as APP-114 leaves it): the same link under the scenario name.
4. **In the match:** a tap on the scenario pill (`Board.kt` `ScenarioPill`) and a "Glorious Deeds" entry in the game menu (`HudGameMenu.kt`) open the table with the ✓ column from `state.deeds` (via a new `ViewState` field, `InteractiveSession`). The log line "Glorious Deed for side A: …" adds the VP.
5. **End of game:** the summary lists each completed deed with its VP ("Reaper +1 VP") instead of the bare names, and offers the table.
6. **Tests:** app compile; a Robolectric test that the table opens from the Skirmish brief and from the scenario pill, shows every row of `ScenarioBrief.deeds` with its VP, and fits 360 × 640 dp without the page scrolling; catalog length test for the new keys (en / es).
7. **07:** add to the smoke check's scenario step: "tap Glorious Deeds under the scenario: a table of deeds, how to do each, and VP" (one line, 07 "For agents").

## Not in this plan
- Suicidal Bravery as a scored deed (needs a charge that engages two models): SIM-37 (finding).
- The book's other scenarios (II to XI) and their deeds: not in the app yet.
- Campaign rewards of deeds (Victory or Death, XP, ☼): there is no campaign.

## Amendment (2026-12-18, APP-122)
APP-122 (7bded96) shipped the Elimination / Eliminación name before this plan ran, so the planner corrected the plan in place (no session yet): the rename left step 1 and the table, and the ⛓ wait on APP-122 is gone from the plan and the 03 entry.

## Amendment (2026-12-18, APP-134)
APP-134 (backlog, `docs/plans/2026-12-18-app-130-dice-colours-and-hud-panels.md`) replaces the force counter and the VP in the 🎲 chip with a scoreboard at the bottom right. APP-126 step 4's in-match entry to the deeds table is a tap on the scoreboard (either side's VP) once APP-134 is done; until then, the scenario pill and the game menu as written. The game menu becomes the APP-140 pause screen: its "Glorious Deeds" entry goes there.

## Amendment (2026-12-18, APP-147)
APP-147 (backlog) takes the scenario brief's first line off the landscape Skirmish screen: in both orientations the brief is now only in the dialog behind the ⓘ next to the Scenario field. APP-126 step 2 therefore puts its "Glorious Deeds (n) ▸" link in that dialog (as the brief's Glorious Deeds line, opening the table), not on the screen itself. Nothing else changes.

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). APP-126 has no session yet.
- **Waits:** SCENARIOS-4 and APP-114 are done (08). APP-126's two ⛓ (its heading) no longer hold, and are gone from 03.
- **Suicidal Bravery:** SIM-37 is now planned (backlog, below APP-126). When it runs, Scenario I's row turns scored at 1 VP through `ScenarioBrief.deeds`; the table needs no change for it (it greys only rows with `scored = false`).

## Execution log

### SCENARIOS-4
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (cloud, Claude Code project) | 2026-12-18T13:11:07+00:00 | 2026-12-18T13:40:00+00:00 | 29m | 5a9ebb1 (PR 23) | done |

Started 2026-12-18T13:11:07+00:00 · Resolved 2026-12-18T13:40:00+00:00 · Elapsed 29m · Active 29m

### APP-126
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T21:00:00-05:00 | 2026-12-19T23:15:00-05:00 | 2h 15m | PR 108 | done (stale check: small drift) |

Started 2026-12-19T21:00:00-05:00 · Resolved 2026-12-19T23:15:00-05:00 · Elapsed 2h 15m · Active 2h 15m

## Outcome (2026-12-18, SCENARIOS-4)
**Intent.** Christian asked for Glorious Deeds in every scenario, with the deed list matching V1.1: Elimination (the app's own game) had to score VP so that deeds could count, Scenario I had a deed V1.1 does not have, and IX lacked one.

**Applied solution** (5a9ebb1, PR 23):
- `Scenario.SKIRMISH` (Elimination) scores kill points (`vpPerTenDucatsTaken`, as XII) plus 5 VP per deed, with the eight deeds of decision 3 in that order. `Scenario.byId` also takes the scenario's name, so `--scenario=elimination` works. No scenario uses "ducats taken" any more, so `usesVp` is gone with its `endOfGame` branch, its uses (`InteractiveSession` `ViewState` and summary, `PlayCli`, `Simulator`, `Board.kt` `ScenarioPill`, `GameScreen.kt` turn chip) and the keys `scenario.brief.ducatsTaken` and `card.turns.turn_limit_ducats_taken_a`. The brief gains "These deeds and their VP are this app's own, not a book scenario's" (`scenario.brief.houseDeeds`).
- Scenario I: Sniper removed (p.79). Its trigger in `GameAttacks.kt` is now Sharpshooter (II, p.80): Ranged, ELITE target, Long Range, the shooter in cover from the target (`inCover(t, a) || coverKeyword(a)`). Suicidal Bravery is in the new `Scenario.unscoredDeeds` (copied by `withMap`), so it is listed but never scored.
- Scenario IX: The Real Killer (p.93), when the target stood on `board.dangerous` or `board.isDifficult` ground. The deeds are now in the book's order.
- The Other Dragon (VI, p.88): an enemy with ELITE and LEADER (`isLeader`, so a LEADER from gear counts too).
- `ScenarioBrief.DeedRow(name, how, vp, source, scored)`, `ScenarioBrief.deeds(s, extra)`, `noDeedsLine(s)`, `warbandDeeds(g, side)`, `warbandDeedVp` (Petty Noble 1 VP, now also the source of `EXTRA_DEEDS`), plus catalog keys `deed.<slug>.how`, `deed.source.*` and `deed.none` (en and es). Sources are "Rulebook p.N" for a book scenario's own deeds, "from II, Rulebook p.80" for Elimination's, and "Court compendium p.28" for Petty Noble. `PlayCli` prints the table at the start and "Name +N VP" at the end.
- `docs/sim-prototype.md` updated: an Elimination row, I without Sniper, IX with The Real Killer, and no "Cast Them Down".
- Tests: `DeedsTest` (new: Sharpshooter with the shooter in cover, not with the target in cover, and not on a non-ELITE target; I no longer scores Sniper; The Other Dragon; The Real Killer on Difficult and Dangerous ground; no deeds in XII; Elimination's kill VP plus 5 decides the winner) and `ScenarioBriefTest` (deed rows, sources, XII line, en/es text, `byId("elimination")`). The quick suite passed (1,677 tests), and so did the slow classes of the "Before a commit" list (1,842 tests with them). CI run on PR 23 was green, including the app compile.
- Differences from the plan: `DeedRow` is nested in `ScenarioBrief` (`ScenarioBrief.DeedRow`), and two helpers were added (`Scenario.unscoredDeeds`, `ScenarioBrief.warbandDeeds`) so the app can build the rows without naming scenarios. Book check (2026-12-18, `rules/` staged from the PC): Rulebook p.79 (I's deeds, 1 VP each, Suicidal Bravery), p.80 (Sharpshooter: "A friendly model in cover"), p.88 (The Other Dragon: ELITE and LEADER), p.93 (IX's deeds and VP, The Real Killer: "on Dangerous or Difficult terrain"), p.98 (no deeds in XII) and Court p.28 (Petty Noble) match what was built.

**Left out.** Nothing new. Suicidal Bravery stays SIM-37 (finding).

**Phone test.** None for SCENARIOS-4: the table is APP-126's, and its 07 line comes with it.

## Outcome (2026-12-19, APP-126)
**Intent.** The deeds of a scenario were one line of names in the brief; a player could not see how to complete each or what it was worth.

**Applied solution** (PR 108). `Deeds.kt`: `DeedsTable` (a row per `ScenarioBrief.deeds` row: name and book page, how to complete it, VP in gold; a deed the app cannot score greyed with "not in this app"; with the game's record, a check line "✓ You, Turn 2"; XII shows its p.98 line; it scrolls inside itself), `DeedsDialog`, `GameDeedsDialog` (the match in play, warband deeds and the record from `state.deeds`) and `DeedsLink`. Entries: "Glorious Deeds (n) ▸" in the Skirmish scenario dialog (behind ⓘ, APP-147) and one line under the scenario name in the Quick match briefing, a "Glorious Deeds" button in the pause screen, and a tap on the scoreboard (APP-134). The end-of-game summary now lists each deed with its VP (`ScenarioBrief.vpOf`, also used by `PlayCli`). Tests: `DeedsTableTest`, `ScenarioBriefTest`.

**Differs from the plan.** No tap on `ScenarioPill`: it only shows in the Classic layout, which H7 removes. No new `ViewState` field: the dialog reads `state.deeds` (a copy) when it opens. The Quick match link is a one-line gold text under the scenario name, without a 48 dp target, so the map keeps its 35% of the screen (`QuickMatchFitTest`). The log line "Glorious Deed for side A" is unchanged (it already names the deed; the VP is in the table and the summary).

**Left out.** Nothing.

**Phone test.** 07 smoke step 2 adds the link.
