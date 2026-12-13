"""Praetor, 32x32, three-quarter view: four-winged demon knight (original design).

Same skeleton angles and animations as praetor.py, but every joint now has a depth axis.
Points are (f, u, z): f = forward (the way the model faces), u = up, z = toward the model's
right side, which faces the camera.  They are projected for a body turned about 35 degrees
toward the viewer and seen slightly from above.  Frames are drawn at 96x96, then reduced to
32x32 with the same block vote, cleanup and outline as praetor32.py.
Run: python3 praetor34.py   (needs praetor.py and praetor32.py beside it)
"""
import math, json, os
from PIL import Image, ImageDraw
import praetor as R
import praetor32 as Q

FXs, FYs = 0.82, 0.23      # forward axis on screen
LXs, LYs = -0.57, 0.33     # right-side (near) axis on screen
GROUND = R.GROUND
OUT_DIR = R.OUT_DIR
BW, BD, LW = 1.0, 1.0, 1.0      # body width, body depth and limb thickness scales
D0, D1, W0, W1 = 3.4, 4.2, 4.6, 6.2
LOIN = 12                       # loincloth length
SMEAR = [(255, 255, 255), (200, 212, 232), (150, 165, 200)]   # swing trail, outer to inner

FL, FL_HI, FL_SH = Q.FLESH, Q.FLESH_HI, Q.FLESH_SH
IRON, IRON_HI, IRON_SH, IRON_MID = R.IRON, R.IRON_HI, R.IRON_SH, (46, 46, 54, 255)
BRZ, BRZ_HI = R.BRASS, R.BRASS_HI
CLOTH, CLOTH_HI = R.ROBE, R.ROBE_HI
HORN, HORN_FAR = (176, 178, 190, 255), (104, 106, 118, 255)


def v3add(*ps):
    return tuple(sum(p[i] for p in ps) for i in range(3))


def v3mul(p, s):
    return (p[0] * s, p[1] * s, p[2] * s)


def sag(a):
    """sagittal direction for a skeleton angle (0 = down, 90 = forward, 180 = up)"""
    r = math.radians(a)
    return (math.sin(r), -math.cos(r), 0.0)


def norm(v):
    L = math.sqrt(sum(c * c for c in v)) or 1
    return tuple(c / L for c in v)


class Rig:
    def __init__(self, p):
        self.p = p
        t = math.radians(p["lean"])
        self.up, self.fw = (math.sin(t), math.cos(t)), (math.cos(t), -math.sin(t))
        self.ox = self.oy = 0.0
        self.J = {}

    def body(self, f, u, z):
        return (f * self.fw[0] + u * self.up[0], f * self.fw[1] + u * self.up[1], z)

    def head_pt(self, f, u, z):
        t = math.radians(self.p["lean"] + self.p["head"])
        up, fw = (math.sin(t), math.cos(t)), (math.cos(t), -math.sin(t))
        c = self.J["head"]
        return (c[0] + f * fw[0] + u * up[0], c[1] + f * fw[1] + u * up[1], c[2] + z)

    def s(self, pt):
        f, u, z = pt
        return (self.ox + FXs * f + LXs * z, self.oy - u + FYs * f + LYs * z)


def solve(p):
    g = Rig(p)
    J = g.J
    J["hip"] = (0.0, 0.0, 0.0)
    J["neck"] = g.body(0, 19, 0)
    t = math.radians(p["lean"] + p["head"])
    J["head"] = v3add(J["neck"], (math.sin(t) * 7, math.cos(t) * 7, 0))
    for s, z in (("f", 5.5 * BW), ("b", -5.5 * BW)):
        sh = g.body(0, 16, z)
        el = v3add(sh, v3mul(sag(p[s + "s"]), 10), (0, 0, 0.6 if z > 0 else -0.6))
        hd = v3add(el, v3mul(sag(p[s + "s"] + p[s + "e"]), 9))
        J[s + "sh"], J[s + "el"], J[s + "hand"] = sh, el, hd
    for s, z in (("f", 2.8 * BW), ("b", -2.8 * BW)):
        hp = g.body(0, 0, z)
        kn = v3add(hp, v3mul(sag(p[s + "h"]), 13))
        an = v3add(kn, v3mul(sag(p[s + "h"] - p[s + "k"]), 13))
        J[s + "hp"], J[s + "kn"], J[s + "an"] = hp, kn, an
    lows = [g.s(J["fan"])[1] + 2, g.s(J["ban"])[1] + 2, g.s(J["fkn"])[1] + 2.5, g.s(J["bkn"])[1] + 2.5,
            g.s(J["fhand"])[1] + 2, g.s(J["bhand"])[1] + 2, g.s(J["head"])[1] + 8]
    if p["w"] == "blade" and p["wback"] < 0.5:
        lows.append(g.s(v3add(J["fhand"], v3mul(sag(p["wa"]), 27.5)))[1] + 1)
    g.ox, g.oy = p["x"], GROUND - max(lows) + p["dy"]
    return g


