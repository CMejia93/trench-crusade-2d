"""Desecrated Saint at 96 px, redesigned as a tank: a slow, massive reliquary-construct of marble and plate with six arms
(two weapon pairs and a pair of bare grasping claws), and a dead saint carved into its chest, lying with crossed arms
under a cracked halo. Original design. Weapons from the data: Sword-Axe, Trench Club, Hellblade; any melee weapon or a
Tormentor Chain in its main hand (B9)."""
import math, sys
import kit as K
import saint as SA
import bake as B
B.ITEM_SCALE = 0.86         # the Saint is already huge; its weapons are drawn true to size
import items as I
import praetor as R
import praetor34 as T
import praetor_grim as G
import run96

UID, NAME, BASE = "desecrated-saint", "Desecrated Saint", 60
T.BW, T.BD, T.LW = 2.0, 1.6, 1.5
K.LIMB.update(head=6.2, neck=18.5, torso=15.5, upper=10, fore=9.5, thigh=11.5, shin=11.5)
PLATE, PLATE_HI, PLATE_SH = (92, 84, 80, 255), (150, 142, 134, 255), (46, 40, 40, 255)
MARBLE, MARBLE_HI, MARBLE_SH = SA.MARBLE, SA.MARBLE_HI, SA.MARBLE_SH
GOLD, GOLD_HI, GOLD_SH = SA.GOLD, SA.GOLD_HI, SA.GOLD_SH
RELIEF, RELIEF_HI = (150, 140, 126, 255), (210, 202, 188, 255)
BLOODC = G.BLOOD

_solve = SA.solve


def solve(p):
    g = _solve(p)
    J = g.J
    for s, z in (("f3", 1), ("b3", -1)):                                       # the middle pair: bare grasping claws
        sh = g.body(0.5, 11.5, z * (5.0 * T.BW + 1.5))
        el = T.v3add(sh, T.v3mul(T.sag(p.get(s + "s", 55)), 8.5), (0, 0, z * 1.5))
        hd = T.v3add(el, T.v3mul(T.sag(p.get(s + "s", 55) + p.get(s + "e", 40)), 8))
        J[s + "sh"], J[s + "el"], J[s + "hand"] = sh, el, hd
    return g


T.solve = solve


def claw_arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 3.0, MARBLE if near else MARBLE_SH, None)
    T.limb(d, g, el, hd, 2.6, MARBLE_SH, None)
    fwd = T.sag(g.p.get(s + "s", 55) + g.p.get(s + "e", 40))
    for k in range(3):
        T.seg(d, g, hd, T.v3add(hd, T.v3mul(fwd, 4.0), (0, 0, (k - 1) * 1.6)), 0.9, (60, 50, 50, 255))


def back_parts(d, g, p, fi, side):
    if side < 0:
        SA.upper_arm(d, g, "b2", False)
        claw_arm(d, g, "b3", False)


def torso(d, g, p):
    Bf, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.6 * bd, 4.4 * bd, 4.8 * bw, 6.8 * bw
    T.poly(d, g, [Bf(D0, -1, W0), Bf(-D0, -1, W0), Bf(-D1, 16, W1), Bf(D1, 16, W1)], PLATE)
    T.poly(d, g, [Bf(D0, -1, -W0), Bf(D0, -1, W0), Bf(D1, 16, W1), Bf(D1, 16, -W1)], MARBLE_SH)
    ff = lambda u: D0 + (D1 - D0) * (u + 1) / 17 + 0.3
    # the carved dead saint, set in a recessed panel on the chest, drawn upright facing the viewer so it reads:
    # a pale recumbent figure with crossed arms under a cracked gold halo, weeping blood
    cx, cy = g.s(Bf(ff(7.5) + 0.3, 7.5, -0.6))
    lean = math.radians(p["lean"]) * 0.8
    def P(x, y):
        return (cx + x * math.cos(lean) - y * math.sin(lean), cy + x * math.sin(lean) + y * math.cos(lean))
    d.polygon([P(-5.0, -9.6), P(5.0, -9.6), P(4.6, 9.4), P(-4.6, 9.4)], fill=(30, 24, 26, 255))
    d.line([P(-5.0, -9.6), P(5.0, -9.6), P(4.6, 9.4), P(-4.6, 9.4), P(-5.0, -9.6)], fill=GOLD)
    R.disc(d, P(0, -5.6), 3.3, GOLD)                                            # halo
    R.disc(d, P(0, -5.6), 2.0, RELIEF_HI)                                       # head
    d.line([P(-1.8, -8.4), P(1.2, -3.4)], fill=(60, 40, 30, 255))               # the crack
    d.polygon([P(-2.2, -3.2), P(2.2, -3.2), P(1.6, 7.6), P(-1.6, 7.6)], fill=RELIEF)   # the shroud
    d.line([P(-2.0, -0.6), P(2.0, 2.0)], fill=RELIEF_HI)                         # crossed arms
    d.line([P(2.0, -0.6), P(-2.0, 2.0)], fill=RELIEF_HI)
    d.line([P(0.5, -4.8), P(0.6, 1.0)], fill=BLOODC)                             # it weeps
    for u in (16, -1):                                                          # plate rims and rivets
        T.line(d, g, [Bf(ff(u), u, -W1 * 0.95), Bf(ff(u), u, W1 * 0.95)], PLATE_HI)
    for u, z in ((14, 5.6), (3, 5.2), (14, -5.6), (3, -5.2)):
        d.point(g.s(Bf(ff(u), u, z * bw / 2)), fill=PLATE_HI)
    T.line(d, g, [Bf(D0, -0.5, W0), Bf(D1, 15.5, W1)], PLATE_HI)
    T.poly(d, g, [Bf(D1, 16, -W1), Bf(D1, 16, W1), Bf(-D1, 19, W1 * 0.9), Bf(-D1, 19, -W1 * 0.9)], PLATE_SH)   # hunched armoured shoulders
    claw_arm(d, g, "f3", True)


