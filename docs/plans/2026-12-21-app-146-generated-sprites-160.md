# APP-146: every figure drawn by code in parts, posed on a skeleton, and converted to 160 x 160 px pixel art (plan)

Written against f0ef3ec (main, 2026-12-21; the planner in the Claude Code project). No code changed. **Replaces** `2026-12-19-app-146-sprites-at-128.md` for everything after its P1: that plan's P2-P6 are not run. Its P0-P1 (pipeline and the Court at 128 px, approved by Christian) stand and are not redone or reverted.

**Lane, model, size:** [THREAD] [Opus]. P0 about 2-3 h and P1 about 1.5-2 h Active; each faction is sized from P1's log. Christian approves every design, so a faction spans several sittings.

## What Christian asked (2026-12-21)
1. One faction and one unit at a time, following the unit's original description, always 3/4 view looking to the right of the screen, in a neutral pose.
2. He is shown the design. Once he approves it, the same design is used for all of that unit's animations.
3. Where the books have a picture of the character, the picture is turned into a detailed description, used as a guideline only: a character who is armoured or winged in the book is armoured or winged in ours.
4. **Everything is drawn by code, no image generator**, in the highest quality we can, following those descriptions: first the poses, then the character in parts (head, torso, arms, wings and so on), and last each part placed on its correct spot of the pose.
5. The images become 160 x 160 px pixel art with his conversion method, below, exactly as he wrote it.

His earlier rules for the figures still hold: flat HD-2D pixel art with hard tones, "do not try to make the sprites 3D", and designs free as long as they follow the description.

## Design
1. **The description** (`tools/sprites/parts/units/<faction>.json`), in our own words, each source cited by book and page:
   - the unit's entry in `rules/`: looks, build, armour, default kit, base size;
   - its picture: the thread opens the unit's pages in the V1.1 PDFs (`C:\Users\Crist\OneDrive\Documentos\TrenchCrusade_Documentos\V1.1\`, outside the repo) and writes down what the character **has**, not how the artist drew it: body type and build, armour and where it sits, headgear and face covering, clothing, things on the back, weapons shown, main colours and materials, and `appendages` as numbers (arms, legs, wings, tails, horns, heads). No composition, brushwork, or one-off emblem or ornament. A guideline: the design keeps these and is free in everything else. A unit with no picture says so. Where text and picture disagree, the text wins and Christian is told.

   Book pictures are never saved in the repo, copied or traced.
2. **The poses, by code, first** (`tools/sprites/parts/poses.py`). A pose is a skeleton: named joints (neck, shoulders, elbows, wrists, hips, knees, ankles, wing roots and tips, tail points), a drawing order, and the weapon's grip and angle. One table per body type (biped, winged biped, many-armed, four-legged, floating), one entry per row and frame. The limbs come from the unit's `appendages` and its build sets the bone lengths, so a four-armed or winged character gets a skeleton with exactly those limbs. Feet that stand stay on the ground line. The keyframes of today's rigs (`kit.py`, `pit_locust.py`) are the starting point.
   Christian sees each new body type's poses as one GIF per row, drawn as a plain mannequin, before parts are drawn on them.
3. **The parts** (`tools/sprites/parts/<faction>.py`). Each is drawn on its own, large, as curved outlines in its own coordinates with a pivot and the joints it connects to: head and headgear, neck, torso, pelvis, upper arm, forearm, hand, thigh, shin, foot, wing, tail, cloak or skirt, back gear, weapon, shield.
   - Parts that turn get drawn variants instead of one stretched shape: head (level, bowed, thrown back), hand (grip, open, fist), torso (upright, bent).
   - Cloth, wings and tails bend: their outline follows several skeleton points.
   - Weapons are drawn once each and shared by every unit. Body parts are never shared between units; only helpers (plates, folds, rivets, straps) are.
