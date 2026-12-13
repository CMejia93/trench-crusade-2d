"""Desecrated Saint (60 mm, FEAR, STRONG, TOUGH, Armour 3, IGNORE OFF-HAND): a towering four-armed defiled saint. Original design.
Kit: its arms carry Melee Weapons and no other Battlekit (Loadout); one hand may take a Tormentor Chain (B9).
Four weapon sockets: main and off (lower hands), arm3 and arm4 (upper hands)."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

K.LEGS = "upright"
T.BW, T.BD, T.LW = 1.6, 1.3, 1.25
K.LIMB.update(head=6.6, neck=19.5, torso=16.5, upper=10, fore=9.5, thigh=12.5, shin=12.5)
MARBLE, MARBLE_HI, MARBLE_SH = (196, 188, 176, 255), (232, 226, 214, 255), (128, 120, 112, 255)
VEST, VEST_HI, VEST_SH = (54, 20, 24, 255), (88, 34, 36, 255), (30, 10, 14, 255)
GOLD, GOLD_HI, GOLD_SH = (170, 130, 50, 255), (224, 186, 96, 255), (104, 76, 30, 255)
RUSTN = (112, 56, 30, 255)
CRACK = (70, 58, 54, 255)
BLOODC = G.BLOOD

_solve = K.solve


def solve(p):
    g = _solve(p)
    g.p = p
    J = g.J
    for s, z in (("f2", 1), ("b2", -1)):
        sh = g.body(0, K.LIMB["torso"] + 2.5, z * (5.5 * T.BW + 2.6))
        el = T.v3add(sh, T.v3mul(T.sag(p.get(s + "s", 130)), K.LIMB["upper"]), (0, 0, z * 1.5))
        hd = T.v3add(el, T.v3mul(T.sag(p.get(s + "s", 130) + p.get(s + "e", 30)), K.LIMB["fore"]))
        J[s + "sh"], J[s + "el"], J[s + "hand"] = sh, el, hd
    return g


T.solve = solve


def upper_arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 3.4 * T.LW, MARBLE if near else MARBLE_SH, MARBLE_HI if near else None)
    T.limb(d, g, el, hd, 3.0 * T.LW, MARBLE if near else MARBLE_SH, None)
    R.disc(d, g.s(hd), 1.8 * T.LW, MARBLE_SH)
    if near:
        T.line(d, g, [sh, T.v3add(sh, T.v3mul(T.sag(g.p.get("f2s", 130)), 5))], CRACK)


def back_parts(d, g, p, fi, side):
    if side < 0:
        upper_arm(d, g, "b2", False)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 2.8 * bd, 3.8 * bd, 3.4 * bw, 6.4 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 18, W1), B(D1, 18, W1)], MARBLE)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 18, W1), B(D1, 18, -W1)], MARBLE_SH)
    ff = lambda u: D0 + (D1 - D0) * u / 18 + 0.3
    for u in (9, 11, 13):                                                   # starved ribs
        T.line(d, g, [B(ff(u), u, -W0), B(ff(u), u - 0.6, W0)], CRACK)
    T.line(d, g, [B(ff(16), 16, 3), B(ff(12), 12, 1), B(ff(7), 7, 3.4)], CRACK)   # cracks in the marble flesh
    T.line(d, g, [B(ff(14), 14, -2), B(ff(10), 10, -3.6)], BLOODC)
    # torn vestment over one shoulder and the hips
    T.poly(d, g, [B(ff(18), 18, -W1 * 0.6), B(ff(18), 18, 0), B(ff(4), 4, W0), B(ff(4), 4, W0 * 0.2)], VEST)
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 17.5, W1)], MARBLE_HI)


def robe(d, g, p):
    B = g.body
    f0 = 3.0 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.06
    pts = [B(f0, 4, -4.4 * T.BW), B(f0, 4, 4.4 * T.BW)]
    for k in range(7):
        z = 5.4 * T.BW - k * 1.8 * T.BW
        pts.append(B(f0 + sway, -16 + (k % 2) * 3, z))
    T.poly(d, g, pts, VEST)
    T.line(d, g, [B(f0, 4, 4.4 * T.BW), B(f0 + sway, -16, 5.4 * T.BW)], VEST_HI)
    T.line(d, g, [B(f0, 4, -4.4 * T.BW), B(f0, 4, 4.4 * T.BW)], GOLD_SH)
    for k in range(3):                                                      # hanging censer chain
        d.point(g.s(B(f0 + 0.3, 2 - k * 1.8, -2.2)), fill=GOLD if k % 2 else RUSTN)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    for k in range(14):                                                     # great halo of rusted nails
        a = k / 14 * 2 * math.pi
        inner = hp(-3.6, 1.5 + 7.2 * math.cos(a), 7.2 * math.sin(a))
        outer = hp(-3.8, 1.5 + 10.4 * math.cos(a), 10.4 * math.sin(a))
        T.seg(d, g, inner, outer, 1.6, RUSTN if k % 2 else (168, 92, 48, 255))
    ring = [hp(-3.6, 1.5 + 7.2 * math.cos(a), 7.2 * math.sin(a)) for a in [k / 12 * 2 * math.pi for k in range(13)]]
    T.line(d, g, ring, RUSTN)
    R.disc(d, c, 4.8, MARBLE)
    T.poly(d, g, [hp(4.0, 4.0, -3.0), hp(4.0, 4.0, 3.0), hp(4.6, -4.4, 2.6), hp(4.6, -4.4, -2.6)], GOLD)      # cracked golden mask
    T.line(d, g, [hp(4.2, 4.0, -3.0), hp(4.2, 4.0, 3.0)], GOLD_HI)
    T.line(d, g, [hp(4.8, 3.6, 0.6), hp(4.8, 0.2, -0.4), hp(4.8, -3.0, 0.8)], GOLD_SH)
    for z in (-1.4, 1.4):
        d.point(g.s(hp(4.9, 0.8, z)), fill=(20, 10, 10, 255))
        T.line(d, g, [hp(4.9, 0.2, z), hp(4.8, -4.6, z * 1.1)], BLOODC)         # weeping blood
    upper_arm(d, g, "f2", True)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 3.8 * lw, MARBLE if near else MARBLE_SH, MARBLE_HI if near else None)
    T.limb(d, g, el, hd, 3.4 * lw, MARBLE if near else MARBLE_SH, None)
    R.disc(d, g.s(hd), 2.0 * lw, MARBLE_SH)
    R.disc(d, g.s(sh), (3.6 if near else 3.0) * lw, GOLD if near else GOLD_SH)       # gilded shoulder relic


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 4.4 * lw, MARBLE if near else MARBLE_SH, MARBLE_HI if near else None)
    T.limb(d, g, kn, an, 3.8 * lw, MARBLE if near else MARBLE_SH, None)
    T.seg(d, g, T.v3add(an, (-1.4, 0.4, 0)), T.v3add(an, (4.2, 0, 0)), 2.8 * lw, MARBLE_SH)
    if near:
        T.seg(d, g, T.v3add(an, (-0.4, 2.0, 0)), T.v3add(an, (1.4, 2.0, 0)), 1.6, RUSTN)   # shackle


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = back_parts, K.NONE, torso, robe, head, arm, leg


def with_upper(fn, swing=False):
    """add the upper pair of arms: raised in a blessing that has gone wrong, or swinging in turn when fighting"""
    def f():
        out = []
        seq = fn()
        n = len(seq)
        for i, it in enumerate(seq):
            p = dict(it[0])
            t = i / max(1, n - 1)
            if swing:
                a = math.sin(t * math.pi)
                p.update(f2s=108 - 50 * a, f2e=24 - 10 * a, f2wa=126 - 70 * a, b2s=120 + 25 * math.sin(t * 2 * math.pi), b2e=30, b2wa=160)
            else:
                b = math.sin(i / max(1, n) * 2 * math.pi)
                p.update(f2s=100 + 5 * b, f2e=45, f2wa=118, b2s=110 - 5 * b, b2e=40, b2wa=150)
            out.append(tuple([p] + list(it[1:])))
        return out
    return f


MELEE = [k for k, (fn, info) in I.ITEMS.items() if info["pose"] in ("melee1", "melee2") and "ARMOURY:COURT" in (K._W.get(k) or {}).get("tags", [])
         and (K._req((K._W.get(k) or {}).get("tags", [])) in (None, ["DEMONIC-ONLY"]) or "desecrated-saint" in (K._req(K._W[k]["tags"]) or []))]
KIT = MELEE + ["tormentor-chain"]
ROWS = ["idle", "move", "charge", "fight", "shoot_pistol", "hit", "down", "death"]
if __name__ == "__main__":
    _ss = K.set_scale
    K.set_scale = lambda base, anchor_x=30.0, ground_y=57.5: _ss(base, 31.0, 61.0)   # the tallest model: ground line a little lower
    lib = {"idle": with_upper(lambda: K.up_idle(hunch=6)), "move": with_upper(lambda: K.up_move(lean=6, stride=16)),
           "charge": with_upper(K.up_charge), "fight": with_upper(K.up_fight1h, swing=True),
           "shoot_pistol": with_upper(K.up_shoot_pistol), "hit": with_upper(K.up_hit), "down": with_upper(K.up_down),
           "death": with_upper(K.up_death)}
    body, atlas = K.build("desecrated-saint", ROWS, lib, KIT,
                          {"melee": None, "ranged": None, "arms": ["sword-axe", "trench-club", "hellblade", None]}, 60)
    atlas_extra = None
    print(body.size, list(atlas["animations"]), KIT)
