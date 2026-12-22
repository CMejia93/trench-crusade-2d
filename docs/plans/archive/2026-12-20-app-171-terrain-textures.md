# APP-171: pixel-art terrain textures, at the figures' pixel size, in 3D and 2D (plan)

Written against 01b1a74 (main, 2026-12-20; the planner in the Team planning project). No code changed.

**Lane, model, size:** [THREAD] [Opus]. 4-6 h Active in four parts, a gate after P1. It covers art, a Filament material and the 2D board. Compare APP-143 (45 min to re-bake every sheet) and the sprite parts of APP-63 (20-50 min a faction).

## Christian's choices (2026-12-20, this planning conversation)
- "Textures for the terrain too, in the same pixel-art style as the figures."
- **Pixel size:** the figures' own, in 3D and 2D. A figure frame is 128 px (APP-146, backlog; 96 px until it lands) over `SheetSprites.FRAME_INCHES = 2.9"`, so about **44 texture pixels per inch**. Christian approves a contact sheet before the textures are used.

## Today (01b1a74)
- 3D: `TableMeshes.build` (`engine/.../play/TableMesh.kt` ~176) makes one mesh with positions, normals and a colour per vertex. `terrain.mat` (`app/src/main/materials/`) is lit, masked, and reads only the vertex colour. It also carries APP-50's see-through cut (`focus`, `camPos`, `cut`). Materials are built by `tools/build_materials.sh` into `app/src/main/assets/materials/*.filamat`.
- 2D: `app/.../Board.kt` `renderTerrain` (~443) caches a bitmap per `TerrainKey`, drawing each cell with `drawTile` (~212) in flat colours and shapes per `Terrain` and `Look`. `TileDrawTest` checks it.
- Figures: baked by `tools/sprites/` (Python and Pillow, original art, palette in `kit.py`), drawn with nearest filtering (`TableRenderer.pixelSampler` ~78).

