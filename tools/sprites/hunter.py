"""Hunter of the Left-Hand Path (32 mm, INFILTRATOR, Bow of Lethe, Goetic: Left-Hand Path, Oracle Beast Cloak, Shadow Walker):
a lithe demon stalker under a beast-pelt cloak with a skull mask. Original design.
Kit: no 2-Handed Weapons and no Shields (kitBan)."""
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
T.BW, T.BD, T.LW, T.LOIN = 1.25, 1.1, 1.1, 8
K.LIMB.update(head=6.8)
SKIN, SKIN_HI, SKIN_SH = (96, 84, 104, 255), (134, 120, 140, 255), (56, 46, 64, 255)
FUR, FUR_HI, FUR_SH = (88, 74, 58, 255), (122, 104, 82, 255), (52, 42, 34, 255)
LEATHER, STRAP = (60, 40, 32, 255), (44, 30, 24, 255)
BONE, BONE_SH = Q.BONE, Q.BONE_SH
EYE = (120, 230, 190, 255)
T.FL, T.FL_HI, T.FL_SH = SKIN, SKIN_HI, SKIN_SH


def cloak(d, g, p, fi, side):
    if side > 0:
        return
    B = g.body
    sway = (R.rnd(fi, 41) - 0.5) * 2 + p["lean"] * 0.12
    pts = [B(-3.4 * T.BD, 18, -6 * T.BW), B(-3.4 * T.BD, 18, 6 * T.BW)]
    for k in range(7):
        z = 7.4 * T.BW - k * 2.47 * T.BW
        pts.append(B(-7 - sway - (k % 2) * 2, -9 + (k % 2) * 3.4, z))
    T.poly(d, g, pts, FUR_SH)
    T.line(d, g, [B(-3.4 * T.BD, 17, 5.6 * T.BW), B(-7 - sway, -9, 7 * T.BW)], FUR)
    # APP-146 (Court p.13, Oracle Beast Cloak): the pelt of an oracle beast, its eyes still open and watching (our choice)
    for k, (u, z) in enumerate(((10, 6.2), (4, 6.8), (-3, 7.0), (7, 3.4), (0, 4.0))):
        q = g.s(B(-5.2 - sway * (10 - u) / 20, u, z * T.BW))
        R.disc(d, q, 1.1, (24, 18, 16, 255))
        d.point((round(q[0]), round(q[1])), fill=EYE if k % 2 == 0 else (230, 200, 90, 255))
    # quiver across the back
    q0, q1 = B(-4.2 * T.BD, 4, -3), B(-4.6 * T.BD, 19, 3.5)
    T.seg(d, g, q0, q1, 3.0, LEATHER)
    for k in range(3):
        T.seg(d, g, T.v3add(q1, (0, 0, -1 + k)), T.v3add(q1, (0.6, 3.6, -1.4 + k * 1.2)), 0.9, (90, 200, 170, 255) if k == 1 else BONE_SH)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 2.6 * bd, 3.6 * bd, 3.4 * bw, 5.6 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], SKIN)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], SKIN_SH)
    ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
    T.line(d, g, [B(ff(16), 16, -W1 * 0.8), B(ff(3), 3, W0 * 0.8)], STRAP)   # baldric
    T.line(d, g, [B(ff(12), 12, -W0), B(ff(13), 13, 0), B(ff(12), 12, W0)], SKIN_SH)
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], SKIN_HI)
    # pelt mantle over the shoulders
    mant = [B(D1 + 0.4, 15, -W1), B(D1 + 0.4, 15, W1), B(-D1, 15, W1), B(-D1, 15, -W1)]
    T.poly(d, g, [B(D1 + 0.5, 19, -W1 * 0.8), B(D1 + 0.5, 19, W1 * 0.8), B(D1 + 0.5, 13, W1 * 1.05), B(D1 + 0.5, 12, 0), B(D1 + 0.5, 13, -W1 * 1.05)], FUR)
    T.line(d, g, [B(D1 + 0.5, 13, W1 * 1.05), B(D1 + 0.5, 12, 0), B(D1 + 0.5, 13, -W1 * 1.05)], FUR_HI)


