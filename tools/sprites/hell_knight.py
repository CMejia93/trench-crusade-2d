"""Hell Knight (40 mm, STRONG, Infernal Iron Armour, Hellblade, Blood Magic): an armoured demon knight. Original design.
Kit: any Court Battlekit except other armour (kitBan); Tormentor Chain and Iron Maiden Flail are Hell Knight items."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

K.LEGS = "upright"
T.BW, T.BD, T.LW, T.LOIN = 1.9, 1.5, 1.6, 12
K.LIMB.update(head=8.2, neck=19.5)
HS = 1.1
IRON, IRON_HI, IRON_SH, IRON_MID = (62, 60, 70, 255), (150, 148, 160, 255), (22, 20, 26, 255), (44, 42, 50, 255)
T.IRON, T.IRON_HI, T.IRON_SH, T.IRON_MID = IRON, IRON_HI, IRON_SH, IRON_MID
SEAM, SEAM_HI = (196, 64, 20, 255), (255, 150, 60, 255)
CLOTH, CLOTH_HI, CLOTH_SH = (128, 26, 28, 255), (176, 52, 44, 255), (70, 14, 18, 255)
T.CLOTH, T.CLOTH_HI = CLOTH, CLOTH_HI
HORN, HORN_SH = (206, 194, 168, 255), (130, 120, 100, 255)


def cape(d, g, p, fi, side):
    if side > 0:
        return
    B = g.body
    sway = (R.rnd(fi, 41) - 0.5) * 2 + p.get("lean", 0) * 0.1
    pts = [B(-3.6 * T.BD, 17, -6 * T.BW), B(-3.6 * T.BD, 17, 6 * T.BW), B(-6 - sway, -8, 7 * T.BW)]
    for k in range(5):
        z = 7 * T.BW - k * 3.5 * T.BW
        pts.append(B(-6 - sway - (k % 2) * 1.5, -11 + (k % 2) * 3, z))
    pts.append(B(-6 - sway, -8, -7 * T.BW))
    T.poly(d, g, pts, CLOTH_SH)
    T.line(d, g, [B(-3.6 * T.BD, 16, 5.5 * T.BW), B(-6 - sway, -8, 6.5 * T.BW)], CLOTH)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.2 * bd, 4.8 * bd, 3.4 * bw, 7.4 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], IRON)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], IRON_MID)
    T.poly(d, g, [B(D1, 17, W1), B(D1, 17, -W1), B(-D1, 17, -W1), B(-D1, 17, W1)], IRON_SH)
    ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
    for u in (5, 9, 13):                                                # plate bands with infernal seams
        T.line(d, g, [B(ff(u), u, -W0 - u * 0.1), B(ff(u), u, W0 + u * 0.1)], SEAM)
        T.line(d, g, [B(ff(u), u + 0.9, -W0), B(ff(u), u + 0.9, W0)], IRON_HI)
    T.line(d, g, [B(ff(9), 9, 0), B(ff(16), 16, 0)], SEAM_HI)          # sternum glow
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], IRON_HI)
    for u, z in ((3, 3), (7, -3.5), (11, 3.8), (15, -2)):                # rivets
        d.point(g.s(B(ff(u), u, z * bw / 1.7)), fill=IRON_HI)
    for k in range(5):                                                  # chain across the chest
        t = k / 4
        d.point(g.s(B(ff(6 + 8 * t), 6 + 8 * t, (-W0 + 2 * W0 * t) * 0.9)), fill=IRON_HI if k % 2 else (70, 68, 74, 255))
    ring = [B(math.cos(a) * 3.8 * bd, 18.2, math.sin(a) * 5 * bw) for a in [k * math.pi / 4 for k in range(8)]]
    T.poly(d, g, ring, IRON)


def tabard(d, g, p):
    B = g.body
    f0 = 3.8 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    T.poly(d, g, [B(f0, 1, -3.4 * T.BW), B(f0, 1, 3.4 * T.BW), B(f0 + sway, -13, 3.8 * T.BW), B(f0 + sway, -11, 0), B(f0 + sway, -13, -3.8 * T.BW)], CLOTH)
    T.line(d, g, [B(f0, 1, 3.4 * T.BW), B(f0 + sway, -13, 3.8 * T.BW)], CLOTH_HI)
    T.line(d, g, [B(f0 + 0.2, -3, -1.2), B(f0 + 0.2, -7, 1.2)], SEAM)     # burnt sigil
    T.line(d, g, [B(f0 + 0.2, -3, 1.2), B(f0 + 0.2, -7, -1.2)], SEAM)
    W = 4.8 * T.BW
    T.poly(d, g, [B(f0, 2, -W), B(f0, 2, W), B(f0, 0, W), B(f0, 0, -W)], (70, 52, 36, 255))   # belt


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = lambda f, u, z: g.head_pt(f * HS, u * HS, z * HS)
    path = [(0.0, 3.0, 3.6), (-0.6, 4.6, 7.0), (-1.0, 7.4, 9.6), (-0.4, 11.0, 10.4), (0.8, 13.6, 9.0)]
    wd = [3.4, 3.0, 2.5, 1.9]
    for side, col in ((-1, HORN_SH), (1, HORN)):                       # one pair of great swept horns
        if side > 0:
            R.disc(d, c, 5.8 * HS, IRON)
            r = 5.8 * HS
            d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 190, 290, fill=IRON_HI)
            d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 20, 110, fill=IRON_SH)
            fp = lambda u, z: g.s(hp(5.4, u, z))
            d.line([fp(1.0, -3.0), fp(1.0, 3.0)], fill=SEAM_HI, width=2)     # burning eye slit
            d.line([fp(1.0, 0), fp(-3.4, 0)], fill=SEAM, width=2)
            for u in (-1.8, -3.2):
                for z in (-2.4, 2.4):
                    d.point(fp(u, z), fill=IRON_SH)
            T.line(d, g, [hp(4.0, 4.6, -3.4), hp(4.6, 4.0, 3.6)], IRON_HI)
        pts = [hp(f, u, z * side) for f, u, z in path]
        for k in range(4):
            T.seg(d, g, pts[k], pts[k + 1], wd[k] * HS, col)
        if side > 0:
            d.point(g.s(pts[2]), fill=(240, 232, 210, 255))


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 4.2 * lw, IRON if near else IRON_SH, IRON_HI if near else None)
    T.limb(d, g, el, hd, 3.8 * lw, IRON_MID if near else IRON_SH, IRON_HI if near else None)
    R.disc(d, g.s(el), 1.9 * lw, IRON_SH)
    R.disc(d, g.s(hd), 2.0 * lw, IRON_SH)
    c = g.s(sh)
    pr = (5.0 if near else 4.2) * lw
    R.disc(d, c, pr, IRON if near else IRON_MID)
    if near:
        d.arc([c[0] - pr, c[1] - pr, c[0] + pr, c[1] + pr], 180, 300, fill=IRON_HI)
        for k in range(3):                                             # pauldron spikes
            T.seg(d, g, T.v3add(sh, (-1 + k, 1.5, 1.5)), T.v3add(sh, (-1.6 + k * 1.2, 5.2 - k * 0.6, 2.2)), 1.2, HORN)
        T.line(d, g, [el, T.v3add(el, T.v3mul(T.sag(0), 0))], SEAM)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 5.2 * lw, IRON if near else IRON_SH, IRON_HI if near else None)
    T.limb(d, g, kn, an, 4.6 * lw, IRON_MID if near else IRON_SH, IRON_HI if near else None)
    R.disc(d, g.s(kn), 2.5 * lw, IRON_HI if near else IRON)
    toe = T.v3add(an, (4.6, 0, 0))
    T.seg(d, g, T.v3add(an, (-1.6, 0.4, 0)), toe, 3.2 * lw, IRON_SH)
    if near:
        T.seg(d, g, kn, T.v3add(kn, (2.6, 1.4, 0.4)), 1.3, HORN)
        T.line(d, g, [kn, T.v3add(kn, (0, -3, 0.8))], SEAM)


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = cape, K.NONE, torso, tabard, head, arm, leg


def no_armour(k, e, tags, cost):
    return "ARMOUR" in tags


KIT = K.kit_for("hell-knight", no_armour)
ROWS = K.rows_for(KIT, extra=("cast",))
if __name__ == "__main__":
    lib = dict(K.UPRIGHT, idle=lambda: K.up_idle(hunch=2), move=lambda: K.up_move(lean=6, stride=20))
    body, atlas = K.build("hell-knight", ROWS, lib, KIT, {"melee": "hellblade", "ranged": None}, 40)
    print(body.size, list(atlas["animations"]), len(KIT), "items")