# ---------- drawing primitives on projected points ----------
def seg(d, g, a, b, w, col):
    R.seg(d, g.s(a), g.s(b), w, col)


def limb(d, g, a, b, w, base, hi=None, sh=None):
    R.limb(d, g.s(a), g.s(b), w, base, hi, sh)


def poly(d, g, pts, col):
    d.polygon([g.s(p) for p in pts], fill=col)


def line(d, g, pts, col, w=1):
    d.line([g.s(p) for p in pts], fill=col, width=w)


# ---------- parts ----------
def wing(d, g, root, side, elev, arm_len, fingers, memb, bone, hi=None):
    e = math.radians(elev)
    A = norm((0.1 if side < 0 else -0.35, math.sin(e), side * math.cos(e) * (2.0 if side < 0 else 1.0)))
    W = v3add(root, v3mul(A, arm_len))
    Dn = norm((-0.25, -1.0, side * 0.15))
    tips = []
    for phi, ln in fingers:
        ph = math.radians(phi)
        dv = norm(tuple(A[i] * math.cos(ph) + Dn[i] * math.sin(ph) for i in range(3)))
        tips.append(v3add(W, v3mul(dv, ln)))
    pts = [root, W]
    for i, tp in enumerate(tips):
        pts.append(tp)
        if i < len(tips) - 1:
            n = tips[i + 1]
            mid = tuple((tp[k] + n[k]) / 2 for k in range(3))
            pts.append(tuple(mid[k] + (W[k] - mid[k]) * 0.3 for k in range(3)))
    pts.append(v3add(root, (0, -8, 0)))
    poly(d, g, pts, memb)
    seg(d, g, root, W, 2.6, bone)
    for tp in tips:
        line(d, g, [W, tp], bone)
    if hi:
        line(d, g, [root, W], hi)
    R.disc(d, g.s(W), 1.6, bone)


def wings(d, g, p, fi, side):
    w = p.get("wing", 0.6)
    flut = (R.rnd(fi * 2 + (side > 0), 9) - 0.5) * 8
    up_e, lo_e = 12 + 62 * w + flut, -12 + 34 * w + flut * 0.5
    up_f = [(30, 15), (68, 17), (104, 13)]
    lo_f = [(34, 10), (70, 11), (100, 8)]
    ru, rl = g.body(-3.5 * BD, 14, side * 2.5 * BW), g.body(-3.5 * BD, 10, side * 2.5 * BW)
    if side < 0:
        wing(d, g, rl, -1, lo_e, 10, lo_f, Q.MEMB_FAR, Q.WBONE_FAR)
        wing(d, g, ru, -1, up_e, 15, up_f, Q.MEMB_SH, Q.WBONE_FAR)
    else:
        wing(d, g, rl, 1, lo_e, 10, lo_f, Q.MEMB, Q.WBONE, Q.MEMB_HI)
        wing(d, g, ru, 1, up_e, 16, up_f, (112, 76, 128, 255), Q.WBONE, Q.MEMB_HI)


def tail(d, g, p):
    pt = g.body(-3.5, -1, 0)
    ang = -55 - p["lean"] * 0.5
    for i, w in enumerate([3, 3, 2.5, 2, 2, 1.5, 1]):
        ang += 9 + 14 * math.sin(p["tail"] * 2 * math.pi + i * 0.9)
        nxt = v3add(pt, v3mul(sag(ang), 3.2), (0, 0, 0.5 * math.sin(p["tail"] * 6.28 + i)))
        if g.s(nxt)[1] > GROUND - 1:
            nxt = v3add(pt, (-3.2, 0, 0))
        seg(d, g, pt, nxt, w, FL_SH)
        pt = nxt
    R.disc(d, g.s(pt), 1.8, FL)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    limb(d, g, hp, kn, 5 * LW, FL if near else FL_SH, FL_HI if near else None)
    limb(d, g, kn, an, 4 * LW, IRON if near else IRON_SH, IRON_HI if near else None)
    R.disc(d, g.s(kn), 2.2 * LW, IRON_HI if near else IRON)
    toe = v3add(an, (4.5, 0, 0))
    seg(d, g, v3add(an, (-1.5, 0, 0)), toe, 3.2 * LW, IRON_SH if near else R.CLAW)
    d.point(g.s(v3add(toe, (0.5, -0.5, 0))), fill=Q.BONE if near else Q.BONE_SH)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    limb(d, g, sh, el, 4 * LW, FL if near else FL_SH, FL_HI if near else None)
    limb(d, g, el, hd, 3.4 * LW, IRON if near else IRON_SH, IRON_HI if near else None)
    R.disc(d, g.s(hd), 1.9 * LW, R.CLAW)
    c = g.s(sh)
    pr = (3.6 if near else 3.0) * LW
    R.disc(d, c, pr, IRON if near else IRON_SH)
    if near:
        d.arc([c[0] - pr, c[1] - pr, c[0] + pr, c[1] + pr], 180, 300, fill=IRON_HI)
        d.point((c[0], c[1] - pr + 0.6), fill=BRZ)


