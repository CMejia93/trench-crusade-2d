"""Praetor, grimdark beast version: 64x64 frames on a 32 px base, three-quarter view.

Builds on praetor64.py (renderer, body detail) and changes:
- palette: bruised grey-purple flesh, blackened rusted iron, tarnished bronze, hellfire blade
- torn wings with holes and blood dripping from the finger tips, rust and blood on the armour,
  drifting ash and embers
- digitigrade (backward-bending) legs and a hunched, animal posture
- new motion: panting idle with head twitches, low prowl, bounding charge pulled by the free
  claw, crouch-leap-slam attack, hissing hit
Run: python3 praetor_grim.py   (needs praetor.py, praetor32.py, praetor34.py, praetor64.py beside it)
"""
import math, json, os
from PIL import Image, ImageDraw
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor64 as M

# ---------- grimdark palette ----------
T.FL, T.FL_HI, T.FL_SH = (108, 84, 106, 255), (146, 120, 140, 255), (58, 40, 62, 255)
Q.FLESH, Q.FLESH_HI, Q.FLESH_SH = T.FL, T.FL_HI, T.FL_SH
Q.MEMB, Q.MEMB_HI, Q.MEMB_SH, Q.MEMB_FAR = (72, 50, 76, 255), (98, 74, 96, 255), (46, 30, 52, 255), (34, 22, 38, 255)
Q.WBONE, Q.WBONE_FAR = (28, 18, 30, 255), (22, 14, 24, 255)
T.IRON, T.IRON_HI, T.IRON_SH, T.IRON_MID = (40, 38, 42, 255), (100, 98, 102, 255), (20, 18, 22, 255), (30, 28, 32, 255)
R.IRON, R.IRON_HI, R.IRON_SH = T.IRON, T.IRON_HI, T.IRON_SH
T.BRZ, T.BRZ_HI = (100, 72, 46, 255), (140, 104, 64, 255)
R.BRASS, R.BRASS_HI = T.BRZ, T.BRZ_HI
T.CLOTH, T.CLOTH_HI = (40, 22, 22, 255), (64, 36, 34, 255)
R.CLAW = (20, 12, 16, 255)
Q.GLOW, Q.GLOW_HI, Q.GLOW_CORE, Q.GLOW_RUNE = (196, 52, 18, 255), (246, 116, 34, 255), (255, 196, 120, 255), (80, 18, 8, 255)
Q.EYE_R = (220, 24, 16, 255)
Q.BONE, Q.BONE_SH = (178, 164, 132, 255), (116, 104, 82, 255)
T.HORN, T.HORN_FAR = (112, 108, 110, 255), (62, 60, 66, 255)
T.LOIN = 7
T.SMEAR = [(255, 132, 44), (196, 52, 18), (110, 16, 14)]
R.WOOD, R.WOOD_HI = (62, 40, 26, 255), (88, 58, 36, 255)
Q.OUTL = (8, 4, 8, 255)
T.BW, T.BD, T.LW = 1.85, 1.4, 1.5          # very broad, heavy frame
M.X0, M.Y0, M.WIN = 3, 10, 88               # zoom out a touch and lift the ground line so the spell circle fits
M.SC = M.BIG / M.WIN
RUST, RUST_HI = (104, 48, 26, 255), (138, 70, 36, 255)
BLOOD, BLOOD_HI = (104, 12, 14, 255), (150, 22, 20, 255)
ASH, EMBER = (96, 90, 86, 200), (214, 76, 24, 255)


