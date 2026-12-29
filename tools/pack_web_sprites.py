#!/usr/bin/env python3
"""BUILD-23: packs the sprite sheets for the web site, one bundle per faction.

The 2D screens draw only each sheet's idle row, so a bundle holds those rows, one under another, in a lossless WebP. The 3D table
plays the other rows too, so each sheet is also there whole, by itself: a match fetches only those of its own models (APP-120):
  <out>/<faction>.webp
  <out>/<faction>.json   {"image": "<faction>.webp", "sheets": {sheet: {"y": top of its row, "atlas": the sheet's own JSON}}}
  <out>/index.json       {sheet: faction}
  <out>/sheets/<sheet>.webp

  python3 tools/pack_web_sprites.py app/src/main/assets/sprites <out>
Needs Pillow (pip install pillow). `gradlew :app:webSite` runs it.
"""
import json
import shutil
import sys
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

try:
    from PIL import Image
except ImportError:
    sys.exit("pack_web_sprites: Pillow is missing: pip install pillow")


def pack_faction(folder: Path, out: Path) -> list:
    """Writes one faction's bundle and returns the names of its sheets."""
    rows, sheets, top = [], {}, 0
    for path in sorted(folder.glob("*.json")):
        atlas = json.loads(path.read_text(encoding="utf-8"))
        idle = atlas["animations"].get("idle")
        if idle is None:
            continue
        w, h = idle["frames"] * atlas["frameWidth"], atlas["frameHeight"]
        y = idle["row"] * h
        with Image.open(folder / atlas["image"]) as image:
            if w > image.width or y + h > image.height:
                raise ValueError(f"{path}: the idle row is outside {atlas['image']}")
            rows.append(image.convert("RGBA").crop((0, y, w, y + h)))
        sheets[path.stem] = {"y": top, "atlas": atlas}
        top += h
    if not rows:
        return []
    bundle = Image.new("RGBA", (max(r.width for r in rows), top))
    for row, entry in zip(rows, sheets.values()):
        bundle.paste(row, (0, entry["y"]))
    name = folder.name
    bundle.save(out / f"{name}.webp", "WEBP", lossless=True, method=6, exact=True)
    (out / f"{name}.json").write_text(json.dumps({"image": f"{name}.webp", "sheets": sheets}, separators=(",", ":")), encoding="utf-8")
    return list(sheets)


def whole(atlas: Path, out: Path) -> None:
    """Writes one sheet with all its rows."""
    with Image.open(atlas.parent / json.loads(atlas.read_text(encoding="utf-8"))["image"]) as image:
        image.convert("RGBA").save(out / f"{atlas.stem}.webp", "WEBP", lossless=True, method=4, exact=True)


def pack(sprites: Path, out: Path) -> dict:
    """Writes every bundle, the whole sheets and index.json; returns the index."""
    sheets = out / "sheets"
    sheets.mkdir(parents=True, exist_ok=True)
    for old in [*out.glob("*.webp"), *out.glob("*.json"), *sheets.glob("*.webp")]:
        old.unlink()
    index = {}
    for folder in sorted(p for p in sprites.iterdir() if p.is_dir()):
        for sheet in pack_faction(folder, out):
            if sheet in index:
                raise ValueError(f"two sheets called {sheet}: {index[sheet]} and {folder.name}")
            index[sheet] = folder.name
    with ThreadPoolExecutor() as pool:  # Pillow lets go of the interpreter while it packs
        list(pool.map(lambda sheet: whole(sprites / index[sheet] / f"{sheet}.json", sheets), index))
    parts = sprites / "body-parts.json"  # APP-272: which parts of each figure count for Line of Sight
    if parts.exists():
        shutil.copyfile(parts, out / parts.name)
    (out / "index.json").write_text(json.dumps(index, indent=1), encoding="utf-8")
    return index


def size(folder: Path) -> int:
    return sum(p.stat().st_size for p in folder.rglob("*") if p.is_file())


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    source, target = Path(sys.argv[1]), Path(sys.argv[2])
    packed = pack(source, target)
    print(f"web sprites: {len(packed)} sheets, {size(source) / 1e6:.1f} MB of sheets packed into {size(target) / 1e6:.1f} MB")
