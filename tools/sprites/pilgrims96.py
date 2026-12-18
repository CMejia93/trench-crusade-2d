"""The Trench Pilgrims at 96 px (APP-63 P5): the New Antioch soldier painter (antioch96.py) with a look for each Pilgrim model, six heads of
their own (pilgrim hat, prophet, capirote, bandaged, wimple, sack) and a stone shrine carried on the Anchorite's back. Eight weapon drawings
that no earlier painter has (flail, great flail, anti-tank hammer, molotov cocktail, punt gun, warcross, bonebreaker mace, Catherine wheel).
Original designs; no official art is copied.

The Mercenaries the Pilgrims hire (Communicant Anti-Tank Hunter, Observer, Witchburner, Ammo Monk, Scripture Guardian) are drawn by P1's and
the Court's sheets (SpriteRows.SAME_FIGURE); the Sister of Saint Cosmas, whom P1 left out, is drawn here and also serves the Procession's.

Run from this folder: `python3 pilgrims96.py` bakes every look into out96/ and writes out96/pilgrims-peek.png (a contact sheet);
`python3 pilgrims96.py stigmatic-nun` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/trench-pilgrims/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
import sultanate96                                                               # the musket
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones, _it)

CLOTH, CLOTH_HI, CLOTH_SH = c(176, 168, 146), c(222, 214, 190), c(116, 108, 90)
BLOOD, BLOOD_HI = c(130, 24, 28), c(188, 46, 44)
STONE, STONE_HI, STONE_SH = c(112, 108, 100), c(160, 156, 146), c(70, 66, 62)
FLAME, FLAME_HI = c(240, 150, 50), c(255, 230, 150)
SACK, SACK_HI, SACK_SH = c(150, 126, 84), c(190, 164, 114), c(98, 80, 52)


# ---------- the Pilgrims' own weapons ----------
def flail_scourge(p):                                                            # a short haft, three knotted chains tipped with iron barbs
    p.seg((-5, 0), (6, 0), 1.7, WOOD)
    p.line([(-5, -0.8), (6, -0.8)], WOOD_HI)
    p.disc((-5.4, 0), 1.3, BRZ)
    for k, s in enumerate((-2.6, 0, 2.6)):
        pts = [(6 + j * 2.4, s * (0.4 + j * 0.34) + (0.8 if j % 2 else -0.8)) for j in range(5)]
        for a, b in zip(pts, pts[1:]):
            p.seg(a, b, 0.9, IRON_HI)
        p.disc(pts[-1], 1.5, IRON)
        p.dot((pts[-1][0] + 1.6, pts[-1][1]), STEEL_HI)


def great_flail_scourge(p):                                                      # a long two-handed haft and one heavy spiked ball on a chain
    p.seg((-12, 0), (8, 0), 2.0, WOOD)
    p.line([(-12, -1), (8, -1)], WOOD_HI)
    p.seg((-4, -2.4), (-4, 2.4), 1.3, BRZ)
    pts = [(8 + j * 2.6, (-1) ** j * 1.2) for j in range(6)]
    for a, b in zip(pts, pts[1:]):
        p.seg(a, b, 1.1, IRON_HI)
    p.disc((24, 0), 4.2, IRON)
    p.disc((23.4, -0.8), 2.6, IRON_HI)
    for a in range(8):
        r = math.radians(a * 45)
        p.seg((24 + 3.6 * math.cos(r), 3.6 * math.sin(r)), (24 + 6.6 * math.cos(r), 6.6 * math.sin(r)), 1.1, STEEL_HI)


def anti_tank_hammer(p):                                                         # a long haft, a block of cast iron on one side and a spike on the other
    p.seg((-12, 0), (14, 0), 2.1, WOOD)
    p.line([(-12, -1), (14, -1)], WOOD_HI)
    p.poly([(13, -5.4), (21, -5.4), (21, 3.6), (13, 3.6)], IRON)
    p.line([(13, -5.4), (21, -5.4)], IRON_HI)
    p.line([(13, 3.6), (21, 3.6)], IRON_SH)
    p.poly([(13, 1), (13, 3), (8, 6.4)], STEEL)
    p.seg((17, -5.4), (17, -8.8), 1.4, STEEL)
    p.disc((-12.6, 0), 1.6, BRZ)


def molotov_cocktail(p):                                                         # a glass bottle, a liquid you can see, a burning rag
    p.poly([(-0.4, -2.4), (5, -2.4), (5, 2.4), (-0.4, 2.4)], c(110, 164, 138))
    p.poly([(-0.4, -2.4), (2.6, -2.4), (2.6, 2.4), (-0.4, 2.4)], c(214, 150, 54))
    p.line([(-0.4, -2.4), (5, -2.4)], c(182, 232, 206))
    p.seg((5, -0.9), (7.4, -0.9), 1.9, c(110, 164, 138))
    p.seg((7.2, -1.2), (8.6, -2.4), 1.0, CLOTH_HI)
    p.disc((9.2, -3.2), 1.5, FLAME)
    p.dot((9.2, -3.4), FLAME_HI)


def punt_gun(p):                                                                 # a very long, fat punt barrel on a short stock
    p.poly([(-13, -1.4), (-13, 3.4), (-5, 2.2), (-5, -1.2)], WOOD)
    p.seg((-5, -0.4), (26, -0.4), 3.6, IRON)
    p.line([(-5, -2.4), (26, -2.4)], IRON_HI)
    for t in (2, 9, 16):
        p.seg((t, -2.6), (t, 1.8), 1.2, BRZ)
    p.disc((26, -0.4), 2.2, IRON_SH)
    p.seg((8, 1.6), (8, 6), 1.1, IRON)                                           # a swivel pin
    p.disc((8, 6.4), 1.4, IRON_SH)


def warcross(p):                                                                 # a small iron cross wired to a charge, a short fuse
    p.seg((-3, 0), (4, 0), 1.8, IRON)
    p.seg((0, -3.8), (0, 3.8), 1.8, IRON)
    p.seg((-3, 0), (4, 0), 1.0, IRON_HI)
    p.disc((0.6, 0), 1.7, BRZ)
    p.dot((0.6, -0.2), BRZ_HI)
    p.seg((4, 0), (5.4, -1.8), 0.9, CLOTH_HI)
    p.dot((5.8, -2.4), FLAME)


def bonebreaker_mace(p):                                                         # a massive stone-headed mace, flanged with bone
    p.seg((-8, 0), (12, 0), 2.6, WOOD)
    p.line([(-8, -1.2), (12, -1.2)], WOOD_HI)
    p.poly([(11, -6.4), (22, -5.4), (24, 0), (22, 5.4), (11, 6.4)], STONE)
    p.line([(11, -6.4), (22, -5.4), (24, 0)], STONE_HI)
    p.line([(11, 6.4), (22, 5.4)], STONE_SH)
    for t, s in ((14, -6.8), (18, -6.4), (22, -6.0), (14, 6.8), (18, 6.4), (22, 6.0)):
        p.seg((t, s * 0.85), (t + 1.4, s * 1.35), 1.4, BONE)
    p.dot((25, 0), BONE)
    p.disc((-8.6, 0), 1.7, BRZ)


def catherine_wheel(p):                                                          # a spiked cartwheel carried edge-on from a stout pole
    p.seg((-10, 0), (6, 0), 2.4, WOOD)
    p.line([(-10, -1.1), (6, -1.1)], WOOD_HI)
    cx = 17
    p.disc((cx, 0), 10.4, IRON_SH)
    p.disc((cx, 0), 8.2, WOOD)
    p.disc((cx, 0), 6.6, c(90, 60, 38))
    for a in range(8):
        r = math.radians(a * 45 + 22)
        p.seg((cx, 0), (cx + 8.6 * math.cos(r), 8.6 * math.sin(r)), 1.1, WOOD_HI)
        p.seg((cx + 10 * math.cos(r), 10 * math.sin(r)), (cx + 14 * math.cos(r), 14 * math.sin(r)), 1.4, STEEL)
    p.disc((cx, 0), 2.4, BRZ)
    p.dot((cx, -0.4), BRZ_HI)


I.ITEMS.update({
    "flail-scourge": _it(flail_scourge, "melee1"), "great-flail-scourge": _it(great_flail_scourge, "melee2"), "anti-tank-hammer": _it(anti_tank_hammer, "melee2"),
    "molotov-cocktail": _it(molotov_cocktail, "grenade"), "punt-gun": _it(punt_gun, "heavy", [26.8, -0.4], scale=1.0), "warcross": _it(warcross, "grenade"),
    "bonebreaker-mace": _it(bonebreaker_mace, "melee2", scale=0.78), "catherine-wheel": _it(catherine_wheel, "melee2", scale=0.7),
})
TP_WEAPONS = [w for w, e in K._W.items() if "ARMOURY:TP" in e["tags"]]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + TP_WEAPONS))


# ---------- the Pilgrims' heads and the Anchorite's shrine, wrapped round the soldier painter ----------
_painters = A.painters


def painters(o):
    back0, torso, skirt, head, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def back(d, g, p, fi, side):
        back0(d, g, p, fi, side)
        if side > 0 or not o.get("shrine"):
            return
        B, bw = g.body, T.BW                                                     # a stone shrine carried on the back: a niche, a face of the saint, candles
        poly(d, g, [B(-3, 24, -6.6 * bw), B(-3, 24, 6.6 * bw), B(-3, 0, 7.4 * bw), B(-13, 0, 7.4 * bw), B(-13, 22, 6.6 * bw), B(-13, 26, 0), B(-13, 22, -6.6 * bw), B(-13, 0, -7.4 * bw), B(-3, 0, -7.4 * bw)], STONE)
        line(d, g, [B(-13, 0, 7.4 * bw), B(-13, 22, 6.6 * bw), B(-13, 26, 0)], STONE_HI)
        line(d, g, [B(-13, 26, 0), B(-13, 22, -6.6 * bw), B(-13, 0, -7.4 * bw)], STONE_SH)
        poly(d, g, [B(-13.2, 6, -4 * bw), B(-13.2, 6, 4 * bw), B(-13.2, 20, 3.4 * bw), B(-13.2, 22.6, 0), B(-13.2, 20, -3.4 * bw)], c(34, 30, 28))
        disc(d, g.s(B(-13.4, 16, 0)), 2.4, BONE)                                  # the saint's face in the niche
        seg(d, g, B(-13.5, 15.4, -1.2), B(-13.5, 15.4, 1.2), 0.9, c(40, 30, 28))
        line(d, g, [B(-13.4, 12.8, -1.2), B(-13.4, 12.8, 1.2)], BLOOD)
        for z in (-3.0, 3.0):
            seg(d, g, B(-13.4, 6.2, z * bw), B(-13.4, 9.4, z * bw), 1.4, CLOTH_HI)
            disc(d, g.s(B(-13.4, 10.4 + (p.get("tail", 0) * 8) % 2 * 0.5, z * bw)), 1.3, FLAME)
            d.point(g.s(B(-13.4, 10.6, z * bw)), fill=FLAME_HI)
        seg(d, g, B(-13.4, 3.4, -5 * bw), B(-13.4, 3.4, 5 * bw), 1.6, STONE_SH)

    def face(d, g, skin=SKIN, shade=SKIN_SH):
        disc(d, g.s(g.J["head"]), 4.8, skin)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=shade)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        HC, HC_HI, HC_SH = o.get("cloth") or (CLOTH, CLOTH_HI, CLOTH_SH)
        if h == "pilgrim":                                                       # a broad round pilgrim hat on a rope band, a bristled jaw
            face(d, g)
            for z in (-2.6, 0.0, 2.6):
                d.point(g.s(hp(4.6, -3.4, z)), fill=c(60, 46, 36))
            brim = [hp(math.cos(k * math.pi / 8) * 7.6, 2.8, math.sin(k * math.pi / 8) * 7.4) for k in range(16)]
            poly(d, g, [hp(-3.6, 2.6, 4.2), hp(-3.0, 8.4, 3.4), hp(0, 10.2, 1.8), hp(3.0, 8.4, 3.4), hp(3.8, 2.6, 4.2), hp(3.8, 2.6, -4.2), hp(3.0, 8.4, -3.4), hp(0, 10.2, -1.8), hp(-3.0, 8.4, -3.4), hp(-3.6, 2.6, -4.2)], HC)
            poly(d, g, brim, HC)
            line(d, g, brim[:6], HC_HI)
            line(d, g, [hp(-3.6, 2.6, 4.2), hp(3.8, 2.6, 4.2)], c(70, 50, 34))
            seg(d, g, hp(0, 2.8, 4.2), hp(0.6, -3.4, 4.4), 0.7, c(70, 50, 34))   # a chin cord
        elif h == "prophet":                                                     # bare brow ringed with thorns, wild grey hair, a long beard
            poly(d, g, [hp(-4, 6, 4.4), hp(-9.4, 4, 3.6), hp(-11, -4, 3.0), hp(-9.2, -10, 2.0), hp(-4.6, -8, 3.4), hp(-3.6, -1.6, 4.6)], c(176, 176, 172))
            face(d, g)
            poly(d, g, [hp(4.2, -1.0, -4.0), hp(4.2, -1.0, 4.0), hp(5.4, -7.4, 2.4), hp(6.0, -12.6, 0), hp(5.4, -7.4, -2.4)], c(196, 196, 190))
            line(d, g, [hp(4.2, -1.0, 4.0), hp(5.4, -7.4, 2.4), hp(6.0, -12.6, 0)], c(238, 238, 232))
            for k in range(9):                                                   # the crown of thorns
                a = k * math.pi / 4.5 + 0.3
                x, z = 0.4 + 5.4 * math.cos(a), 5.4 * math.sin(a)
                seg(d, g, hp(x, 3.4, z), hp(x * 1.15, 5.4, z * 1.15), 0.9, c(70, 48, 30))
            line(d, g, [hp(math.cos(a) * 5.2 + 0.4, 3.4, math.sin(a) * 5.2) for a in [k * math.pi / 8 for k in range(16)]], c(96, 66, 40))
            seg(d, g, hp(5.2, 0.6, -2.2), hp(5.4, 0.6, -0.8), 1.2, c(255, 220, 150))
            seg(d, g, hp(5.2, 0.6, 0.8), hp(5.4, 0.6, 2.2), 1.2, c(255, 220, 150))
        elif h == "capirote":                                                    # a tall cone hood with two eye slits, a stained hem
            HD, HD_HI, HD_SH = o["hood"]
            disc(d, g.s(g.J["head"]), 5.4, HD)
            poly(d, g, [hp(-4.4, 4, 4.8), hp(4.6, 4, 4.8), hp(2.4, 14.6, 1.0), hp(0, 20, 0), hp(-2.4, 14.6, -1.0), hp(-4.4, 4, -4.8), hp(4.6, 4, -4.8)], HD)
            poly(d, g, [hp(-4.4, 4, 4.8), hp(-4.4, 4, -4.8), hp(-5.4, -2, -4.2), hp(-5.4, -2, 4.2)], HD_SH)
            line(d, g, [hp(4.6, 4, 4.8), hp(2.4, 14.6, 1.0), hp(0, 20, 0)], HD_HI)
            for z in (-1.6, 1.6):
                seg(d, g, hp(5.6, 1.0, z - 0.7), hp(5.6, 1.0, z + 0.7), 1.3, c(18, 14, 14))
            for z in (-3.0, -0.6, 2.0):                                          # blood across the cloth
                seg(d, g, hp(5.4, -1.0, z), hp(5.4, -4.4, z + 0.6), 1.1, BLOOD)
        elif h == "bandaged":                                                    # a head bound in strips of cloth, one lit eye, a bare jaw
            disc(d, g.s(g.J["head"]), 5.2, CLOTH_SH)
            face(d, g, SKIN, SKIN_SH)
            disc(d, g.s(g.J["head"]), 4.9, CLOTH)
            for k in range(5):
                y = 4.4 - k * 2.0
                line(d, g, [hp(-1.0 + k * 0.5, y + 2.2, -4.7), hp(5.2, y, 0), hp(-1.0 + k * 0.5, y + 2.2, 4.7)], CLOTH_HI if k % 2 else CLOTH_SH)
            seg(d, g, hp(5.5, 0.8, -2.2), hp(5.5, 0.8, -0.8), 1.1, c(24, 18, 18))
            seg(d, g, hp(5.5, 0.8, 0.8), hp(5.5, 0.8, 2.2), 1.2, c(255, 170, 90))
            for z in (-2.0, 1.4):
                seg(d, g, hp(5.4, 3.6, z), hp(5.4, -2.0, z + 0.8), 0.9, BLOOD)
        elif h == "wimple":                                                      # a nun's white wimple, a black veil behind, one red tear
            poly(d, g, [hp(-4.4, 5, 4.4), hp(-8.6, 2, 3.6), hp(-10, -8, 3.2), hp(-4.6, -10, 3.6), hp(-3.8, -2, 4.6)], c(26, 24, 30))
            face(d, g, SKIN, SKIN_SH)
            poly(d, g, [hp(-4.8, 5.8, 4.6), hp(-0.4, 7.6, 3.4), hp(4.4, 4.6, 4.4), hp(5.0, 1.6, 4.6), hp(5.0, 1.6, -4.6), hp(4.4, 4.6, -4.4), hp(-0.4, 7.6, -3.4), hp(-4.8, 5.8, -4.6)], HC)
            poly(d, g, [hp(-4.2, 0, 4.8), hp(1, -2, 4.6), hp(1, -9.4, 3.6), hp(-5, -10, 4.2)], HC)
            poly(d, g, [hp(-4.2, 0, -4.8), hp(1, -2, -4.6), hp(1, -9.4, -3.6), hp(-5, -10, -4.2)], HC)
            line(d, g, [hp(-4.8, 5.8, 4.6), hp(-0.4, 7.6, 3.4), hp(4.4, 4.6, 4.4), hp(5.0, 1.6, 4.6)], HC_HI)
            seg(d, g, hp(4.9, 1.8, 1.6), hp(5.1, -1.6, 1.8), 0.8, BLOOD_HI)
            seg(d, g, hp(5.0, 6.0, -1.0), hp(5.0, 6.0, 1.0), 0.9, BLOOD)
        elif h == "sack":                                                        # a burlap sack over the head, a rope at the neck, two cut eyes, a stitched mouth
            disc(d, g.s(g.J["head"]), 5.4, SACK)
            poly(d, g, [hp(-4.4, 5.6, 4.6), hp(0.4, 7.4, 3.2), hp(4.6, 5.2, 4.4), hp(5.4, -1, 4.6), hp(5.4, -1, -4.6), hp(4.6, 5.2, -4.4), hp(0.4, 7.4, -3.2), hp(-4.4, 5.6, -4.6)], SACK)
            poly(d, g, [hp(-4.4, 5.6, 4.6), hp(-5.6, -3, 4.4), hp(-5.6, -3, -4.4), hp(-4.4, 5.6, -4.6)], SACK_SH)
            line(d, g, [hp(4.6, 5.2, 4.4), hp(5.4, -1, 4.6)], SACK_HI)
            for z in (-1.7, 1.7):
                disc(d, g.s(hp(5.5, 1.4, z)), 0.9, c(20, 16, 14))
            line(d, g, [hp(5.4, -2.0, -1.8), hp(5.5, -2.4, -0.6), hp(5.5, -2.0, 0.6), hp(5.4, -2.4, 1.8)], c(60, 44, 30))
            seg(d, g, hp(0.6, -4.4, -4.8), hp(0.6, -4.4, 4.8), 1.5, c(110, 84, 54))
        else:
            head(d, g, p)

    return back, torso, skirt, new_head, arm, leg


A.painters = painters


# ---------- the looks ----------
LOOKS = {
    "trench-pilgrim": dict(name="Trench Pilgrim", base=25, coat=tones(112, 90, 62), skirt=11, head="pilgrim", cloth=tones(112, 94, 60), belt=True, pack=tones(88, 70, 46),
                           cape=tones(84, 66, 46), ragged=True, puttees=tones(98, 90, 74), melee="trench-club", ranged="bolt-action-rifle"),
    "war-prophet": dict(name="War Prophet", base=32, coat=tones(104, 70, 46), skirt=20, head="prophet", cape=tones(124, 34, 36), stole=(GOLD, GOLD_HI), beads=True, belt=True,
                        pauldron=tones(120, 120, 126), melee="sword-axe", ranged="automatic-pistol"),
    "castigator": dict(name="Castigator", base=32, coat=tones(150, 140, 116), skirt=15, head="capirote", hood=tones(184, 176, 154), belt=True, ragged=True, cape=tones(140, 120, 96),
                       tabard=(BLOOD, BONE), melee="flail-scourge", ranged="pistol"),
    "communicant": dict(name="Communicant", base=40, bulk=1.5, coat=tones(124, 98, 84), skirt=6, plate=tones(104, 90, 80), head="bandaged", cloth=tones(184, 176, 154), cross=BLOOD_HI,
                        pauldron=tones(110, 100, 94), big=True, greaves=tones(104, 90, 80), belt=True, melee="great-flail-scourge", ranged="pistol"),
    "stigmatic-nun": dict(name="Stigmatic Nun", base=25, coat=tones(214, 208, 192), skirt=16, head="wimple", cloth=tones(236, 232, 218), surplice=tones(236, 230, 214), beads=True,
                          cross=BLOOD_HI, melee="trench-knife", ranged="pistol"),
    "ecclesiastic-prisoner": dict(name="Ecclesiastic Prisoner", base=25, bulk=0.95, coat=tones(124, 120, 110), skirt=11, head="sack", cape=tones(98, 94, 88), ragged=True,
                                  beads=True, melee="trench-club", ranged=None),
    "anchorite-shrine": dict(name="Anchorite Shrine", base=60, bulk=1.7, coat=tones(78, 74, 70), skirt=5, plate=tones(112, 108, 100), head="hood", hood=tones(60, 56, 54), shrine=True,
                             pauldron=tones(124, 120, 110), big=True, greaves=tones(96, 92, 86), melee="bonebreaker-mace", ranged=None),
    "sister-of-saint-cosmas-pilgrims": dict(name="Sister of Saint Cosmas", base=25, coat=tones(226, 222, 206), skirt=15, head="wimple", cloth=tones(240, 238, 228), armband=RED_HI,
                                            cross=RED_HI, satchel=True, belt=True, melee="misericordia", ranged=None),
}
BLOOD_HI = BLOOD_HI
FIXED = {"sister-of-saint-cosmas-pilgrims", "anchorite-shrine"}                 # the Sister and the Anchorite carry their own weapons only
A.LOOKS.update(LOOKS)


def kit_of(uid):
    m = K._M[uid]
    out = [w for w in m["weapons"] if w in I.ITEMS]
    if uid not in FIXED:
        for w in A.WEAPONS:
            e = K._W.get(w)
            if not e or w in out or "ARMOURY:TP" not in e["tags"]:
                continue
            reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-TP:")]
            if all(uid in r or any(x in m["keywords"] for x in r) for r in reqs):
                out.append(w)
    return list(dict.fromkeys(out))


A.kit_of = kit_of

if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in LOOKS] or list(LOOKS)
    for uid_ in ids:
        o = LOOKS[uid_]
        k = kit_of(uid_)
        for w in (o["melee"], o["ranged"]):
            assert w is None or w in k, f"{uid_}: {w} is not in its kit {k}"
    if "--peek" not in sys.argv:
        for uid_ in ids:
            A.bake(uid_)
    A.peek(ids, "pilgrims-peek.png")