4. **The assembly** (`assemble.py`). Each part's outline is moved to its joint **as a shape** and only then painted, so nothing is a rotated or blurred bitmap and light always comes from the same side. Neighbouring parts overlap at the joint, with a joint cover (pauldron, elbow, knee) where a gap could show. Far limbs are drawn first and one tone darker.
   - **Canvas 1280 x 1280 px, transparent**, exactly 8 px for each final pixel. The method keeps one pixel of each 8 x 8 block, so a mark thinner than 8 px can vanish in one frame and come back in the next: every mark is at least 8 px wide, and lines that must read (blade edge, eye, strap) at least 12.
   - Three hard tones a colour, plus separate highlights for metal, eyes and flame. Edges without anti-aliasing, so no mixed colours reach the final pixels.
5. **The approval.** The unit's design (frame 0 of the idle) goes to Christian in one picture: the large image, its 160 px version at 1x and 4x, the parts laid out apart, and the description beside it. He says yes or what to change. No animation is assembled before his yes.
6. **The animations** are the approved parts on each pose of the table. A unit can override a pose; it never redraws a part for one frame, except the drawn variants of Design 3. The idle is frame 0 with `bake.calm_idle`'s breath, the calm idle Christian chose in APP-143.
7. **Frames: at most 8 a row** (today 5-13; `death` and `cast` are the long ones). `fps` drops with the count so a row lasts as long as today, and `events` move to the matching frame. The atlas already holds all three per row, so the engine does not change.

## Christian's conversion method (exact; implement as written)

### High-Resolution Image to 160×160 Pixel-Art Conversion Method

This specification describes the exact deterministic pixel-processing pipeline used to convert any high-resolution source image into a clean, game-ready `160×160` sprite. Follow these steps in order.

#### Step 1: Nearest-Neighbor Resampling & Offset Placement

1. Create a target canvas of exact dimensions:
   * `width = 160`
   * `height = 160`
   * Color space: 32-bit RGBA (`0–255` per channel).
2. Disable all image smoothing / interpolation (do not use bilinear, bicubic, or Lanczos resampling).
3. Draw the source image onto the `160×160` canvas using nearest-neighbor sampling (`imageSmoothingEnabled = false`):
   * If horizontal mirroring is enabled (`mirrorX = true`), flip the horizontal axis around the canvas width and negate the X offset (`translate(160, 0)`, `scale(-1, 1)`, draw at `(-offsetX, offsetY)`).
   * Otherwise, draw at `(offsetX, offsetY)` scaled to `(160, 160)`.

#### Step 2: Per-Pixel Background Removal (Chroma-Keying)

Iterate over every pixel `(r, g, b, a)` in the `160×160` buffer. Given a color tolerance threshold `T` (default `T = 18`, range `2–65`):

* Black background check: `isBlack = (r <= T) AND (g <= T) AND (b <= T)`
* White background check: `isWhite = (r >= 255 - T) AND (g >= 255 - T) AND (b >= 255 - T)`

If chroma-keying is enabled and `a > 0`:

* Mode `black`: if `isBlack`, set `a = 0`.
* Mode `white`: if `isWhite`, set `a = 0`.
* Mode `both`: if `isBlack OR isWhite`, set `a = 0`.

#### Step 3: Binary Alpha Cutoff (Halo Removal)

To eliminate semi-transparent anti-aliased edge pixels:

* If `a >= 128`, set `a = 255` (fully opaque).
* If `a < 128`, set `a = 0` (fully transparent).

#### Step 4: Optional 1px Dark Outline Pass

If the 1px outline pass is enabled:

1. Snapshot the current alpha channel into a separate `160 × 160` byte array (`alphaCopy`) so newly drawn outline pixels do not recursively trigger more outline pixels.
2. For every pixel `(x, y)` where `alphaCopy[x, y] == 0`:
   * Check its 4-connected cardinal neighbors: Left `(x-1, y)`, Right `(x+1, y)`, Up `(x, y-1)`, Down `(x, y+1)`.
   * If at least one neighbor has `alphaCopy > 0`, set that pixel to a dark gothic outline color:
      * `r = 14`, `g = 10`, `b = 16`, `a = 255` (`#0e0a10`).

#### Step 5: Optional Opaque Bounding-Box Alignment (Center X / Feet Y)

When aligning a frame inside the `160×160` cell:

1. Scan all pixels with `a > 0` to compute the tight bounding box: `(minX, minY, maxX, maxY)`.
2. Horizontal Centering (Auto-Center X):
   * `currentCenter = (minX + maxX) / 2`
   * `targetCenter = (160 - 1) / 2 = 79.5`
   * `offsetX = round(targetCenter - currentCenter)`
3. Ground-Anchor Alignment (Align Feet):
   * `baselineY = 160 - 2 = 158`
   * `offsetY = baselineY - maxY`
4. If either offset changed, re-run Steps 1–4 with the updated `(offsetX, offsetY)`.

#### Step 6: Optional Shader Tint (Hit Flash / Crimson Rage)

For every opaque pixel (`a > 0`), apply optional color tinting:

* White Hit Flash:
   * `r = min(255, round(r * 0.25 + 255 * 0.75))`
   * `g = min(255, round(g * 0.25 + 255 * 0.75))`
   * `b = min(255, round(b * 0.25 + 255 * 0.75))`
* Crimson Rage:
   * `r = min(255, round(r * 0.35 + 220 * 0.65))`
   * `g = round(g * 0.25)`
   * `b = round(b * 0.25)`

#### Step 7: Output Formats

* PNG Frame / Sprite Sheet: Export the `160×160` RGBA buffer directly as lossless 32-bit PNG (preserves 100% of RGB colors and alpha transparency).
* Animated GIF:
   * If opaque matte is requested (e.g., WhatsApp-safe `#000000` or `#1c1b22`), composite each frame onto that solid color first.
   * Quantize each frame independently with its own Local Color Table (up to 255 colors if transparent, 256 if opaque):
      * If unique RGB colors `<= maxColors`, keep exact 24-bit colors losslessly.
      * Otherwise, run Median-Cut quantization splitting the widest RGB channel range weighted by pixel frequency (`maxRange * log2(pixelCount + 2)`).
   * Map every pixel to its nearest palette entry via squared Euclidean RGB distance (`dr² + dg² + db²`) and encode with LZW (`minCodeSize = 8`).

## The method's options, as this project sets them
The steps are unchanged; these are the switches the method leaves open.
- **Step 1:** the source is the 1280 px canvas. Nearest means the source pixel at `floor((x + 0.5) * W / 160)`, as a canvas draws it. `mirrorX` off: figures already face right.
- **Step 2:** off. The canvas is transparent, so there is no background to remove, and keying would punch holes in black armour, dark cloth, white robes and bone.
- **Step 4:** on.
- **Step 5:** run on the design. Every frame of the unit then uses the design's offsets: the skeleton already keeps the feet in place, and centring each frame by its own box would slide the body sideways whenever a weapon swings out. The atlas `anchor` is (80, 158).
- **Step 6:** off in the files. The app has its own hit effects; a tint in the art would need extra frames.
- **Rounding:** `round(v)` is `floor(v + 0.5)`, as in JavaScript, not Python's round-half-even.
- **Step 7:** PNG sheets for the app. GIFs only as previews for Christian.

## Parts of the work
- **P0, the tools (about 2-3 h).** Python 3.12 with Pillow and numpy, all on the PC already.
  1. Tests first (`tools/sprites/parts/test_parts.py`): each step of the method on small made-up images (keying thresholds at T and T + 1, alpha 127 and 128, the outline does not spread, offsets and rounding, mirror); every body type draws the number of limbs in `appendages`; each part's joints land on the skeleton's within 1 px; standing feet stay on the ground line; nothing leaves the canvas; the same input gives the same bytes twice.
  2. `convert.py` (the method and previews), `poses.py` (the biped table), `assemble.py`, and the weapon parts the pilot needs.
  3. `SpriteAtlasTest`: accept 160 px frames beside 96 and 128; the pixel limits scale with the frame; a cut stays within 4096 px, which is 25 rows at 160.
