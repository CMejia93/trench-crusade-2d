"""Pit Locust (30 mm, FLYING, FEAR, Insectile Stingers, Armour 2): a dog-sized infernal locust with a stinging abdomen. Original design.
Kit: a Crown of Hellfire and nothing else (kitBan)."""
import math
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

K.LEGS = "beast"
T.BW, T.BD, T.LW = 1.3, 1.5, 0.9
K.LIMB.update(head=5.0, neck=15, torso=13, upper=9, fore=9, thigh=10, shin=11, foot=7)
CHIT, CHIT_HI, CHIT_SH = (86, 70, 40, 255), (138, 116, 64, 255), (46, 36, 22, 255)
BELLY = (120, 54, 36, 255)
WINGC, WING_HI = (170, 150, 110, 150), (220, 204, 160, 170)
EYEC = (214, 40, 20, 255)


def wings(d, g, p, fi, side):
    """two pairs of long translucent wings off the thorax; they blur when beating"""
    B = g.body
    beat = p.get("wing", 0.3)
    for pair, (u, ln) in enumerate(((13, 24), (10, 20))):
        e = math.radians(10 + 70 * beat + pair * 8 + (R.rnd(fi * 3 + pair, 5) - 0.5) * 10 * beat)
        root = B(-1.0, u, side * 2.0 * T.BW)
        A = T.norm((-0.9, math.sin(e) * 0.7, side * math.cos(e) * 0.6))
        tip = T.v3add(root, T.v3mul(A, ln))
        mid1 = T.v3add(root, T.v3mul(A, ln * 0.5), (0, 2.2, 0))
        mid2 = T.v3add(root, T.v3mul(A, ln * 0.55), (0, -1.6, 0))
        T.poly(d, g, [root, mid1, tip, mid2], WINGC if side > 0 else (130, 116, 86, 130))
        T.line(d, g, [root, mid1, tip], WING_HI if side > 0 else WINGC)


def abdomen(d, g, p):
    """segmented abdomen behind the hips that curls up into the stinger; p['sting'] swings it forward over the back"""
    s = p.get("sting", 0.0)
    pt = g.body(-3.0 * T.BD, 1, 0)
    ang = -70 + p["lean"] * 0.3
    widths = [6.0, 5.6, 5.0, 4.2, 3.4, 2.6, 1.8]
    for i, w in enumerate(widths):
        ang += -12 - 18 * s + 4 * math.sin(p.get("tail", 0) * 6.28 + i)
        nxt = T.v3add(pt, T.v3mul(T.sag(ang), 3.4))
        T.seg(d, g, pt, nxt, w, CHIT if i % 2 else CHIT_SH)
        if i < 4:
            d.point(g.s(nxt), fill=CHIT_HI)
        pt = nxt
    tip = T.v3add(pt, T.v3mul(T.sag(ang - 20), 4.2))
    T.seg(d, g, pt, tip, 1.4, (200, 190, 160, 255))
    d.point(g.s(tip), fill=EYEC)
    g.J["sting"] = tip


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.0 * bd, 3.4 * bd, 3.6 * bw, 4.4 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 13, W1), B(D1, 13, W1)], CHIT)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 13, W1), B(D1, 13, -W1)], BELLY)
    for u in (3, 6, 9, 12):                                                   # carapace plates
        T.line(d, g, [B(-D0, u, W0 + 0.2), B(D0, u, W0 + 0.2)], CHIT_SH)
    T.line(d, g, [B(-D1, 13, W1), B(D1, 13, W1)], CHIT_HI)
    for zs in (1, -1):                                                        # the middle pair of legs
        hip = B(0.5, 6, zs * W0)
        knee = T.v3add(hip, (1.5, 4, zs * 3))
        foot = (knee[0] + 1, -100, knee[2])
        gy = g.oy                                                             # down to the ground line
        ft = T.v3add(knee, (1.0, -8.5, zs * 1))
        T.seg(d, g, hip, knee, 1.8, CHIT if zs > 0 else CHIT_SH)
        T.seg(d, g, knee, ft, 1.4, CHIT if zs > 0 else CHIT_SH)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    R.disc(d, c, 4.2, CHIT)
    d.arc([c[0] - 4.2, c[1] - 4.2, c[0] + 4.2, c[1] + 4.2], 190, 290, fill=CHIT_HI)
    for z in (-2.4, 2.4):                                                     # compound eyes
        R.disc(d, g.s(hp(2.6, 1.4, z)), 1.6, EYEC)
        d.point(g.s(hp(3.0, 1.8, z)), fill=(255, 140, 100, 255))
    op = p.get("jaw", 0.3)
    for z in (-1, 1):                                                         # mandibles
        T.seg(d, g, hp(3.4, -1.6, z * 1.6), hp(5.6, -3.0, z * (1.0 + op * 2)), 1.3, (60, 30, 20, 255))
    for z in (-1, 1):                                                         # antennae
        T.line(d, g, [hp(2.0, 3.6, z * 1.2), hp(5.0, 8.0, z * 3.0), hp(8.0, 9.0, z * 4.4)], CHIT_SH)


def foreleg(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 2.4, CHIT if near else CHIT_SH, CHIT_HI if near else None)
    T.limb(d, g, el, hd, 1.8, CHIT if near else CHIT_SH, None)
    T.seg(d, g, el, T.v3add(el, (1.4, 2.0, 0)), 1.0, CHIT_SH)                 # spur


