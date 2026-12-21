"""APP-146: the rest of the Court drawn again from the book's descriptions (Christian, 2026-12-21: "you can be creative and deviate as
much from the actual sprites as long as you follow the character's descriptions"). Same method as redraw_court.py, at 128 px only.
  Praetor        winged demon commander and magistrate: black-and-gold collar, chain of office, a judge's crimson mantle
  Sorcerer       a floating robe that never touches the ground, three heads, four arms, a last pair of ragged angel wings
  Hell Knights   silent champions in infernal iron, each under its own ever-burning banner
  Sin Eater      a bloated giant whose gut is an iron cage with teeth, holding what it devoured
  Wretched       a gaunt captive: blindfold, iron collar, broken chain, brand
  Goetic Warlock a priest's living skeleton welded into rune-stamped armour, burning inside, with great iron claws"""
import math
import bake as B
import detail as D
import praetor as R
import praetor34 as T
from detail import px, ln, sheet
from redraw_court import (BLOOD, BONE, BONE_SH, DARK, FIRE, FIRE_HI, GOLD, GOLD_HI, GOLD_SH, IRON, IRON_HI, IRON_SH, blob, curve, dim, flame,
                          limb, local, replace, strand, tufts)

RED, RED_HI, RED_SH = (140, 28, 34, 255), (190, 56, 48, 255), (82, 16, 28, 255)
SKULL, SKULL_SH = (222, 212, 184, 255), (158, 144, 118, 255)


def joints(g, s, *names):
    return [g.s(g.J[s + n]) for n in names]


def hand(d, c, ang, n, col, claw=None):
    """a hand open at ang (screen degrees), fingers n long"""
    f = local(c, ang)
    for y in (-1.6, 0, 1.6):
        R.seg(d, f(0.4, y * 0.7), f(n, y * 1.5), 1.2, col)
        if claw:
            px(d, f(n + 0.6, y * 1.6), claw, 2, 1)
    R.disc(d, c, 2.0, col)


def aim(a, b):
    return math.degrees(math.atan2(b[1] - a[1], b[0] - a[0]))


def skull(d, P, col=SKULL, sh=SKULL_SH, eye=FIRE_HI, jaw=0.4):
    """a human skull in three-quarter view in the frame P, about 9 units tall"""
    blob(d, [P(*q) for q in ((0.4, -2.6), (4, -2.8), (3.4, -5.2 - jaw), (0.8, -5 - jaw))], sh)
    blob(d, [P(*q) for q in ((-4.2, 0.8), (-2.8, 4.4), (1.4, 5), (4.2, 2.8), (4.8, 0), (4, -2.8), (0.8, -3), (-0.6, -2), (-3.4, -2))], col)
    for x in (1.2, 3.8):
        R.disc(d, P(x, 0.4), 1.15, DARK)
        px(d, P(x, 0.6), eye, 1, 1)
    px(d, P(2.8, -1.3), DARK, 1, 2)
    for x in (1.2, 2.2, 3.2):
        px(d, P(x, -3.2), sh)


def bat(d, root, flip, elev, size, memb, memb_sh, bone):
    """a leathery wing in the picture plane: flip 1 spreads to the left, -1 to the right"""
    e = math.radians(elev)
    at = lambda c, a, n: (c[0] - flip * math.cos(a) * n, c[1] - math.sin(a) * n)
    W = at(root, e, size * 0.5)
    tips = [at(W, e + math.radians(a), size * n) for a, n in ((24, 0.46), (-14, 0.72), (-52, 0.74), (-92, 0.62))]
    edge = [tips[0]]
    for a, b in zip(tips, tips[1:] + [(root[0] - flip * 1, root[1] + size * 0.3)]):
        m = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
        edge += [(m[0] + (W[0] - m[0]) * 0.32, m[1] + (W[1] - m[1]) * 0.32), b]
    d.polygon([root, W] + edge, fill=memb)
    for a, b in zip(tips[1:], tips[2:]):                                         # every other panel in shade
        m = ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
        d.polygon([W, b, (m[0] + (W[0] - m[0]) * 0.32, m[1] + (W[1] - m[1]) * 0.32)], fill=memb_sh)
    for t in tips:
        strand(d, [W, ((W[0] + t[0]) / 2, (W[1] + t[1]) / 2 - 0.8), t], 1.7, 0.7, bone)
    limb(d, root, W, 3.6, 2.2, bone)
    d.polygon([(W[0] - 1, W[1]), (W[0] - flip * 1.5, W[1] - 5), (W[0] + 1.2, W[1] - 0.5)], fill=BONE)


def feather_wing(d, root, flip, elev, size, col, sh):
    """a ragged feathered wing: long separate quills, some missing"""
    e = math.radians(elev)
    at = lambda c, a, n: (c[0] - flip * math.cos(a) * n, c[1] - math.sin(a) * n)
    W = at(root, e, size * 0.45)
    for k in range(9):
        t = k / 8
        c = (root[0] + (W[0] - root[0]) * (1 - t), root[1] + (W[1] - root[1]) * (1 - t))
        n = size * (0.72 - 0.42 * t) * (0.6 if k in (3, 6) else 1)
        strand(d, [c, at(c, e - math.radians(14 + 62 * t), n * 0.6), at(c, e - math.radians(30 + 66 * t), n)], 3.4, 0.8, col if k % 2 else sh)
    limb(d, root, W, 3.2, 2.2, sh)


