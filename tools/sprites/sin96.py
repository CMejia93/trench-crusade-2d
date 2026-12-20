"""Sin Eater at 96 px, redesigned: the bloated body is fully cased in riveted iron, a great barred helm, and a caged
belly-maw behind iron bars. Only its Tenderiser Maul. Devour: it seizes a fallen model, lifts it, the belly cage
opens and swallows it, and it settles back chewing. Body base from mercs.py."""
import math
import kit as K
import mercs as MC
import praetor as R
import praetor34 as T
import praetor32 as Q
import praetor_grim as G

UID, NAME, BASE = "sin-eater", "Sin Eater", 50
ROWS_, LIB_, KIT_, DEF_, _, EV_ = MC.sin_eater()
IRON, IRON_HI, IRON_SH, IRON_MID = (100, 94, 96, 255), (176, 170, 172, 255), (42, 38, 44, 255), (76, 70, 74, 255)
RUST, LEATHER = (116, 58, 32, 255), (70, 46, 34, 255)
BLOODC = G.BLOOD
GOLD, GOLD_HI = (186, 146, 52, 255), (240, 206, 110, 255)
VICTIM, VICTIM_SH = (178, 162, 140, 255), (118, 104, 90, 255)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.8 * bd, 3.6 * bd, 5.6 * bw, 5.4 * bw
    T.poly(d, g, [B(D0, -2, W0), B(-D0, -2, W0), B(-D1, 17, W1), B(D1, 17, W1)], IRON)
    T.poly(d, g, [B(D0, -2, -W0), B(D0, -2, W0), B(D1, 17, W1), B(D1, 17, -W1)], IRON_SH)
    belly = g.s(B(D0 + 2.6, 6, 0))
    r = 11.5
    R.disc(d, belly, r, IRON_MID)                                            # iron-cased belly
    d.arc([belly[0] - r, belly[1] - r, belly[0] + r, belly[1] + r], 190, 290, fill=IRON_HI)
    d.arc([belly[0] - r, belly[1] - r, belly[0] + r, belly[1] + r], 20, 120, fill=IRON_SH)
    for a in range(0, 360, 40):                                              # rivets round the casing
        d.point((belly[0] + math.cos(math.radians(a)) * (r - 1.4), belly[1] + math.sin(math.radians(a)) * (r - 1.4)), fill=IRON_HI)
    maw = p.get("maw", 0.15)
    top, bot = g.s(B(D0 + 5.6, 12, 0)), g.s(B(D0 + 5.6, 1.0 - 3 * maw, 0))
    w = 2.6 + 4.6 * maw
    mid = (top[1] + bot[1]) / 2
    d.polygon([top, (top[0] + w, mid), bot, (top[0] - w, mid)], fill=(26, 6, 10, 255))   # the maw behind its cage
    for k in range(4):
        y = top[1] + (bot[1] - top[1]) * (k + 0.5) / 4
        d.point((top[0] - w * 0.6, y), fill=Q.BONE)
        d.point((top[0] + w * 0.6, y), fill=Q.BONE)
    bars = 1.0 - min(1.0, maw * 1.4)                                         # the cage bars swing open as it devours
    for k in (-1, 0, 1):
        x = top[0] + k * (2.2 + 4 * (1 - bars))
        d.line([(x, top[1] - 1), (x, bot[1] + 1)], fill=IRON_HI if bars > 0.3 else IRON, width=1)
    if maw > 0.5:
        d.point((top[0], mid), fill=BLOODC)
    T.line(d, g, [B(D1 + 0.3, 16, -W1 * 0.6), B(D1 + 0.3, 16, W1 * 0.6)], IRON_HI)
    T.seg(d, g, B(D1 + 0.4, 16, -W1 * 0.8), B(D0 + 0.4, 0, W0 * 0.7), 2.0, LEATHER)          # baldric
    for u, z in ((14, 4), (4, -5), (9, 6)):
        d.point(g.s(B(D1 + 0.5, u, z)), fill=RUST)
    T.poly(d, g, MC.ring(g, B(0, 17.6, 0), 3.8 * bd, 4.8 * bw), IRON)
    # APP-146 look brief (Mercenaries p.14): once mortal, undone by greed. Strings of hoarded coins and rings hang from its
    # collar over the iron (our choice of how to show the greed).
    for k in range(9):
        t = k / 8
        q = B(D1 + 0.6 + 2.0 * math.sin(t * math.pi), 16.0 - 7.5 * math.sin(t * math.pi), (-W1 * 0.75 + 1.5 * W1 * t))
        R.disc(d, g.s(q), 1.0, GOLD if k % 2 else GOLD_HI)
    for z, n in ((-W1 * 0.45, 3), (W1 * 0.35, 4)):                             # dangling purses of coin
        q = B(D1 + 1.0, 12.5, z)
        T.line(d, g, [q, T.v3add(q, (0.4, -1.6 * n, 0))], LEATHER)
        R.disc(d, g.s(T.v3add(q, (0.4, -1.6 * n - 1.2, 0))), 1.5, (122, 84, 40, 255))
        d.point(g.s(T.v3add(q, (0.6, -1.6 * n - 1.0, 0.4))), fill=GOLD_HI)
    if p.get("victim") is not None:
        victim(d, g, p)


