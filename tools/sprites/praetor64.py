"""Praetor, 64x64 frames on a 32 px base, three-quarter view (original design).

Uses the three-quarter rig from praetor34.py (designed in a 96 px space), draws it on a
192 px canvas through a scaling proxy, then reduces by 3 to 64 px.  The proxy draws every
1 px line or point as 3 px, so fine details land as exactly one pixel in the final sprite.
Run: python3 praetor64.py   (needs praetor.py, praetor32.py, praetor34.py beside it)
"""
import math, json, os
from PIL import Image, ImageDraw
import praetor as R
import praetor32 as Q
import praetor34 as T

S, K, BIG = 64, 3, 192
X0, Y0, WIN = 4, 9, 84       # 96-space window shown in the frame (84 units -> 64 px)
SC = BIG / WIN
OUT_DIR = R.OUT_DIR
Q.S, Q.K = S, K           # reduction helpers in praetor32 now work at 64
T.BW, T.BD, T.LW = 1.45, 1.25, 1.35   # broad, heavy body


def ff(u, extra=0.2):
    """forward offset of the breastplate's front face at height u"""
    return (T.D0 + (T.D1 - T.D0) * u / 17) * T.BD + extra


class SD:
    """ImageDraw stand-in: takes 96-space coordinates, draws on the 192 px canvas."""

    def __init__(self, d):
        self.d = d

    @staticmethod
    def _pts(pts):
        if pts and isinstance(pts[0], (int, float)):
            pts = list(zip(pts[0::2], pts[1::2]))
        return [((x - X0) * SC, (y - Y0) * SC) for x, y in pts]

    @staticmethod
    def _w(w):
        return max(3, int(round(w * SC)))

    def polygon(self, pts, fill=None, **kw):
        self.d.polygon(self._pts(pts), fill=fill)

    def line(self, pts, fill=None, width=1, **kw):
        self.d.line(self._pts(pts), fill=fill, width=self._w(width), joint="curve")

    def point(self, xy, fill=None):
        for x, y in self._pts(xy if isinstance(xy, list) else [xy]):
            self.d.rectangle([x - 1, y - 1, x + 1, y + 1], fill=fill)

    def ellipse(self, box, fill=None, **kw):
        x0, y0, x1, y1 = box
        self.d.ellipse([(x0 - X0) * SC, (y0 - Y0) * SC, (x1 - X0) * SC, (y1 - Y0) * SC], fill=fill)

    def arc(self, box, start, end, fill=None, width=1):
        x0, y0, x1, y1 = box
        self.d.arc([(x0 - X0) * SC, (y0 - Y0) * SC, (x1 - X0) * SC, (y1 - Y0) * SC], start, end, fill=fill, width=self._w(width))


# ---------- extra detail that only reads at 64 px ----------
_wing, _torso, _head, _sword, _leg, _arm = T.wing, T.torso, T.head, T.sword, T.leg, T.arm


def wing_detail(d, g, root, side, elev, arm_len, fingers, memb, bone, hi=None):
    _wing(d, g, root, side, elev, arm_len, fingers, memb, bone, hi)
    e = math.radians(elev)
    A = T.norm((0.1 if side < 0 else -0.35, math.sin(e), side * math.cos(e) * (2.0 if side < 0 else 1.0)))
    W = T.v3add(root, T.v3mul(A, arm_len))
    Dn = T.norm((-0.25, -1.0, side * 0.15))
    vein = Q.MEMB_SH if side > 0 else (40, 24, 50, 255)
    for phi, ln in fingers:                       # membrane veins between finger bones
        ph = math.radians(phi + 17)
        dv = T.norm(tuple(A[i] * math.cos(ph) + Dn[i] * math.sin(ph) for i in range(3)))
        T.line(d, g, [W, T.v3add(W, T.v3mul(dv, ln * 0.55))], vein)
    d.point(g.s(T.v3add(W, T.v3mul(A, 1.2))), fill=Q.BONE_SH)   # wrist claw