# ---------- Praetor ----------
@sheet("praetor")
def praetor():
    B.BARE.add("praetor")                                                         # the wings rise above the horns
    F, F_HI, F_SH = (112, 48, 74, 255), (152, 74, 96, 255), (70, 30, 54, 255)
    MEMB, MEMB_SH = (92, 30, 48, 255), (62, 20, 40, 255)
    HOOF = (34, 28, 38, 255)

    def leg(d, g, s):
        hp, kn, hk, an = joints(g, s, "hp", "kn", "hk", "an")
        limb(d, hk, an, 3.4, 3.2, F_SH)
        f = local(an, 0)
        d.polygon([f(-2.6, -1.6), f(-1.8, 2.4), f(2.4, 2.4), f(4.6, -1.6)], fill=HOOF)
        limb(d, kn, hk, 5.4, 3.4, F)
        tufts(d, [D.at(kn, hk, t) for t in (0.5, 0.75, 1.0)], 3.4, -0.9, 0.5, F_SH)
        limb(d, hp, kn, 9.0, 5.6, F, 1.2)
        R.disc(d, kn, 2.6, GOLD_SH)
        R.disc(d, kn, 1.6, GOLD)

    def arm(d, g, s, col):
        sh, el, hd = joints(g, s, "sh", "el", "hand")
        limb(d, sh, el, 6.6, 4.8, col, 1.2)
        limb(d, el, hd, 5.6, 3.8, col)
        R.seg(d, D.at(el, hd, 0.4), D.at(el, hd, 0.78), 4.8, HOOF)                # a black bracer rimmed in gold
        D.bands(d, g, g.J[s + "el"], g.J[s + "hand"], (0.34, 0.88), 5.0, GOLD)
        hand(d, hd, aim(el, hd), 3.6, col, BONE)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        up, w = p["lean"] < 55, p.get("wing", 0.6)
        beat = 18 + 48 * w
        back = p.get("wback", 0) >= 0.5
        if not p.get("_bare"):
            with dim(d):
                bat(d, S(1, 16), -1, beat + 14, 33, MEMB, MEMB_SH, F)
            bat(d, S(-3, 16), 1, beat, 37, MEMB, MEMB_SH, F)
        sw = 2 * math.sin(fi * 0.8)
        r = S(-3.5, 1)
        strand(d, [r, (r[0] - 6, r[1] + 7), (r[0] - 13, r[1] + 11 + sw), (r[0] - 19, r[1] + 5 + sw)], 3.4, 1.2, F_SH)       # tail with a spade
        t = (r[0] - 19, r[1] + 5 + sw)
        d.polygon([(t[0] + 2, t[1] + 2.4), (t[0] - 1.6, t[1] - 5), (t[0] - 4, t[1] + 1.6)], fill=F_SH)
        if back:
            arm(d, g, "f", F)
        with dim(d):
            arm(d, g, "b", F)
            leg(d, g, "b")
        leg(d, g, "f")
        blob(d, [S(*q) for q in ((4, -1), (4.6, 6), (8, 13), (7, 18.6), (0, 21.5), (-7.4, 19), (-8.4, 13), (-5, 5), (-4.6, -1.5), (0, -3))], F)
        blob(d, [S(*q) for q in ((7.4, 13.4), (4, 16.6), (-1.4, 14.6), (-0.4, 11), (4, 10))], F_HI)           # chest
        for u in (3, 6, 8.6):
            ln(d, [S(-0.4, u), S(4.2, u - 0.4)], F_SH)
        # a judge's sash and tabard in crimson and gold
        sway = (p["fh"] + p["bh"]) * 0.05
        d.polygon(curve([S(-5, 1.4), S(0, -1), S(5, 1)], closed=False) + [S(5.6 + sway, -13), S(3.6 + sway, -16), S(1.4 + sway, -13), S(-0.8 + sway, -16.5), S(-3.4 + sway, -12)], fill=RED)
        ln(d, [S(1.2, -1), S(1.2 + sway, -11)], GOLD)
        ln(d, curve([S(-5, 1.6), S(0, -0.8), S(5, 1.2)], closed=False), GOLD_HI)
        # mantle and the chain of office with the seal of its lord
        blob(d, [S(*q) for q in ((7.6, 18), (4, 21.4), (-4, 22.4), (-9.6, 19.6), (-11, 13), (-7.6, 11.6), (-3, 16), (3, 17))], RED)
        ln(d, curve([S(-10.6, 13), S(-7.6, 12), S(-3, 16), S(3, 17), S(7.4, 18)], closed=False), GOLD_HI)
        ln(d, curve([S(-3, 17), S(1.4, 10.6), S(6.4, 17)], closed=False), GOLD_HI)
        R.disc(d, S(1.8, 10.4), 2.1, GOLD)
        px(d, S(1.6, 10.8), RED_HI, 2, 2)
        # the high collar stands behind the head
        d.polygon([S(-6, 20), S(-10, 30.5), S(-5, 28), S(-2.6, 33), S(0.4, 28), S(6, 20)], fill=HOOF)
        ln(d, [S(-6, 20), S(-10, 30.5), S(-5, 28), S(-2.6, 33), S(0.4, 28)], GOLD)
        c = g.s(g.J["head"])
        P = local((c[0] + 1, c[1] + 0.5), (p["lean"] + p["head"]) * 0.8)
        q = lambda *a: [P(*x) for x in a]
        strand(d, q((0.4, 3.6), (1.6, 9.4), (-1.6, 13.6), (-6.6, 14.6)), 3.0, 0.7, BONE_SH)
        limb(d, S(0, 19), c, 6.6, 6, F)
        op = 1.6 if p.get("snarl") else 0
        blob(d, q((0.6, -2.4), (4.6, -2.6), (4.4, -5.4 - op), (2, -7 - op), (-1.6, -3.4)), F_SH)                 # jaw with a long chin
        blob(d, q((-4.6, 0), (-3.4, 4.4), (1, 5.4), (4.2, 3.4), (5, 1.2), (6.8, -1), (5.2, -2.4), (2, -3), (-1.4, -4), (-4, -3.4)), F)
        if op:
            ln(d, [P(2.4, -3), P(4.8, -3)], BONE)
        d.polygon(q((0.8, 3), (5, 1.8), (4.6, 0.9), (1.4, 1.2)), fill=DARK)                # scowling brow
        px(d, P(2.4, 1.5), FIRE_HI, 3, 1)
        strand(d, q((-1.6, 3.4), (-3, 8.4), (-7.4, 11.4), (-12.6, 9.6)), 3.6, 0.8, BONE)
        for t in ((-2.4, 6.4), (-5, 9.8), (-8.4, 10.6)):
            px(d, P(*t), BONE_SH, 1, 2)
        ln(d, q((-4.2, 3), (0.6, 4.8), (4.2, 3.2)), GOLD_HI)                                # a commander's circlet
        d.polygon(q((-4.4, 0.8), (-9, 2.6), (-4.2, -1.6)), fill=F_HI)                       # ear
        if not back:
            arm(d, g, "f", F_HI)
            c = g.s(g.J["fsh"])
            blob(d, [(c[0] - 5, c[1] + 2), (c[0] - 4, c[1] - 4), (c[0] + 2, c[1] - 5), (c[0] + 5, c[1] + 0.6), (c[0], c[1] + 3.6)], HOOF)
            ln(d, curve([(c[0] - 4.8, c[1] + 2), (c[0], c[1] + 3.2), (c[0] + 4.6, c[1] + 0.6)], closed=False), GOLD_HI)
            d.polygon([(c[0] - 3, c[1] - 3), (c[0] - 5.6, c[1] - 9), (c[0], c[1] - 4.4)], fill=GOLD)

    replace(body)