# ---------- digitigrade legs + hunched solve ----------
def solve(p):
    g = T.Rig(p)
    J = g.J
    J["hip"] = (0.0, 0.0, 0.0)
    J["neck"] = g.body(0, 19, 0)
    t = math.radians(p["lean"] + p["head"])
    J["head"] = T.v3add(J["neck"], (math.sin(t) * 6.5, math.cos(t) * 6.5, 0))
    for s, z in (("f", 5.5 * T.BW), ("b", -5.5 * T.BW)):
        sh = g.body(0, 16, z)
        el = T.v3add(sh, T.v3mul(T.sag(p[s + "s"]), 10), (0, 0, 0.6 if z > 0 else -0.6))
        hd = T.v3add(el, T.v3mul(T.sag(p[s + "s"] + p[s + "e"]), 9.5))
        J[s + "sh"], J[s + "el"], J[s + "hand"] = sh, el, hd
    for s, z in (("f", 2.8 * T.BW), ("b", -2.8 * T.BW)):
        hp = g.body(0, 0, z)
        h, k = p[s + "h"], p[s + "k"]
        kn = T.v3add(hp, T.v3mul(T.sag(h + 40), 12))              # thigh juts forward
        hk = T.v3add(kn, T.v3mul(T.sag(h + 40 - k - 95), 12))     # shin sweeps back to the hock
        an = T.v3add(hk, T.v3mul(T.sag(h * 0.6 - k * 0.2 + 12), 9))  # long foot down to the toes
        J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"] = hp, kn, hk, an
    lows = [g.s(J["fan"])[1] + 2, g.s(J["ban"])[1] + 2, g.s(J["fkn"])[1] + 2.5, g.s(J["bkn"])[1] + 2.5,
            g.s(J["fhk"])[1] + 2, g.s(J["bhk"])[1] + 2,
            g.s(J["fhand"])[1] + 2, g.s(J["bhand"])[1] + 2, g.s(J["head"])[1] + 8]
    if p["w"] == "blade" and p["wback"] < 0.5 and p.get("lying", 0) < 0.25:
        lows.append(g.s(T.v3add(J["fhand"], T.v3mul(T.sag(p["wa"]), 27.5)))[1] + 1)
    g.ox, g.oy = p["x"], R.GROUND - max(lows) + p["dy"]
    return g


def leg(d, g, s, near):
    J = g.J
    hp, kn, hk, an = J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 4.8 * lw, T.FL if near else T.FL_SH, T.FL_HI if near else None)
    T.limb(d, g, kn, hk, 4.4 * lw, (74, 72, 78, 255) if near else T.IRON, (130, 128, 134, 255) if near else None)
    T.limb(d, g, hk, an, 3.2 * lw, T.FL if near else T.FL_SH, T.FL_HI if near else None)
    R.disc(d, g.s(kn), 2.4 * lw, T.IRON_HI if near else T.IRON)
    R.disc(d, g.s(hk), 1.8 * lw, T.FL_SH)
    toe = T.v3add(an, (4.0, 0, 0))
    T.seg(d, g, T.v3add(an, (-1, 0.3, 0)), toe, 2.6 * lw, R.CLAW)
    for k in range(3):                                          # talons
        d.point(g.s(T.v3add(an, (3.6 + k * 0.4, -0.6, 1.0 - k * 1.0))), fill=Q.BONE if near else Q.BONE_SH)
    if near:
        T.seg(d, g, kn, T.v3add(kn, (2.6, 1.6, 0.3)), 1.4, T.BRZ_HI)   # knee spike
        T.seg(d, g, hk, T.v3add(hk, (-2.4, 0.6, 0)), 1.3, Q.BONE_SH)    # hock spur
        d.point(g.s(T.v3add(kn, (0.5, -2.5, 0.8))), fill=RUST)