def torso_detail(d, g, p):
    _torso(d, g, p)
    B, bw = g.body, T.BW
    for u in (6, 9.5):                                            # plate bands
        T.line(d, g, [B(ff(u), u, -4.8 * bw), B(ff(u), u, 4.8 * bw)], T.IRON_SH)
        T.line(d, g, [B(ff(u), u + 0.8, -4.6 * bw), B(ff(u), u + 0.8, 4.6 * bw)], T.IRON_HI)
    T.line(d, g, [B(ff(12, 0.8), 12, 0), B(ff(16.5, 0.8), 16.5, 0)], T.BRZ)       # sternum ridge
    for z in (-3.5 * bw, 3.5 * bw):                                                 # chest spikes
        T.seg(d, g, B(ff(14.2), 14.2, z), B(ff(14.2) + 2.4, 15.8, z * 1.1), 1.5, T.BRZ_HI)
    T.line(d, g, [B(-3.0 * T.BD, 3, 4.9 * bw), B(3.0 * T.BD, 3, 4.9 * bw)], T.IRON_SH)   # side plate seam
    T.line(d, g, [B(-3.0 * T.BD, 9, 6.0 * bw), B(3.0 * T.BD, 9, 6.0 * bw)], T.IRON_SH)
    c = g.s(B(ff(1, 0.4), 1, 0))
    d.ellipse([c[0] - 1.6, c[1] - 1.3, c[0] + 1.6, c[1] + 1.3], fill=Q.BONE)       # skull buckle
    d.point((c[0] - 0.6, c[1]), fill=(30, 18, 24, 255))
    d.point((c[0] + 0.6, c[1]), fill=(30, 18, 24, 255))
    for k in range(4):                                                              # hanging chain
        d.point(g.s(B(ff(0, 0.5), -1.5 - k * 1.6, (-3.4 + 0.3 * k) * bw)), fill=T.IRON_HI if k % 2 else T.IRON)


def head_detail(d, g, p):
    _head(d, g, p)
    for side, col in ((1, Q.BONE_SH), (-1, (80, 82, 92, 255))):  # horn ridges
        for f, u, z in T.HORN_PATH[1:4]:
            d.point(g.s(g.head_pt(f + 0.4, u, z * side * 0.96)), fill=col if side > 0 else T.IRON_SH)
    c = g.s(g.J["head"])
    d.point((c[0] - 2.5, c[1] - 3.5), fill=(200, 202, 214, 255))     # dome glint
    for u in (-1.8, -3.0):                                            # breathing grille
        d.line([g.s(g.head_pt(4.7, u, -1.4)), g.s(g.head_pt(4.7, u, 1.4))], fill=T.IRON_HI)
    if p.get("eye", 0) > 0.5:                                         # eyes flare
        for z in (-1.6, 1.6):
            R.disc(d, g.s(g.head_pt(4.6, 1.2, z)), 1.3, (255, 150, 90, 255))
            d.point(g.s(g.head_pt(4.7, 1.2, z)), fill=(255, 236, 200, 255))


def sword_detail(d, g, p):
    _sword(d, g, p)
    H = g.J["fhand"]
    dv = T.sag(p["wa"])
    n = (math.cos(math.radians(p["wa"])), math.sin(math.radians(p["wa"])), 0.0)
    P = lambda t, s: g.s(T.v3add(H, T.v3mul(dv, t), T.v3mul(n, s), (0, 0, 1.0)))
    for t in (5, 9, 15, 19, 23):
        d.point(P(t, 0.6), fill=Q.GLOW_RUNE)
    d.line([P(-3.5, 0), P(0.5, 0)], fill=(70, 40, 30, 255))          # wrapped grip
    for t in (-3, -1.5, 0):
        d.point(P(t, 0), fill=T.IRON_HI)


def leg_detail(d, g, s, near):
    _leg(d, g, s, near)
    if near:
        kn = g.J[s + "kn"]
        T.seg(d, g, kn, T.v3add(kn, (2.4, 1.2, 0.3)), 1.3, T.BRZ_HI)    # knee spike
        an = g.J[s + "an"]
        for k in range(3):
            d.point(g.s(T.v3add(an, (2.2 + k * 1.2, -0.8, 0.8 - k * 0.8))), fill=Q.BONE)


def arm_detail(d, g, s, near):
    _arm(d, g, s, near)
    if near:
        el, hd = g.J[s + "el"], g.J[s + "hand"]
        mid = tuple((el[i] + hd[i]) / 2 for i in range(3))
        T.line(d, g, [el, mid], T.BRZ)                                     # bracer trim
        sh = g.s(g.J[s + "sh"])
        d.point((sh[0] - 1.2, sh[1] - 1.2), fill=(200, 202, 214, 255))
        T.seg(d, g, g.J[s + "sh"], T.v3add(g.J[s + "sh"], (0, 3.2, 1.4)), 1.4, T.IRON_HI)  # pauldron spike


