# Plans for the pending findings batch (2026-12-13)

Written against commit 36692bf (read in a clone of the PC bundle). No code changed. Companion: `2026-12-13-findings-batch-chain.md` (the ranked chain and the starter blocks).

**Scope.** The 16 findings left in `06-findings.md` after APP-45 closed. Six already have a plan (APP-42, APP-43, MOVE-4, MOVE-5, APP-46, APP-47: the 3D projectiles and movement plans of 2026-12-13); they are not re-planned here, but section P4 says how the new findings change them. Ten need a plan: SIM-17, SIM-18, SIM-19, SIM-21, APP-40, APP-41, BUILD-10, BUILD-11, DOCS-3, DOCS-4. SIM-20 is a decision, not a plan (P6). One new finding was found while reading: DOCS-5.

## How the findings touch each other

| Cluster | Findings | What ties them |
|---|---|---|
| Board hygiene | DOCS-5 (new), DOCS-4, DOCS-3 | Every thread reads 03 first. 06 and 03 are behind the code (MOVE-5 is built but listed nowhere), so a thread could plan or build it twice. |
| Tooling | BUILD-11, BUILD-10, APP-41 | BUILD-11 and BUILD-10 both edit `.github/workflows/ci.yml`. APP-41 and BUILD-11 both need Python on the PC. APP-41 must land before APP-37 (New Antioch bake) and before APP-42's projectile launch frames. |
| Markers | SIM-19 part 1, SIM-13 (backlog), SIM-19 part 2, APP-43 (finding) | SIM-19's removal half is the "left: removal of Infection Markers" already in SIM-13. Its pip half is the Infection icon APP-43 E1 already draws. Virtuous Rewards (Tabot) triggers on removed Blood **or** Infection Markers, so the removal helper must report what it removed. |
| Prompts | SIM-18, APP-40, SIM-17 | All three change a `Prompt` card or hook in `InteractiveSession`, `Sidebar.kt` and `GameScreen.kt`. APP-28's open "prompt sheet" (H4) will later move every drawer prompt, so new cards must follow the existing card pattern and be listed for it. APP-43's effect list wants Blood Frenzy (SIM-18 decides when it is "on"). SIM-17's human screen uses MOVE-2's Deploy cells: MOVE-2 (backlog, left: `at` for Retreat and Deploy) must adapt after it. |
| Rule data | SIM-21, DOCS-3 | Both touch the Troop Flag (HELD tag; stale "no effect in the simulator" warning). SIM-21 changes Builder validation, DOCS-3 only labels. |
| Campaign | SIM-20, BUILD-1 (backlog) | Same group of campaign-only rules; one decision covers both. |

---

## P0. Board hygiene: DOCS-5, DOCS-4, DOCS-3

### DOCS-5 (new): 06 and 03 are behind the code
Checked against `git log`, `08-solved.md`, `03-backlog.md`, `07-phone-tests.md`:

| ID | State at 36692bf | Action |
|---|---|---|
| APP-45 | Done (be3108f, 84a5e81); in 08 | Remove the 06 line (it is marked done). |
| MOVE-5 | Ladders built (243c011). Left in the movement plan: the "every raised level has a safe way up" check on the generated tables, the ladder icon on drag routes | Entry in 08 for the ladders; the two leftovers go to 06 as findings (new IDs). |
| MOVE-4 | Step 1 done another way (inside corners, 84a5e81). Left: `PlacementScanTest` over the generated tables; crate-stack and wreck tops need Christian's OK | Into 03 as "Done: corner ruin. Left: scan test, crate tops (needs OK)". |
| APP-46 | Twist done (be3108f). Left: two-thumb drag, thumb-corner buttons | Into 03 with Done / Left. |
| APP-47 | Step 1 done (HUD on by default). Steps 2-3 are APP-28 H3-H7 | Remove from 06; APP-28 in 03 already holds the rest. |
| APP-42, APP-43 | Planned (`2026-12-13-3d-projectiles-and-status-effects.md`), never moved into 03 | Into 03 with their plan. APP-44 (their phone check) into 07. |

