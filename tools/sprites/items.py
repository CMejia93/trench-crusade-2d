"""Court armoury items (original designs), drawn in item space: t along the item from the grip, s across it (+ = underside).
Units are the rig's 96 px units (1 unit = about 0.73 px on a 50 mm model)."""
import math
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

IRON, IRON_HI, IRON_SH = T.IRON, T.IRON_HI, T.IRON_SH
STEEL, STEEL_HI = (120, 118, 122, 255), (176, 174, 178, 255)
BRZ, BRZ_HI = T.BRZ, T.BRZ_HI
WOOD, WOOD_HI, WOOD_SH = (70, 46, 30, 255), (100, 68, 42, 255), (44, 28, 18, 255)
LEATHER = (60, 34, 30, 255)
BONE, BONE_SH = Q.BONE, Q.BONE_SH
GLOW, GLOW_HI, GLOW_CORE, RUNE = Q.GLOW, Q.GLOW_HI, Q.GLOW_CORE, Q.GLOW_RUNE
BLOOD = G.BLOOD
RUST = G.RUST
CLOTH, CLOTH_HI = (78, 22, 26, 255), (112, 36, 36, 255)
GASG, GASG_HI = (70, 82, 52, 255), (104, 120, 76, 255)
FL1, FL2, FL3 = R.FL1, R.FL2, R.FL3


def grip(p, a, b, w=2.0):
    p.seg((a, 0), (b, 0), w, LEATHER)
    for t in range(int(a) + 1, int(b), 2):
        p.dot((t, 0), IRON_HI)


# ---------- melee ----------
def sword_axe(p):
    grip(p, -4, 0)
    p.seg((0.5, -3), (0.5, 3), 1.6, IRON)
    p.poly([(1, -1.4), (13, -1.6), (17, -4.2), (19, -1), (19, 1.6), (1, 1.4)], STEEL)
    p.line([(1, -1.2), (13, -1.4), (17, -4)], STEEL_HI)
    p.line([(3, 0.4), (15, 0.6)], IRON_SH)
    p.disc((-4.6, 0), 1.2, BRZ)


def trench_club(p):
    p.seg((-3, 0), (10, 0), 2.4, WOOD)
    p.poly([(9, -2.6), (16, -2.8), (16.5, 2.8), (9, 2.6)], WOOD_HI)
    for t, s in ((11, -2.8), (13.5, 2.9), (15, -2.9), (12, 0)):
        p.dot((t, s), IRON_HI)
    p.seg((8.6, -2.6), (8.6, 2.6), 1.2, IRON)


def trench_knife(p):
    p.seg((-3, 0), (0.5, 0), 2.2, IRON)
    p.disc((-1.5, 0), 1.6, BRZ)
    p.poly([(1, -1), (7.5, -0.6), (9, 0.4), (1, 1.2)], STEEL)
    p.line([(1, -0.8), (7.5, -0.4)], STEEL_HI)


def great_sword_axe(p):
    grip(p, -8, 0, 2.4)
    p.seg((0.5, -4.2), (0.5, 4.2), 2, IRON)
    p.poly([(1, -2), (18, -2.4), (23, -6.2), (26, -1.4), (26, 2.4), (1, 2)], STEEL)
    p.line([(1, -1.8), (18, -2.2), (23, -6)], STEEL_HI)
    p.line([(3, 0.4), (21, 0.6)], IRON_SH)
    p.disc((-8.6, 0), 1.5, BRZ)


def great_hammer_maul(p):
    p.seg((-8, 0), (18, 0), 2.4, WOOD)
    grip(p, -7, -2, 2.6)
    p.poly([(16, -5), (24, -5), (24, 5), (16, 5)], IRON)
    p.line([(16, -5), (24, -5)], IRON_HI)
    p.poly([(24, -3), (27, -2), (27, 2), (24, 3)], IRON_SH)
    for s in (-3.4, 0, 3.4):
        p.dot((20, s), RUST)