# ---------- torn wings with holes and blood ----------
def wing(d, g, root, side, elev, arm_len, fingers, memb, bone, hi=None):
    e = math.radians(elev)
    A = T.norm((0.1 if side < 0 else -0.35, math.sin(e), side * math.cos(e) * (2.0 if side < 0 else 1.0)))
    W = T.v3add(root, T.v3mul(A, arm_len))
    Dn = T.norm((-0.25, -1.0, side * 0.15))
    tips = []
    for phi, ln in fingers:
        ph = math.radians(phi)
        dv = T.norm(tuple(A[i] * math.cos(ph) + Dn[i] * math.sin(ph) for i in range(3)))
        tips.append(T.v3add(W, T.v3mul(dv, ln)))
    pts = [root, W]
    for i, tp in enumerate(tips):
        pts.append(tp)
        if i < len(tips) - 1:
            n = tips[i + 1]
            for frac, pull in ((0.3, 0.18), (0.5, 0.42), (0.72, 0.22)):      # ragged, torn edge
                q = tuple(tp[k] + (n[k] - tp[k]) * frac for k in range(3))
                pts.append(tuple(q[k] + (W[k] - q[k]) * pull for k in range(3)))
    pts.append(T.v3add(root, (0, -8, 0)))
    T.poly(d, g, pts, memb)
    if side > 0 and arm_len > 12:                                             # holes in the near upper wing
        for frac, r in ((0.55, 1.6), (0.35, 1.1)):
            c = tuple(W[k] + (tips[1][k] - W[k]) * frac for k in range(3))
            cs = g.s(c)
            d.ellipse([cs[0] - r, cs[1] - r * 0.8, cs[0] + r, cs[1] + r * 0.8], fill=(0, 0, 0, 0))
    T.seg(d, g, root, W, 2.6, bone)
    for tp in tips:
        T.line(d, g, [W, tp], bone)
    if hi:
        T.line(d, g, [root, W], hi)
    R.disc(d, g.s(W), 1.7, bone)
    d.point(g.s(T.v3add(W, T.v3mul(A, 1.4))), fill=Q.BONE_SH)               # wrist claw
    if side > 0:                                                              # blood dripping from the tips
        for k, tp in enumerate(tips[:2]):
            ln = 2.5 + 2.5 * ((k + int(elev)) % 3)
            T.line(d, g, [tp, T.v3add(tp, (0, -ln, 0))], BLOOD)
            d.point(g.s(T.v3add(tp, (0, -ln - 0.8, 0))), fill=BLOOD_HI)


# ---------- grime on armour, blade, claws ----------
_torso64, _sword64, _arm64, _head64 = M.torso_detail, M.sword_detail, M.arm_detail, M.head_detail


def torso(d, g, p):
    _torso64(d, g, p)
    B, bw = g.body, T.BW
    for (u, z) in ((7.5, 2.5), (13, 4.0)):                                     # rust and scratches
        d.point(g.s(B(M.ff(u, 0.3), u, z * bw)), fill=RUST if (u + z) % 2 else RUST_HI)
    T.line(d, g, [B(M.ff(8, 0.3), 8, 1.0 * bw), B(M.ff(10, 0.3), 10, 3.0 * bw)], T.IRON_HI)
    T.line(d, g, [B(M.ff(15, 0.3), 15, -1.5 * bw), B(M.ff(12, 0.3), 12, -0.5 * bw)], BLOOD)    # blood streak
    for z in (-4.2, 4.2):                                                     # spikes on the shoulders' top
        T.seg(d, g, B(0, 17, z * bw), B(-0.5, 20.5, z * bw * 1.05), 1.4, Q.BONE_SH)


def sword(d, g, p):
    _sword64(d, g, p)
    H = g.J["fhand"]
    dv = T.sag(p["wa"])
    n = (math.cos(math.radians(p["wa"])), math.sin(math.radians(p["wa"])), 0.0)
    P = lambda t, s: g.s(T.v3add(H, T.v3mul(dv, t), T.v3mul(n, s), (0, 0, 1.0)))
    d.line([P(18, 1.2), P(26, 0.4)], fill=BLOOD)                               # blood near the tip
    d.point(P(22, -1.0), fill=BLOOD_HI)


def arm(d, g, s, near):
    _arm64(d, g, s, near)
    if near or s == "b":
        hd = g.J[s + "hand"]
        for k in range(3):                                                     # claws
            d.point(g.s(T.v3add(hd, (1.6, -1.2 - k * 0.5, 0.8 - k * 0.8))), fill=Q.BONE if near else Q.BONE_SH)
    if s == "b":
        hd = g.J["bhand"]
        T.line(d, g, [hd, T.v3add(hd, (0, -2.6, 0))], BLOOD)                  # dripping claw
        el = g.J["bel"]
        for k in range(3):                                                     # chain off the wrist
            d.point(g.s(T.v3add(el, (0.4 * k, -1.4 - k * 1.3, 0))), fill=T.IRON_HI if k % 2 else T.IRON)


