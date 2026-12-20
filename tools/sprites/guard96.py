"""Scripture Guardian at 96 px, redesigned to read clearly: a tall limestone warden with a gilded mitre-helm, a red stole,
a stone cloak and candles burning on its shoulders. Its shot is a reading: it opens the Vengeful Scripture, the script
ignites and a beam of holy light leaves the pages. Sword-Axe and Trench Club for melee (data: fixed helmet, armour, scripture)."""
import math
import kit as K
import mercs as MC
import praetor as R
import praetor34 as T

UID, NAME, BASE = "scripture-guardian", "Scripture Guardian", 40
ROWS_, LIB_, KIT_, DEF_, _, EV_ = MC.guardian()
T.BW, T.BD, T.LW = 1.7, 1.5, 1.6
K.LIMB.update(head=7.2, neck=19.5)
# APP-146 look brief (Mercenaries p.11): a golem of the tombs, raised by masters of Kabbalah; it wanders reciting the writings
# entrusted to it, an automaton with Reinforced Armour and a Combat Helmet. Clay body bound in burial linen, script glowing on
# its brow and chest, a plain iron helmet (the gilded mitre and candles are gone).
STONE, STONE_HI, STONE_SH = (150, 104, 74, 255), (190, 142, 104, 255), (92, 60, 42, 255)       # clay
LINEN, LINEN_HI, LINEN_SH = (196, 184, 156, 255), (226, 216, 190, 255), (138, 126, 102, 255)
HELM, HELM_HI, HELM_SH = (84, 88, 82, 255), (150, 154, 146, 255), (44, 46, 44, 255)
SCRIPT = (255, 224, 150, 255)
GOLD, GOLD_HI, GOLD_SH = (180, 140, 56, 255), (232, 196, 104, 255), (110, 80, 30, 255)
STOLE, STOLE_HI = (140, 26, 30, 255), (186, 50, 46, 255)
CLOAK, CLOAK_SH = (150, 138, 112, 255), (104, 94, 74, 255)            # a burial shroud
CANDLE, FLAME = (230, 222, 196, 255), R.FL2


def cloak(d, g, p, fi, side):
    if side > 0:
        return
    B = g.body
    pts = [B(-3.6 * T.BD, 18, -6.4 * T.BW), B(-3.6 * T.BD, 18, 6.4 * T.BW)]
    for k in range(6):
        z = 7.2 * T.BW - k * 2.88 * T.BW
        pts.append(B(-6.0, -13 + (k % 2) * 1.5, z))
    T.poly(d, g, pts, CLOAK_SH)
    T.line(d, g, [B(-3.6 * T.BD, 17, 6 * T.BW), B(-6.0, -13, 7.2 * T.BW)], CLOAK)


def torso(d, g, p):
    B, bw, bd = g.body, T.BW, T.BD
    D0, D1, W0, W1 = 3.2 * bd, 4.2 * bd, 3.8 * bw, 6.6 * bw
    T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], STONE)
    T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], STONE_SH)
    ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
    for u in (3.0, 8.5, 14.0):                                             # burial linen wound round the body
        T.poly(d, g, [B(ff(u) + 0.1, u - 1.0, -W0 - u * 0.17), B(ff(u) + 0.1, u - 1.0, W0 + u * 0.17), B(ff(u + 2) + 0.1, u + 1.2, W0 + u * 0.17),
                      B(ff(u + 2) + 0.1, u + 1.2, -W0 - u * 0.17)], LINEN)
        T.line(d, g, [B(ff(u + 2) + 0.2, u + 1.2, -W0), B(ff(u + 2) + 0.2, u + 1.2, W0)], LINEN_HI)
    for u in (6.0, 11.5):                                                  # lines of the scripture it recites, glowing in the clay
        for k in range(5):
            z = (-2.6 + k * 1.3) * bw / 1.7
            T.line(d, g, [B(ff(u) + 0.2, u, z - 0.35), B(ff(u) + 0.2, u + (0.4 if k % 2 else -0.2), z + 0.35)], SCRIPT)
    T.line(d, g, [B(ff(15), 15, -4.5), B(ff(12), 12, -3)], STONE_SH)       # a crack in the clay
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], STONE_HI)
    T.poly(d, g, MC.ring(g, B(0, 18, 0), 4.4 * bd, 6.4 * bw), HELM_SH)      # the armour's iron gorget
    for zs in (-1, 1):                                                     # trailing ends of linen at the shoulders
        base = B(-1.0, 17.5, zs * 5.6 * bw)
        T.seg(d, g, base, T.v3add(base, (-2.6, -6.0, zs * 0.6)), 1.2, LINEN_SH)


def robe(d, g, p):
    B = g.body
    f0 = 3.4 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    T.poly(d, g, [B(f0, 1, -4.4 * T.BW), B(f0, 1, 4.4 * T.BW), B(f0 + sway, -12, 4.8 * T.BW), B(f0 + sway, -12, -4.8 * T.BW)], STONE_SH)
    T.line(d, g, [B(f0, 1, 4.4 * T.BW), B(f0 + sway, -12, 4.8 * T.BW)], STONE)
    T.line(d, g, [B(f0, 1, -4.4 * T.BW), B(f0, 1, 4.4 * T.BW)], LINEN_SH)
    T.line(d, g, [B(f0 + sway * 0.5, -6, -4.6 * T.BW), B(f0 + sway * 0.5, -6, 4.6 * T.BW)], LINEN)


