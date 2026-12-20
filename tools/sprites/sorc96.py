"""Sorcerer at 96 px, redesigned: four black feathered wings, flames licking off the shoulders and hands,
a bare horned skull for a face. Robes, iron halo and Goetic casting from sorcerer.py."""
import math
import kit as K
import sorcerer as S
import praetor as R
import praetor34 as T
import praetor32 as Q

UID, NAME, BASE = "sorcerer", "Sorcerer", 50
BONE, BONE_HI, BONE_SH = (206, 196, 170, 255), (236, 228, 206, 255), (132, 122, 100, 255)
FL1, FL2, FL3 = R.FL1, R.FL2, R.FL3


def wings(d, g, p, fi, side):
    base = min(0.85, p.get("wing", 0.55))
    # lower pair first (smaller, angled down), then the great upper pair
    for pair, (lo, span, size, u) in enumerate(((-8, 36, 0.75, 10), (38, 58, 1.0, 15))):
        e = math.radians(lo + span * base + (R.rnd(fi * 2 + (side > 0) + pair * 7, 9) - 0.5) * 6)
        A = T.norm((0.1 if side < 0 else -0.35, math.sin(e), side * math.cos(e) * (1.9 if side < 0 else 1.0)))
        root = g.body(-3.4 * T.BD, u, side * 2.6 * T.BW)
        W = T.v3add(root, T.v3mul(A, 17 * size))
        Dn = T.norm((-0.3, -1.0, side * 0.12))
        col = S.FEATHER if side > 0 else S.FEATHER_SH
        if pair == 0:
            col = S.FEATHER_SH if side > 0 else (14, 12, 16, 255)
        pts = [root, W]
        for k in range(7):
            ph = math.radians(18 + k * 15)
            dv = T.norm(tuple(A[i] * math.cos(ph) + Dn[i] * math.sin(ph) for i in range(3)))
            ln = (19 - abs(k - 2) * 1.6) * size
            pts += [T.v3add(W, T.v3mul(dv, ln)), T.v3add(W, T.v3mul(dv, ln * 0.78))]
        pts.append(T.v3add(root, (0, -9 * size, 0)))
        T.poly(d, g, pts, col)
        T.seg(d, g, root, W, 2.4 * size, S.FEATHER_HI if side > 0 else S.FEATHER)
        for k in range(2, len(pts) - 1, 2):
            T.line(d, g, [W, pts[k]], (12, 10, 14, 255))
        if side > 0:                                                      # embers caught in the feathers
            d.point(g.s(pts[5]), fill=FL1)


def flame(d, g, at3, h, fi, salt):
    """a small tongue of hellfire rising from a point"""
    x, y = g.s(at3)
    sway = (R.rnd(fi * 5 + salt, 33) - 0.5) * 2.4
    hh = h * (0.75 + 0.5 * R.rnd(fi * 3 + salt, 34))
    d.polygon([(x - 2.0, y), (x + sway, y - hh), (x + 2.0, y)], fill=FL1)
    d.polygon([(x - 1.0, y), (x + sway * 0.6, y - hh * 0.6), (x + 1.0, y)], fill=FL2)
    d.point((x, y - 1), fill=FL3)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    for k in range(9):                                                    # iron halo of spikes
        a = math.radians(-100 + k * 25)
        T.seg(d, g, hp(-3.6, 1.0 + 6.2 * math.cos(a), 6.2 * math.sin(a)), hp(-3.8, 1.0 + 9.6 * math.cos(a), 9.6 * math.sin(a)), 1.0,
              S.IRON_HI if k % 2 else S.IRON)
    horn = [(0.0, 3.2, 3.2), (-1.2, 6.0, 5.8), (-2.6, 8.6, 6.6), (-3.2, 11.4, 5.6), (-2.6, 13.4, 3.8)]
    for side, col in ((-1, BONE_SH), (1, BONE)):
        pts = [hp(f, u, z * side) for f, u, z in horn]
        if side > 0:
            # bare skull: cranium, cheekbones, empty sockets with burning pupils, fanged jaw
            R.disc(d, c, 4.8, BONE)
            d.arc([c[0] - 4.8, c[1] - 4.8, c[0] + 4.8, c[1] + 4.8], 190, 290, fill=BONE_HI)
            d.arc([c[0] - 4.8, c[1] - 4.8, c[0] + 4.8, c[1] + 4.8], 20, 120, fill=BONE_SH)
            T.poly(d, g, [hp(4.0, -1.4, -2.6), hp(4.0, -1.4, 2.6), hp(3.4, -6.6, 1.8), hp(3.4, -6.6, -1.8)], BONE)
            fp = lambda u, z: g.s(hp(4.6, u, z))
            for z in (-1.7, 1.7):
                R.disc(d, fp(1.0, z), 1.25, (16, 8, 10, 255))
                d.point(fp(1.0, z), fill=(255, 120, 40, 255) if not p.get("eye") else (255, 220, 120, 255))
            d.polygon([fp(-0.8, -0.5), fp(-0.8, 0.5), fp(-2.0, 0)], fill=(30, 18, 18, 255))      # nasal cavity
            d.line([fp(-4.0, -1.6), fp(-4.0, 1.6)], fill=(30, 18, 18, 255))
            for z in (-1.2, -0.4, 0.4, 1.2):
                d.point(fp(-3.6, z), fill=BONE_HI)
                d.point(fp(-4.4, z), fill=BONE_SH)
        for kk in range(4):
            T.seg(d, g, pts[kk], pts[kk + 1], (3.0, 2.6, 2.0, 1.4)[kk], col)
    S.R.disc(d, g.s(hp(4.2, 3.6, 0)), 0.9, (255, 120, 60, 255))           # the third eye, burning on the brow


