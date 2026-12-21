"""APP-146, Christian's notes on the Court (2026-12-21): five figures drawn again at 128 px, on the same rig, poses and rows.
  Yoke Fiends        beasts, not boxes: arched furred bodies, clawed limbs, and three animal faces each
  Desecrated Saint   one clear shape: a robed column under a nail halo, the arms fanned out around it
  Pit Locust         armoured all over, blades swept back, long hair, a burning gold crown floating above the head
  Hunter             no melee weapon: the bow grown from its arm, nearly its own height, always open
  Scripture Guardian a great candle-covered hunchback hung with scripture, the open book in its hand
Bodies are closed curves (`blob`) in flat colours, not boxes and tubes. Each function replaces bake.standard_body, so it also sets the
drawing order. Original designs."""
import math
import bake as B
import detail as D
import detail_court as DC
import items as I
import praetor as R
import praetor34 as T
from detail import px, ln, sheet

BONE, BONE_SH = (214, 202, 172, 255), (150, 136, 110, 255)
IRON, IRON_HI, IRON_SH = (74, 76, 90, 255), (134, 138, 156, 255), (42, 42, 54, 255)
GOLD, GOLD_HI, GOLD_SH = (196, 148, 52, 255), (246, 206, 100, 255), (122, 82, 30, 255)
DARK = (22, 14, 18, 255)
FIRE, FIRE_HI = (240, 120, 30, 255), (255, 214, 110, 255)
BLOOD = (134, 24, 24, 255)


# ---------- curves ----------
def curve(pts, closed=True, n=5):
    out, N = [], len(pts)
    for i in range(N if closed else N - 1):
        a, b, c, e = (pts[(i + j) % N] if closed else pts[min(N - 1, max(0, i + j))] for j in (-1, 0, 1, 2))
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * b[m] + (c[m] - a[m]) * t + (2 * a[m] - 5 * b[m] + 4 * c[m] - e[m]) * t * t
                                    + (3 * b[m] - a[m] - 3 * c[m] + e[m]) * t ** 3) for m in (0, 1)))
    return out if closed else out + [pts[-1]]


def blob(d, pts, col):
    d.polygon(curve(pts), fill=col)


def strand(d, pts, w0, w1, col):
    """a tapering curved ribbon through the screen points: hair, horns, tails"""
    c = curve(pts, closed=False)
    L, r = [], []
    for i, q in enumerate(c):
        a, b = c[max(0, i - 1)], c[min(len(c) - 1, i + 1)]
        n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
        w = (w0 + (w1 - w0) * i / (len(c) - 1)) / 2
        nx, ny = -(b[1] - a[1]) / n * w, (b[0] - a[0]) / n * w
        L.append((q[0] + nx, q[1] + ny))
        r.append((q[0] - nx, q[1] - ny))
    d.polygon(L + r[::-1], fill=col)


def limb(d, a, b, w0, w1, col, bulge=1.12):
    """a muscled limb: round at both ends, fullest a third of the way down"""
    n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
    ux, uy = (b[0] - a[0]) / n, (b[1] - a[1]) / n
    P = lambda t, s: (a[0] + ux * t * n - uy * s, a[1] + uy * t * n + ux * s)
    h0, h1 = w0 / 2, w1 / 2
    hm = (h0 * 0.65 + h1 * 0.35) * bulge
    ends = [(a[0] - ux * h0, a[1] - uy * h0), P(0, h0), P(0.35, hm), P(1, h1), (b[0] + ux * h1, b[1] + uy * h1), P(1, -h1), P(0.35, -hm), P(0, -h0)]
    blob(d, ends, col)


def local(c, ang, s=1.0, flip=1):
    """points in a flat frame at the screen point c: x the way the figure faces, y up, turned by ang (a rig lean)"""
    t = math.radians(ang)
    ca, sa = math.cos(t), math.sin(t)
    return lambda x, y: (c[0] + (x * flip * ca + y * sa) * s, c[1] + (x * flip * sa - y * ca) * s)


def tufts(d, pts, ln_, dx, dy, col):
    """a ragged fur edge along the screen polyline"""
    for i, (a, b) in enumerate(zip(pts, pts[1:])):
        k = ln_ * (1.0 if i % 2 else 0.7)
        d.polygon([a, b, ((a[0] + b[0]) / 2 + dx * k, (a[1] + b[1]) / 2 + dy * k)], fill=col)


class dim:
    """far limbs are drawn darker"""
    def __init__(self, d, f=B.FAR_DIM):
        self.d, self.f = d, f

    def __enter__(self):
        self.old, self.d.dim = self.d.dim, self.f

    def __exit__(self, *a):
        self.d.dim = self.old


def flame(d, c, h, fi, k=0):
    x, y = c
    h *= 1 + 0.25 * math.sin(fi * 1.7 + k * 2.1)
    lean = 0.5 * math.sin(fi * 1.1 + k)
    d.polygon([(x - h * 0.28, y), (x + lean, y - h), (x + h * 0.28, y)], fill=FIRE)
    d.polygon([(x - h * 0.13, y), (x + lean * 0.5, y - h * 0.55), (x + h * 0.13, y)], fill=FIRE_HI)


def replace(body, solve=None):
    B.standard_body = body
    if solve:
        old = T.solve

        def w(p):
            solve(p)
            return old(p)
        T.solve = w


# ---------- Yoke Fiends ----------
FUR = {"wolf": ((78, 70, 74, 255), (44, 38, 44, 255)), "boar": ((112, 72, 52, 255), (66, 40, 34, 255)),
       "bull": ((92, 44, 38, 255), (52, 26, 26, 255)), "goat": ((158, 142, 120, 255), (98, 84, 74, 255)),
       "ram": ((140, 116, 92, 255), (84, 66, 56, 255))}
EYE = (255, 206, 60, 255)


