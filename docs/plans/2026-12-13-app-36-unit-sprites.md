# Unit sprites: baked pixel-art sheets for the HD-2D table (plan)

Written against commit 0243bc4 (2026-12-13). No code changed. Lane: APP (`TableRenderer.kt`, `HdBoard.kt`, `sprite.mat`), with a small engine
part (`play/`, `sim/Actions.kt`). Builds on APP-30 (the action playing, `FxPose`); does not depend on its open phases A2-A5.

## Today (checked on 0243bc4)
- The 3D table draws every model as one placeholder picture, `TableRenderer.figureBitmap` (`TableRenderer.kt:573-606`): a hooded figure in
  the side's colours with the model's letter. One texture per glyph/side/size key (`setModels`, `:474`), sampled `LINEAR_MIPMAP_LINEAR`.
- Standees face the camera and turn only about the vertical (`faceCamera`, `upright`, `:506-538`). APP-30 A1 moves the standees a play
  touches (`posed`, `footAt`) and lays Down models back 75° (`tilt`, `DOWN_TILT`).
- `ModelView` (`InteractiveSession.kt:142`) has no model id (only `name`, `entryName`, `glyph`), and `Motion.Strike.weapon` is the weapon's
  **name** (`GameAttacks.kt:511`, `:760`), so a view cannot look up art per model or per weapon yet.
- `sprite.mat` samples the whole texture (`getUV0()`), with no frame offset.

## The art (made 2026-12-13, outside the repo)
`court-sprites-96.zip` (delivered in the Team chat; a copy is in `build/sprites-in/` on the PC, git-ignored) holds, for the 11 models the
Court Builder lists (Praetor, Sorcerer, Hunter of the Left-Hand Path, Hell Knight, Wretched, Pit Locust, Yoke Fiend, Desecrated Saint, Goetic
Warlock, Scripture Guardian, Sin Eater), 17 sheets: three Hell Knight looks (`hell-knight-a/b/c`) and five Yoke Fiend builds
(`yoke-fiend-1..5`). Original designs, drawn by a Python generator that is in the zip (`generator/`).
- Each sheet is a grid of 96×96 frames, one animation per row, 3/4 view, facing right; each has a JSON atlas: `anchor` (the base centre in
  the frame), `animations` (`row`, `frames`, `fps`, `loop`, `events` such as `hit`, `fire`, `vanish`, `appear`, `devour`, `gone`),
  `attacks` (weapon id to its rows), `default` kit, `baseMm`, `variantOf`.
- Rows: `idle`, `move`, `charge`, `hit`, `down`, `death`, and where the model has them `fly`, `cast`, `teleport` (Hunter, Warlock),
  `devour` (Sin Eater); then one attack row per weapon the Builder allows, named `family:weapon-id` (`fight:trench-club`,
  `shoot_long:arquebus`, `shoot_bow:bow-of-lethe-bolt`). Weapons and gear are drawn into the frames; there are no item layers.
- Restrictions follow `Rosters.validate` (no ranged rows for the Sorcerer, only the bow for the Hunter, the fixed Mercenary kits).
- `BakedSprite.kt` in the zip is a Compose player for the same format (2D use, optional phase S6).

## Design
### S0: import the art (no code)
- Copy the 17 PNG + JSON pairs to `app/src/main/assets/sprites/court/`, and the generator to `tools/sprites/` with a short README (how to
  rebuild a sheet, where the data path is set: `TC_DATA`). About 7 MB of PNGs; the APK grows by about as much.
- `SpriteAtlasTest` (engine, reads the asset folder from the test): every sheet's JSON parses, every row fits the image, every `attacks` row
  exists, and every weapon id named exists in `weapons.json`; each Court model the Builder lists has a sheet.

### S1: ids the views need (engine)
- `ModelView.modelId` (the def id, `it.def.id`) and `ModelView.look` (an index, stable for the game: the nth Hell Knight of a warband gets
  look `n % 3`, the nth Yoke Fiend `n % 5`, others 0; numbered by model id at game start).
