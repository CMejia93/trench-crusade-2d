"""Yoke Fiend variations at 96 px (body parts from yoke_fiend.py).  All five share one hide and one yoke; they differ in
build: proportions, posture, horns, hump and spines.  Each has its own legal default kit (one Ranged Weapon of 30 ducats or
less) and an attack row for every weapon a Yoke Fiend can take.  Choose with YF=1..5.
  1 Brute       the standard build: broad, upright, stub horns                     Trench Club
  2 Stalker     tall and lean, long limbs, a low forward prowl, spined back, muzzled Shotgun
  3 Digger      squat and very broad, short legs, long curling horns, heavy claws  Shovel Kit
  4 Breaker     a hulk: huge arms and a shoulder hump, the head sunk between them    Great Hammer/Maul, Blunderbuss
  5 Hunchback   gaunt, ribs showing, a spiked hump, long neck craned forward        Flamethrower"""
import math, os
import kit as K
import yoke_fiend as Y
import praetor as R
import praetor34 as T
import praetor32 as Q

V = int(os.environ.get("YF", "1"))
UID, BASE, VARIANT_OF = f"yoke-fiend-{V}", 32, "yoke-fiend"
IRON, IRON_HI = Y.IRON, Y.IRON_HI
HIDE, HIDE_HI, HIDE_SH = (126, 60, 46, 255), (178, 98, 70, 255), (70, 32, 26, 255)
BELLY = (150, 96, 72, 255)
MARK = (88, 40, 32, 255)
BRAND, BRAND_HI = (214, 76, 24, 255), (255, 196, 120, 255)     # still-glowing brands (emissive: in bake.GLOWS)
HOOF, HOOF_HI = (34, 26, 24, 255), (84, 70, 62, 255)
CUT = (196, 150, 128, 255)                                     # pale knife-carved scars

LIMB0 = dict(K.LIMB)
CONF = {
    1: dict(name="Yoke Fiend (Brute)", bw=2.2, bd=1.6, lw=1.9, arm=1.9, th=17, hunch=0, hr=4.4, horns="cattle", yoke="plain",
            limb=dict(thigh=12, shin=12, foot=9, upper=10, fore=9.5, head=5.2),
            default={"melee": "trench-club", "ranged": None}),
    2: dict(name="Yoke Fiend (Stalker)", bw=1.5, bd=1.3, lw=1.35, arm=1.4, th=19, hunch=24, hr=3.8, horns="swept", yoke="banded",
            spines=6, limb=dict(thigh=14.5, shin=14.5, foot=10, upper=12.5, fore=12.5, head=5.6),
            default={"melee": None, "ranged": "shotgun", "gear": ["restraining-muzzle"]}),
    3: dict(name="Yoke Fiend (Digger)", bw=2.75, bd=2.1, lw=2.25, arm=2.3, th=13, hunch=8, hr=4.8, horns="curl", yoke="plain",
            claws=True, limb=dict(thigh=8.5, shin=8.5, foot=7, upper=8.5, fore=8.5, head=4.6),
            default={"melee": "shovel-kit", "ranged": None}),
    4: dict(name="Yoke Fiend (Breaker)", bw=2.9, bd=2.2, lw=2.4, arm=3.0, th=19, hunch=12, hr=3.6, horns="forward", yoke="spiked",
            hump=1.5, limb=dict(thigh=11, shin=11, foot=8, upper=11.5, fore=11, head=3.2),
            default={"melee": "great-hammer-maul", "ranged": "blunderbuss"}),
    5: dict(name="Yoke Fiend (Hunchback)", bw=1.6, bd=1.5, lw=1.2, arm=1.25, th=16, hunch=32, hr=3.9, horns="stub", yoke="skulls",
            hump=1.3, spines=4, ribs=True, limb=dict(thigh=13, shin=13, foot=9.5, upper=11, fore=11, head=7.6),
            default={"melee": None, "ranged": "flamethrower"}),
}[V]
NAME = CONF["name"]
TH = CONF["th"]
T.BW, T.BD, T.LW = CONF["bw"], CONF["bd"], CONF["lw"]
# APP-146 look brief (Court p.15): seven to eight feet tall, ape-like limbs of dense bone, hooves of cattle or goats,
# layers of fat and muscle branded and knife-carved as the property of greater demons
TH = TH + 2
_L = dict(CONF["limb"])
for _k in ("thigh", "shin"):
    _L[_k] *= 1.12
for _k in ("upper", "fore"):
    _L[_k] *= 1.22
