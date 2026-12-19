# Chain for the pending findings batch: ranked steps and starter blocks (2026-12-13)

Written against commit 36692bf. For the personal account's working threads. **Runs after the HUD batch chain** (`2026-12-13-hud-batch-chain.md`; order set by Christian, 2026-12-13): steps 6-7 (APP-43, APP-42) put their impact times on APP-51's dice timeline. The plans are in `docs/plans/archive/2026-12-13-findings-batch-plans.md` (sections P0-P6); this file says **in what order, what gates each step, and what to paste**. Nothing here changes a rule: each step executes its plan section as written.

## Ranking

Ranked by what a step unblocks, then by how wrong the app is today, then by cost. Steps 1-2 are small and remove traps for everything after them.

| Rank | Step | Findings | Why here | Size | Lane |
|---|---|---|---|---|---|
| 1 | Board hygiene | DOCS-5, DOCS-4 | 03 and 06 are behind the code: MOVE-5 is built but listed nowhere, so a thread could build it again. Docs only. | 1 h | THREAD |
| 2 | Honest labels | DOCS-3 | The app tells players "not simulated" about rules the engine plays (Blood Frenzy), and warns that the Troop Flag does nothing. Adds a test so it cannot drift again. | 2-3 h | CODE |
| 3 | Tooling | BUILD-11, BUILD-10, APP-41 | Python on the PC makes every later thread cheaper; the stale `calculator.html` is fixed and CI keeps it fresh; APP-41 must precede APP-37 and APP-42. | 0.5 d | CODE |
| 4 | Marker removal | SIM-19 part 1 (+ SIM-13 left) | A rules error: Gift of the Sacrament and others cannot remove Infection Markers. Engine only, no screen. Feeds APP-43's pops. | 1 d | THREAD |
| 5 | Prompts | SIM-18, SIM-17, APP-40 | Three player-facing choices and one AI placement error; one thread because they share three files. | 2.5 d | THREAD |
| 6 | Status effects | APP-43 (+ SIM-19 part 2) | Biggest visible gain of the batch (icons, pops, infection pips). After 4 and 5 so its list reads final semantics. | 3 d | THREAD |
| 7 | Projectiles | APP-42 | Independent of step 6's other half; after APP-41. Can run in parallel with APP-43. | 2.75 d | THREAD |
| 8 | Troop Flag HELD | SIM-21 | Printed-tag fidelity; can invalidate saved warbands, so gated on Christian's OK. | 0.5 d | CODE |
| - | Campaign rules | SIM-20 | Decision only (recommended: no campaign mode now). | - | TEAM |

Already planned and not re-planned here: the MOVE-4 and APP-46 leftovers, APP-28 H4-H7, MOVE-2. They keep their place in 03's queue; the dependencies below say where they must not run before a step of this chain.

## Dependencies

```
1 Board hygiene --------> everything (03 must be true before a thread reads it)
2 Honest labels --------> 8 Troop Flag HELD (same Troop Flag warning)
3 Tooling (Python, APP-41) -> APP-37 (New Antioch bake), APP-42 launch frames
4 Marker removal -------> 6 APP-43 (removal pops), SIM-13 Part 3 (Hegemon's Will uses the helper)
5 Prompts: SIM-18 ------> 6 APP-43 (Blood Frenzy effect "on" = invoked)
5 Prompts: SIM-17 ------> MOVE-2 Deploy `at` (adapts to the new cells type)
5 Prompts: new cards ---> APP-28 H4 prompt sheet (list them for it)
```
One working tree at a time on the PC (01): run the steps in rank order. Steps 4 and 5 touch different files, so one of them may run as a cloud-only thread if two are wanted at once; its delivery then rebases onto the other's commits. Steps 6 (APP-43) and 7 (APP-42) share only the pooled light and may run in parallel threads.

## Gates (what to answer before the step starts)

