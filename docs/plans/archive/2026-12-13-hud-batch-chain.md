# Chain: HUD batch (APP-48 to APP-53), 2026-12-13

Written against commit 71926d8 by the Team account, asked by Christian.

A **chain** is the order in which plans are executed (definition in `01-conventions.md`, "Chains"). 03 lists this chain's items in this order,
and threads take them in this order: the first step that is not done, unless its gate is unanswered or the step it waits for is not done.

## Order

| Step | Item (backlog) | Plan in `docs/plans/` | Lane, size | Waits for | Gate (answer before starting) |
|---|---|---|---|---|---|
| 1 | APP-48 camera controls to the upper left | `2026-12-13-app-48-hud-camera-controls.md` | CODE, 0.5 d | none | none (Classic layout keeps its own buttons until APP-28 H7) |
| 2 | APP-49 roll strip placed away from the action | `2026-12-13-app-49-roll-strip.md` | CODE, 1 d | step 1 | none |
| 3 | APP-51 rolling dice in step with the attack | `2026-12-13-app-51-dice-animation.md` | THREAD, 1.5 d | step 2 | answered: own attacks about 2.6 s at pace 1 (it is the request) |
| 4 | APP-53 model sheet | `2026-12-13-app-53-model-sheet.md` | CODE, 1 d | step 1 | none |
| 5 | APP-52 roll history | `2026-12-13-app-52-roll-history.md` | CODE, 1 d | none | none |
| 6 | APP-50 see-through terrain | `2026-12-13-app-50-see-through-terrain.md` | THREAD, 2.5 d | none | answered: matc 1.75.1 may be downloaded; v1 stipple and lost shadows near the focus accepted, judged on the phone |
| 7 | APP-54 phone check of steps 1-6 | 07 | PHONE | steps 1-6 | none |
About 7.5 days of work.

Why this order: step 1 frees the right edge and fixes the HUD rectangles the others place things around, and it is the smallest; step 2 is
the annoyance seen in every attack and builds the strip step 3 animates; step 3 sets the strike timeline (`FxTiming.DICE_MS`) that APP-42 and
APP-43 should follow; steps 4 and 5 are new screens that link to each other; step 6 is the largest and most separate (a shader and a
material rebuild), so a problem there blocks nothing else.

## Links to other work
- This chain runs **before** the findings-batch chain (Christian, 2026-12-13). So step 3 sets the strike timeline, and APP-42 / APP-43
  (findings-batch chain, steps 6-7) put their impact times on it later.
- APP-28 H4 / H6 / H7 (backlog) change the same HUD code in `GameScreen.kt`: run them before step 1 or after step 5, not in between. H7
  (deleting the Classic panels) is simplest after this chain.
- Step 4's "All…" link opens step 5's roll history: whichever runs second adds the link.
- Step 6 makes APP-34 (backlog) optional, not obsolete.

## Starter block (the same for every step)
Paste as the first message of a new conversation inside this project, after the usual PC prep in 04. Name it `UI: <item ID and title>`.

> Read the project docs 01-conventions.md, 02-audit-status.md and 03-backlog.md. Do the Session setup in 01-conventions.md (this chain touches
> `app/`: run the PC app compile after every change). Task: the next step of the chain `docs/plans/archive/2026-12-13-hud-batch-chain.md`: the first
> step not yet in 08 whose "waits for" steps are done. Say which step you are taking. Execute its plan as written, with the tests it names;
> quick suite and the slow classes when the engine changed, the app compile, commit and deliver. Tell me what you could not verify on a
> device. Add that item's steps to APP-54 in 07, close the item as 01 says (Outcome in its plan, 03 → 08), and write 03, 07 and 08 once.

## Done means
- APP-48 to APP-53 are in 08, each plan with its Outcome section.
- `HudPlacementTest`, `FocusSetTest`, `RollHistoryTest` and the extended `CameraDirectorTest`, `FxTimingTest`, `FxPoseTest` are green in CI.
- APP-54 in 07 holds numbered steps for all six items, and Christian has run it.

## Amendment (2026-12-17, code)
**Recommended model:** [Opus]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