def beast(d, c, ang, kind, s, jaw=0.4, flip=1):
    """one animal head in profile, its skull centred on c"""
    P = local(c, ang, s, flip)
    q = lambda *pts: [P(*p) for p in pts]
    fur, sh = FUR[kind]
    j = 0.6 + jaw
    if kind == "bull":
        strand(d, q((-1, 3.4), (-4, 5.6), (-3.6, 9)), 2.2, 0.6, BONE_SH)
    if kind == "goat":
        strand(d, q((-0.6, 3), (-4.4, 6.4), (-9.6, 6.6)), 2.0, 0.5, BONE_SH)
    # the open mouth first, then the jaw, then the skull over it
    low = {"wolf": ((0, -2), (6.6, -3 - j), (7.2, -4 - j), (2, -5)), "boar": ((0, -3), (6.4, -3.4 - j), (6.4, -5 - j), (1, -5.6)),
           "bull": ((0, -3), (7, -4 - j), (6.6, -5.4 - j), (1, -5.4)), "goat": ((0, -2.6), (5.4, -5 - j), (5, -6.2 - j), (0, -4.6)),
           "ram": ((0, -2.8), (5.4, -5 - j), (5, -6.2 - j), (0, -4.8))}[kind]
    blob(d, q((1, -1.5), low[1], (2, -4.4)), BLOOD)
    blob(d, q(*low), sh)
    skull = {"wolf": ((-4.4, 0), (-2.6, 3.8), (1.4, 3.8), (3.8, 1.6), (8.4, 0.8), (9.4, -0.8), (7.6, -2.4), (2.6, -2.8), (-1, -4.6), (-4, -3.4)),
             "boar": ((-4.8, 0), (-2.8, 4.2), (1.6, 4), (4.6, 1.4), (8, 1.6), (8.8, -1), (7.8, -3), (3, -3.4), (-1, -5), (-4.4, -3.6)),
             "bull": ((-4.6, 0), (-2.8, 4.4), (2, 4.4), (4.8, 1.4), (8.2, 0), (8.8, -2.6), (7, -4), (2.6, -3.4), (-1, -5), (-4.2, -3.6)),
             "goat": ((-3.8, 0), (-2.2, 3.8), (1.4, 3.8), (4, 0.8), (7, -2.4), (7, -4.4), (4.8, -4.6), (1.6, -2.6), (-1, -4.2), (-3.6, -2.8)),
             "ram": ((-4.2, 0), (-2.4, 4.4), (1.8, 4.4), (4.6, 1.2), (7.2, -2.2), (7, -4.4), (4.6, -4.6), (1.6, -3), (-1, -4.6), (-4, -3.2))}[kind]
    blob(d, q(*skull), fur)
    if kind == "wolf":
        d.polygon(q((-3.6, 2.4), (-4.4, 8), (-0.4, 4)), fill=fur)
        d.polygon(q((-3, 3.4), (-3.6, 6.2), (-1.4, 4)), fill=sh)
        for x in (4.2, 5.8, 7.2):
            d.polygon(q((x - 0.6, -2), (x, -3.9), (x + 0.6, -2)), fill=BONE)
        R.disc(d, P(8.8, 0.2), 0.9 * s, DARK)
        tufts(d, q((-1, -4.4), (-3, -4), (-4.6, -1.6)), 2.4 * s, -0.4, 0.9, sh)
    elif kind == "boar":
        blob(d, q((7.2, 2), (9, 1.6), (9.2, -2.4), (7.4, -3.2)), (176, 118, 96, 255))
        px(d, P(8.2, 0), DARK, 1, 2)
        strand(d, q((4.6, -3.2), (6.8, -2.4), (6.8, 1.6)), 1.9, 0.5, BONE)
        d.polygon(q((-2.8, 2.6), (-5, 6.6), (0, 4)), fill=sh)
        tufts(d, q((1, 4.2), (-1.4, 4.4), (-3.4, 3.4), (-4.8, 0.6)), 2.6 * s, -0.5, -0.8, sh)
    elif kind == "bull":
        strand(d, q((0.4, 3.8), (-1, 7.4), (2.6, 9.6), (6, 8.8)), 2.8, 0.6, BONE)
        blob(d, q((-2.6, 2), (-6.4, 2.6), (-5, 0.2)), sh)
        blob(d, q((6.6, 0.2), (8.8, -0.8), (8.6, -3.4), (6.4, -3.6)), (150, 96, 80, 255))
        px(d, P(7.8, -1.2), DARK, 2, 1)
        D.rim(d, P(8.4, -4), 1.5 * s, 0, 360, GOLD_HI)
        tufts(d, q((2.6, 4), (0.6, 4.6), (-1.6, 4.2)), 2.2 * s, 0.5, 0.8, sh)
    elif kind == "goat":
        strand(d, q((0.6, 3.4), (-2.4, 8), (-7.6, 9.4), (-11, 6.8)), 2.6, 0.5, BONE)
        blob(d, q((-2, 1.8), (-5.4, 0.8), (-4, -0.8)), sh)
        d.polygon(q((1.8, -5), (4.8, -5.8), (2.6, -11)), fill=BONE_SH)
        px(d, P(6.4, -2.8), DARK, 2, 1)
    else:                                                                       # ram: the horn winds round the ear
        pts = [(0.4 + r * math.cos(a) - 1.8, 1 + r * math.sin(a)) for a, r in
               [(math.radians(70 + k * 50), 5.4 - k * 0.52) for k in range(8)]]
        strand(d, q(*pts), 3.2, 0.9, BONE)
        px(d, P(6.4, -2.8), DARK, 2, 1)
    e = P(2.9, 1.7)
    px(d, (e[0] - 0.7, e[1] - 0.6), DARK, 3, 2)
    px(d, e if flip > 0 else (e[0] - 0.7, e[1]), EYE, 2, 1)


PACK = {1: ("bull", "boar", "wolf"), 2: ("wolf", "goat", "wolf"), 3: ("ram", "boar", "goat"), 4: ("boar", "bull", "wolf"), 5: ("goat", "wolf", "boar")}