def head(d, g, p):
    _head64(d, g, p)
    c = g.s(g.J["head"])
    d.point((c[0] + 1.5, c[1] - 1.0), fill=RUST)
    T.line(d, g, [g.head_pt(4.6, -3.6, -1.0), g.head_pt(4.4, -5.2, -0.6)], BLOOD)  # drool of blood from the grille
    if p.get("snarl", 0) > 0.5:                                                     # open jaw under the helm
        jaw = [g.head_pt(4.2, -3.8, -1.6), g.head_pt(4.2, -3.8, 1.6), g.head_pt(3.4, -6.4, 0.0)]
        T.poly(d, g, jaw, (24, 6, 10, 255))
        for z in (-1.0, 0.0, 1.0):
            d.point(g.s(g.head_pt(4.4, -4.2, z)), fill=Q.BONE)


_fx = T.fx_layer


def fx_layer(fx, g, p, effects, fi):
    _fx(fx, g, p, effects, fi)
    hip = g.s(g.J["hip"])
    for k in range(4):                                                          # ash and embers drifting up
        x = hip[0] + (R.rnd(k, 31) - 0.5) * 34
        y = hip[1] - 8 - ((fi * 2.5 + R.rnd(k, 32) * 40) % 40)
        fx.point((x + math.sin(fi * 0.8 + k) * 1.5, y), fill=EMBER if k == 0 else ASH)
    for e in effects:
        if e[0] == "orb":                                                       # hellfire gathering in the free claw
            c = g.s(T.v3add(g.J["bhand"], (1.5, 1.0, 0)))
            r = e[1]
            R.disc(fx, c, r + 1.2, (90, 20, 60, 170))
            R.disc(fx, c, r, (190, 40, 30, 255))
            R.disc(fx, c, r * 0.55, (255, 120, 50, 255))
            R.disc(fx, c, max(0.6, r * 0.25), (255, 230, 180, 255))
            for k in range(4):                                                 # crackling arcs
                a = math.radians(fi * 47 + k * 90)
                q = (c[0] + math.cos(a) * (r + 3), c[1] + math.sin(a) * (r + 3))
                fx.line([c, ((c[0] + q[0]) / 2 + 1, (c[1] + q[1]) / 2 - 1), q], fill=(255, 90, 60, 255))
        elif e[0] == "bolt":                                                   # the spell released forward
            h = g.s(T.v3add(g.J["bhand"], (2, 0.5, 0)))
            ln = e[1]
            end = (h[0] + T.FXs * ln, h[1] + T.FYs * ln)
            fx.line([h, end], fill=(120, 20, 60, 220), width=5)
            fx.line([h, end], fill=(214, 52, 24, 255), width=3)
            fx.line([h, end], fill=(255, 200, 120, 255), width=1)
            R.disc(fx, end, 3.2, (214, 52, 24, 255))
            R.disc(fx, end, 1.6, (255, 230, 180, 255))
            R.disc(fx, h, 3.0, (255, 140, 60, 255))
        elif e[0] == "runes":                                                  # glyph sparks rising off the sigil
            base = g.s(g.J["hip"])
            for k in range(5):
                x = base[0] + (R.rnd(k, 61) - 0.5) * 40
                y = R.GROUND - 3 - ((fi * 3 + R.rnd(k, 62) * 30) % 26)
                fx.point((x, y), fill=(255, 96, 40, 255) if k % 2 else (150, 40, 110, 255))
        elif e[0] == "blood":                                                     # blood spray at impact
            T_ = g.J.get("tip")
            if T_:
                tp = g.s(T_)
                for k in range(5):
                    a = math.radians(200 + k * 28)
                    r = 3 + e[1] * 2.5 + k % 2
                    fx.point((tp[0] + math.cos(a) * r, tp[1] + math.sin(a) * r * 0.7), fill=BLOOD_HI if k % 2 else BLOOD)


_outline = Q.outline