K.LIMB.update(LIMB0)
K.LIMB.update(_L, torso=TH - 1, neck=TH + 0.5)
Y.HIDE, Y.HIDE_HI, Y.HIDE_SH = HIDE, HIDE_HI, HIDE_SH
T.FL, T.FL_HI, T.FL_SH = HIDE, HIDE_HI, HIDE_SH


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.6 * bd, 5.0 * bd, 3.6 * bw, 7.0 * bw
    if CONF.get("ribs"):
        W0 *= 0.8
    hump = CONF.get("hump", 0)
    if hump:                                                                    # the hump rises behind the shoulders
        T.poly(d, g, [B(-D1 * 0.6, TH - 9, -W1 * 0.7), B(-D1 * 0.6, TH - 9, W1 * 0.7), B(-D1 - 4 * hump, TH + 1, W1 * 0.8),
                      B(-D1 - 2 * hump, TH + 5 * hump, W1 * 0.5), B(-D1 - 2 * hump, TH + 5 * hump, -W1 * 0.5), B(-D1 - 4 * hump, TH + 1, -W1 * 0.8)], HIDE_SH)
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, TH, W1), B(D1, TH, W1)], HIDE)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, TH, W1), B(D1, TH, -W1)], HIDE_SH)
    ff = lambda u: D0 + (D1 - D0) * u / TH + 0.3
    if CONF.get("ribs"):                                                        # gaunt: ribs over a sunken belly
        T.poly(d, g, [B(D0 + 0.2, 1, -W0 * 0.6), B(D0 + 0.2, 1, W0 * 0.6), B(ff(6), 6, W0 * 0.7), B(ff(6), 6, -W0 * 0.7)], HIDE_SH)
        for u in (7, 9.2, 11.4, 13.6):
            T.line(d, g, [B(ff(u), u - 0.8, -W1 * 0.7), B(ff(u), u, 0), B(ff(u), u - 0.8, W1 * 0.7)], HIDE_HI)
    else:
        T.poly(d, g, [B(D0 + 1.4, 1, -W0 * 0.8), B(D0 + 1.4, 1, W0 * 0.8), B(D1 * 1.05, TH * 0.6, W0), B(D1 * 1.05, TH * 0.6, -W0)], BELLY)
        for u in (2.4, 5.2, 8.0):                                               # layers of shivering fat
            T.line(d, g, [B(ff(u) + 1.3, u, -W0 * 0.8), B(ff(u) + 1.7, u - 0.7, 0), B(ff(u) + 1.3, u, W0 * 0.8)], HIDE_SH)
            T.line(d, g, [B(ff(u) + 1.3, u + 0.7, -W0 * 0.6), B(ff(u) + 1.7, u + 0.1, 0), B(ff(u) + 1.3, u + 0.7, W0 * 0.6)], HIDE_HI)
    for k in range(3):                                                          # knife-carved tally scars on the flank
        u = TH * 0.45 + k * 1.3
        T.line(d, g, [B(ff(u) - 0.6, u, W1 * 0.55), B(ff(u) - 2.4, u + 0.9, W1 * 0.75)], CUT)
    bc, br = (ff(TH * 0.72), TH * 0.72, -W0 * 0.5), 1.9                         # an owner's brand on the chest: ring and fork
    ring = [B(bc[0] + 0.2, bc[1] + br * math.cos(a), bc[2] + br * math.sin(a)) for a in [k * math.pi / 5 for k in range(11)]]
    T.line(d, g, ring, BRAND)
    T.line(d, g, [B(bc[0] + 0.3, bc[1] - 1.1, bc[2]), B(bc[0] + 0.3, bc[1] + 0.6, bc[2]), B(bc[0] + 0.3, bc[1] + 1.3, bc[2] - 0.8)], BRAND_HI)
    T.line(d, g, [B(bc[0] + 0.3, bc[1] + 0.6, bc[2]), B(bc[0] + 0.3, bc[1] + 1.3, bc[2] + 0.8)], BRAND_HI)
    T.poly(d, g, [B(D1, TH, W1), B(D1, TH, -W1), B(-D1, TH + 1.5, -W1), B(-D1, TH + 1.5, W1)], HIDE)       # shoulders
    if hump:
        T.poly(d, g, [B(D1 * 0.4, TH + 1, W1 * 0.9), B(D1 * 0.4, TH + 1, -W1 * 0.9), B(-D1 - 2 * hump, TH + 5 * hump, -W1 * 0.5),
                      B(-D1 - 2 * hump, TH + 5 * hump, W1 * 0.5)], HIDE)
        T.line(d, g, [B(D1 * 0.4, TH + 1, W1 * 0.9), B(-D1 - 2 * hump, TH + 5 * hump, W1 * 0.5)], HIDE_HI)
    T.line(d, g, [B(D0, 0.5, W0), B(D1, TH - 0.5, W1)], HIDE_HI)
    for u, z in ((TH * 0.35, 2.6), (TH * 0.55, -3.2), (TH * 0.8, 4.2)):
        d.point(g.s(B(ff(u), u, z * bw / 2.2)), fill=(70, 30, 26, 255))
    n = CONF.get("spines", 0)
    for i in range(n):                                                          # bone spines along the back
        u = TH + 4 * hump - 2 - i * (TH * 0.75 / max(1, n))
        f = -D1 - (2 * hump if hump else 0) * (1 - i / max(1, n)) - 0.4
        L = 3.4 - i * 0.3
        T.seg(d, g, B(f, u, 0), B(f - L, u + L * 0.6, 0), 1.4 - i * 0.1, Q.BONE if i % 2 == 0 else Q.BONE_SH)
    T.seg(d, g, B(-2.4, TH + 2.5, -2), B(-1.8, TH - 2, -1.8), 1.6, IRON)        # strap down the back