@sheet(*(f"yoke-fiend-{i}" for i in range(1, 6)))
def yoke_fiend():
    import yf96 as Y
    H, HI, SH, C = Y.HIDE, Y.HIDE_HI, Y.HIDE_SH, Y.CONF
    MANE, MANE_SH = (62, 38, 36, 255), (40, 24, 26, 255)
    ARM = (148, 74, 56, 255)                                                     # the near arm stands off the body
    TH, hump, lw, aw = C["th"], C.get("hump", 0), C["lw"], C["arm"]
    w = 3.4 + 2.0 * C["bw"]
    main, second, third = PACK[Y.V]

    def leg(d, g, s):
        J = g.J
        hp, kn, hk, an = (g.s(J[s + j]) for j in ("hp", "kn", "hk", "an"))
        limb(d, hk, an, 2.4 * lw ** 0.6, 2.2 * lw ** 0.6, MANE)
        f = local(an, 0)
        k = lw ** 0.5
        blob(d, [f(-2.4 * k, 0.6), f(0, 2.4 * k), (f(3.4 * k, 1.4)), f(5 * k, -1), f(-2.2 * k, -1.2)], MANE)
        for x in (2.2, 3.8, 5.2):
            d.polygon([f(x * k - 0.8, 0.6), f(x * k + 1.8, -1.4), f(x * k - 0.6, -1.4)], fill=BONE)
        limb(d, kn, hk, 3.6 * lw ** 0.75, 2.4 * lw ** 0.6, H)
        tufts(d, [D.at(kn, hk, t) for t in (0.45, 0.7, 0.95)], 3.0, -0.9, 0.5, MANE)
        limb(d, hp, kn, 7.6 * lw ** 0.7, 4.2 * lw ** 0.75, H, 1.25)

    def arm(d, g, s, H=H):
        J = g.J
        sh, el, hd = (g.s(J[s + j]) for j in ("sh", "el", "hand"))
        a = aw ** 0.7
        limb(d, sh, el, 5.6 * a, 3.8 * a, H, 1.15)
        limb(d, el, hd, 4.4 * a, 3.2 * a, H, 1.2)
        tufts(d, [D.at(el, hd, t) for t in (0.0, 0.25, 0.5, 0.75)], 3.4, -0.8, 0.7, MANE)
        c0, c1 = D.at(el, hd, 0.74), D.at(el, hd, 0.9)
        R.seg(d, c0, c1, 3.9 * a, IRON)                                          # a slave's shackle
        R.disc(d, hd, 1.8 * a, SH)
        t = math.degrees(math.atan2(hd[1] - el[1], hd[0] - el[0]))
        f = local(hd, t)
        n = 5.2 if C.get("claws") else 3.4
        for y in (-1.3, 0, 1.3):
            d.polygon([f(0.8 * a, y * a - 0.7), f(1.4 * a + n, y * a * 1.3), f(0.8 * a, y * a + 0.7)], fill=BONE)

    def yoke(d, g):
        u = TH + 3.5 + 2.4 * hump
        z = 5.2 * C["bw"] + 3
        a, b = g.s(g.body(-4.0 - hump, u, z)), g.s(g.body(-4.0 - hump, u, -z))
        R.seg(d, a, b, 4.0, Y.Y.WOOD)
        ln(d, [(a[0], a[1] - 1), (b[0], b[1] - 1)], Y.Y.WOOD_HI)
        for t in (0.06, 0.94):
            c = D.at(a, b, t)
            R.disc(d, c, 2.7, IRON)
            for k in range(4):
                px(d, (c[0], c[1] + 3 + k * 1.5), IRON_HI if k % 2 else IRON, 2, 1)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        t = p["lean"] + p["head"]
        jaw = 1.4 if p.get("snarl") or p.get("eye") else 0.5
        back = p.get("wback", 0) >= 0.5
        if back:
            arm(d, g, "f")
        with dim(d):
            arm(d, g, "b")
            leg(d, g, "b")
        sw = 2 * math.sin(fi * 0.8)
        r = S(-w * 0.6, 0)
        strand(d, [r, (r[0] - 6, r[1] + 1), (r[0] - 10, r[1] + 7 + sw), (r[0] - 14, r[1] + 5 + sw)], 2.2, 1.2, SH)     # tail
        blob(d, [(r[0] - 12.5, r[1] + 4 + sw), (r[0] - 15, r[1] + 7.5 + sw), (r[0] - 18.5, r[1] + 3 + sw), (r[0] - 14.5, r[1] + 2.6 + sw)], MANE)
        top = TH + 3 + 3.4 * hump
        yoke(d, g)
        with dim(d, 0.85):                                                       # the third face looks back over the shoulders
            nk = S(-w * 0.45, top - 3)
            tp = (nk[0] - 2.5, nk[1] - 8)
            limb(d, nk, tp, 7.4, 5.6, MANE)
            beast(d, tp, 4, third, 0.95, 0.9, -1)
        leg(d, g, "f")
        # the body: a heavy arched back running down to a lean waist, never a box
        out = [(w * 0.5, -2), (w * 0.62, TH * 0.3), (w * 0.98, TH * 0.68), (w * 0.7, TH + 1), (-w * 0.1, top), (-w * 0.95, top - 3),
               (-w * 1.12, TH * 0.6), (-w * 0.72, TH * 0.18), (-w * 0.55, -2.5), (0, -4)]
        blob(d, [S(*q) for q in out], H)
        if C.get("ribs"):
            for u in (5, 7.4, 9.8, 12.2):
                ln(d, curve([S(w * 0.75, u - 1.4), S(w * 0.1, u), S(-w * 0.3, u + 1.6)], closed=False), SH)
        else:
            blob(d, [S(*q) for q in ((w * 0.44, 0), (w * 0.52, TH * 0.32), (w * 0.86, TH * 0.66), (w * 0.3, TH * 0.72), (w * 0.02, TH * 0.3))], Y.BELLY)
            ln(d, [S(w * 0.05, TH * 0.36), S(w * 0.5, TH * 0.32)], Y.MARK)
        ln(d, curve([S(-w * 0.7, 1.6), S(0, -0.4), S(w * 0.6, 1.2)], closed=False), IRON_HI)     # a chain for a belt
        # the mane down the back
        edge = [S(-w * 0.1, top + 0.6), S(-w * 0.6, top - 0.6), S(-w * 1.0, top - 3.4), S(-w * 1.18, TH * 0.78), S(-w * 1.14, TH * 0.5), S(-w * 0.88, TH * 0.26)]
        inner = [S(-w * 0.55, TH * 0.42), S(-w * 0.5, TH * 0.75), S(w * 0.2, TH * 0.9)]
        d.polygon(curve(edge, closed=False) + inner, fill=MANE)
        tufts(d, curve(edge, closed=False, n=2), 4.2, -0.75, -0.1, MANE)
        for i in range(C.get("spines", 0)):
            q = curve(edge, closed=False, n=2)[min(10, i * 2)]
            d.polygon([(q[0] + 1, q[1] - 1), (q[0] - 4.6, q[1] - 3.4), (q[0] - 0.4, q[1] + 1.4)], fill=BONE)
        hd = g.s(g.J["head"])
        limb(d, S(0, TH - 1), hd, 10.5 if C["bw"] > 1.8 else 8.4, 7.5, MANE)     # the neck
        beast(d, hd, t + 6, main, 1.22, jaw)
        c2 = S(w * 0.42, TH * 0.5)                                     # the second face grows out of the belly
        R.disc(d, c2, 5.0, MANE)
        beast(d, c2, 14, second, 0.9, 1.0)
        if not back:
            arm(d, g, "f", ARM)

    old = T.solve

    def solve(p):
        g = old(p)
        g.J["head"] = T.v3add(g.J["head"], (5.5, -1.2, 0))
        return g
    T.solve = solve
    replace(body)


