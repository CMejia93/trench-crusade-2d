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
STONE, STONE_HI, STONE_SH = (176, 166, 146, 255), (214, 206, 186, 255), (110, 100, 86, 255)
GOLD, GOLD_HI, GOLD_SH = (180, 140, 56, 255), (232, 196, 104, 255), (110, 80, 30, 255)
STOLE, STOLE_HI = (140, 26, 30, 255), (186, 50, 46, 255)
CLOAK, CLOAK_SH = (128, 120, 106, 255), (84, 76, 66, 255)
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
    for zs in (-1, 1):                                                     # red stole down the chest
        T.poly(d, g, [B(ff(17), 17, zs * 1.2), B(ff(17), 17, zs * 3.2), B(ff(0), -10, zs * 2.6), B(ff(0), -10, zs * 0.8)], STOLE)
        T.line(d, g, [B(ff(17), 17, zs * 3.2), B(ff(0), -10, zs * 2.6)], STOLE_HI)
        d.point(g.s(B(ff(8), 8, zs * 2.0)), fill=GOLD_HI)                  # gold crosses on the stole
    T.line(d, g, [B(ff(14), 14, 0), B(ff(6), 6, 0)], GOLD)
    T.line(d, g, [B(ff(11), 11, -1.6), B(ff(11), 11, 1.6)], GOLD)
    T.line(d, g, [B(ff(15), 15, -4.5), B(ff(12), 12, -3)], (60, 54, 48, 255))   # a crack
    T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], STONE_HI)
    T.poly(d, g, MC.ring(g, B(0, 18, 0), 4.4 * bd, 6.4 * bw), GOLD)          # gilded collar
    for zs in (-1, 1):                                                     # candles on the shoulders
        base = B(-0.6, 19.5, zs * 6.0 * bw)
        T.seg(d, g, base, T.v3add(base, (0, 3.6, 0)), 1.6, CANDLE)
        x, y = g.s(T.v3add(base, (0, 3.8, 0)))
        fl = 1.6 + R.rnd(int(p.get("tail", 0) * 8) * 2 + zs, 51)
        d.polygon([(x - 0.9, y), (x, y - 2.6 * fl), (x + 0.9, y)], fill=FLAME)


def robe(d, g, p):
    B = g.body
    f0 = 3.4 * T.BD
    sway = (p["fh"] + p["bh"]) * 0.05
    T.poly(d, g, [B(f0, 1, -4.4 * T.BW), B(f0, 1, 4.4 * T.BW), B(f0 + sway, -12, 4.8 * T.BW), B(f0 + sway, -12, -4.8 * T.BW)], STONE_SH)
    T.line(d, g, [B(f0, 1, 4.4 * T.BW), B(f0 + sway, -12, 4.8 * T.BW)], STONE)
    T.line(d, g, [B(f0, 1, -4.4 * T.BW), B(f0, 1, 4.4 * T.BW)], GOLD_SH)


def head(d, g, p):
    hp = g.head_pt
    # tall gilded mitre-helm: a pointed crown split in two horns of gold, a face of stone
    T.poly(d, g, [hp(-3.4, 3.0, -3.6), hp(4.0, 3.0, -3.6), hp(4.0, 3.0, 3.6), hp(-3.4, 3.0, 3.6), hp(-1.2, 13.0, 1.6), hp(1.4, 11.2, 0), hp(-1.2, 13.0, -1.6)], GOLD)
    T.line(d, g, [hp(4.0, 3.0, 3.6), hp(1.4, 11.2, 0), hp(4.0, 3.0, -3.6)], GOLD_HI)
    T.line(d, g, [hp(4.2, 3.0, -3.6), hp(4.2, 3.0, 3.6)], GOLD_SH)
    d.point(g.s(hp(4.0, 7.0, 0)), fill=STOLE_HI)                          # a ruby
    T.poly(d, g, [hp(4.0, 3.0, -3.2), hp(4.0, 3.0, 3.2), hp(4.4, -4.6, 2.8), hp(4.4, -4.6, -2.8), hp(-3.0, -4.6, -3.0), hp(-3.0, 3.0, -3.2)], STONE)
    T.line(d, g, [hp(4.4, -4.6, 2.8), hp(4.0, 3.0, 3.2)], STONE_HI)
    for z in (-1.5, 1.5):
        T.line(d, g, [hp(4.6, 0.8, z - 0.7), hp(4.6, 0.8, z + 0.7)], (255, 224, 150, 255))   # holy light in the eye slits
    T.line(d, g, [hp(4.6, -2.4, -1.2), hp(4.6, -2.4, 1.2)], STONE_SH)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    lw = T.LW
    T.limb(d, g, sh, el, 4.0 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
    T.limb(d, g, el, hd, 3.6 * lw, STONE if near else STONE_SH, None)
    R.disc(d, g.s(el), 2.2 * lw, GOLD_SH if near else STONE_SH)            # gilded elbow
    R.disc(d, g.s(hd), 2.2 * lw, STONE_SH)
    R.disc(d, g.s(sh), (4.2 if near else 3.6) * lw, GOLD if near else GOLD_SH)   # gold pauldron
    if near:
        c = g.s(sh)
        d.arc([c[0] - 4.2 * lw, c[1] - 4.2 * lw, c[0] + 4.2 * lw, c[1] + 4.2 * lw], 190, 290, fill=GOLD_HI)


def leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    lw = T.LW
    T.limb(d, g, hp, kn, 4.8 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
    T.limb(d, g, kn, an, 4.4 * lw, STONE if near else STONE_SH, None)
    T.seg(d, g, T.v3add(an, (-1.8, 0.6, 0)), T.v3add(an, (4.0, 0.2, 0)), 3.4 * lw, GOLD_SH)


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
SCALE = {"zoom": 1.12}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it