def torso(d, g, p):
    B = g.body
    D0_, D1_, W0_, W1_, T = D0 * BD, D1 * BD, W0 * BW, W1 * BW, 17
    side = [B(D0_, 0, W0_), B(-D0_, 0, W0_), B(-D1_, T, W1_), B(D1_, T, W1_)]
    front = [B(D0_, 0, -W0_), B(D0_, 0, W0_), B(D1_, T, W1_), B(D1_, T, -W1_)]
    top = [B(D1_, T, W1_), B(D1_, T, -W1_), B(-D1_, T, -W1_), B(-D1_, T, W1_)]
    poly(d, g, side, IRON)
    poly(d, g, front, IRON_MID)
    poly(d, g, top, IRON_SH)
    line(d, g, [B(D0_, 0.5, W0_), B(D1_, T - 0.5, W1_)], IRON_HI)          # front edge glint
    line(d, g, [B(D1_ + 0.2, 10, -2), B(D1_ + 0.2, 13, 2)], IRON_HI)      # plate seam
    for z in (-2.2 * BW, 2.2 * BW):
        d.point(g.s(B(D1_ + 0.3, 12, z)), fill=BRZ)
    poly(d, g, [B(D0_ + 0.2, 0, -W0_), B(D0_ + 0.2, 0, W0_), B(D0_ + 0.2, 2, W0_), B(D0_ + 0.2, 2, -W0_)], BRZ)   # belt front
    poly(d, g, [B(D0_, 0, W0_ + 0.2), B(-D0_, 0, W0_ + 0.2), B(-D0_, 2, W0_ + 0.2), B(D0_, 2, W0_ + 0.2)], BRZ)   # belt side
    d.point(g.s(B(D0_ + 0.3, 1, 0)), fill=BRZ_HI)
    ring = [B(math.cos(a) * 3.6 * BD, 18.4, math.sin(a) * 4.6 * BW) for a in [k * math.pi / 4 for k in range(8)]]
    poly(d, g, ring, BRZ)


def loincloth(d, g, p):
    B = g.body
    sway = (p["fh"] + p["bh"]) * 0.04
    f0, zw = (D0 + 0.2) * BD, BW
    front = [B(f0, 0, -2.6 * zw), B(f0, 0, 2.6 * zw), B(f0 + sway, -LOIN, 3.2 * zw), B(f0 + sway, -LOIN - 1, 0), B(f0 + sway, -LOIN, -3.2 * zw)]
    poly(d, g, front, CLOTH)
    line(d, g, [B(f0, 0, 2.6 * zw), B(f0 + sway, -LOIN, 3.2 * zw)], CLOTH_HI)
    for z, col in ((-4.6 * zw, Q.BONE_SH), (4.8 * zw, Q.BONE)):                    # hip skulls
        c = g.s(B(0.8 * BD, -1.5, z))
        R.disc(d, c, 2.2, col)
        d.point((c[0] + 0.8, c[1]), fill=(30, 18, 24, 255))
        d.point((c[0] - 0.8, c[1]), fill=(30, 18, 24, 255))


HORN_PATH = [(0.0, 3.0, 3.6), (-0.4, 5.4, 6.6), (-0.6, 8.4, 8.4), (0.2, 11.6, 8.6), (1.2, 14.0, 7.4)]
HORN_W = [3.6, 3.2, 2.8, 2.2]


def horn(d, g, side, col):
    pts = [g.head_pt(f, u, z * side) for f, u, z in HORN_PATH]
    for k in range(4):
        seg(d, g, pts[k], pts[k + 1], HORN_W[k], col)


