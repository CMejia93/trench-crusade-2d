"""The six Mercenaries New Antioch hires at 96 px (APP-63 P1): the New Antioch soldier painter (antioch96.py) with a look for each
Mercenary. Original designs; no official art is copied. The same figure serves the Sultanate, Trench Pilgrims and Procession entries of a
Mercenary (SpriteRows.SAME_FIGURE) and the three Mamluk Faris loadouts, whose weapons are all rows of one sheet.

Run from this folder: `python3 mercna96.py` bakes all six into out96/ and writes out96/mercenaries-peek.png (a contact sheet);
`python3 mercna96.py observer` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/mercenaries/."""
import sys
import kit as K
import items as I
import antioch96 as A
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, BONE, RED, RED_HI, GOLD, GOLD_HI, c, tones, _it)

FIRE, FIRE_HI = (232, 112, 36, 255), (255, 208, 96, 255)
GLASS = (138, 206, 190, 255)


# ---------- the Mercenaries' own weapons ----------
def iron_fists(p):                                                              # studded iron gauntlets
    p.seg((-5, 0), (1.4, 0), 3.6, IRON)
    p.disc((2.6, 0), 2.9, IRON_SH)
    p.disc((2.6, -0.4), 2.2, IRON)
    for t in (-1.6, 0, 1.6):
        p.dot((5, t), IRON_HI)
    p.line([(-5, -1.8), (1.4, -1.8)], IRON_HI)


def vivisector(p):                                                              # a long surgical frame: saw-blade, scalpel and a vial of reagent
    p.seg((-7, 0), (12, 0), 1.6, STEEL)
    p.seg((-2, 0), (-2, 3.6), 1.3, IRON)
    p.poly([(12, -3.2), (21, -1.2), (21, 1), (12, 2.6)], STEEL)
    p.line([(12, -3.2), (21, -1.2)], STEEL_HI)
    for t in range(5):
        p.dot((13 + t * 1.8, 2.6 - t * 0.35 + 1), IRON_SH)
    p.disc((6, -2.6), 1.8, GLASS)
    p.seg((6, -4.8), (6, -3.6), 1.1, BRZ)


def spear_of_the_synod(p):                                                      # a leaf-bladed spear, a gold collar and a red pennant
    p.seg((-8, 0), (20, 0), 1.6, WOOD)
    p.line([(-8, -0.9), (20, -0.9)], WOOD_HI)
    p.poly([(20, -2.6), (29, 0), (20, 2.6), (22.4, 0)], STEEL)
    p.line([(20, -2.6), (29, 0)], STEEL_HI)
    p.seg((19, -2.4), (19, 2.4), 1.4, GOLD)
    p.poly([(16, 0.8), (16, 4.6), (9.6, 4.8), (11, 2.6), (9.6, 0.8)], RED)
    p.line([(16, 0.8), (9.6, 0.8)], RED_HI)


def gavel_of_justice(p):                                                        # a block of iron on a short haft, lit from within
    p.seg((-4, 0), (8, 0), 1.9, WOOD)
    p.poly([(8, -4.6), (15, -4.6), (15, 4.6), (8, 4.6)], IRON)
    p.line([(8, -4.6), (15, -4.6)], IRON_HI)
    p.line([(8, 4.6), (15, 4.6)], IRON_SH)
    p.seg((15, -3), (15, 3), 1.4, FIRE)
    p.poly([(15, -3.2), (19.4, -1), (17, 0), (19.8, 1.6), (15, 3.2)], FIRE)
    p.poly([(15.4, -1.6), (18, -0.2), (15.4, 1.4)], FIRE_HI)
    p.seg((-4, 0), (-6.4, 0), 2.2, BRZ)


def mamluk_jezzail(p):                                                          # a very long barrel on a curved, inlaid stock
    p.poly([(-13, -1.6), (-13, 2.6), (-8, 3.4), (-4, 1.4), (-4, -1.2)], WOOD)
    p.line([(-13, -1.6), (-4, -1.2)], WOOD_HI)
    p.seg((-4, -0.4), (6, -0.4), 2.2, WOOD)
    p.seg((-3, -1.6), (23, -1.6), 1.3, IRON)
    p.line([(-3, -2.3), (23, -2.3)], IRON_HI)
    for t in (2, 8, 14, 20):
        p.seg((t, -2.6), (t, -0.6), 0.9, BRZ)
    p.seg((22, -1.6), (25, -1.6), 1.5, BRZ_HI)
    p.seg((14, -0.6), (12, 4.6), 0.9, STEEL)                                   # the rest
    p.seg((11, 4.6), (13, 4.6), 0.9, STEEL)