def head(d, g, p):
    hp = g.head_pt
    c = g.s(g.J["head"])
    R.disc(d, c, 5.0, STONE)                                               # the clay head
    T.poly(d, g, [hp(3.6, 2.6, -3.0), hp(3.6, 2.6, 3.0), hp(4.4, -3.6, 2.6), hp(3.8, -5.0, 0), hp(4.4, -3.6, -2.6)], STONE)
    T.line(d, g, [hp(3.6, 2.6, 3.0), hp(4.4, -3.6, 2.6)], STONE_HI)
    T.poly(d, g, [hp(-4.8, 2.0, -4.6), hp(4.6, 2.0, -4.6), hp(4.6, 2.0, 4.6), hp(-4.8, 2.0, 4.6), hp(-3.0, 6.4, 3.0), hp(2.0, 6.8, 0), hp(-3.0, 6.4, -3.0)], HELM)   # combat helmet
    T.line(d, g, [hp(-4.8, 2.0, 4.6), hp(4.6, 2.0, 4.6)], HELM_HI)
    T.line(d, g, [hp(4.7, 2.0, -4.6), hp(4.7, 2.0, 4.6)], HELM_SH)
    for z in (-1.6, 0.0, 1.6):                                             # the letters of life on its brow, under the rim
        T.line(d, g, [hp(4.7, 1.2, z - 0.4), hp(4.7, 0.6, z), hp(4.7, 1.2, z + 0.4)], SCRIPT)
    for z in (-1.3, 1.3):
        R.disc(d, g.s(hp(4.6, -0.8, z)), 0.8, (40, 24, 18, 255))           # hollow eyes
    T.line(d, g, [hp(4.6, -3.0, -1.0), hp(4.6, -3.0, 1.0)], SCRIPT)        # the mouth that never stops reciting


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 4.0 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
    T.limb(d, g, el, hd, 3.6 * lw, STONE if near else STONE_SH, None)
    for t in (0.3, 0.7):                                                   # linen bands on the arm
        q = tuple(sh[i] + (el[i] - sh[i]) * t for i in range(3)) if t < 0.5 else tuple(el[i] + (hd[i] - el[i]) * (t - 0.4) for i in range(3))
        R.disc(d, g.s(q), 1.7 * lw, LINEN if near else LINEN_SH)
    R.disc(d, g.s(hd), 2.2 * lw, STONE_SH)
    R.disc(d, g.s(sh), (4.0 if near else 3.4) * lw, HELM if near else HELM_SH)   # iron pauldron (Reinforced Armour)
    if near:
        c = g.s(sh)
        d.arc([c[0] - 4.0 * lw, c[1] - 4.0 * lw, c[0] + 4.0 * lw, c[1] + 4.0 * lw], 190, 290, fill=HELM_HI)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 4.8 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
    T.limb(d, g, kn, an, 4.4 * lw, STONE if near else STONE_SH, None)
    R.disc(d, g.s(kn), 1.8 * lw, LINEN if near else LINEN_SH)
    T.seg(d, g, T.v3add(an, (-1.8, 0.6, 0)), T.v3add(an, (4.0, 0.2, 0)), 3.4 * lw, STONE_SH)


T.wings, T.torso, T.loincloth, T.head, T.arm, T.leg = cloak, torso, robe, head, arm, leg


def read():
    """opens the Scripture, reads (the script ignites, runes rise), and the light leaves the pages"""
    rest = K.UP(**K.UREST)
    hold = K.UP(lean=0, head=10, fh=10, fk=8, bh=-12, bk=8, grip="far", bs=70, be=50, wa=96, fs=40, fe=80)
    raise_ = dict(hold, head=-6, fs=105, fe=75, eye=1)                       # the free hand lifted in benediction
    beam = dict(raise_, lean=-4, head=-10, muzzle=1, x=39)
    return [(rest, []), (hold, []), (hold, [("runes",)]), (raise_, [("runes",)]), (raise_, [("runes",), ("orb", 1.6)]),
            (beam, [("runes",)]), (beam, []), (hold, []), (rest, [])]


def tagged(fn):
    def f():
        return [tuple([dict(it[0], tail=i / 8)] + list(it[1:])) for i, it in enumerate(fn())]
    return f


LIB = {k: tagged(v) for k, v in dict(LIB_, shoot_tome=read).items()}
BASE_ROWS = ["idle", "move", "charge", "hit", "down", "death"]
WEAPONS = ["sword-axe", "trench-club", "vengeful-scripture"]
DEFAULT = {"melee": "sword-axe", "ranged": "vengeful-scripture"}
EVENTS = {"shoot_tome": {"fire": 5}}
SCALE = {"zoom": 1.1}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
