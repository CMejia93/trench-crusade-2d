"""The Heretic Naval Raiders at 96 px (APP-63 P4): the Legions' painter (heretic96.py, itself the New Antioch soldier painter) in sea colours,
with five heads of its own (sou'wester, captain's cap, diver's helm, drowned, hag) and the three weapons of the Raiders' armoury that no earlier
painter draws (boarding axe, hull drill, wrecker's torch). Everything else the Raiders carry the Legions' sheets already draw. Original designs;
no official art is copied.

The Goetic Warlock and the Sin Eater hired by the Raiders keep the Court's sheets (SpriteRows.SAME_FIGURE).

Run from this folder: `python3 naval96.py` bakes every look into out96/ and writes out96/naval-peek.png (a contact sheet);
`python3 naval96.py sea-hag` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/naval-raiders/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
import heretic96 as HL
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones, _it)

GLOW = HL.GLOW
OIL, OIL_HI, OIL_SH = c(196, 160, 52), c(236, 206, 104), c(128, 98, 30)           # oilskin yellow
BRINE, BRINE_HI = c(70, 130, 128), c(130, 196, 188)
DROWN, DROWN_SH = c(158, 190, 190), c(96, 128, 134)
KELP, KELP_SH = c(46, 86, 60), c(28, 54, 40)


# ---------- the Raiders' own weapons ----------
def boarding_axe(p):                                                             # a short hafted axe, a salt-pitted head and a hook behind
    p.seg((-5, 0), (11, 0), 1.7, WOOD)
    p.line([(-5, -0.8), (11, -0.8)], WOOD_HI)
    p.poly([(9.4, -1.4), (11.2, -6.4), (16.2, -7.4), (16.8, 1.2), (11.6, 1.4)], STEEL)
    p.line([(11.2, -6.4), (16.2, -7.4), (16.8, 1.2)], STEEL_HI)
    p.poly([(9.4, 1.0), (8.0, 4.0), (6.2, 5.6), (7.2, 2.0)], IRON)
    p.disc((-5.6, 0), 1.3, BRZ)
    p.dot((13.6, -3.4), BRINE)


def hull_drill(p):                                                               # a two-handed auger drill on a stout haft, brass collar
    p.seg((-14, 0), (4, 0), 2.2, IRON_SH)
    p.line([(-14, -1), (4, -1)], IRON_HI)
    p.disc((-3, 0), 2.6, BRZ)
    p.disc((-3.4, -0.4), 1.0, BRZ_HI)
    p.seg((4, -4.6), (4, 4.6), 1.6, IRON)
    pts = [(5 + 2.6 * k, (-1) ** k * (3.8 - 0.28 * k)) for k in range(7)]       # the bit: a zigzag spiral tapering to a point
    for a, b in zip(pts, pts[1:]):
        p.seg(a, b, 2.0, STEEL)
    p.line([(5, -3), (21, 0)], STEEL_HI)
    p.dot((23, 0), STEEL_HI)
    p.seg((-12, -3.4), (-12, 3.4), 1.2, WOOD)                                    # the handle crossbar


def wreckers_torch(p):                                                           # a cutting torch: a gas bottle at the grip, a long white-hot flame
    p.poly([(-5, -2.2), (-5, 2.4), (-1, 2.4), (-1, -2.2)], c(150, 40, 36))
    p.line([(-5, -2.2), (-1, -2.2)], c(214, 90, 80))
    p.seg((-1, 0), (7, 0), 1.7, IRON)
    p.line([(-1, -0.9), (7, -0.9)], IRON_HI)
    p.seg((6, -0.4), (8.4, -0.4), 2.2, BRZ)
    p.poly([(8.4, -1.6), (18, -0.8), (24, 0), (18, 0.8), (8.4, 1.6)], c(255, 140, 60))
    p.poly([(8.4, -0.8), (16, -0.4), (20, 0), (16, 0.4), (8.4, 0.8)], c(255, 232, 170))
    p.dot((7.6, 0), c(255, 250, 220))


I.ITEMS.update({
    "boarding-axe": _it(boarding_axe, "melee1"), "hull-drill": _it(hull_drill, "melee2", scale=1.0), "wreckers-torch": _it(wreckers_torch, "melee1"),
})
NAVAL_WEAPONS = [w for w, e in K._W.items() if "ARMOURY:NAVAL" in e["tags"]]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + NAVAL_WEAPONS))


# ---------- the Raiders' heads, wrapped round the Legions' painter ----------
_painters = A.painters


def painters(o):
    back, torso, skirt, head, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def face(d, g, skin=SKIN, shade=SKIN_SH):
        disc(d, g.s(g.J["head"]), 4.8, skin)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=shade)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        if h == "souwester":                                                    # an oilskin sou'wester: a round crown, a brim, a long flap down the neck
            face(d, g)
            OL, OH, OS = o.get("oil") or (OIL, OIL_HI, OIL_SH)
            poly(d, g, [hp(-4.4, 2.0, 4.2), hp(-9.6, -1.0, 3.4), hp(-10.6, -6.4, 2.4), hp(-5.6, -6.8, 3.6), hp(-3.6, -1.6, 4.6)], OS)
            poly(d, g, [hp(-4.4, 2.4, 4.4), hp(-3.8, 5.6, 3.4), hp(0, 7.2, 1.8), hp(3.8, 5.6, 3.4), hp(4.8, 2.4, 4.4), hp(4.8, 2.4, -4.4), hp(3.8, 5.6, -3.4), hp(0, 7.2, -1.8)], OL)
            brim = [hp(math.cos(k * math.pi / 8) * 6.4 + 0.8, 2.2, math.sin(k * math.pi / 8) * 6.2) for k in range(16)]
            poly(d, g, brim, OL)
            line(d, g, brim[:6], OH)
            line(d, g, [hp(-3.8, 5.6, 3.4), hp(0, 7.2, 1.8), hp(3.8, 5.6, 3.4)], OH)
            seg(d, g, hp(1.0, 2.4, -4.6), hp(1.0, -3.0, -4.4), 0.8, OS)          # a chin tie
        elif h == "cap":                                                        # the captain's peaked cap, a gold badge, a white-flecked beard
            face(d, g)
            poly(d, g, [hp(3.8, -2.4, -2.6), hp(3.8, -2.4, 2.6), hp(4.2, -5.4, 1.8), hp(4.2, -5.4, -1.8)], c(190, 190, 184))
            CP, CP_HI, CP_SH = o.get("cloth") or tones(26, 36, 58)
            poly(d, g, [hp(-5.2, 2.0, 4.4), hp(-4.4, 5.8, 3.6), hp(0, 7.2, 2.2), hp(4.4, 5.8, 3.6), hp(5.4, 2.4, 4.4), hp(5.4, 2.4, -4.4), hp(4.4, 5.8, -3.6), hp(0, 7.2, -2.2)], CP)
            poly(d, g, [hp(5.4, 2.6, -4.2), hp(5.4, 2.6, 4.2), hp(9.4, 1.6, 3.2), hp(9.4, 1.6, -3.2)], c(16, 18, 24))      # the peak
            line(d, g, [hp(5.4, 2.8, -4.4), hp(5.4, 2.8, 4.4)], GOLD)
            line(d, g, [hp(-4.4, 5.8, 3.6), hp(0, 7.2, 2.2), hp(4.4, 5.8, 3.6)], CP_HI)
            disc(d, g.s(hp(5.6, 4.4, 0)), 1.5, GOLD_HI)
            seg(d, g, hp(5.6, 4.2, 0), hp(5.6, 4.9, 0), 0.8, c(120, 30, 30))
        elif h == "dive":                                                       # a brass diver's helm: a rounded dome, a ring of bolts, two round lenses
            disc(d, g.s(hp(-0.4, 1.4, 0)), 5.8, BRZ)
            poly(d, g, [hp(5.0, 5.0, -4.4), hp(5.0, 5.0, 4.4), hp(6.0, -2.0, 4.6), hp(5.0, -5.4, 3.0), hp(5.0, -5.4, -3.0), hp(6.0, -2.0, -4.6)], BRZ)
            line(d, g, [hp(5.0, 5.0, 4.4), hp(6.0, -2.0, 4.6), hp(5.0, -5.4, 3.0)], BRZ_HI)
            for z in (-2.3, 2.3):
                disc(d, g.s(hp(6.0, 0.8, z)), 2.0, BRZ_HI)
                disc(d, g.s(hp(6.2, 0.8, z)), 1.3, c(24, 40, 48))
                d.point(g.s(hp(6.4, 1.4, z + 0.5)), fill=c(150, 220, 226))
            for k in range(6):                                                  # bolts round the collar
                a = k * math.pi / 3
                d.point(g.s(hp(0.4 + 3.6 * math.cos(a), -4.6, 3.8 * math.sin(a))), fill=IRON_HI)
            seg(d, g, hp(5.0, -4.4, -4.2), hp(5.0, -4.4, 4.2), 1.4, IRON_SH)
            seg(d, g, hp(0, 6.4, 0), hp(0, 9.0, 0), 1.2, BRZ_HI)
        elif h == "drowned":                                                    # a pale blue face, long sodden hair, a crown of kelp, a glow in the eyes
            poly(d, g, [hp(-4, 6, 4.4), hp(-8.6, 4, 3.6), hp(-10.4, -6, 2.8), hp(-8.4, -14, 1.8), hp(-4.6, -12, 3.4), hp(-3.6, -1.6, 4.6)], KELP_SH)
            face(d, g, DROWN, DROWN_SH)
            poly(d, g, [hp(-5, 5.4, 4.6), hp(0, 7.4, 3.6), hp(5, 5.0, 4.2), hp(5, 3.4, 4.4), hp(-3.6, 3.0, 4.8)], KELP_SH)
            for z in (-1.5, 1.5):
                seg(d, g, hp(5.2, 0.6, z - 0.7), hp(5.4, 0.6, z + 0.7), 1.1, c(150, 230, 220))
            for k in range(7):                                                  # kelp fronds laid over the brow
                z = -4.4 + k * 1.5
                seg(d, g, hp(1.0, 5.0, z), hp(-1.0 + (k % 2) * 3.6, 8.8 + (k % 3), z * 1.2), 1.5, KELP if k % 2 else BRINE)
            for z in (-2.6, 0.4, 2.8):                                          # drips down the chin
                d.point(g.s(hp(5.0, -4.6 - (z > 0) * 1.4, z)), fill=BRINE_HI)
        elif h == "hag":                                                        # a grey-green crone: a black shawl, matted weed hair, a barnacled brow, a lit eye
            poly(d, g, [hp(-5, 0.6, 4.4), hp(-9.0, -2, 3.4), hp(-9.4, -9, 2.2), hp(-4.4, -6.4, 3.8), hp(-3.8, -1.4, 4.6)], KELP_SH)
            face(d, g, c(128, 160, 140), c(78, 108, 96))
            poly(d, g, [hp(-5.2, 1.0, 4.4), hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4), hp(5.4, 2.2, 4.2), hp(5.4, 2.2, -4.2), hp(4.4, 5.6, -3.4), hp(0, 7.6, -2.0)], c(34, 40, 44))
            disc(d, g.s(hp(-0.4, 4.8, 0)), 5.0, c(34, 40, 44))
            line(d, g, [hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4)], c(84, 96, 100))
            for z in (-3.2, -1.0, 1.4, 3.4):                                    # weed strands hanging in front of the shawl
                seg(d, g, hp(4.6, 5.6, z), hp(5.6, -1.6 - (z > 0) * 2.0, z * 1.2), 1.1, KELP)
            for k in range(5):
                d.point(g.s(hp(5.0, 3.2 + (k % 2), -3.4 + k * 1.6)), fill=BONE)    # barnacles on the brow
            seg(d, g, hp(5.5, 0.7, -1.2), hp(5.5, 0.7, 1.2), 1.0, GLOW)
        else:
            head(d, g, p)

    return back, torso, skirt, new_head, arm, leg


A.painters = painters


# ---------- the looks ----------
SEA = tones(44, 62, 82)
LOOKS = {
    "heretic-raider": dict(name="Heretic Raider", base=25, coat=SEA, skirt=10, head="souwester", belt=True, armband=True, pack=tones(70, 60, 48),
                           puttees=tones(70, 78, 82), melee="boarding-axe", ranged="submachine-gun"),
    "naval-wretched": dict(name="Wretched", base=25, bulk=0.95, coat=tones(112, 98, 68), skirt=9, head="hood", hood=tones(70, 82, 70), cape=tones(60, 74, 66), ragged=True,
                           melee="trench-club", ranged=None),
    "anointed-heretic-raider": dict(name="Anointed Heretic Raider", base=32, bulk=1.2, coat=tones(30, 40, 52), skirt=8, plate=tones(80, 98, 98), head="barrel", helm=tones(80, 98, 98),
                                    cross=RED_HI, pauldron=tones(104, 28, 30), big=True, greaves=tones(70, 86, 90), melee="great-sword-axe", ranged="pistol"),
    "heretic-captain": dict(name="Heretic Captain", base=32, coat=tones(30, 44, 70), skirt=17, plate=tones(110, 116, 124), head="cap", cloth=tones(26, 36, 58), cape=tones(24, 74, 76),
                            sash=GOLD, pauldron=tones(110, 116, 124), melee="hellblade", ranged="silenced-pistol"),
    "abyssal-commando": dict(name="Abyssal Commando", base=32, coat=tones(26, 44, 52), skirt=11, head="dive", belt=True, engine=True, cape=tones(24, 52, 54), ragged=True,
                             melee="hull-drill", ranged="silenced-pistol"),
    "drowned-chorister": dict(name="Drowned Chorister", base=32, coat=tones(150, 172, 168), skirt=22, surplice=tones(40, 76, 88), head="drowned", beads=True,
                              melee="sacrificial-blade", ranged=None),
    "sea-hag": dict(name="Sea Hag", base=32, coat=tones(40, 58, 52), skirt=24, head="hag", cloth=tones(34, 40, 44), cape=tones(34, 78, 70), ragged=True, beads=True,
                    melee=None, ranged="infernal-bomb"),
}
FIXED = {"sea-hag"}
A.LOOKS.update(LOOKS)


def kit_of(uid):
    m = K._M[uid]
    out = [w for w in m["weapons"] if w in I.ITEMS]
    if uid not in FIXED:
        for w in A.WEAPONS:
            e = K._W.get(w)
            if not e or w in out or "ARMOURY:NAVAL" not in e["tags"]:
                continue
            reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-NAVAL:")]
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
    A.peek(ids, "naval-peek.png")