def hindleg(d, g, s, near):
    J = g.J
    hp, kn, hk, an = J[s + "hp"], J[s + "kn"], J[s + "hk"], J[s + "an"]
    T.limb(d, g, hp, kn, 3.6, CHIT if near else CHIT_SH, CHIT_HI if near else None)
    T.limb(d, g, kn, hk, 2.2, CHIT if near else CHIT_SH, None)
    T.limb(d, g, hk, an, 1.8, CHIT_SH, None)
    for k in range(3):
        d.point(g.s(T.v3add(kn, (0.6 * k - 0.6, 1.6, 0))), fill=CHIT_HI if near else CHIT)   # leg spines


T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = wings, abdomen, torso, K.NONE, head, foreleg, hindleg


def L_(**kw):
    p = R.P(**kw)
    p["w"] = "none"
    return p


BASE_POSE = dict(lean=72, head=-62, fh=10, fk=40, bh=-6, bk=44, fs=14, fe=-6, wa=60, bs=8, be=-4)


def idle():
    out = []
    for i in range(8):
        s = math.sin(i / 8 * 2 * math.pi)
        tw = {3: 10, 4: -6}.get(i, 0)
        out.append((L_(**dict(BASE_POSE, lean=72 + s, head=-62 + tw, wing=0.15 + 0.1 * (i % 2), jaw=0.6 if i in (3, 4) else 0.2,
                              tail=i / 8, sting=0.1 + 0.05 * s)), []))
    return out


def skitter():
    out = []
    for i in range(8):
        ph = i / 8 * 2 * math.pi
        s, c = math.sin(ph), math.cos(ph)
        out.append((L_(**dict(BASE_POSE, fh=10 + 20 * s, bh=-6 - 20 * s, fk=40 + 20 * max(0, c), bk=44 + 20 * max(0, -c),
                              fs=14 - 20 * s, bs=8 + 20 * s, wing=0.2, tail=i / 8)), []))
    return out


def fly():
    out = []
    for i in range(6):
        out.append((L_(**dict(BASE_POSE, lean=66, head=-58, dy=-10 + (i % 2), fh=30, fk=70, bh=20, bk=70, fs=40, fe=40, bs=34, be=40,
                              wing=0.2 if i % 2 else 0.95, tail=i / 6, sting=0.2)), []))
    return out


def charge():
    out = []
    for i in range(6):
        ph = i / 6 * 2 * math.pi
        s = math.sin(ph)
        fx = [("dust", "b", 0)] if i in (1, 4) else []
        out.append((L_(**dict(BASE_POSE, lean=70, dy=-3 if i in (1, 2, 4, 5) else 0, fh=10 + 34 * s, bh=-6 - 34 * s, fs=30 - 30 * s, bs=10 + 30 * s,
                              wing=0.7 + 0.3 * (i % 2), jaw=0.8, tail=i / 6, sting=0.3)), fx))
    return out


def sting():
    rest = L_(**BASE_POSE, wing=0.2, sting=0.1)
    coil = L_(**dict(BASE_POSE, lean=66, fh=0, bh=-14, wing=0.6, sting=0.6, jaw=0.6, x=38))
    strike = L_(**dict(BASE_POSE, lean=80, fh=24, bh=-2, fs=40, wing=0.8, sting=1.6, jaw=1.0, x=43))
    hold = dict(strike, sting=1.4)
    return [(rest, []), (coil, []), (dict(coil, sting=0.8), []), (strike, [("blood", 0)]), (hold, [("blood", 1)]),
            (R.lerp(hold, rest, 0.5), []), (rest, [])]


def hit():
    rest = L_(**BASE_POSE, wing=0.2)
    knock = L_(**dict(BASE_POSE, lean=60, head=-40, x=36, wing=0.9, jaw=1.0, sting=0.5))
    return [(knock, [], True), (R.lerp(knock, rest, 0.4), []), (R.lerp(knock, rest, 0.8), []), (rest, [])]


def down():
    rest = L_(**BASE_POSE, wing=0.2)
    roll = [L_(**dict(BASE_POSE, lean=72 + 4 * k, head=-62 + 6 * k, fk=40 + 18 * k, bk=44 + 18 * k, fs=14 + 18 * k, bs=8 + 18 * k,
                      fe=-6 + 10 * k, be=-4 + 10 * k, wing=max(0.0, 0.2 - 0.05 * k), sting=0.1 - 0.05 * k)) for k in range(6)]
    return [(rest, [])] + [(p, []) for p in roll] + [(roll[-1], [])]


def death():
    seq = down()
    out = [(p, fx) for p, fx in seq[:5]]
    last = seq[-1][0]
    for i, t in enumerate((0.0, 0.2, 0.4, 0.6, 0.8, 1.05)):
        out.append((dict(last, shadow=max(0, 1 - i * 0.18)), [], False, t))
    return out


LIB = {"idle": idle, "move": skitter, "fly": fly, "charge": charge, "sting": sting, "hit": hit, "down": down, "death": death}
ROWS = ["idle", "move", "fly", "charge", "sting", "hit", "down", "death"]
KIT = ["crown-of-hellfire"]
if __name__ == "__main__":
    K.FPS.update(sting=12)
    body, atlas = K.build("pit-locust", ROWS, LIB, KIT, {"melee": None, "ranged": None}, 30, events={"sting": {"hit": 3}})
    print(body.size, list(atlas["animations"]))
