"""Procedural pixel-art sprite generator: Praetor (original design).

Run:  python3 praetor.py  -> out/praetor_sheet.png, out/praetor_atlas.json
Angles: 0 = pointing down, 90 = forward (+x, facing right), 180 = up, >180 = up-back, <0 = down-back.
"""
import math, json, os
from PIL import Image, ImageDraw

W = H = 96
GROUND = 89
OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out")

# ---------- palette (limited, grim) ----------
OUT = (20, 12, 16, 255)
SKIN, SKIN_HI, SKIN_SH = (122, 38, 40, 255), (168, 62, 52, 255), (78, 22, 30, 255)
IRON, IRON_HI, IRON_SH = (58, 58, 70, 255), (104, 106, 122, 255), (34, 33, 42, 255)
BRASS, BRASS_HI = (176, 136, 58, 255), (232, 196, 98, 255)
ROBE, ROBE_HI, ROBE_SH = (74, 30, 50, 255), (110, 48, 70, 255), (46, 18, 32, 255)
CAPE, CAPE_HI = (36, 22, 43, 255), (62, 40, 72, 255)
CLOTH = (42, 32, 38, 255)
BONE, BONE_SH = (216, 206, 178, 255), (150, 140, 116, 255)
CLAW = (30, 20, 22, 255)
STEEL, STEEL_HI, STEEL_SH = (154, 160, 170, 255), (223, 227, 234, 255), (93, 98, 112, 255)
WOOD, WOOD_HI = (92, 58, 34, 255), (128, 84, 50, 255)
EYE = (255, 220, 80, 255)
FL1, FL2, FL3 = (255, 110, 20, 255), (255, 196, 60, 255), (255, 248, 200, 255)


# ---------- vector helpers ----------
def add(*ps):
    return (sum(p[0] for p in ps), sum(p[1] for p in ps))

def mul(p, s):
    return (p[0] * s, p[1] * s)

def dirv(a):
    r = math.radians(a)
    return (math.sin(r), math.cos(r))

def upv(a):
    r = math.radians(a)
    return (math.sin(r), -math.cos(r))

def fwdv(a):
    r = math.radians(a)
    return (math.cos(r), math.sin(r))

def rnd(i, salt=0):
    """deterministic noise in [0,1)"""
    x = (i * 374761393 + salt * 668265263) & 0xFFFFFFFF
    x = ((x ^ (x >> 13)) * 1274126177) & 0xFFFFFFFF
    return (x & 0xFFFF) / 65536.0


def seg(d, p, q, w, col):
    dx, dy = q[0] - p[0], q[1] - p[1]
    L = math.hypot(dx, dy) or 1e-6
    nx, ny = -dy / L * w / 2, dx / L * w / 2
    d.polygon([(p[0] + nx, p[1] + ny), (q[0] + nx, q[1] + ny),
               (q[0] - nx, q[1] - ny), (p[0] - nx, p[1] - ny)], fill=col)
    r = w / 2 - 0.05
    for c in (p, q):
        d.ellipse([c[0] - r, c[1] - r, c[0] + r, c[1] + r], fill=col)


def limb(d, p, q, w, base, hi=None, sh=None):
    seg(d, p, q, w, base)
    dx, dy = q[0] - p[0], q[1] - p[1]
    L = math.hypot(dx, dy) or 1e-6
    nx, ny = -dy / L, dx / L
    if -nx - ny < 0:  # point the normal toward the light (upper-left)
        nx, ny = -nx, -ny
    off = max(0.0, w / 2 - 1.0)
    if hi and w >= 3:
        d.line([(p[0] + nx * off, p[1] + ny * off), (q[0] + nx * off, q[1] + ny * off)], fill=hi)
    if sh and w >= 4:
        d.line([(p[0] - nx * off, p[1] - ny * off), (q[0] - nx * off, q[1] - ny * off)], fill=sh)


def disc(d, c, r, col):
    d.ellipse([c[0] - r, c[1] - r, c[0] + r, c[1] + r], fill=col)