- **P1, the pilot: the Sultanate's Janissary (25 rows), the whole way.** Description, pose GIFs, parts, design, Christian's yes, all rows, the sheet in the app beside a Court figure. **Gate:** he sees a GIF of each row and the numbers (PNG size, texture size, time) and says go, or changes the style, the size or the frame count. His answers become an amendment, and the later parts are sized.
- **P2 Sultanate** (17 sheets; with the humanoid Lion of Jabir and Brazen Bull: use the old plan's "What the books say" and Design 4-5 as their description, and delete `jabir96.py`; his heights for both are needed first, proposed 50 mm and 70 mm), **P3 New Antioch and the Mercenaries (16), P4 Heretic Legions and Naval Raiders (16), P5 Trench Pilgrims and Procession (13), P6 Black Grail (9).** Unit by unit: description, new poses if the body type is new, parts, design, yes, sheet. One commit per faction, `APP: APP-146 P<n> <faction> at 160 px`, with its 07 line. Several designs may wait for his answer at once, so he can review them together.
- **P7, the close.** The old painters of the replaced factions are deleted; the README describes the new way; asset and APK size in the Outcome.

Each part runs `test_parts.py`, `SpriteAtlasTest` and `SpriteRowsTest`, and the app compile only if app code changed.

## Conflicts and risks
- **Quality has a ceiling.** Shapes drawn by code look like clean, designed pixel art, not like a painted illustration. Faces, cloth and bare flesh are the hardest. The large image exists to give the 160 px version clean shapes and tones; it is not an illustration in its own right. The pilot shows whether this is good enough.
- **Jointed parts can look like a paper puppet.** The drawn variants, bending cloth, joint covers and overlaps are there for that. P1's GIFs are checked for it first.
- **Phone memory.** A 160 px frame holds 2.78 times a 96 px one. With at most 8 frames a row, a cut of 10 rows is about 8 MB, against about 5 MB today. 07 APP-38 step 6 checks it on the phone; if it fails, fewer frames.
- **App size.** The 71 sheets take about 20 MB of the 55 MB debug APK. The guess at 160 px is 30-55 MB. P1 measures it.
- **The Court** stays at 128 px as approved. Both looks are drawn by code in flat tones, so they should sit together, but the new figures are finer. Christian decides after P1 whether the Court is done again.

## Other items
- **APP-170 (Down pose):** removed; this plan covers it. See the amendment "Christian: the Down pose moves here".
- **APP-171 (terrain textures):** its 44 px an inch was set for 128 px figures. See its amendment.
- **APP-36 S5, APP-38:** wait for this item as before, now for the 160 px figures.

## Amendment (2026-12-21, Christian: no image generator)
Before any session, this plan was corrected in place: it first had Gemini paint each approved design in poses drawn by code. Christian: "remove gemini from the plan and generate everything by code". The Gemini script, the API key, its costs and the nine-pose pictures are gone. His description, approval and conversion steps stay.

## Amendment (2026-12-21, Christian: paused)
Christian, at P1's gate: "I want to pause this plan until all gameplay is ready to test". Nothing here runs until he says the gameplay is ready to test, or restarts it himself.

- **Where the work is:** branch `claude/project-thread-g0k3fv`, not in `main`: 7d360c07 (P0), 6b8cc622 (the design), 29c40271 (25 rows), 254c45c8 (the free arm). The branch also holds the new Janissary sheet in the app's assets, so merging it puts one 160 px figure among the old ones.
- **Approved by him:** the biped's poses and the Janissary's design. **Not answered:** P1's gate (style, size, frame count).
- **P1's numbers:** 193 frames, sheet 1280 x 4000 px, PNG 455 KB (289 KB at 96 px), about 20 MB as a texture, body 106 px, baked in 12 s without GIFs.
- **His one correction so far:** the free arm seemed to pass through the chest in the walk. A free arm is now drawn behind the chest in every frame, and a test keeps its hand on its own side.
- **Open question for the restart:** the new figures have no shadow painted under the feet, which shows in the menu and Builder. Proposed: the app draws one soft shadow there.
- **To resume:** rebase the branch on `main`, run `test_parts.py`, `SpriteAtlasTest` and `SpriteRowsTest`, show him `bake160.py sultanate janissary --gifs`, and ask P1's gate again. P2-P6 are sized after his answer.

## Amendment (2026-12-21, Christian: the Down pose moves here)
Christian: "remove this plan as it shoud be covered by APP-146". APP-170 (backlog) is removed with nothing built; its plan file is in git history before this commit. What this item takes over:
- **The pose:** kneeling or slumped, upright on its base and in its frame, never rotated or lying (his choice, 2026-12-20). In each new sheet the `down` row is the fall to that pose, its last frame is the held pose, and the feet or knee stay on the ground line. Beasts crouch, belly low.
- **The app plays it (at the start of P2, before the first new faction ships; tests first in `SpriteRowsTest`):** an atlas whose `down` row ends in the new pose carries `"downPose": true`. For those only, `SpriteRows.atRest(DOWN)` holds the row's last frame, `during` plays `down` for a `DOWN` result and then holds it, and a Down model moved by force keeps the held pose. Other sheets keep today's stand-in (idle frame 0, held still). Out of Action still plays `death`. The amber badge and the dimming stay. `SpriteAtlasTest` checks the flagged sheets: the last frame stands on the ground line and is at most 25% wider than the idle frame.
- **The Court (17 sheets, 128 px):** if Christian has the Court done again after P1, its new sheets bring the pose. If not, P7 gives its current sheets the pose from their own rigs (`kit.up_down`, `praetor_unit.anim_down`, `pit_locust.down`; five figures are drawn by `redraw_court.py` and `redraw_court2.py`), about 1 h, and he approves a contact sheet.
- **Phone test:** 07 `APP-38` step 4 is reworded to: knock a model Down; it falls to one knee (a beast crouches) and holds that pose, greyed, with the amber badge.

## Amendment (2026-12-24, Christian: body part snapshots, and front and side views first)
Christian: "I want add another step when collecting references from the pdfs. Take snapshots of all appendages and body parts to also use as reference. Also generate front, side views only first, if i aprove the high quality draw then proceed with the 3/4 pose and the skeleton animations". It changes the order of work for every unit not yet designed; it does not restart the item, which stays paused at P1's gate.

**Each unit now goes in this order:**
1. **Description,** as Design 1.
2. **Snapshots (new).** From the unit's pictures in the V1.1 PDFs, one close crop of each body part and appendage the picture shows: head, face or mask, headgear, neck, chest, back, shoulders, upper arms, forearms, hands, waist, thighs, shins, feet, and every wing, tail, horn, extra limb or extra head; also cloak or skirt, things worn on the back, weapons and shield.
   - Cropped from the page drawn at 300 dpi or more, or from the picture stored in the PDF when that is larger. Named `<part>.png`, with one contact sheet for the unit, `parts.png`, giving book and page.
   - A part that is hidden, cut off or not in the picture is listed as "not shown" and is designed from the text and the parts beside it; nothing is guessed silently.
   - Kept only on msi beside the PDFs, in `TrenchCrusade_Documentos\figure-references\<faction>\<unit>\`, outside the repo. Design 1's rule stands: book pictures are never saved in the repo, copied or traced. The crops are looked at for shape, proportion, layering, material and colour while our own part is drawn, and the unit's JSON names, for each part, what was taken from its crop.
3. **Front and side views (new), and nothing else.** Two large pictures of the whole character drawn by code from its parts, in a neutral stand, arms a little away from the body, default weapon apart beside it: one seen from the front, one from the side facing right. Each on its own 1280 x 1280 px canvas, in the final colours and tones, with the same heights in both (eyes, shoulders, waist, knees, ground). No 3/4 view, no pose and no animation is drawn yet.
4. **Gate: Christian's yes on that large drawing.** He gets one picture with both views side by side and the description. If he asks for a change, both views are corrected and shown again. Several units may wait here at once.
5. **3/4 figure,** only after his yes, as Design 2-4: the approved design turned to 3/4 looking right, its parts on the skeleton. Proportions, colours, armour and gear are those of the approved views.
6. **Weapons and attacks in the same 3/4 view (new; Christian, 2026-12-24: "Id like to add this step to the workflow").** Before any row is baked, every weapon the unit carries is turned to the body's angle, never left in a flat side view:
   - The weapon has thickness, shortens and points right and towards us; its muzzle or head shows where it faces us.
   - Aim, swing, thrust, throw, swing trail, muzzle flash and both hands follow the same angle.
   - Check: one picture of the 3/4 figure with each weapon in its key pose (aiming, or the blow landing), looked at beside the body and feet. A weapon or attack that still runs flat to the side is corrected before step 7.
7. **Animations,** as Design 6-7: all rows, the 160 px conversion. He is shown the 3/4 figure, the picture of step 6 and one GIF a row together; step 6 adds no separate wait for his yes.

**What no longer holds:** Design 5's approval on the 3/4 idle frame (step 4 replaces it), and "first the poses" as the first thing drawn for a unit (the skeleton now comes after his yes). A new body type's mannequin GIFs (Design 2) are still shown, in step 7.

**Tools to add when the item restarts, before the first new unit (tests first, in `test_parts.py`):** `design.py` draws the front and side sheet; a unit's class gets `front_view` and `side_view` beside its 3/4 parts, sharing its colours and measures. Tests: both views have the limbs in `appendages`, their heights agree within 8 px, and nothing leaves the canvas. The snapshot script takes the PDF, page and boxes as arguments and refuses a folder inside the repo.

**The Janissary:** designed and approved before this, so its design stands and it is not redone, unless Christian asks for it at P1's gate. Its size and times do not include steps 2-4: the first unit of P2 is timed on its own before the rest are sized.

## Amendment (2026-12-24, Christian: weapons first, by faction, then figures by variant)
Christian, 17:18 to 17:20 Lima: "I'd like to see all the faction weapons first before the models, with the same workflow that draws them in hight quality first from front and side views, if approves generates the 3/4 view"; "Include the factions special glory weapons"; "we will work per faction variant actually since a unti differs in description depending on variant. But the weapon models should be only one model per faction"; "I want to start from new Antioch and variants, then court and its variants".

- **Order:** New Antioch, then the Court, then the other factions. In each faction, all its weapons first; its figures only after his yes on them.
- **Weapons of a faction:** every weapon its armoury and its variants' lists sell, the Glory ones included. One design a weapon and faction, shared by all its variants: New Antioch's sword is not the Sultanate's. Attacks made with the body (claws, trample) are not weapons. The Mercenaries' own weapons are a set of their own.
- **Steps:** (1) the list from `weapons.json` and the texts, with the books' pictures looked at for shape and material only; (2) large drawings, side and front, a blade's front seen from its edge and a gun's from the muzzle; (3) his yes; (4) the 3/4 view, made by `view.py` from the approved side view and its thickness, checked in the hand in its key pose. Other equipment gets no pictures.
- **Figures:** designed by variant, because the books describe the same unit differently in each one. A unit whose text and pictures do not differ keeps one design, and that is said when it is shown.
- **Where it is:** nothing of the figures or weapons is on `main` yet; the work is on the branch `app-146`.

## Handoff (2026-12-25, paused by Christian; goes to the main account)
All of it is unmerged, on two branches that are **not on GitHub**: the repository is public and Christian has not approved these designs. Do not push them before his yes. (`claude/project-thread-g0k3fv` on GitHub is only the first version, P0-P1.)

**Where it is:** only on the PC "msi" (run this item there, or Christian copies the folder to the other PC first), `TrenchCrusade-images_to_process\handover-2026-12-25\app-146\` in the repo folder (git-ignored, so in no worktree). After `git pull`, in the repo folder:
```
git fetch TrenchCrusade-images_to_process/handover-2026-12-25/app-146/app-146.bundle app-146:app-146
git fetch TrenchCrusade-images_to_process/handover-2026-12-25/app-146/app-146-court.bundle app-146-court:app-146-court
```
- `app-146` (9dfc15b8, 22 commits on 03649cf5): the tools, the Sultanate's Janissary, New Antioch's weapons and soldiers. `app-146-court` (65756414) is `app-146` plus the Court's weapons, so it holds everything.
- Checked on 2026-12-25: `app-146-court` merges into main fa7737d3 with no conflict, and its `test_parts.py` passes (35 tests, about 2 min). SpriteAtlasTest and SpriteRowsTest were not run again. Never run in the app itself.
- **Read this plan on that branch:** its amendments of 2026-12-24 (strikes by weapon, elbows, two-handed grips, the equipped weapon in every row) and log rows 3 to 18 are only there.
- Beside the bundles: the current pictures (`new-antioch\`, `court\`, `sultanate\`) and `grim-paint-trial\`.

**Christian's rules, newest first**
1. Models are generated as front and side views only, and without their weapons (8:33 PM). A soldier who can wear Machine Armour gets a second model for it (8:42 PM).
2. The first designs were too cartoon: every faction uses the grim paint with leaner bodies (smaller heads and hands, longer legs) and more detail in the large pictures (8:22 to 8:33 PM).
3. The weapon shown is the one equipped, in every row (6:50 PM).
4. Melee strikes differ by weapon type and weight; elbows point down and away from the body; on a two-handed weapon the far hand holds ahead of the near one (6:14 to 6:37 PM).
5. Flamethrowers show their fuel tanks (5:34 PM). The Sultanate's has none yet.
6. A faction's weapons first, one design each shared by its variants, then its figures, by variant. New Antioch, then the Court, then the others. Other equipment gets no pictures.
7. Each design: large side and front, his yes, then 3/4.

Rule 1 came after the 3/4 figures were drawn, so ask him before drawing more 3/4 figures or their rows.

**Waiting for his answer**
- The eight New Antioch soldiers in the grim style, and the Lieutenant in Machine Armour (`new-antioch\*-grim-front-side.png`). The book has no picture of that Lieutenant; the design is ours.
- Whether the Sniper Priest and the Trench Cleric get a Machine Armour model too (recommended: yes).
- The shapes of the Court's 38 weapons (`court\`), still in the old paint.

**Next, in order, once he says go**
1. Turn the grim paint into shared code in `tools/sprites/parts` with tests. It is trial code today, stills only: `hdx.py <folder>/ [unit...]` draws the eight soldiers and the Machine Armour in under a minute. It reads `grimdark-trial.py` as `/tmp/grim.py`, `hd.py` and `hd2.py` from `/tmp`, and the branch from `/home/claude/tcsim`: change those paths on the PC.
2. Redraw New Antioch's 30 weapons in it (side and front, his yes, then 3/4), then the Court's 38.
3. New Antioch's variants: Prussia has pictures, Papal States no descriptions of its own, Abyssinia, Éire and Alba only text. Then the Court's figures. The Mercenaries' own weapons are a later set.
4. In the app: `SpriteAtlas` reads `held` and shows the equipped weapon (rule and sizes in the branch's 6:50 PM amendment). It waited for APP-120, which is now on main.
5. Bake the Janissary again with the new strikes before Christian sees him; he is still the old style, so ask whether he is redrawn too. 13 Sultanate weapons are drafts (`weapons_sultanate.py`), not shown to him.

**Traps:** draw small crosses with `paint.pixel_cross`: a turned one came out hooked at 160 px and looked like a swastika. Each faction's own melee weapon must name its `strike`. The body part snapshots were never copied to the PC; `snapshots.py` (needs pymupdf) makes them again from the PDFs, outside the repo.

## Amendment (2026-12-29, APP-272)
APP-272 marks on each figure the parts that can be targeted (Rulebook p.15), from `app/src/main/assets/sprites/body-parts.json`, in the pixels of the idle row's first frame. Once it is in, every new 160 px sheet also writes its own entry there, from the parts it is assembled of (step 4): head, torso, legs, and wings or tail; never hands, feet, weapons or what is carried. `BodyPartsTest` fails without it.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 | 2026-12-21, after 18:48 | 2026-12-21 19:25 | about 35m | 7d360c07, 6b8cc622, 29c40271, 254c45c8 | part: P0, P1; gate: P1's go; paused: Christian, until all gameplay is ready to test |
| 2 | 2026-12-24 15:04 | 2026-12-24 15:26 | 22m | this commit | amended; no figure work: branch rebased on f69a88d6 as a trial (no conflicts, its tests pass), not pushed; still gate: P1's go |
