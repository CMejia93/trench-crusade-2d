# APP-146: every figure from a generated high-quality image, converted to 160 x 160 px pixel art (plan)

Written against fda808f (the head of pull request 152, 2026-12-21; the planner in the Claude Code project). No code changed. **Replaces** `2026-12-19-app-146-sprites-at-128.md` for everything after its P1: that plan's P2-P6 (figures drawn by the Python painters at 128 px) are not run. Its P0-P1 (pipeline and the Court at 128 px, approved by Christian) stand and are not redone or reverted.

**Lane, model, size:** [THREAD] [Opus]. P0 about 1.5-2 h and P1 about 1-1.5 h Active; each faction is sized from P1's log. Christian approves every design, so a faction spans several sittings.

## What Christian asked (2026-12-21)
1. One faction and one unit at a time, a high-quality image that follows the unit's original description, always 3/4 view looking to the right of the screen, in a neutral pose.
2. He is shown the design. Once he approves it, the same design is used to generate high-quality images for all of that unit's animations.
3. The images become 160 x 160 px pixel art with his conversion method, below, exactly as he wrote it.
4. Generator: Gemini, called by a script on the PC with his own API key ("API script").
5. Before each animation request, code draws the pose, and Gemini paints the approved character in that pose. The drawn pose has the character's own limbs and appendages.
6. Where the books have a picture of the character, the picture is turned into a detailed description, used as a guideline only: a character who is armoured or winged in the book is armoured or winged in ours.

## Tools checked (this PC, 2026-12-21)
- Claude has no image generator here. The connector registry returned none for Gemini. The PC has Python 3.12 with Pillow and numpy, and no local image model.
- Gemini API, read 2026-12-21 through a summary of `aistudio.google.com/docs/pricing` and `/docs/image-generation`. **P0 re-reads both pages before the first paid call.**
  - `gemini-nano-banana-3`: about $0.034 per 1K image, about $0.017 in batch mode; no free tier for image output; up to 4 character reference images; the only model listed with transparent backgrounds (RGBA PNG, `v1beta`).
  - Older image models cost the same or more and list no transparent background.

## The key
Christian creates the key at https://aistudio.google.com/apikey with billing on and a spending limit set there, and saves it himself as the Windows user environment variable `GEMINI_API_KEY`. Agents never ask for it, print it, log it, or write it to a file, the repo or a chat. The script reads `os.environ`, then `HKCU\Environment` (so the app needs no restart), and stops with a plain message when neither has it. CI and the app never use it.

## Numbers
Counted from the 88 atlases, with these images per row: move, fly, teleport, devour, death 4; down, cast and every attack 3; charge 2; hit 1; idle 0 (made from the design); plus 1 design a sheet.

| Faction | Sheets | Rows | Images |
|---|---|---|---|
| Sultanate | 17 | 338 | 963 |
| New Antioch | 10 | 318 | 924 |
| Mercenaries | 6 | 47 | 123 |
| Heretic Legions | 9 | 237 | 684 |
| Naval Raiders | 7 | 207 | 600 |
| Trench Pilgrims | 8 | 195 | 561 |
| Procession | 5 | 148 | 429 |
| Black Grail | 9 | 121 | 336 |
| **Without the Court** | 71 | 1,611 | **4,620** |
| Court (only if Christian asks) | 17 | 356 | 1,023 |