def polearm(p):
    p.seg((-10, 0), (25, 0), 2, WOOD)
    p.seg((-10, 0), (-8, 0), 2.4, IRON)
    p.poly([(24, -1.4), (31, -0.8), (34, 0), (31, 0.8), (24, 1.4)], STEEL)
    p.poly([(24, 1.2), (28, 5.5), (25.5, 6), (23, 1.2)], STEEL)          # hooked side blade
    p.line([(24, -1.2), (33, 0)], STEEL_HI)
    p.seg((23, -2), (23, 2), 1.3, BRZ)


def hellblade(p):
    p.seg((-6, 0), (1, 0), 2.2, IRON_SH)
    p.seg((1.5, -3.6), (1.5, 3.6), 2, IRON)
    p.disc((-6.6, 0), 1.4, IRON_HI)
    blade = [(2, 1.9), (9, 2.1), (10, 1.2), (11, 2.2), (18, 2.2), (19, 1.2), (20, 2.2), (25, 1.4), (28, 0), (25, -1.6), (18, -1.9), (2, -1.9)]
    p.poly(blade, GLOW)
    p.line([(3, 1.2), (24, 1.0)], GLOW_HI)
    p.line([(4, -0.4), (22, -0.4)], GLOW_CORE)
    for t in (6, 13, 20):
        p.dot((t, -1.2), RUNE)
    p.line([(18, 1.2), (26, 0.4)], BLOOD)


def headtaker(p):
    grip(p, -4, 0)
    p.seg((0.5, -2.6), (0.5, 2.6), 1.6, BRZ)
    p.poly([(1, -1.2), (10, -2.4), (16, -5), (18, -2.6), (14, 0.6), (8, 1.6), (1, 1.4)], STEEL)   # back-curved, hooked
    p.line([(1, -1.0), (10, -2.2), (16, -4.8)], STEEL_HI)
    p.dot((15, -2.4), BLOOD)


def malebranche_sword(p):
    grip(p, -8, 0, 2.6)
    p.poly([(0, -5), (2, -5), (2, 5), (0, 5)], IRON)
    blade = [(2, -2.8), (8, -3.4), (9, -5.2), (11, -3.4), (17, -3.6), (18, -5.4), (20, -3.6), (27, -3), (32, 0), (27, 3), (2, 2.8)]
    p.poly(blade, (72, 70, 78, 255))
    p.line([(2, 2.6), (27, 2.8), (32, 0)], STEEL_HI)
    p.line([(4, 0), (26, 0)], (140, 40, 22, 255))
    p.disc((-8.8, 0), 1.6, BRZ)


def torture_instrument(p):
    p.seg((-8, 0), (16, 0), 2.2, IRON)
    grip(p, -7, -2, 2.4)
    p.disc((19, 0), 4.6, IRON_SH)                                             # spiked wheel
    for k in range(8):
        a = math.radians(k * 45)
        p.seg((19 + math.cos(a) * 4, math.sin(a) * 4), (19 + math.cos(a) * 6.4, math.sin(a) * 6.4), 1.1, STEEL_HI)
    p.disc((19, 0), 1.4, BRZ)
    p.dot((21, 2), BLOOD)


def iron_maiden_flail(p):
    p.seg((-8, 0), (8, 0), 2.4, WOOD)
    grip(p, -7, -2, 2.6)
    for k in range(4):                                                        # chain
        p.disc((9.5 + k * 2.2, 0.8 * (k % 2)), 1.0, IRON_HI)
    p.poly([(18, -4), (27, -4.6), (28, 4.6), (18, 4)], IRON)                 # coffin-shaped maiden
    p.line([(18, -4), (27, -4.6)], IRON_HI)
    for t, s in ((20, -5), (24, -5.4), (27, 0), (20, 5), (24, 5.4)):
        p.seg((t, s * 0.9), (t + (1 if t > 26 else 0), s * 1.25 if s else 0), 1.0, STEEL_HI)
    p.disc((23, 0), 1.3, BONE_SH)


