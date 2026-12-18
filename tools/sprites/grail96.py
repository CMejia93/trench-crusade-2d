"""The Black Grail's humanoids at 96 px (APP-63 P7): the Procession's painter (procession96.py -> pilgrims96.py -> the New Antioch soldier painter) with
a look for each infected model: Lord of Tumours, Plague Knight, Corpse Guard, Executor, Grail Thrall, Bereaved, Herald of Beelzebub (winged) and
the Amalgam. Five heads of their own (tumour, plague beak, skull helm, fly, mass), growths and wings on the back, and the seven weapons of
the Grail's armoury that no earlier painter draws (Beelzebub's axe, plague blade, corruption belcher, infested rifle, parasite grenades, putrid
shotgun, viscera cannon). Original designs; no official art is copied.

The natural attacks (Crushing Blows, Thrall Attack, Proboscis, Gluttonous Arsenal) carry no item: each is a bare attack row (`extra`), and
SpriteRows falls back to the first `fight`/`shoot` row for them. The Grail Hound is on the four-legged rig (grailhound96.py). The Sin Eater hired
by the Grail keeps the Court's sheet (SpriteRows.SAME_FIGURE).

Run from this folder: `python3 grail96.py` bakes every look into out96/ and writes out96/grail-peek.png (a contact sheet);
`python3 grail96.py executor` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/black-grail/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
import procession96 as PR                                                        # also brings in the Pilgrims' heads and weapons
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones, _it)

FLESH, FLESH_HI, FLESH_SH = c(150, 160, 112), c(196, 204, 152), c(96, 106, 70)   # sickly green flesh
PUS, PUS_HI = c(214, 196, 90), c(246, 236, 150)
BRUISE, BRUISE_SH = c(104, 60, 96), c(66, 36, 66)
ROT, ROT_HI = c(84, 72, 46), c(124, 108, 70)
GRAIL = c(120, 214, 120)                                                         # the grail's glow


# ---------- the Grail's own weapons ----------
def beelzebubs_axe(p):                                                           # a long haft, a pitted axe head with a swarm of flies cut into it
    p.seg((-12, 0), (14, 0), 2.1, WOOD)
    p.line([(-12, -1), (14, -1)], WOOD_HI)
    p.poly([(11, -1.6), (13, -8.2), (21, -9.4), (22.4, -4), (21, 1.6), (13, 1.6)], ROT)
    p.line([(13, -8.2), (21, -9.4), (22.4, -4)], STEEL_HI)
    p.poly([(11, 1.4), (9, 5.4), (14, 3.6)], IRON)
    for x, y in ((15, -5), (18, -3.4), (17, -7), (20, -6)):
        p.dot((x, y), PUS)
    p.disc((-12.6, 0), 1.6, BRZ)


def plague_blade(p):                                                             # a long thin blade, greened with corrosion, a bone grip
    p.seg((-4, 0), (2, 0), 1.7, BONE)
    p.seg((2, -3.4), (2, 3.4), 1.5, IRON)
    p.poly([(2.4, -1.2), (20, -0.8), (24, 0), (20, 0.8), (2.4, 1.2)], STEEL)
    p.line([(2.4, -1.0), (20, -0.7), (24, 0)], FLESH_HI)
    p.line([(4, 0.2), (21, 0.2)], FLESH_SH)
    p.dot((12, 0.4), PUS)
    p.disc((-4.6, 0), 1.3, BRZ)


def corruption_belcher(p):                                                       # a brass flask-gun with a bulging reservoir that drips
    p.poly([(-9, -1.4), (-9, 3.0), (-3, 2.4), (-3, -1.2)], WOOD)
    p.seg((-3, 0.4), (14, 0.4), 3.0, IRON)
    p.line([(-3, -1.2), (14, -1.2)], IRON_HI)
    p.disc((4, 4.6), 4.2, c(96, 130, 70))
    p.disc((3.2, 3.8), 2.2, FLESH_HI)
    p.seg((4, 1.6), (4, 3), 1.6, BRZ)
    p.disc((14.6, 0.4), 2.4, IRON_SH)
    p.dot((14.8, 0.4), GRAIL)
    p.dot((4.6, 9.4), PUS)


def infested_rifle(p):                                                           # a long rifle, the stock bound in rag, the barrel crawling with grubs
    p.poly([(-14, -1), (-14, 3.4), (-4, 2.2), (-4, -1.2)], ROT)
    p.seg((-4, -0.4), (22, -0.4), 1.9, IRON)
    p.line([(-4, -1.4), (22, -1.4)], IRON_HI)
    p.seg((-8, -2.8), (-8, 4.4), 1.0, c(176, 168, 140))
    for t in (0, 5, 10, 15):
        p.seg((t, -1.8), (t + 1.4, -3.4), 0.9, FLESH_HI)
        p.dot((t + 1.6, -3.6), PUS_HI)
    p.disc((22, -0.4), 1.2, IRON_SH)


def parasite_grenades(p):                                                        # a squirming sack of eggs with a pin
    p.disc((2, 0), 3.8, ROT_HI)
    p.disc((1.2, -0.8), 2.0, FLESH_HI)
    for a in range(5):
        r = a * 72 * math.pi / 180
        p.dot((2 + 2.4 * math.cos(r), 2.4 * math.sin(r)), PUS)
    p.seg((4, -3), (6.4, -4.6), 1.0, IRON)
    p.disc((7, -5), 1.1, BRZ)


def putrid_shotgun(p):                                                           # a stubby double-barrel with a slimed stock
    p.poly([(-12, -1), (-12, 3.6), (-3, 2.4), (-3, -1)], ROT)
    p.seg((-3, -1.0), (15, -1.0), 2.1, IRON)
    p.seg((-3, 1.2), (15, 1.2), 2.1, IRON)
    p.line([(-3, -2.0), (15, -2.0)], IRON_HI)
    p.seg((2, 2.4), (2, 5.4), 1.1, FLESH)
    p.dot((2, 6.2), PUS)
    p.dot((15.4, 0.1), FLESH_SH)


def viscera_cannon(p):                                                           # a heavy hose-fed gun of brass and meat, a tank of red slurry
    p.poly([(-12, -2.4), (-12, 3.4), (-4, 3.4), (-4, -2.4)], c(120, 40, 44))
    p.line([(-12, -2.4), (-4, -2.4)], c(186, 74, 70))
    p.seg((-4, 0.4), (22, 0.4), 4.0, BRZ)
    p.line([(-4, -1.6), (22, -1.6)], BRZ_HI)
    for t in (2, 9, 16):
        p.seg((t, -2.0), (t, 2.8), 1.2, IRON)
    p.disc((22, 0.4), 2.8, IRON_SH)
    p.dot((22.4, 0.4), GRAIL)
    p.seg((-4, 2.6), (2, 6.4), 1.4, FLESH_SH)


I.ITEMS.update({
    "beelzebubs-axe": _it(beelzebubs_axe, "melee2", scale=0.85), "plague-blade": _it(plague_blade, "melee1"), "corruption-belcher": _it(corruption_belcher, "heavy", [15.4, 0.4]),
    "infested-rifle": _it(infested_rifle, "long", [23.4, -0.4], scale=1.0), "parasite-grenades": _it(parasite_grenades, "grenade"),
    "putrid-shotgun": _it(putrid_shotgun, "long", [16.4, 0]), "viscera-cannon": _it(viscera_cannon, "heavy", [23.4, 0.4], scale=0.95),
})
GR_WEAPONS = [w for w, e in K._W.items() if "ARMOURY:GRAIL" in e["tags"]]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + GR_WEAPONS))


# ---------- heads, growths and wings ----------
_painters = A.painters


def painters(o):
    back0, torso, skirt, head0, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def back(d, g, p, fi, side):
        if o.get("wings") and side < 0:                                          # a fly's wings, veined and pale, beating
            B, bw = g.body, T.BW
            beat = math.sin(p.get("tail", 0) * 2 * math.pi) * 4.0
            for z in (-1, 1):
                poly(d, g, [B(-3.4, 17, z * 2.4 * bw), B(-9, 30 + beat, z * 9 * bw), B(-13, 25 + beat, z * 13 * bw), B(-9, 8, z * 8 * bw), B(-3.4, 12, z * 2.4 * bw)], c(176, 190, 170))
                line(d, g, [B(-3.4, 17, z * 2.4 * bw), B(-13, 25 + beat, z * 13 * bw)], c(120, 140, 110))
                line(d, g, [B(-3.4, 15, z * 2.4 * bw), B(-9, 8, z * 8 * bw)], c(120, 140, 110))
        back0(d, g, p, fi, side)
        if side > 0 or not o.get("growths"):
            return
        B, bw = g.body, T.BW                                                     # tumours on the back and shoulders
        for u, z, r in o["growths"]:
            disc(d, g.s(B(-4.2, u, z * bw)), r, FLESH_SH)
            disc(d, g.s(B(-4.6, u + 0.5, z * bw)), r * 0.72, FLESH)
            d.point(g.s(B(-5.0, u + r * 0.4, z * bw)), fill=PUS_HI)

    def face(d, g, skin=FLESH, shade=FLESH_SH):
        disc(d, g.s(g.J["head"]), 4.8, skin)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=shade)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        if h == "tumour":                                                        # a bald, lumpy head swollen with boils, a drooping jaw
            face(d, g)
            for u, z, r in ((4.4, 3.4, 2.2), (3.0, -3.6, 1.9), (-2.4, 4.0, 1.6), (-3.8, -3.2, 2.1), (5.6, 0.4, 1.7), (-0.4, -4.4, 1.4)):
                disc(d, g.s(hp(0.8, u, z)), r, FLESH_SH)
                disc(d, g.s(hp(1.2, u + 0.3, z)), r * 0.72, FLESH_HI)
            seg(d, g, hp(5.2, 0.6, -2.2), hp(5.4, 0.6, -0.8), 1.2, PUS_HI)
            seg(d, g, hp(5.2, 0.6, 0.8), hp(5.4, 0.6, 2.2), 1.2, PUS_HI)
            seg(d, g, hp(4.9, -3.6, -1.6), hp(4.9, -5.6, 1.6), 1.2, c(60, 30, 30))
        elif h == "beak":                                                        # a plague knight's helm: a rounded steel dome and a long hooked beak, green lenses
            H, H_HI, H_SH = o["helm"]
            disc(d, g.s(g.J["head"]), 5.4, H)
            poly(d, g, [hp(-4.8, 5.6, 4.8), hp(1, 7.4, 3.4), hp(4.6, 4.6, 4.6), hp(5.2, -2, 4.6), hp(5.2, -2, -4.6), hp(4.6, 4.6, -4.6), hp(1, 7.4, -3.4), hp(-4.8, 5.6, -4.6)], H)
            line(d, g, [hp(-4.8, 5.6, 4.8), hp(1, 7.4, 3.4), hp(4.6, 4.6, 4.6)], H_HI)
            poly(d, g, [hp(4.6, 3.0, -1.8), hp(4.6, 3.0, 1.8), hp(9.6, -0.6, 1.0), hp(12.4, -5.2, 0.4), hp(9.8, -4.2, 0), hp(9.6, -0.6, -1.0)], H_SH)
            line(d, g, [hp(4.6, 3.0, 1.8), hp(9.6, -0.6, 1.0), hp(12.4, -5.2, 0.4)], H_HI)
            for z in (-2.2, 2.2):
                disc(d, g.s(hp(5.5, 1.6, z)), 1.5, c(26, 40, 26))
                disc(d, g.s(hp(5.6, 1.6, z)), 0.8, GRAIL)
            line(d, g, [hp(-4.8, -2, 4.4), hp(5.2, -2, 4.6)], H_SH)
        elif h == "skull":                                                       # a corpse guard's grim helm: a skull face-plate over a rotted shroud
            H, H_HI, H_SH = o["helm"]
            disc(d, g.s(g.J["head"]), 5.4, o["shroud"][1])
            poly(d, g, [hp(-5, 5.4, 4.8), hp(1, 7.0, 3.4), hp(4.8, 5.0, 4.6), hp(5.4, -3, 4.6), hp(5.4, -3, -4.6), hp(4.8, 5.0, -4.6), hp(1, 7.0, -3.4), hp(-5, 5.4, -4.8)], H)
            line(d, g, [hp(-5, 5.4, 4.8), hp(1, 7.0, 3.4), hp(4.8, 5.0, 4.6)], H_HI)
            poly(d, g, [hp(5.0, 4.4, -3.6), hp(5.0, 4.4, 3.6), hp(5.7, -3.6, 3.0), hp(5.7, -3.6, -3.0)], BONE)
            for z in (-1.9, 1.9):
                disc(d, g.s(hp(5.9, 1.4, z)), 1.5, c(20, 18, 18))
                d.point(g.s(hp(6.0, 1.4, z)), fill=GRAIL)
            seg(d, g, hp(5.9, -0.6, 0), hp(5.9, -1.8, 0), 1.0, c(30, 26, 26))
            for z in (-1.8, -0.6, 0.6, 1.8):
                seg(d, g, hp(5.9, -3.0, z), hp(5.9, -4.4, z), 0.7, c(30, 26, 26))
            poly(d, g, [hp(-5, 3, -5.0), hp(-5, 3, 5.0), hp(-6.6, -10, 4.4), hp(-6.0, -12, 0), hp(-6.6, -10, -4.4)], o["shroud"][0])
        elif h == "fly":                                                         # a fly's head on a human neck: huge compound eyes and a dripping proboscis
            disc(d, g.s(g.J["head"]), 5.2, c(70, 76, 50))
            for z in (-3.0, 3.0):
                disc(d, g.s(hp(2.6, 1.6, z)), 3.4, c(150, 40, 36))
                disc(d, g.s(hp(3.2, 2.4, z * 0.96)), 1.6, c(214, 90, 74))
                for a, b in ((-1, 0), (1, 1), (0, -1.2)):
                    d.point(g.s(hp(3.8, 1.6 + b, z + a)), fill=c(90, 20, 20))
            seg(d, g, hp(4.2, -1.0, 0), hp(8.8, -4.6, 0), 2.0, c(176, 168, 100))
            seg(d, g, hp(8.8, -4.6, 0), hp(9.4, -7.6, 0), 1.2, c(214, 200, 120))
            d.point(g.s(hp(9.5, -8.4, 0)), fill=PUS_HI)
            for z in (-1, 1):
                seg(d, g, hp(1.6, 6.0, z * 1.2), hp(-1.4, 9.8, z * 3.4), 0.8, c(40, 40, 30))
        elif h == "mass":                                                        # no head to speak of: a heap of faces and mouths
            disc(d, g.s(g.J["head"]), 5.8, FLESH_SH)
            for u, z, r in ((2.0, -3.0, 3.0), (3.0, 2.4, 3.2), (-2.4, 0.6, 3.0), (-1.4, -4.0, 2.2), (4.6, 0, 2.4)):
                disc(d, g.s(hp(1.4, u, z)), r, FLESH)
                disc(d, g.s(hp(2.0, u + 0.3, z)), r * 0.7, FLESH_HI)
                seg(d, g, hp(2.6, u - 0.6, z - 0.8), hp(2.6, u - 0.6, z + 0.8), 0.8, c(70, 20, 24))
                d.point(g.s(hp(2.6, u + 0.9, z - 0.8)), fill=PUS_HI)
                d.point(g.s(hp(2.6, u + 0.9, z + 0.8)), fill=PUS_HI)
        else:
            head0(d, g, p)

    return back, torso, skirt, new_head, arm, leg


A.painters = painters

# ---------- the looks ----------
LOOKS = {
    "lord-of-tumours": dict(name="Lord of Tumours", base=50, bulk=1.75, coat=tones(98, 92, 52), skirt=8, plate=tones(112, 120, 84), head="tumour", pauldron=tones(96, 104, 70), big=True,
                            greaves=tones(96, 100, 70), cape=tones(76, 66, 40), ragged=True, growths=[(14, -3.6, 3.4), (8, 3.6, 3.0), (18, 3.0, 2.4), (4, -2.0, 2.4)],
                            extra=[("fight:crushing-blows", "fight2h", {"hit": 3})], melee=None, ranged=None),
    "plague-knight": dict(name="Plague Knight", base=32, bulk=1.15, coat=tones(88, 96, 64), skirt=16, plate=tones(116, 124, 108), head="beak", helm=tones(128, 134, 120), tabard=(BRUISE, PUS),
                          cape=tones(64, 72, 48), pauldron=tones(132, 138, 124), greaves=tones(104, 110, 96), belt=True, melee="plague-blade", ranged="pistol"),
    "corpse-guard": dict(name="Corpse Guard", base=32, bulk=1.05, coat=tones(70, 68, 52), skirt=16, plate=tones(100, 96, 84), head="skull", helm=tones(104, 100, 90), shroud=tones(86, 80, 60),
                         pauldron=tones(112, 106, 94), greaves=tones(92, 88, 76), cape=tones(72, 66, 50), ragged=True, belt=True, melee="polearm", ranged="musket"),
    "executor": dict(name="Executor", base=32, bulk=1.1, coat=tones(54, 44, 52), skirt=18, plate=tones(84, 80, 92), head="hood", hood=tones(46, 38, 48), cape=tones(70, 30, 40), belt=True,
                     pauldron=tones(96, 92, 104), melee="beelzebubs-axe", ranged="parasite-grenades"),
    "grail-thrall": dict(name="Grail Thrall", base=25, bulk=0.95, coat=tones(116, 118, 84), skirt=10, head="leper", hood=tones(94, 96, 66), cape=tones(86, 84, 60), ragged=True,
                         puttees=tones(90, 88, 64), growths=[(15, -2.4, 2.0), (9, 2.6, 1.8)], extra=[("fight:thrall-attack", "fight", {"hit": 3})], melee=None, ranged=None),
    "bereaved": dict(name="Bereaved", base=25, coat=tones(40, 38, 46), skirt=22, head="wimple", cloth=tones(52, 50, 60), cape=tones(44, 40, 50), ragged=True, beads=True,
                     extra=[("fight:thrall-attack", "fight", {"hit": 3})], melee=None, ranged=None),
    "herald-of-beelzebub": dict(name="Herald of Beelzebub", base=40, coat=tones(86, 84, 52), skirt=14, head="fly", wings=True, cape=tones(62, 62, 40), ragged=True, belt=True,
                                extra=[("fight:infected-proboscis-attack", "fight", {"hit": 3})], melee=None, ranged=None),
    "amalgam": dict(name="Amalgam", base=60, bulk=2.0, coat=tones(132, 108, 92), skirt=5, head="mass", big=True, growths=[(16, -4.0, 4.0), (10, 3.8, 3.6), (20, 2.6, 3.0), (5, -3.0, 3.0), (13, 0, 3.4)],
                    extra=[("fight:gluttonous-arsenal", "fight", {"hit": 3}), ("shoot_long:gluttonous-arsenal-ranged", "shoot_long", {"fire": 4})], melee=None, ranged=None),
}
A.LOOKS.update(LOOKS)
NATURAL = set(LOOKS) & {"lord-of-tumours", "grail-thrall", "bereaved", "herald-of-beelzebub", "amalgam"}      # their only attacks are natural: no kit


def kit_of(uid):
    m = K._M[uid]
    if uid in NATURAL:
        return []
    out = [w for w in m["weapons"] if w in I.ITEMS]
    for w in A.WEAPONS:
        e = K._W.get(w)
        if not e or w in out or "ARMOURY:GRAIL" not in e["tags"]:
            continue
        reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-GRAIL:")]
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
    A.peek(ids, "grail-peek.png")
