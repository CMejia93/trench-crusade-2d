# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The planner owns planning (Christian, 2026-12-14; 01 "Who does what"): when it turns a finding into a plan it does all three in the same commit: (1) writes the plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md` under the item's ID; (2) places each new plan in 03 by how critical it is (same ID and tags, naming the plan; no chains; rule in `docs/00-team-conventions.md`); (3) deletes the item from this file. A finding is never listed in both 06 and 03. Claude Code on the PC runs only items in 03 that have a plan in `docs/plans/`; an item still here waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 01 ("IDs and tags"); the planner adds the model tag when it plans it.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.
- **Blockers and side effects** (Christian, 2026-12-14): a finding that breaks the plan being run gets `[BLOCKER]` after its lane tag; a finding that changes later 03 items ends with `Affects: <IDs>.` Write either one when the thread pauses or finds it, not later. Example: `- **SIM-23** [THREAD] [BLOCKER] (SIM-13 step 4, GameState.kt:812): markers are stored per model, not per base; the plan assumed per base. Affects: SIM-13, APP-43.` The procedure is in `01-conventions.md`, "A finding that disrupts the plan or later work".

Add findings once, at the end of a task, with the other docs (05-code-conventions.md, "Writing the docs"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the planner drops it (say why in the commit message).

Next free: APP-143, BUILDER-24, SIM-38, RULES-16, MOVE-14, SCENARIOS-5, BUILD-26, TEST-12, DOCS-11.

## Findings
- **SIM-37** [CODE] (SCENARIOS-4 planning, 2026-12-18, Rulebook p.79): the Suicidal Bravery Glorious Deed of Scenario I ("A friendly model successfully charges two models with the same charge move") cannot score: a charge engages one target. Shown greyed as "not in this app" in the deeds table (APP-126).
- **BUILD-25** [CODE] (BUILD-19 Outcome, 2026-12-18): the floor of a data pick in `quicktest.py` is the classes that walk a whole data file in the test map: 63 for `models.json`, 40 for `weapons.json`, 35 for `rules.json` (the Builder, roster, template and text tests, through `data.models.values` and the like), about 4.5 min of class time for any weapon or rule change. Walks that only need one faction's entries (a per-faction index in `GameData`, recorded per entry) would cut that; worth it only if data edits stay common.
- **APP-120** [THREAD] (web port plan, 2026-12-18, `docs/plans/2026-12-18-app-116-web-port.md`): the 3D table on the web; the web port shows the 2D board only. Filament has a WebGL2 build but `TableRenderer` / `HdBoard` drive its Android Java API, so it needs a Kotlin/Wasm binding or a three.js renderer fed by `TableCamera` / `FxPose`. After BUILD-23.
- **BUILD-24** [THREAD] (web port plan, 2026-12-18): retire `web/engine.js`, the hand-ported odds, by building `calculator.html` on the Wasm engine from BUILD-22, so the odds come from one engine too (and `tools/test_engine_js.cjs` goes with it). After BUILD-22.
