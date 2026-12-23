# HD-2D table view (spike)

Status 2026-12-12: first spike, behind the **3D** button in the top right corner of the map (on by default; the 2D/3D button sits in the top right corner of the map). Plan and estimates: `plans/isometric-map-plan.md` in the project files.

## What it is
- Filament 1.75.1 (`filament-android`) draws the table in 3D: ground blocks at their heights, cliffs, walls and towers as stone columns, one low-poly prop per `Look`, fire and lava with a warm light and a glowing flame.
- Models are flat pictures standing on their cell, facing the camera (HD-2D). Placeholder art is drawn in code (`TableRenderer.figureBitmap`): a hooded figure in the side's colours with the model's letter.
- Look: low warm sun with soft shadows (DPCF), cool sky fill, SSAO, bloom, tilt-shift depth of field (the scene is real size, an inch is 2.54 cm, so an f/8 lens with the blur capped at 8 px gives a light miniature-table softness), fog, vignette, filmic tone mapping.
- Fixed pitch camera from a diagonal corner; the ⟲ ⟳ buttons turn it a quarter. Drag pans, pinch zooms, − + ⤢ work as on the flat map.
- Move/deploy highlights and objectives are laid on the table in 3D (so terrain hides them); a Compose layer on top draws rings round the active model and targets, the route and the line of sight at eye height, and takes the taps.
- An fps counter sits in the bottom right corner, for the performance check.

## Code
- `engine/.../play/TableCamera.kt`: the camera math (projection, tap ray, picking over the height grid, pan/zoom/turn). Shared by the renderer and the touches.
- `engine/.../play/TableMesh.kt`: the table mesh from a `Board` (colours, columns, props).
- `engine/.../play/TableSprites.kt`: where models stand and which picture a tap hits.
- Tests: `TableViewTest` (mesh faces, winding, projection round trip, picking behind a tall column, panning, picking a model).
- `app/.../TableRenderer.kt`: Filament scene; `TableRenderer.Dials` holds the light and blur values for tuning on the device.
- `app/.../HdBoard.kt`: the Compose pane; `GameScreen` switches to it with the 3D button.
- Materials: `app/src/main/materials/*.mat`, compiled to `app/src/main/assets/materials/*.filamat` with `tools/build_materials.sh` and the matc of the same Filament release.

## Why Filament 1.75.1
Releases from 1.76 on depend on kotlin-stdlib 2.4.0, which the project's Kotlin 2.2.20 compiler could not read. Since BUILD-31 (Kotlin 2.4.21) Kotlin no longer holds Filament here; moving to a newer one means rebuilding the materials with the matching matc.

## Known gaps (later phases)
- No animations in 3D yet (models jump), no blast areas, no legend, no marker pips on models; the camera does not follow the action.
- Rings, the route and the line of sight are still drawn flat over the picture.
- It renders every frame while the 3D view is open (for the fps reading); a later phase renders only on change.
- If the pictures show upside down, flip the quad's uv in `TableRenderer` (the texture orientation could not be checked without a device).