# ---------- Sorcerer ----------
@sheet("sorcerer")
def sorcerer():
    ROBE, ROBE_HI, ROBE_SH = (66, 42, 88, 255), (104, 70, 126, 255), (40, 24, 58, 255)
    SKIN, SKIN_SH = (178, 164, 172, 255), (124, 108, 126, 255)
    FTH, FTH_SH = (92, 88, 104, 255), (58, 54, 70, 255)

    def arm(d, a, e, h, sleeve):
        limb(d, e, h, 3.0, 2.2, SKIN)
        m = D.at(e, h, 0.42)
        limb(d, a, e, 4.6, 5.4, sleeve)
        d.polygon([D.at(a, e, 0.6), (m[0] + 1.4, m[1] - 1.8), (m[0] - 0.6, m[1] + 7), (e[0] - 2.4, e[1] + 4)], fill=sleeve)      # hanging cuff
        ln(d, [(m[0] + 1.4, m[1] - 1.6), (m[0] - 0.6, m[1] + 6.6)], GOLD)
        hand(d, h, aim(e, h), 3.8, SKIN)

    def fireball(d, c, r, fi, k):
        R.disc(d, c, r, FIRE)
        flame(d, (c[0], c[1] - r * 0.4), r * 2.4, fi, k)
        R.disc(d, c, r * 0.55, FIRE_HI)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        up = p["lean"] < 45
        w = p.get("wing", 0.5)
        back = p.get("wback", 0) >= 0.5
        cast = p.get("sigil", 0)
        with dim(d, 0.8):
            feather_wing(d, S(1, 15), -1, 34 + 34 * w, 27, FTH, FTH_SH)
        feather_wing(d, S(-3, 15), 1, 26 + 34 * w, 31, FTH, FTH_SH)
        if back:
            arm(d, *joints(g, "f", "sh", "el", "hand"), ROBE)
        # the grown pair of arms, lifted with fire in the palms
        bob = 1.2 * math.sin(fi * 0.8)
        far, near_ = S(3, 17), S(-4, 17)
        fe, fh = (far[0] + 11, far[1] + 1), (far[0] + 18, far[1] - 9 + bob)
        ne, nh = (near_[0] - 11, near_[1] + 1), (near_[0] - 18, near_[1] - 9 - bob)
        with dim(d):
            arm(d, *joints(g, "b", "sh", "el", "hand"), ROBE)
            if up:
                arm(d, far, fe, fh, ROBE)
        if up:
            arm(d, near_, ne, nh, ROBE_SH)
            for k, c in enumerate((fh, nh)):
                fireball(d, (c[0], c[1] - 5), 2.0 + 1.0 * cast, fi, k * 2)
        # the robe: it narrows to torn ribbons that hang above the ground
        h = S(0, 0)
        if up:
            sway = 1.6 * math.sin(fi * 0.7) - p["lean"] * 0.12
            for k, (x, n) in enumerate(((-7, 20), (-3.6, 25), (0.4, 28), (4, 24), (7.4, 19))):                     # ribbons
                strand(d, [(h[0] + x * 0.9, h[1] + 5), (h[0] + x * 1.15 + sway * 0.4, h[1] + n * 0.62), (h[0] + x * 0.8 + sway * (1 + k % 2), h[1] + n)], 6.4, 0.8, ROBE_SH if k % 2 else ROBE)
            blob(d, [S(-5, 6), S(5, 6), (h[0] + 8.4, h[1] + 6), (h[0] + 8.8, h[1] + 13), (h[0] + 2, h[1] + 11), (h[0] - 4, h[1] + 13), (h[0] - 9.6, h[1] + 12), (h[0] - 8, h[1] + 4)], ROBE)
            for x in (-4, 1, 5):
                ln(d, [(h[0] + x * 0.6, h[1]), (h[0] + x * 1.2, h[1] + 11)], ROBE_SH)
        else:
            for s in ("b", "f"):
                hp, kn, an = joints(g, s, "hp", "kn", "an")
                limb(d, hp, kn, 9, 7, ROBE)
                limb(d, kn, an, 7, 4, ROBE_SH)
        blob(d, [S(*q) for q in ((5, 1), (5, 8), (8, 15), (6, 20), (-1, 21.6), (-7.4, 19), (-8, 13), (-5, 6), (-5.4, 0), (0, -2))], ROBE)
        d.polygon([S(4.8, 18), S(0.4, 18.4), S(-0.6, 3), S(3.6, -7), S(5, 3)], fill=RED)                       # a stole of hell's gospel
        for u in (15, 12, 9, 6, 3, 0):
            ln(d, [S(0.8, u), S(4, u - 0.2)], GOLD_HI if u % 2 else GOLD_SH)
        ln(d, curve([S(-5.4, 2), S(0, 0), S(5, 2)], closed=False), GOLD)
        c = g.s(g.J["head"])
        t = (p["lean"] + p["head"]) * 0.7
        # two lesser heads grown from the neck, chanting
        op = 0.6 + 0.8 * abs(math.sin(fi * 0.9))
        for dx, dy, fl, dm in ((10.4, 3.4, 1, 0.86), (-9.6, 2.6, -1, 1.0)):
            with dim(d, dm):
                P = local((c[0] + dx, c[1] + dy), t, 0.92, fl)
                limb(d, S(0, 18), P(-1, -3), 5, 4.4, SKIN_SH)
                blob(d, [P(*q) for q in ((-4, 0), (-2.8, 4.2), (1.4, 4.6), (4, 2.4), (4.6, -0.6), (3.6, -4.4 - op), (0.8, -5.4 - op), (-2, -3))], SKIN)
                blob(d, [P(*q) for q in ((1.4, -2), (3.8, -2), (3.4, -3 - op * 1.8), (1.8, -3 - op * 1.8))], DARK)
                d.polygon([P(-3.6, 2.4), P(4.4, 2), P(4.6, 0), P(-3.8, 0.2)], fill=RED_SH)                       # blindfolded
        limb(d, S(0, 19), c, 6, 5, ROBE_SH)
        P = local((c[0], c[1] - 3.5), t, 1.12)
        # the ruling head: a horned beast's skull under a hood
        blob(d, [P(*q) for q in ((-5.6, -5), (-5.8, 2), (-2, 6), (2, 5), (3, 1), (0, -6))], ROBE_HI)
        for pts, col in (([(1.6, 3.6), (4.6, 8), (3.6, 13), (7, 16)], BONE_SH), ([(-1.6, 4), (-4, 8.4), (-2.6, 13), (-6.6, 16)], BONE)):
            strand(d, [P(*q) for q in pts], 2.8, 0.7, col)
        blob(d, [P(*q) for q in ((-2.4, 3.6), (1.4, 4.6), (4, 2.6), (5.4, -2), (6.8, -5.8), (4.8, -7.4), (2.4, -5), (-0.6, -2.4))], SKULL)
        R.disc(d, P(1.6, 0.6), 1.4, DARK)
        px(d, P(1.4, 1), FIRE_HI if not p.get("eye") else (255, 250, 220, 255), 2, 2)
        px(d, P(5.4, -4.8), DARK, 1, 2)
        if up:
            flame(d, P(0, 5), 5, fi, 5)
        if not back:
            arm(d, *joints(g, "f", "sh", "el", "hand"), ROBE_HI)

    replace(body)