# ---------- skeleton ----------
BASE = dict(x=40, dy=0, lean=4, head=-2,
            fs=35, fe=20, bs=40, be=30,          # arms
            fh=8, fk=6, bh=-8, bk=6,             # legs
            w="blade", wa=8,                     # weapon + absolute angle
            cape=8, tail=0.0, flame=1.0, shadow=1.0, lying=0.0, wback=0)

L_TORSO, L_UA, L_FA, L_TH, L_SH = 17, 10, 9, 13, 13
BLADE_LEN = 22.5


def solve(p):
    lean = p["lean"]
    a, f = upv(lean), fwdv(lean)
    j = {}
    j["hip"] = (0.0, 0.0)
    j["a"], j["f"] = a, f
    j["sh"] = mul(a, L_TORSO)
    j["neck"] = mul(a, L_TORSO + 2)
    j["fsh"] = add(j["sh"], mul(f, 1))
    j["bsh"] = add(j["sh"], mul(f, -2))
    ha = lean + p["head"]
    j["head"] = add(j["neck"], mul(upv(ha), 7))
    j["ha"] = ha
    for s, sh in (("f", "fsh"), ("b", "bsh")):
        el = add(j[sh], mul(dirv(p[s + "s"]), L_UA))
        hd = add(el, mul(dirv(p[s + "s"] + p[s + "e"]), L_FA))
        j[s + "el"], j[s + "hand"] = el, hd
    for s, off in (("f", 1), ("b", -2)):
        hp = add(j["hip"], mul(f, off))
        kn = add(hp, mul(dirv(p[s + "h"]), L_TH))
        an = add(kn, mul(dirv(p[s + "h"] - p[s + "k"]), L_SH))
        j[s + "hp"], j[s + "kn"], j[s + "an"] = hp, kn, an
    # ground contact: lowest relevant point sits on GROUND
    low = max(j["fan"][1] + 2, j["ban"][1] + 2, j["fkn"][1] + 2.5, j["bkn"][1] + 2.5,
              j["fhand"][1] + 2, j["bhand"][1] + 2, j["head"][1] + 8)
    if p["w"] == "blade" and p["wback"] < 0.5:
        low = max(low, j["fhand"][1] + dirv(p["wa"])[1] * BLADE_LEN + 1)
    ox, oy = p["x"], GROUND - low + p["dy"]
    for k, v in list(j.items()):
        if k in ("a", "f", "ha"):
            continue
        j[k] = (v[0] + ox, v[1] + oy)
    return j


# ---------- part drawing ----------
def draw_cape(d, j, p, fi):
    a, f = j["a"], j["f"]
    S = add(j["sh"], mul(f, -4))
    top = add(j["neck"], mul(f, -1), mul(a, 3))
    c = p["cape"]
    flut = (rnd(fi, 7) - 0.5) * 3
    dir1, dir2 = dirv(-c - 4), dirv(-c * 0.55)
    Lc = 32 - p["lying"] * 10
    bb = add(S, mul(dir1, Lc), (-3 + flut, 0))
    bf = add(S, mul(dir2, Lc * 0.92), (3, 0))
    mid = add(S, mul(dir1, Lc * 0.5), (-3, 0))
    pts = [top, add(top, mul(f, -3)), add(S, (-1, 0)), mid, bb]
    # tattered hem from back to front
    for k in range(1, 5):
        t = k / 5
        hx = bb[0] + (bf[0] - bb[0]) * t
        hy = bb[1] + (bf[1] - bb[1]) * t - (3 if k % 2 else 0) + (rnd(fi * 5 + k, 3) - 0.5) * 2
        pts.append((hx, hy))
    pts += [bf, add(S, mul(f, 5), mul(a, -3))]
    d.polygon(pts, fill=CAPE)
    d.line([top, add(S, (-1, 0)), mid], fill=CAPE_HI)