- `Motion.Strike.weaponId` beside `weapon` (default `""`, so old callers compile); set at the two `Motion.Strike` calls.
- `play/SpriteRows.kt`, pure: `rowFor(atlas, motion, role, kind)` → row name and playback, where `role` is actor or target:
  - Travel: move, retreat → `move`; dash → `move` at 1.5× fps; charge → `charge`; a flying model uses `fly` when the sheet has it.
  - Strike, actor: `attacks[weaponId]`, else the family row from `StrikeFx.kind` (melee → `fight`, ranged → `shoot_long`), else `idle`.
    The row's `hit`/`fire` event frame is timed to land at `FxPose.impactAt`, so the blow and the target's recoil happen together.
  - Strike, target: MISS → stays idle; NO EFFECT, MINOR HIT → `hit`; DOWN → `down`, then holds its last frame; OUT OF ACTION →
    `death` (the standee hides at its `gone` event, which replaces the fade of A1/A5 for sprite models).
  - Special: PORTAL → `teleport`, DEVOUR → `devour`, every other `SpecialFx` → `cast` when the sheet has it, else `idle`.
  - At rest: `idle` looping, phase offset by model id so a warband does not breathe in step; a Down model shows the last `down` frame.
- `facing(model, motion, view)`: right or left on screen. Models face along their last move or towards their last target, at deployment
  towards the enemy's edge; the renderer mirrors the frame when the heading points to the camera's left (`faceCamera` already has the
  camera's right axis). Kept per model in the renderer, computed by the pure function.
- `SpriteRowsTest`: each motion picks the row above; the event frame lands at `impactAt` for a fixed ms; a missed target stays idle;
  facing flips when the camera turns 180°.

### S2: frames on the standee (`sprite.mat`, `TableRenderer`)
- `sprite.mat`: add `float4 frame` (u0, v0, du, dv) and sample `getUV0() * frame.zw + frame.xy`; a negative du mirrors. Rebuild the
  `.filamat` with `tools/build_materials.sh` and the 1.75.1 matc.
- Pixel art: a second `TextureSampler(NEAREST, NEAREST)` and no mipmaps for sheet textures (keeps the pixels sharp and saves a third of
  the memory). The placeholder keeps the linear sampler.
- Size: one constant, pixels per inch, so a 32 mm model's figure is about the height of today's standee (`TableSprites.standee`); the
  sheets already scale with the base. The quad is the 96×96 frame, placed so the atlas `anchor` sits on the foot.
- Each frame: `setParameter("frame", …)` for each sprite model from its row, frame index from the play's t (or the clock at rest).
  `faceCamera` already runs every frame, so this costs one parameter per sprite.
- Models with no sheet (every faction but Court for now) keep `figureBitmap`.

### S3: memory (2 GB phone)
- A whole sheet is up to 1248×2976 RGBA, about 15 MB in GPU memory; 17 would not fit. At game start, for each (model id, look) in play,
  cut a **per-model sheet** holding only its base rows and the attack rows of the weapons that model carries (about 9-11 rows, about 5 MB),
  with `BitmapRegionDecoder`; share it between models with the same kit. A full Court warband then needs about 6-8 textures (30-40 MB).
- Keep the texture under 4096 px on each side (a sheet of more than 42 rows would be split; none is today).

### S4: Down, Out and APP-30
- Sprite models skip the 75° tilt (the `down` row lies them down) and the A1 fade (the `death` row burns them away). The ghost silhouette
  (`ghostMi`) uses the same frame parameter, so it matches the picture behind walls.
- If A3 lands first, its muzzle light is placed at the frame's `fire` event; nothing else changes.

### S5: phone check and tuning
- On the 2 GB Android 9 phone: fps with a full Court warband on the table stays within ~10% of the placeholder build; texture memory is
  logged once at game start (`step()`). The size constant and the idle phase are tuned by eye.

### S6 (optional): 2D and the Builder
- The 2D map and the Builder's model card could show the idle row through `BakedSprite.kt` (Compose). Separate decision; not needed for the
  3D table.

## Sizes
| Phase | Days |
|---|---|
| S0 import + `SpriteAtlasTest` | 0.25 |
| S1 ids, `SpriteRows`, facing + tests | 1 |
| S2 material frame, sampler, sizing, frame per draw | 1 |
| S3 per-model sheets | 0.5 |
| S4 Down/Out, ghost, APP-30 joins | 0.25 |
| S5 phone check, tuning | 0.5 |
About 3.5 days, `[THREAD]`. S6 adds about 1 day if wanted.

## Open points for Christian
- The art is original (no official Trench Crusade art or miniature designs copied); keep it that way for New Antioch.
- Known weak spots in the current sheets, to fix in the art, not the code: the Saint's chest carving reads only as a framed figure at 96 px;
  the Pit Locust is small (30 mm base); a few Saint swing trails and cast effects touch the frame edge; the Hunter's folded bow-arm is hard to
  see at rest.

## Proposed backlog items
- **APP-36** [THREAD] (also SIM): unit sprites on the 3D table: import the Court sheets, `ModelView.modelId`/`look`, `Strike.weaponId`,
  `play/SpriteRows.kt` (row per motion, event frame on `impactAt`, facing), frame parameter in `sprite.mat` with a nearest sampler,
  per-model sheets for memory, Down/Out from the sheet rows; other factions keep the placeholder:
  `docs/plans/2026-12-13-app-36-unit-sprites.md`.
- **APP-37** [THREAD] (art; after APP-36 S0 sets the format): New Antioch sheets in the same style, for the models its Builder lists,
  following its kit restrictions; same generator, original designs. Then the other factions one at a time, as asked.
- **APP-38** [PHONE] (for `07-phone-tests.md`): after APP-36, a game with a Court warband in 3D: each model shows its own animated figure,
  attacks play the weapon used, Down models lie, taken-Out models burn away, fps close to before.

## Progress (2026-12-13)
- **Done, S0-S4** (commit "APP-36 (S0-S4)"): the 17 sheets in `app/src/main/assets/sprites/court/`, the generator in `tools/sprites/` with a README; `SpriteAtlasTest` (sheets whole, weapons exist, every Court model finds a sheet); `ModelView.modelId`/`look`, `Motion.Strike.weaponId`; `play/SpriteRows.kt` (`sheetFor`, `during`, `atRest`, `heading`, `facesRight`) with `SpriteRowsTest`; in the app `SheetSprites.kt` (per-model cuts with `BitmapRegionDecoder`, shared by sheet and kit) and `TableRenderer` (nearest sampler, no mipmaps, frame per draw, Down/Out from the rows, no tilt for sheet models).
- **Differences from the plan:** (1) S2 picks the frame by each sprite model's own quad UVs instead of a `frame` parameter in `sprite.mat`: no material rebuild (matc is not on the PC), and the silhouette shares the quad, so it matches the frame for free. (2) `look` is the raw ordinal (the nth model on its side drawn with the same sheet); `SpriteRows.sheetFor` takes it modulo the variations it finds, so a new look needs no code. (3) `wretched-arquebus` and `yoke-fiend-muzzled` use the Wretched and Yoke Fiend sheets (their idle row shows the sheet's default kit; the attack rows are their own weapon). (4) `pit-locust.json`: the death row's `gone` event named frame 12 of 11; set to the last frame (10) on import. (5) The death row is held on its last frame until the model is taken off; no separate hide at `gone`. (6) Frame size: one 96-pixel frame covers 2.9" (`SheetSprites.FRAME_INCHES`), measured so a 32 mm Yoke Fiend stands about as tall as the old placeholder.
- **Left:** S5 (the phone check and tuning, 07 "APP-36 (S0-S4)", which is APP-38), S6 (optional, 2D and Builder art).

