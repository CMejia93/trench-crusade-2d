"""Sorcerer (50 mm, FLYING, Burning Inferno + 3 Goetic Powers): a fallen, emaciated caster in long robes on black feathered wings.
Original design. Kit: no Ranged Weapons or Grenades (kitBan): melee weapons and gear only."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

K.LEGS = "upright"
T.BW, T.BD, T.LW, T.LOIN = 1.25, 1.1, 1.0, 0
K.LIMB.update(head=7.6, neck=19.5, upper=11, fore=10.5)
SKIN, SKIN_HI, SKIN_SH = (128, 122, 130, 255), (170, 164, 172, 255), (76, 70, 80, 255)
ROBE, ROBE_HI, ROBE_SH = (40, 28, 46, 255), (66, 48, 74, 255), (24, 16, 28, 255)
TRIM = (150, 34, 30, 255)
FEATHER, FEATHER_HI, FEATHER_SH = (30, 26, 34, 255), (70, 64, 78, 255), (18, 14, 20, 255)
IRON, IRON_HI = (62, 60, 66, 255), (130, 128, 136, 255)
HOVER = -4


def wing(d, g, p, fi, side):
    """one pair of great black feathered wings"""
    e = math.radians(18 + 64 * p.get("wing", 0.6) + (R.rnd(fi * 2 + (side > 0), 9) - 0.5) * 6)
    A = T.norm((0.1 if side < 0 else -0.35, math.sin(e), side * math.cos(e) * (1.9 if side < 0 else 1.0)))
    root = g.body(-3.4 * T.BD, 15, side * 2.6 * T.BW)
    W = T.v3add(root, T.v3mul(A, 17))
    Dn = T.norm((-0.3, -1.0, side * 0.12))
    col, hi = (FEATHER, FEATHER_HI) if side > 0 else (FEATHER_SH, FEATHER)
    pts = [root, W]
    for k in range(7):                                                    # primaries fan down from the wrist
        ph = math.radians(18 + k * 15)
        dv = T.norm(tuple(A[i] * math.cos(ph) + Dn[i] * math.sin(ph) for i in range(3)))
        ln = 19 - abs(k - 2) * 1.6
        pts.append(T.v3add(W, T.v3mul(dv, ln)))
        pts.append(T.v3add(W, T.v3mul(dv, ln * 0.78)))
    pts.append(T.v3add(root, (0, -9, 0)))
    T.poly(d, g, pts, col)
    T.seg(d, g, root, W, 2.4, hi)
    for k in range(2, len(pts) - 1, 2):
        T.line(d, g, [W, pts[k]], FEATHER_SH if side > 0 else (12, 10, 14, 255))


def wings(d, g, p, fi, side):
    wing(d, g, p, fi, side)


def robe(d, g, p):
    """long robe from the chest to just above the ground; the legs are hidden inside"""
    B = g.body
    top = [g.s(B(3.2 * T.BD, 6, -4.4 * T.BW)), g.s(B(3.2 * T.BD, 6, 4.4 * T.BW))]
    back = g.s(B(-3.4 * T.BD, 6, 0))
    hipx = g.s(g.J["hip"])[0]
    ground = min(R.GROUND - 1.5, g.s(g.J["hip"])[1] + 22)          # hangs to the ground, rises with the body in flight
    sway = (p["fh"] + p["bh"]) * 0.06 - p["lean"] * 0.08
    hem = []
    for k in range(9):
        t = k / 8
        x = hipx - 12 * T.BW + 24 * T.BW * t + sway * 4
        y = ground - (2.2 if k % 2 else 0) - abs(t - 0.5) * 3
        hem.append((x, y))
    d.polygon([top[1], top[0], back] + hem[::-1] if False else [back, top[0], top[1]] + hem[::-1], fill=ROBE)
    d.line([top[1], hem[-1]], fill=ROBE_HI)
    d.line(hem, fill=TRIM)
    d.line([g.s(B(3.4 * T.BD, 6, 0)), (hipx + sway * 4 + 1, ground - 1)], fill=ROBE_SH)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 2.8 * bd, 3.6 * bd, 3.6 * bw, 5.6 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], ROBE)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], ROBE_SH)
    T.line(d, g, [B(D1 + 0.2, 17, -1.6), B(D0 + 0.2, 4, -0.6)], TRIM)      # stole
    T.line(d, g, [B(D1 + 0.2, 17, 1.6), B(D0 + 0.2, 4, 0.6)], TRIM)
    T.poly(d, g, [B(D1, 17, -W1), B(D1, 17, W1), B(-D1, 20, W1 * 0.9), B(-D1, 20, -W1 * 0.9)], ROBE_HI)   # high collar
    robe(d, g, p)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    for k in range(9):                                                     # iron halo of spikes behind the head
        a = math.radians(-100 + k * 25)
        base = hp(-3.6, 1.0 + 6.4 * math.sin(a + math.pi / 2) * 0.0, 0)
        tip = hp(-3.8, 1.0 + 9.6 * math.cos(a), 9.6 * math.sin(a))
        T.seg(d, g, hp(-3.6, 1.0 + 6.2 * math.cos(a), 6.2 * math.sin(a)), tip, 1.0, IRON_HI if k % 2 else IRON)
    skull = [hp(5.4, 0, 0), hp(4.6, 4.4, 0), hp(1.4, 6.4, 0), hp(-2.6, 5.2, 0), hp(-4.2, 0.6, 0), hp(-2.4, -6.4, 0), hp(1.6, -8.0, 0), hp(4.0, -5.0, 0)]
    R.disc(d, c, 4.6, SKIN)
    T.poly(d, g, [hp(4.0, -2, -2.4), hp(4.0, -2, 2.4), hp(2.6, -8.2, 1.2), hp(2.6, -8.2, -1.2)], SKIN)   # long chin
    d.arc([c[0] - 4.6, c[1] - 4.6, c[0] + 4.6, c[1] + 4.6], 190, 290, fill=SKIN_HI)
    fp = lambda u, z: g.s(hp(4.4, u, z))
    d.line([fp(1.0, -3.0), fp(1.0, 3.0)], fill=(196, 186, 160, 255), width=2)   # bandage over the eyes
    d.point(fp(1.0, 0.8), fill=(120, 20, 20, 255))
    R.disc(d, fp(3.4, 0), 0.9, (255, 120, 60, 255))                          # third eye
    d.line([fp(-3.4, -1.0), fp(-3.6, 1.0)], fill=(40, 20, 26, 255))
    T.line(d, g, [hp(4.0, -5.0, 0), hp(2.8, -7.8, 0)], SKIN_SH)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 4.0, ROBE if near else ROBE_SH, ROBE_HI if near else None)       # sleeve
    T.limb(d, g, el, hd, 2.4, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    R.disc(d, g.s(el), 2.4, TRIM if near else ROBE_SH)
    R.disc(d, g.s(hd), 1.5, SKIN_SH)
    if near:
        for k in range(3):                                                # long fingers
            d.point(g.s(T.v3add(hd, (1.8, -0.8 - k * 0.6, 0.8 - k * 0.8))), fill=SKIN_HI)


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = wings, K.NONE, torso, K.NONE, head, arm, K.NONE


def hover(lib_fn, dy=HOVER):
    def f():
        out = []
        for i, it in enumerate(lib_fn()):
            p = dict(it[0])
            p["dy"] = p.get("dy", 0) + dy + (1 if (i // 2) % 2 else 0)
            p.setdefault("wing", 0.55)
            out.append(tuple([p] + list(it[1:])))
        return out
    return f


def fly():
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        out.append((K.UP(lean=24, head=-18, dy=-5 + round(1.5 * math.sin(ph)), fh=10, fk=20, bh=-6, bk=20,
                         fs=30, fe=40, wa=50, bs=20, be=40, wing=0.55 + 0.6 * math.cos(ph)), []))
    return out


def no_ranged(k, e, tags, cost):
    return e.get("kind") == "RANGED"


KIT = K.kit_for("sorcerer", no_ranged)
ROWS = K.rows_for(KIT, extra=("fly", "cast"))
if __name__ == "__main__":
    lib = {r: hover(fn) for r, fn in K.UPRIGHT.items() if r not in ("down", "death")}
    lib.update(idle=hover(lambda: K.up_idle(hunch=4)), move=hover(lambda: K.up_move(lean=10, stride=6)), fly=fly,
               down=K.up_down, death=K.up_death)
    body, atlas = K.build("sorcerer", ROWS, lib, KIT, {"melee": "sword-axe", "ranged": None}, 50)
    print(body.size, list(atlas["animations"]), KIT)
