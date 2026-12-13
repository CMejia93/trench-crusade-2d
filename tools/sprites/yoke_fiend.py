"""Yoke Fiend (32 mm): a hunched demon brute bound under a wooden yoke. Original design.
Kit: Court Battlekit, one Ranged Weapon costing 30 or less (kitBan/validate); Jaws of Iron, Shovel Kit and the Restraining Muzzle are theirs."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G
import praetor_unit as PU

K.LEGS = "beast"
T.BW, T.BD, T.LW, T.LOIN = 2.2, 1.6, 1.9, 8
K.LIMB.update(head=5.2, neck=17.5)
HIDE, HIDE_HI, HIDE_SH = (126, 60, 46, 255), (178, 98, 70, 255), (70, 32, 26, 255)
WOOD, WOOD_HI = (128, 90, 54, 255), (172, 128, 80, 255)
IRON, IRON_HI = (52, 50, 56, 255), (118, 116, 124, 255)
BONE = Q.BONE
T.FL, T.FL_HI, T.FL_SH = HIDE, HIDE_HI, HIDE_SH


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.6 * bd, 5.0 * bd, 3.6 * bw, 7.0 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], HIDE)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], HIDE_SH)
    T.poly(d, g, [B(D0 + 0.2, 1, -W0 * 0.7), B(D0 + 0.2, 1, W0 * 0.7), B(D1 * 0.9, 10, W0 * 0.9), B(D1 * 0.9, 10, -W0 * 0.9)], (150, 96, 72, 255))   # pale scarred belly
    T.poly(d, g, [B(D1, 17, W1), B(D1, 17, -W1), B(-D1, 18.5, -W1), B(-D1, 18.5, W1)], HIDE)   # hunched shoulders
    ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
    T.line(d, g, [B(ff(12), 12, -W0), B(ff(13.5), 13.5, 0), B(ff(12), 12, W0)], (88, 40, 32, 255))   # pectorals
    T.line(d, g, [B(ff(4), 4, 0), B(ff(10), 10, 0)], (88, 40, 32, 255))
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], HIDE_HI)
    for u, z in ((6, 2.6), (9, -3.2), (14, 4.2)):
        d.point(g.s(B(ff(u), u, z * bw / 2.2)), fill=(70, 30, 26, 255))
    # the yoke: a heavy beam across the shoulders behind the neck, iron rings at both ends
    a, b = B(-2.4, 23.5, -11 * bw), B(-2.4, 23.5, 11 * bw)
    T.seg(d, g, a, b, 5.0, WOOD)
    T.line(d, g, [T.v3add(a, (0, 1.4, 0)), T.v3add(b, (0, 1.4, 0))], WOOD_HI)
    for end in (a, b):
        R.disc(d, g.s(end), 2.4, IRON)
        R.disc(d, g.s(end), 1.0, (20, 14, 16, 255))
        for k in range(4):
            d.point(g.s(T.v3add(end, (0.2 * k, -2.2 - k * 1.5, 0))), fill=IRON_HI if k % 2 else IRON)
    T.seg(d, g, B(-2.4, 19.5, -2), B(-1.8, 15, -1.8), 1.6, IRON)       # strap down the back


def loin(d, g, p):
    B = g.body
    f0 = 3.8 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    T.poly(d, g, [B(f0, 1, -3.4 * T.BW), B(f0, 1, 3.4 * T.BW), B(f0 + sway, -7, 3.0 * T.BW), B(f0 + sway, -9, 0), B(f0 + sway, -7, -3.0 * T.BW)], (58, 40, 30, 255))
    T.line(d, g, [B(f0, 1, -3.6 * T.BW), B(f0, 1, 3.6 * T.BW)], IRON)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    for side, col in ((-1, Q.BONE_SH), (1, BONE)):                     # stub horns
        T.seg(d, g, hp(0, 3.4, side * 2.6), hp(-1, 5.6, side * 4.2), 1.8, col)
    R.disc(d, c, 4.4, HIDE)
    d.arc([c[0] - 4.4, c[1] - 4.4, c[0] + 4.4, c[1] + 4.4], 190, 290, fill=HIDE_HI)
    fp = lambda u, z: g.s(hp(4.0, u, z))
    d.line([fp(1.6, -2.6), fp(1.6, 2.6)], fill=HIDE_SH, width=2)       # heavy brow
    for z in (-1.4, 1.4):
        d.point(fp(0.6, z), fill=(255, 200, 60, 255))
    T.poly(d, g, [hp(4.2, -1.2, -2.6), hp(4.2, -1.2, 2.6), hp(3.6, -4.2, 2.2), hp(3.6, -4.2, -2.2)], HIDE_SH)   # jaw
    for z in (-1.9, 1.9):                                              # tusks
        T.seg(d, g, hp(4.4, -3.0, z), hp(5.2, -0.6, z * 1.2), 1.2, BONE)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 4.4 * lw, HIDE if near else HIDE_SH, HIDE_HI if near else None)
    T.limb(d, g, el, hd, 4.0 * lw, HIDE if near else HIDE_SH, HIDE_HI if near else None)
    mid = tuple((el[i] * 0.4 + hd[i] * 0.6) for i in range(3))
    T.seg(d, g, mid, T.v3add(mid, T.v3mul(T.sag(0), 0.01)), 4.4 * lw, IRON if near else (36, 34, 40, 255))   # iron bracer
    R.disc(d, g.s(hd), 2.4 * lw, HIDE_SH)
    if near:
        for k in range(3):
            d.point(g.s(T.v3add(hd, (1.8, -1.2 - k * 0.6, 1 - k))), fill=BONE)


def head_and_yoke(d, g, p):
    B, bw = g.body, T.BW
    a, b = B(-2.4, 23.5, -11 * bw), B(-2.4, 23.5, 11 * bw)
    T.seg(d, g, a, b, 5.0, WOOD)
    T.line(d, g, [T.v3add(a, (0, 1.8, 0)), T.v3add(b, (0, 1.8, 0))], WOOD_HI)
    for end in (a, b):
        R.disc(d, g.s(end), 2.6, IRON)
        R.disc(d, g.s(end), 1.1, (20, 14, 16, 255))
        for k in range(4):
            d.point(g.s(T.v3add(end, (0.2 * k, -2.4 - k * 1.5, 0))), fill=IRON_HI if k % 2 else IRON)
    head(d, g, p)


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm = K.NONE, K.NONE, torso, loin, head_and_yoke, arm
T.leg = G.leg


def one_cheap_gun(k, e, tags, cost):
    return e.get("kind") == "RANGED" and "GRENADE" not in tags and cost > 30


KIT = K.kit_for("yoke-fiend", one_cheap_gun)
ROWS = K.rows_for(KIT)
BEAST = {"idle": PU.anim_idle, "move": PU.anim_move, "charge": PU.anim_charge, "fight": PU.anim_fight1h, "fight2h": PU.anim_fight2h,
         "shoot_pistol": PU.anim_shoot_pistol, "shoot_long": PU.anim_shoot_long, "shoot_heavy": PU.anim_shoot_heavy,
         "throw": PU.anim_throw, "hit": PU.anim_hit, "down": PU.anim_down, "death": PU.anim_death}
if __name__ == "__main__":
    body, atlas = K.build("yoke-fiend", ROWS, BEAST, KIT, {"melee": "trench-club", "ranged": None}, 32,
                          events={"fight2h": {"hit": 5}})
    print(body.size, list(atlas["animations"]), KIT)
