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

## Amendment (2026-12-19, code)
Sheet art (step 4) does not keep `FRAME_INCHES` per frame: a fixed inch count per frame draws each figure at whatever height its art happens to have, which is the bug this item fixes. Each frame is sized instead so that the figure in its idle row's first frame (its opaque pixels from the top down to the atlas `anchor`) stands as tall as the model (`SheetSprites.Cut.figurePx`, `frameInches`). It still reads `frameWidth`, `frameHeight` and `anchor` from the atlas and counts no 96 px anywhere, so APP-146's 128 px sheets drop in unchanged (the 2026-12-19 amendment's aim). `FRAME_INCHES` stays only as the fallback for art that cannot be measured. The art is scaled evenly (no stretching of pixel art), so the picture's width follows the art and not the base. Step 1: 15 warband-variant profiles have no row in the reference; Christian chose heights by analogy (2026-12-19), added to the reference as their own table.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-19T08:25:18-05:00 | 2026-12-19T08:56:21-05:00 | 31m | 4369c9d (PR 78) | done; stale check: small drift; amended |

Started 2026-12-19T08:25:18-05:00 · Resolved 2026-12-19T08:56:21-05:00 · Elapsed 31m · Active 31m

## Outcome (2026-12-19)
**Intent.** Most models were drawn the same size whatever the unit, and the 50mm models were drawn shorter than the 40mm Hell Knight. Each model should be drawn, and seen for Line of Sight, at its own height, taken from Christian's reference `docs/model-heights-v1.1.md`.

**Applied solution** (4369c9d, PR 78).
- Data: `heightMm` on all 114 `models.json` entries, written by `tools/model_heights.py`, which reads the reference's tables, maps units to ids (Glory suffixes, loadouts, the Prussian names checked against their New Antioch rows) and reports unmapped rows and models (`--check` only reports). The Trench Companion and The Dragon rows have no model in the simulator. 15 warband-variant profiles missing from the reference (Master Assassin, Dervish, the Azeb Kavass, Faris, Silahdar, Janissary Officer, the three Sipahi loadouts, Holy Warrior, Leper-Knight, Bereaved, Executor) got heights by analogy, as Christian chose on 2026-12-19. They are a table of their own in the reference.
- Upgrades: `SET-HEIGHT-MM:` (it never lowers a height) and `ADD-HEIGHT-MM:` in `GameData.model`, beside `SET-MM:`. Machine Armour 48, Zealot Strength 38, Tank Palanquin 75, Craven Vassalage 62, Inhuman Strength 40, Massive Size 60, Gargantuan Size 70, Wings +12, the Legionnaires 35, Martyr Penitent 34.
- Engine: `Geometry.bodyHeight` and `eyeHeight` take the height, with the base rule only for a model without one. Line of Sight, Cover and seeing a point (`GameState`, `Sight`), the Eye view, shot paths and `TableSprites` (placeholder pictures and taps) use it. `ModelView.heightMm` carries it to the app. The sight cache key now holds a per-table number (0-63) for each base and height pair, and caches nothing past 64 pairs. Tank Palanquin's +3" for Elevated Position stays its own rule (`elevBonus`), so it isn't counted twice.
- App: sheet art is scaled so the figure stands as tall as the model (amendment above). Badges, the sight line and the eye-height overlays follow the model's height.
- Overall change: humans are now 31-42 mm (1.2"-1.65"), shorter than the old 25mm and 32mm pictures (1.44" and 1.84"). Big models are taller (Desecrated Saint 3.23", Praetor 2.83", Hell Knight 1.93"), so tall models see, and are seen, over more cover. The Lion of Jabir (38 mm) and War Wolf (40 mm) are now low.
- Tests: new `ModelHeightTest` (the three reference models, every model has a height, Machine Armour, the Wings and size formulas, the fallback, a tall model seeing over a wall that hides it from a short one, Rulebook p.15). `SightTest` "a taller body shows over a wall" now uses a Desecrated Saint as the tall target, because the 50mm Lion of Jabir is 38 mm and hides too. `EyeCameraTest` follows the height. Quick suite green (1,787 tests), `SimTest`, `ScenarioTest` and `FullGameStressTest` green without changes, CI green (app tests and APK).

**Left out.** RULES-17 (finding): Wrath of God and Leviathal Chorus change the base (32 and 40 mm) but the reference gives them no height, so the models keep their unit's height. APP-153 (finding): the on-table size now comes from each figure's measured height, which APP-146's plan should take into account.

**Phone test.** None (07: no new test). The smoke check shows the new sizes.
