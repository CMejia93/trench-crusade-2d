# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The planner owns planning (Christian, 2026-12-14; 01 "Who does what"): when it turns a finding into a plan it does all three in the same commit: (1) writes the plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md` under the item's ID; (2) places each new plan in 03 by how critical it is (same ID and tags, naming the plan; no chains; rule in `docs/00-team-conventions.md`); (3) deletes the item from this file. A finding is never listed in both 06 and 03. Claude Code on the PC runs only items in 03 that have a plan in `docs/plans/`; an item still here waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 01 ("IDs and tags"); the planner adds the model tag when it plans it. A finding the planner marks `[QUICK]` (01, "Backlogs and the work queue") reads `- **ID** [CODE] [QUICK] [Sonnet] (where found): what is wrong. Fix: file and function, the change, the test.` and runs from here without a plan; the thread that fixes it deletes it and logs it in `docs/fixed-bugs.md`.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.
- **Blockers and side effects** (Christian, 2026-12-14): a finding that breaks the plan being run gets `[BLOCKER]` after its lane tag; a finding that changes later 03 items ends with `Affects: <IDs>.` Write either one when the thread pauses or finds it, not later. Example: `- **SIM-23** [THREAD] [BLOCKER] (SIM-13 step 4, GameState.kt:812): markers are stored per model, not per base; the plan assumed per base. Affects: SIM-13, APP-43.` The procedure is in `01-conventions.md`, "A finding that disrupts the plan or later work".

Add findings once, at the end of a task, with the other docs (05-code-conventions.md, "Writing the docs"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the planner drops it (say why in the commit message).

Next free: APP-240, BUILDER-33, SIM-61, RULES-38, MOVE-23, SCENARIOS-30, BUILD-38, TEST-25, DOCS-18.

## Findings
- **SIM-60** [THREAD] (SCENARIOS-22, `ScenarioTest`, 60 AI games of each scenario): the AI goes for objectives and its Marks' worth but not for the Glorious Deeds of II and XI: only Kill their Leaders and Back to the Mud were ever scored. It could send its Asset into the enemy zone late in the game (Linebreaker), let the Asset strike the Marks, shoot from one objective at a taller one, and value a Diving Charge's extra VP in XI.
- **BUILDER-32** [CODE] (BUILDER-24 P1, `TrenchCompanionExport.model`): the export writes a weapon a model carries twice only once (`distinctBy` name), and `TrenchCompanion.import` reads equipment into a set, so the second copy is lost both ways. The export now says so; to carry it, needs how a real Trench Companion file writes two copies.
- **TEST-24** [CODE] (CI run 51854832359 on `63418e59`, main after PR 251): `HudLayoutTest.deployRowHasATokenAndInfoPerModel` (app tests) failed once with "the row is gone" and passed on a re-run of the same commit; the change touched no HUD code. Likely flaky; find what the test waits for.
