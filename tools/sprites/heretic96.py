"""The Heretic Legions at 96 px (APP-63 P3): the New Antioch soldier painter (antioch96.py) in the Legions' black iron and blood red, with
three heads of its own (horns, wired, witch) and the six weapons of the Legions' armoury that no earlier painter draws (silenced pistol,
blasphemous staff, sacrificial blade, Tartarus claws, anti-materiel rifle, infernal bomb). Original designs; no official art is copied.

The Goetic Warlock and the Sin Eater hired by the Legions keep the Court's sheets (SpriteRows.SAME_FIGURE). The War Wolf is a four-legged
construct on the Pit Locust's rig (wolf96.py).

Run from this folder: `python3 heretic96.py` bakes every look into out96/ and writes out96/heretic-peek.png (a contact sheet);
`python3 heretic96.py heretic-priest` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/heretic-legions/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones, _it)

BLOOD = c(122, 18, 24)
GLOW = c(255, 120, 60)
PALE, PALE_SH = c(196, 200, 206), c(128, 134, 150)
WIRE = c(150, 154, 162)


# ---------- the Legions' weapons ----------
def silenced_pistol(p):                                                          # a pistol with a long black suppressor
    p.poly([(-5, -1.2), (-5, 3.6), (-2.4, 3.8), (-1.6, 0.4), (-1.6, -1.2)], c(40, 38, 42))
    p.seg((-3, -1.0), (5, -1.0), 2.4, IRON)
    p.seg((5, -1.0), (13.6, -1.0), 3.0, IRON_SH)
    p.line([(5, -2.4), (13.6, -2.4)], IRON_HI)
    for t in (7.4, 9.8, 12.2):
        p.seg((t, -2.6), (t, 0.6), 0.7, c(20, 20, 24))


def anti_materiel_rifle_hl(p):                                                   # a long heavy rifle, a muzzle brake, a red-tipped bipod
    p.poly([(-15, -1), (-15, 3.4), (-5, 2.4), (-5, -1)], c(34, 30, 34))
    p.seg((-5, -0.2), (8, -0.2), 3.0, c(48, 44, 50))
    p.seg((-4, -1.8), (24, -1.8), 1.8, IRON)
    p.line([(-4, -2.8), (24, -2.8)], IRON_HI)
    p.seg((23, -1.8), (26.6, -1.8), 2.8, IRON_SH)
    p.seg((2, -3.4), (14, -3.4), 1.8, STEEL)                                      # a scope
    p.dot((14.6, -3.4), RED_HI)
    p.seg((11, -0.6), (13, 4.4), 0.9, STEEL)
    p.seg((11, -0.6), (9, 4.4), 0.9, STEEL)
    p.dot((13, 4.6), RED_HI)


def blasphemous_staff(p):                                                        # a black staff, an inverted cross and a horned skull
    p.seg((-14, 0), (16, 0), 1.7, c(46, 38, 40))
    p.line([(-14, -0.8), (16, -0.8)], c(86, 70, 70))
    p.seg((-15.4, 0), (-14, 0), 2.6, IRON)
    p.seg((16, -4.6), (16, 4.6), 1.5, BONE)                                      # the cross, upside down: the long bar below
    p.seg((11, 0), (21, 0), 1.5, BONE)
    p.disc((24.4, 0), 3.0, BONE)                                                 # a skull
    p.dot((25.6, -1.0), c(30, 20, 20))
    p.dot((25.6, 1.0), c(30, 20, 20))
    p.seg((22.8, -2.6), (21.4, -5.6), 1.0, BONE)
    p.seg((22.8, 2.6), (21.4, 5.6), 1.0, BONE)
    p.dot((24.4, 0), GLOW)


def sacrificial_blade(p):                                                        # a curved ritual knife, a blood groove down the blade
    p.seg((-4, 0), (0, 0), 1.8, c(40, 30, 34))
    p.disc((-4.6, 0), 1.3, BONE)
    p.seg((0.2, -2.6), (0.2, 2.6), 1.2, IRON)
    p.poly([(0.6, -1.4), (7, -2.4), (13, -1.2), (17, 1.8), (12, 0.8), (7, 0.2), (0.6, 1.4)], STEEL)
    p.line([(0.6, -1.4), (7, -2.4), (13, -1.2), (17, 1.8)], STEEL_HI)
    p.line([(2, 0), (13, -0.2)], BLOOD)


def tartarus_claws(p):                                                           # a black gauntlet and three long claws
    p.poly([(-4, -2.6), (-4, 2.6), (1, 3.2), (1, -3.2)], c(40, 36, 42))
    p.line([(-4, -2.6), (1, -3.2)], IRON_HI)
    for z, ln in ((-2.4, 20), (0, 23), (2.4, 20)):
        p.poly([(1, z - 0.9), (ln, z - 0.1), (1, z + 0.9)], c(176, 150, 150))
        p.line([(1, z - 0.9), (ln, z - 0.1)], c(236, 210, 206))
    p.dot((0, 0), GLOW)


def infernal_bomb(p):                                                            # a black spiked sphere with a hellish fuse
    p.disc((0, 0), 4.2, c(34, 30, 36))
    p.disc((-1.2, -1.4), 1.5, IRON)
    for k in range(8):
        a = k * math.pi / 4
        p.seg((math.cos(a) * 4, math.sin(a) * 4), (math.cos(a) * 6.4, math.sin(a) * 6.4), 1.0, IRON_HI)
    p.seg((1, -4), (3.4, -7.2), 0.9, WOOD)
    p.dot((3.6, -7.6), GLOW)
    p.dot((2.6, -4.4), BLOOD)


I.ITEMS.update({
    "silenced-pistol": _it(silenced_pistol, "pistol", [14.6, -1]), "anti-materiel-rifle-hl": _it(anti_materiel_rifle_hl, "long", [27.6, -1.8], scale=1.1),
    "blasphemous-staff": _it(blasphemous_staff, "melee2", scale=1.05), "sacrificial-blade": _it(sacrificial_blade, "melee1"),
    "tartarus-claws": _it(tartarus_claws, "melee2"), "infernal-bomb": _it(infernal_bomb, "grenade"),
})
LEGION_WEAPONS = ["hellblade", "silenced-pistol", "anti-materiel-rifle-hl", "blasphemous-staff", "sacrificial-blade", "tartarus-claws", "infernal-bomb"]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + LEGION_WEAPONS))


# ---------- the Legions' heads, wrapped round the soldier painter ----------
_painters = A.painters


def painters(o):
    back, torso, skirt, head, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def face(d, g, skin=SKIN, shade=SKIN_SH):
        disc(d, g.s(g.J["head"]), 4.8, skin)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=shade)

    def cowl(d, g, col, hi, shade):
        hp = g.head_pt
        poly(d, g, [hp(-5, 0.6, 4.4), hp(-8.6, -2, 3.2), hp(-8, -7, 1.8), hp(-4.4, -5.6, 3.6), hp(-3.8, -1.4, 4.6)], shade)
        face(d, g)
        poly(d, g, [hp(-5.2, 1.0, 4.4), hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4), hp(5.4, 2.2, 4.2), hp(5.4, 2.2, -4.2), hp(4.4, 5.6, -3.4), hp(0, 7.6, -2.0)], col)
        disc(d, g.s(hp(-0.4, 4.8, 0)), 5.0, col)
        line(d, g, [hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4)], hi)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        CL, CL_HI, CL_SH = o.get("cloth") or tones(40, 32, 36)
        if h == "horns":                                                        # the Priest: a black cowl under a pair of long horns, an ember between the eyes
            cowl(d, g, CL, CL_HI, CL_SH)
            for z in (-1, 1):
                pts = [hp(0.6, 6.4, z * 3.4), hp(-0.4, 9.6, z * 5.6), hp(1.8, 12.8, z * 4.8), hp(5.2, 14.4, z * 3.2)]
                for a, b in zip(pts, pts[1:]):
                    seg(d, g, a, b, 2.4 if z > 0 else 1.8, BONE if z > 0 else c(170, 160, 138))
            seg(d, g, hp(5.5, 3.2, -1.2), hp(5.5, 3.2, 1.2), 1.1, GLOW)
        elif h == "wired":                                                      # the Banshee: long black hair, a pale face bound in barbed wire
            poly(d, g, [hp(-4, 6, 4.4), hp(-9, 4, 3.6), hp(-11.4, -6, 2.6), hp(-9, -14, 1.8), hp(-5, -12, 3.2), hp(-3.6, -1.6, 4.6)], c(22, 20, 26))
            poly(d, g, [hp(-5, 5.4, 4.6), hp(0, 7.6, 3.6), hp(5, 5.2, 4.2), hp(5, 3.6, 4.4), hp(-3.6, 3.2, 4.8)], c(22, 20, 26))
            face(d, g, PALE, PALE_SH)
            seg(d, g, hp(5.2, 0.6, -2.4), hp(5.4, 0.6, -0.8), 1.2, c(150, 220, 255))   # cold eyes
            seg(d, g, hp(5.2, 0.6, 0.8), hp(5.4, 0.6, 2.4), 1.2, c(150, 220, 255))
            for u0, u1 in ((2.0, -0.6), (-1.2, -3.4)):                          # two turns of barbed wire across the face
                line(d, g, [hp(5.0, u0, -4.4), hp(5.8, (u0 + u1) / 2, 0), hp(5.0, u1, 4.4)], WIRE)
                for z in (-3.2, -1.2, 1.2, 3.2):
                    d.point(g.s(hp(5.9, (u0 + u1) / 2 + (0.7 if z > 0 else -0.7), z)), fill=BONE)
        elif h == "witch":                                                      # the Artillery Witch: a wide black hat with a tall bent crown and a red band
            face(d, g)
            poly(d, g, [hp(-4.6, 3.6, 3.8), hp(4.6, 3.6, 3.8), hp(1.6, 10.6, 1.8), hp(-1.2, 15.4, 0.4), hp(-3.2, 9.6, 2.4)], CL)
            poly(d, g, [hp(4.6, 3.6, -3.8), hp(4.6, 3.6, 3.8), hp(1.6, 10.6, 1.8), hp(-1.2, 15.4, 0.4), hp(1.6, 10.6, -1.8)], CL_SH)
            seg(d, g, hp(-8.4, 3.0, 0), hp(8.6, 3.8, 0), 2.6, CL)
            seg(d, g, hp(-8.4, 2.4, 0), hp(8.6, 3.2, 0), 0.9, CL_SH)
            seg(d, g, hp(-4.4, 4.8, 3.8), hp(4.6, 5.2, 3.8), 1.3, BLOOD)
            line(d, g, [hp(-8.4, 3.8, 0), hp(8.6, 4.6, 0)], CL_HI)
            seg(d, g, hp(5.5, 0.7, -1.2), hp(5.5, 0.7, 1.2), 1.0, GLOW)
        else:
            head(d, g, p)

    return back, torso, skirt, new_head, arm, leg


A.painters = painters


# ---------- the looks ----------
INK = tones(38, 34, 40)
LOOKS = {
    "heretic-trooper": dict(name="Heretic Trooper", base=25, coat=tones(76, 66, 62), skirt=10, head="kettle", helm=tones(52, 50, 54), belt=True, armband=True, pack=tones(62, 52, 46),
                            puttees=tones(92, 76, 64), melee="trench-knife", ranged="semi-automatic-rifle"),
    "legion-wretched": dict(name="Wretched of the Legions", base=25, bulk=0.95, coat=tones(104, 86, 68), skirt=9, head="hood", hood=tones(72, 62, 54), cape=tones(60, 50, 44), ragged=True,
                            melee="trench-club", ranged=None),
    "anointed-heavy-infantry": dict(name="Anointed Heavy Infantry", base=32, bulk=1.2, coat=INK, skirt=8, plate=tones(66, 62, 68), head="barrel", helm=tones(66, 62, 68), cross=RED_HI,
                                    pauldron=tones(104, 24, 28), big=True, greaves=tones(58, 56, 62), melee="great-sword-axe", ranged="pistol"),
    "heretic-priest": dict(name="Heretic Priest", base=32, coat=tones(34, 28, 34), skirt=19, surplice=tones(122, 22, 30), stole=(BONE, c(250, 246, 230)), head="horns", cloth=tones(36, 28, 34),
                           cape=tones(62, 18, 26), beads=True, book=True, melee="blasphemous-staff", ranged="silenced-pistol"),
    "death-commando": dict(name="Death Commando", base=32, coat=tones(34, 36, 46), skirt=12, head="mask", helm=tones(46, 48, 58), belt=True, engine=True, cape=tones(30, 30, 40), ragged=True,
                           melee="tartarus-claws", ranged="silenced-pistol"),
    "chorister": dict(name="Chorister", base=32, coat=tones(188, 182, 166), skirt=22, surplice=tones(122, 24, 30), head="halo", beads=True, melee="sacrificial-blade", ranged=None),
    "barbed-wire-banshee": dict(name="Barbed Wire Banshee", base=32, coat=tones(152, 156, 170), skirt=24, head="wired", cape=tones(110, 114, 130), ragged=True,
                                melee="sacrificial-blade", ranged=None),
    "artillery-witch": dict(name="Artillery Witch", base=32, coat=tones(46, 34, 54), skirt=24, head="witch", cloth=tones(30, 24, 36), cape=tones(72, 28, 66), beads=True,
                            melee=None, ranged="infernal-bomb"),
}
FIXED = {"artillery-witch"}
A.LOOKS.update(LOOKS)


def kit_of(uid):
    m = K._M[uid]
    out = [w for w in m["weapons"] if w in I.ITEMS]
    if uid not in FIXED:
        for w in A.WEAPONS:
            e = K._W.get(w)
            if not e or w in out or "ARMOURY:HL" not in e["tags"]:
                continue
            reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-HL:")]
            if all(uid in r or any(x in m["keywords"] for x in r) for r in reqs):
                out.append(w)
    return list(dict.fromkeys(out))


A.kit_of = kit_of

if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in LOOKS] or list(LOOKS)
    if "--peek" not in sys.argv:
        for uid_ in ids:
            A.bake(uid_)
    A.peek(ids, "heretic-peek.png")