T.wing, T.torso, T.head, T.sword, T.leg, T.arm = wing_detail, torso_detail, head_detail, sword_detail, leg_detail, arm_detail


def render64(p, effects=(), fi=0, flash=False, burn_t=None):
    g = T.solve(p)
    big = Image.new("RGBA", (BIG, BIG), (0, 0, 0, 0))
    d = SD(ImageDraw.Draw(big))
    if p["wback"] >= 0.5:
        T.sword(d, g, p)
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
    if p["wback"] < 0.5:
        if p["w"] == "blade":
            T.arm(d, g, "f", True)
            T.sword(d, g, p)
        else:
            T.rifle(d, g, p)
            T.arm(d, g, "f", True)
    fxb = Image.new("RGBA", (BIG, BIG), (0, 0, 0, 0))
    T.fx_layer(SD(ImageDraw.Draw(fxb)), g, p, effects, fi)

    char = Q.reduce(big, 4)
    Q.tidy(char)
    char = Q.outline(char)
    if flash:
        Q.whiten(char)
    fx = Q.reduce(fxb, 3)
    if burn_t is not None:
        Q.burn(char, fx, burn_t, fi)
    frame = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    if p["shadow"] > 0:                                  # the 32 px base footprint
        cx = (g.ox - X0) * SC / K
        gy = (R.GROUND - Y0) * SC / K
        ImageDraw.Draw(frame).ellipse([cx - 16, gy - 3, cx + 15, gy + 1.5], fill=(12, 6, 10, int(110 * p["shadow"])))
    frame.alpha_composite(char)
    frame.alpha_composite(fx)
    return frame


# ---------- menacing motion ----------
def P(**kw):
    return R.P(**kw)


def anim_idle():
    """hunched, heavy breathing, looking down at its prey; eyes pulse; wings slowly flex"""
    out = []
    for i in range(8):
        s = math.sin(i / 8 * 2 * math.pi)
        out.append((P(lean=9 + 2 * s, head=10 - 2 * s, fk=12 + 4 * (1 - s) / 2, bk=12 + 4 * (1 - s) / 2,
                      fh=10, bh=-12, fs=38, fe=22, wa=10, bs=30 + 4 * s, be=45, tail=i / 8,
                      eye=1 if i in (2, 3) else 0, wing=0.8 + 0.12 * s), []))
    return out


def anim_stalk():
    """slow stalking stride, low and leaning in, sword dragged behind and scraping sparks"""
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((P(lean=13, head=4, fh=18 * s, bh=-18 * s, fk=16 + 24 * max(0, c), bk=16 + 24 * max(0, -c),
                      fs=-12 + 3 * s, fe=4, wa=-36, bs=12 + 22 * s, be=40, tail=i / 8,
                      wing=0.62 + 0.12 * math.sin(2 * ph)), [("spark",)] if i in (1, 5) else []))
    return out


def anim_charge():
    out = []
    for i in range(6):
        ph = i / 6 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        fx = [("dust", "b", 0)] if i in (1, 4) else ([("dust", "b", 1)] if i in (2, 5) else [])
        out.append((P(lean=30, head=-6, fh=44 * s, bh=-44 * s, fk=14 + 74 * max(0, c), bk=14 + 74 * max(0, -c),
                      bs=72 - 20 * s, be=25, fs=-35 + 8 * s, fe=40, wa=-72 + 5 * s, tail=i / 6 * 2,
                      dy=-1 if i in (0, 3) else 0, eye=1, wing=0.32 + 0.18 * s), fx))
    return out


