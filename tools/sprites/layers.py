"""Layered sprite framework: body-only sheets with per-frame sockets, and item atlases.

A unit's body sheet has no weapons or gear.  For every frame the atlas records four sockets
(64 px frame coordinates, screen angle in degrees, 0 = pointing right, clockwise positive):
  main  the weapon hand (melee weapon, pistol, grenade; the far hand for long guns)
  off   the other hand (shield, instrument)
  head  centre of the head (helmet, gas mask, muzzle, crown), angle = head tilt
  back  upper back (troop flag)
and whether each is drawn under or over the body.  Items are drawn once at 16 rotations;
each atlas cell records its pivot (the grip), and guns record their muzzle point.
"""
import math, json, os, sys
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE)); sys.path.insert(0, HERE)
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor64 as M
import praetor_grim as G

ANGLES = 16
OUT = os.path.join(HERE, "out")
os.makedirs(OUT, exist_ok=True)


# ---------- coordinate helpers ----------
def to64(pt96):
    return ((pt96[0] - M.X0) * M.SC / M.K, (pt96[1] - M.Y0) * M.SC / M.K)


def scr_angle(g, base3, dir3):
    a = g.s(base3)
    b = g.s(T.v3add(base3, dir3))
    return math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))


def sockets(g, p):
    J = g.J
    far_grip = p.get("grip", "near") == "far"
    hand = J["bhand"] if far_grip else J["fhand"]
    if far_grip:
        hand = (hand[0], hand[1], 2.0)
    main_dir = T.sag(p["wa"])
    off_dir = T.sag(p["bs"] + p["be"])
    t = math.radians(p["lean"] + p["head"])
    back = g.body(-3.6 * T.BD, 15, 0)
    s = {
        "main": [*map(lambda v: round(v, 1), to64(g.s(hand))), round(scr_angle(g, hand, main_dir), 1),
                 "under" if p.get("wback", 0) >= 0.5 else "over", 0 if p.get("hide_main") else 1],
        # with a two-handed gun in the far hand, a shield or instrument rides on the near forearm
        "off": ([*map(lambda v: round(v, 1), to64(g.s(J["fel"]))), round(scr_angle(g, J["fel"], T.sag(p["fs"] + p["fe"])), 1), "over", 1]
                if far_grip else
                [*map(lambda v: round(v, 1), to64(g.s(J["bhand"]))), round(scr_angle(g, J["bhand"], off_dir), 1), "under", 1]),
        "head": [*map(lambda v: round(v, 1), to64(g.s(J["head"]))), round(math.degrees(t), 1), "over", 1],
        "back": [*map(lambda v: round(v, 1), to64(g.s(back))), round(p["lean"] - 90, 1), "under", 1],
    }
    # four-armed models: the upper pair of hands
    for key, sid, layer in (("arm3", "f2", "over"), ("arm4", "b2", "under")):
        if sid + "hand" in J:
            h = J[sid + "hand"]
            s[key] = [*map(lambda v: round(v, 1), to64(g.s(h))), round(scr_angle(g, h, T.sag(p.get(sid + "wa", 90))), 1), layer, 1]
    return s


# ---------- body-only render ----------
def render_body(p, effects=(), fi=0, flash=False, burn_t=None):
    g = T.solve(p)
    big = Image.new("RGBA", (M.BIG, M.BIG), (0, 0, 0, 0))
    d = M.SD(ImageDraw.Draw(big))
    if p.get("wback", 0) >= 0.5:
        T.arm(d, g, "f", False)
    T.wings(d, g, p, fi, -1)
    T.arm(d, g, "b", False)
    T.leg(d, g, "b", False)
    T.tail(d, g, p)
    T.wings(d, g, p, fi, 1)
    T.leg(d, g, "f", True)
    T.torso(d, g, p)
    T.loincloth(d, g, p)
    T.head(d, g, p)
    if p.get("wback", 0) < 0.5:
        T.arm(d, g, "f", True)
    g.J["tip"] = T.v3add(g.J["fhand"], T.v3mul(T.sag(p["wa"]), 18))
    fxb = Image.new("RGBA", (M.BIG, M.BIG), (0, 0, 0, 0))
    T.fx_layer(M.SD(ImageDraw.Draw(fxb)), g, p, effects, fi)
    char = Q.reduce(big, 4)
    Q.tidy(char)
    char = Q.outline(char)
    if flash:
        Q.whiten(char)
    fx = Q.reduce(fxb, 3)
    if burn_t is not None:
        Q.burn(char, fx, burn_t, fi)
    frame = Image.new("RGBA", (M.S, M.S), (0, 0, 0, 0))
    cx, gy = to64((g.ox, R.GROUND))
    if p.get("sigil", 0) > 0:
        frame.alpha_composite(G.sigil(p["sigil"], cx, gy, fi))
    if p["shadow"] > 0:
        r = M.S * 16 / 64 * getattr(T, "BASE_SCALE", 1.0)
        ImageDraw.Draw(frame).ellipse([cx - r, gy - r * 0.2, cx + r - 1, gy + r * 0.1], fill=(12, 6, 10, int(110 * p["shadow"])))
    frame.alpha_composite(char)
    frame.alpha_composite(fx)
    return frame, sockets(g, p)