def head(d, g, p):
    horn(d, g, -1, HORN_FAR)
    seg(d, g, g.J["neck"], g.head_pt(0, -3, 0), 4.5, FL_SH)
    c = g.s(g.J["head"])
    R.disc(d, c, 5.6, IRON)
    d.arc([c[0] - 5.6, c[1] - 5.6, c[0] + 5.6, c[1] + 5.6], 190, 290, fill=IRON_HI)
    d.arc([c[0] - 5.6, c[1] - 5.6, c[0] + 5.6, c[1] + 5.6], 20, 120, fill=IRON_SH)
    fp = lambda u, z: g.s(g.head_pt(4.6, u, z))
    d.line([fp(1.2, -2.6), fp(1.2, 2.6)], fill=(20, 8, 12, 255), width=2)      # brow slit
    d.line([fp(1.2, 0), fp(-3.4, 0)], fill=(20, 8, 12, 255), width=2)          # nose slit
    for z in (-1.6, 1.6):
        R.disc(d, fp(1.2, z), 0.9, Q.EYE_R)
    line(d, g, [g.head_pt(2.0, 4.6, -3), g.head_pt(3.4, 3.6, 3.4)], BRZ)        # bronze rim
    horn(d, g, 1, HORN)


def sword(d, g, p):
    H = g.J["fhand"]
    dv = sag(p["wa"])
    n = (math.cos(math.radians(p["wa"])), math.sin(math.radians(p["wa"])), 0.0)
    P = lambda t, s: g.s(v3add(H, v3mul(dv, t), v3mul(n, s), (0, 0, 1.0)))
    blade = [P(2, 1.9), P(9, 2.1), P(10, 1.2), P(11, 2.2), P(18, 2.2), P(19, 1.2), P(20, 2.2), P(25, 1.4), P(28, 0),
             P(25, -1.6), P(18, -1.9), P(2, -1.9)]
    d.polygon(blade, fill=Q.GLOW)
    d.line([P(3, 1.2), P(24, 1.0)], fill=Q.GLOW_HI)
    d.line([P(4, -0.4), P(22, -0.4)], fill=Q.GLOW_CORE)
    for t in (6, 13, 20):
        d.point(P(t, -1.2), fill=Q.GLOW_RUNE)
    R.seg(d, P(-4, 0), P(1, 0), 2.2, IRON_SH)
    R.seg(d, P(1.5, -3.6), P(1.5, 3.6), 2, IRON)
    R.disc(d, P(-4.6, 0), 1.4, IRON_HI)
    g.J["tip"] = v3add(H, v3mul(dv, 27))


def rifle(d, g, p):
    bh = g.J["bhand"]
    H = (bh[0], bh[1], 2.0)
    dv = sag(p["wa"])
    n = (math.cos(math.radians(p["wa"])), math.sin(math.radians(p["wa"])), 0.0)
    P = lambda t, s: g.s(v3add(H, v3mul(dv, t), v3mul(n, s)))
    d.polygon([P(-18, -1.2), P(-18, 3.2), P(-10, 1.6), P(-10, -1.2)], fill=R.WOOD)
    d.line([P(-18, -1.2), P(-10, -1.2)], fill=R.WOOD_HI)
    R.seg(d, P(-10, 0), P(-2, 0), 3, IRON)
    d.line([P(-10, -1), P(-2, -1)], fill=IRON_HI)
    R.seg(d, P(-2, -0.3), P(10, -0.3), 2, IRON)
    for t in (2, 7):
        R.seg(d, P(t, -1.5), P(t, 1.2), 1.2, BRZ)
    d.polygon([P(9.5, -2.2), P(13, -2), P(15.2, -0.8), P(13.5, 0.4), P(9.5, 1.6)], fill=BRZ)
    d.point(P(11.5, -1.2), fill=Q.EYE_R)
    g.J["muzzle"] = v3add(H, v3mul(dv, 15.6))


