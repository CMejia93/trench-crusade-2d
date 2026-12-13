# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The Team account reads it (from the repo's `docs/06-findings.md` mirror) and writes plans in `docs/plans/`. When a plan for a finding is committed, a thread moves the item from here into "Planned" in 03 with the same ID and names the plan. Until then the item waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 03.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.

Add findings once, at the end of a task, with the other project docs (01-conventions.md, "Project docs: write once, at the end"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the Team account drops it (say why in the commit message).

Next free: APP-57, BUILDER-17, SIM-22, RULES-6, MOVE-6, SCENARIOS-3, BUILD-12, TEST-3, DOCS-6.

## Findings
- **SIM-17** [CODE] (PLAN-CHAIN, SIM-8 at 08b700a): Rapid Redeployment for a human does not offer the model's own cell (it is still standing there), and the AI's Infiltrator placement scores threat and safety but not objectives.
- **APP-40** [THREAD] (PLAN-CHAIN, SIM-7 at 06219a7): while the "Your Skirmisher is charged: evade?" card is up, the charger's path is not drawn on the map, so the player judges the evade blind.
- **SIM-18** [THREAD] (PLAN-CHAIN, SIM-15 at f47cb3f): Blood Frenzy is applied automatically the first time it can be; a human gets no prompt to keep it for later.
- **SIM-19** [CODE] (PLAN-CHAIN, SIM-13 at 901ace1): rules that remove Blood Markers (Gift of the Sacrament, Arise and Be Healed and others) still remove Blood only; read each text for INFECTION MARKERS. Also: no infection pips on the 2D map or in 3D (only the unit panel pill).
- **SIM-20** [TEAM] (campaign) (PLAN-CHAIN, end of chain): rules that need a campaign mode and stay flagged: Tormentor Chains, Patrons (Followers of Saint Patrick, Followers of Saint Lazarus, Bank of Mammon), Battle Scar, Hallowed Anchorite, Quartermaster (BUILD-1 step 2), Specialist Force, Mammonite Trade Network, The Prince of Greed, Seek Exploration.
- **SIM-21** [CODE] (PLAN-CHAIN, SIM-6 at b406301): the Troop Flags got the LEADER tag but not the printed HELD tag, because HELD changes the Builder's hand count and could reject saved warbands; needs Christian's OK.
- **BUILD-10** [CODE] (PLAN-CHAIN, CI for 06219a7): the Robolectric smoke tests once failed to download android-all from Maven (a rerun passed); if it happens again, cache the Robolectric jars in CI.
- **BUILD-11** [TEAM] (PLAN-CHAIN, whole chain): Python is not installed on the PC, so `tools/testsum.py`, `tools/data.py`, `tools/codemap.py` and `tools/build_calculator.py` cannot run there; `web/calculator.html` was not regenerated after RULES-2 (it still lists the dead `fear` entry). Install Python, or port the helpers to Node.
- **DOCS-3** [CODE] (PLAN-CHAIN, BUILD-7 and SIM-12): `01-conventions.md`'s note about the ui-test dependencies is stale since BUILD-7 (change needs Christian's OK); `docs/not-simulated-flags-v1.1.md` still lists Berserker, Loose Formation, Melt Armour and Vanguard Forces, which the engine simulates (read at 6560267). Also (Team, 36692bf): `item-info.json:2584` still says "Blood Frenzy (not simulated)" (simulated since SIM-15 batch 1; 46 info entries carry the label against 28 `"sim": false` flags) and `Roster.kt:759` warns that `troop-flag` "has no effect in the simulator" (SIM-6 made it a LEADER for Morale). Plan: `docs/plans/2026-12-13-findings-batch-plans.md` P0.
- **DOCS-4** [TEAM] (PLAN-CHAIN, APP-36): the APP-36 plan's proposed items (APP-36, APP-37, APP-38) were never moved into 03; APP-36 S0-S4 are done (7b9728e, see the plan's Progress section), S5 is the phone check (APP-38), S6 optional.
- **APP-41** [CODE] (art) (PLAN-CHAIN, APP-36 at 7b9728e): the sprite generator writes the Pit Locust's death `gone` event on frame 12 of an 11-frame row (fixed in the imported JSON only); fix it in `tools/sprites/run96.py` before the next bake.
- **APP-42** [THREAD] (Christian, PLAN-CHAIN thread, 2026-12-13): 3D projectiles for firearms and spells (shots and spell orbs that fly across the 3D table, hidden by walls, landing on `impactAt`). Plan: `docs/plans/2026-12-13-3d-projectiles-and-status-effects.md`.
- **APP-43** [THREAD] (Christian, PLAN-CHAIN thread, 2026-12-13): show status effects on models (Aim, Blessing, Raining Blood, Black Heart and the rest) as icons and pops played once (no lasting 3D look; the AI's Black Heart shown as a small self-buff pop). Plan: same file. Phone check for both: APP-44.
- **APP-45** [CODE] (done 2026-12-13, see 08) (Christian, PLAN-CHAIN thread, 2026-12-13): in 3D your own moves are cut to a straight 300 ms glide after the 250 ms beat (through walls, too fast); FLYING pops onto walls. Plan: `docs/plans/2026-12-13-movement-and-screen-fixes.md`.
- **MOVE-4** [THREAD] (Christian, same date): a base must stand on the level holding more than half of it (Rulebook p.15), not the level under its centre (the Sorcerer on ledges); scan for similar refusals. Plan: same file.
- **MOVE-5** [THREAD] (Christian, same date): ladders and rugged walls that non-flying models climb with no Risky roll (Rulebook p.19). Plan: same file.
- **APP-46** [CODE] (Christian, same date): rotate the 3D camera with a two-finger twist or two-thumb drag. Plan: same file.
- **APP-47** [CODE] (Christian, same date): the tactical HUD (APP-28) is built only as an off-by-default preview, so the screen-space fix "took no effect"; turn it on by default, then APP-28 H3-H7. Plan: same file.
- **DOCS-5** [THREAD] (Team account, 2026-12-13, at 36692bf): 06 and 03 are behind the code: APP-45 and MOVE-5 (243c011) are built, MOVE-4 (84a5e81), APP-46 (be3108f) and APP-47 step 1 (be3108f) are built in part, yet MOVE-4, MOVE-5, APP-46 and APP-47 are in neither 03 nor 08, and APP-42 and APP-43 (planned) were never moved into 03. Plan: `docs/plans/2026-12-13-findings-batch-plans.md` P0.
- **APP-55** [CODE] (Christian, Team account, 2026-12-13, at 4c0ce41): no Library in the app; add a menu entry with the game's PDFs as a cover gallery to read in the app, save a copy or share (PDFs imported by the player; download only if approved, since the PDFs may not be committed). Plan: `docs/plans/2026-12-13-pdf-library.md`. Phone check: APP-56 (reserved for 07).
