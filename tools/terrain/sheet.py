"""APP-171: the pictures Christian approves the terrain from, in build/app-171/ (not shipped).

    python tools/terrain/sheet.py       # contact.png (every surface at 1x and 4x with a figure) and corner.png (a 6" x 6" corner)

Figures come from the app's assets at the size the 3D table draws them (RULES-14: the drawn body scaled to the miniature's height).
PILOT=<folder> takes janissary.png/.json from there (APP-146's 160 px pilot).
"""
import json, os, sys
from concurrent.futures import ProcessPoolExecutor
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import surfaces as S

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
SPR = os.path.join(ROOT, "app", "src", "main", "assets", "sprites")
OUT = os.path.join(ROOT, "build", "app-171")
_H = {m["id"]: m.get("heightMm", 0) for m in json.load(open(os.path.join(ROOT, "engine", "src", "main", "resources", "data", "v1.1", "models.json"), encoding="utf-8"))["items"]}


def font(n):
    try:
        return ImageFont.truetype("arial.ttf", n)
    except OSError:
        return ImageFont.load_default(n)


def figure(path, mid):
    """(RGBA idle frame cut at the feet, its pixels per inch on the table, the anchor's x in it)."""
    j = json.load(open(path + ".json"))
    a, fw, fh, an = j["animations"]["idle"], j["frameWidth"], j["frameHeight"], j["anchor"]
    f = Image.open(path + ".png").convert("RGBA").crop((0, a["row"] * fh, fw, a["row"] * fh + an["y"] + max(2, fh // 32)))
    top = f.getchannel("A").point(lambda v: 255 if v > 40 else 0).getbbox()[1]
    px = j.get("figurePx") or an["y"] - top
    return np.asarray(f), px / (_H[mid] / 25.4), an["x"], an["y"]


def figures():
    p = os.environ.get("PILOT")
    return {"wretched": figure(os.path.join(SPR, "court", "wretched"), "wretched"),
            "praetor": figure(os.path.join(SPR, "court", "praetor"), "praetor"),
            "yeoman": figure(os.path.join(SPR, "new-antioch", "yeoman"), "yeoman"),
            "janissary": figure(os.path.join(p, "janissary") if p else os.path.join(SPR, "sultanate", "janissary"), "janissary")}


# ---------- contact sheet ----------
def stand(bg, fig, scale, x, y):
    """Draws a figure on bg with its feet at (x, y), `scale` screen pixels an inch, nearest as the app does."""
    im, ppi, ax, ay = fig
    k = scale / ppi
    f = Image.fromarray(im).resize((max(1, round(im.shape[1] * k)), max(1, round(im.shape[0] * k))), Image.NEAREST)
    bg.paste(f, (round(x - ax * k), round(y - ay * k)), f)


def contact():
    figs = list(figures().values())
    figs = [figs[0], figs[2], figs[3]]
    ppi, n = S.PX_PER_INCH, S.tile_px()
    pw, ph = 170 + 384 + 14, 384 + 40
    cols, rows = 4, -(-len(S.SURFACES) // 4)
    W = Image.new("RGB", (cols * pw + 10, rows * ph + 60), (24, 22, 20))
    d = ImageDraw.Draw(W)
    d.text((10, 12), f"APP-171 terrain textures, {ppi} px an inch: left 1x, right 4x, each with a figure at its size on the table", font=font(26), fill=(235, 225, 200))
    for i, (name, _, use) in enumerate(S.SURFACES):
        x, y = 10 + i % cols * pw, 60 + i // cols * ph
        t = Image.fromarray(S.draw(name))
        tile = Image.new("RGB", (n * 3, n * 3))
        for a in range(9):
            tile.paste(t, (a % 3 * n, a // 3 * n))
        d.text((x, y), name, font=font(19), fill=(240, 230, 205))
        d.text((x + 170, y + 2), use, font=font(16), fill=(170, 160, 140))
        one = tile.crop((0, 0, 160, 384))
        stand(one, figs[i % 3], ppi, 80, 236)
        W.paste(one, (x, y + 26))
        big = tile.crop((0, 0, 96, 96)).resize((384, 384), Image.NEAREST)
        stand(big, figs[i % 3], ppi * 4, 190, 340)
        W.paste(big, (x + 170, y + 26))
    W.save(os.path.join(OUT, "contact.png"))


# ---------- the corner: boxes and standing figures, ray cast ----------
FLAT = {"earth": 0x4E4232, "mud": 0x3A3020, "scrub": 0x4E4232, "duckboards": 0x4A3624, "revetment": 0x5C4530, "sandbags": 0x9A8862, "sandbags-top": 0x9A8862,
        "brick": 0x8A7F70, "rock": 0x6A5B46, "rock-side": 0x4A3E30, "earth-side": 0x2E261C, "planks": 0x7A5A34, "rubble": 0x8A7F70, "ashlar": 0x7A7268}


def corner_boxes():
    """(x0, x1, y0, y1, z0, z1, top, side, turned): table inches, y up; the front of the picture is large z."""
    b = [(0, 6, -4.5, 0, 0, 4, "earth", "earth-side", 0), (0, 4.5, -4.5, -3, 4, 6, "duckboards", "earth-side", 1), (4.5, 6, -4.5, 0, 4, 6, "earth", "earth-side", 0)]
    e = 0.004                                                             # cells of other ground lie flush, a hair above
    b += [(x, x + 1, -0.2, e, z, z + 1, s, "earth-side", 0) for s, cs in (("scrub", ((3, 1), (4, 2), (3, 2), (5, 2), (2, 1), (5, 3), (4, 3))), ("mud", ((0, 2), (0, 3), (1, 3), (5, 4)))) for x, z in cs]
    b += [(0, 4.5, -3, 0 - e, 3.95, 4 + e, "revetment", "revetment", 0), (4.5 - e, 4.55, -3, 0 - e, 4, 6, "revetment", "revetment", 0)]
    b += [(i * 0.5, i * 0.5 + 0.5, 0, h, 0.2, 0.8, "rubble", "brick", 0) for i, h in enumerate((3.5, 3.5, 3.0, 2.5, 3.0, 2.0, 1.5))]
    b += [(0.2, 0.8, 0, h, 0.8 + i * 0.5, 1.3 + i * 0.5, "rubble", "brick", 0) for i, h in enumerate((3.0, 2.5, 1.5))]
    b += [(1.2 + i * 0.5, 1.7 + i * 0.5, 0, h, 3.2, 3.55, "sandbags-top", "sandbags", 0) for i, h in enumerate((0.72, 1.08, 1.08, 1.08, 0.72))]
    b += [(4, 6, 0, 1.5, 0, 1, "rock", "rock-side", 0), (5, 6, 0, 1.5, 1, 2, "rock", "rock-side", 0)]
    b += [(4.7, 5.5, 0, 0.8, 2.9, 3.7, "planks", "planks", 0)]
    return b


def render(ppi, w=1000, h=760, top_down=False):
    boxes, figs = corner_boxes(), figures()
    names = sorted({s for q in boxes for s in q[6:8]})
    tex = {s: (S.draw(s, ppi) if ppi else np.broadcast_to(S.rgb(FLAT[s]), (1, 1, 3))) for s in names}
    yy, xx = np.mgrid[0:h, 0:w]
    if top_down:
        k = 6.0 / w
        O = np.stack([(xx + 0.5) * k, np.full(xx.shape, 9.0), (yy + 0.5) * k], -1)
        D = np.broadcast_to(np.array([1e-9, -1.0, 1e-9]), O.shape)
        right = np.array([1.0, 0, 0])
    else:
        yaw, pitch = np.radians(-22.5), np.radians(42)
        back = np.array([np.sin(yaw) * np.cos(pitch), np.sin(pitch), np.cos(yaw) * np.cos(pitch)])
        right = np.array([np.cos(yaw), 0, -np.sin(yaw)])
        up = np.cross(back, right)
        t = np.tan(np.radians(15))
        eye = np.array([2.95, -0.55, 3.0]) + back * 17.0
        D = -back + right * ((xx + 0.5 - w / 2) / (h / 2) * t)[..., None] + up * ((h / 2 - yy - 0.5) / (h / 2) * t)[..., None]
        O = np.broadcast_to(eye, D.shape)
    O, D = O.reshape(-1, 3), D.reshape(-1, 3)

    def hit(O, D, best=None):
        inv = 1 / np.where(np.abs(D) < 1e-9, 1e-9, D)
        T, who, ax = np.full(len(O), 1e9), np.full(len(O), -1), np.zeros(len(O), int)
        for i, q in enumerate(boxes):
            lo, hi = np.array(q[0:6:2]), np.array(q[1:6:2])
            a, b = (lo - O) * inv, (hi - O) * inv
            near, far = np.minimum(a, b), np.maximum(a, b)
            t0 = near.max(1)
            ok = (t0 < far.min(1)) & (t0 > 1e-4) & (t0 < T)
            T[ok], who[ok], ax[ok] = t0[ok], i, near[ok].argmax(1)
        return T, who, ax

    T, who, ax = hit(O, D)
    P = O + D * T[:, None]
    col = np.tile(np.array([20.0, 18, 17]), (len(O), 1))
    n = np.zeros_like(P)
    seen = who >= 0
    n[np.arange(len(P)), ax] = -np.sign(D[np.arange(len(P)), ax])
    dens = ppi or 1
    for i, q in enumerate(boxes):
        for a in range(3):
            m = seen & (who == i) & (ax == a)
            if not m.any():
                continue
            im = tex[q[6] if a == 1 else q[7]]
            u, v = (P[m, 0], P[m, 2]) if a == 1 else (P[m, 0], -P[m, 1]) if a == 2 else (P[m, 2], -P[m, 1])
            if q[8] and a == 1:
                u, v = v, u
            k = im.shape[0]
            col[m] = im[np.floor(v * dens + 1e-6).astype(int) % k, np.floor(u * dens + 1e-6).astype(int) % k]
    sun = np.array([-0.45, 0.8, 0.5]); sun /= np.linalg.norm(sun)
    lit = np.clip(n @ sun, 0, 1)
    sT, sw, _ = hit(P + n * 0.01, np.broadcast_to(sun, P.shape))
    k = 0.62 + 0.62 * lit * np.where((sw >= 0) & (lit > 0), 0.25, 1)
    if top_down:
        k = np.where(P[:, 1] < -1, 0.8, 1.0)
    col[seen] = col[seen] * k[seen, None]

    face = np.array([-right[2], 0, right[0]])
    spots = [("yeoman", 2.4, 0, 2.6), ("praetor", 3.85, 0, 3.3), ("wretched", 1.5, -3, 5.2), ("janissary", 3.4, -3, 5.0)]
    for name, fx, fy, fz in sorted(spots, key=lambda s: s[3]):
        im, fppi, axx, ayy = figs[name]
        if top_down:                                                      # 2D: the model's round base
            r = np.hypot(P[:, 0] - fx, P[:, 2] - fz)
            rad = {"praetor": 25, "janissary": 16}.get(name, 12.5) / 25.4
            c = {"yeoman": (70, 110, 160), "praetor": (150, 50, 40), "wretched": (150, 50, 40), "janissary": (70, 110, 160)}[name]
            col[r < rad] = (18, 16, 14)
            col[r < rad - 0.05] = c
            continue
        c = np.array([fx, fy, fz])
        r = np.hypot(P[:, 0] - fx, P[:, 2] - fz)
        rad = {"praetor": 25, "janissary": 16}.get(name, 12.5) / 25.4
        col[seen & (np.abs(P[:, 1] - fy) < 0.02) & (r < rad)] *= 0.6             # its base's shade on the ground
        s = ((c - O) @ face) / (D @ face)
        Q = O + D * s[:, None]
        u = np.floor(((Q - c) @ right) * fppi + axx).astype(int)
        v = np.floor(ayy - (Q[:, 1] - fy) * fppi).astype(int)
        ok = (s > 0) & (s < T + 0.15) & (u >= 0) & (v >= 0) & (u < im.shape[1]) & (v < im.shape[0])
        px = im[np.where(ok, v, 0), np.where(ok, u, 0)]
        ok &= px[:, 3] > 40
        col[ok], T[ok] = px[ok, :3], s[ok]
    out = np.clip(col, 0, 255).reshape(h, w, 3).astype(np.uint8)
    if top_down:
        g = w // 6
        for i in range(1, 6):
            out[i * g, :] = out[i * g, :] * 0.72
            out[:, i * g] = out[:, i * g] * 0.72
    return out


def corner(jobs):
    w, h = 1000, 760
    W = Image.new("RGB", (w * 2 + 30, h * 2 + 110), (24, 22, 20))
    d = ImageDraw.Draw(W)
    for i, (title, im) in enumerate(jobs):
        x, y = 10 + i % 2 * (w + 10), 10 + i // 2 * (h + 50)
        d.text((x, y + 4), title, font=font(26), fill=(235, 225, 200))
        W.paste(Image.fromarray(im), (x + (w - im.shape[1]) // 2, y + 40))
    W.save(os.path.join(OUT, "corner.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    with ProcessPoolExecutor(5) as ex:                                     # five pictures, none needs another
        c = ex.submit(contact)
        r = [ex.submit(render, p) for p in (0, 44, 55)] + [ex.submit(render, 44, 756, 756, True)]
        im = [q.result() for q in r]
        corner([("A. Today: plain colours", im[0]), ("B. 44 px an inch (recommended)", im[1]), ("C. 55 px an inch", im[2]), ("D. The same corner on the 2D map, 44 px an inch", im[3])])
        c.result()
    print("build/app-171/contact.png, corner.png")