# ---------- Desecrated Saint ----------
@sheet("desecrated-saint")
def desecrated_saint():
    B.BARE.add("desecrated-saint")
    M_, M_HI, M_SH = (202, 194, 180, 255), (236, 230, 216, 255), (142, 132, 126, 255)
    V, V_HI, V_SH = (84, 26, 34, 255), (128, 44, 48, 255), (50, 16, 26, 255)

    def pose(p):
        if p["lean"] > 40:
            return
        tuck = 34 if p["x"] < 39 or p["lean"] < -2 else 0                        # knocked back: the blade arm folds in, inside the frame
        if p.get("f2wa") == 118:                                                 # at rest: four arms fanned around the body
            b = (p["f2s"] - 100) / 5
            p.update(f2s=-58 + 2 * b, f2e=-48 - tuck, f2wa=-168 - tuck * 0.4, b2s=136 - 2 * b, b2e=16, fs=-26 + b, fe=10, wa=-14, bs=44, be=52)
        elif "f2wa" in p:                                                        # fighting: the upper blade comes down in turn
            a = (126 - p["f2wa"]) / 70
            p.update(f2s=302 - 190 * a, f2e=-48 * (1 - a), f2wa=192 - 96 * a)

    def arm(d, g, s, col, plate):
        J = g.J
        sh, el, hd = (g.s(J[s + j]) for j in ("sh", "el", "hand"))
        limb(d, sh, el, 6.0, 4.6, col)
        limb(d, el, hd, 5.0, 3.6, plate)
        R.disc(d, hd, 2.4, col)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        P = local(g.s(g.J["hip"]), p["lean"])
        hd = g.s(g.J["head"])
        Hd = local((hd[0], hd[1] - 1), (p["lean"] + p["head"]) * 0.6)
        # one great halo of rusted nails, behind everything
        for k in range(20):
            a = math.radians(k * 18)
            i, o = Hd(9 * math.cos(a), 1 + 9 * math.sin(a)), Hd((14.6 if k % 2 else 12.4) * math.cos(a), 1 + (14.6 if k % 2 else 12.4) * math.sin(a))
            R.seg(d, i, o, 1.5, (150, 78, 42, 255) if k % 2 else (104, 52, 32, 255))
        R.disc(d, Hd(0, 1), 9.6, GOLD_SH)
        R.disc(d, Hd(0, 1), 8.2, (62, 26, 28, 255))
        with dim(d, 0.74):
            arm(d, g, "b2", M_, M_)
            h = local(g.s(g.J["b2hand"]), 180 - p.get("b2s", 136) - p.get("b2e", 16))                      # an open hand, raised
            for x, y in ((-2, 5), (-0.6, 6.4), (0.9, 6), (2.2, 4.6), (4, 1.4)):
                R.seg(d, h(x * 0.5, 0.5), h(x, y), 1.2, M_)
            arm(d, g, "b", M_, IRON)
        back = p.get("wback", 0) >= 0.5
        if back:
            arm(d, g, "f", M_, IRON)
        arm(d, g, "f2", M_, M_)
        # the robe: one bell from the waist to the ground
        fx, bx = g.s(g.J["fan"]), g.s(g.J["ban"])
        gy = max(fx[1], bx[1]) + 2
        if p["lean"] < 40:
            l, r = min(fx[0], bx[0]) - 7, max(fx[0], bx[0]) + 8
            a, b = P(-9, 3), P(9, 3)
            m = (a[0] + b[0]) / 2
            hem = [(r + (l - r) * k / 10, gy - (0 if k % 2 else 2.4)) for k in range(11)]
            d.polygon(curve([a, (l + 2, (a[1] + gy) / 2 + 2), (l, gy - 2)], closed=False)[:-1] + hem[::-1]
                      + curve([(r, gy - 2), (r - 2, (b[1] + gy) / 2 + 2), b], closed=False), fill=V)
            for k in (0.2, 0.42, 0.8):                                           # folds
                x = l + (r - l) * k
                d.polygon([(m + (x - m) * 0.45, a[1] + 5), (x - 1.6, gy - 2), (x + 1.6, gy - 2)], fill=V_SH)
            ln(d, [(l + 1, gy - 4), (r - 1, gy - 4)], GOLD)
        else:
            for s in ("b", "f"):
                limb(d, g.s(g.J[s + "hp"]), g.s(g.J[s + "kn"]), 12, 11, V)
                limb(d, g.s(g.J[s + "kn"]), g.s(g.J[s + "an"]), 11, 9, V)
        # breast: marble, broad at the shoulders, with one plain gold reliquary
        blob(d, [P(*q) for q in ((-8, 1), (-9.5, 9), (-13, 16), (-9, 20.5), (0, 21.5), (9, 20.5), (13, 16), (9.5, 9), (8, 1), (0, -1))], M_)
        blob(d, [P(*q) for q in ((-10, 1), (-9.4, 5), (0, 3.4), (9.4, 5), (10, 1), (0, -2))], V_HI)
        d.polygon([P(-5, 5), P(-5, 14), P(0, 18.4), P(5, 14), P(5, 5)], fill=GOLD)
        d.polygon([P(-3.6, 6), P(-3.6, 13.6), P(0, 16.4), P(3.6, 13.6), P(3.6, 6)], fill=DARK)
        R.disc(d, P(0, 12.6), 1.7, M_HI)                                         # the dead saint inside: a head, a shroud, crossed arms
        d.polygon([P(-2.2, 10.6), P(2.2, 10.6), P(1.3, 6.2), P(-1.3, 6.2)], fill=M_SH)
        ln(d, [P(-1.8, 8.4), P(1.8, 9.8)], M_HI)
        for x in (-1, 1):                                                        # shoulder plates
            blob(d, [P(x * 7.5, 20.5), P(x * 13.5, 20), P(x * 16.5, 14.5), P(x * 12.5, 12.8), P(x * 8.4, 15.5)], IRON)
            ln(d, curve([P(x * 16, 14.4), P(x * 12.4, 13.2), P(x * 8.6, 15.8)], closed=False), GOLD)
        # hooded head with a gold mask, square in the halo
        blob(d, [Hd(*q) for q in ((-5.6, -5), (-6, 2), (-3, 7), (2.4, 7), (5.6, 2.4), (5.2, -5), (0, -7))], M_)
        blob(d, [Hd(*q) for q in ((-2.8, 3.8), (4.4, 3.8), (4.8, -1), (3, -5.6), (0.6, -6.2), (-2, -4.6))], GOLD)
        ln(d, [Hd(-2.4, 3.6), Hd(4.2, 3.6)], GOLD_HI)
        for x in (-1.1, 2.7):
            px(d, Hd(x - 0.6, 0.8), DARK, 3, 2)
            ln(d, [Hd(x, -0.4), Hd(x, -5.2)], BLOOD)
        ln(d, [Hd(0.2, -3.6), Hd(2.2, -3.6)], GOLD_SH)
        if not back:
            arm(d, g, "f", M_, IRON)

    replace(body, pose)


