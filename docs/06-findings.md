# Findings backlog: what agents find (input for plans, not executable)

**What goes here.** Any task, fix, bug, gap or follow-up that an agent (a thread, Claude Code on the PC, or the coordinator) finds while working, including "not simulated" rules from audits and problems a phone test turns up. A new phone test (a check Christian must do on the phone) goes into `07-phone-tests.md` instead. Agents never add items to `03-backlog.md`; they add them here.

**Not executable.** Nothing in this file is run as it stands. The Team account reads it (from the repo's `docs/06-findings.md` mirror) and writes plans in `docs/plans/`. When a plan for a finding is committed, a thread moves the item from here into "Planned" in 03 with the same ID and names the plan. Until then the item waits, however small it is.

**Format.** One line per finding: `- **ID** [TAG] (where found): short description.`
- **ID**: the section prefix plus the next free number below (sections as in 03: RULES, SIM, BUILDER, APP, MOVE, SCENARIOS, BUILD, TEST, DOCS); bump the number when you use it. IDs are shared with 03 and 07 and never reused.
- **[TAG]**: the suggested run lane, `[CODE]`, `[THREAD]`, `[PHONE]` or `[TEAM]`, as defined in 03.
- **Where found**: the commit, file and line, test, thread or phone check where it showed up.
- **Description**: what is wrong or missing and, if known, the likely cause or fix, in a sentence or two. The plan holds the detail.

Add findings once, at the end of a task, with the other project docs (01-conventions.md, "Project docs: write once, at the end"), and re-read this file first. If a finding is already listed, add to that line instead of making a new one. Remove a finding only when it moves to 03, or when Christian or the Team account drops it (say why in the commit message).

Next free: APP-58, BUILDER-17, SIM-23, RULES-6, MOVE-6, SCENARIOS-3, BUILD-12, TEST-3, DOCS-6.

## Findings
- **SIM-20** [TEAM] (campaign) (PLAN-CHAIN, end of chain): rules that need a campaign mode and stay flagged: Tormentor Chains, Patrons (Followers of Saint Patrick, Followers of Saint Lazarus, Bank of Mammon), Battle Scar, Hallowed Anchorite, Quartermaster (BUILD-1 step 2), Specialist Force, Mammonite Trade Network, The Prince of Greed, Seek Exploration.
- **SIM-22** [CODE] (PLAN-CHAIN thread, 2026-12-13, from SIM-2 batch 6): a screen for a human player's Broken on the Wheel choice (which Trench Pilgrim, Leper-Pilgrim or Ecclesiastic Prisoner to break on the Anchorite Shrine's wheel, or none). The engine hook is there (`AltarHooks.breakOnWheel`, before deployment); today a human side gets the AI's rule (break the cheapest Ecclesiastic Prisoner, never a Pilgrim). Needs Christian's OK for a new screen (01).
- **APP-45** [CODE] (done 2026-12-13, see 08) (Christian, PLAN-CHAIN thread, 2026-12-13): in 3D your own moves are cut to a straight 300 ms glide after the 250 ms beat (through walls, too fast); FLYING pops onto walls. Plan: `docs/plans/2026-12-13-movement-and-screen-fixes.md`.
- **MOVE-4** [THREAD] (Christian, same date): a base must stand on the level holding more than half of it (Rulebook p.15), not the level under its centre (the Sorcerer on ledges); scan for similar refusals. Plan: same file.
- **MOVE-5** [THREAD] (Christian, same date): ladders and rugged walls that non-flying models climb with no Risky roll (Rulebook p.19). Plan: same file.
- **APP-46** [CODE] (Christian, same date): rotate the 3D camera with a two-finger twist or two-thumb drag. Plan: same file.
- **APP-47** [CODE] (Christian, same date): the tactical HUD (APP-28) is built only as an off-by-default preview, so the screen-space fix "took no effect"; turn it on by default, then APP-28 H3-H7. Plan: same file.
- **APP-57** [CODE] (MOVE-2 close-out, 2026-12-13): deployment is by tap, so the exact ¼" point the engine now accepts for a deployment (`InteractiveSession.deploy(model, at, pt)`) is not offered in the app; a drag-to-deploy ghost like the Move drag would use it.
