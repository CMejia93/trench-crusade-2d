# Terrain texture generator (APP-171)

Draws the table's pixel-art surfaces by code (original art; Python 3 with numpy and Pillow). Shading is the figures' (`tools/sprites/bake.py`, `finish_flat`): three hard tones, a dark line, light from the upper left.

- `python tools/terrain/bake.py` writes `app/src/main/assets/terrain/terrain.png` (the layers one under another, a texture array's layout) and `terrain.json` (tile size in pixels and inches, layer names in order), and one PNG a surface in `build/app-171/tiles/` to look at.
- `python tools/terrain/bake.py --check` fails when a surface shows a seam or the committed atlas is not what the code draws.
- `python tools/terrain/sheet.py` writes the approval pictures to `build/app-171/`: `contact.png` (every surface at 1x and 4x with a figure) and `corner.png` (a 6" x 6" corner in 3D, plain and textured, and on the 2D map). `PILOT=<folder>` takes the Janissary from there.

**Density:** `surfaces.PX_PER_INCH` (44; `TC_TERRAIN_PPI=55` tries another). A tile covers 2.9", 128 px at 44 and 160 px at 55, and repeats with no seam. The same shapes are counted per tile, so the density changes how fine they are, not how big.

**Adding a surface:** write a painter `def name(t)` in `surfaces.py` and add it at the END of `SURFACES` (the order is the layer order). In a side tile, up in the picture is up on the table. Slats, boards and courses run left to right; the app turns the texture where a trench runs the other way.