# ---------- Pit Locust ----------
@sheet("pit-locust")
def pit_locust():
    B.BARE.add("pit-locust")
    import pit_locust as L
    PL, PL_SH, TRIM = (88, 90, 106, 255), (58, 58, 74, 255), (150, 116, 62, 255)
    HAIR, HAIR_HI = (104, 42, 30, 255), (156, 72, 42, 255)
    STEEL, STEEL_HI = (164, 170, 186, 255), (224, 228, 236, 255)
    wings = T.wings
    I.ITEMS["crown-of-hellfire"] = (lambda pen: None, I.ITEMS["crown-of-hellfire"][1])     # drawn with the head, floating

    def blade(d, c, n, up=0.25):
        """a scythe blade off a joint, swept back"""
        x, y = c
        d.polygon(curve([(x + 1, y - 1.2), (x - n * 0.5, y - n * up - 1.6), (x - n, y - n * up * 0.6)], closed=False)
                  + curve([(x - n, y - n * up * 0.6), (x - n * 0.5, y - n * up + 0.8), (x + 0.4, y + 1.4)], closed=False), fill=STEEL)
        ln(d, curve([(x, y - 0.8), (x - n * 0.5, y - n * up - 1.2), (x - n + 1, y - n * up * 0.6)], closed=False), STEEL_HI)

    def plated(d, a, b, w0, w1, col=PL):
        limb(d, a, b, w0, w1, col)
        for t in (0.35, 0.7):
            wd = (w0 + (w1 - w0) * t) / 2
            c, n = D.at(a, b, t), math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
            nx, ny = -(b[1] - a[1]) / n * wd, (b[0] - a[0]) / n * wd
            ln(d, [(c[0] - nx, c[1] - ny), (c[0] + nx, c[1] + ny)], TRIM)

    def foreleg(d, g, s):
        sh, el, hd = (g.s(g.J[s + j]) for j in ("sh", "el", "hand"))
        blade(d, D.at(el, hd, 0.25), 9)
        plated(d, el, hd, 2.8, 1.8)
        plated(d, sh, el, 4.0, 2.8)
        R.disc(d, el, 1.7, PL_SH)

    def hindleg(d, g, s):
        hp, kn, hk, an = (g.s(g.J[s + j]) for j in ("hp", "kn", "hk", "an"))
        limb(d, hk, an, 2.0, 1.8, PL_SH)
        d.polygon([(an[0] - 1.4, an[1] + 1), (an[0] + 3.4, an[1] + 1), (an[0], an[1] - 1.8)], fill=PL_SH)
        blade(d, hk, 8, 0.1)
        plated(d, kn, hk, 2.8, 2.0)
        plated(d, hp, kn, 6.0, 3.2)
        R.disc(d, kn, 2.0, PL_SH)

    def abdomen(d, g, p):
        s = p.get("sting", 0.0)
        pt = g.body(-2.0, 0, 0)
        ang = -70 + p["lean"] * 0.3
        pts = [pt]
        for i in range(7):
            ang += -12 - 18 * s + 3 * math.sin(p.get("tail", 0) * 6.28 + i)
            pts.append(T.v3add(pts[-1], T.v3mul(T.sag(ang), 3.5)))
        q = [g.s(x) for x in pts]
        for i in range(6, -1, -1):                                               # overlapping plates, the nearest on top
            a, b, wd = q[i], q[i + 1], 7.8 - i * 0.85
            limb(d, a, b, wd, wd * 0.82, PL if i % 2 else PL_SH)
            n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
            nx, ny = -(b[1] - a[1]) / n * wd * 0.42, (b[0] - a[0]) / n * wd * 0.42
            ln(d, [(b[0] - nx, b[1] - ny), (b[0] + nx, b[1] + ny)], TRIM)
        tip = T.v3add(pts[-1], T.v3mul(T.sag(ang - 24), 6.0))
        t = g.s(tip)
        strand(d, [q[-1], D.at(q[-1], t, 0.6), t], 2.6, 0.4, STEEL_HI)
        g.J["sting"] = tip

    def head(d, g, p, fi):
        c = g.s(g.J["head"])
        t = p["lean"] + p["head"]
        P = local(c, t)
        Q_ = lambda *pts: [P(*x) for x in pts]
        op = p.get("jaw", 0.3)
        sw = 1.4 * math.sin(p.get("tail", 0) * 6.28)
        up = local(c, min(t, 30))
        for k, (dy, L_, col) in enumerate(((-3, 17, HAIR), (0, 21, HAIR), (3.4, 20, HAIR_HI), (1.6, 23, HAIR), (-1.4, 18, HAIR_HI))):      # long hair streaming back
            strand(d, [up(-1, 3 + dy * 0.5), up(-7, 5 + dy), up(-L_ * 0.65, 1.5 + dy + sw), up(-L_, -3.5 + dy - sw - k * 0.4)], 3.4, 0.7, col)
        limb(d, g.s(g.J["neck"]), c, 7, 6, PL_SH)                                # gorget
        FACE, FACE_SH = (222, 196, 168, 255), (162, 122, 104, 255)
        # a long pale human face, gaunt and scowling, framed by an open helm
        blob(d, Q_((-1, 3.4), (2.6, 3.8), (4.4, 2.6), (4.6, 1), (6.2, -0.8), (5, -1.6), (5, -3), (4.4, -5.2 - op), (2.4, -6.2 - op), (0, -4.4)), FACE)
        d.polygon(Q_((1.4, -0.8), (3.2, -1.8), (2.4, -4.6), (0.6, -4)), fill=FACE_SH)           # hollow cheek
        d.polygon(Q_((2.8, -2.6), (5, -2.4), (4.4, -4 - op), (3, -3.6 - op)), fill=DARK)
        ln(d, [P(3.2, -2.8), P(4.6, -2.7)], BONE)                                # lion's teeth
        d.polygon(Q_((1.8, 1.9), (4.7, 0.9), (4.4, 0), (2, 0.4)), fill=DARK)      # a deep socket under an angry brow
        px(d, P(3.2, 0.9), (255, 70, 30, 255), 2, 1)
        blob(d, Q_((-5, -0.6), (-4.4, 4.2), (-0.6, 6.4), (3.4, 5), (4.8, 2.6), (1.4, 2.4), (0.4, -0.6), (1.2, -4.4), (-1.6, -5.4), (-4, -4)), PL)
        ln(d, curve([P(4.8, 2.6), P(1.4, 2.4), P(0.4, -0.6), P(1.2, -4.2)], closed=False), GOLD)
        if p.get("_bare"):                                                       # measuring the body: no crown
            return
        # the crown floats clear of the head
        cy = 10.2 + 0.4 * math.sin(p.get("tail", 0) * 6.28)
        K = local(c, t * 0.5)
        for k, x in enumerate((-3.4, -1.2, 1.2, 3.4)):
            flame(d, K(x, cy + 2), 5.6 if k in (1, 2) else 4.2, fi, k)
        d.polygon([K(*q) for q in ((-4.6, cy - 1.2), (-5.2, cy + 3.4), (-2.6, cy + 1.2), (0, cy + 4), (2.6, cy + 1.2), (5.2, cy + 3.4), (4.6, cy - 1.2))], fill=GOLD_HI)
        ln(d, [K(-4.4, cy - 0.8), K(4.4, cy - 0.8)], GOLD_SH)
        px(d, K(0, cy + 0.8), (220, 40, 30, 255), 2, 2)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        with dim(d):
            wings(d, g, p, fi, -1)
            foreleg(d, g, "b")
            hindleg(d, g, "b")
            m, k = S(1, 6, -3), S(2, 9, -7)
            f_ = (k[0] - 1, max(g.s(g.J["ban"])[1], k[1] + 6))
            if p["lean"] < 85 and p.get("dy", 0) > -8:
                plated(d, k, f_, 2.2, 1.6)
        abdomen(d, g, p)
        # the thorax: overlapping plates from the hips up to the shoulders (the back is -f, the body lies forward)
        blob(d, [S(*q) for q in ((-5.4, -2), (-6.8, 5), (-6.4, 12), (-2, 16.5), (3.4, 14.5), (5.4, 8), (4.2, 1), (0, -3.4))], PL_SH)
        for u in (0, 4.4, 8.8):
            blob(d, [S(*q) for q in ((-6.2, u - 1.6), (-7.2, u + 2.4), (-6.2, u + 5.4), (0, u + 6), (4.8, u + 4.6), (5, u + 0.4), (0, u - 0.4))], PL)
            ln(d, curve([S(-7, u + 2), S(-6.2, u - 1.4), S(0, u - 0.2), S(4.8, u + 0.6)], closed=False), TRIM)
        wings(d, g, p, fi, 1)
        hindleg(d, g, "f")
        head(d, g, p, fi)
        foreleg(d, g, "f")
        c = g.s(g.J["fsh"])
        c = (c[0] - 2, c[1] + 0.5)
        blob(d, [(c[0] - 4.4, c[1] + 1), (c[0] - 3, c[1] - 4), (c[0] + 2.4, c[1] - 4), (c[0] + 4, c[1] + 0.6), (c[0], c[1] + 4)], PL)       # pauldron
        ln(d, curve([(c[0] - 4, c[1] + 1), (c[0], c[1] + 3.4), (c[0] + 3.6, c[1] + 0.6)], closed=False), TRIM)

    replace(body)