def draw_tail(d, j, p, fi):
    a, f = j["a"], j["f"]
    pt = add(j["hip"], mul(f, -4), mul(a, -1))
    ang = -55 - p["lean"] * 0.5
    widths = [3, 3, 2.5, 2, 2, 1.5, 1]
    for i, w in enumerate(widths):
        ang += 9 + 14 * math.sin(p["tail"] * 2 * math.pi + i * 0.9)
        nxt = add(pt, mul(dirv(ang), 3.2))
        if nxt[1] > GROUND - 1:
            nxt = (pt[0] - 3.2, GROUND - 1)
            ang = -90
        seg(d, pt, nxt, w, SKIN_SH)
        pt = nxt
    dv = dirv(ang)
    n = (-dv[1], dv[0])
    d.polygon([add(pt, mul(n, 2.5)), add(pt, mul(dv, 4)), add(pt, mul(n, -2.5))], fill=SKIN)


def draw_leg(d, j, s, back):
    th_c = CLOTH
    gr, gh, gs = (IRON_SH, IRON, IRON_SH) if back else (IRON, IRON_HI, IRON_SH)
    hp, kn, an = j[s + "hp"], j[s + "kn"], j[s + "an"]
    limb(d, hp, kn, 5, th_c)
    limb(d, kn, an, 4, gr, gh, gs)
    disc(d, kn, 2.2, gh if not back else gr)
    foot = [add(an, (-2, -1)), add(an, (2, -1.5)), add(an, (5, 0.8)), add(an, (5.5, 2)), add(an, (-2, 2))]
    d.polygon(foot, fill=CLAW if back else IRON_SH)
    d.point(add(an, (5, 1)), fill=BONE_SH if back else BONE)  # claw tip


def draw_robe(d, j, p):
    a, f = j["a"], j["f"]
    wf, wb = add(j["hip"], mul(f, 5), mul(a, 1)), add(j["hip"], mul(f, -5), mul(a, 1))
    fk, bk = j["fkn"], j["bkn"]
    front = add(fk if fk[0] > bk[0] else bk, (2, 2))
    back = add(bk if fk[0] > bk[0] else fk, (-3, 3))
    trail = (-p["cape"] * 0.06, 0)
    mid = add(mul(add(fk, bk), 0.5), (0, 4))
    pts = [wf, front, add(mid, (2, 0)), add(mid, (-2, 1)), add(back, trail), wb]
    d.polygon(pts, fill=ROBE)
    d.line([wf, front], fill=ROBE_HI)
    d.line([add(back, trail), add(mid, (-2, 1)), add(mid, (2, 0)), front], fill=BRASS)
    d.line([wb, add(back, trail)], fill=ROBE_SH)


def draw_torso(d, j, p):
    a, f = j["a"], j["f"]
    h = j["hip"]
    P = lambda u, v: add(h, mul(a, u), mul(f, v))
    body = [P(0, -4), P(0, 4), P(9, 6), P(15, 5), P(18, 3), P(18, -4), P(10, -5)]
    d.polygon(body, fill=IRON)
    d.line([P(1, 4), P(9, 6), P(15, 5)], fill=IRON_HI)
    d.line([P(1, -4), P(10, -5)], fill=IRON_SH)
    d.line([P(11, 1), P(13, 3)], fill=IRON_HI)              # plate seam glint
    seg(d, P(0.5, -4), P(0.5, 5), 2, BRASS)                 # belt
    d.point(P(0.5, 4), fill=BRASS_HI)
    d.point(P(11, 2), fill=BRASS)                            # serpent sigil
    d.point(P(12, 3), fill=BRASS_HI)
    d.polygon([P(17, -3), P(17, 4), P(20, 3), P(20, -2)], fill=BRASS)   # gorget
    d.line([P(20, -2), P(20, 3)], fill=BRASS_HI)