def yoke(d, g):
    Bf, bw = g.body, T.BW
    u = TH + 2.0 + 3 * CONF.get("hump", 0)                                      # APP-146: across the shoulders, below the head
    a, b = Bf(-3.4 - CONF.get("hump", 0) * 2, u, -9.5 * bw), Bf(-3.4 - CONF.get("hump", 0) * 2, u, 9.5 * bw)
    style = CONF["yoke"]
    T.seg(d, g, a, b, 3.6, Y.WOOD)
    T.line(d, g, [T.v3add(a, (0, 1.8, 0)), T.v3add(b, (0, 1.8, 0))], Y.WOOD_HI)
    if style == "banded":
        for t in (0.15, 0.4, 0.6, 0.85):
            q = tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
            R.disc(d, g.s(q), 2.8, IRON)
    if style == "spiked":
        for t in (0.1, 0.3, 0.7, 0.9):
            q = tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
            T.seg(d, g, q, T.v3add(q, (0, 4.4, 0)), 1.4, IRON_HI)
    for end in (a, b):
        R.disc(d, g.s(end), 2.6, IRON)
        R.disc(d, g.s(end), 1.1, (20, 14, 16, 255))
        for k in range(4):
            d.point(g.s(T.v3add(end, (0.2 * k, -2.4 - k * 1.5, 0))), fill=IRON_HI if k % 2 else IRON)
    if style == "skulls":
        for t in (0.2, 0.8):
            q = tuple(a[i] + (b[i] - a[i]) * t for i in range(3))
            sk = T.v3add(q, (0.4, -4.2, 0))
            T.line(d, g, [q, sk], IRON)
            R.disc(d, g.s(sk), 1.8, Q.BONE)
            d.point(g.s(T.v3add(sk, (0.6, 0, -0.5))), fill=(20, 10, 10, 255))


def head_and_yoke(d, g, p):
    yoke(d, g)
    head(d, g, p)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = lambda f, u, z: g.head_pt(f * 1.3, u * 1.3, z * 1.3)                   # APP-146: a head that reads, horns and all
    hr = CONF["hr"] * 1.3
    style = CONF["horns"]
    for side, col in ((-1, Q.BONE_SH), (1, Y.BONE)):
        if style == "curl":                                                     # long ram-like curls
            pts = [hp(0, 3.0, side * 2.6), hp(-2.0, 6.0, side * 5.4), hp(-1.0, 8.8, side * 7.4), hp(1.8, 9.2, side * 7.8), hp(3.4, 6.8, side * 7.0)]
            for k in range(4):
                T.seg(d, g, pts[k], pts[k + 1], (2.4, 2.0, 1.6, 1.2)[k], col)
        elif style == "swept":                                                  # flat, swept back along the skull
            T.seg(d, g, hp(0.6, 2.6, side * 2.0), hp(-4.4, 4.0, side * 3.0), 1.5, col)
            T.seg(d, g, hp(-4.4, 4.0, side * 3.0), hp(-7.6, 3.4, side * 3.2), 1.0, col)
        elif style == "cattle":                                                 # wide cattle horns, out and up
            T.seg(d, g, hp(0, 2.8, side * 2.6), hp(0.4, 3.6, side * 6.4), 2.0, col)
            T.seg(d, g, hp(0.4, 3.6, side * 6.4), hp(1.2, 6.6, side * 7.6), 1.4, col)
        elif style == "forward":                                                # short thick horns hooked forward, like a bull
            T.seg(d, g, hp(0, 2.6, side * 2.4), hp(0.6, 4.0, side * 5.2), 2.2, col)
            T.seg(d, g, hp(0.6, 4.0, side * 5.2), hp(3.0, 5.2, side * 5.6), 1.5, col)
        else:
            T.seg(d, g, hp(0, 3.4, side * 2.6), hp(-1, 5.6, side * 4.2), 1.8, col)
    R.disc(d, c, hr, HIDE)
    d.arc([c[0] - hr, c[1] - hr, c[0] + hr, c[1] + hr], 190, 290, fill=HIDE_HI)
    s = hr / 4.4
    fp = lambda u, z: g.s(g.head_pt(hr * 0.9, u * s, z * s))
    d.line([fp(1.6, -2.6), fp(1.6, 2.6)], fill=HIDE_SH, width=2)
    for z in (-1.4, 1.4):
        d.point(fp(0.6, z), fill=(255, 200, 60, 255))
    hq = g.head_pt
    T.poly(d, g, [hq(hr * 0.95, -1.2 * s, -2.6 * s), hq(hr * 0.95, -1.2 * s, 2.6 * s), hq(hr * 0.82, -4.2 * s, 2.2 * s), hq(hr * 0.82, -4.2 * s, -2.2 * s)], HIDE_SH)
    for z in (-1.9, 1.9):
        T.seg(d, g, hq(hr + 0.0, -3.0 * s, z * s), hq(hr + 0.8, -0.6 * s, z * 1.2 * s), 1.2, Y.BONE)
    if V == 3:
        T.line(d, g, [hp(3.6, 3.0, -1.2), hp(4.2, -1.0, 1.4)], (60, 30, 26, 255))
    if V == 5:
        d.point(fp(2.4, 1.8), fill=(150, 60, 30, 255))
        d.point(fp(-1.2, -2.0), fill=(150, 60, 30, 255))


