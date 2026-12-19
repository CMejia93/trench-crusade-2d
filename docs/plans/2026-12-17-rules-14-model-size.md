# RULES-14: models drawn at their size (plan, gated)

Written against commit 3fbf1b8 (2026-12-17, Team account). No code changed.

**Lane / model / size:** [THREAD] [Opus] after the gate, 2-4 h depending on the option. **Gate:** Christian picks an option below (the base sizes do not give his ratios).

**Asked (Christian, 2026-12-17, Match screen review):** most models are drawn the same size whatever the unit; scale each model and its base ring from the base sizes the books give, checked against a Knight : Praetor : Saint of about 1 : 2 : 3; flag a mismatch before building.

## The mismatch (checked 2026-12-17)
Base sizes in `models.json` (from the books): Hell Knight 40mm, Praetor 50mm, Desecrated Saint 60mm: 1 : 1.25 : 1.5 across, not 1 : 2 : 3. And today's body height (`Geometry.bodyHeight`, `sim/Geometry.kt` ~52) is the picture's height *and* the Line-of-Sight height (decision 4: what the player sees is what LoS uses): width ∝ base, height = width × 1.6 below 50mm but × 1.25 from 50mm. So a Hell Knight is 2.30" tall, a Praetor 2.25" and a Saint 2.70": the Praetor is drawn *shorter* than the Knight. That is the visible bug.

## Options
- **A. Base sizes only.** One height factor for every base (drop the 1.25 step): Knight 2.30", Praetor 2.88", Saint 3.46" (1 : 1.25 : 1.5). Pictures and LoS change together (taller models see and are seen over more cover). Small: `bodyHeight`, the sprite sizes, LoS tests re-baselined.
- **B. A height per model in the data.** `heightIn` on the models that are big for their base (Praetor, Saint and other large models, from their miniatures), used by both the picture and LoS; the rest from the base as in A. Closest to the tabletop (LoS is the real miniature, Rulebook p.15). Larger: data for those models, tests.
- **C. Pictures only.** A draw scale per model for the picture; LoS stays as today. Gives 1 : 2 : 3 on screen, but breaks decision 4 (a model would be seen over a wall it cannot see over).

**Recommendation:** A now (fixes the shrunk 50mm models with one change), B later for the few miniatures much taller than their base. Not C.

## Steps (after the gate; written for A, extended for B)
1. `Geometry.bodyHeight(mm)` without the 50mm step; sprite sizes (`TableSprites.size`, `TableRenderer` ~515) follow it; the base ring (APP-81) already uses `baseMm`.
2. (B) `heightIn` in `models.json` for the listed models (script edit, calculator pages regenerated); `bodyHeight(model)` prefers it.
3. Re-baseline the LoS and cover tests whose numbers move (`SightTest`, `FocusSetTest`, `EyeCameraTest`) and note each in the Outcome.

## Tests
`ModelSizeTest`: the three reference models' heights; the LoS classes; the quick suite and the slow classes; app compile. 07: no new test.

Commit: `RULES: RULES-14 model height from base size`.

## Amendment (2026-12-17, RULES-14: gate cleared)
Christian decided (2026-12-17): heights come from `docs/model-heights-v1.1.md` (his reference, committed by him): one `recommended_mm` per unit for all 86 unit profiles, a table of size-changing upgrades (Zealot Strength, Machine Armour, Tank Palanquin, Craven Vassalage, the Takwin Homunculus formulas, Wings adding to the current height) and the excluded non-units (Salvage Golem, deployable terrain markers). This is option B with every model given a height, so options A and C and the step-1 change of `bodyHeight`'s base rule no longer hold; the base rule stays only as the fallback for a model the file does not list. The file's ratios (Hell Knight 49mm, Praetor 72mm, Desecrated Saint 82mm, about 1 : 1.5 : 1.7) replace the 1 : 2 : 3 sanity check: the file wins. Size: 3-5 h.

Steps, replacing the plan's steps:
1. A script (outside the build, `tools/`) reads the file's tables and maps each `unit` to its `models.json` ids (variants and composite keys included; report every row it cannot map and every model without a row, and stop for Christian if any are left); it writes `heightMm` (the `recommended_mm`) into `models.json` with the round-trip format and regenerates the calculator pages.
2. Upgrades: the size-changing rows become data on the upgrade or formula (`SET-HEIGHT-MM:` like `SET-MM:` in `GameData.kt` ~61; Wings `ADD-HEIGHT-MM:`), applied where `baseMm` is set today.
3. `Geometry.bodyHeight` takes the model: `heightMm / 25.4` inches when set, the base rule otherwise; every caller (Line of Sight, eye height, Elevated Position, sprite size via `TableSprites.size`, `FocusSet`, `EyeCamera`) passes the model or its height. Tank Palanquin's +3" for Elevated Position stays the rule it is today (it is a rule, not the picture's height): check it is not counted twice.
4. Picture width keeps following the base; the picture's height is the model's height, so tall miniatures on small bases look tall.
5. Re-baseline the LoS and cover tests whose numbers move (`SightTest`, `FocusSetTest`, `EyeCameraTest`, the slow whole-game classes' fixed seeds if any change), each noted in the Outcome. Heights in the file are true miniature heights, so most humans get a little shorter than today's 2.30" Knight (49mm = 1.93"): note the overall change.

Tests: `ModelHeightTest` (new): the three reference models, one upgrade (Machine Armour), one formula (Wings), the fallback; `BuilderOptionsTest`, `ModelProfileTest`, the LoS classes, the quick suite and the slow classes; app compile.

## Amendment (2026-12-19, APP-146)
APP-146 (backlog, placed below this item) redraws every sprite sheet at 128 x 128 px frames, and 96 and 128 px sheets are mixed while its parts land. What changes here: wherever step 3 or step 4 sizes a picture, work in inches for each frame (`SheetSprites.FRAME_INCHES`) and read `frameWidth`, `frameHeight` and `anchor` from the sheet's atlas. Never use a 96 px count, so the 128 px sheets drop in with no change here. `docs/model-heights-v1.1.md` lists the Lion of Jabir as `quadruped` (38 mm) and the Brazen Bull as `construct` (70 mm). Christian has since said both are humanoid homunculi (2026-12-18), and APP-146 P2 redraws them that way. The heights stay as written unless Christian gives new ones: they are his reference, and a hunched 50 mm Lion stands about that tall anyway. Nothing else changes.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