# ---------- Hell Knights ----------
@sheet("hell-knight-a", "hell-knight-b", "hell-knight-c")
def hell_knight():
    B.BARE.update(("hell-knight-a", "hell-knight-b", "hell-knight-c"))            # the banner stands above the head
    import hk96 as H
    PL, PL_HI, PL_SH = (66, 64, 80, 255), (120, 120, 140, 255), (38, 36, 50, 255)
    CLOTH, CLOTH_SH = {"a": (RED, RED_SH), "b": ((62, 52, 84, 255), (38, 32, 54, 255)), "c": ((184, 170, 146, 255), (132, 116, 100, 255))}[H.V]
    HOT = (232, 96, 28, 255)

    def plate(d, a, b, w0, w1, col=PL):
        limb(d, a, b, w0, w1, col, 1.05)
        ln(d, [D.at(a, b, 0.25), D.at(a, b, 0.75)], HOT)                          # the fire shows at the seams

    def leg(d, g, s):
        hp, kn, an = joints(g, s, "hp", "kn", "an")
        plate(d, hp, kn, 9.4, 7.2)
        f = local(an, 0)
        blob(d, [f(-3.6, -1.8), f(-3, 3), f(1, 4), f(5, 1), f(8, -1.8)], PL_SH)
        plate(d, kn, an, 7.4, 6.4)
        d.polygon([(kn[0] - 3.4, kn[1] + 1), (kn[0] + 1, kn[1] - 4.4), (kn[0] + 5, kn[1] + 0.4), (kn[0] + 0.8, kn[1] + 4)], fill=PL_HI)

    def arm(d, g, s, near_):
        sh, el, hd = joints(g, s, "sh", "el", "hand")
        plate(d, sh, el, 7.0, 5.8)
        plate(d, el, hd, 6.4, 5.4)
        R.disc(d, el, 2.8, PL_SH)
        R.disc(d, hd, 2.8, PL_SH)
        c = sh
        blob(d, [(c[0] - 7, c[1] + 3), (c[0] - 6.4, c[1] - 4), (c[0], c[1] - 7), (c[0] + 6, c[1] - 3), (c[0] + 6, c[1] + 2.4), (c[0], c[1] + 5)], PL)
        ln(d, curve([(c[0] - 6.6, c[1] + 3), (c[0], c[1] + 4.6), (c[0] + 5.6, c[1] + 2.4)], closed=False), GOLD_SH if H.V == "c" else PL_HI)
        for x, n in ((-3.4, 6), (1, 5)):
            d.polygon([(c[0] + x - 1.6, c[1] - 4.6), (c[0] + x - 1.6, c[1] - 5 - n), (c[0] + x + 1.8, c[1] - 5)], fill=PL_HI)

    def banner(d, S, fi, up):
        """the ever-burning banner on the back: its free edge is always on fire and never burns away"""
        a, b = S(-6, 6), S(-9.5, 47 if up else 30)
        R.seg(d, a, b, 1.5, (92, 66, 48, 255))
        w = [1.4 * math.sin(fi * 0.9 + k) for k in range(4)]
        top, n = (b[0], b[1] + 2), 22
        x0, x1, x2 = top[0], top[0] - 9, top[0] - 18
        tail = {"a": [(x2 + w[2], top[1] + n), (x1 + 1, top[1] + n - 5), (x0, top[1] + n + 1)],                  # swallowtail
                "b": [(x2 + w[2] + 1, top[1] + n - 3), (x1 - 2, top[1] + n + 3), (x1 + 2, top[1] + n - 2), (x0, top[1] + n + 2)],
                "c": [(x2 + w[2], top[1] + n - 6), (x0, top[1] + n + 2)]}[H.V]
        for k in range(5):                                                         # flames along the free edge, behind the cloth
            flame(d, (x2 + w[2] * k / 4 + 1.4, top[1] + 4 + k * 4.4), 7.0, fi, k)
        d.polygon([top, (x1, top[1] + w[0]), (x2 + w[1], top[1] + 1)] + tail, fill=CLOTH)
        d.polygon([(x1 - 1, top[1] + 2 + w[0]), (x1 + 1.4, top[1] + 2 + w[0]), (x1 + 1, top[1] + n - 5), (x1 - 2, top[1] + n - 6)], fill=CLOTH_SH)
        c = (x1 - 0.4, top[1] + 9)
        if H.V == "a":                                                             # a serpent's ring, a skull, a crown
            D.rim(d, c, 4.0, 0, 300, GOLD_HI)
            px(d, (c[0] + 3.2, c[1] - 2.2), GOLD_HI, 3, 2)
        elif H.V == "b":
            R.disc(d, c, 3.2, SKULL)
            px(d, (c[0] - 1.2, c[1] - 0.2), DARK, 1, 2)
            px(d, (c[0] + 0.8, c[1] - 0.2), DARK, 1, 2)
        else:
            d.polygon([(c[0] - 3, c[1] + 2), (c[0] - 3.4, c[1] - 2), (c[0] - 1.4, c[1]), (c[0], c[1] - 3), (c[0] + 1.4, c[1]), (c[0] + 3.4, c[1] - 2), (c[0] + 3, c[1] + 2)], fill=RED_SH)
        for k in range(3):
            flame(d, (x0 - 3.4 - k * 5.8, top[1] + n + 0.6 - k), 4.2, fi, k + 6)
        d.polygon([(b[0] - 1.6, b[1] + 1), (b[0], b[1] - 5), (b[0] + 1.6, b[1] + 1)], fill=PL_HI)

    def helm(d, g, p, fi):
        c = g.s(g.J["head"])
        P = local((c[0] + 0.6, c[1] + 0.8), (p["lean"] + p["head"]) * 0.8, 1.05)
        q = lambda *a: [P(*x) for x in a]
        if H.V == "a":                                                             # a blank great helm, two sweeping horns
            strand(d, q((2, 3.4), (6.6, 6), (8.4, 11), (6.4, 15.6)), 3.0, 0.7, BONE_SH)
            blob(d, q((-5, -4.4), (-5.2, 2.4), (-2.4, 5.8), (2, 6), (4.6, 3), (5.4, -1), (4.4, -6), (0, -6.6)), PL)
            d.polygon(q((0.4, 1.8), (5.4, 1.4), (5.4, 0.2), (0.4, 0.4)), fill=HOT)
            px(d, P(2.8, 1.2), FIRE_HI, 3, 1)
            ln(d, q((2.8, 5.4), (3, -5.8)), PL_HI)
            for y in (-1.8, -3.2, -4.6):
                px(d, P(3.9, y), DARK)
                px(d, P(1.4, y), DARK)
            strand(d, q((-2.4, 3.6), (-7, 5.6), (-9.8, 10.4), (-8.4, 15.6)), 3.6, 0.8, BONE)
        elif H.V == "b":                                                           # a bone visor under a crown of iron spikes
            for x, n in ((-4, 8), (-1.6, 10), (1, 10.6), (3.4, 9)):
                d.polygon(q((x - 1.2, 3.4), (x - 0.4, n + 2), (x + 1.4, 3.4)), fill=PL_HI)
            blob(d, q((-5, -4.4), (-5.2, 2.4), (-2.4, 5.4), (2, 5.4), (4.4, 3), (4.4, -4), (0, -6.6)), PL)
            skull(d, local(P(0.8, -0.4), (p["lean"] + p["head"]) * 0.8, 1.0), eye=FIRE)
            ln(d, q((-5, 3.4), (4.4, 3.8)), GOLD)
        else:                                                                      # an open helm, the skull within on fire
            strand(d, q((0, 5), (-3.6, 9), (-9, 10.4), (-14, 7.6), (-16, 3.6)), 4.6, 1.0, (168, 78, 34, 255))    # a long rust crest
            blob(d, q((-5.4, -5), (-5.6, 2.4), (-2.6, 6.4), (2.4, 6), (4.6, 3.4), (1.6, 2.8), (0, -1), (1, -6.4), (-2, -7)), PL)
            if p["lean"] < 45:
                flame(d, P(2.4, 1.6), 9, fi, 3)
            skull(d, local(P(1.4, -1), (p["lean"] + p["head"]) * 0.8, 0.9), eye=FIRE_HI)
            ln(d, curve(q((4.6, 3.6), (1.4, 3), (-0.6, -1), (0.6, -6)), closed=False), GOLD)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        back = p.get("wback", 0) >= 0.5
        if not p.get("_bare"):
            banner(d, S, fi, p["lean"] < 45)
        if back:
            arm(d, g, "f", True)
        with dim(d):
            arm(d, g, "b", False)
            leg(d, g, "b")
        leg(d, g, "f")
        blob(d, [S(*q) for q in ((6, -1), (6.4, 5), (9.4, 12), (8, 18), (0, 20.8), (-8.4, 18.4), (-9.6, 12), (-6.4, 5), (-6.4, -1), (0, -3))], PL)
        blob(d, [S(*q) for q in ((9, 12), (7, 17.6), (1.6, 17.6), (0.6, 11), (4, 8.4))], PL_HI)
        blob(d, [S(*q) for q in ((7.6, 12.6), (6, 16), (2.6, 16.2), (1.8, 11.6), (4, 9.8))], PL)
        for a, b in (((4.4, 15.4), (3.6, 11)), ((6.6, 14), (5, 10.4))):              # cracks glowing with the fire inside
            ln(d, [S(*a), S((a[0] + b[0]) / 2 - 1, (a[1] + b[1]) / 2), S(*b)], HOT)
        for u in (2.4, 5.4):
            ln(d, curve([S(-6.6, u + 1), S(0, u - 0.8), S(6.4, u + 0.4)], closed=False), PL_HI)
        sway = (p["fh"] + p["bh"]) * 0.05
        d.polygon([S(-3.4, 0), S(4.6, 0), S(5.4 + sway, -13), S(3 + sway, -11), S(1 + sway, -15), S(-1.4 + sway, -11.4), S(-3.6 + sway, -13)], fill=CLOTH)
        d.polygon([S(0.4, -1), S(1.4, -1), S(1.8 + sway, -12), S(0.4 + sway, -12)], fill=CLOTH_SH)
        ln(d, curve([S(-6.4, 0.6), S(0, -1), S(6, 0.6)], closed=False), GOLD)
        if H.V == "b":                                                             # chains across the breast
            for k in range(8):
                px(d, S(-6 + k * 1.7, 16 - k * 1.5), PL_HI if k % 2 else GOLD, 2, 1)
        limb(d, S(0, 18), g.s(g.J["head"]), 8, 7, PL_SH)
        helm(d, g, p, fi)
        if not back:
            arm(d, g, "f", True)

    replace(body)


