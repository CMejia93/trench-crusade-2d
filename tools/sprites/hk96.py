"""Hell Knight variations at 96 px (up to 3 in a warband). Same armoured body (hell_knight.py), different helms, cloth,
details and default weapons. Each sheet still has an attack row for every weapon a Hell Knight can take.
  hell-knight-a  Hellblade Knight: great swept horns, crimson cloth, a burning eye slit          (Hellblade)
  hell-knight-b  Flail Knight: a skull-faced visor under a crown of iron spikes, black cloth, chains (Iron Maiden Flail)
  hell-knight-c  Chain Knight: open helm showing a burning skull, one tall back-swept horn crest,
                 rust cloth, a shield                                                         (Headtaker, Tormentor Chain)
Choose with the environment variable HK=a|b|c."""
import math, os
import kit as K
import hell_knight as HK
import praetor as R
import praetor34 as T
import praetor32 as Q

V = os.environ.get("HK", "a")
UID = f"hell-knight-{V}"
BASE = 40
VARIANT_OF = "hell-knight"
BONE, BONE_SH = (210, 198, 172, 255), (136, 124, 104, 255)


def helm_shell(d, g, hp, c, r):
    R.disc(d, c, r, HK.IRON)
    d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 190, 290, fill=HK.IRON_HI)
    d.arc([c[0] - r, c[1] - r, c[0] + r, c[1] + r], 20, 110, fill=HK.IRON_SH)


def head_b(d, g, p):
    """skull-faced visor under a crown of iron spikes"""
    c = g.s(g.J["head"])
    hp = lambda f, u, z: g.head_pt(f * HK.HS, u * HK.HS, z * HK.HS)
    for k in range(7):                                                       # crown of spikes, back row first
        a = math.radians(-70 + k * 23)
        z = 4.6 * math.sin(a)
        T.seg(d, g, hp(-0.5 + math.cos(a), 4.6, z), hp(-0.8 + math.cos(a), 9.0 - abs(k - 3) * 0.7, z * 1.1), 1.4, HK.IRON_HI if k % 2 else HK.IRON)
    helm_shell(d, g, hp, c, 5.8 * HK.HS)
    fp = lambda u, z: g.s(hp(5.4, u, z))
    T.poly(d, g, [hp(5.2, 2.6, -3.2), hp(5.2, 2.6, 3.2), hp(5.6, -3.8, 2.4), hp(5.6, -3.8, -2.4)], BONE)   # skull visor
    for z in (-1.5, 1.5):
        R.disc(d, fp(1.0, z), 1.2, (20, 10, 10, 255))
        d.point(fp(1.0, z), fill=HK.SEAM_HI)
    d.polygon([fp(-0.6, -0.5), fp(-0.6, 0.5), fp(-1.8, 0)], fill=(30, 20, 18, 255))
    for z in (-1.2, -0.4, 0.4, 1.2):
        d.point(fp(-3.0, z), fill=BONE_SH)


def head_c(d, g, p):
    """open helm with a burning skull inside, one tall swept-back horn crest"""
    c = g.s(g.J["head"])
    hp = lambda f, u, z: g.head_pt(f * HK.HS, u * HK.HS, z * HK.HS)
    crest = [(0.0, 5.0, 0), (-2.0, 9.0, 0), (-5.0, 12.0, 0), (-9.0, 13.0, 0), (-12.0, 12.0, 0)]
    for k in range(4):
        T.seg(d, g, hp(*crest[k]), hp(*crest[k + 1]), (3.0, 2.6, 2.0, 1.4)[k], HK.HORN)
    helm_shell(d, g, hp, c, 5.8 * HK.HS)
    fp = lambda u, z: g.s(hp(5.0, u, z))
    d.polygon([fp(2.6, -3.0), fp(2.6, 3.0), fp(-3.6, 2.4), fp(-3.6, -2.4)], fill=(24, 10, 10, 255))   # open face
    R.disc(d, fp(0.0, 0.0), 2.4, BONE)                                        # the skull within
    for z in (-0.9, 0.9):
        d.point(fp(0.4, z), fill=(255, 140, 50, 255))
    d.line([fp(-1.6, -0.8), fp(-1.6, 0.8)], fill=BONE_SH)
    for z in (-2.4, 2.4):                                                     # flames leaking from the face opening
        x, y = fp(2.8, z)
        d.polygon([(x - 1, y), (x, y - 3.2), (x + 1, y)], fill=R.FL1)


def shield_arm(d, g, s, near):
    HK.arm(d, g, s, near)


