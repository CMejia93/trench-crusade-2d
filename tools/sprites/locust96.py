"""Pit Locust at 96 px, redesigned: iron armour plates over the carapace, scythe blades on the forelegs,
a bristling mane of hair and its burning Crown of Hellfire (body and motion from pit_locust.py)."""
import math
import kit as K
import pit_locust as PL
import praetor as R
import praetor34 as T
import praetor32 as Q

UID, NAME, BASE = "pit-locust", "Pit Locust", 30
IRON, IRON_HI, IRON_SH = (58, 56, 62, 255), (128, 126, 136, 255), (28, 26, 32, 255)
RUST = (112, 54, 30, 255)
HAIR, HAIR_HI = (70, 20, 18, 255), (120, 40, 30, 255)
BLADE, BLADE_HI = (170, 164, 150, 255), (226, 222, 210, 255)
FACE, FACE_HI, FACE_SH = (176, 150, 132, 255), (214, 190, 168, 255), (110, 84, 74, 255)


def torso(d, g, p):
    PL.torso(d, g, p)
    B, bw, bd = g.body, T.BW, T.BD
    for k, u in enumerate((2.5, 6.5, 10.5)):                                 # riveted iron plates over the back
        q = [B(-3.2 * bd, u - 1.6, 4.6 * bw), B(3.2 * bd, u - 1.6, 4.6 * bw), B(3.6 * bd, u + 1.8, 4.9 * bw), B(-3.6 * bd, u + 1.8, 4.9 * bw)]
        T.poly(d, g, q, IRON)
        T.line(d, g, [q[3], q[2]], IRON_HI)
        d.point(g.s(B(0, u, 5.0 * bw)), fill=RUST)
        for zs in (-1, 1):                                                   # spikes along the plates
            T.seg(d, g, B(-0.5, u + 1.6, zs * 3.6 * bw), B(-1.4, u + 4.4, zs * 4.4 * bw), 1.1, IRON_HI if zs > 0 else IRON)
    T.poly(d, g, [B(3.6 * bd, 13, -4.4 * bw), B(3.6 * bd, 13, 4.4 * bw), B(3.6 * bd, 9, 4.2 * bw), B(3.6 * bd, 9, -4.2 * bw)], IRON_SH)   # gorget


def head(d, g, p):
    hp = g.head_pt
    fi = int(p.get("tail", 0) * 8)
    for k in range(7):                                                       # mane of bristling hair down the neck
        t = k / 6
        base = hp(-2.4 - t * 4, 3.0 - t * 5, (t - 0.5) * 3)
        tip = T.v3add(base, (-3.4 - (R.rnd(k + fi, 3) * 1.6), 2.2 + R.rnd(k, 4) * 2.4, (t - 0.5) * 3))
        T.seg(d, g, base, tip, 1.4, HAIR if k % 2 else HAIR_HI)
    PL.head(d, g, p)
    # APP-146 look brief (Court p.14): a twisted face resembling a human's, set in the insect's head
    fp = lambda u, z: g.s(hp(4.0, u, z))
    T.poly(d, g, [hp(3.4, 2.8, -2.6), hp(3.4, 2.8, 2.6), hp(4.2, -0.6, 2.8), hp(3.8, -3.4, 1.6), hp(3.6, -4.0, 0), hp(3.8, -3.4, -1.6), hp(4.2, -0.6, -2.8)], FACE)
    T.line(d, g, [hp(3.4, 2.8, 2.6), hp(4.2, -0.6, 2.8), hp(3.8, -3.4, 1.6)], FACE_HI)
    for z in (-1.3, 1.3):                                                    # human eyes, too wide apart, red-rimmed
        R.disc(d, fp(1.0, z * 1.1), 0.9, (230, 220, 196, 255))
        d.point(fp(1.0, z * 1.1), fill=(30, 10, 10, 255))
    T.line(d, g, [hp(4.4, 0.6, 0), hp(4.6, -0.8, 0.2)], FACE_SH)            # the nose
    T.line(d, g, [hp(4.2, -2.0, -1.4), hp(4.3, -2.4, 0), hp(4.2, -2.0, 1.4)], (60, 20, 20, 255))   # a pained, open mouth
    for z in (-0.8, 0.0, 0.8):
        d.point(fp(-2.2, z), fill=(230, 220, 196, 255))
    T.poly(d, g, [hp(-1, 4.6, -3.6), hp(-1, 4.6, 3.6), hp(2.6, 3.4, 3.2), hp(2.6, 3.4, -3.2)], IRON)   # helm plate over the brow
    T.line(d, g, [hp(-1, 4.6, 3.6), hp(2.6, 3.4, 3.2)], IRON_HI)


def foreleg(d, g, s, near):
    PL.foreleg(d, g, s, near)
    el, hd = g.J[s + "el"], g.J[s + "hand"]
    up = T.sag(g.p.get(s + "s", 0) + g.p.get(s + "e", 0) + 150) if hasattr(g, "p") else (0, 1, 0)
    tip = T.v3add(el, T.v3mul(T.norm(T.v3add(T.v3mul(T.sag(g.p[s + "s"] + g.p[s + "e"]), 1.0), (0.9, 0.6, 0))), 13))
    mid = T.v3add(el, T.v3mul(T.v3add(tip, T.v3mul(el, -1)), 0.55), (0, 1.8, 0))
    T.poly(d, g, [el, mid, tip, T.v3add(mid, (0, -1.2, 0))], BLADE if near else (120, 114, 104, 255))   # scythe blade
    if near:
        T.line(d, g, [el, mid, tip], BLADE_HI)


_solve = T.solve


def solve(p):
    g = _solve(p)
    g.p = p
    return g


T.solve = solve
T.torso, T.head, T.arm = torso, head, foreleg


def tagged(fn):
    def f():
        return [tuple([dict(it[0], tail=i / 8)] + list(it[1:])) for i, it in enumerate(fn())]
    return f


LIB = {k: tagged(v) for k, v in PL.LIB.items()}
BASE_ROWS = ["idle", "move", "fly", "charge", "sting", "hit", "down", "death"]
WEAPONS = []
DEFAULT = {"melee": None, "ranged": None, "gear": ["crown-of-hellfire"]}
EVENTS = {"sting": {"hit": 3}}
SCALE = {"anchor_x": 46.0, "zoom": 2.1}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