def shovel_kit(p):
    p.seg((-8, 0), (14, 0), 2, WOOD)
    p.seg((-8, -2), (-8, 2), 1.6, WOOD_HI)
    p.poly([(14, -3.6), (21, -3.2), (23, 0), (21, 3.2), (14, 3.6)], IRON)
    p.line([(14, -3.6), (21, -3.2), (23, 0)], IRON_HI)
    p.dot((18, 1), RUST)


def tormentor_chain(p):
    p.seg((-2, 0), (1, 0), 2.4, LEATHER)
    for k in range(6):
        p.disc((2.5 + k * 2.3, 0.9 * math.sin(k * 1.4)), 1.0, IRON_HI if k % 2 else IRON)
    p.poly([(16, -0.6), (19, -2.6), (20.5, -1.4), (18.6, 0.6), (20.5, 2.6), (19, 3.0), (16, 0.6)], STEEL)   # barbed hook
    p.dot((19.4, -2), STEEL_HI)


# ---------- guns ----------
def pistol(p):
    p.poly([(-1.2, 0), (1, 0), (0.4, 4.6), (-2.2, 4.2)], WOOD)               # grip below the hand
    p.seg((-2, -1.0), (8, -1.0), 2.4, IRON)
    p.line([(-2, -2), (8, -2)], IRON_HI)
    p.seg((0.5, 0.6), (2.6, 1.4), 1, IRON_SH)
    p.disc((8.2, -1), 1.1, BRZ)


def arquebus(p):
    p.poly([(-15, -1), (-15, 3.2), (-6, 1.8), (-6, -1)], WOOD)
    p.line([(-15, -1), (-6, -1)], WOOD_HI)
    p.seg((-6, 0), (4, 0), 2.6, WOOD)
    p.seg((-4, -1.6), (19, -1.6), 1.8, IRON)
    p.line([(-4, -2.4), (19, -2.4)], IRON_HI)
    p.seg((-6, -3.4), (-4, -1.6), 1, BRZ)                                     # serpentine match lock
    p.dot((-6.4, -3.8), FL1)
    for t in (2, 10):
        p.seg((t, -2.8), (t, 1), 1, BRZ)


def blunderbuss(p):
    p.poly([(-11, -1), (-11, 3), (-3, 1.8), (-3, -1)], WOOD)
    p.seg((-3, 0), (3, 0), 2.6, WOOD)
    p.poly([(-2, -2.6), (9, -2.4), (13, -4.4), (13, 1.8), (9, -0.2), (-2, -0.2)], BRZ)
    p.line([(-2, -2.6), (9, -2.4), (13, -4.4)], BRZ_HI)


def shotgun(p):
    p.poly([(-13, -1), (-13, 3.2), (-4, 1.8), (-4, -1)], WOOD)
    p.line([(-13, -1), (-4, -1)], WOOD_HI)
    p.seg((-4, -0.4), (2, -0.4), 2.6, IRON)
    p.seg((-1, -2.0), (14, -2.0), 1.4, IRON)
    p.seg((-1, -0.6), (14, -0.6), 1.4, IRON_SH)
    p.line([(-1, -2.8), (14, -2.8)], IRON_HI)
    p.seg((3, 0.6), (8, 0.6), 1.6, WOOD_HI)


def flamethrower(p):
    p.seg((-6, 0), (4, 0), 3, IRON)
    p.seg((-3, 1.4), (-3, 4.6), 1.6, WOOD)
    p.seg((4, -0.4), (12, -0.4), 1.8, BRZ)
    p.disc((12.6, -0.4), 1.4, IRON_SH)
    p.dot((13.6, -0.4), FL1)
    p.disc((-1, -2.6), 1.6, (150, 50, 20, 255))                               # pilot tank
    p.line([(-6, 1), (-9, 3.4), (-12, 3.8)], LEATHER)                          # hose to the back