CONF = {
    "a": dict(NAME="Hell Knight (Hellblade)", CLOTH=((128, 26, 28, 255), (176, 52, 44, 255), (70, 14, 18, 255)), head=None,
              DEFAULT={"melee": "hellblade", "ranged": None}),
    "b": dict(NAME="Hell Knight (Flail)", CLOTH=((40, 36, 42, 255), (70, 64, 74, 255), (20, 18, 24, 255)), head=head_b,
              DEFAULT={"melee": "iron-maiden-flail", "ranged": None}),
    "c": dict(NAME="Hell Knight (Chain)", CLOTH=((132, 70, 30, 255), (176, 104, 50, 255), (76, 38, 16, 255)), head=head_c,
              DEFAULT={"melee": "headtaker", "ranged": "tormentor-chain", "gear": ["trench-shield"]}),
}[V]
NAME = CONF["NAME"]
HK.CLOTH, HK.CLOTH_HI, HK.CLOTH_SH = CONF["CLOTH"]
T.CLOTH, T.CLOTH_HI = HK.CLOTH, HK.CLOTH_HI
if CONF["head"]:
    T.head = CONF["head"]
if V == "b":                                                                  # chains over the shoulders
    _torso = T.torso

    def torso(d, g, p):
        _torso(d, g, p)
        Bf = g.body
        for k in range(8):
            t = k / 7
            d.point(g.s(Bf(5.2 * T.BD, 17 - t * 15, (-6 + 12 * t) * T.BW / 1.9)), fill=HK.IRON_HI if k % 2 else (90, 88, 96, 255))
    T.torso = torso

# APP-146 look brief (Court p.12): the bannerets of Hell, marching under ever-burning banners; Infernal Iron Armour.
# Every Hell Knight carries a short banner pole on its back, the cloth in its own colour and its tail on fire.
_cape = HK.cape


def cape_and_banner(d, g, p, fi, side):
    _cape(d, g, p, fi, side)
    if side > 0:
        return
    B = g.body
    lean = p.get("lean", 0)
    if lean > 45:                                                             # lying down: the banner falls with the body
        return
    foot, top = B(-4.6 * T.BD, 12, -3.0), B(-7.4 * T.BD, 31, -3.0)
    T.seg(d, g, foot, top, 1.1, HK.IRON_SH)
    T.seg(d, g, T.v3add(top, (0, -0.6, 0)), T.v3add(top, (-9.0, -0.6, 0)), 0.9, HK.IRON)       # cross bar
    sway = (R.rnd(fi, 77) - 0.5) * 1.6
    tail = [(-9.8, -13.0), (-7.4, -11.6), (-5.0, -12.6), (-2.6, -11.0), (-0.2, -12.8)]
    cloth = [T.v3add(top, (0, -1.2, 0)), T.v3add(top, (-9.0, -1.2, 0))] + [T.v3add(top, (x + sway * (-x / 10), y, 0)) for x, y in tail]
    T.poly(d, g, cloth, HK.CLOTH)
    T.line(d, g, cloth[:2], HK.CLOTH_HI)
    T.line(d, g, [cloth[1], cloth[2]], HK.CLOTH_SH)
    sig = g.s(T.v3add(top, (-4.6, -5.6, 0)))                                  # a burning sigil on the cloth: a ring with a spike
    d.ellipse([sig[0] - 2.4, sig[1] - 2.4, sig[0] + 2.4, sig[1] + 2.4], outline=HK.SEAM)
    d.line([(sig[0], sig[1] - 3.4), (sig[0], sig[1] + 1.4)], fill=HK.SEAM_HI)
    for k, (x0, y0) in enumerate(tail):                                       # the ever-burning tail
        b0 = g.s(T.v3add(top, (x0 + sway * (-x0 / 10), y0, 0)))
        h = 3.4 + 2.4 * R.rnd(fi + k, 91)
        d.polygon([(b0[0] - 1.6, b0[1] - 1), (b0[0] + sway * 0.6, b0[1] + h), (b0[0] + 1.6, b0[1] - 1)], fill=R.FL1)
        d.polygon([(b0[0] - 0.8, b0[1] - 1), (b0[0] + sway * 0.3, b0[1] + h * 0.55), (b0[0] + 0.8, b0[1] - 1)], fill=R.FL2)
    R.disc(d, g.s(top), 1.0, HK.SEAM_HI)                                      # the finial glows


T.wings = cape_and_banner

LIB = dict(K.UPRIGHT, idle=lambda: K.up_idle(hunch=2), move=lambda: K.up_move(lean=6, stride=20))
BASE_ROWS = ["idle", "move", "charge", "cast", "hit", "down", "death"]
WEAPONS = [w for w in HK.KIT]
DEFAULT = CONF["DEFAULT"]
