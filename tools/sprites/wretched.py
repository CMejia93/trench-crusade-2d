"""Wretched of the Court (25 mm): a starved human war slave in rags with an iron collar. Original design.
Kit: Battlekit of 10 ducats or less, no Glory items unless made for them (Cruel Helmet); at least one weapon (kitBan, validate)."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

K.LEGS = "upright"
T.BW, T.BD, T.LW, T.LOIN = 1.0, 0.9, 1.0, 9
SKIN, SKIN_HI, SKIN_SH = (150, 136, 122, 255), (186, 172, 154, 255), (94, 82, 74, 255)
RAG, RAG_HI = (86, 70, 50, 255), (118, 98, 70, 255)
IRON, IRON_HI = (66, 64, 70, 255), (130, 128, 138, 255)
SCAR = (120, 40, 40, 255)
HAIR, HAIR_HI = (46, 36, 30, 255), (78, 62, 50, 255)                   # APP-146: a mortal's matted hair
SKIN, SKIN_HI, SKIN_SH = (164, 128, 104, 255), (198, 162, 132, 255), (104, 76, 62, 255)   # warmer, mortal skin (no demon blood)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 2.6 * bd, 3.2 * bd, 3.8 * bw, 5.4 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], SKIN)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], SKIN_SH)
    ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
    for u in (8, 10.5, 13):                                             # ribs
        T.line(d, g, [B(ff(u), u, -W0 * 0.9), B(ff(u), u - 0.6, W0 * 0.9)], (110, 98, 86, 255))
    T.line(d, g, [B(ff(4), 4, 2), B(ff(9), 9, -1)], SCAR)                # lash scars
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], SKIN_HI)
    # APP-146: what is left of a soldier's shirt, torn away from one shoulder
    T.poly(d, g, [B(D0 + 0.2, 1.5, -W0), B(D0 + 0.2, 1.5, W0 * 0.8), B(D1 + 0.2, 9, W1 * 0.6), B(D1 + 0.2, 14, -W1 * 0.2),
                  B(D1 + 0.2, 16.5, -W1)], RAG)
    T.line(d, g, [B(D1 + 0.3, 9, W1 * 0.6), B(D1 + 0.3, 14, -W1 * 0.2), B(D1 + 0.3, 16.5, -W1)], RAG_HI)
    for u, z in ((6, -1.5), (11, -3.0)):                                 # holes in the cloth
        d.point(g.s(B(ff(u) + 0.3, u, z)), fill=SKIN_SH)


def rags(d, g, p):
    B = g.body
    f0 = 2.8 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    pts = [B(f0, 1.5, -4 * T.BW), B(f0, 1.5, 4 * T.BW), B(f0 + sway, -8, 4.4 * T.BW), B(f0 + sway, -6, 2), B(f0 + sway, -9, 0),
           B(f0 + sway, -6.5, -2), B(f0 + sway, -8, -4.4 * T.BW)]
    T.poly(d, g, pts, RAG)
    T.line(d, g, [B(f0, 1.5, 4 * T.BW), B(f0 + sway, -8, 4.4 * T.BW)], RAG_HI)
    T.line(d, g, [B(f0, 1.4, -4 * T.BW), B(f0, 1.4, 4 * T.BW)], (60, 42, 30, 255))   # rope belt


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    R.disc(d, c, 5.2, SKIN)
    r = 5.2
    d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 190, 290, fill=SKIN_HI)
    d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 20, 120, fill=SKIN_SH)
    fp = lambda u, z: g.s(hp(4.6, u, z))
    for z in (-1.6, 1.6):                                               # sunken eyes
        R.disc(d, fp(0.8, z), 0.9, (40, 28, 26, 255))
    d.line([fp(-2.4, -1.4), fp(-2.4, 1.4)], fill=(70, 40, 40, 255))    # stitched mouth
    for z in (-0.8, 0, 0.8):
        d.point(fp(-2.4, z), fill=SCAR)
    for k in range(7):                                                  # matted hair, thinning at the brow
        a = math.radians(-80 + k * 27)
        T.seg(d, g, hp(-0.8 + 1.4 * math.cos(a), 4.8, 4.0 * math.sin(a)), hp(-3.2 + 1.2 * math.cos(a), 2.2 - (k % 2) * 0.8, 4.6 * math.sin(a)), 1.3,
              HAIR if k % 2 else HAIR_HI)
    T.line(d, g, [hp(2.0, 4.6, -2.6), hp(3.4, 3.6, -1.0)], SCAR)         # scar across the scalp
    ring = [T.v3add(g.J["neck"], (math.cos(a) * 3.6, -1.0, math.sin(a) * 4.0)) for a in [k * math.pi / 4 for k in range(8)]]
    T.poly(d, g, ring, IRON)                                            # iron collar
    T.line(d, g, ring[:4], IRON_HI)
    front = T.v3add(g.J["neck"], (3.6, -1.4, 0))
    for k in range(9):                                                  # the leash chain hangs from the collar to the waist
        R.disc(d, g.s(T.v3add(front, (0.5 + 0.25 * k, -1.4 - k * 1.6, 0.3 * math.sin(k)))), 0.8, IRON_HI if k % 2 else IRON)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 3.4, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    T.limb(d, g, el, hd, 3.0, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    R.disc(d, g.s(hd), 1.6, SKIN_SH)
    if near:
        R.disc(d, g.s(T.v3add(hd, (-1.2, 0.4, 0))), 1.2, IRON)          # wrist manacle


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    T.limb(d, g, hp, kn, 4.0, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    T.limb(d, g, kn, an, 3.4, SKIN if near else SKIN_SH, SKIN_HI if near else None)
    R.disc(d, g.s(kn), 1.7, SKIN_SH)
    toe = T.v3add(an, (3.6, 0, 0))
    T.seg(d, g, T.v3add(an, (-1.2, 0.3, 0)), toe, 2.2, SKIN_SH)
    if near:                                                            # ankle shackle
        T.seg(d, g, T.v3add(an, (-0.6, 1.6, 0)), T.v3add(an, (0.8, 1.6, 0)), 1.6, IRON)


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = K.NONE, K.NONE, torso, rags, head, arm, leg


def cheap(k, e, tags, cost):
    made_for = any(t.startswith("REQ") and "wretched" in t for t in tags)
    return (cost > 10 or e.get("glory", 0) > 0) and not made_for


KIT = K.kit_for("wretched", cheap)
ROWS = K.rows_for(KIT)
if __name__ == "__main__":
    lib = dict(K.UPRIGHT, idle=lambda: K.up_idle(hunch=10), move=lambda: K.up_move(lean=14, stride=18),
               charge=lambda: K.up_charge(lean=20))
    body, atlas = K.build("wretched", ROWS, lib, KIT, {"melee": "trench-club", "ranged": None}, 25)
    print(body.size, list(atlas["animations"]), KIT)