def heavy_flamethrower(p):
    p.seg((-8, 0), (6, 0), 4, IRON)
    p.seg((-4, 2), (-4, 6), 1.8, WOOD)
    p.seg((6, -0.6), (15, -0.6), 2.6, BRZ)
    p.poly([(15, -2.6), (18, -3.4), (18, 2.2), (15, 1.4)], IRON_SH)
    p.dot((18.6, -0.6), FL1)
    for t in (-6, -2, 2):
        p.seg((t, -2.2), (t, 2.2), 1, BRZ_HI)
    p.line([(-8, 1.4), (-12, 4), (-15, 4.4)], LEATHER)


def serpent_assault_gun(p):
    p.seg((-8, 0), (8, 0), 3.6, IRON)
    p.seg((-4, 1.8), (-4, 5.6), 1.8, WOOD)
    p.seg((8, -0.6), (15, -0.6), 2.2, IRON_SH)
    p.poly([(14.5, -2.8), (18.5, -2.6), (20.5, -1.0), (18.5, 0.4), (14.5, 1.6)], BRZ)   # serpent head muzzle
    p.line([(18.8, 0.9), (20.4, 2.0)], BRZ)
    p.dot((16.6, -1.6), Q.EYE_R)
    p.poly([(-2, 1.8), (3, 1.8), (3, 5), (-2, 5)], IRON_SH)                   # drum
    p.line([(-8, -1.8), (8, -1.8)], IRON_HI)
    for t in (-6, -1, 4):
        p.dot((t, -0.4), BRZ_HI)


def ophidian_rifle(p):
    p.poly([(-18, -1.2), (-18, 3.2), (-10, 1.6), (-10, -1.2)], WOOD)
    p.line([(-18, -1.2), (-10, -1.2)], WOOD_HI)
    p.line([(-18, -1.2), (-18, 3.2)], BRZ)
    R.seg(p.d, p.P(-10, 0), p.P(-2, 0), 3 * p.k, IRON)
    p.line([(-10, -1), (-2, -1)], IRON_HI)
    p.poly([(-3, 1), (3, 1), (3, 2.4), (-3, 2.4)], WOOD)
    p.seg((-2, -0.3), (10, -0.3), 2, IRON)
    for t in (2, 7):
        p.seg((t, -1.5), (t, 1.2), 1.2, BRZ)
    p.poly([(9.5, -2.2), (13, -2), (15.2, -0.8), (13.5, 0.4), (9.5, 1.6)], BRZ)
    p.line([(9.5, -2.2), (13, -2)], BRZ_HI)
    p.dot((11.5, -1.2), Q.EYE_R)


def fiendbound_gatling(p):
    p.seg((-8, 0), (4, 0), 4.4, IRON)
    p.seg((-5, 2.2), (-5, 6.2), 1.8, WOOD)
    for s in (-2.0, -0.6, 0.8):
        p.seg((4, s), (15, s), 1.2, IRON_SH if s > 0 else IRON)
    p.seg((14, -2.8), (14, 1.8), 1.3, BRZ)
    p.disc((-3, -3.2), 2.2, (96, 24, 30, 255))                                # bound fiend's heart
    p.dot((-3.6, -3.8), Q.EYE_R)
    p.line([(-8, -2.2), (4, -2.2)], IRON_HI)


def rpg(p):
    p.seg((-10, -0.6), (8, -0.6), 3.2, (64, 70, 52, 255))
    p.seg((-2, 1.4), (-2, 4.6), 1.6, WOOD)
    p.poly([(8, -3), (13, -1.8), (15, -0.6), (13, 0.6), (8, 1.8)], IRON)
    p.line([(-10, -2), (8, -2)], (96, 104, 80, 255))


# ---------- grenades (held in the throwing hand) ----------
def incendiary_grenade(p):
    p.disc((2.6, 0), 2.6, (110, 70, 36, 255))
    p.dot((1.8, -0.8), (150, 104, 60, 255))
    p.seg((4.6, -1.2), (6.2, -2.4), 1.0, CLOTH_HI)
    p.dot((6.6, -2.8), FL1)