def mamluk_great_sword(p):                                                      # a broad curved blade, hilt and quillons of brass
    p.seg((-5, 0), (0, 0), 1.8, LEATHER)
    p.disc((-5.4, 0), 1.3, BRZ)
    p.seg((0.4, -3.2), (0.4, 3.2), 1.4, BRZ_HI)
    p.poly([(0.8, -1.8), (10, -2.6), (19, -1.6), (23, 1.4), (19, 0.6), (10, 0.2), (0.8, 1.4)], STEEL)
    p.line([(0.8, -1.8), (10, -2.6), (19, -1.6), (23, 1.4)], STEEL_HI)
    p.line([(2, 0), (18, -0.4)], IRON_SH)


I.ITEMS.update({
    "iron-fists": _it(iron_fists, "melee1"), "vivisector": _it(vivisector, "melee2"), "spear-of-the-synod": _it(spear_of_the_synod, "melee2"),
    "gavel-of-justice": _it(gavel_of_justice, "melee1"), "mamluk-jezzail": _it(mamluk_jezzail, "long", [25.6, -1.6], scale=1.1),
    "mamluk-great-sword": _it(mamluk_great_sword, "melee2"),
})


# ---------- the looks ----------
LOOKS = {
    "communicant-anti-tank-hunter": dict(name="Communicant Anti-Tank Hunter", base=40, bulk=1.36, coat=tones(70, 66, 58), skirt=9, plate=tones(104, 98, 84), head="barrel", helm=tones(104, 98, 84),
                                         cross=BONE, pauldron=tones(104, 98, 84), big=True, greaves=tones(96, 90, 78), belt=True, pack=tones(62, 56, 44), melee="iron-fists", ranged="anti-materiel-rifle"),
    "combat-biologist-antioch": dict(name="Combat Biologist", base=32, coat=tones(150, 156, 132), skirt=15, head="mask", helm=tones(110, 116, 96), satchel=True, belt=True,
                                     armband=GLASS, pack=tones(76, 90, 76), melee="vivisector", ranged="gas-grenade"),
    "observer": dict(name="Observer", base=32, coat=tones(54, 60, 88), skirt=17, head="hood", hood=tones(224, 218, 196), cape=tones(224, 218, 196), stole=(GOLD, GOLD_HI), beads=True,
                     melee="spear-of-the-synod", ranged=None),
    "witchburner-antioch": dict(name="Witchburner", base=32, coat=tones(34, 32, 38), skirt=16, plate=tones(60, 58, 64), head="greathelm", helm=tones(48, 46, 52), cross=FIRE, cape=tones(30, 24, 26),
                                tabard=(c(24, 22, 26), FIRE), pauldron=tones(60, 58, 64), greaves=tones(52, 50, 56), belt=True, ragged=True, melee="gavel-of-justice", ranged=None),
    "ammo-monk-antioch": dict(name="Mendelist Ammo Monk", base=25, coat=tones(112, 90, 62), skirt=19, head="mask", helm=tones(96, 82, 58), belt=True, pack=tones(86, 66, 44), satchel=True,
                              beads=True, stole=(c(176, 64, 44), c(222, 112, 80)), melee=None, ranged=None),
    "mamluk-faris-antioch": dict(name="Mamluk Faris", base=32, bulk=1.06, coat=tones(150, 62, 38), skirt=13, plate=tones(116, 120, 128), head="turban", cloth=tones(232, 224, 200), sash=GOLD,
                                 pauldron=tones(116, 120, 128), greaves=tones(116, 120, 128), belt=True, cape=tones(44, 96, 84), melee="mamluk-great-sword", ranged="mamluk-jezzail"),
}
# the Faris sheet carries every loadout's weapons; the others, the Mercenary's own
MORE = {"mamluk-faris-antioch": ["mamluk-jezzail", "mamluk-great-sword", "polearm", "pistol", "sword-axe"]}
A.LOOKS.update(LOOKS)
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + ["iron-fists", "vivisector", "spear-of-the-synod", "gavel-of-justice", "mamluk-jezzail", "mamluk-great-sword"]))


def kit_of(uid):
    return list(dict.fromkeys(K._M[uid]["weapons"] + MORE.get(uid, [])))


A.kit_of = kit_of

if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in LOOKS] or list(LOOKS)
    if "--peek" not in sys.argv:
        for uid_ in ids:
            A.bake(uid_)
    A.peek(ids, "mercenaries-peek.png")