def fx_layer(fx, g, p, effects, fi):
    J = g.J
    for e in effects:
        k = e[0]
        if k == "flash" and "muzzle" in J:
            M = g.s(J["muzzle"])
            for da, ln, col in ((0, 9, R.FL1), (35, 5, R.FL1), (-35, 5, R.FL1), (0, 6, R.FL2)):
                q = g.s(v3add(J["muzzle"], v3mul(sag(p["wa"] + da), ln)))
                fx.line([M, q], fill=col, width=2 if da == 0 else 1)
            c = g.s(v3add(J["muzzle"], v3mul(sag(p["wa"]), 2)))
            R.disc(fx, c, 2.4, R.FL2)
            R.disc(fx, c, 1.2, R.FL3)
        elif k == "smoke" and "muzzle" in J:
            n = e[1]
            M = g.s(J["muzzle"])
            for i in range(3):
                gr = 120 - n * 18
                R.disc(fx, (M[0] + 2 + i * 3 + n * 1.5, M[1] - n * 2.5 - i * 1.5), 1.5 + n * 0.6 + i * 0.3, (gr, gr, gr + 6, 210 - n * 40))
        elif k == "smear":
            a0, a1, alpha = e[1], e[2], e[3]
            sh = J["fsh"]
            for r, col in ((33, SMEAR[0] + (alpha,)), (30, SMEAR[1] + (int(alpha * 0.7),)), (27, SMEAR[2] + (int(alpha * 0.45),))):
                steps = 18
                pts = [g.s(v3add(sh, v3mul(sag(a0 + (a1 - a0) * i / steps), r), (0, 0, 1))) for i in range(steps + 1)]
                fx.line(pts, fill=col, width=2)
        elif k == "dust":
            s_, n = e[1], e[2]
            a = g.s(J[s_ + "an"])
            for i in range(3):
                R.disc(fx, (a[0] - 3 - i * 3 - n * 2, a[1] + 1 - n - (i % 2)), 1.2 + n * 0.5, (110, 92, 74, 200 - n * 60))
        elif k == "spark" and "tip" in J:
            T = g.s(J["tip"])
            for da in range(0, 360, 60):
                fx.line([T, R.add(T, R.mul(R.dirv(da + fi * 17), 3))], fill=R.FL2)
            fx.point(T, fill=R.FL3)


def render_big(p, effects, fi):
    g = solve(p)
    big = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    if p["wback"] >= 0.5:
        sword(d, g, p)
        arm(d, g, "f", False)
    wings(d, g, p, fi, -1)
    arm(d, g, "b", False)
    leg(d, g, "b", False)
    tail(d, g, p)
    wings(d, g, p, fi, 1)
    leg(d, g, "f", True)
    torso(d, g, p)
    loincloth(d, g, p)
    head(d, g, p)
    if p["wback"] < 0.5:
        if p["w"] == "blade":
            arm(d, g, "f", True)
            sword(d, g, p)
        else:
            rifle(d, g, p)
            arm(d, g, "f", True)
    fxb = Image.new("RGBA", (96, 96), (0, 0, 0, 0))
    fx_layer(ImageDraw.Draw(fxb), g, p, effects, fi)
    return big, fxb, g


def render32(p, effects=(), fi=0, flash=False, burn_t=None):
    big, fxb, g = render_big(p, effects, fi)
    char = Q.reduce(big, 3)
    Q.tidy(char)
    char = Q.outline(char)
    if flash:
        Q.whiten(char)
    fx = Q.reduce(fxb, 2)
    if burn_t is not None:
        Q.burn(char, fx, burn_t, fi)
    frame = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    if p["shadow"] > 0:
        cx = round(g.ox / 3)
        ImageDraw.Draw(frame).ellipse([cx - 6, 28, cx + 6, 31], fill=(12, 6, 10, int(110 * p["shadow"])))
    frame.alpha_composite(char)
    frame.alpha_composite(fx)
    return frame


def build(prefix="praetor34"):
    rows = []
    for name, fn, fps, loop, events in Q.ANIMS:
        items = fn()
        frames = []
        for fi, it in enumerate(items):
            p = dict(it[0])
            p["wing"] = Q.wing_for(name, fi, len(items))
            frames.append(render32(p, it[1], fi, it[2] if len(it) > 2 else False, it[3] if len(it) > 3 else None))
        rows.append((name, frames, fps, loop, events))
    cols = max(len(r[1]) for r in rows)
    sheet = Image.new("RGBA", (cols * 32, len(rows) * 32), (0, 0, 0, 0))
    atlas = {"image": prefix + "_sheet.png", "frameWidth": 32, "frameHeight": 32, "view": "three-quarter",
             "anchor": {"x": round(R.BASE["x"] / 3), "y": round(GROUND / 3)}, "facing": "right",
             "notes": "Three-quarter view facing down-right. Flip horizontally for down-left. Anchor = ground point under the model.",
             "animations": {}}
    for r, (name, frames, fps, loop, events) in enumerate(rows):
        for c, fr in enumerate(frames):
            sheet.paste(fr, (c * 32, r * 32))
        atlas["animations"][name] = {"row": r, "frames": len(frames), "fps": fps, "loop": loop, "events": events}
    sheet.save(os.path.join(OUT_DIR, prefix + "_sheet.png"))
    with open(os.path.join(OUT_DIR, prefix + "_atlas.json"), "w") as f:
        json.dump(atlas, f, indent=2)
    return sheet, atlas


if __name__ == "__main__":
    s, a = build()
    print(s.size, {k: v["frames"] for k, v in a["animations"].items()})