def gas_grenade(p):
    p.poly([(0.2, -2.2), (5.6, -2.2), (5.6, 2.2), (0.2, 2.2)], GASG)
    p.line([(0.2, -2.2), (5.6, -2.2)], GASG_HI)
    p.seg((5.6, -1), (7, -1), 1.2, IRON_HI)


def jaws_of_iron(p):
    p.poly([(0, -2.6), (7, -2.6), (7, 2.6), (0, 2.6)], IRON)
    for t in range(1, 7, 2):
        p.dot((t, -2.8), STEEL_HI)
        p.dot((t + 1, 2.8), STEEL_HI)
    p.line([(0, 0), (7, 0)], IRON_SH)


# ---------- gear ----------
def trench_shield(p):
    p.poly([(-3, -7), (3, -7), (3.6, 7), (-3.6, 7)], IRON)
    p.line([(-3, -7), (3, -7), (3.6, 7)], IRON_HI)
    p.seg((0, -5), (0, 5), 1.2, BRZ)
    p.dot((-1.6, 2), RUST)
    p.dot((1.8, -3), RUST)


def combat_helmet(p):
    p.poly([(-4.2, -2), (-3.4, -5.6), (0, -6.8), (3.4, -5.6), (4.4, -2), (5.6, -1.2), (-5.6, -1.2)], (58, 60, 54, 255))
    p.line([(-3.4, -5.6), (0, -6.8), (3.4, -5.6)], (96, 100, 90, 255))
    p.dot((1.6, -4.4), RUST)


def cruel_helmet(p):
    p.poly([(-4, -1.4), (-3.4, -5.6), (0, -6.6), (3.4, -5.6), (4, -1.4)], IRON)
    for x in (-3, 0, 3):
        p.seg((x, -5.6), (x * 1.2, -8.6), 1.0, STEEL_HI)
    p.line([(-4, -1.4), (4, -1.4)], BRZ)


def gas_mask(p):
    p.poly([(-2.6, -2.4), (3.8, -2.6), (4.8, 1.8), (2.2, 3.6), (-2.6, 2.8)], (52, 50, 46, 255))
    p.disc((2.4, -0.8), 1.2, (150, 160, 120, 255))
    p.disc((5.2, 2.0), 1.6, GASG)
    p.dot((5.6, 2.0), GASG_HI)


def crown_of_hellfire(p):
    p.seg((-3.6, -4.6), (3.6, -4.6), 1.4, BRZ)
    for x, h in ((-3, 4), (-0.6, 5.6), (1.8, 4.6), (3.6, 3.4)):
        p.poly([(x - 1.2, -4.8), (x, -4.8 - h), (x + 1.2, -4.8)], FL1)
        p.poly([(x - 0.6, -4.8), (x, -4.8 - h * 0.55), (x + 0.6, -4.8)], FL2)


def restraining_muzzle(p):
    p.poly([(0.6, -1.6), (5.4, -1.8), (5.8, 3.2), (0.6, 3.0)], IRON)
    for t in (1.8, 3.2, 4.6):
        p.seg((t, -1.6), (t, 3.0), 0.8, IRON_HI)
    p.seg((-3, -0.4), (0.6, -0.4), 1, LEATHER)
    p.dot((5.4, 3.4), BLOOD)


def troop_flag(p):
    p.seg((0, 0), (30, 0), 1.6, WOOD_SH)                                      # pole up from the back
    p.poly([(29, 0), (29, 9), (24, 11.5), (19, 9.5), (19, 0)], CLOTH)         # tattered banner
    p.line([(29, 0.4), (19, 0.4)], CLOTH_HI)
    p.disc((24, 4.6), 1.8, BRZ)
    p.dot((24, 4.6), Q.EYE_R)
    p.poly([(30, -1), (33, 0), (30, 1)], BRZ_HI)


def musical_instrument(p):                                                     # war horn
    p.poly([(0, -1), (8, -1.6), (13, -4), (13, 3), (8, 1.2), (0, 1)], BONE)
    p.line([(0, -1), (8, -1.6), (13, -4)], (230, 220, 196, 255))
    p.seg((3, -1.6), (3, 1.6), 0.8, BRZ)