def anim_fight():
    """rises on spread wings, holds, then a heavy chop with a hit-stop at impact"""
    idle = anim_idle()[0][0]
    rise = P(wback=1, fs=190, fe=18, wa=250, bs=55, be=25, lean=-6, head=8, fh=14, fk=16, bh=-12, bk=10,
             dy=-1, x=45, wing=1.1, eye=1)
    peak = P(wback=1, fs=198, fe=14, wa=258, bs=65, be=20, lean=-10, head=10, fh=18, fk=22, bh=-12, bk=10,
             dy=-2, x=46, wing=1.18, eye=1)
    chop = P(fs=105, fe=-8, wa=112, bs=-20, be=20, lean=20, head=12, fh=34, fk=14, bh=-26, bk=10, x=43,
             wing=0.6, eye=1)
    impact = P(fs=48, fe=-4, wa=24, bs=-34, be=30, lean=32, head=14, fh=40, fk=30, bh=-28, bk=24, x=44,
               wing=0.42, eye=1)
    rec = P(fs=30, fe=40, wa=100, bs=10, be=35, lean=16, head=10, fh=22, fk=16, bh=-16, bk=12, x=42, wing=0.6)
    return [(dict(idle, x=41), []), (rise, []), (peak, []), (peak, []),
            (chop, [("smear", 250, 112, 230)]), (impact, [("smear", 150, 24, 120), ("spark",), ("dust", "f", 0)]),
            (impact, [("dust", "f", 1)]), (rec, []), (R.lerp(rec, idle, 0.5), []), (idle, [])]


def anim_shoot():
    out = []
    for i, (p, fx) in enumerate(R.anim_shoot()):
        p = dict(p, head=p["head"] + 6, lean=p["lean"] + 4, fk=14, bk=14,
                 wing=0.95 if i == 4 else (0.8 if i in (3, 5) else 0.7), eye=1 if i in (4, 5) else 0)
        out.append((p, fx))
    return out


def anim_hit():
    """barely staggers, then snaps its head back up with eyes blazing"""
    idle = anim_idle()[0][0]
    knock = P(lean=-6, head=-8, fs=45, fe=15, wa=24, bs=-20, be=15, x=39, fh=14, bh=-16, fk=12, bk=12, wing=0.5)
    snarl = dict(idle, head=-4, lean=12, wing=1.0, eye=1)
    return [(knock, [], True), (R.lerp(knock, idle, 0.4), []), (snarl, []), (snarl, []), (idle, [])]


def anim_down():
    return [(dict(p, wing=max(0.0, 0.8 - i * 0.1)), fx) for i, (p, fx) in enumerate(R.anim_down())]


def anim_death():
    out = []
    for i, it in enumerate(R.anim_death()):
        out.append(tuple([dict(it[0], wing=max(0.0, 0.8 - i * 0.1))] + list(it[1:])))
    return out


ANIMS = [
    ("idle", anim_idle, 6, True, {}),
    ("move", anim_stalk, 8, True, {}),
    ("charge", anim_charge, 12, True, {}),
    ("shoot", anim_shoot, 10, False, {"fire": 4}),
    ("fight", anim_fight, 10, False, {"hit": 5}),
    ("hit", anim_hit, 10, False, {}),
    ("down", anim_down, 10, False, {}),
    ("death", anim_death, 10, False, {"gone": 12}),
]


def build(prefix="praetor64"):
    rows = []
    for name, fn, fps, loop, events in ANIMS:
        items = fn()
        frames = []
        for fi, it in enumerate(items):
            p = dict(it[0])
            p.setdefault("wing", 0.7)
            frames.append(render64(p, it[1], fi, it[2] if len(it) > 2 else False, it[3] if len(it) > 3 else None))
        rows.append((name, frames, fps, loop, events))
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * S, len(rows) * S), (0, 0, 0, 0))
    atlas = {"image": prefix + "_sheet.png", "frameWidth": S, "frameHeight": S, "view": "three-quarter",
             "base": {"diameter": 32},
             "anchor": {"x": round((R.BASE["x"] - X0) * SC / K), "y": round((R.GROUND - Y0) * SC / K)}, "facing": "right",
             "notes": "Three-quarter view facing down-right; flip for down-left. Anchor = centre of the 32 px base on the ground. Wings, horns and weapon may overhang the base.",
             "animations": {}}
    for r, (name, frames, fps, loop, events) in enumerate(rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * S, r * S))
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events}
    sheet.save(os.path.join(OUT_DIR, prefix + "_sheet.png"))
    with open(os.path.join(OUT_DIR, prefix + "_atlas.json"), "w") as f:
        json.dump(atlas, f, indent=2)
    return sheet, atlas


if __name__ == "__main__":
    s, a = build()
    print(s.size, {k: v["frames"] for k, v in a["animations"].items()})