## Parts
- **P1, the textures (about 1.5-2 h), then a gate.**
  1. A generator in `tools/terrain/` (Python and Pillow, like `tools/sprites/`, original art). Each surface is a tile of 128 x 128 px (2.9" at 44 px per inch) that repeats with no seam, using the figures' palette and shading (`kit.py`). The surfaces: earth, mud, grass and scrub, trench duckboards, sandbag, brick masonry, dressed stone, rough stone (rock shelf and cliff sides), timber planks, rubble, metal (wrecks, the gun), barbed wire over earth, swamp water, stream and river water, lava, statue stone, and the table's edge. Make a top variant and a side variant where they differ (brick courses run along a wall's face).
  2. A README in `tools/terrain/` explaining how to run it, and its output: one PNG per surface plus a texture array or atlas for the app (`app/src/main/assets/terrain/`).
  3. **Gate:** a contact sheet goes to Christian (`build/app-171/`, or `/mnt/project-files/app-171/` in a cloud thread). It shows every surface at 1:1 and at 4x, a figure standing on each at the same scale, and a mock 6" x 6" corner with a wall, sandbags and a trench. He approves the look and the pixel size before P2.
- **P2, 3D (about 1.5-2 h).**
  1. Failing tests first (`TableViewTest`): every vertex has a surface id; a top and a side of the same piece may differ; each surface's texels come out at 44 per inch whatever the piece's size.
  2. `TableMesh` gets a surface id per vertex, carried in `uv0` or a second attribute. `terrain.mat` samples a `sampler2dArray` with nearest filtering and repeat. Its texture coordinates come from the world position (x and z on tops, along the face and y on sides), so the density stays the same on every piece. The vertex colour stays as a tint and for shading, so cliffs, glows and the darkened fired gun (APP-160, finding) still work. Keep APP-50's cut unchanged. Rebuild the `.filamat` on the PC.
  3. `TableRenderer` loads the array once and frees it with the table. Texture memory stays under about 2 MB for 20 layers.
- **P3, 2D (about 1 h).** `drawTile` fills each cell with its surface's tile, cut at the cell's place in the repeating texture so neighbouring cells join. Draw with no filtering (`FilterQuality.None`). Line pieces keep their turned shapes, drawn with their surface. The cached bitmap per `TerrainKey` stays. Update `TileDrawTest`.
- **P4, the close (about 20 min).** 07: change the smoke line for the table ("the terrain is textured in the figures' pixel style, in 3D and 2D"). Add a B test for frame rate only if the textured table draws slower than today on the PC emulator. `CLAUDE.md` needs no change. Add a line to `tools/terrain/README.md` for each new surface a later piece needs.

## Tests to run
`python tools/quicktest.py --run` (P2 changes `:engine`). The app compile and `:app:testDebugUnitTest` in P2 and P3.

## Order and locks
- ⛓ waits for SCENARIOS-6: its new pieces and looks (masonry, statues, barracks, sandbag shapes) are among the surfaces, and it changes the same `TableMeshes.prop` and `column` code that P2 changes.
- APP-146 (128 px figures) can land before or after this item: the density is set for 128 px already, and the contact sheet uses whatever figures are in the assets.
- APP-168 (blast sphere) and MOVE-17 P6 also change the 3D table. They are ordered, not locked: P2 keeps the material's parameters and adds to them.

Commits: `APP: APP-171 P1 terrain textures generator`, `APP: APP-171 P2 textured 3D table`, `APP: APP-171 P3 textured 2D board`.

## Amendment (2026-12-21, SCENARIOS-10)
SCENARIOS-10 (backlog, runs first) adds dug trenches 3" below the table, drawn with revetment walls (timber planks over earth) and duckboards on the floor, and a slab that reaches below the lowest ground. P1 adds a side variant for the revetment and the slab's cut at the table edge where a trench meets it; the mock 6" x 6" corner shows a dug trench. P2's texture coordinates come from the world position, so faces below 0" need no special case; check one in `TableViewTest`. Ordered after SCENARIOS-10 (both change `TableMeshes.build`'s sides), no lock. Size and tag unchanged.

## Amendment (2026-12-21, SCENARIOS-11)
SCENARIOS-11 (backlog, runs first) adds a 1" outer rim along the left and right edges of every book-zone table: board cells 3" high that no model enters, drawn as an earth bank with revetment toward the zone trench's corridor. P2 textures it with the same earth top and revetment side as the banks and SCENARIOS-10's dug trenches; P3 shades it in 2D as a bank. Ordered, not locked.

## Amendment (2026-12-21, SCENARIOS-12)
SCENARIOS-12 (backlog, runs first) makes the whole 6" zone a trench corridor and adds a 1" parapet between each zone and No Man's Land, 3" high, drawn as the rim is (earth bank, revetment toward the corridor). The parapet gets the rim's bank texture; the zone trench has no inner bank left to texture.

## Amendment (2026-12-21, APP-146)
APP-146 now makes the figures outside the Court 160 px a frame (`docs/plans/2026-12-21-app-146-generated-sprites-160.md`); the Court stays at 128. The generator takes the density as one constant. P1's contact sheet shows 44 px an inch and 55 (44 x 160/128) beside a figure of each kind, and Christian picks one at the gate. If APP-146's pilot is not in the assets yet, use 44.

## Execution log
| Session | Start | End | Duration | Commits | Result |
|---|---|---|---|---|---|
| 1 (P1) | 2026-12-21T22:44:13-05:00 | 2026-12-21T22:50:04-05:00 | 6m | bee0f39c | part: P1; gate: the contact sheet's look, and 44 or 55 px an inch |
| 2 (P2 to P4) | 2026-12-21T22:51:51-05:00 | 2026-12-21T23:08:33-05:00 | 17m | `APP: APP-171 P2 textured 3D table`, `APP: APP-171 P3 textured 2D board` | done |

Started 2026-12-21T22:44:13-05:00 · Resolved 2026-12-21T23:08:33-05:00 · Elapsed 24m · Active 23m

P1 notes: 21 surfaces (two more than listed: the top of a sandbag wall, and hedge leaves). Since RULES-14 the 3D table scales each figure to its miniature's height, so figures no longer share one density: idle frames measure 32.8 to 63.9 px an inch at 128 px (17 sheets, median 48.7), median 35.1 at 96 px (71 sheets), and about 67 for APP-146's 160 px Janissary. No terrain density matches them all; 44 sits among them. Atlas 1.38 MB as a texture at 44.

## Outcome (2026-12-21)
**Intent.** The table was plain coloured faces under pixel-art figures. Give it original pixel-art textures at about the figures' pixel size, the same ones in 3D and on the 2D map. Christian approved the look at 44 px an inch.

**Applied solution.**
- `tools/terrain` draws 21 seamless surfaces, 128 px to 2.9", into `app/src/main/assets/terrain/terrain.png`.
- 3D: every vertex of `TableMesh` carries its place in the tile and its layer (`Surface`); its colour is now a tint and shade over the texture. `terrain.mat` samples a `sampler2dArray`, nearest up close, repeating; APP-50's cut is unchanged. `TableRenderer` loads the array once and frees it (about 1.8 MB with mipmaps). `terrain.filamat` was rebuilt with Filament 1.75.1's `matc`, which gives the committed bytes for the unchanged `sprite.mat`.
- 2D: `TerrainTiles` fills each cell from the same picture, cut at the cell's place on the table, so neighbours join; `TableMeshes.fromAbove` names each cell's surface for it. Decks show the planks. Until the picture is loaded (and in tests without it) the plain colours are drawn as before. The web site carries the picture too.
- Tests: 5 new in `TableViewTest`, `TerrainTilesTest` (6). Run on the PC emulator against `main` in the same match: same overall brightness, median frame 17 ms against 25 ms.

**Different from the plan.** Mortar lines and plank faces that the mesh drew as geometry are gone, the texture draws them. A trench's boards lie across it whichever way it runs. On the 2D map mud, water and wire are always drawn, as things on the table; the tints and badges that say what they do still show only with the terrain properties. Hills take the scrub texture and shelves and crags the rock one, by the piece's name.

**Left out.** Nothing. **Phone test:** none; a line in 07's smoke check, step 3.