# ---------- effects the app draws at a gun's muzzle on flagged frames ----------
def muzzle_flash(p):
    p.poly([(0, -1.6), (7, 0), (0, 1.6)], FL1)
    p.poly([(0, -3.4), (4, 0), (0, 3.4)], FL1)
    p.poly([(0, -1), (4.6, 0), (0, 1)], FL2)
    p.disc((0.6, 0), 1.2, FL3)


def flame_jet(p):
    p.poly([(0, -1.4), (10, -4), (20, -2), (22, 1), (12, 4), (0, 1.4)], (200, 60, 20, 255))
    p.poly([(0, -0.8), (9, -2.2), (16, -0.6), (10, 2), (0, 0.8)], FL1)
    p.poly([(0, -0.4), (6, -0.8), (10, 0.4), (0, 0.4)], FL2)


ITEMS = {
    # id: (draw, info)   socket = where it goes; pose = which body row family uses it
    "sword-axe": (sword_axe, {"socket": "main", "pose": "melee1"}),
    "trench-club": (trench_club, {"socket": "main", "pose": "melee1"}),
    "trench-knife": (trench_knife, {"socket": "main", "pose": "melee1"}),
    "headtaker": (headtaker, {"socket": "main", "pose": "melee1"}),
    "great-sword-axe": (great_sword_axe, {"socket": "main", "pose": "melee2"}),
    "great-hammer-maul": (great_hammer_maul, {"socket": "main", "pose": "melee2"}),
    "polearm": (polearm, {"socket": "main", "pose": "melee2"}),
    "hellblade": (hellblade, {"socket": "main", "pose": "melee2"}),
    "malebranche-sword": (malebranche_sword, {"socket": "main", "pose": "melee2"}),
    "torture-instrument": (torture_instrument, {"socket": "main", "pose": "melee2"}),
    "iron-maiden-flail": (iron_maiden_flail, {"socket": "main", "pose": "melee2"}),
    "shovel-kit": (shovel_kit, {"socket": "main", "pose": "melee2"}),
    "tormentor-chain": (tormentor_chain, {"socket": "main", "pose": "pistol"}),
    "pistol": (pistol, {"socket": "main", "pose": "pistol", "muzzle": [8.8, -1], "fx": "muzzle-flash"}),
    "arquebus": (arquebus, {"socket": "main", "pose": "long", "muzzle": [19.6, -1.6], "fx": "muzzle-flash"}),
    "blunderbuss": (blunderbuss, {"socket": "main", "pose": "long", "muzzle": [13.4, -1.3], "fx": "muzzle-flash"}),
    "shotgun": (shotgun, {"socket": "main", "pose": "long", "muzzle": [14.6, -1.3], "fx": "muzzle-flash"}),
    "ophidian-rifle": (ophidian_rifle, {"socket": "main", "pose": "long", "muzzle": [15.8, -0.4], "fx": "muzzle-flash"}),
    "rocket-propelled-grenade": (rpg, {"socket": "main", "pose": "long", "muzzle": [15.4, -0.6], "fx": "muzzle-flash"}),
    "flamethrower": (flamethrower, {"socket": "main", "pose": "heavy", "muzzle": [13.8, -0.4], "fx": "flame-jet"}),
    "heavy-flamethrower": (heavy_flamethrower, {"socket": "main", "pose": "heavy", "muzzle": [18.8, -0.6], "fx": "flame-jet"}),
    "serpent-assault-gun": (serpent_assault_gun, {"socket": "main", "pose": "heavy", "muzzle": [20.8, -0.8], "fx": "muzzle-flash"}),
    "fiendbound-gatling-gun": (fiendbound_gatling, {"socket": "main", "pose": "heavy", "muzzle": [15.4, -0.6], "fx": "muzzle-flash"}),
    "incendiary-grenade": (incendiary_grenade, {"socket": "main", "pose": "grenade"}),
    "gas-grenade": (gas_grenade, {"socket": "main", "pose": "grenade"}),
    "jaws-of-iron": (jaws_of_iron, {"socket": "main", "pose": "grenade"}),
    "trench-shield": (trench_shield, {"socket": "off", "pose": "gear"}),
    "musical-instrument": (musical_instrument, {"socket": "off", "pose": "gear"}),
    "combat-helmet": (combat_helmet, {"socket": "head", "pose": "gear"}),
    "cruel-helmet": (cruel_helmet, {"socket": "head", "pose": "gear"}),
    "gas-mask": (gas_mask, {"socket": "head", "pose": "gear"}),
    "crown-of-hellfire": (crown_of_hellfire, {"socket": "head", "pose": "gear"}),
    "restraining-muzzle": (restraining_muzzle, {"socket": "head", "pose": "gear"}),
    "troop-flag": (troop_flag, {"socket": "back", "pose": "gear"}),
    "muzzle-flash": (muzzle_flash, {"socket": "fx", "pose": "fx"}),
    "flame-jet": (flame_jet, {"socket": "fx", "pose": "fx"}),
}