# ---------- Sin Eater ----------
@sheet("sin-eater")
def sin_eater():
    FL, FL_HI, FL_SH = (166, 138, 122, 255), (200, 172, 150, 255), (114, 86, 86, 255)
    PL, PL_HI, PL_SH = (88, 84, 92, 255), (142, 138, 146, 255), (52, 48, 60, 255)
    HIDE_ = (74, 46, 42, 255)

    def leg(d, g, s):
        hp, kn, an = joints(g, s, "hp", "kn", "an")
        limb(d, hp, kn, 11, 9, HIDE_)
        f = local(an, 0)
        blob(d, [f(-4, -1.8), f(-3.4, 3), f(1.4, 4), f(6, 1), f(7.6, -1.8)], PL_SH)
        limb(d, kn, an, 8.6, 7.6, PL)
        D.bands(d, g, g.J[s + "kn"], g.J[s + "an"], (0.2, 0.8), 7.4, PL_HI)

    def arm(d, g, s, col):
        sh, el, hd = joints(g, s, "sh", "el", "hand")
        limb(d, sh, el, 10, 8, col, 1.2)
        limb(d, el, hd, 9, 6.6, col, 1.15)
        R.seg(d, D.at(el, hd, 0.5), D.at(el, hd, 0.85), 7.4, PL)
        D.bands(d, g, g.J[s + "el"], g.J[s + "hand"], (0.44, 0.92), 7.6, PL_HI)
        hand(d, hd, aim(el, hd), 5, col)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        maw = p.get("maw", 0.12 + 0.08 * math.sin(fi * 0.8))
        back = p.get("wback", 0) >= 0.5
        if back:
            arm(d, g, "f", FL)
        with dim(d):
            arm(d, g, "b", FL)
            leg(d, g, "b")
        leg(d, g, "f")
        # a mountain of flesh: the gut hangs over the belt
        blob(d, [S(*q) for q in ((9, -5), (15, 1), (15.6, 8), (11.6, 15), (6, 20), (-3, 23), (-11, 20.6), (-14, 12), (-12, 2), (-7, -5), (1, -7))], FL)
        blob(d, [S(*q) for q in ((-7, -5), (-12, 2), (-14, 12), (-13, 16), (-10, 6), (-4, -1), (6, -4), (9, -5), (1, -7))], FL_SH)
        # the cage: a mouth as wide as the belly, barred with iron, teeth above and below
        o = 2.4 * maw
        blob(d, [S(*q) for q in ((13.4, 4), (12, 10.6 + o), (6, 13 + o), (-0.6, 11 + o), (-3, 5), (0, -1 - o), (6, -3 - o), (11.6, -1.4 - o))], BLOOD)
        blob(d, [S(*q) for q in ((12.2, 4.4), (10.8, 9.4 + o), (6, 11.4 + o), (0.6, 9.6 + o), (-1.4, 5), (1, 0.6 - o), (6, -1.2 - o), (10.6, 0 - o))], DARK)
        v = p.get("victim", 1.0)
        if v is None or v >= 0.5:                                                  # the devoured, reaching out
            c = S(5.6, 5.4)
            R.disc(d, c, 2.6, SKULL_SH)
            px(d, (c[0] - 0.6, c[1] - 0.6), DARK, 1, 2)
            px(d, (c[0] + 1.2, c[1] - 0.6), DARK, 1, 2)
            px(d, (c[0], c[1] + 1.2), DARK, 2, 1)
            for x, y in ((2, 3.4), (9.6, 4)):
                R.seg(d, S(5.6, 1.4), S(x, y), 1.4, SKULL_SH)
        elif p.get("bhand_victim", True) and v is not None:                         # seized: dangling from the far hand
            c = g.s(g.J["bhand"])
            limb(d, c, (c[0] + 1, c[1] + 10), 5, 3, (126, 116, 96, 255))
            R.disc(d, (c[0], c[1] - 2), 2.4, SKULL)
            R.seg(d, (c[0], c[1] + 8), (c[0] - 3, c[1] + 15), 2, (90, 78, 66, 255))
            R.seg(d, (c[0] + 1, c[1] + 8), (c[0] + 4, c[1] + 15), 2, (90, 78, 66, 255))
        for x, u0, u1 in ((0.6, 10, 0), (4, 12, -2), (7.6, 12, -2), (10.8, 9.6, 0)):   # the bars swing apart as it opens
            k = (x - 5.6) * 0.5 * maw
            ln(d, [S(x + k, u0 + o), S(x + k * 1.8, (u0 + u1) / 2), S(x + k, u1 - o)], PL_HI)
        for x in (-0.6, 2.4, 5.6, 8.8, 11.4):
            y1, y0 = 12.4 - abs(x - 5.6) * 0.42 + o, -2.6 + abs(x - 5.6) * 0.4 - o
            d.polygon([S(x - 1.3, y1), S(x + 1.3, y1), S(x, y1 - 3.6)], fill=BONE)
            d.polygon([S(x - 1.3, y0), S(x + 1.3, y0), S(x, y0 + 3.2)], fill=BONE)
        ln(d, curve([S(-11.6, 1), S(-2, -5.4), S(10, -4.4)], closed=False), HIDE_)
        # shoulders in riveted plate, a small helmeted head sunk between them
        blob(d, [S(*q) for q in ((8.4, 17), (4, 22), (-4, 25), (-13, 21.6), (-15, 14.6), (-9, 14), (-2, 17.4), (4, 15.8))], PL)
        ln(d, curve([S(-14.6, 14.8), S(-9, 14.4), S(-2, 17.6), S(4, 16.2), S(8, 17)], closed=False), PL_HI)
        for x, u in ((-11, 17), (-5, 19.4), (2, 18.6)):
            px(d, S(x, u), PL_HI, 2, 2)
        c = g.s(g.J["head"])
        P = local((c[0] + 2, c[1] + 1), (p["lean"] + p["head"]) * 0.7, 1.1)
        blob(d, [P(*q) for q in ((-3.4, -3), (3.4, -3), (4, -6), (1, -7.4), (-3, -6.4))], FL)                 # chins
        blob(d, [P(*q) for q in ((-4.8, -3), (-4.8, 2), (-1.6, 5), (2.4, 4.6), (4.8, 1.6), (5, -3.6), (0, -4.6))], PL)
        for x in (1.2, 2.6, 4):
            ln(d, [P(x, -1), P(x, -3.8)], DARK)
        d.polygon([P(0, 1.4), P(4.8, 1), P(4.8, -0.2), P(0, 0)], fill=DARK)
        px(d, P(1.4, 0.8), FIRE_HI, 1, 1)
        px(d, P(3.6, 0.6), FIRE_HI, 1, 1)
        ln(d, [P(-1, 4.8), P(3, -4)], PL_HI)
        if not back:
            arm(d, g, "f", FL_HI)

    replace(body)


