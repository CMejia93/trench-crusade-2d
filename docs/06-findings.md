# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The Team account reads it (from the repo's `docs/06-findings.md` mirror) and writes plans in `docs/plans/`. When a plan for a finding is committed, a thread moves the item from here into "Planned" in 03 with the same ID and names the plan. Until then the item waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 03.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.

Add findings once, at the end of a task, with the other project docs (01-conventions.md, "Project docs: write once, at the end"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the Team account drops it (say why in the commit message).

Next free: APP-40, BUILDER-17, SIM-17, RULES-6, MOVE-4, SCENARIOS-3, BUILD-10, TEST-3, DOCS-3.

## Findings
- **APP-39** [THREAD] (Christian, phone, 2026-12-13; read at 0243bc4): actions lag behind the tap: a Dash starts late, and after it the Dash option stays on before the shoot and charge targets appear. Likely: the 2D view waits out your own animation (about 1.6 s for 6"), and the next prompt (odds and charge plans for every enemy) and a full `snapshot()` are built only after it. Plan: `docs/plans/2026-12-13-action-lag-and-off-turn-actions.md`, Part 1.
- **SIM-16** [THREAD] (Christian, phone, 2026-12-13; read at 0243bc4): an opponent's model takes an action while one of yours is activated. The engine has rule-backed reactions (free strikes on a Retreat or forced move, SKIRMISHER evade, Flower of Lytos, Time Slip) that the screen shows as the AI's turn with no rule named; a real out-of-turn action is not ruled out. Plan: same file, Part 2.
