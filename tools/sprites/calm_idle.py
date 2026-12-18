"""APP-143: rewrite the idle row of baked sheets as a calm idle (bake.calm_idle: frame 0 held still, specks dropped, the rows above the
waist lifted one pixel on frames 3-5, 5 fps). Every other row, the anchor and the rest of the atlas are left untouched.

A re-bake (`bake.build`) already does this; use this script for a sheet you do not want to re-bake. Moving a figure that stands beside
its base onto its anchor (`bake.CENTRE_DX`) needs a re-bake, since the in-art shadow must stay where it is.

Run from this folder:
  python3 calm_idle.py                 every sheet under app/src/main/assets/sprites/
  python3 calm_idle.py war-wolf sorcerer   only those sheets
  python3 calm_idle.py --check         change nothing; list the sheets whose idle row is not calm yet"""
import glob, json, os, sys
import numpy as np
from PIL import Image
import bake

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets", "sprites")


def idle_frames(sheet, atlas):
    a = atlas["animations"]["idle"]
    w, h = atlas["frameWidth"], atlas["frameHeight"]
    return [sheet.crop((i * w, a["row"] * h, (i + 1) * w, (a["row"] + 1) * h)) for i in range(a["frames"])]


def calm(path_json, write=True):
    """True when the sheet's idle row changed (or would change)"""
    atlas = json.load(open(path_json))
    png = os.path.join(os.path.dirname(path_json), atlas["image"])
    sheet = Image.open(png).convert("RGBA")
    old = idle_frames(sheet, atlas)
    new = bake.calm_idle(old, waist=bake.WAIST.get(atlas["model"]))
    a = atlas["animations"]["idle"]
    same = a["fps"] == bake.IDLE_FPS and len(new) == len(old) and all((np.asarray(x) == np.asarray(y)).all() for x, y in zip(old, new))
    if same or not write:
        return not same
    w, h = atlas["frameWidth"], atlas["frameHeight"]
    if len(new) > sheet.width // w:
        raise SystemExit(f"{atlas['model']}: the sheet has fewer than {len(new)} columns")
    for i in range(sheet.width // w):                       # clear the whole row, then paste the new frames
        sheet.paste((0, 0, 0, 0), (i * w, a["row"] * h, (i + 1) * w, (a["row"] + 1) * h))
    for i, fr in enumerate(new):
        sheet.paste(fr, (i * w, a["row"] * h))
    a["frames"], a["fps"] = len(new), bake.IDLE_FPS
    sheet.save(png)
    with open(path_json, "w") as f:                         # the same format bake.build writes
        json.dump(atlas, f, indent=1)
    return True


if __name__ == "__main__":
    args = sys.argv[1:]
    if "--help" in args or "-h" in args:
        print(__doc__)
        sys.exit(0)
    check = "--check" in args
    names = [a for a in args if not a.startswith("--")]
    files = sorted(glob.glob(os.path.join(ROOT, "*", "*.json")))
    if names:
        files = [f for f in files if os.path.basename(f)[:-5] in names]
    changed = [os.path.basename(f)[:-5] for f in files if calm(f, write=not check)]
    print(("not calm: " if check else "rewritten: ") + (", ".join(changed) or "none"), f"({len(files)} sheets read)")
    sys.exit(1 if check and changed else 0)
