"""APP-171: writes the terrain textures: one PNG a surface and the atlas the app loads (see README.md).

    python tools/terrain/bake.py            # app/src/main/assets/terrain/
    python tools/terrain/bake.py --check    # exit 1 when a surface shows a seam or the committed files are not what the code draws
"""
import json, os, sys
import numpy as np
from PIL import Image
import surfaces as S

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets", "terrain")


def seam(a):
    """How much rougher the joint of two copies is than the roughest line inside the tile (a plate's or a course's own joint; about 1 or less when there is no seam)."""
    a = a.astype(float)
    r = []
    for ax in (0, 1):
        d = np.abs(a - np.roll(a, 1, ax)).mean((1 - ax, 2))
        r.append(d[0] / d[1:].max())
    return max(r)


def main():
    tiles = [(n, S.draw(n)) for n, _, _ in S.SURFACES]
    px = S.tile_px()
    strip = np.concatenate([t for _, t in tiles])                       # layers one under another: a texture array's own layout
    meta = {"tile": px, "inches": S.TILE_INCHES, "layers": [n for n, _ in tiles]}
    if "--check" in sys.argv:
        bad = [f"{n}: seam {seam(t):.2f}" for n, t in tiles if seam(t) > 1.35]
        try:
            if not np.array_equal(np.asarray(Image.open(os.path.join(OUT, "terrain.png")).convert("RGB")), strip):
                bad.append("terrain.png is not what the code draws: run bake.py")
        except FileNotFoundError:
            bad.append("terrain.png is missing: run bake.py")
        print("\n".join(bad) or f"{len(tiles)} surfaces: no seams, the atlas is up to date")
        sys.exit(bool(bad))
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(strip).save(os.path.join(OUT, "terrain.png"), optimize=True)
    with open(os.path.join(OUT, "terrain.json"), "w", encoding="utf-8", newline="\n") as f:
        f.write(json.dumps(meta, indent=1) + "\n")
    one = os.path.join(OUT, "..", "..", "..", "..", "..", "build", "app-171", "tiles")   # single PNGs are for looking at, not shipped
    os.makedirs(one, exist_ok=True)
    for n, t in tiles:
        Image.fromarray(t).save(os.path.join(one, n + ".png"))
    print(f"{len(tiles)} surfaces of {px} px, {strip.nbytes // 3 * 4 / 1e6:.2f} MB as a texture")


if __name__ == "__main__":
    main()