def build_body(unit_id, anims, extra=None):
    """anims: list of (name, fn, fps, loop, events, frame_flags_fn or None)"""
    rows = []
    for name, fn, fps, loop, events in anims:
        items = fn()
        frames, socks, flags = [], [], []
        for fi, it in enumerate(items):
            p = dict(it[0])
            p.setdefault("wing", 0.7)
            fr, sk = render_body(p, it[1], fi, it[2] if len(it) > 2 else False, it[3] if len(it) > 3 else None)
            frames.append(fr)
            socks.append(sk)
            flags.append({k: 1 for k in ("muzzle",) if p.get(k)})
        rows.append((name, frames, fps, loop, events, socks, flags))
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * M.S, len(rows) * M.S), (0, 0, 0, 0))
    gy = (R.GROUND - M.Y0) * M.SC / M.K
    atlas = {"model": unit_id, "image": f"{unit_id}_body.png", "frameWidth": M.S, "frameHeight": M.S,
             "view": "three-quarter", "facing": "right",
             "anchor": {"x": round((R.BASE["x"] - M.X0) * M.SC / M.K), "y": round(gy)},
             "sockets": "per frame: [x, y, angleDeg, under|over, visible]", "animations": {}}
    if extra:
        atlas.update(extra)
    for r, (name, frames, fps, loop, events, socks, flags) in enumerate(rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * M.S, r * M.S))
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events,
                                     "sockets": socks, "flags": flags}
    sheet.save(os.path.join(OUT, f"{unit_id}_body.png"))
    with open(os.path.join(OUT, f"{unit_id}_body.json"), "w") as f:
        json.dump(atlas, f, separators=(",", ":"))
    return sheet, atlas


# ---------- items ----------
class ItemPen:
    """Draws an item in its own frame: t along the item (grip at 0, toward the tip/muzzle), s across it (+ = underside)."""

    def __init__(self, d, ang, scale=1.0):
        self.d, self.a, self.k = d, math.radians(ang), scale
        self.c = (M.X0 + 32 * M.K / M.SC, M.Y0 + 32 * M.K / M.SC)   # 96-space point that lands on the 64 px centre

    def P(self, t, s):
        t, s = t * self.k, s * self.k
        ca, sa = math.cos(self.a), math.sin(self.a)
        return (self.c[0] + t * ca - s * sa, self.c[1] + t * sa + s * ca)

    def poly(self, pts, col):
        self.d.polygon([self.P(*q) for q in pts], fill=col)

    def seg(self, a, b, w, col):
        R.seg(self.d, self.P(*a), self.P(*b), w * self.k, col)

    def line(self, pts, col, w=1):
        self.d.line([self.P(*q) for q in pts], fill=col, width=w)

    def disc(self, c, r, col):
        R.disc(self.d, self.P(*c), r * self.k, col)

    def dot(self, c, col):
        self.d.point(self.P(*c), fill=col)


def render_item(draw_fn, scale=1.0):
    """16 rotations; returns list of (image, pivot) cropped to content."""
    cells = []
    for i in range(ANGLES):
        ang = i * 360 / ANGLES
        big = Image.new("RGBA", (M.BIG, M.BIG), (0, 0, 0, 0))
        pen = ItemPen(M.SD(ImageDraw.Draw(big)), ang, scale)
        draw_fn(pen)
        im = Q.reduce(big, 3)
        im = Q.outline(im)
        bb = im.getbbox()
        if not bb:
            cells.append((Image.new("RGBA", (1, 1)), (0, 0)))
            continue
        cells.append((im.crop(bb), (32 - bb[0], 32 - bb[1])))
    return cells


def build_items(unit_id, items, scale=1.0):
    """items: dict id -> (draw_fn, info dict).  Writes <unit>_items.png/json: one row per item, 16 cells."""
    rendered = {k: render_item(fn, scale) for k, (fn, info) in items.items()}
    cw = max(c[0].width for cells in rendered.values() for c in cells)
    ch = max(c[0].height for cells in rendered.values() for c in cells)
    sheet = Image.new("RGBA", (cw * ANGLES, ch * len(items)), (0, 0, 0, 0))
    atlas = {"model": unit_id, "image": f"{unit_id}_items.png", "cellWidth": cw, "cellHeight": ch, "angles": ANGLES,
             "notes": "Cell i is the item rotated i*22.5 degrees clockwise from pointing right. Draw it with its pivot on the socket.",
             "items": {}}
    for r, (k, cells) in enumerate(rendered.items()):
        piv = []
        for c, (im, pv) in enumerate(cells):
            ox, oy = (cw - im.width) // 2, (ch - im.height) // 2
            sheet.paste(im, (c * cw + ox, r * ch + oy))
            piv.append([pv[0] + ox, pv[1] + oy])
        info = dict(items[k][1])
        if "muzzle" in info:                       # convert item units to 64 px at this scale
            info["muzzle"] = [round(v * scale * M.SC / M.K, 1) for v in info["muzzle"]]
        atlas["items"][k] = {"row": r, "pivots": piv, **info}
    sheet.save(os.path.join(OUT, f"{unit_id}_items.png"))
    with open(os.path.join(OUT, f"{unit_id}_items.json"), "w") as f:
        json.dump(atlas, f, separators=(",", ":"))
    return sheet, atlas