## Amendment (2026-12-17, code)
**Recommended model:** [Sonnet]. Christian (2026-12-17): every plan states the model to start it with; the tag on its 03 line.

## Amendment (2026-12-19, APP-146)
S5 (the phone check APP-38 and the tuning after it) now also waits for APP-146 (backlog): every sheet is redrawn at 128 px, and Christian keeps the figure checks until then (2026-12-18). Tuning the 96 px figures first would be thrown away. S5's tuning (`FRAME_INCHES`, anchors) starts from the 128 px sheets. Its 03 line gets "⛓ waits for APP-146".

## Amendment (2026-12-19, plans audit)
Written by the planner against f8a83db, with Christian's approval (plans audit, `docs/plans/2026-12-19-plans-audit.md`). RULES-14 (db6d138; see APP-146's "Amendment (2026-12-19, APP-153)") sizes each figure from the model's height (`SheetSprites.Cut.frameInches`, `Geometry.bodyHeight`); `FRAME_INCHES` is only the fallback for a figure under `MIN_FIGURE_PX`. So S5's "the size constant ... tuned by eye" and the APP-146 amendment's "`FRAME_INCHES`" no longer apply. S5's tuning is the anchors and the idle phase on the 128 px sheets, after APP-38 is re-run. A figure whose size looks wrong is a data fix (`docs/model-heights-v1.1.md`, `tools/model_heights.py`), written as a 06 finding, not a constant. The wait on APP-146 and the phone check stand.

