"""APP-146: a unit's sheet. `python bake160.py sultanate janissary` draws every row of its atlas from its parts at 160 px and writes the
PNG and JSON into build/app-146/sheets/<faction>/ (`--install`: into the app's assets); `--gifs` adds one GIF a row in build/app-146/gifs/<unit>/.
The rows and weapons are those of the sheet it replaces, so the engine finds them under the same names."""
import importlib, json, os, sys, time
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image
import assemble as A
import convert as C
import design
import poses as S
import weapons as W

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", ".."))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "sprites")


def calm_idle(frame):
    """APP-143's breath, as bake.calm_idle: the first frame held, all above the waist (55% down the figure) one pixel higher on frames 3 to 5"""
    ys = np.nonzero(frame[..., 3].any(1))[0]
    w = int(round(ys[0] + 0.55 * (ys[-1] - ys[0])))
    up = frame.copy()
    up[:w - 1] = frame[1:w]
    up[w - 1] = frame[w]
    return [up if i in (3, 4, 5) else frame for i in range(8)]


def one(job):
    faction, uid, row, i, weapon, ox, oy = job
    fig = importlib.import_module(faction).UNITS[uid]()
    return A.frame(fig, S.BIPED[row]()[i], W.WEAPONS[weapon], ox, oy, build=fig.build)


def bake(faction, uid, install=False, gifs=False):
    t0 = time.time()
    old = json.load(open(os.path.join(ASSETS, faction, uid + ".json"), encoding="utf8"))
    fig = importlib.import_module(faction).UNITS[uid]()
    ox, oy = design.offsets(fig)
    rows, jobs = [], []
    for name in old["animations"]:
        row, _, weapon = name.partition(":")
        rows.append((name, row, len(S.BIPED[row]())))
        jobs += [(faction, uid, row, i, weapon or old["default"]["melee"], ox, oy) for i in range(1 if row == "idle" else rows[-1][2])]
    with ProcessPoolExecutor(min(10, os.cpu_count() or 1)) as ex:
        done = iter(list(ex.map(one, jobs, chunksize=4)))
    frames = {n: calm_idle(next(done)) if r == "idle" else [next(done) for _ in range(k)] for n, r, k in rows}

    n = C.N
    sheet = np.zeros((n * len(rows), n * max(k for _, _, k in rows), 4), np.uint8)
    anims = {}
    for y, (name, row, k) in enumerate(rows):
        for x, f in enumerate(frames[name]):
            sheet[y * n:(y + 1) * n, x * n:(x + 1) * n] = f
        anims[name] = {"row": y, "frames": k, "fps": S.FPS[row], "loop": row in S.LOOP, "events": S.EVENTS.get(row, {})}
    fig.bare = True                                                    # the body's own height, without what stands above it and empty-handed
    top = int(np.nonzero(A.frame(fig, S.idle()[0], None, ox, oy, build=fig.build)[..., 3].any(1))[0][0])
    atlas = dict(old, frameWidth=n, frameHeight=n, anchor={"x": n // 2, "y": n - 2}, animations=anims, figurePx=n - 2 - top)
    folder = os.path.join(ASSETS, faction) if install else os.path.join(ROOT, "build", "app-146", "sheets", faction)
    os.makedirs(folder, exist_ok=True)
    png = os.path.join(folder, uid + ".png")
    Image.fromarray(sheet).save(png, optimize=True)
    with open(os.path.join(folder, uid + ".json"), "w", encoding="utf8", newline="\n") as f:
        json.dump(atlas, f, indent=1, ensure_ascii=False)
    if gifs:
        A.previews({name: (frames[name], S.FPS[row], row in S.LOOP) for name, row, _ in rows}, os.path.join(ROOT, "build", "app-146", "gifs", uid), scale=3)
    print("%s: %d rows, %d frames, %d KB, body %d px, %.0f s -> %s" % (uid, len(rows), sum(k for _, _, k in rows), os.path.getsize(png) // 1024, atlas["figurePx"], time.time() - t0, png))


if __name__ == "__main__":
    a = [x for x in sys.argv[1:] if not x.startswith("--")]
    for u in a[1:]:
        bake(a[0], u, "--install" in sys.argv, "--gifs" in sys.argv)