# ---------- Hunter of the Left-Hand Path ----------
@sheet("hunter-left-hand-path")
def hunter():
    import hunter96 as H
    DC.hunter()
    I.ITEMS["sword-axe"] = (lambda pen: None, I.ITEMS["sword-axe"][1])          # it never holds a melee weapon; it strikes with the bow's horn
    old_arm = T.arm
    WOOD, WOOD_HI = (74, 54, 84, 255), (138, 108, 146, 255)

    def pose(p):
        if p.get("draw") or p.get("bow", 0) > 0.4:
            return
        if p["lean"] < 45:
            a = p["fs"]                                                          # the strike: the bow arm swings with the old weapon arm
            if p.get("w") == "none" and p.get("_items") == ["sword-axe"] and a > 95:
                p.update(bs=100, be=0, bowa=70 if a > 150 else 125, fs=30, fe=50, wback=0)
            else:
                p.update(bs=30 + 0.15 * p["bs"], be=50, bowa=92)

    def bow(d, g, p):
        J = g.J
        sh, el, hand = J["bsh"], J["bel"], J["bhand"]
        glow, core = H.MODES[H.mode_of(p)]
        a, e, h = g.s(sh), g.s(el), g.s(hand)
        limb(d, a, e, 4.2, 3.4, T.FL_SH)
        limb(d, e, h, 4.4, 3.4, WOOD)                                            # flesh turning into bow
        for t in (0.3, 0.6):
            px(d, D.at(e, h, t), glow, 2, 1)
        A = p.get("bowa", p["bs"] + p["be"])
        if p["lean"] >= 45:
            A = p["lean"] + 90
        P = local(h, A - 90)
        pull = 1.0 if p.get("draw") else 0.0
        tips = []
        for s in (1, -1):                                                        # each limb as long as half the hunter
            pts = [P(-0.6, 0), P(3.4, s * 8), P(1.6 - 2 * pull, s * 16.5), P(-4.6 - 2.4 * pull, s * 22), P(-2.8 - 2.4 * pull, s * 25.5)]
            strand(d, pts, 5.2, 1.4, WOOD)
            ln(d, curve(pts[:4], closed=False), WOOD_HI)
            for q in ((3.4, 6.5), (2.8, 13)):                                      # thorns of bone and veins
                c = P(q[0] - 2 * pull * (q[1] > 6), s * q[1])
                d.polygon([(c[0], c[1] - 1), P(q[0] + 3.4, s * (q[1] + 1.6)), (c[0], c[1] + 1)], fill=BONE)
            px(d, P(2.6, s * 9.8), glow, 1, 2)
            tips.append(P(-4.6 - 2.4 * pull, s * 22))
        R.disc(d, h, 2.6, WOOD)
        R.disc(d, h, 1.1, glow)
        nock = g.s(J["fhand"]) if p.get("draw") and not p.get("muzzle") else None
        ln(d, [tips[0], nock, tips[1]] if nock else tips, H.STRING)
        if nock:
            n = math.hypot(h[0] - nock[0], h[1] - nock[1]) or 1
            ux, uy = (h[0] - nock[0]) / n, (h[1] - nock[1]) / n
            tip = (h[0] + ux * 6, h[1] + uy * 6)
            R.seg(d, nock, tip, 0.9, BONE_SH)
            d.polygon([(tip[0] - uy * 1.6, tip[1] + ux * 1.6), (tip[0] + ux * 4.4, tip[1] + uy * 4.4), (tip[0] + uy * 1.6, tip[1] - ux * 1.6)], fill=glow)

    def body(d, g, p, fi):
        g.J["bowgrip"] = g.J["bhand"]
        T.wings(d, g, p, fi, -1)
        T.leg(d, g, "b", False)
        T.wings(d, g, p, fi, 1)
        T.leg(d, g, "f", True)
        T.torso(d, g, p)
        T.loincloth(d, g, p)
        T.head(d, g, p)
        bow(d, g, p)
        old_arm(d, g, "f", True)

    replace(body, pose)