def outline_rim(img):
    px = img.load()
    S = img.size[0]
    src = img.copy()
    sp = src.load()
    op = lambda x, y: 0 <= x < S and 0 <= y < S and sp[x, y][3] > 0
    for y in range(S):
        for x in range(S):
            r, gg, b, a = sp[x, y]
            if not a or (r, gg, b) in ((214, 76, 24), (196, 52, 18), (246, 116, 34), (255, 196, 120)):
                continue
            if not op(x, y - 1) or not op(x - 1, y):                       # cold rim from the sky
                px[x, y] = (min(255, r + 26), min(255, gg + 24), min(255, b + 28), a)
            elif not op(x + 1, y) or not op(x, y + 1):                     # hellfire bounce from below
                px[x, y] = (min(255, r + 34), max(0, gg - 4), max(0, b - 6), a)
    return _outline(img)


Q.outline = outline_rim
_render64 = M.render64


def sigil(t, cx, gy, fi):
    """hellfire summoning circle burned into the ground; t = 0..1 strength"""
    img = Image.new("RGBA", (M.S, M.S), (0, 0, 0, 0))
    if t <= 0:
        return img
    d = ImageDraw.Draw(img)
    u = M.S / 96 * getattr(M, "ZOOM", 1.0) if M.S >= 96 else 1.0   # APP-146: sizes below are 96 px pixels
    rx = (5 + 10 * min(1.0, t * 1.4)) * u
    ry = min(rx * 0.42, M.S - 1.5 * u - gy)
    a = int(255 * min(1.0, t * 1.6))
    outer, inner, glyph = (200, 44, 22, a), (110, 18, 40, a), (255, 140, 60, a)
    d.ellipse([cx - rx, gy - ry, cx + rx, gy + ry], outline=outer)
    d.ellipse([cx - rx + 3 * u, gy - ry + 1.3 * u, cx + rx - 3 * u, gy + ry - 1.3 * u], outline=inner)
    pts = [(cx + math.cos(math.radians(k * 360 / 7 - 90 + fi * 4)) * (rx - 3 * u),
            gy + math.sin(math.radians(k * 360 / 7 - 90 + fi * 4)) * (ry - 1.3 * u)) for k in range(7)]
    for k in range(7):                                       # seven-pointed star
        d.line([pts[k], pts[(k + 3) % 7]], fill=inner)
    for k in range(14):                                      # glyph ticks on the ring
        ang = math.radians(k * 360 / 14 + fi * 9)
        x, y = cx + math.cos(ang) * (rx - 1.5 * u), gy + math.sin(ang) * (ry - 0.6 * u)
        d.point((round(x), round(y)), fill=glyph)
    return img


def render64(p, effects=(), fi=0, flash=False, burn_t=None):
    fr = _render64(p, effects, fi, flash, burn_t)
    if p.get("sigil", 0) > 0:
        g = T.solve(p)
        cx = (g.ox - M.X0) * M.SC / M.K
        gy = (R.GROUND - M.Y0) * M.SC / M.K
        under = sigil(p["sigil"], cx, gy, fi)
        under.alpha_composite(fr)
        fr = under
    if p.get("lying", 0) >= 0.25:                     # the planted blade sinks into the mud
        gy = (R.GROUND - M.Y0) * M.SC / M.K
        px = fr.load()
        for y in range(int(gy + 1.5), M.S):
            for x in range(M.S):
                px[x, y] = (0, 0, 0, 0)
    return fr


M.render64 = render64
T.solve, T.leg, T.wing, T.torso, T.sword, T.arm, T.head, T.fx_layer = solve, leg, wing, torso, sword, arm, head, fx_layer


# ---------- animal motion ----------
def P(**kw):
    p = R.P(**kw)
    p.setdefault("wing", 0.7)
    return p


def idle_pose(i, n=8):
    s = math.sin(i / n * 4 * math.pi)                       # quick shallow panting
    tw = {5: -14, 6: 8}.get(i, 0)                           # sudden head twitch
    return P(lean=22 + 2 * s, head=-14 + tw, fh=6, bh=-10, fk=16 + 3 * s, bk=18 + 3 * s,
             fs=14, fe=24, wa=34, bs=18 + 3 * s, be=14, tail=i / n * 2, wing=0.72 + 0.06 * s,
             eye=1 if i in (5, 6) else 0, snarl=1 if i in (5, 6) else 0)


def anim_idle():
    return [(idle_pose(i), []) for i in range(8)]