def arm(d, g, s, near):
    old = T.LW
    T.LW = CONF["arm"]
    try:
        Y.arm(d, g, s, near)
    finally:
        T.LW = old
    if CONF.get("claws"):                                                       # digging claws
        hd = g.J[s + "hand"]
        for k in range(3):
            T.seg(d, g, T.v3add(hd, (0.6, -0.6, 1.2 - k * 1.2)), T.v3add(hd, (3.0, -2.6 - k * 0.3, 1.4 - k * 1.4)), 1.1, Q.BONE if near else Q.BONE_SH)
    if CONF.get("hump") and near:                                               # a spiked pauldron of hide on the big arms
        sh = g.J[s + "sh"]
        R.disc(d, g.s(sh), 2.6 * CONF["arm"], HIDE)
        d.arc([*(c - 2.6 * CONF["arm"] for c in g.s(sh)), *(c + 2.6 * CONF["arm"] for c in g.s(sh))], 190, 290, fill=HIDE_HI)


def leg(d, g, s, near):
    """APP-146: a thick hide leg on a cloven hoof (the Court's beast leg had an iron knee)"""
    J = g.J
    hp, kn, hk, an = J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"]
    lw = T.LW
    col, hi = (HIDE, HIDE_HI) if near else (HIDE_SH, None)
    T.limb(d, g, hp, kn, 5.6 * lw, col, hi)
    T.limb(d, g, kn, hk, 4.0 * lw, col, hi)
    T.limb(d, g, hk, an, 2.8 * lw, col, hi)
    R.disc(d, g.s(kn), 2.5 * lw, col)
    for z in (-0.9, 0.9):                                                       # the cloven hoof
        T.seg(d, g, T.v3add(an, (-0.4, 0.4, z * lw)), T.v3add(an, (2.2, -0.4, z * lw * 1.2)), 1.7 * lw, HOOF if near else (20, 16, 16, 255))
    if near:
        T.line(d, g, [T.v3add(an, (-0.2, 0.9, 1.4 * lw)), T.v3add(an, (2.0, 0.2, 1.6 * lw))], HOOF_HI)
        T.line(d, g, [T.v3add(kn, (1.0, 2.0, 0.6)), T.v3add(kn, (1.6, -1.4, 0.6))], CUT)


def hunch(fn):
    h = CONF["hunch"]
    if not h:
        return fn

    def w():
        out = []
        for it in fn():
            p = dict(it[0])
            f = 1.0 if p["lean"] < 40 else 0.25                                 # lying poses barely change
            p["lean"] = p["lean"] + h * f
            p["head"] = p["head"] - h * 0.85 * f
            out.append((p,) + tuple(it[1:]))
        return out
    return w


T.torso, T.head, T.arm, T.leg = torso, head_and_yoke, arm, leg
LIB = {k_: hunch(v) for k_, v in Y.BEAST.items()}
BASE_ROWS = ["idle", "move", "charge", "hit", "down", "death"]
WEAPONS = [w for w in Y.KIT if w != "restraining-muzzle"]
DEFAULT = CONF["default"]
EVENTS = {"fight2h": {"hit": 5}}
SCALE = {"zoom": {1: 1.2, 2: 1.2, 3: 1.25, 4: 1.1, 5: 1.3}[V]}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