def skirt(d, g, p):
    Bf = g.body
    f0 = 3.8 * T.BD
    for k, z in enumerate((-4.4, -1.5, 1.5, 4.4)):                              # heavy plate tassets
        q = [Bf(f0, -1, z * T.BW / 2 - 2.6), Bf(f0, -1, z * T.BW / 2 + 2.6), Bf(f0, -9, z * T.BW / 2 + 2.2), Bf(f0, -9, z * T.BW / 2 - 2.2)]
        T.poly(d, g, q, PLATE if k % 2 else PLATE_SH)
        T.line(d, g, q[:2], PLATE_HI)
    for kk in range(3):                                                         # censer chain
        d.point(g.s(Bf(f0 + 0.3, -2 - kk * 1.8, -3.4)), fill=GOLD if kk % 2 else SA.RUSTN)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 6.6 * lw, PLATE if near else PLATE_SH, PLATE_HI if near else None)
    T.limb(d, g, kn, an, 6.0 * lw, PLATE if near else PLATE_SH, None)
    R.disc(d, g.s(kn), 3.4 * lw, PLATE_HI if near else PLATE)
    T.seg(d, g, T.v3add(an, (-2.4, 0.8, 0)), T.v3add(an, (5.0, 0.2, 0)), 4.6 * lw, PLATE_SH)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 3.8 * lw, MARBLE if near else MARBLE_SH, MARBLE_HI if near else None)
    T.limb(d, g, el, hd, 3.4 * lw, PLATE if near else PLATE_SH, PLATE_HI if near else None)     # plated forearm
    R.disc(d, g.s(hd), 2.0 * lw, MARBLE_SH)
    R.disc(d, g.s(sh), 2.6 * lw, PLATE if near else PLATE_SH)


T.wings, T.torso, T.loincloth, T.leg, T.arm = back_parts, torso, skirt, leg, arm


def body_parts(d, g, p, fi):
    B.standard_body(d, g, p, fi)


def arm_low(fn):
    """keep the main arm low and the weapon pointing down so the carved saint shows"""
    def f():
        return [tuple([dict(it[0], fs=min(it[0]["fs"], 4), fe=18, wa=24)] + list(it[1:])) for it in fn()]
    return f


def heavy(fn):
    """tank motion: slower, lower, the claws grasping"""
    def f():
        out = []
        for i, it in enumerate(fn()):
            p = dict(it[0])
            p.setdefault("f3s", 50 + 10 * math.sin(i * 0.9))
            p.setdefault("f3e", 40)
            p.setdefault("b3s", 60 - 10 * math.sin(i * 0.9))
            p.setdefault("b3e", 40)
            out.append(tuple([p] + list(it[1:])))
        return out
    return f


LIB = {"idle": arm_low(heavy(SA.with_upper(lambda: K.up_idle(hunch=8)))), "move": arm_low(heavy(SA.with_upper(lambda: K.up_move(lean=6, stride=12)))),
       "charge": arm_low(heavy(SA.with_upper(lambda: K.up_move(lean=14, stride=22)))), "fight": heavy(SA.with_upper(K.up_fight1h, swing=True)),
       "fight2h": heavy(SA.with_upper(K.up_fight2h, swing=True)), "shoot_pistol": heavy(SA.with_upper(K.up_shoot_pistol)),
       "hit": heavy(SA.with_upper(K.up_hit)), "down": heavy(SA.with_upper(K.up_down)), "death": heavy(SA.with_upper(K.up_death))}
DEFAULT = {"arms": ["sword-axe", "trench-club", "hellblade", None]}

if __name__ == "__main__":
    import detail
    sys.modules["saint96"] = sys.modules["__main__"]     # detail_court reads this module; importing it again would wrap the parts twice
    detail.apply("desecrated-saint")
    k = B.set_scale(BASE, anchor_x=46.0, ground_y=90.0, zoom=0.92 if B.S >= 128 else 1.0)   # room for the raised blade
    place_def = [("sword-axe", "main"), ("trench-club", "off"), ("hellblade", "arm3")]
    rows = []
    for r in ["idle", "move", "charge", "hit", "down", "death"]:
        rows.append((r, LIB[r], run96.FPS.get(r, 10) - 1, r in run96.LOOPS, run96.EVENTS.get(r, {}), place_def, None))
    for w in SA.KIT:
        fam = B.FAMILY[I.ITEMS[w][1]["pose"]]
        fam = "fight" if fam in ("fight", "fight2h") else fam
        place = [(w, "main"), ("trench-club", "off"), ("hellblade", "arm3")] if w != "hellblade" else [(w, "main"), ("trench-club", "off"), ("sword-axe", "arm3")]
        rows.append((f"{fam}:{w}", LIB[fam], 10, False, run96.EVENTS.get(fam, {}), place, w))
    sheet, atlas = B.build(UID, rows, k, body_parts, meta={"baseMm": BASE, "default": DEFAULT, "name": NAME})
    print(UID, sheet.size, len(atlas["animations"]), B.edge_report(UID)[:6])