def anim_prowl():
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((P(lean=27 + 3 * math.sin(2 * ph), head=-20, fh=22 * s, bh=-22 * s,
                      fk=14 + 22 * max(0, c), bk=14 + 22 * max(0, -c),
                      fs=-10 + 3 * s, fe=4, wa=-34, bs=34 * s + 14, be=18 - 10 * s,   # free claw paws like a foreleg
                      tail=i / 8 * 1.5, wing=0.58 + 0.1 * math.sin(2 * ph)),
                    [("spark",)] if i in (1, 5) else []))
    return out


def anim_bound():
    """gallop: pushes off the hind legs, reaches and pulls with the free claw"""
    out = []
    keys = [  # lean, fh, fk, bh, bk, bs, be, dy
        (44, 30, 20, -40, 30, 95, 10, 0),
        (48, 10, 60, -10, 70, 70, 30, -3),
        (52, -20, 30, 20, 40, 40, 50, -4),
        (46, -35, 20, 35, 20, 20, 60, 0),
        (40, 0, 70, 10, 75, 60, 40, -2),
        (42, 25, 40, -30, 40, 90, 20, -1),
    ]
    for i, (ln, fh, fk, bh, bk, bs, be, dy) in enumerate(keys):
        fx = [("dust", "b", 0)] if i in (0, 3) else ([("dust", "b", 1)] if i in (1, 4) else [])
        out.append((P(lean=ln, head=-34, fh=fh, fk=fk, bh=bh, bk=bk, bs=bs, be=be, dy=dy,
                      fs=-40, fe=36, wa=-74, tail=i / 6 * 2, eye=1, snarl=1, wing=0.28 + 0.1 * (i % 3)), fx))
    return out


def anim_pounce():
    """coil, leap, slam the blade down, hold the impact, settle back into the crouch"""
    rest = idle_pose(0)
    coil = P(lean=34, head=-26, fh=-6, fk=46, bh=-20, bk=48, fs=-30, fe=60, wa=-60, bs=40, be=20,
             wing=1.05, eye=1, snarl=1, x=39)
    leap = P(wback=1, lean=8, head=-8, fh=40, fk=70, bh=10, bk=60, fs=196, fe=16, wa=262, bs=60, be=20,
             dy=-5, wing=1.15, eye=1, snarl=1, x=43)
    apex = P(wback=1, lean=4, head=-4, fh=46, fk=80, bh=20, bk=70, fs=200, fe=12, wa=266, bs=70, be=20,
             dy=-6, wing=1.2, eye=1, snarl=1, x=45)
    slam = P(lean=34, head=-10, fh=30, fk=30, bh=-24, bk=20, fs=105, fe=-8, wa=112, bs=-10, be=20,
             wing=0.7, eye=1, snarl=1, x=45)
    impact = P(lean=44, head=-14, fh=36, fk=46, bh=-26, bk=40, fs=46, fe=-4, wa=22, bs=20, be=10,
               wing=0.5, eye=1, snarl=1, x=46)
    settle = P(lean=30, head=-16, fh=18, fk=26, bh=-14, bk=24, fs=24, fe=30, wa=40, bs=20, be=14,
               wing=0.66, x=43)
    return [(rest, []), (coil, []), (leap, []), (apex, []),
            (slam, [("smear", 262, 112, 230)]),
            (impact, [("smear", 150, 22, 120), ("spark",), ("dust", "f", 0), ("blood", 0)]),
            (impact, [("dust", "f", 1), ("blood", 1)]),
            (settle, []), (R.lerp(settle, rest, 0.5), []), (rest, [])]


def anim_shoot():
    out = []
    for i, (p, fx) in enumerate(R.anim_shoot()):
        p = dict(p, x=p["x"] - 3, lean=p["lean"] + 16, head=p["head"] - 10 + (8 if i in (6, 7) else 0),
                 fk=24, bk=26, fh=10, bh=-12, wing=0.95 if i == 4 else 0.68,
                 eye=1 if i in (4, 5) else 0, snarl=1 if i in (4, 5, 6) else 0, tail=i / 10)
        p.setdefault("wing", 0.7)
        out.append((p, fx))
    return out


