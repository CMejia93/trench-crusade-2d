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

Next free: APP-59, BUILDER-21, SIM-23, RULES-6, MOVE-6, SCENARIOS-3, BUILD-15, TEST-5, DOCS-7.

## Findings
- **APP-58** [TEAM] (APP-51, 5c135c2, `play/Projectiles.kt` and `FxPose.impactAt`): the dice timeline already moves APP-42's projectiles (they land at `FxPose.impactAt`, now the hit dice's settle time) and holds the dice until impact for APP-13's followed shot (the strip's dice land with the shell). APP-42's "landing on APP-51's dice timeline" and APP-13's "holding the dice until impact" may only need a phone check; trim their plans. Affects: APP-42, APP-13.
- **TEST-3** [CODE] (BUILD-11, `tools/test_engine_js.cjs` line 27): the JS engine check expects `lion-of-jabir` 85 and `azeb-skirmisher` 40, but the data and `GameDataTest` say 75 and 35, so 2 of 35 checks fail at 97e6353. Update the two costs (and consider running the script in CI).
- **TEST-4** [CODE] (BUILD-12 step 0, quick suite on the PC 2026-12-14): five quick classes take 614 of the suite's 1249 summed seconds (BareTest 174 s, SkirmisherTest 150 s, HumanMoveStressTest 105 s, MapPickerTest 101 s, BuilderOptionsTest 84 s), and `tools/quicktest.py` falls back to the full suite for 8 of the last 10 sim commits. Tag the whole-game parts of the first four slow (or split them), keeping BuilderOptionsTest (an invariant) quick; Team decides what CI must still cover.
- **BUILD-13** [CODE] (APP-48 delivery, `tools/publish-apk.ps1` line 33): the version read from `app/build.gradle.kts` is cut at the first quote since BUILD-3a made `versionName` an expression, so history APKs are named `trench-crusade-sim-0.${providers.gradleProperty(-debug-<commit>.apk`. Take the version from the CI artifact name (`trench-crusade-sim-debug-<version>-<commit>.apk`) or compute it as `ci.yml` does.