def loin(d, g, p):
    B = g.body
    f0 = 2.8 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    T.poly(d, g, [B(f0, 1, -3 * T.BW), B(f0, 1, 3 * T.BW), B(f0 + sway, -8, 2.6 * T.BW), B(f0 + sway, -6, 0), B(f0 + sway, -8, -2.6 * T.BW)], LEATHER)
    T.line(d, g, [B(f0, 1, -3.2 * T.BW), B(f0, 1, 3.2 * T.BW)], STRAP)
    # APP-146 (Court p.13): augury trophies from its prey on the belt: a cord of finger bones and a wet bundle of innards
    if p.get("lean", 0) < 45:
        top = B(f0 + 0.2, 1.0, 3.6 * T.BW)
        for k in range(4):
            R.disc(d, g.s(T.v3add(top, (sway * 0.2 * k, -1.0 - k * 1.4, 0.2 * k))), 0.7, BONE if k % 2 else BONE_SH)
        sack = T.v3add(B(f0 + 0.2, 0.6, -2.4 * T.BW), (sway * 0.6, -3.0, 0))
        R.disc(d, g.s(sack), 1.9, (120, 36, 40, 255))
        R.disc(d, g.s(T.v3add(sack, (0.4, 0.6, 0.4))), 0.8, (176, 70, 66, 255))
        T.line(d, g, [T.v3add(sack, (0, -1.6, 0)), T.v3add(sack, (sway * 0.4 + 0.3, -4.0, 0))], (98, 24, 30, 255))


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    T.poly(d, g, [hp(-5, 6, -5), hp(-5, 6, 5), hp(-7, -4, 5.6), hp(-7, -4, -5.6)], FUR_SH)          # hood behind
    R.disc(d, c, 5.2, FUR)
    d.arc([c[0] - 5.2, c[1] - 5.2, c[0] + 5.2, c[1] + 5.2], 190, 290, fill=FUR_HI)
    # beast skull mask
    T.poly(d, g, [hp(3.4, 3.0, -3.0), hp(3.4, 3.0, 3.0), hp(6.6, -1.0, 2.0), hp(7.6, -3.4, 0.8), hp(7.6, -3.4, -0.8), hp(6.6, -1.0, -2.0)], BONE)
    T.line(d, g, [hp(3.4, 3.0, 3.0), hp(6.6, -1.0, 2.0)], (236, 228, 204, 255))
    for z in (-1.5, 1.5):
        R.disc(d, g.s(hp(5.2, 0.9, z)), 0.9, (20, 14, 16, 255))
        d.point(g.s(hp(5.4, 0.9, z)), fill=EYE)
    for side, col in ((-1, BONE_SH), (1, BONE)):                           # short forward horns on the mask
        T.seg(d, g, hp(3.0, 3.6, side * 2.6), hp(5.0, 7.0, side * 3.6), 1.4, col)
        T.seg(d, g, hp(5.0, 7.0, side * 3.6), hp(7.4, 7.6, side * 3.4), 1.0, col)
    for t in (6.4, 7.0):
        d.point(g.s(hp(t, -3.6, 0.6 if t > 6.6 else -0.6)), fill=BONE_SH)   # teeth


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 3.4, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    T.limb(d, g, el, hd, 3.0, LEATHER if near else STRAP, None)                 # bracer
    R.disc(d, g.s(hd), 1.7, SKIN_SH)
    if near:
        for k in range(3):
            d.point(g.s(T.v3add(hd, (1.6, -0.9 - k * 0.6, 0.8 - k * 0.8))), fill=BONE)


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm = cloak, K.NONE, torso, loin, head, arm
T.leg = G.leg


def shoot_bow():
    rest = PU.REST
    raise_ = PU.P(lean=16, head=-20, fh=8, fk=20, bh=-14, bk=22, grip="far", bs=60, be=10, wa=80, fs=50, fe=60)
    draw = PU.P(lean=12, head=-16, fh=12, fk=22, bh=-16, bk=24, grip="far", bs=86, be=0, wa=90, fs=64, fe=116, eye=1)
    loose = dict(draw, fs=40, fe=130, lean=10, muzzle=1)
    return [(rest, []), (raise_, []), (draw, []), (draw, []), (loose, []), (dict(draw, fs=30, fe=120), []), (raise_, []), (rest, [])]


def no_two_hands_no_shield(k, e, tags, cost):
    return e.get("hands") == 2 or "SHIELD" in tags


KIT = K.kit_for("hunter-left-hand-path", no_two_hands_no_shield)
ROWS = K.rows_for(KIT, extra=("cast",))
BEAST = {"idle": PU.anim_idle, "move": PU.anim_move, "charge": PU.anim_charge, "fight": PU.anim_fight1h,
         "shoot_pistol": PU.anim_shoot_pistol, "shoot_long": PU.anim_shoot_long, "throw": PU.anim_throw, "cast": PU.anim_cast, "hit": PU.anim_hit,
         "down": PU.anim_down, "death": PU.anim_death, "shoot_bow": shoot_bow}
if __name__ == "__main__":
    body, atlas = K.build("hunter-left-hand-path", ROWS, BEAST, KIT, {"melee": "sword-axe", "ranged": "bow-of-lethe"}, 32,
                          events={"shoot_bow": {"fire": 4}})
    print(body.size, list(atlas["animations"]), KIT)