def draw_head(d, j, p, fi):
    c, ha = j["head"], j["ha"]
    u, fw = upv(ha), fwdv(ha)
    S = 1.3
    Lp = lambda a, b: add(c, mul(u, a * S), mul(fw, b * S))
    horn = [(3.2, -0.6), (4.8, -3.6), (6.0, -6.6), (7.8, -8.8), (10.2, -9.6)]
    widths = [3.2, 2.8, 2.2, 1.6]
    # back horn (offset backward, darker)
    for k in range(4):
        (a0, b0), (a1, b1) = horn[k], horn[k + 1]
        seg(d, Lp(a0 + 0.6, b0 + 1.6), Lp(a1 + 1.4, b1 + 1.2), widths[k] * 0.85, BONE_SH)
    skull = [Lp(5, -0.5), Lp(4, 3), Lp(1.8, 4.6), Lp(0.2, 6.6), Lp(-1.6, 6.8), Lp(-3.2, 5), Lp(-5, 1.5), Lp(-4.5, -3), Lp(0, -4.5), Lp(3.5, -3.2)]
    d.polygon(skull, fill=SKIN)
    d.line([Lp(4.6, -2.5), Lp(5, -0.5), Lp(4, 3)], fill=SKIN_HI)
    d.line([Lp(1.8, 4.6), Lp(0.4, 6.4)], fill=SKIN_HI)
    d.line([Lp(-4.5, -3), Lp(-5, 1.5), Lp(-3.2, 5)], fill=SKIN_SH)
    d.line([Lp(1.2, 1.2), Lp(1.8, 4.6)], fill=SKIN_SH)     # brow ridge
    d.line([Lp(-2.2, 6.2), Lp(-2.3, 2.2)], fill=CLAW)       # mouth
    d.point(Lp(-1.4, 5.6), fill=BONE)                        # fangs
    d.point(Lp(-1.4, 3.8), fill=BONE)
    seg(d, Lp(0.6, 3.0), Lp(0.6, 4.6), 1.3, EYE)             # glowing eye
    seg(d, Lp(-3.4, 0.8), Lp(-1.6, -0.6), 1.2, BONE_SH)      # cheek spike
    # front horn
    for k in range(4):
        (a0, b0), (a1, b1) = horn[k], horn[k + 1]
        seg(d, Lp(a0, b0), Lp(a1, b1), widths[k], BONE)
    d.line([Lp(5.4, -4.4), Lp(6.8, -7.2)], fill=(250, 244, 224, 255))
    d.point(Lp(4.4, -2.4), fill=BONE_SH)
    d.point(Lp(6.4, -5.6), fill=BONE_SH)
    seg(d, Lp(3.2, -4.2), Lp(4.4, 2.6), 1.6, BRASS)          # circlet
    d.point(Lp(4.3, 1.4), fill=BRASS_HI)


def draw_arm(d, j, s, back):
    sh = j[s + "sh"]
    el, hd = j[s + "el"], j[s + "hand"]
    if back:
        limb(d, sh, el, 4, ROBE_SH)
        limb(d, el, hd, 3, SKIN_SH)
        disc(d, hd, 1.8, CLAW)
    else:
        limb(d, sh, el, 4, ROBE, ROBE_HI)
        limb(d, el, hd, 3, SKIN, SKIN_HI)
        disc(d, hd, 1.9, CLAW)
        disc(d, sh, 3.4, IRON)                                  # pauldron
        d.arc([sh[0] - 3.4, sh[1] - 3.4, sh[0] + 3.4, sh[1] + 3.4], 180, 300, fill=IRON_HI)
        d.point((sh[0] + 0.5, sh[1] + 2.5), fill=BRASS)


def draw_blade(d, j, p):
    H = j["fhand"]
    dv = dirv(p["wa"])
    n = (-dv[1], dv[0])
    P = lambda t, s: add(H, mul(dv, t), mul(n, s))
    blade = [P(2, 1.4), P(18, 3.4), P(23, 2.2), P(21, -1.6), P(2, -1.4)]
    d.polygon(blade, fill=STEEL)
    d.line([P(2, 1.4), P(18, 3.4), P(23, 2.2)], fill=STEEL_HI)
    d.line([P(4, 0), P(16, 0.6)], fill=STEEL_SH)
    seg(d, P(-3, 0), P(1, 0), 2, BRASS)
    seg(d, P(1.5, -3), P(1.5, 3.5), 1.6, BRASS)
    d.point(P(1.5, 3.5), fill=BRASS_HI)
    disc(d, P(-3.8, 0), 1.2, BRASS_HI)
    j["tip"] = P(22, 0.5)


