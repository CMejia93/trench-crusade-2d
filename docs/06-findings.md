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

Next free: APP-239, BUILDER-31, SIM-60, RULES-30, MOVE-23, SCENARIOS-19, BUILD-38, TEST-23, DOCS-17.

## Findings
- **APP-238** [CODE] [QUICK] [Sonnet] (Batch A of 2026-12-25, APP-235): in the "how is this calculated" panel of a rolled Risky Success Roll, Lustful, Leeching Presence and Unholy Hymns show twice: in the calculation (since APP-235) and again in the adjustments made at the table (`testDice`'s `rollNote`). The dice rolled are right. Fix: in `GameState.rollExplanation`, when `base` is given, leave out the notes of these three rules that a line of `base` already names; a roll without `base` keeps them. Test: in `RollExplanationOrderTest`, a Dash under each of the three shows its rule once with the right dice, and a roll without `base` still shows it.