| Step | Gate | Recommended answer |
|---|---|---|
| 2 | OK to edit `01-conventions.md` line 70 (ui-test dependencies are committed since BUILD-7). Also: is the uncommitted ` M app/build.gradle.kts` on the PC old work or new? | Yes to the edit; if the file is the old copy, restore it. |
| 3 | Install Python 3.12 on the PC (`winget install Python.Python.3.12`); OK for one sentence in 01 ("run `tools/build_calculator.py` and commit `web/calculator.html` after a data change"; CI fails otherwise). | Yes; yes. |
| 5 | None for SIM-17 or APP-40. SIM-18 is a screen: approved if "Use / Keep it" with the chances shown is what you want. | Approve. |
| 8 | HELD on the Troop Flag may make a saved warband show a "both hands are full" error. | Yes, add the printed tag. |
| - | SIM-20: plan a campaign mode now? | No; keep flagged and grouped (BUILD-1's step). |

## Decided by Christian (2026-12-13): all recommended answers taken
- Step 2: yes, edit `01-conventions.md` line 70 (wording in the plans, P0 d). If the uncommitted `app/build.gradle.kts` on the PC is the old test-dependency copy, restore it; if it is new work, ask first.
- Step 3: yes, install Python 3.12 on the PC (`winget install Python.Python.3.12`, Christian does it before starting the step); yes to the 01 sentence about running `tools/build_calculator.py` after a data change (CI fails otherwise).
- Step 5: the SIM-18 card ("Use" / "Keep it" with the chances shown) is approved.
- Step 8: yes, add the printed HELD tag to the Troop Flag (SIM-21 starts as soon as step 2 is done; no further question).
- SIM-20: no campaign mode for now; keep the rules flagged and grouped under one CAMPAIGN heading (BUILD-1's step); stays in 06.

## Starter blocks

Each block is pasted as the first message of a new conversation inside this project, after the usual PC prep in 04 (commit your changes, double-click `check-watch.bat`). Conversation names carry the lane prefix.

### Step 1: `Docs: board hygiene (DOCS-5, DOCS-4)`
> Done 2026-12-14 by DOCS-6 (Team account); see 08.
Read the project docs 01-conventions.md, 02-audit-status.md and 03-backlog.md. Do the Session setup in 01-conventions.md. Task: bring 03, 06, 07 and 08 in line with the code, as plan section P0 (DOCS-5 and DOCS-4) of `docs/plans/archive/2026-12-13-findings-batch-plans.md` says, (this chain's items are already in 03, moved by the Team account on 2026-12-13; move only what DOCS-5 and DOCS-4 find: MOVE-4, MOVE-5, APP-46, APP-47, APP-36 S5/S6, APP-37). Check each claim in the DOCS-5 table against `git log` and the code before writing it. Write APP-44 into 07 for APP-42 and APP-43. Add the two MOVE-5 leftovers to 06 as new findings. No code changes. Write 03, 06, 07 and 08 once, at the end. Report which IDs moved where.

### Step 2: `Rules: honest not-simulated labels (DOCS-3)`
Read the project docs 01-conventions.md, 02-audit-status.md and 03-backlog.md. Do the Session setup in 01-conventions.md. Task: DOCS-3, plan section P0b. Add `NotSimulatedLabelsTest` first and let it list the stale labels (the Blood Frenzy entry in `item-info.json` is one); fix the labels and `docs/not-simulated-flags-v1.1.md`; drop `troop-flag` from the "has no effect" warning in `Roster.kt` (SIM-6 made it a LEADER for Morale) and re-read the `notSimulated` lists in `Variants.kt`. Run `git diff app/build.gradle.kts` and tell me what it shows before touching 01. Edit 01-conventions.md line 70 only after I agree to the wording in the plan. Quick suite and the slow classes, then commit and deliver. Write 02 and 03 once.

### Step 3: `Build: Python, calculator and CI (BUILD-11, BUILD-10, APP-41)`
> BUILD-11 moved to `2026-12-14-findings-batch-2-chain.md` step 0 (Christian, 2026-12-14); this step keeps BUILD-10 and APP-41.
Read the project docs 01-conventions.md and 03-backlog.md. Do the Session setup in 01-conventions.md. Task: plan section P1. I have installed Python on the PC (answer `python --version` first; if it is missing, stop and tell me). Regenerate `web/calculator.html` with `tools/build_calculator.py` and check that only the dead `fear` entry changes; add the drift check and the Robolectric jar cache to `.github/workflows/ci.yml`; fix the `gone` frame in `tools/sprites/run96.py` as the plan says and check it against `pit-locust.json`. Wait for the CI run with `gh` and fix a red one (BUILD-8). No game or UI logic. Write 03 once.

### Step 4: `SIM: Infection Markers removal (SIM-19 part 1)`
Read 01-conventions.md, 02-audit-status.md and 03-backlog.md. Do the Session setup in 01-conventions.md. Scope: `engine/.../sim` and `dice`. Task: plan section P2 of `docs/plans/archive/2026-12-13-findings-batch-plans.md`. Read the compendium text of every rule that removes markers on its book page before changing its site (the list is in the plan; the books are in `rules/`); write `GameState.removeMarkers` and `MarkerRemovalTest`; Texts that say Blood only stay Blood only, with a test that pins it. Quick suite and the slow classes before committing and delivering. Remove the "Blood Markers only until INFECTION MARKERS are simulated" comment at `GameSpecials.kt:231` and the SIM-13 "left: removal" item; leave Hegemon's Will in SIM-13. Add the phone test for 07. Write 02, 03 and 07 once.

### Step 5: `SIM: Blood Frenzy prompt, Rapid Redeployment, evade path (SIM-18, SIM-17, APP-40)`
Read 01-conventions.md, 02-audit-status.md and 03-backlog.md. Do the Session setup in 01-conventions.md (this thread touches `app/`: request the PC app compile after every delivered change). Task: plan section P3, in this order: SIM-17 (failing test first, then the AI Infiltrator objective term, with the 200-game before/after comparison reported), SIM-18 (hook, prompt, Options switch, card; I approve the card as described), APP-40 (the `chargePath` field, the 2D and 3D line). New cards follow the existing prompt-card pattern; list them for APP-28 H4 in 03. Keep the engine as the single source of rules and the app free of game logic. Quick suite and the slow classes, the app compile, commit and deliver. Tell me what you could not verify on a device. Add phone tests SIM-17, SIM-18 and APP-40 to 07. Write 02, 03, 06 and 07 once.

### Step 6: `UI: status effects on models (APP-43, SIM-19 part 2)`
Read 01-conventions.md and 03-backlog.md. Do the Session setup in 01-conventions.md (touches `app/`). Task: APP-43 from `docs/plans/archive/2026-12-13-3d-projectiles-and-status-effects.md`, E0 to E3, with the changes in section P4 of the findings-batch plans: the Infection icon in E1 closes SIM-19 part 2 (pips on the 2D token and the 3D standee); the Blood Frenzy effect shows when it was invoked (SIM-18 is done). Effects play once, with no lasting 3D look; the AI's Black Heart is a small self-buff pop (decided 2026-12-13). Quick suite, app compile, commit and deliver. Phone test APP-44 (effects half) into 07. Write 02, 03 and 07 once.

### Step 7: `UI: 3D projectiles (APP-42)` (parallel with step 6)
Read 01-conventions.md and 03-backlog.md. Do the Session setup in 01-conventions.md (touches `app/`). Task: APP-42 from `docs/plans/archive/2026-12-13-3d-projectiles-and-status-effects.md`, P0 to P1 (P2 optional). APP-41 is done: launch shots on the sprite `fire` event frame. It replaces the ranged and spell part of APP-30 A2 in 03. Quick suite, app compile, commit and deliver; tell me the frame rate you could and could not check. Phone test APP-44 (projectile half) into 07. Write 02, 03 and 07 once.

### Step 8: `Builder: Troop Flag HELD tag (SIM-21)` (approved 2026-12-13)
Read 01-conventions.md and 03-backlog.md. Do the Session setup in 01-conventions.md (touches `app/` only for the saved-warband check). Task: plan section P5. Add HELD to `troop-flag`; run the five test classes the plan names plus `CourtBuilderTest`; show me every test that changes and why before editing a test. Check what the Builder does with a saved warband that now fails validation (it must show the error, not delete). Quick suite and the slow classes, commit and deliver. Write 03 once.

## Done means (the whole chain)
- 03 lists only true, planned work; 06 holds only SIM-20 and new findings.
- `NotSimulatedLabelsTest` and the calculator drift check are in CI and green.
- Phone tests in 07 for SIM-17, SIM-18, SIM-19 (Gift of the Sacrament), APP-40 and APP-44; Christian runs them in one session grouped by screen.
- Each step closes its plan items the way 01 says (an Outcome section in the plan, the item to 08).

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