def draw_rifle(d, j, p):
    H = j["bhand"]  # far hand holds the forestock; near hand works the trigger
    dv = dirv(p["wa"])
    n = (-dv[1], dv[0])
    P = lambda t, s: add(H, mul(dv, t), mul(n, s))
    d.polygon([P(-18, -1.2), P(-18, 3.2), P(-10, 1.6), P(-10, -1.2)], fill=WOOD)   # stock
    d.line([P(-18, -1.2), P(-10, -1.2)], fill=WOOD_HI)
    d.line([P(-18, -1.2), P(-18, 3.2)], fill=BRASS)                               # butt plate
    seg(d, P(-10, 0), P(-2, 0), 3, IRON)                                          # receiver
    d.line([P(-10, -1), P(-2, -1)], fill=IRON_HI)
    d.polygon([P(-3, 1), P(3, 1), P(3, 2.4), P(-3, 2.4)], fill=WOOD)               # forestock
    d.point(P(-6, 2.3), fill=IRON_SH)                                             # trigger guard
    d.point(P(-7, 2.6), fill=IRON_SH)
    seg(d, P(-2, -0.3), P(10, -0.3), 2, IRON)                                     # barrel
    for t in (2, 7):
        seg(d, P(t, -1.5), P(t, 1.2), 1.2, BRASS)
    # serpent-head muzzle
    d.polygon([P(9.5, -2.2), P(13, -2), P(15.2, -0.8), P(13.5, 0.4), P(9.5, 1.6)], fill=BRASS)
    d.line([P(9.5, -2.2), P(13, -2)], fill=BRASS_HI)
    d.line([P(13.5, 0.9), P(15, 1.8)], fill=BRASS)
    d.point(P(11.5, -1.2), fill=EYE)
    j["muzzle"] = P(15.6, 0.4)


# ---------- FX ----------
def draw_crown(fx, j, p, fi):
    if p["flame"] <= 0.02:
        return
    c, ha = j["head"], j["ha"]
    u, fw = upv(ha), fwdv(ha)
    for k, b in enumerate((-2.6, -0.4, 1.8)):
        base = add(c, mul(u, 6.6), mul(fw, b))
        h = (2.5 + 3.0 * rnd(fi * 4 + k, 11)) * p["flame"]
        sway = (rnd(fi * 4 + k, 12) - 0.5) * 2
        tip = (base[0] + sway - 0.8, base[1] - h)
        fx.polygon([(base[0] - 1.3, base[1]), tip, (base[0] + 1.3, base[1])], fill=FL1)
        if h > 2.5:
            fx.polygon([(base[0] - 0.8, base[1]), (base[0] + sway * 0.5 - 0.4, base[1] - h * 0.6), (base[0] + 0.8, base[1])], fill=FL2)
        fx.point((round(base[0]), round(base[1]) - 1), fill=FL3)
    # loose ember
    if p["flame"] > 0.5:
        e = add(c, mul(u, 13 + 4 * rnd(fi, 21)), mul(fw, (rnd(fi, 22) - 0.5) * 8))
        fx.point(e, fill=FL2)