# ---------- Wretched of the Court ----------
@sheet("wretched")
def wretched():
    SK, SK_HI, SK_SH = (196, 164, 142, 255), (226, 198, 172, 255), (146, 110, 102, 255)
    RAG, RAG_SH = (112, 92, 70, 255), (74, 58, 48, 255)

    def leg(d, g, s):
        hp, kn, an = joints(g, s, "hp", "kn", "an")
        limb(d, kn, an, 2.8, 2.0, SK)
        limb(d, hp, kn, 4.0, 2.8, SK)
        R.disc(d, kn, 1.8, SK)
        f = local(an, 0)
        blob(d, [f(-1.4, -1.6), f(-1, 1), f(2, 0.6), f(4.6, -1.6)], SK_SH)
        D.bands(d, g, g.J[s + "kn"], g.J[s + "an"], (0.8, 0.88), 3.6, IRON)

    def arm(d, g, s, col):
        sh, el, hd = joints(g, s, "sh", "el", "hand")
        limb(d, sh, el, 3.2, 2.4, col)
        limb(d, el, hd, 2.8, 2.0, col)
        R.seg(d, D.at(el, hd, 0.68), D.at(el, hd, 0.8), 3.4, IRON)
        for k in range(4):                                                        # a few links of a broken chain
            m = D.at(el, hd, 0.76)
            px(d, (m[0] - 0.4 * k, m[1] + 2.2 + k * 1.4), IRON_HI if k % 2 else IRON_SH, 2, 1)
        R.disc(d, hd, 1.7, col)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        back = p.get("wback", 0) >= 0.5
        if back:
            arm(d, g, "f", SK)
        with dim(d):
            arm(d, g, "b", SK)
            leg(d, g, "b")
        leg(d, g, "f")
        # starved: a big ribcage over no belly at all
        blob(d, [S(*q) for q in ((2, -1), (1.4, 4), (4.6, 9), (5, 14), (2, 17.6), (-3, 18.4), (-5.6, 14), (-4.6, 8), (-2.4, 4), (-2.6, -1.5))], SK)
        for u in (8, 10.2, 12.4, 14.4):
            ln(d, curve([S(-2.6, u + 1), S(1, u - 0.6), S(4.4, u - 0.2)], closed=False), SK_SH)
        for f, u in ((-5, 14), (-4.8, 11.4), (-4, 8.6), (-3, 5.8)):                 # the spine shows
            px(d, S(f, u), SK_HI, 1, 1)
        ln(d, [S(-3.6, 14.4), S(-1.4, 11.4)], BLOOD)                               # lash marks, and the Court's brand
        ln(d, [S(-4, 12.4), S(-1.8, 9.4)], BLOOD)
        sway = (p["fh"] + p["bh"]) * 0.05
        d.polygon([S(-3.6, 1), S(3, 1), S(4 + sway, -8), S(2 + sway, -6.6), S(0.6 + sway, -10), S(-1.4 + sway, -7), S(-3.8 + sway, -9)], fill=RAG)
        d.polygon([S(0, 0), S(1, 0), S(1 + sway, -7), S(-0.4 + sway, -7)], fill=RAG_SH)
        ln(d, [S(-3.4, 1), S(3, 1)], RAG_SH)
        c = g.s(g.J["head"])
        P = local((c[0] + 1.6, c[1] + 0.8), p["lean"] + p["head"] + 6)
        limb(d, S(-0.6, 16.5), P(-1, -2), 3.4, 3.0, SK)
        n = S(0.2, 18)
        R.seg(d, (n[0] - 2.4, n[1] + 0.4), (n[0] + 2.8, n[1] + 0.8), 2.4, IRON)     # the collar
        px(d, (n[0] + 3, n[1] + 1.6), IRON_HI, 2, 2)
        blob(d, [P(*q) for q in ((-4, 0.6), (-3, 4), (0.8, 4.8), (3.4, 3), (4, 0.6), (5, -1), (3.8, -2), (3.6, -4.6), (1.4, -5.6), (-1.4, -3))], SK)
        strand(d, [P(-2.4, 3.6), P(-5, 2), P(-6, -3)], 2.2, 0.6, RAG_SH)             # what is left of the hair
        strand(d, [P(-1, 4.4), P(-4, 4), P(-6.4, 0.4)], 1.8, 0.6, RAG_SH)
        d.polygon([P(-3.8, 2.6), P(4, 2.2), P(4.2, 0.2), P(-3.8, 0.4)], fill=(206, 196, 172, 255))         # bandaged eyes
        px(d, P(1.8, 0.8), BLOOD, 2, 2)
        ln(d, [P(2.4, 0), P(2.4, -2.4)], BLOOD)
        strand(d, [P(-3.8, 1.4), P(-6.4, 0.6), P(-8, -2 + math.sin(fi))], 1.4, 0.6, (206, 196, 172, 255))
        px(d, P(2.6, -3), DARK, 2, 1 if fi % 4 else 2)
        if not back:
            arm(d, g, "f", SK_HI)

    replace(body)