## Amendment (2026-12-21, APP-179)
APP-146 is paused at P1's gate until all gameplay is ready to test (Christian, 2026-12-21), so S5 and its phone check APP-38 wait with it. They are not run on today's figures: Christian keeps the figure checks for the new ones (2026-12-18), and tuning today's would be thrown away. APP-170 was dropped because APP-146 draws the Down poses; until then a Down model keeps the still standing figure in every faction.

## Execution log (APP-37)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T04:58:31-05:00 | 2026-12-15T05:21:50-05:00 | 23m | d366ece | done (Opus, tagged Sonnet) |

Started 2026-12-15T04:58:31-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 23m · Active 23m

## Outcome (2026-12-15): APP-37
- **Intent:** New Antioch models get their own animated figures, like the Court.
- **Applied solution (d366ece):** ten sheets (Lieutenant, Sniper Priest, Trench Cleric, Feldkaplan, Yeoman, Shock Trooper, Combat Engineer, Mechanized Heavy Infantry, Combat Medic, Holy Warrior), each with six base rows and a row for every weapon its armoury offers, 3.7 MB in all. One painter (`tools/sprites/antioch96.py`) draws them, with a set of colours, headgear and extras per model; 17 weapons were drawn new. Swings are steel and there are no hellfire embers.
- **Choices made while Christian was away:** original designs only. Prussian, Papal and other variants share these figures. A Mercenary the Court also hires uses the Court's sheet.
- **Left out:** the other Mercenaries (APP-63, finding).
- **Tests:** `SpriteAtlasTest`; full run: 1664 engine tests (quick and slow) and the app tests, 0 failed. **Phone test:** with APP-38 in 07 (step added).

## Execution log (APP-36 S6)
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-15T05:01:28-05:00 | 2026-12-15T05:21:50-05:00 | 20m | d366ece | S6 done (Opus, tagged Sonnet); S5 waits for APP-38 |

Started 2026-12-15T05:01:28-05:00 · Resolved 2026-12-15T05:21:50-05:00 · Elapsed 20m · Active 20m

## Outcome (2026-12-15): APP-36 S6
- **Intent:** show the figures outside the 3D table (S6).
- **Applied solution (d366ece):** the Builder's model cards and the in-game model sheet show the model's figure when it has a sheet; on the model sheet it breathes. The 2D map keeps its letter tokens.
- **Choice made while Christian was away:** no figures on the 2D map, because at that size letters are easier to tell apart. **Left:** S5, after phone check APP-38.
