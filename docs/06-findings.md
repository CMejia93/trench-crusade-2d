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

Next free: APP-68, BUILDER-24, SIM-28, RULES-7, MOVE-9, SCENARIOS-3, BUILD-18, TEST-12, DOCS-9.

## Findings
- **BUILD-17** [CODE] (BUILD-16 thread, 2026-12-16, `engine/slow-shards.txt`, run 49694815058): re-balance the slow shards and try `-PtestForks=4` in `slow-tests.yml`. The repo is public, so runners are 4 vCPU / 16 GB and free; the workflow still passes `-PtestForks=2`. Run 4 shard times were 11.5 (0), 15.5 (1), 18 (2) and 10 (3) minutes, so any layout is fine, but a re-balance with 4 forks could take the run to about 10 minutes. Measure per-class times from the job logs (the logs do not say which fork ran what).
- **TEST-11** [THREAD] (BUILD-16 thread, 2026-12-16, `TemplateSynergyBase.kt`): the Court synergy test is the heaviest slow test: 864s of the 3281s local slow total, 20 seeded games for every Court template. Split into 4 classes it still took about 19 minutes per part on the old 2-core runners, so it does not scale with the split (a fixed cost or a few heavy templates). Not a recent regression: it was written that way on 2026-12-13 (BUILDER-16). Options: fewer games per template, or a smaller template sample; a design choice for the Team account. Also print per-template times to find the heavy ones.