# ---------- Scripture Guardian ----------
@sheet("scripture-guardian")
def scripture_guardian():
    B.BARE.add("scripture-guardian")
    import guard96 as G
    ST, ST_HI, ST_SH = (168, 158, 140, 255), G.STONE_HI, (112, 102, 92, 255)
    PAGE, PAGE_SH, INK = (232, 218, 176, 255), (186, 164, 120, 255), (112, 62, 34, 255)
    WAX, WAX_SH = (238, 230, 206, 255), (190, 176, 146, 255)

    def pose(p):
        if p["lean"] < 40:
            p["lean"] += 14
            p["head"] -= 12
            if "vengeful-scripture" not in p.get("_items", ()) and p["fs"] < 60:
                p.update(bs=30, be=62)                                           # the free hand holds the book up

    def script(d, P, x0, x1, y0, y1, n):
        for k in range(n):
            y = y0 + (y1 - y0) * (k + 0.5) / n
            ln(d, [P(x0, y), P(x1 - (0.9 if k % 3 == 2 else 0), y)], INK)

    def strip(d, c, n, wd, fi, k):
        """a strip of scripture hanging straight down, sealed with red wax"""
        sw = 0.8 * math.sin(fi * 0.9 + k)
        x, y = c
        d.polygon([(x - wd, y), (x + wd, y), (x + wd + sw * 0.5, y + n * 0.6), (x + wd + sw, y + n), (x + sw, y + n - 1.8), (x - wd + sw, y + n), (x - wd + sw * 0.5, y + n * 0.6)], fill=PAGE)
        for j in range(1, int(n / 2.0)):
            ln(d, [(x - wd + 0.9, y + j * 2.0), (x + wd - (1.6 if j % 3 == 0 else 0.9), y + j * 2.0)], INK)
        R.disc(d, (x, y), 1.3, G.STOLE)

    def candle(d, c, h, fi, k, lit=True):
        if lit is None:                                                          # measuring the body: no candles
            return
        x, y = c
        d.polygon([(x - 1.2, y + 1), (x - 1.2, y - h), (x + 1.2, y - h), (x + 1.2, y + 1)], fill=WAX)
        d.polygon([(x - 2, y + 1.6), (x - 1.2, y - 1), (x + 1.2, y - 1), (x + 2, y + 1.6)], fill=WAX_SH)
        if lit:
            flame(d, (x, y - h - 0.2), 4.0, fi, k)

    def arm(d, g, s):
        sh, el, hd = (g.s(g.J[s + j]) for j in ("sh", "el", "hand"))
        limb(d, sh, el, 8.0, 6.4, ST_HI)
        limb(d, el, hd, 6.8, 5.6, ST)
        D.bands(d, g, g.J[s + "el"], g.J[s + "hand"], (0.55, 0.75), 6.0, GOLD)
        R.disc(d, hd, 3.0, ST_SH)

    def book(d, c, fi):
        P = local(c, -8)
        d.polygon([P(-8, -4.6), P(-8, 5), P(0, 3.8), P(8, 5), P(8, -4.6), P(0, -6)], fill=G.STOLE)
        for s in (-1, 1):
            d.polygon([P(0.3 * s, -4.8), P(0.3 * s, 4.6), P(7 * s, 5.8), P(7 * s, -3.6)], fill=PAGE if s < 0 else PAGE_SH)
            for k in range(4):
                y = 3.6 - k * 2
                ln(d, [P(1.6 * s, y), P(5.8 * s, y + 0.8)], INK)
        ln(d, [P(0, -5), P(0, 4.6)], G.STOLE)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        up = p["lean"] < 40
        lit = None if p.get("_bare") else up
        far_book = "vengeful-scripture" not in p.get("_items", ())
        back = p.get("wback", 0) >= 0.5
        h0 = g.J["head"]
        if up:
            g.J["head"] = T.v3add(h0, (6.5, -5.5, 0))                            # the head hangs low in front of the hump
        if back:
            arm(d, g, "f")
        with dim(d):
            arm(d, g, "b")
            T.leg(d, g, "b", False)
        T.leg(d, g, "f", True)
        if up:                                                                   # a heavy stone robe to the shins
            a, b = S(-8, 3), S(6, 3)
            f_, k_ = g.s(g.J["fan"]), g.s(g.J["ban"])
            l, r_, y = min(f_[0], k_[0]) - 5.5, max(f_[0], k_[0]) + 6, max(f_[1], k_[1]) - 4
            d.polygon([a, (l, y), (r_, y), b], fill=ST)
            for t in (0.3, 0.55, 0.8):
                x = l + (r_ - l) * t
                d.polygon([(a[0] + (b[0] - a[0]) * t, a[1] + 8), (x - 1, y), (x + 1.2, y)], fill=ST_SH)
            ln(d, [(l, y - 1), (r_, y - 1)], GOLD)
        for k, (f, u, h) in enumerate(((-2, 23.5, 4), (-7.5, 28, 5.5), (-13.5, 30, 4), (-20, 29.5, 6.5), (-26.5, 25.5, 4), (-31, 18.5, 5))):                     # candles along the ridge, snuffed when it falls
            candle(d, S(f, u), h, fi, k, lit)
        blob(d, [S(*q) for q in ((4, 1), (7, 9), (5.6, 17), (-1, 24), (-9, 29.4), (-20, 29.8), (-30, 22.5), (-32, 12), (-23, 2.5), (-8, -1))], ST)
        blob(d, [S(*q) for q in ((-8, -1), (-23, 2.5), (-32, 12), (-31.5, 17), (-22, 8), (-8, 4.5), (4, 5), (4, 1))], ST_SH)
        ln(d, curve([S(-17, 29), S(-19, 25), S(-16.5, 22), S(-18, 18)], closed=False), ST_SH)                # a crack in the stone
        # a mantle of red with a gold hem over the shoulders
        blob(d, [S(*q) for q in ((7, 10), (6, 18), (1, 22), (-5, 20), (-4.6, 15), (1, 11.4))], G.STOLE)
        ln(d, curve([S(-5, 19.6), S(-4.6, 15), S(1, 11.4), S(6.6, 10.2)], closed=False), GOLD_HI)
        for k, (f, u, n, wd) in enumerate(((-25, 18, 15, 2.4), (-12.5, 23, 22, 2.8), (3.5, 10, 18, 2.6))):
            strip(d, S(f, u), n if up else n * 0.6, wd, fi, k)
        for k, (f, u, h) in enumerate(((-20, 18.5, 4), (-7, 21, 3.5), (-29, 11, 3))):
            candle(d, S(f, u), h, fi, k + 5, lit)
        T.head(d, g, p)
        if far_book and up:
            c = g.s(g.J["bhand"])
            book(d, (c[0] + 1.5, c[1] - 1.5), fi)
        if not back:
            arm(d, g, "f")
        g.J["head"] = h0

    replace(body, pose)
