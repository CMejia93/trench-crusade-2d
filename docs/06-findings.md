# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The Team account owns planning (Christian, 2026-12-14): when it turns a finding into a plan it does all three in the same commit: (1) writes the plan in `docs/plans/<yyyy-mm-dd>-<id>-<topic>.md` under the item's ID; (2) ranks the new plans and appends them to the end of 03 ("Appended plans"; same ID and tag, naming the plan; no chains); (3) deletes the item from this file. A finding is never listed in both 06 and 03. Claude Code on the PC runs only items in 03 that have a plan in `docs/plans/`; an item still here waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 03.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.
- **Blockers and side effects** (Christian, 2026-12-14): a finding that breaks the plan being run gets `[BLOCKER]` after its lane tag; a finding that changes later 03 items ends with `Affects: <IDs>.` Write either one when the thread pauses or finds it, not later. Example: `- **SIM-23** [THREAD] [BLOCKER] (SIM-13 step 4, GameState.kt:812): markers are stored per model, not per base; the plan assumed per base. Affects: SIM-13, APP-43.` The procedure is in `01-conventions.md`, "A finding that disrupts the plan or later work".

Add findings once, at the end of a task, with the other project docs (01-conventions.md, "Project docs: write once, at the end"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the Team account drops it (say why in the commit message).

Next free: APP-68, BUILDER-24, SIM-27, RULES-7, MOVE-9, SCENARIOS-3, BUILD-17, TEST-11, DOCS-9.

## Findings
- **TEST-10** [CODE] [Sonnet] (Team account, SIM-26/MOVE-8 planning, GameState.kt:756): `invariantViolations()` checks models on the same cell and bases in terrain, but not two bases overlapping on neighbouring cells (a 60mm base reaches into the next cell), so overlaps like the one behind MOVE-8 pass every invariant test. Add a base-overlap check (`Geometry.gap < -EPS` between models on the table) once MOVE-8 is done, and see how many seeded games it turns red before keeping it.