def draw_fx(fx, j, p, effects, fi):
    for e in effects:
        kind = e[0]
        if kind == "flash" and "muzzle" in j:
            M, dv = j["muzzle"], dirv(p["wa"])
            for da, ln, col in ((0, 9, FL1), (35, 5, FL1), (-35, 5, FL1), (0, 6, FL2)):
                q = add(M, mul(dirv(p["wa"] + da), ln))
                fx.line([M, q], fill=col, width=2 if da == 0 else 1)
            disc(fx, add(M, mul(dv, 2)), 2.4, FL2)
            disc(fx, add(M, mul(dv, 2)), 1.2, FL3)
        elif kind == "smoke" and "muzzle" in j:
            k = e[1]
            M = j["muzzle"]
            for i in range(3):
                c = add(M, (2 + i * 3 + k * 1.5, -k * 2.5 - i * 1.5))
                g = 120 - k * 18
                disc(fx, c, 1.5 + k * 0.6 + i * 0.3, (g, g, g + 6, 210 - k * 40))
        elif kind == "smear":
            a0, a1, alpha = e[1], e[2], e[3]
            c = j["fsh"]
            for r, col in ((36, (255, 255, 255, alpha)), (33, (200, 212, 232, int(alpha * 0.7))), (30, (150, 165, 200, int(alpha * 0.45)))):
                fx.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 90 - a0, 90 - a1, fill=col, width=2)
        elif kind == "dust":
            s, k = e[1], e[2]
            an = j[s + "an"]
            for i in range(3):
                c = (an[0] - 3 - i * 3 - k * 2, GROUND - 1 - k - (i % 2))
                disc(fx, c, 1.2 + k * 0.5, (110, 92, 74, 200 - k * 60))
        elif kind == "spark":
            if "tip" in j:
                T = j["tip"]
                for da in (0, 60, 120, 180, 240, 300):
                    fx.line([T, add(T, mul(dirv(da + fi * 17), 3))], fill=FL2)
                fx.point(T, fill=FL3)


def outline(img):
    px = img.load()
    out = img.copy()
    po = out.load()
    for y in range(H):
        for x in range(W):
            if px[x, y][3] == 0:
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    xx, yy = x + dx, y + dy
                    if 0 <= xx < W and 0 <= yy < H and px[xx, yy][3] > 0:
                        po[x, y] = OUT
                        break
    return out


def whiten(img):
    px = img.load()
    for y in range(H):
        for x in range(W):
            r, g, b, a = px[x, y]
            if a and (r, g, b) != OUT[:3]:
                px[x, y] = (255, 236, 226, 255)


def dissolve(char, fx, t, fi):
    """burn the sprite away top-down into embers; t in [0,1]."""
    px = char.load()
    for y in range(H):
        for x in range(W):
            if px[x, y][3] == 0:
                continue
            n = rnd(x * 131 + y * 7919, 5)
            key = n * 0.55 + (y / H) * 0.45
            th = t * 1.05
            if key < th:
                px[x, y] = (0, 0, 0, 0)
                if key > th - 0.05:
                    rise = int(2 + 6 * rnd(x + y * 97, fi))
                    ex, ey = x + int((rnd(x, y) - 0.5) * 3), y - rise
                    if 0 <= ey < H and 0 <= ex < W:
                        fx.point((ex, ey), fill=FL1 if rnd(x, y + 1) > 0.4 else FL2)
            elif key < th + 0.03:
                px[x, y] = FL1  # glowing burn edge


def render(p, effects=(), fi=0, flash=False, burn=None):
    j = solve(p)
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    if p["shadow"] > 0:
        sd = ImageDraw.Draw(base)
        cx = (j["fan"][0] + j["ban"][0]) / 2 if p["lying"] < 0.5 else j["hip"][0] + 6
        wd = 14 + p["lying"] * 10
        sd.ellipse([cx - wd, GROUND - 1.5, cx + wd, GROUND + 3], fill=(12, 6, 10, int(110 * p["shadow"])))
    char = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(char)
    draw_cape(d, j, p, fi)
    if p["wback"] >= 0.5:
        draw_blade(d, j, p)
        draw_arm(d, j, "f", True)
    draw_arm(d, j, "b", True)
    draw_tail(d, j, p, fi)
    draw_leg(d, j, "b", True)
    draw_leg(d, j, "f", False)
    draw_robe(d, j, p)
    draw_torso(d, j, p)
    draw_head(d, j, p, fi)
    if p["wback"] >= 0.5:
        pass
    elif p["w"] == "blade":
        draw_arm(d, j, "f", False)
        draw_blade(d, j, p)
    else:
        draw_rifle(d, j, p)
        draw_arm(d, j, "f", False)
    char = outline(char)
    if flash:
        whiten(char)
    fxl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    fx = ImageDraw.Draw(fxl)
    draw_crown(fx, j, p, fi)
    if burn is not None:
        dissolve(char, fx, burn, fi)
    draw_fx(fx, j, p, effects, fi)
    base.alpha_composite(char)
    base.alpha_composite(fxl)
    return base


