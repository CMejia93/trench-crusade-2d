"""The Procession at 96 px (APP-63 P6): the Trench Pilgrims' painter (pilgrims96.py, itself the New Antioch soldier painter) with a look for each
model the Procession has of its own (Lazarist Prophet, Lazarist Communicant, Lazarist Castigator, Leper-Pilgrim, Leper-Knight), three heads of
their own (mitre, iron capirote over a gas mask, leper's hood) and a pair of loudspeaker horns carried on the Prophet's back. Original designs;
no official art is copied.

The Stigmatic Nun, Ecclesiastic Prisoner and Anchorite Shrine of the Procession are the Pilgrims' figures with the same kit (they map to
the Pilgrims' sheets in SpriteRows.SAME_FIGURE); the hired Mercenaries draw P1's, the Court's and P5's sheets.

Run from this folder: `python3 procession96.py` bakes every look into out96/ and writes out96/procession-peek.png (a contact sheet);
`python3 procession96.py leper-knight` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/procession/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
import pilgrims96 as P
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones)

PURPLE, PURPLE_HI, PURPLE_SH = c(96, 44, 112), c(146, 84, 164), c(60, 28, 74)
LEPER, LEPER_SH = c(150, 160, 134), c(100, 112, 90)                               # grey-green rotting skin
SORE = c(176, 70, 60)

_painters = A.painters


def painters(o):
    back0, torso, skirt, head0, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def back(d, g, p, fi, side):
        back0(d, g, p, fi, side)
        if side > 0 or not o.get("horns"):
            return
        B, bw = g.body, T.BW                                                     # two loudspeaker horns on an iron frame across the shoulders
        seg(d, g, B(-5, 20, -4.6 * bw), B(-5, 20, 4.6 * bw), 1.6, IRON)
        for z in (-1, 1):
            poly(d, g, [B(-5.4, 18.6, z * 3.2 * bw), B(-5.4, 21.4, z * 3.2 * bw), B(-13.5, 25, z * 5.6 * bw), B(-13.5, 15, z * 5.6 * bw)], BRZ)
            line(d, g, [B(-5.4, 21.4, z * 3.2 * bw), B(-13.5, 25, z * 5.6 * bw)], BRZ_HI)
            disc(d, g.s(B(-13.7, 20, z * 5.6 * bw)), 3.0, IRON_SH)
            disc(d, g.s(B(-13.9, 20, z * 5.6 * bw)), 1.5, c(26, 22, 22))

    def face(d, g):
        disc(d, g.s(g.J["head"]), 4.8, SKIN)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=SKIN_SH)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        if h == "mitre":                                                         # a tall two-peaked bishop's mitre in purple and gold, a grey beard
            face(d, g)
            poly(d, g, [hp(4.2, -1.0, -4.0), hp(4.2, -1.0, 4.0), hp(5.2, -6.4, 2.4), hp(5.6, -10.8, 0), hp(5.2, -6.4, -2.4)], c(190, 190, 184))
            poly(d, g, [hp(-4.6, 3.2, 4.6), hp(-4.6, 3.2, -4.6), hp(-1.0, 20, -1.6), hp(0.4, 21.6, 0), hp(-1.0, 20, 1.6)], PURPLE)
            poly(d, g, [hp(-4.6, 3.2, 4.6), hp(4.6, 3.2, 4.6), hp(3.0, 18, 1.4), hp(0.4, 21.6, 0), hp(-1.0, 20, 1.6)], PURPLE)
            poly(d, g, [hp(4.6, 3.2, -4.6), hp(4.6, 3.2, 4.6), hp(3.0, 18, 1.4), hp(3.0, 18, -1.4)], PURPLE_HI)
            line(d, g, [hp(-4.6, 3.2, 4.6), hp(4.6, 3.2, 4.6)], GOLD)
            line(d, g, [hp(4.6, 3.2, 4.6), hp(3.0, 18, 1.4), hp(0.4, 21.6, 0)], GOLD_HI)
            seg(d, g, hp(4.7, 4.0, 0), hp(4.7, 14, 0), 1.4, GOLD)
            seg(d, g, hp(4.8, 9, -2.2), hp(4.8, 9, 2.2), 1.4, GOLD)
            seg(d, g, hp(5.2, 0.6, -2.2), hp(5.4, 0.6, -0.8), 1.2, c(255, 220, 150))
            seg(d, g, hp(5.2, 0.6, 0.8), hp(5.4, 0.6, 2.2), 1.2, c(255, 220, 150))
        elif h == "ironcap":                                                     # an iron capirote (a bolted cone) over a gas mask: round lit lenses, a filter
            HD, HD_HI, HD_SH = o["hood"]
            disc(d, g.s(g.J["head"]), 5.4, HD_SH)
            poly(d, g, [hp(-4.4, 4, 4.8), hp(4.6, 4, 4.8), hp(2.4, 14.6, 1.0), hp(0, 21, 0), hp(-2.4, 14.6, -1.0), hp(-4.4, 4, -4.8), hp(4.6, 4, -4.8)], HD)
            line(d, g, [hp(4.6, 4, 4.8), hp(2.4, 14.6, 1.0), hp(0, 21, 0)], HD_HI)
            for u in (7.0, 11.4, 15.6):
                line(d, g, [hp(4.4 - u * 0.12, u, 4.4 - u * 0.2), hp(4.4 - u * 0.12, u, -4.4 + u * 0.2)], HD_SH)
            poly(d, g, [hp(-4.4, 3, 4.8), hp(-4.4, 3, -4.8), hp(-6, -4, -4.2), hp(-6, -4, 4.2)], HD_SH)
            poly(d, g, [hp(5.0, 3.4, -4.2), hp(5.0, 3.4, 4.2), hp(5.4, -3.6, 3.4), hp(5.4, -3.6, -3.4)], c(54, 50, 50))
            for z in (-1.9, 1.9):
                disc(d, g.s(hp(5.8, 0.8, z)), 1.5, c(150, 168, 150))
                disc(d, g.s(hp(5.9, 0.8, z)), 0.8, c(255, 200, 110))
            disc(d, g.s(hp(6.6, -2.8, 0)), 1.9, IRON)
            disc(d, g.s(hp(6.8, -2.8, 0)), 0.9, IRON_SH)
        elif h == "leper":                                                       # a torn grey hood over wrapped rag, sores showing, a small bell on a cord
            disc(d, g.s(g.J["head"]), 5.4, o["hood"][2])
            face(d, g)
            disc(d, g.s(g.J["head"]), 4.8, LEPER)
            for z, u in ((-2.4, 2.2), (2.0, -1.2), (-0.6, -3.2)):
                disc(d, g.s(hp(4.8, u, z)), 1.0, SORE)
            for z in (-1.5, 1.5):
                seg(d, g, hp(5.0, 0.8, z - 0.5), hp(5.0, 0.8, z + 0.5), 1.0, c(30, 22, 22))
            HD, HD_HI, HD_SH = o["hood"]
            poly(d, g, [hp(5.0, 5.0, 0), hp(3.8, 5.6, 4.2), hp(-2.0, 6.8, 2.8), hp(-6.6, 2.0, 0), hp(-5.8, -5.6, 3.8), hp(1.0, -4.0, 5.0), hp(3.4, 3.0, 4.6)], HD)
            poly(d, g, [hp(5.0, 5.0, 0), hp(3.8, 5.6, -4.2), hp(-2.0, 6.8, -2.8), hp(-6.6, 2.0, 0), hp(-5.8, -5.6, -3.8), hp(1.0, -4.0, -5.0), hp(3.4, 3.0, -4.6)], HD)
            line(d, g, [hp(3.8, 5.6, 4.2), hp(-2.0, 6.8, 2.8), hp(-6.6, 2.0, 0)], HD_HI)
            seg(d, g, hp(4.8, -3.8, -3.0), hp(5.4, -5.6, 0), 0.8, c(120, 96, 54))  # the bell on its cord
            disc(d, g.s(hp(5.6, -6.4, 0)), 1.4, BRZ)
            d.point(g.s(hp(5.8, -6.8, 0)), fill=BRZ_HI)
        else:
            head0(d, g, p)

    return back, torso, skirt, new_head, arm, leg


A.painters = painters

LOOKS = {
    "lazarist-prophet": dict(name="Lazarist Prophet", base=32, coat=tones(70, 36, 86), skirt=20, head="mitre", cape=tones(52, 28, 66), surplice=tones(222, 214, 190), stole=(GOLD, GOLD_HI),
                             beads=True, horns=True, pauldron=tones(60, 54, 70), belt=True, melee="sword-axe", ranged="automatic-pistol"),
    "lazarist-communicant": dict(name="Lazarist Communicant", base=40, bulk=1.5, coat=tones(78, 52, 94), skirt=6, plate=tones(92, 84, 98), head="ironcap", hood=tones(112, 108, 112),
                                 cross=GOLD, pauldron=tones(104, 96, 112), big=True, greaves=tones(92, 84, 98), belt=True, melee="great-flail-scourge", ranged="pistol"),
    "lazarist-castigator": dict(name="Lazarist Castigator", base=32, coat=tones(150, 136, 120), skirt=15, head="capirote", hood=tones(58, 34, 70), belt=True, ragged=True,
                                cape=tones(70, 40, 84), tabard=(PURPLE, GOLD), melee="flail-scourge", ranged="pistol"),
    "leper-pilgrim": dict(name="Leper-Pilgrim", base=25, bulk=0.95, coat=tones(120, 112, 92), skirt=11, head="leper", hood=tones(104, 100, 88), cape=tones(92, 88, 76), ragged=True,
                          puttees=tones(98, 92, 76), belt=True, melee="trench-club", ranged="bolt-action-rifle"),
    "leper-knight": dict(name="Leper-Knight", base=32, bulk=1.1, coat=tones(70, 44, 84), skirt=14, plate=tones(124, 120, 128), head="greathelm", helm=tones(124, 120, 128), tabard=(PURPLE, BONE),
                         cape=tones(86, 56, 100), pauldron=tones(140, 136, 144), greaves=tones(112, 108, 116), belt=True, melee="great-sword-axe", ranged="pistol"),
}
A.LOOKS.update(LOOKS)
FIXED = set()


def kit_of(uid):
    m = K._M[uid]
    out = [w for w in m["weapons"] if w in I.ITEMS]
    for w in A.WEAPONS:
        e = K._W.get(w)
        if not e or w in out or "ARMOURY:PROCESSION" not in e["tags"]:
            continue
        reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-TP:") or t.startswith("REQ-PROCESSION:")]
        if all(uid in r or any(x in m["keywords"] for x in r) for r in reqs):
            out.append(w)
    return list(dict.fromkeys(out))


A.kit_of = kit_of
PR_WEAPONS = [w for w, e in K._W.items() if "ARMOURY:PROCESSION" in e["tags"]]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + PR_WEAPONS))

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
    A.peek(ids, "procession-peek.png")