### DOCS-4: APP-36 items
APP-36 S0-S4 done (7b9728e); S5 (phone check and tuning) and S6 (optional 2D and Builder art) left; APP-37 (New Antioch sheets) proposed, never moved. Into 03: APP-36 "Done S0-S4; Left S5, S6", APP-37 [THREAD] (art; after APP-41). The phone check already exists in 07 as "APP-36 (S0-S4) (the APP-38 check)": keep one name (APP-38) in both places.

### DOCS-3: stale statements about what is simulated
Found at 36692bf (the finding listed a, c; b is new):
- a. `docs/not-simulated-flags-v1.1.md` (the Éire line and others) still lists Berserker, Loose Formation, Melt Armour and Vanguard Forces, which the engine simulates.
- b. New: `item-info.json:2584` names "Blood Frenzy (not simulated)" although the engine simulates it (`GameAttacks.kt:388`, SIM-15 batch 1). In all, 46 info entries carry "(not simulated)" (item-info 34, rule-info 7, model-info 5) against 28 `"sim": false` flags in `faction-rules.json`: every label needs checking against the engine.
- c. New: `Roster.kt:759` warns "has no effect in the simulator" for `troop-flag` and `unholy-trinket`, but SIM-6 (b406301) made the Troop Flag a LEADER for Morale. Drop `troop-flag` from that warning. Re-read the `notSimulated` lists in `Variants.kt` (line 117 and its siblings) the same way.
- d. `01-conventions.md` line 70 says the ui-test dependencies in `app/build.gradle.kts` are uncommitted. BUILD-7 (946a821) committed them. **Needs Christian's OK** to edit 01. Proposed wording: "BUILD-7 (946a821): the Compose UI test dependencies and `isIncludeAndroidResources` are committed; three Robolectric smoke tests run in CI."

**Test to stop it recurring:** `NotSimulatedLabelsTest`: every info entry whose name ends "(not simulated)" must match a rule that is flagged `"sim": false` or tagged UNMODELED, and the reverse; a short allow-list inside the test names the known exceptions. Run it, then clear the stale labels until it passes.

Note on the PC: the 36692bf bundle came with ` M app/build.gradle.kts` uncommitted on the PC. Before step d, `git diff app/build.gradle.kts` and ask Christian whether it is the old working copy (superseded by BUILD-7) or new work.

Size: 0a (DOCS-5, DOCS-4, doc edits) 1 h, docs only; 0b (b, c, the test, the data edits) 2-3 h with the quick suite. `[THREAD]` for 0a, `[CODE]` for 0b.

---

## P1. Tooling: BUILD-11, BUILD-10, APP-41