def victim(d, g, p):
    """a limp fallen model carried in the far hand; 'victim' 0..1 = how far it has gone into the maw"""
    t = p["victim"]
    if t >= 1.0:
        return
    h = g.J["bhand"]
    s = 1.6 * (1.0 - 0.7 * t)
    head = T.v3add(h, (0.6, 1.6 * s, 0.6))
    hip = T.v3add(h, (2.0 * s, -6 * s, 1.6))
    T.seg(d, g, head, hip, 3.0 * s, VICTIM)
    R.disc(d, g.s(head), 2.0 * s, VICTIM)
    T.seg(d, g, hip, T.v3add(hip, (2 * s, -6 * s, 0.6)), 1.6 * s, VICTIM_SH)
    T.seg(d, g, hip, T.v3add(hip, (-1 * s, -6 * s, -0.6)), 1.6 * s, VICTIM_SH)
    T.seg(d, g, T.v3add(head, (0, -2 * s, 0)), T.v3add(head, (3 * s, -5 * s, 1)), 1.2 * s, VICTIM_SH)
    d.point(g.s(T.v3add(hip, (0.4, 2, 1))), fill=BLOODC)


def apron(d, g, p):
    B = g.body
    f0 = 3.9 * T.BD + 3.0
    sway = (p["fh"] + p["bh"]) * 0.05
    for k, z in enumerate((-3.0, 0.0, 3.0)):                                  # iron tassets
        q = [B(f0, -1, z * T.BW - 2.6), B(f0, -1, z * T.BW + 2.6), B(f0 + sway, -10, z * T.BW + 2.2), B(f0 + sway, -10, z * T.BW - 2.2)]
        T.poly(d, g, q, IRON if k != 1 else IRON_MID)
        T.line(d, g, q[:2], IRON_HI)
    hook = B(f0, -1, -4.6 * T.BW)
    T.seg(d, g, hook, T.v3add(hook, (0.4, -4, 0)), 1.0, IRON_HI)
    d.point(g.s(T.v3add(hook, (0.6, -4.4, 0))), fill=BLOODC)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    T.poly(d, g, MC.ring(g, T.v3add(g.J["neck"], (0, -1.5, 0)), 4.8, 6.0), IRON_SH)     # neck guard
    T.poly(d, g, [hp(-3.6, 5.6, -4.0), hp(4.4, 5.6, -4.0), hp(4.4, 5.6, 4.0), hp(-3.6, 5.6, 4.0)], IRON_MID)   # great helm, flat top
    R.disc(d, c, 4.8, IRON)
    T.poly(d, g, [hp(4.0, 5.4, -3.6), hp(4.0, 5.4, 3.6), hp(4.6, -4.6, 3.2), hp(4.6, -4.6, -3.2)], IRON)
    T.line(d, g, [hp(4.2, 5.4, -3.6), hp(4.2, 5.4, 3.6)], IRON_HI)
    for z in (-2.0, -0.7, 0.7, 2.0):                                          # barred visor
        T.line(d, g, [hp(4.8, 2.2, z), hp(4.8, -3.2, z)], IRON_SH)
    for z in (-1.3, 1.3):
        d.point(g.s(hp(4.9, 0.6, z)), fill=(255, 210, 60, 255))
    d.point(g.s(hp(4.8, 4.0, 2.6)), fill=RUST)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 4.8 * lw, IRON if near else IRON_SH, IRON_HI if near else None)
    T.limb(d, g, el, hd, 4.2 * lw, IRON_MID if near else IRON_SH, IRON_HI if near else None)
    R.disc(d, g.s(el), 2.6 * lw, IRON_SH)
    R.disc(d, g.s(hd), 2.6 * lw, IRON_SH)
    R.disc(d, g.s(sh), (5.0 if near else 4.2) * lw, IRON if near else IRON_SH)
    if near:
        c = g.s(sh)
        d.arc([c[0] - 5 * lw, c[1] - 5 * lw, c[0] + 5 * lw, c[1] + 5 * lw], 190, 290, fill=IRON_HI)
        d.point((c[0] + 1, c[1] + 2), fill=RUST)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 6.0 * lw, IRON if near else IRON_SH, IRON_HI if near else None)
    T.limb(d, g, kn, an, 5.2 * lw, IRON_MID if near else IRON_SH, None)
    R.disc(d, g.s(kn), 3.0 * lw, IRON_HI if near else IRON)
    T.seg(d, g, T.v3add(an, (-2, 0.6, 0)), T.v3add(an, (4.4, 0.2, 0)), 3.8 * lw, IRON_SH)