# ---------- animation definitions ----------
def P(**kw):
    p = dict(BASE)
    p.update(kw)
    return p


def lerp(a, b, t):
    out = {}
    for k in a:
        va, vb = a[k], b.get(k, a[k])
        out[k] = va + (vb - va) * t if isinstance(va, (int, float)) and not isinstance(va, bool) else (va if t < 0.5 else vb)
    return out


def anim_idle():
    frames = []
    for i in range(8):
        s = math.sin(i / 8 * 2 * math.pi)
        frames.append((P(fk=6 + 5 * (1 - s) / 2, bk=6 + 5 * (1 - s) / 2, lean=4 + s, head=-2 + s,
                         cape=8 + 3 * s, tail=i / 8), []))
    return frames


def anim_move():
    frames = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        frames.append((P(lean=7, head=-6, fh=24 * s, bh=-24 * s,
                         fk=6 + 32 * max(0, c), bk=6 + 32 * max(0, -c),
                         bs=18 * s - 5, be=25, fs=10 - 10 * s, fe=30, wa=-40 - 6 * s,
                         cape=16 + 5 * math.sin(2 * ph), tail=i / 8), []))
    return frames


def anim_charge():
    frames = []
    for i in range(6):
        ph = i / 6 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        fx = [("dust", "b", 0)] if i in (1, 4) else ([("dust", "b", 1)] if i in (2, 5) else [])
        frames.append((P(lean=24, head=-18, fh=42 * s, bh=-42 * s,
                         fk=12 + 70 * max(0, c), bk=12 + 70 * max(0, -c),
                         bs=55 - 25 * s, be=35, fs=-35 + 10 * s, fe=40, wa=-72 + 5 * s,
                         cape=48 + 6 * math.sin(2 * ph), tail=i / 6 * 2, dy=-1 if i in (0, 3) else 0), fx))
    return frames


def anim_shoot():
    stance = dict(w="rifle", fh=14, fk=8, bh=-16, bk=8)
    low = P(**stance, fs=20, fe=80, wa=70, bs=50, be=20, lean=4)
    aim = P(**stance, fs=15, fe=115, wa=90, bs=82, be=5, lean=2, head=6)
    fire = P(**stance, fs=20, fe=112, wa=99, bs=88, be=2, lean=-6, head=0, x=38, cape=14)
    rec = P(**stance, fs=18, fe=114, wa=95, bs=85, be=4, lean=-3, head=3, x=39, cape=11)
    seq = [(low, []), (lerp(low, aim, 0.5), []), (aim, []), (aim, []),
           (fire, [("flash",)]), (rec, [("smoke", 0)]), (lerp(rec, aim, 0.6), [("smoke", 1)]),
           (aim, [("smoke", 2)]), (lerp(aim, low, 0.5), [("smoke", 3)]), (low, [])]
    return seq


def anim_fight():
    idle = P()
    ready = P(fs=20, fe=60, wa=150, bs=30, be=30)
    wind = P(wback=1, fs=195, fe=15, wa=228, bs=40, be=20, lean=-8, head=4, fh=18, fk=20, bh=-14, bk=6, cape=4)
    peak = P(wback=1, fs=205, fe=12, wa=238, bs=50, be=15, lean=-10, head=5, fh=26, fk=30, bh=-14, bk=8, cape=2)
    strike = P(fs=105, fe=-8, wa=108, bs=-20, be=20, lean=16, head=-8, fh=32, fk=10, bh=-24, bk=8, x=41, cape=22)
    follow = P(fs=55, fe=-5, wa=35, bs=-30, be=25, lean=22, head=-10, fh=34, fk=14, bh=-26, bk=10, x=42, cape=26)
    rec = P(fs=25, fe=50, wa=140, bs=10, be=30, lean=10, fh=20, fk=8, bh=-16, bk=6, x=41, cape=14)
    return [(lerp(idle, ready, 0.6), []), (wind, []), (peak, []), (strike, [("smear", 238, 108, 230), ("spark",)]),
            (follow, [("smear", 160, 40, 130)]), (follow, []), (rec, []), (lerp(rec, idle, 0.5), []), (idle, [])]