# ---------- innate weapons of the Hunter and the Mercenaries ----------
def bow_of_lethe(p):
    """recurve bow held in the far hand; limbs along s, the aim along t; an arrow nocked"""
    limb = [(0, 0), (-1.2, -5), (-0.6, -10), (1.2, -13)]
    for sgn in (-1, 1):
        pts = [(t, s * sgn) for t, s in limb]
        for a, b in zip(pts, pts[1:]):
            p.seg(a, b, 1.5, (40, 30, 44, 255))
        p.dot(pts[-1], BONE)
    p.line([(1.2, -13), (-7, 0), (1.2, 13)], (190, 180, 160, 255))       # drawn string
    p.seg((-7, 0), (9, 0), 0.9, (120, 96, 70, 255))                      # arrow
    p.poly([(9, -1.2), (12, 0), (9, 1.2)], (90, 200, 170, 255))          # Lethe-poisoned head
    p.seg((-0.8, -1.6), (-0.8, 1.6), 1.6, LEATHER)


def vengeful_scripture(p):
    """an iron-bound holy tome held out in the far hand"""
    p.poly([(-1, -4.6), (5, -4.6), (5, 4.6), (-1, 4.6)], (88, 30, 30, 255))
    p.poly([(5, -4.2), (6.4, -4), (6.4, 4), (5, 4.2)], (214, 200, 160, 255))   # page edges
    p.line([(-1, -4.6), (5, -4.6)], (130, 50, 46, 255))
    for t in (0.4, 3.6):
        p.seg((t, -4.8), (t, 4.8), 0.9, IRON_HI)
    p.disc((2, 0), 1.4, BRZ)
    p.dot((2, 0), (255, 236, 160, 255))
    for k in range(3):
        p.dot((-1.6 - k * 1.2, 2.6 + k * 0.8), IRON)                     # chain


def tenderiser_maul(p):
    p.seg((-9, 0), (16, 0), 2.4, WOOD_SH)
    grip(p, -8, -3, 2.6)
    p.poly([(15, -5.4), (23, -5.4), (23, 5.4), (15, 5.4)], IRON)
    for t in (16.5, 19, 21.5):                                              # tenderising teeth
        for s in (-6.4, 6.4):
            p.dot((t, s), STEEL_HI)
    p.poly([(23, -4), (25.5, -4), (25.5, 4), (23, 4)], IRON_SH)
    for t, s in ((17, -2), (20, 2.4), (22, -3.4)):
        p.dot((t, s), BLOOD)
    p.line([(15, -5.4), (23, -5.4)], IRON_HI)


def scripture_light(p):
    p.poly([(0, -2.6), (16, -1.2), (24, 0), (16, 1.2), (0, 2.6)], (255, 214, 120, 255))
    p.poly([(0, -1.2), (14, -0.5), (20, 0), (14, 0.5), (0, 1.2)], (255, 246, 210, 255))