def lower_arms(d, g, p, near):
    """APP-146 look brief (Court p.11): Sorcerers reshape their bodies for spellcraft, many with extra arms. A second, thinner pair
    grows from the ribs, held forward with open burning palms."""
    if p.get("lean", 0) > 45:
        return
    B = g.body
    fi = int(p.get("tail", 0) * 8)
    for side in ((1,) if near else (-1,)):
        sh = B(0.4, 10.0, side * 4.4 * T.BW)
        if near:                                                            # the near one hangs out to the side, palm burning
            el = B(-1.0, 4.0 + R.rnd(fi, 5) * 0.8, 10.0 * T.BW)
            hd = B(4.0, 0.5 + R.rnd(fi, 9) * 1.2, 12.0 * T.BW)
        else:                                                               # the far one is raised behind the shoulder
            el = B(1.0, 15.0, -10.0 * T.BW)
            hd = B(3.0, 22.0 + R.rnd(fi, 9) * 1.2, -11.0 * T.BW)
        col, hi = (S.SKIN, S.SKIN_HI) if near else (S.SKIN_SH, None)              # bare grey arms against the dark robe
        T.limb(d, g, sh, el, 2.6, col, hi)
        T.limb(d, g, el, hd, 1.9, S.SKIN if near else S.SKIN_SH, S.SKIN_HI if near else None)
        R.disc(d, g.s(el), 1.8, S.TRIM if near else S.ROBE_SH)
        for k in range(4):                                                # long splayed fingers
            d.point(g.s(T.v3add(hd, (1.4 + k * 0.2, 0.8 - k * 0.6, 0.9 - k * 0.6))), fill=S.SKIN_HI if near else S.SKIN_SH)
        flame(d, g, hd, 3.0 if near else 2.2, fi, 13 + side)


def torso(d, g, p):
    lower_arms(d, g, p, False)
    S.torso(d, g, p)
    lower_arms(d, g, p, True)
    fi = int(p.get("tail", 0) * 8)
    for zs, salt in ((1, 1), (-1, 2)):                                     # hellfire licking off the shoulders
        flame(d, g, g.body(0.5, 17.5, zs * 5.0 * T.BW), 5.5, fi, salt)


def arm(d, g, s, near):
    S.arm(d, g, s, near)
    fi = int(g.p.get("tail", 0) * 8) if hasattr(g, "p") else 0
    if near or s == "b":
        flame(d, g, g.J[s + "hand"], 4.0 if near else 3.0, fi, 7 if near else 9)


_solve = T.solve


def solve(p):
    g = _solve(p)
    g.p = p
    return g


T.solve = solve
T.wings, T.head, T.torso, T.arm = wings, head, torso, arm


def tagged(fn):
    """give each frame a phase so the flames flicker"""
    def f():
        out = []
        for i, it in enumerate(fn()):
            p = dict(it[0], tail=i / 8)
            out.append(tuple([p] + list(it[1:])))
        return out
    return f


LIB = {r: tagged(S.hover(fn)) for r, fn in K.UPRIGHT.items() if r not in ("down", "death")}
LIB.update(idle=tagged(S.hover(lambda: K.up_idle(hunch=4))), move=tagged(S.hover(lambda: K.up_move(lean=10, stride=6))),
           fly=tagged(S.fly), down=tagged(K.up_down), death=tagged(K.up_death))
BASE_ROWS = ["idle", "move", "fly", "charge", "cast", "hit", "down", "death"]
WEAPONS = [w for w in S.KIT]
DEFAULT = {"melee": "sword-axe", "ranged": None}
SCALE = {"ground_y": 90.0}
