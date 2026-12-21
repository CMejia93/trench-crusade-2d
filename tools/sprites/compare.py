"""APP-146 contact sheet: each sheet's committed idle frame 0 (the old 96 px one, scaled x4/3 nearest-neighbour) beside the new
128 px one from out96/, with figurePx (opaque pixels, alpha > 96, from the anchor up, as SheetSprites measures it) for both.

  python3 compare.py court                         # every sheet of out96/ that the court assets also have
  python3 compare.py court praetor wretched        # chosen sheets
  python3 compare.py court --old <git-rev>         # the old frames from a commit instead of the working tree

Writes build/app-146/<faction>-compare.png (git-ignored) and prints one line per sheet: figurePx old, new, ratio, fill."""
import json, os, subprocess, sys, io
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "sprites")


def figure_px(im, atlas):
    s = atlas["frameWidth"]
    r = atlas["animations"]["idle"]["row"]
    fr = im.crop((0, r * s, s, r * s + s))
    a = fr.getchannel("A").point(lambda v: 255 if v > 96 else 0)
    box = a.getbbox()
    return 0 if not box else max(0, atlas["anchor"]["y"] - box[1]), fr


def load_old(faction, uid, rev):
    rel = f"app/src/main/assets/sprites/{faction}/{uid}"
    if rev:
        js = subprocess.run(["git", "show", f"{rev}:{rel}.json"], cwd=ROOT, capture_output=True).stdout
        png = subprocess.run(["git", "show", f"{rev}:{rel}.png"], cwd=ROOT, capture_output=True).stdout
        if not js:
            return None, None
        return json.loads(js), Image.open(io.BytesIO(png)).convert("RGBA")
    p = os.path.join(ASSETS, faction, uid)
    if not os.path.exists(p + ".json"):
        return None, None
    return json.load(open(p + ".json")), Image.open(p + ".png").convert("RGBA")


def main(argv):
    rev = None
    if "--old" in argv:
        i = argv.index("--old"); rev = argv[i + 1]; del argv[i:i + 2]
    faction, uids = argv[0], argv[1:]
    out = os.path.join(HERE, "out96")
    if not uids:
        uids = sorted(f[:-5] for f in os.listdir(out) if f.endswith(".json"))
    cells = []
    for uid in uids:
        na = json.load(open(os.path.join(out, uid + ".json")))
        ni = Image.open(os.path.join(out, uid + ".png")).convert("RGBA")
        nf, nfr = figure_px(ni, na)
        oa, oi = load_old(faction, uid, rev)
        if oa:
            of, ofr = figure_px(oi, oa)
            ofr = ofr.resize((round(ofr.width * na["frameWidth"] / oa["frameWidth"]),) * 2, Image.NEAREST)
        else:
            of, ofr = 0, None
        ratio = nf / of if of else 0
        print(f"{uid:24s} old {of:3d}/{oa['frameWidth'] if oa else 0}  new {nf:3d}/{na['frameWidth']}  ratio {ratio:4.2f}  fill {nf / na['frameWidth']:.0%}")
        cells.append((uid, ofr, nfr, of, nf))
    s = 128
    cols = 4
    rows = (len(cells) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * (2 * s + 12), rows * (s + 16)), (74, 70, 62, 255))
    d = ImageDraw.Draw(sheet)
    for i, (uid, o, n, of, nf) in enumerate(cells):
        x, y = (i % cols) * (2 * s + 12), (i // cols) * (s + 16)
        if o:
            sheet.alpha_composite(o, (x, y))
        sheet.alpha_composite(n, (x + s, y))
        d.text((x + 2, y + s + 2), f"{uid} {of}->{nf}", fill=(230, 224, 210, 255))
    os.makedirs(os.path.join(ROOT, "build", "app-146"), exist_ok=True)
    path = os.path.join(ROOT, "build", "app-146", f"{faction}-compare.png")
    sheet.resize((sheet.width * 2, sheet.height * 2), Image.NEAREST).save(path)
    print(path)


if __name__ == "__main__":
    main(sys.argv[1:])
