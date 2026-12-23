#!/usr/bin/env python3
"""BUILD-23: packs the sprite sheets for the web site, one bundle per faction.

The web page draws only each sheet's idle row (the 3D table is Android only), so a bundle holds those rows, one under another,
in a lossless WebP:
  <out>/<faction>.webp
  <out>/<faction>.json   {"image": "<faction>.webp", "sheets": {sheet: {"y": top of its row, "atlas": the sheet's own JSON}}}
  <out>/index.json       {sheet: faction}

  python3 tools/pack_web_sprites.py app/src/main/assets/sprites <out>
Needs Pillow (pip install pillow). `gradlew :app:webSite` runs it.
"""
import json
import sys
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


def pack(sprites: Path, out: Path) -> dict:
    """Writes every bundle and index.json; returns the index."""
    out.mkdir(parents=True, exist_ok=True)
    for old in [*out.glob("*.webp"), *out.glob("*.json")]:
        old.unlink()
    index = {}
    for folder in sorted(p for p in sprites.iterdir() if p.is_dir()):
        for sheet in pack_faction(folder, out):
            if sheet in index:
                raise ValueError(f"two sheets called {sheet}: {index[sheet]} and {folder.name}")
            index[sheet] = folder.name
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