T.torso, T.loincloth, T.head, T.arm, T.leg = torso, apron, head, arm, leg


def devour():
    rest = K.UP(**K.UREST)
    reach = K.UP(lean=34, head=-10, fh=22, fk=26, bh=-16, bk=20, fs=20, fe=40, wa=50, bs=60, be=6, maw=0.3)
    grab = dict(reach, lean=40, bs=30, be=20, maw=0.5, victim=0.0)
    lift = K.UP(lean=8, head=-16, fh=12, fk=14, bh=-14, bk=14, fs=20, fe=40, wa=50, bs=120, be=40, maw=0.9, victim=0.0)
    over = dict(lift, bs=110, be=70, maw=1.0, victim=0.25)
    stuff = K.UP(lean=16, head=-4, fh=12, fk=14, bh=-14, bk=14, fs=20, fe=40, wa=50, bs=70, be=95, maw=1.0, victim=0.55)
    gulp = dict(stuff, maw=0.8, victim=0.9)
    chew1 = dict(stuff, bs=40, be=60, maw=0.2, victim=None)
    chew2 = dict(chew1, maw=0.5)
    return [(rest, []), (reach, []), (grab, [("blood", 0)]), (lift, []), (over, []), (stuff, [("blood", 0)]),
            (gulp, [("blood", 1)]), (chew1, []), (chew2, []), (chew1, []), (rest, [])]


LIB = dict(LIB_, devour=devour)
BASE_ROWS = ["idle", "move", "charge", "devour", "hit", "down", "death"]
WEAPONS = ["tenderiser-maul"]
DEFAULT = {"melee": "tenderiser-maul", "ranged": None}
EVENTS = {"devour": {"seize": 2, "devour": 6}, "fight2h": {"hit": 3}}
