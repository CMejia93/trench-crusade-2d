# APP-272: each figure's targetable parts, marked on its picture (plan)

Written against 5c96342f (planning conversation). Read in the code and on the idle frames of all 88 sheets; nothing built.

**Model, size:** [Opus], about 1 h Active, a guess: nothing like it is in the logs, and most of it is checking 88 pictures by eye. One pull request with two commits (data, app), no gate.
**Order:** ⛓ waits for APP-271: it draws on its rangefinder and replaces its dots.
**Collisions checked (5c96342f):** APP-271: `Rangefinder.kt`, `HudTargets.kt`, locked. APP-146 (paused): redraws the same sheets on its own branches; amended in this commit so that its new sheets bring their parts. APP-36 S5: tunes sizes in play, not the sheets' pixels. Findings: none on sprites. Open PR 147 (APP-167): `HdBoard.kt`, it rebases on this work. Other unmerged branches: none but APP-146's touch the sheets or `bake.py`.

## Why
A sheet is one flat picture with the weapon, banner, hands and feet painted in. APP-271 can only say head, torso and legs by height, which is wrong for four-legged beasts and cannot tell a body from the banner beside it.

## Decided
- **Counts:** head, torso (shoulders and arms down to the wrist with it), legs down to the ankle, and wings, tails and horns that are the creature's own. Worn clothes, armour and helmets count with the part they cover.
- **Does not count (Rulebook p.15):** the base, hands or claws, feet or paws, and anything carried or attached: weapons, bayonets, shields, banners and poles, candles, crowns of flame, books, packs.
- The arms, wings, tails, horns and worn clothes are this plan's reading of "any part of the target model"; the book does not list them. Confirmed by Christian (2026-12-29), with shields and packs not counting.
- **The picture explains, the rules decide.** Line of Sight stays on the nine points (`Sight.BODY`). When they say it is not seen, nothing is marked.

## Steps, commit 1: the parts
1. **Data:** `app/src/main/assets/sprites/body-parts.json`, by sheet: `head`, `torso`, `legs`, `other` (named: wings, tail), each a list of polygons in the pixels of the idle row's first frame. A part is the solid pixels inside its polygons; every other solid pixel does not count. One file, so baking a sheet again does not lose it.
2. **Draft by script:** `tools/sprites/body_parts.py`. The painters already draw limb by limb (`standard_body` in `bake.py`: leg, torso, head, arm), so note which pixels each one paints, on a frame without its items, and cut hands and feet at the wrist and ankle joints. Where the baked frame does not match the committed one, or a figure is drawn whole (`redraw_court*.py`, the four-legged rig), write the polygons by hand.
3. **Check by eye:** the script also makes contact sheets of all 88, parts tinted and the rest grey, at 4x. Look at each, fix, and send the sheets to Christian with the pull request. Not a gate.

## Steps, commit 2: the app
1. **`BodyParts`** loads the file with the sheets. From a sheet and a height in inches it gives, on a grid of one cell per 4 px, the part each cell belongs to, using `SheetCut`'s scale and anchor and mirrored when the model faces left.
2. **On the model under the crosshair:** its parts are tinted, green where the eye sees them, no tint where terrain is in the way (`Sight.blocker` to each cell, once per model and view, not per frame). A thin outline in the part's colour; the picture stays readable. The nine dots go.
3. **The plate's third line** names the parts there are for that figure, ✔ or ✖ by the nine points as in APP-271 for head, torso and legs; `other` parts by their cells. The part under the crosshair is in bold; on a weapon, banner, hand, foot or the base it says `Does not count: carried, hand, foot or base`.
4. A model with no entry, or drawn as a token, keeps APP-271's dots.
5. The breathing idle moves a pixel or two: accepted. While the model plays another animation the tint is off.

## Tests
- `BodyPartsTest`: every sheet has an entry, with a head, a torso and legs (exceptions listed by name with the reason); the polygons lie in the frame; no part reaches the base below the anchor; each part covers at least 12 solid pixels. A new sheet without an entry fails.
- Of `Sight.BODY`'s points, as `SightPointsTest` does: at least 75% of the figures have each one on a part that counts. If a point falls short, write a finding; do not move the points here.
- The Hell Knights' banners, the Scripture Guardian's candles and book and the Hunter's bow do not count, by one named pixel each; the Praetor's wing does. A model facing left is mirrored.
- App: the crosshair on a sword says it does not count; behind sandbags only the upper parts are tinted; with no Line of Sight nothing is.
- App compile, `:app:compileKotlinWasmJs`, `:app:testAndroidHostTest`, `SpriteAtlasTest`, CI. Time to work out one model: under 5 ms on the PC. Pictures of a soldier, a beast, a banner bearer and a winged figure, in the open and half hidden.

**07:** smoke step 17: the parts that count are tinted on the model under the crosshair. No B test.

Commits: `APP: APP-272 which parts of each figure count for Line of Sight`, `APP: APP-272 the Eye view marks the parts that can be targeted`

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (APP-272) | 2026-12-29T14:57:14-05:00 | 2026-12-29T15:29:41-05:00 | 32m | 8e5e6a05, 2e9a15e4 | done |

APP-272: Started Dec 29 2:57 PM · Resolved Dec 29 3:29 PM Lima · Elapsed 32m · Active 32m

## Outcome APP-272 (2026-12-29)

**Intent:** see on a model's own picture which of its parts Line of Sight may be drawn to, without its base, hands, feet or anything it carries.

**Applied solution:** `tools/sprites/body_parts.py` paints each figure's idle frame again with its own rig, notes which limb each pixel is of, and writes the parts of all 88 sheets to `sprites/body-parts.json` (8e5e6a05). `BodyParts.kt` in the engine reads it and works out which 4 px cells of a figure an eye sees; the Eye view tints those green, outlines each part in its own colour, and the plate names the parts, the one under the crosshair in bold, or says that it does not count (2e9a15e4). The nine points still decide Line of Sight.

**Different from the plan:** the parts and the sight of each cell are in the engine, so they are tested without the app. Worn cloth goes with the part it hangs over; halos, crowns that float, flames, packs, quivers and banners do not count; horns, plumes and helmets are head; a beast's forelegs are legs. Every sheet has a head, a torso and legs, so the test has no exceptions. A part can be ✖ on the plate with a sliver of it tinted, or the other way round, as the plate follows the nine points.

**Tests:** `BodyPartsTest` (new; one model takes 0.1 ms on the PC; each of the nine points is on a part that counts of at least 75% of the figures), `CrosshairTest` (the plate, the tint), `test_pack_web_sprites.py`. The 88 figures were looked over on contact sheets; a soldier, a beast, a banner bearer and a winged figure drawn in the open and behind sandbags with the app's own code; the built page in Chromium at 1366x768 for a Leper-Pilgrim in full sight only.

**Left out:** nothing.

**Phone test:** none; smoke step 17.
