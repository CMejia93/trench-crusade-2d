#!/usr/bin/env python3
"""A contact sheet (BUILD-44): two to four screenshots in one picture, each labelled with its file name, none shrunk.

  py -3.12 tools/sheet.py out.png a.png b.png [c.png [d.png]]

One row when it fits, else two columns. It refuses a fifth, and says to make two pictures when the sheet would be larger than Claude
is shown without shrinking: 2576 px on the long edge and 4784 patches of 28 x 28 px (the vision docs, "high-resolution" models,
4.7 and later; the sizes in this PC's session files agree). For overview checks only (docs/05-code-conventions.md, "Screens").
Needs Pillow (pip install pillow).
"""
import math, os, sys

MAX_EDGE, MAX_PATCHES, PATCH = 2576, 4784, 28
LABEL, GAP = 26, 8


def fits(w, h):
    return max(w, h) <= MAX_EDGE and math.ceil(w / PATCH) * math.ceil(h / PATCH) <= MAX_PATCHES


def layout(sizes, columns):
    """(width, height, [(x, y) of each picture's label]) with the pictures in rows of `columns`."""
    at, width, y = [], 0, 0
    for r in range(0, len(sizes), columns):
        x, high = 0, 0
        for w, h in sizes[r:r + columns]:
            at.append((x, y))
            x += w + GAP
            high = max(high, h)
        width = max(width, x - GAP)
        y += LABEL + high + GAP
    return width, y - GAP, at


def main(argv):
    if len(argv) < 3 or argv[0].startswith("-"): sys.exit(__doc__)
    out, shots = argv[0], argv[1:]
    if len(shots) > 4: sys.exit(f"sheet: at most four screenshots, not {len(shots)}: make two pictures")
    try:
        from PIL import Image, ImageDraw, ImageFont
    except ImportError:
        sys.exit("sheet: Pillow is missing: run it with py -3.12, or pip install pillow")
    pictures = [Image.open(p).convert("RGB") for p in shots]
    sizes = [p.size for p in pictures]
    for columns in (len(shots), 2):
        width, height, at = layout(sizes, columns)
        if fits(width, height): break
    else:
        sys.exit(f"sheet: {width} x {height} would be shrunk for Claude: make two pictures, or read each screenshot by itself")
    sheet = Image.new("RGB", (width, height), (255, 0, 255))   # the gaps stand out from any screen
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default(18)
    for path, picture, (x, y) in zip(shots, pictures, at):
        draw.rectangle((x, y, x + picture.width - 1, y + LABEL - 1), fill=(0, 0, 0))
        name = os.path.basename(path)
        while len(name) > 1 and draw.textlength(name, font=font) > picture.width - 8: name = name[1:]
        draw.text((x + 4, y + 3), name, fill=(255, 255, 255), font=font)
        sheet.paste(picture, (x, y + LABEL))
    sheet.save(out)
    print(f"{out}: {width} x {height}, {len(shots)} screenshots")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