ITEMS.update({
    "bow-of-lethe": (bow_of_lethe, {"socket": "main", "pose": "bow", "muzzle": [12, 0], "fx": "muzzle-flash"}),
    "vengeful-scripture": (vengeful_scripture, {"socket": "main", "pose": "tome", "muzzle": [7, 0], "fx": "scripture-light"}),
    "tenderiser-maul": (tenderiser_maul, {"socket": "main", "pose": "melee2", "scale": 0.92}),
    "scripture-light": (scripture_light, {"socket": "fx", "pose": "fx"}),
})


def _bow(p, head, shaft):
    limb = [(0, 0), (-1.2, -5), (-0.6, -10), (1.2, -13)]
    for sgn in (-1, 1):
        pts = [(t, s * sgn) for t, s in limb]
        for a, b in zip(pts, pts[1:]):
            p.seg(a, b, 1.5, (40, 30, 44, 255))
        p.dot(pts[-1], BONE)
    p.line([(1.2, -13), (-7, 0), (1.2, 13)], (190, 180, 160, 255))
    p.seg((-7, 0), (9, 0), 0.9, shaft)
    p.poly([(9, -1.4), (12.4, 0), (9, 1.4)], head)
    p.seg((-0.8, -1.6), (-0.8, 1.6), 1.6, LEATHER)


def bow_poison(p):
    _bow(p, (90, 210, 150, 255), (120, 96, 70, 255))
    p.dot((10.4, 0), (190, 255, 210, 255))


def bow_bolt(p):
    _bow(p, (40, 30, 52, 255), (52, 40, 60, 255))
    p.seg((8, -1.2), (8, 1.2), 0.9, (140, 70, 190, 255))


def poison_trail(p):
    p.poly([(0, -1.2), (14, -0.4), (20, 0), (14, 0.4), (0, 1.2)], (70, 190, 130, 200))
    p.line([(0, 0), (20, 0)], (190, 255, 210, 255))


def bolt_trail(p):
    p.poly([(0, -1.6), (14, -0.6), (20, 0), (14, 0.6), (0, 1.6)], (90, 40, 130, 200))
    p.line([(0, 0), (20, 0)], (200, 140, 255, 255))


ITEMS.update({
    "bow-of-lethe-poison": (bow_poison, {"socket": "main", "pose": "bow", "muzzle": [12, 0], "fx": "poison-trail"}),
    "bow-of-lethe-bolt": (bow_bolt, {"socket": "main", "pose": "bow", "muzzle": [12, 0], "fx": "bolt-trail"}),
    "poison-trail": (poison_trail, {"socket": "fx", "pose": "fx"}),
    "bolt-trail": (bolt_trail, {"socket": "fx", "pose": "fx"}),
})


def open_scripture(p):
    """the Vengeful Scripture held open: two pages of burning script in an iron-bound cover"""
    p.poly([(-1, -6.4), (6.6, -5.6), (6.6, 5.6), (-1, 6.4)], (96, 30, 30, 255))          # cover
    p.poly([(0, -5.6), (5.8, -4.8), (5.6, -0.3), (0, -0.4)], (226, 214, 176, 255))      # left page
    p.poly([(0, 0.4), (5.6, 0.3), (5.8, 4.8), (0, 5.6)], (214, 200, 160, 255))          # right page
    for t in (1.2, 2.4, 3.6, 4.8):
        p.line([(t, -4.6), (t, -1.0)], (196, 120, 40, 255))
        p.line([(t, 1.0), (t, 4.6)], (196, 120, 40, 255))
    p.seg((0, -6.2), (0, 6.2), 1.0, (70, 20, 20, 255))                                  # spine
    p.dot((5.8, 0), (255, 236, 160, 255))
    for k in range(3):
        p.dot((-1.8 - k * 1.2, 5.4 + k * 0.8), IRON)


ITEMS["vengeful-scripture"] = (open_scripture, {"socket": "main", "pose": "tome", "muzzle": [7, 0], "fx": "scripture-light"})