### BUILD-11: Python on the PC and a stale calculator
Decision (recommended): **install Python 3.12 on the PC** (`winget install Python.Python.3.12`, then `python --version`), not port five scripts to Node. 01 already says to use `python` where `python3` is missing, and CI and the cloud workspace have Python.
1. After installing, `python tools/build_calculator.py` regenerates `web/calculator.html`. It is stale now: it holds one `fear` entry that `calculator.template.html` and the data no longer have (RULES-2). (Regeneration was run once in the cloud clone while reading and reverted; it works and writes about 163 KB.)
2. CI drift check in the `tests` job: `python3 tools/build_calculator.py && git diff --exit-code web/calculator.html`, with the failure message "run tools/build_calculator.py and commit web/calculator.html". A data edit that changes the calculator then needs the regenerated file in the same commit. Propose one sentence for 01 (Christian's OK).
3. `testsum.py`, `data.py`, `codemap.py` work on the PC again; threads there stop falling back to the cloud.

### BUILD-10: Robolectric jar cache
Cheap to do while `ci.yml` is open: an `actions/cache` step on `~/.m2/repository/org/robolectric` (key: hash of `app/build.gradle.kts`) before `:app:testDebugUnitTest`. The finding said "if it happens again"; doing it now costs six lines and removes the flake. If the cache saves nothing in two runs, remove it.

### APP-41: the generator writes a frame that does not exist
`tools/sprites/run96.py:8` has `"death": {"gone": 12}` for every model; the Pit Locust's death row has 11 frames, so `gone` must be 10 (fixed in `pit-locust.json` only; `SpriteAtlasTest` lines 33-35 check the imported JSON, not the generator). Fix: derive `gone` from the row's frame count (`frames - 1`) and assert `event < frames` before the generator writes its JSON; remove the "Known fix made on import" line from `tools/sprites/README.md`. Check: run the generator for the Pit Locust into a temporary folder and compare `death.events.gone` with 10. Retag `[TEAM] (art)` to `[CODE] (art)` (this account cannot change code). Before APP-37 and APP-42 P1.

Size: BUILD-11 + BUILD-10 + APP-41 about 0.5 day, `[CODE]`, one session on the PC (all three need Python or `ci.yml`). Christian's part: installing Python, 5 minutes.

---

## P2. Marker removal: SIM-19 part 1

**Rule.** The Black Grail compendium adds INFECTION MARKERS beside BLOOD MARKERS. Some texts remove "1 BLOOD or 1 INFECTION MARKER". The code removes Blood only in every removal site.

**Texts that name INFECTION (from the data JSON; read each on its book page first):** Gift of the Sacrament (Lazarist Prophet, Procession p.20; "1 BLOOD or 1 INFECTION MARKER", 3 on a Critical Success), Arise and be Healed! ACTION, School of Medicine (Secret of the House of Wisdom, p.22), Hegemon's Will (Dirge of the Lost Hegemon p.17; stays in SIM-13 but uses the helper), Parasite Host (done), and the Virtuous Rewards trigger (Tabot: "removes one or more BLOOD or INFECTION MARKERS"). Texts that say Blood only stay Blood only, with a test that pins it.

**Sites to change (read each text, then each site):** `GameSpecials.kt` 231 (Gift), 406 (Treat), 411 (Arise), 471 and 481 (Laying on of Hands), 508 (School of Medicine), 743 (What is Yours Is Mine); `GameFactions.kt` 219 (Knightly Code); `GameTurns.kt` 183 (REGENERATE).

**Design.**
1. `GameState.removeMarkers(t, n, kinds, by): Int` (kinds: BLOOD, INFECTION, EITHER) returns how many it removed, so `virtuousRewards` and the log can use the count. EITHER removes Infection first: it grows every Activation, and Parasite Host already does the same.
2. The marker locks (`presenceBlocks`, `markerLock`) stop Blood only; `addInfection` already says "rules that stop Blood Markers do not stop them": keep that for removal where the text says so.
3. No new prompt: with both kinds present, the engine picks Infection first. If Christian wants the choice, it is a screen (ask first).

**Tests (`MarkerRemovalTest`).** Gift on a model with Infection only removes 1 (3 on a Critical); Arise and School of Medicine as their text reads; a Blood-only text leaves Infection alone; Virtuous Rewards fires on an Infection removal; one slow whole-game seed with Black Grail against Procession keeps the invariants (`GameState.kt:657`).

Size 1 day. `[THREAD]`. Closes SIM-19 part 1 and SIM-13's "removal" leftover. Phone test: a Lazarist Prophet removes an Infection Marker from your own model (07).

---

## P3. Prompts: SIM-18, SIM-17, APP-40

One thread, in this order (engine first, then the cards, because the three share `InteractiveSession`, `Sidebar.kt` and `GameScreen.kt`).

### SIM-18: ask before using Blood Frenzy
Today `doFight` invokes it at the first Fight ACTION in which a model within 1" has Blood Markers (`GameAttacks.kt:388-391`; once per game through `usedUp`). The rule is "once during a game", and a human may want to keep it for a better fight.
- New chooser hook `bloodFrenzy(g, m): Boolean` (default true, the AI's behaviour today). `InteractiveSession` overrides it with `Prompt.BloodFrenzy(model, marked, withOdds, withoutOdds)`, asked where the automatic code runs now.
- Declining does not spend `usedUp`; it is not asked again in the same Activation (`act.frenzyDeclined`); asked again in later Activations while the condition holds.
- Options > In a match > "Ask me about Blood Frenzy", on by default, same pattern as `askEvade`. Recorded as a `Step` so Undo and Restart replay it.
- Card in the same style as `EvadeChoice` (Sidebar around 1339): "+1 DICE to its Melee Attacks this Activation", the chance to hit with and without it, **Use** / **Keep it**.
- Read the Naval Raiders text for the exact condition first: only BLOOD MARKERS count; Infection Markers do not.
- Tests (`BloodFrenzyPromptTest`): prompt only for a human side with the talisman and a Blood-marked model within 1"; Keep leaves it available; Use marks it spent; Undo replays; prompts off equals today's seeded play.

### SIM-17: Rapid Redeployment
- **a. Own cell.** Start with a failing test (`RapidRedeployHumanTest`): every redeployable model's own cell is in `redeployCells` when it is still legal. `redeployCells` takes only the model itself off `deployed`, then `allowedCells` filters with `g.crowded(cell, m)` and `g.fits`; read `crowded` (`GameState.kt:509`) first, the likely cause is the model's own position or the not-yet-moved friends blocking cells. The book says the side re-places its models, so the cleaner rule is to lift all of the side's redeployable models off the table first, then place them one by one (AI and human). Read the Defenders of the Iron Wall text to confirm; if it changes AI placement, run the slow suite.
- **b. AI Infiltrators ignore objectives.** `aiInfiltrate` (`Deployment.kt:196-219`) scores threat, safety, cover and nearness. Add an objective term using the AI's own `objectiveValue` (`Ai.kt:212`, now private: move it to a shared internal function), weighted by `vpPerObjectiveEachTurn`. Test (`InfiltratorObjectiveTest`): in a scenario with one objective far from the zone, over 50 seeds the infiltrator ends nearer the objective than with the term off. Run `FullGameStressTest` and `ScenarioTest`, and compare win rates over 200 seeded games before and after: report the shift (expected under 3 points).
- Phone test: a Defenders of the Iron Wall warband offers every model's own cell when redeploying.

### APP-40: show the charger's path while the evade card is up
`Prompt.EvadeChoice` carries `stay` and `evade` chances but no route. Add `chargePath: List<Pos>` from `GameState.travelPath` (APP-45 added it for evade routing): the charger's walk to the engage cell next to the target. 2D: a dotted line with an arrowhead in `Board.kt`'s overlay layer (look first at what `ChargeWrap` already draws). 3D: the same points through `TableCamera.project` in the Compose layer that draws the rings (APP-30 A2's approach). On `EvadeWhere` keep the path faded and tint the reachable cells as today. Test (`EvadePromptPathTest`): path starts at the charger, ends within 1" of the target, crosses no wall. Phone test: with the card up, a line runs from the charger to your Skirmisher.

Size: SIM-18 1 day, SIM-17 1 day, APP-40 0.5 day. About 2.5 days, `[THREAD]`. Each new card goes on APP-28's list of prompts to move into the H4 prompt sheet.

---

## P4. Already planned: how the new findings change them

- **APP-43** (finding; plan 2026-12-13-3d-projectiles-and-status-effects.md): E1's Infection icon closes SIM-19 part 2 (pips on the 2D token and the 3D standee). E0's list reads `act.bloodFrenzy`; build it after SIM-18 so "on" means "invoked", not "available". E2's pops make removals (P2) visible without more hooks.
- **APP-42** (finding): P1 launches shots on the sprite `fire` event frame; do APP-41 first so the bake no longer writes frames that do not exist.
- **MOVE-2** (backlog): its Deploy `at` step changes the cells type `Prompt.Deploy` carries; SIM-17 goes first.
- **MOVE-4, APP-46** (their leftovers, DOCS-5): unchanged, run from the movement plan.

---

## P5. SIM-21: Troop Flags and the HELD tag

The Troop Flag has LEADER but not the printed HELD tag (`rules.json:341`; `troop-flag-pride` at 2796 is Pride's own, item-info already says "Held"). HELD counts toward hands in `Loadout.violations` and in the Builder summary ("held n"), so adding it can make a saved warband invalid.
1. Scan first: `templates.json` has no Troop Flag (0 matches), so the six samples and printed lists are safe; the Variants that require it are `troop-flag-pride` (check its HELD count).
2. Add HELD to `troop-flag` and run `RosterTest`, `WarbandRulesTest`, `TemplatesTest`, `BuilderOptionsTest`, `ModelProfileTest`, and `CourtBuilderTest` (lines 79-82 build `praetor+troop-flag` and `hell-knight+troop-flag`: with HELD, "both hands are full" (`Loadout.kt:101-105`) can fire if the model's own weapon needs two hands; read the Court kit lists on their book pages before deciding whether the test or the data moves).
3. Saved warbands live only on phones (`RosterStore`). Check what the Builder does with a saved roster that fails validation (it shows the errors; verify it does not delete). If it only shows errors, accept the change and add one line to the release notes.
**Decision for Christian:** recommended yes (the printed tag decides hands). Size 0.5 day, `[CODE]`, after DOCS-3 (the same Troop Flag warning).

## P6. SIM-20: campaign-only rules
Nine rules wait for a campaign mode (Tormentor Chains, three Patrons, Battle Scar, Hallowed Anchorite, Quartermaster, Specialist Force, Mammonite Trade Network, The Prince of Greed, Seek Exploration), the same family as BUILD-1 (backlog). **Decision for Christian:** recommended **no campaign mode for now**; keep them flagged and grouped under one CAMPAIGN heading (BUILD-1's 30-minute step) and revisit when the single-game rules are done. No work item until he decides.

---

## Sizes and lanes

| Part | Findings | Size | Lane |
|---|---|---|---|
| P0a | DOCS-5, DOCS-4, edits to 03, 07, 08 | 1 h | THREAD (docs) |
| P0b | DOCS-3 b, c, `NotSimulatedLabelsTest`, data edits | 2-3 h | CODE |
| P1 | BUILD-11, BUILD-10, APP-41 | 0.5 d | CODE (PC with Python) |
| P2 | SIM-19 part 1 (+ SIM-13's removal) | 1 d | THREAD |
| P3 | SIM-18, SIM-17, APP-40 | 2.5 d | THREAD |
| P4 | APP-43 (incl. SIM-19 part 2), APP-42 | 3 d + 2.75 d | THREAD, two threads, parallel |
| P5 | SIM-21 | 0.5 d | CODE (needs OK) |
| P6 | SIM-20 | decision | TEAM |

## Proposed backlog items (a thread moves them from 06 into "Planned" in 03, IDs unchanged)
- **DOCS-5** [THREAD], **DOCS-4** [THREAD], **DOCS-3** [CODE]: P0 (DOCS-3 with `NotSimulatedLabelsTest`; the 01 edit needs Christian's OK).
- **BUILD-11** [CODE] (also BUILD-10, APP-41 in one session): P1.
- **APP-41** [CODE] (art, retagged): P1, before APP-37 and APP-42.
- **SIM-19** [THREAD] (part 1 only; part 2 moves to APP-43 E1): P2 `MarkerRemovalTest`.
- **SIM-18** [THREAD], **SIM-17** [THREAD], **APP-40** [THREAD]: P3, one thread.
- **SIM-21** [CODE] (needs Christian's OK): P5.
- **SIM-20** [TEAM]: stays in 06 until Christian decides (P6).
- **APP-42**, **APP-43** (+ APP-44 in 07), **APP-36** left S5/S6, **APP-37**, **MOVE-4** and **APP-46** leftovers: moved by DOCS-5 / DOCS-4.
- New findings to add to 06 when DOCS-5 runs: the two MOVE-5 leftovers (safe-way-up check, ladder icon on drag routes).

## Amendment (2026-12-17, code)
**Recommended model:** APP-40 [Opus], SIM-17 [Opus], SIM-18 [Opus], SIM-19 [Opus], SIM-21 [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the tag its 08 entry records; the plan is done, so this is for reference.

## Execution log

### BUILD-11
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T07:35:36-05:00 | 2026-12-14T08:27:15-05:00 | 51m | 74d4792 | done |

Started 2026-12-14T07:35:36-05:00 · Resolved 2026-12-14T08:27:15-05:00 · Elapsed 51m · Active 51m

## Outcome (2026-12-14): BUILD-11
- **Intent:** Python on the PC so the repo's Python tools run there, a fresh `web/calculator.html` (it still held the removed FEAR entry, RULES-2), and a CI check that keeps it fresh.
- **Applied solution (74d4792):** Christian installed Python 3.12.10. `tools/build_calculator.py` regenerated the calculator from the committed data (in a temporary worktree, so Christian's uncommitted `rules.json` edits stayed out). Two small fixes inside the plan: the script now also writes `app/src/main/assets/calculator.html` (the copy the app loads, which was just as stale), and `book.py`, `codemap.py`, `data.py` and `testsum.py` set SIGPIPE only where it exists and print UTF-8 on Windows (on the PC they crashed at start, and piped output garbled accented text). The CI "Quick tests" job has a "Calculator is up to date" step that regenerates both copies and fails with "run tools/build_calculator.py and commit ...". 01 (Tokens: tools, and Essentials: Data) says Python 3.12 is on the PC and that a data edit commits the regenerated pages. Tests: quick suite and slow classes 1459 tests, 0 failed; CI run 49291778747 green with the new step passing.
- **Left out:** `tools/test_engine_js.cjs` has two stale costs (2 of 35 checks fail): TEST-3 (finding).
- **Phone test:** BUILD-11 (07).

### DOCS-3
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T15:21:21-05:00 | 2026-12-14T15:55:00-05:00 | 34m | 3814d26 | done |

Started 2026-12-14T15:21:21-05:00 · Resolved 2026-12-14T15:55:00-05:00 · Elapsed 34m · Active 34m

## Outcome (2026-12-14): DOCS-3
- **Intent:** the app and docs stop calling rules "not simulated" that the engine applies, and a test keeps it that way.
- **Applied solution (3814d26):** a, b, c as in the plan (d was done by DOCS-6). Labels cleared where the engine code exists; the Variants.kt note for Banner of Desert Wind (it has the LEADER tag) dropped; `Roster.kt` warns "no effect" for Unholy Trinket only. `NotSimulatedLabelsTest` has three tests; two allow-lists name the exceptions. Worked in a git worktree because Christian's uncommitted SIM-15 edits touch `Variants.kt` and `rules.json`; the calculator pages were regenerated. Quick suite 1380 tests with one load-related failure (TEST-5) that passes alone; slow classes green.
- **Left out (06):** DOCS-7 (22 UNMODELED items without a label), RULES-6 (Infernal Bomb and Putrid Spray labels with no UNMODELED tag), TEST-5.
- **Phone test:** none.

### BUILD-10
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T16:30:13-05:00 | 2026-12-14T16:56:00-05:00 | 26m | 2af9128 | done |

Started 2026-12-14T16:30:13-05:00 · Resolved 2026-12-14T16:56:00-05:00 · Elapsed 26m · Active 26m

## Outcome (2026-12-14): BUILD-10
- **Intent:** the app job stops downloading the Robolectric android-all jars from Maven on every run (the old download flake).
- **Applied solution (2af9128):** `actions/cache@v4` on `~/.m2/repository/org/robolectric`, key `robolectric-` plus the hash of `app/build.gradle.kts`, placed before `:app:testDebugUnitTest` in `ci.yml`. Run 49397771904: miss, saved 327 MB, run 15m 3s. Run 49401967507 (manual dispatch, same commit): hit restored in 4 s, `:engine:test FROM-CACHE`, whole run about 2m 10s. `-PtestForks=2` untouched.
- **Left out:** the plan said to remove the step if two runs show no saving; the time saving is about 3 s on the smoke tests, but the download is gone, so it stays.
- **Phone test:** none.

### APP-41
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14 (time not recorded) | 2026-12-14 (time not recorded) | not recorded | b5ed5ec | done (code); check: Pit Locust gone = 10 |
| 2 | 2026-12-14 (time not recorded) | 2026-12-14 (time not recorded) | not recorded | none yet | close-out (docs); commit and push held for Christian's OK |

## Outcome (2026-12-14)
APP-41 done: `bake.build` sets the death row's `gone` event to its last frame and checks every event against the frame count (b5ed5ec). Check: the Pit Locust generator gives 11 frames and `death.events.gone` = 10. Python packages Pillow, numpy and opencv-python-headless were installed on the PC for the bake.

### SIM-19
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T17:39:28-05:00 | 2026-12-14T18:19:20-05:00 | 39m | 7484016 | done (Opus) |

Started 2026-12-14T17:39:28-05:00 · Resolved 2026-12-14T18:19:20-05:00 · Elapsed 39m · Active 39m

## Outcome (2026-12-14): SIM-19
- **Intent:** rules that remove markers take Infection Markers only where their text names them (Black Grail p.6, Removing Infection Markers), so a Lazarist Prophet can cure a plagued model and a Medi-kit cannot.
- **Applied solution (7484016):** `GameState.removeMarkers(t, n, kinds, infectionN)` in `GameFactions.kt` with `MarkerKinds` BLOOD, MIX ("and/or": Infection first) and ONE_KIND ("N BLOOD or N INFECTION": Infection when the model has any), returning `MarkersRemoved` (counts and whether a lock held Blood Markers). Gift of the Sacrament (Procession p.20, ONE_KIND, offered for Infection alone), Arise and be Healed! (New Antioch pp.14, 16, 17, MIX), 'Ilm al-Mizan (Sultanate p.8, MIX; not in the plan's list, but its book text says "BLOOD MARKERS and/or INFECTION MARKERS") and School of Medicine (Sultanate p.22, 2 Blood or 1 Infection) use it; Treat, Laying on of Hands, Knightly Code (p.41) and REGENERATE (Rulebook p.27) stay Blood only, with comments citing the text. GOLEM and Disturbing Presence lock Blood Markers only (both texts say BLOOD). Virtuous Rewards fires on any removal. The AI values and the action previews and labels count what each rule can take. Arise still rolls its D3 when it did before, so seeded games keep their dice. Hegemon's Will stays in SIM-13 and can use the helper. `MarkerRemovalTest`: 12 quick tests (each rule, the lock, the Tabot) and one slow whole-game test (Black Grail against the Procession, 8 games, invariants after every action; Gift removed an Infection Marker once). Quick suite 1510 tests and the slow classes green; CI run 49414955894 green in 17m 8s.
- **Left out:** with both kinds on a model the engine picks Infection first, as the plan decided (no prompt). Greedy Hearts still takes only Blessing and Sin Markers (an AI choice, unchanged). SIM-19 part 2 (infection pips) is APP-43 E1.
- **Phone test:** SIM-19 (07).

### SIM-17
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T18:22:08-05:00 | 2026-12-14T18:35:47-05:00 | 14m | 38771c6, 6142909 (test adapted during the quick suite) | done (Opus); delivered with the P3 push, CI 49426891986 green |

Started 2026-12-14T18:22:08-05:00 · Resolved 2026-12-14T18:35:47-05:00 · Elapsed 14m · Active 14m

### SIM-18
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T18:35:47-05:00 | 2026-12-14T18:42:38-05:00 | 7m | 886d67c | done (Opus); delivered with the P3 push, CI 49426891986 green |

Started 2026-12-14T18:35:47-05:00 · Resolved 2026-12-14T18:42:38-05:00 · Elapsed 7m · Active 7m

### APP-40
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T18:42:38-05:00 | 2026-12-14T19:29:09-05:00 | 47m | 98d8e0a, f5ca6cc | done (Opus); includes the P3 quick suite, slow classes, app compile, push and CI 49426891986 (green, 16m 15s) |

Started 2026-12-14T18:42:38-05:00 · Resolved 2026-12-14T19:29:09-05:00 · Elapsed 47m · Active 47m

## Outcome (2026-12-14): SIM-17, SIM-18, APP-40 (P3)
Worked in a git worktree (branch `sim-17-prompts`), fast-forwarded into `main`. Quick suite 1404 tests and the slow classes (plus `SultanateTest`) green; app compile green; CI run 49426891986 green in 16m 15s (`:engine:test` ran in full, not FROM-CACHE).
- **SIM-17. Intent:** a human Defenders of the Iron Wall player may leave a model where it stands when redeploying, and the AI's Infiltrators care about objectives. **Applied (38771c6, 6142909):** the cause was `Deployment.zoneCells` and `rulesCells` counting the model itself as occupying its own cell; they now take an `except` model, and `redeployCells` always includes the model's own cell (Sultanate p.19: "you can redeploy any friendly model"; a friend placed later can make the cell fail the wholly-in-zone check, so staying put is added explicitly). The plan's "lift every model first" was not needed: the book redeploys model by model. `aiInfiltrate` adds `aiObjectiveValue` (moved out of `HeuristicAi`, shared) at weight 1/24. Tests: `RapidRedeployHumanTest` (own cell offered over 10 seeds; no friend's cell offered), `InfiltratorObjectiveTest` (50 seeds, Scenario I: summed distance to the nearest objective 138 with the term, 182 without; nearer in 19 seeds, farther in none; no change without objectives). `CourtTest`'s Forward Positions test now counts each model's own cell as free. **200 seeded games before/after** (Scenario I, real deployment, vs a Sultanate list): Assassins list 97-96-7 -> 105-94-1 (+4 points), Defenders list 79-107-14 -> 91-98-11 (+6 points; the AI's own redeploy can now keep a model's cell). The Defenders shift is above the plan's expected 3 points but within two standard errors of 200 games (about 3.5 points each).
- **SIM-18. Intent:** the once-a-game Blood Frenzy is the player's choice. **Applied (886d67c):** `BloodChooser.bloodFrenzy(g, m, t, w)` (default: invoke, the AI's behaviour); keeping it sets `act.frenzyDeclined` and does not spend it. `Prompt.BloodFrenzy` carries the bloodied models and the hit and Down-or-worse chances with and without it; `InteractiveSession.askBloodFrenzy` (copied on Undo/Restart; answers replay through `Step`). Only BLOOD MARKERS count (Naval Raiders p.17). App: a BLOOD FRENZY card (Use / Keep it) in the drawer, Options > "Ask me about Blood Frenzy" (on by default). Tests: `BloodFrenzyPromptTest` (7: hook, keep, use, asked again next Activation, Infection Markers do not count, the human prompt with chances, option off plays as before, Undo replays the answer); the six prompt bots answer the new prompt.
- **APP-40. Intent:** see where the enemy's charge will go while deciding to evade. **Applied (98d8e0a, f5ca6cc):** `Prompt.EvadeChoice` carries `chargePath` (charger's cell, then its `chargePlan` route to within 1" of the target), `chargeSplit` and `chargeNeed`; `EvadeWhere` carries the route too. The plan suggested `travelPath`; the charge plan is the route the charge really takes, so it is used instead. `RouteDraw` gained an arrowhead and a faded mode: on the card a dashed route with an arrow (2D map and 3D table), faded while the evade cell is picked. Test: `SkirmisherPromptTest` checks each card's route while it is up (starts at the charger, ends within 1" of the target, no wall cell), inside the existing evade games so the quick suite plays no extra games.
- **For APP-28 H4 (prompt sheet):** new drawer cards: Blood Frenzy (SIM-18); the evade card now has a map route (APP-40).
- **Left out:** nothing. Not verified on a device: the card layout and the route drawing (phone tests below).
- **Phone tests:** SIM-17, SIM-18, APP-40 (07); SIM-15's Blood Frenzy step updated for the card.

## Execution log (SIM-21)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-14T22:41:17-05:00 | 2026-12-14T23:09:01-05:00 | 28m | 1c6ed83 | done (Opus, tagged Sonnet) |

Started 2026-12-14T22:41:17-05:00 · Resolved 2026-12-14T23:09:01-05:00 · Elapsed 28m · Active 28m

## Outcome (2026-12-14): SIM-21
- **Intent:** the Troop Flag takes a hand, as its printed LEADER, HELD says (Rulebook p.41; HELD p.26).
- **Applied solution (1c6ed83):** HELD added to `troop-flag` and Pride's `troop-flag-pride` in `rules.json` (and to the generator line in `tools/court-sins.py`); calculator pages regenerated. The plan's scan was out of date: `templates.json` now has Troop Flags, and two templates broke the limit. The flag moved to another model at the same cost: Pride ranked host 900 (from the Hunter, whose bow is HELD, to the Hell Knight) and Choir of the deep 800 (from a Raider with a Submachine Gun to the Leviathal Chorus, who carries only a Trench Shield).
- **Tests:** `LoadoutTest.troopFlagIsHeld` (new). Three tests built a Praetor with its standard Pistol and Sword plus a flag, which the book does not allow, so the tests drop the Pistol. Quick suite with app tests and the slow classes: 0 failed.
- **Saved warbands:** `RosterStore.all` only reads the saved text and never validates or deletes, so a warband that breaks the limit stays and the Builder lists the error. Release note: a model with a Troop Flag can hold one 1-Handed Weapon or a Shield, not two Weapons or a 2-Handed one.
- **Choices made while Christian was away:** which model carries the flag in the two templates (above); both flags got the tag, since the Pride one is the same printed item.
- **Left out:** nothing. **Phone test:** none.