def anim_hiss():
    rest = idle_pose(0)
    flinch = P(lean=6, head=-2, fh=14, fk=20, bh=-18, bk=24, fs=40, fe=20, wa=30, bs=-10, be=20, x=37, wing=0.4)
    mantle = P(lean=30, head=-34, fh=8, fk=30, bh=-12, bk=32, fs=20, fe=30, wa=36, bs=40, be=10, x=41,
               wing=0.9, eye=1, snarl=1)
    return [(flinch, [], True), (R.lerp(flinch, mantle, 0.5), []), (mantle, []), (mantle, []), (rest, [])]


def beast_down(p, i):
    """deep beast crouch instead of a human kneel"""
    t = min(1.0, max(0.0, (i - 2) / 4))
    return dict(p, wing=max(0.0, 0.72 - i * 0.09),
                fh=p["fh"] * (1 - t) + 30 * t, bh=p["bh"] * (1 - t) + 20 * t,
                fk=p["fk"] * (1 - t) + 52 * t, bk=p["bk"] * (1 - t) + 58 * t,
                wa=p["wa"] * (1 - t) + 42 * t, fs=p["fs"] * (1 - t) + 40 * t, fe=p["fe"] * (1 - t) + 30 * t)


def anim_down():
    return [(beast_down(p, i), fx) for i, (p, fx) in enumerate(R.anim_down())]


def anim_death():
    return [tuple([beast_down(it[0], i)] + list(it[1:])) for i, it in enumerate(R.anim_death())]


def anim_cast():
    """goetic spell: plants the blade, raises the free claw over a burning sigil, gathers, lunges and hurls"""
    rest = idle_pose(0)
    plant = dict(fs=30, fe=24, wa=12)                       # sword hand rests on the planted blade
    raise1 = P(**plant, lean=14, head=-24, fh=8, fk=20, bh=-12, bk=22, bs=110, be=40, wing=0.9, x=40)
    raise2 = P(**plant, lean=6, head=-30, fh=8, fk=22, bh=-12, bk=24, bs=146, be=24, wing=0.98, eye=1, snarl=1, x=40)
    hold = P(**plant, lean=4, head=-32, fh=8, fk=24, bh=-12, bk=26, bs=150, be=20, wing=1.0, eye=1, snarl=1, x=40)
    thrust = P(**plant, lean=30, head=-26, fh=24, fk=26, bh=-22, bk=22, bs=92, be=-4, wing=0.75, eye=1, snarl=1, x=42)
    after = P(**plant, lean=24, head=-22, fh=20, fk=24, bh=-18, bk=22, bs=80, be=10, wing=0.7, eye=1, x=41)
    seq = [
        (rest, [], 0.0),
        (R.lerp(rest, raise1, 0.6), [], 0.15),
        (raise1, [("orb", 1.2)], 0.35),
        (raise2, [("orb", 2.0), ("runes",)], 0.6),
        (hold, [("orb", 2.8), ("runes",)], 0.85),
        (dict(hold, lean=5, bs=152), [("orb", 3.4), ("runes",)], 1.0),
        (dict(hold, lean=3, bs=148), [("orb", 3.0), ("runes",)], 1.0),
        (thrust, [("bolt", 22), ("runes",)], 1.0),
        (thrust, [("bolt", 34)], 0.8),
        (after, [], 0.5),
        (R.lerp(after, rest, 0.5), [], 0.25),
        (rest, [], 0.0),
    ]
    return [(dict(p, sigil=s), fx) for p, fx, s in seq]


M.ANIMS[:] = [
    ("idle", anim_idle, 8, True, {}),
    ("move", anim_prowl, 9, True, {}),
    ("charge", anim_bound, 13, True, {}),
    ("shoot", anim_shoot, 10, False, {"fire": 4}),
    ("fight", anim_pounce, 11, False, {"hit": 5}),
    ("hit", anim_hiss, 10, False, {}),
    ("down", anim_down, 10, False, {}),
    ("death", anim_death, 10, False, {"gone": 12}),
    ("cast", anim_cast, 10, False, {"cast": 7}),
]

if __name__ == "__main__":
    s, a = M.build()
    print(s.size, {k: v["frames"] for k, v in a["animations"].items()})