**Poses are generated nine to a picture (Christian, 2026-12-21: he can't make 4,000 images one by one).** The images in the table are poses, not requests. For the 71 sheets, designs made one by one at 1K, before retakes and weapon references:

| Poses in one picture | Pictures | Pixels a pose | Cost | In batch mode |
|---|---|---|---|---|
| 1, at 1K | 4,620 | 1024 | $155 | $78 |
| **3 x 3, at 2K (the plan)** | **607** | **682** | **$29** | **$15** |
| 4 x 4, at 2K (if the pilot shows it holds) | 395 | 512 | $19 | $9 |

A 2K picture costs about $0.050; its batch price is assumed to be half, as at 1K. The Janissary needs 1 design and 8 pictures. Even 512 px is 3.2 times the final 160, so resolution is enough; the risk is the drawing, not the pixels (see "Conflicts and risks").

Today's rows have 5-13 frames each (16,866 in all), so one image per existing frame would be about 3.6 times as many. Hence fewer, stronger key poses at a lower fps. No engine change: `fps`, `frames` and `events` are per row in the atlas.

## Design
1. **The prompt** of a unit has two parts, both in `tools/sprites/gen/prompts/<faction>.json`:
   - a shared style block: full body, one figure, 3/4 view facing screen right, neutral standing pose, weapon held low, eye-level camera, soft even light, no ground, no shadow, no text, transparent background, the figure about 62% of the image height with its feet near the bottom (room for raised weapons);
   - the unit's description, in our own words, from two sources, each cited by book and page: its entry in `rules/` (looks, build, armour, default kit, base size), and its **picture sheet** (Design 2).

   No book text, book picture, game name or artist name goes to the generator: the repo is public and every design stays original.
2. **The picture sheet.** The thread opens the unit's pages in the V1.1 PDFs (`C:\Users\Crist\OneDrive\Documentos\TrenchCrusade_Documentos\V1.1\`, outside the repo) and writes down what the character **has**, not how the artist drew it: body type and build, number of arms, legs, wings, tails, horns and heads, armour and where it sits, headgear and face covering, clothing, mounts and things on the back, weapons shown, main colours and materials. No composition, pose, brushwork, or one-off emblem or ornament. The list is a guideline: the design must keep the parts and is free in everything else. It is saved in the prompts file as `has`, with `appendages` as numbers. A unit with no picture says so and uses its text alone. Where text and picture disagree, the text wins and Christian is told. The PDFs' pictures are never saved in the repo.
3. **The approval.** The unit's design goes to Christian twice in one picture: the full image, and its 160 px version at 1x and 4x, with the `has` list beside it. He says yes or what to change. No animation image is generated before his yes. His notes that apply to every unit go into the style block.
4. **The pose guides, drawn by code.** `tools/sprites/gen/poses.py` draws each planned pose as a plain mannequin on a 1024 x 1024 canvas: 3/4 view facing right, each limb its own flat colour (near and far arm and leg differ), the head's direction, the weapon as a thick line with its grip points, and the ground line where the design's feet are.
   - It is built **from the approved design**: the mannequin takes its height, shoulder width, limb lengths and feet position from that image, and its limbs from `appendages`, so a four-armed, winged, tailed or four-legged character gets a guide with exactly those parts.
   - Poses are data: one table per body type (biped, winged biped, many-armed, four-legged, floating), one entry per row and frame, starting from the keyframes of the current rigs (`kit.py`, `pit_locust.py`). A unit can override an entry.
   - Christian sees the pilot's guides as one GIF per row before any animation image is paid for. Later units reuse the approved tables, so guides are shown again only for a new body type.
5. **The animations.** One request per nine poses, as a 3 x 3 grid at 2K, rows of one animation kept together, with two or three reference images: the approved design (who), the pose guide (how it stands: one picture with the same 3 x 3 grid, a mannequin in each cell with an empty margin around it), and the weapon's reference image when the row has one (one per weapon and faction, so it looks the same in every hand). The prompt says: this character, in exactly this pose, same parts, same scale, same camera, feet on the line; the guide's colours and lines must not appear. Never an earlier pose as reference, so errors do not pile up.
   `convert.py` cuts the grid into its nine square cells first (682 px each). Each cell is then the "source image" of the method, whose steps do not change. A bad pose is generated again alone at 1K, not the whole grid.
6. **The idle** is the approved design's 160 px frame with `bake.calm_idle`'s breath (the calm idle Christian chose in APP-143). Separate images would flicker.
7. **Generated images are never retouched.** The conversion is only the method below. A pose that is wrong is generated again.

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
- **Source:** always square (a 1K design or a grid cell), since Step 1 scales to 160 x 160 and would squash any other shape.
- **Step 1:** nearest means the source pixel at `floor((x + 0.5) * W / 160)`, as a canvas draws it. `mirrorX` off: images already face right.
- **Step 2:** off when the source has real transparency. Keying removes every near-black or near-white pixel, inside the figure too, so it would punch holes in black armour, dark cloth, white robes and bone. If transparency is not available, use a white or black background, whichever the unit does not wear, and mode `white` or `black`, never `both`.
- **Step 4:** on.
- **Step 5:** run on the design, and on frame 0 of each row. The row's other frames keep frame 0's offsets: centring each one by its own box would slide the body sideways whenever a weapon swings out. The atlas `anchor` is (80, 158).
- **Step 6:** off in the files. The app has its own hit effects; a tint in the art would need extra frames.
- **Rounding:** `round(v)` is `floor(v + 0.5)`, as in JavaScript, not Python's round-half-even.
- **Step 7:** PNG sheets for the app. GIFs only as previews for Christian.

## Parts
- **P0, the tools (about 1.5-2 h, with the pose guides).** No paid call beyond one test image.
  1. Tests first (Python, `tools/sprites/gen/test_convert.py`): each step of the method on small made-up images (keying thresholds at T and T + 1, alpha 127 and 128, the outline does not spread, offsets and rounding, mirror), and the same input gives the same bytes twice.
  2. `tools/sprites/gen/convert.py`: the method, plus the previews.
  3. `tools/sprites/gen/generate.py`: `design <unit>`, `guides <unit>` (Design 4, no call to Gemini), `poses <unit>` (refuses without the unit's `approved` entry, or when a guide is missing), `sheet <unit>`. It resumes, skips images it already has, writes each image's prompt and model beside it, prints the images and cost **before** calling, and stops at `--max-usd` (default 5). At most 3 tries per pose, then it lists the pose for a person.
  4. Raw images go to `C:\Users\Crist\tcsim-art\<faction>\<unit>\`: outside the repo (public) and outside OneDrive (several GB). Prompts, scripts and finished sheets are committed.
  5. A check on each pose against its guide: one figure, nothing cut at the image's edge, feet on the ground line, and its outline box within 15% of the guide's (wings and weapons included). Then the thread looks at the pose and counts the appendages against `has`. A failure is a retake.
     `poses.py` has its own test: every body type draws the number of limbs in `appendages`, and no guide leaves the canvas.
  6. `SpriteAtlasTest`: accept 160 px frames beside 96 and 128; the pixel limits scale with the frame; a cut stays within 4096 px, which is 25 rows at 160.
  7. Re-read Gemini's price, model and terms pages; write any difference here as an amendment. **Stop and ask Christian if the cost is over 1.5 times the table's.**
- **P1, the pilot: the Sultanate's Janissary, the whole way.** Picture sheet, design, Christian's yes, pose guides, his yes, all rows, the sheet in the app beside a Court figure. **Gate:** Christian sees the design, a GIF of each row and the sheet's numbers (retakes, cost, PNG size, texture size) and says go, or changes the frame count, the size or the style. His answers become an amendment, and the later parts are sized.
- **P2 Sultanate** (with the humanoid Lion of Jabir and Brazen Bull: use the old plan's "What the books say" and Design 4-5 as their description, and delete `jabir96.py`; his heights for both are needed first, proposed 50 mm and 70 mm), **P3 New Antioch and the Mercenaries, P4 Heretic Legions and Naval Raiders, P5 Trench Pilgrims and Procession, P6 Black Grail.** Unit by unit: picture sheet, design, yes, pose guides, poses, sheet. One commit per faction, `APP: APP-146 P<n> <faction> at 160 px`, with its 07 line. Several designs of a faction may wait for his answer at once, so he can review them together.
- **P7, the close.** The Python painters of the replaced factions are deleted; the README describes the new way; asset and APK size in the Outcome.

Each part runs `SpriteAtlasTest` and `SpriteRowsTest`, and the app compile only if app code changed.

## Conflicts and risks
- **Two looks at once.** The Court stays at 128 px, drawn by code, beside generated 160 px figures. Sizes on the table stay right (they come from the model's height), but the styles will differ. Christian decides after P1 whether the Court is done again.
- **App size.** The figures take 27 MB of a 55 MB debug APK today. Nearest-neighbour art from detailed images has many colours and compresses poorly. A guess is 12-20 KB a frame, so 55-90 MB for the 71 sheets. P1 measures it. If it is too much: fewer poses first, then fewer colours, which would change the method and needs his yes.
- **Phone memory.** A 160 px frame holds 1.56 times a 128 px one and 2.78 times a 96 px one. Rows of at most 6 frames offset most of that: a cut of 10 rows is about 6 MB, near today's 5 MB. 07 APP-38 step 6 checks it.
- **Frames that do not match.** A generator redraws the figure every time: buckles, trim and size drift between poses. The pose guides, references, checks and retakes reduce that; they do not remove it. P1's GIFs show whether it is good enough.
- **Nine poses in a picture.** A wing or a long weapon can cross into the next cell, and a small figure gets less care in its face and hands. The empty margins and the edge check catch the first; P1 makes one row both in a grid and one by one, and Christian sees both.
- **Nearest-neighbour loses thin lines.** It keeps about one pixel in 18 from a 682 px cell (one in 41 from 1024), so blades, straps and eyes can break up. The prompt asks for bold shapes and thick weapons. The method stays as written unless Christian changes it.

## Other items
- **APP-170 (Down pose):** each generated sheet has its own kneeling or slumped `down` row, so APP-170 no longer re-bakes the 71 sheets this plan replaces. See its amendment.
- **APP-171 (terrain textures):** its 44 px an inch was set for 128 px figures. See its amendment.
- **APP-36 S5, APP-38:** wait for this item as before, now for the 160 px figures.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