def anim_hit():
    idle = P()
    knock = P(lean=-16, head=-12, fs=50, fe=10, wa=30, bs=-35, be=10, x=36, fh=16, bh=-18, cape=-6)
    return [(knock, [], True), (lerp(knock, idle, 0.25), []), (lerp(knock, idle, 0.55), []),
            (lerp(knock, idle, 0.8), []), (idle, [])]


def down_keys():
    stand = P()
    stag = P(lean=-12, head=-10, fs=40, fe=20, wa=40, bs=-30, x=38, fh=12, bh=-14, cape=-4)
    buck = P(lean=8, head=6, fs=30, fe=20, wa=20, bs=0, be=10, x=39, fh=45, fk=55, bh=0, bk=60, flame=0.7, cape=10)
    kneel = P(lean=20, head=12, fs=40, fe=30, wa=20, bs=5, be=10, x=40, fh=80, fk=85, bh=10, bk=100, flame=0.5, cape=16, lying=0.3)
    slump = P(lean=38, head=26, fs=55, fe=40, wa=25, bs=2, be=5, x=41, fh=82, fk=88, bh=12, bk=102, flame=0.3, cape=22, lying=0.4)
    return [stand, stag, lerp(stag, buck, 0.5), buck, kneel, lerp(kneel, slump, 0.6), slump]


def anim_down():
    k = down_keys()
    return [(p, []) for p in k] + [(k[-1], []), (dict(k[-1], flame=0.18), [])]


def anim_death():
    k = down_keys()
    lie = k[-1]
    out = [(p, []) for p in k[:6]]
    for i, t in enumerate((0.0, 0.18, 0.36, 0.54, 0.72, 0.9, 1.05)):
        out.append((dict(lie, flame=max(0, 0.25 - i * 0.06), shadow=max(0, 1 - i * 0.16)), [], False, t))
    return out


ANIMS = [
    ("idle", anim_idle, 8, True, {}),
    ("move", anim_move, 10, True, {}),
    ("charge", anim_charge, 12, True, {}),
    ("shoot", anim_shoot, 12, False, {"fire": 4}),
    ("fight", anim_fight, 12, False, {"hit": 3}),
    ("hit", anim_hit, 12, False, {}),
    ("down", anim_down, 10, False, {}),
    ("death", anim_death, 10, False, {"gone": 12}),
]


def build():
    os.makedirs(OUT_DIR, exist_ok=True)
    rows = []
    for name, fn, fps, loop, events in ANIMS:
        frames = []
        for fi, item in enumerate(fn()):
            p, fx = item[0], item[1]
            flash = item[2] if len(item) > 2 else False
            burn = item[3] if len(item) > 3 else None
            frames.append(render(p, fx, fi, flash, burn))
        rows.append((name, frames, fps, loop, events))
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * W, len(rows) * H), (0, 0, 0, 0))
    atlas = {"image": "praetor_sheet.png", "frameWidth": W, "frameHeight": H,
             "anchor": {"x": BASE["x"], "y": GROUND}, "facing": "right",
             "notes": "Flip horizontally for left. Anchor = point on the ground under the model; place it on the tile centre.",
             "animations": {}}
    for r, (name, frames, fps, loop, events) in enumerate(rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * W, r * H))
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events}
    sheet.save(os.path.join(OUT_DIR, "praetor_sheet.png"))
    with open(os.path.join(OUT_DIR, "praetor_atlas.json"), "w") as f:
        json.dump(atlas, f, indent=2)
    return sheet, atlas


if __name__ == "__main__":
    s, a = build()
    print(s.size, {k: v["frames"] for k, v in a["animations"].items()})
