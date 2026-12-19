# BUILDER-10, BUILD-4, BUILD-5, DOCS-2: findings that are already done or are notes (plan)

Written against commit 46a77e2 (2026-12-13, Team account). No code changed. Lane: DOCS.

These four were the only findings in `06-findings.md` without a plan. Each was checked against the code and docs at 46a77e2, and none needs code work. The plan is to retire them: one entry each at the end of `docs/fixed-bugs.md`, no item in 03. This was done in the same commit as the plan, when every finding was moved into 03.

## BUILDER-10: Alchemical Formulas listed under Equipment
- Finding: the Takwin Homunculus's Alchemical Formulas (Sultanate p.25) are neither Battlekit nor abilities, but the Builder listed them under Equipment. Left as is on 2026-12-10.
- Check: d2de5b6 ("Goetic Powers and other power lists are classes of their own") added `PowerClass.FORMULA` ("Alchemical Formulas") in `engine/.../roster/PowerClass.kt:17-18`, and `Roster.kt:793-801` validates them. Phone test BUILDER-15 step 2 (`07-phone-tests.md`) checks that the Homunculus shows "Alchemical Formulas" and not Equipment.
- Action: retire as done in d2de5b6. If the phone test fails, Christian logs a new finding.

## BUILD-4 and BUILD-5: sandbox notes (no Android SDK, no Gradle cache)
- Finding: a fresh sandbox may have no `/opt/android-sdk`, and a sandbox-built APK is signed with a different key from a PC build (BUILD-4). A fresh sandbox has no Gradle cache, so use the installed `gradle`, not `--offline`, and retry when Maven Central answers 429 (BUILD-5).
- Check: both notes are already in `docs/agent-reference.md` ("Android SDK: agents do not install it", line 6; the quick suite line, line 61) and summed up in `docs/01-conventions.md` "Essentials". These are standing instructions, not tasks.
- Action: retire both. The one part that is not written down yet is the different signing key; it belongs to BUILD-3b (signed release), whose plan already covers keys.

## DOCS-2: APP-22 and APP-34 in 03 do not name their plans
- Check: both plans exist. APP-22 is in `docs/plans/2026-12-12-3d-camera-45-degree-steps.md` and APP-34 in `docs/plans/2026-12-12-3d-camera-direction.md`.
- Action: add "Plan: ..." to both lines in 03 (done in this commit), then retire DOCS-2.

## Proposed backlog changes
None. All four retire, and 06 ends with no open findings.

## Amendment (2026-12-17, code)
**Recommended model:** [Haiku]. Christian (2026-12-17): every plan states the model to start it with; the plan was done before model tags existed (2026-12-14); this tag is set now by the 01 rule ("Every backlog item has a model tag"), for reference.