# ---------- Goetic Warlock ----------
@sheet("goetic-warlock")
def goetic_warlock():
    PL, PL_HI, PL_SH = (74, 68, 92, 255), (130, 122, 152, 255), (44, 38, 60, 255)
    BR, RUNE, RUNE_HI = (156, 116, 60, 255), (170, 84, 232, 255), (226, 176, 255, 255)
    CLOTH, CLOTH_SH = (58, 34, 52, 255), (36, 20, 36, 255)

    def leg(d, g, s):
        hp, kn, an = joints(g, s, "hp", "kn", "an")
        limb(d, hp, kn, 3.0, 2.6, SKULL)                                           # bare thigh bones into iron greaves
        f = local(an, 0)
        blob(d, [f(-2.8, -1.8), f(-2, 2.6), f(2, 2.6), f(6.4, -1.8)], PL_SH)
        limb(d, kn, an, 6.4, 5.0, PL)
        d.polygon([(kn[0] - 3, kn[1] + 1), (kn[0] + 0.6, kn[1] - 3.6), (kn[0] + 4, kn[1] + 0.6), (kn[0] + 0.6, kn[1] + 3)], fill=BR)
        px(d, D.at(kn, an, 0.6), RUNE, 1, 3)

    def arm(d, g, s, near_):
        sh, el, hd = joints(g, s, "sh", "el", "hand")
        limb(d, sh, el, 2.8, 2.4, SKULL)
        limb(d, el, hd, 5.4, 7.4, PL)                                              # the gauntlet swells toward the hand
        for t in (0.35, 0.65):
            c = D.at(el, hd, t)
            px(d, c, RUNE_HI if near_ else RUNE, 2, 2)
        R.disc(d, el, 2.6, BR)
        a = aim(el, hd)
        f = local(hd, a)
        for y, n in ((-3.4, 10), (-1.1, 12.4), (1.2, 12), (3.4, 9.6)):               # flaying claws, long and hooked
            strand(d, [f(0.4, y * 0.8), f(n * 0.55, y * 1.35), f(n, y * 1.1 - 2.2)], 2.2, 0.6, PL_HI)
        R.disc(d, hd, 3.4, PL_SH)
        c = sh
        blob(d, [(c[0] - 6, c[1] + 3), (c[0] - 5.4, c[1] - 3.4), (c[0], c[1] - 6), (c[0] + 5.4, c[1] - 2.6), (c[0] + 5, c[1] + 2.6), (c[0], c[1] + 4.4)], PL)
        ln(d, curve([(c[0] - 5.6, c[1] + 3), (c[0], c[1] + 4), (c[0] + 4.8, c[1] + 2.4)], closed=False), BR)
        px(d, (c[0] - 1, c[1] - 2.4), RUNE_HI, 1, 4)
        px(d, (c[0] - 2.4, c[1] - 1), RUNE_HI, 4, 1)

    def body(d, g, p, fi):
        S = lambda f, u, z=0: g.s(g.body(f, u, z))
        back = p.get("wback", 0) >= 0.5
        up = p["lean"] < 45
        sway = 1.6 * math.sin(fi * 0.8)
        # the rags of a priest's cassock behind
        d.polygon([S(-6, 17), S(4, 17), S(5, 0), (S(3, -14)[0], S(3, -14)[1]), S(0, -11), S(-3.6, -17), S(-6, -12), (S(-10, -16)[0] - sway, S(-10, -16)[1]), S(-8.6, 0)], fill=CLOTH)
        for x in (-6.4, -2.6, 1.6):
            ln(d, [S(x * 0.7, 6), S(x, -11)], CLOTH_SH)
        if back:
            arm(d, g, "f", True)
        with dim(d):
            arm(d, g, "b", False)
            leg(d, g, "b")
        leg(d, g, "f")
        # breast: an iron cage of armour open at the front over burning ribs
        for a, b in ((0, 3), (3, 6), (6, 8)):
            R.seg(d, S(-0.6, a), S(-0.8, b), 2.4, SKULL_SH)                        # spine
        blob(d, [S(*q) for q in ((5.8, 7), (7.4, 13), (5, 19), (-2, 20.6), (-7.6, 18), (-8.6, 12), (-5.6, 6.6), (0, 5.6))], PL)
        blob(d, [S(*q) for q in ((5.2, 8.4), (6.2, 13), (4, 17.2), (-0.4, 16.6), (-1.6, 12), (0, 7.8))], (150, 44, 20, 255))
        flame(d, S(2.4, 8.4), 9, fi, 1)
        for u in (9, 11.4, 13.8, 16):
            ln(d, curve([S(-1.2, u + 0.8), S(2, u - 0.8), S(5.8, u + 0.2)], closed=False), SKULL)
        ln(d, curve([S(5.2, 8.2), S(-0.2, 7.6), S(-1.8, 12), S(-0.6, 17), S(4, 17.6)], closed=False), BR)
        px(d, S(-4.4, 14.6), RUNE_HI, 1, 5)
        px(d, S(-5.6, 13.4), RUNE_HI, 4, 1)
        blob(d, [S(*q) for q in ((4.4, -1.4), (4.8, 2), (0, 3), (-5, 2.4), (-4.8, -1.4), (0, -3))], PL)      # pelvis plate
        ln(d, curve([S(-5, 2), S(0, 2.6), S(4.6, 1.6)], closed=False), BR)
        for zs, n in ((-3.4, 9), (3, 11)):                                          # his stole, still worn
            d.polygon([S(zs - 1.2, 0), S(zs + 1.2, 0), S(zs + 1.4, -n), S(zs, -n + 1.4), S(zs - 1.2, -n)], fill=RED)
            px(d, S(zs - 0.4, -n + 4), GOLD_HI, 2, 1)
        c = g.s(g.J["head"])
        t = (p["lean"] + p["head"]) * 0.8
        P = local((c[0] + 0.8, c[1] + 0.6), t, 1.1)
        limb(d, S(0, 18), c, 3, 3, SKULL_SH)
        # a mitre of iron riveted to the skull, hellfire licking out from under it
        if up:
            for k, x in enumerate((-4.6, -2.4)):
                flame(d, P(x, -1.4 + k * 1.6), 7, fi, k)
        d.polygon([P(-4.8, 2.2), P(-3.6, 11), P(-0.6, 15), P(3, 10.6), P(4.6, 2.6)], fill=PL)
        ln(d, [P(-0.4, 14), P(0.2, 3)], BR)
        ln(d, [P(-2.6, 8.4), P(2.8, 8.6)], BR)
        skull(d, P, eye=RUNE_HI, jaw=1.4 if p.get("eye") else 0.5)
        d.polygon([P(-4.8, 3.6), P(4.8, 3.8), P(4.6, 2), P(-4.6, 1.8)], fill=BR)
        px(d, P(0, 3.4), RUNE_HI, 2, 2)
        if not back:
            arm(d, g, "f", True)

    replace(body)
