"""The Sultanate of the Iron Wall at 96 px (APP-63 P2): the New Antioch soldier painter (antioch96.py) with a look for each model, and four
heads of its own (bork, kulah, clock, wrap). Original designs; no official art is copied.

Session 1 (the Defenders of the Iron Wall): Silahdar, Janissary Officer, Sipahi Automaton Cavalry (its three loadouts share one sheet:
SpriteRows.SAME_FIGURE) and Sultanate Sapper. Session 2 adds the rest of the Sultanate's entries to LOOKS below.

Run from this folder: `python3 sultanate96.py` bakes every look into out96/ and writes out96/sultanate-peek.png (a contact sheet);
`python3 sultanate96.py silahdar` one of them. Then copy the PNG and JSON pairs to app/src/main/assets/sprites/sultanate/."""
import math, sys
import kit as K
import items as I
import praetor as R
import praetor34 as T
import antioch96 as A
import mercna96  # noqa: F401  (the Mamluk jezzail and great sword the Sipahi carries)
from antioch96 import (IRON, IRON_HI, IRON_SH, STEEL, STEEL_HI, WOOD, WOOD_HI, BRZ, BRZ_HI, LEATHER, LEATHER_SH, BONE, RED, RED_HI, GOLD, GOLD_HI, SKIN, SKIN_SH, c, tones, _it)

TEAL, TEAL_HI = (34, 108, 112, 255), (84, 170, 168, 255)
EYE = (255, 196, 88, 255)


# ---------- the Sultanate's weapons ----------
def _long_gun(p, length, stock=-13, wood=WOOD, wood_hi=WOOD_HI, band=BRZ):
    p.poly([(stock, -1.6), (stock, 2.8), (-6, 3.4), (-4, 1.2), (-4, -1.2)], wood)      # a curved stock
    p.line([(stock, -1.6), (-4, -1.2)], wood_hi)
    p.seg((-4, -0.4), (6, -0.4), 2.2, wood)
    p.seg((-3, -1.6), (length, -1.6), 1.3, IRON)
    p.line([(-3, -2.3), (length, -2.3)], IRON_HI)
    for t in range(2, int(length) - 3, 6):
        p.seg((t, -2.6), (t, -0.6), 0.9, band)
    p.seg((length - 1, -1.6), (length + 2, -1.6), 1.5, BRZ_HI)


def jezzail(p):                                                                 # a very long smoothbore with a brass-banded barrel
    _long_gun(p, 24)


def siege_jezzail(p):                                                           # heavier: a thick barrel on a forked rest
    _long_gun(p, 26, stock=-14)
    p.seg((-3, -1.6), (12, -1.6), 2.4, IRON)
    p.seg((14, -0.6), (12, 4.8), 0.9, STEEL)
    p.seg((14, -0.6), (17, 4.8), 0.9, STEEL)
    p.seg((11, 4.8), (18, 4.8), 0.9, STEEL)


def masterwork_jezzail(p):                                                      # gold-inlaid, the Seal of Solomon on the stock
    _long_gun(p, 25, wood=(70, 44, 30, 255), wood_hi=(116, 78, 52, 255), band=GOLD_HI)
    p.disc((-9, 0.4), 1.2, GOLD_HI)
    p.line([(-3, -2.9), (24, -2.9)], GOLD)


def musket(p):
    _long_gun(p, 20, stock=-12, band=STEEL)


def alaybozan(p):                                                               # a short flared bell-mouthed shotgun
    p.poly([(-10, -1), (-10, 3), (-4, 1.8), (-4, -1)], WOOD)
    p.seg((-4, -0.4), (4, -0.4), 2.8, IRON)
    p.poly([(4, -2.2), (13, -4.4), (13, 3.2), (4, 1.6)], IRON)
    p.line([(4, -2.2), (13, -4.4)], IRON_HI)
    p.seg((12.4, -4.4), (12.4, 3.2), 1.2, BRZ_HI)
    p.seg((6, -3.2), (6, 2.4), 0.9, BRZ)


def kilij(p):                                                                   # a curved single-edged sabre, gold pommel
    p.seg((-5, 0), (0, 0), 1.8, LEATHER)
    p.disc((-5.4, 0), 1.3, GOLD)
    p.seg((0.4, -2.8), (0.4, 2.8), 1.3, GOLD_HI)
    p.poly([(0.8, -1.2), (10, -2.4), (19, -1.0), (23, 2.2), (19, 1.0), (10, 0.2), (0.8, 1.2)], STEEL)
    p.line([(0.8, -1.2), (10, -2.4), (19, -1.0), (23, 2.2)], STEEL_HI)


def _halberd_head(p, x):                                                        # a crescent axe blade and a spike
    p.poly([(x, -1.2), (x + 3, -7.4), (x + 8, -6.6), (x + 6, -1.8), (x + 6.4, 2.2), (x + 2.4, 2.4)], STEEL)
    p.line([(x + 3, -7.4), (x + 8, -6.6)], STEEL_HI)
    p.poly([(x + 6, -1.2), (x + 15, 0), (x + 6, 1.2)], STEEL)
    p.seg((x - 0.4, -1.4), (x - 0.4, 3), 1.5, GOLD)


def halberd_gun_melee(p):
    p.seg((-12, 0), (18, 0), 1.8, WOOD)
    p.line([(-12, -0.9), (18, -0.9)], WOOD_HI)
    p.seg((-13.4, 0), (-12, 0), 2.6, BRZ)
    _halberd_head(p, 18)
    p.poly([(7, 0.6), (7, 4.2), (12, 4.6), (12, 1)], RED)                       # a tassel under the blade


def halberd_gun_ranged(p):                                                      # the halberd with its gun: barrel beneath the haft
    p.seg((-12, 0), (16, 0), 1.8, WOOD)
    p.line([(-12, -0.9), (16, -0.9)], WOOD_HI)
    p.seg((-6, 2.6), (20, 2.6), 2.2, IRON)
    p.line([(-6, 1.6), (20, 1.6)], IRON_HI)
    p.seg((-6, 1.4), (-6, 3.8), 1.6, BRZ)
    p.seg((19.6, 2.6), (21.6, 2.6), 1.6, BRZ_HI)
    p.seg((-1, 0.6), (-1, 2.4), 1.2, BRZ)
    _halberd_head(p, 16)


I.ITEMS.update({
    "jezzail": _it(jezzail, "long", [26.6, -1.6], scale=1.08), "siege-jezzail": _it(siege_jezzail, "heavy", [28.6, -1.6], scale=1.08),
    "masterwork-jezzail": _it(masterwork_jezzail, "long", [27.6, -1.6], scale=1.08), "musket": _it(musket, "long", [22.6, -1.6]),
    "alaybozan": _it(alaybozan, "long", [13.6, -0.6]), "kilij": _it(kilij, "melee1"),
    "halberd-gun-melee": _it(halberd_gun_melee, "melee2", scale=1.05), "halberd-gun-ranged": _it(halberd_gun_ranged, "long", [22.4, 2.6], scale=1.05),
})
SULTANATE_WEAPONS = ["jezzail", "siege-jezzail", "masterwork-jezzail", "musket", "alaybozan", "kilij", "halberd-gun-melee", "halberd-gun-ranged"]
A.WEAPONS[:] = list(dict.fromkeys(A.WEAPONS + SULTANATE_WEAPONS + ["mamluk-jezzail", "mamluk-great-sword"]))


# ---------- the Sultanate's heads and a clockwork back, wrapped round the soldier painter ----------
_painters = A.painters


def painters(o):
    back, torso, skirt, head, arm, leg = _painters(o)
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def face(d, g):
        disc(d, g.s(g.J["head"]), 4.8, SKIN)
        for z in (-1.5, 1.5):
            disc(d, g.s(g.head_pt(4.5, 0.6, z)), 0.8, c(40, 28, 26))
        d.line([g.s(g.head_pt(4.5, -2.2, -1.0)), g.s(g.head_pt(4.5, -2.2, 1.0))], fill=SKIN_SH)

    def new_head(d, g, p):
        hp, h = g.head_pt, o["head"]
        H, H_HI, H_SH = o.get("helm") or (STEEL, STEEL_HI, IRON)
        CL, CL_HI, CL_SH = o.get("cloth") or (BONE, c(246, 240, 222), c(170, 160, 138))
        if h == "bork":                                                         # the Janissary's tall felt cap, a cloth trailing behind, a gold plume holder
            face(d, g)
            poly(d, g, [hp(-5, 1.0, 4.4), hp(-8.4, 6, 3.2), hp(-9, -3.4, 2.4), hp(-6.2, -5.2, 3.2), hp(-4.6, -1, 4.2)], CL_SH)
            poly(d, g, [hp(4.6, 1.8, -4.2), hp(4.6, 1.8, 4.2), hp(-4.8, 1.2, 4.6), hp(-7.6, 8, 3.2), hp(-6.6, 14, 1.2), hp(-1.8, 14.6, 0.8), hp(3.2, 7, 2.4), hp(4.4, 3, 3.4)], CL)
            poly(d, g, [hp(4.6, 1.8, -4.2), hp(4.6, 1.8, 4.2), hp(3.2, 7, 2.4), hp(-1.8, 14.6, 0.8), hp(-1.8, 14.6, -0.8), hp(3.2, 7, -2.4)], CL)
            line(d, g, [hp(-4.8, 1.2, 4.6), hp(-7.6, 8, 3.2), hp(-6.6, 14, 1.2), hp(-1.8, 14.6, 0.8)], CL_HI)
            line(d, g, [hp(5.0, 2.2, -4.2), hp(5.0, 2.2, 4.2)], GOLD)
            seg(d, g, hp(4.6, 2.8, 0), hp(4.4, 6.6, 0), 1.9, GOLD_HI)
            seg(d, g, hp(4.2, 6.2, 0), hp(2.4, 11.4, 0), 1.6, o.get("plume", RED_HI))
        elif h == "kulah":                                                      # a steel kulah khud: conical dome and spike, nasal bar, mail aventail
            face(d, g)
            poly(d, g, [hp(-5, 0.4, 4.4), hp(-8, -4, 3.6), hp(-7.6, -8, 2.4), hp(-4, -6.6, 4.2), hp(-3.6, -1, 4.6)], c(120, 124, 132))
            poly(d, g, [hp(-5.4, -0.6, 4.2), hp(-4.6, 4.6, 3.6), hp(0, 9.4, 1.4), hp(4.4, 5.2, 3.2), hp(5.6, 2.2, 4.0), hp(5.6, 2.2, -4.0), hp(4.4, 5.2, -3.2), hp(0, 9.4, -1.4)], H)
            line(d, g, [hp(-4.6, 4.6, 3.6), hp(0, 9.4, 1.4), hp(4.4, 5.2, 3.2), hp(5.6, 2.2, 4.0)], H_HI)
            line(d, g, [hp(5.7, 2.4, -4.0), hp(5.7, 2.4, 4.0)], GOLD)
            seg(d, g, hp(5.7, 2.4, 0), hp(5.9, -1.6, 0), 1.3, H_SH)
            seg(d, g, hp(0, 9.2, 0), hp(0, 13.2, 0), 1.5, GOLD_HI)
            seg(d, g, hp(-0.4, 12.4, 0), hp(-4.6, 10.4, 0.2), 2.4, o.get("plume", RED_HI))
        elif h == "clock":                                                      # an automaton's brass helm: a slotted faceplate, one lit eye, a cog on the crown
            box = lambda top, low, w, col, f=4.6, bk=-4.2: (
                poly(d, g, [hp(f, top, w), hp(bk, top, w), hp(bk, low, w), hp(f, low, w)], col),
                poly(d, g, [hp(f, top, -w), hp(f, top, w), hp(f, low, w), hp(f, low, -w)], col))
            box(5.2, -5.4, 4.4, H, 5.0, -4.6)
            poly(d, g, [hp(5.0, 5.2, 4.4), hp(0, 8.2, 3.0), hp(-4.6, 5.2, 4.4), hp(-4.6, 5.2, -4.4), hp(0, 8.2, -3.0), hp(5.0, 5.2, -4.4)], H_HI)
            poly(d, g, [hp(5.6, 2.0, -3.2), hp(5.6, 2.0, 3.2), hp(5.6, -4.8, 2.2), hp(5.6, -4.8, -2.2)], H_SH)
            for u in (-1.2, -2.6, -4.0):
                line(d, g, [hp(5.9, u, -1.6), hp(5.9, u, 1.6)], c(40, 30, 14))
            seg(d, g, hp(5.9, 0.8, -2.8), hp(5.9, 0.8, 2.8), 1.4, c(24, 18, 10))
            seg(d, g, hp(6.0, 0.8, -1.6), hp(6.0, 0.8, 1.6), 0.9, EYE)
            cog = g.s(hp(0, 8.8, 0))
            disc(d, cog, 3.0, BRZ)
            disc(d, cog, 1.1, c(50, 38, 20))
            for k in range(8):
                a = k * math.pi / 4
                d.point((cog[0] + math.cos(a) * 3.8, cog[1] + math.sin(a) * 3.8), fill=BRZ_HI)
            line(d, g, [hp(5.2, 5.2, 4.4), hp(5.2, -5.4, 4.4)], H_HI)
            disc(d, g.s(hp(-1, 1.0, 4.8)), 1.3, H_SH)                           # a rivet, a vent
        elif h == "wrap":                                                       # a dust-coloured head wrap, a veil across the nose, brass goggles pushed up
            poly(d, g, [hp(-5, 0.6, 4.4), hp(-8.6, -2, 3.2), hp(-8, -7, 1.8), hp(-4.4, -5.6, 3.6), hp(-3.8, -1.4, 4.6)], CL_SH)
            face(d, g)
            poly(d, g, [hp(4.4, -0.6, -3.6), hp(4.4, -0.6, 3.8), hp(3.8, -5.4, 2.4), hp(3.8, -5.4, -2.4)], CL_SH)
            poly(d, g, [hp(-5.2, 1.0, 4.4), hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4), hp(5.4, 2.2, 4.2), hp(5.4, 2.2, -4.2), hp(4.4, 5.6, -3.4), hp(0, 7.6, -2.0)], CL)
            disc(d, g.s(hp(-0.4, 4.8, 0)), 5.0, CL)
            for k in range(3):
                line(d, g, [hp(-4.6, 2.0 + k * 1.9, 4.0), hp(5.0, 3.0 + k * 1.9, 3.0)], CL_SH)
            line(d, g, [hp(-4.4, 5.6, 3.6), hp(0, 7.6, 2.0), hp(4.4, 5.6, 3.4)], CL_HI)
            seg(d, g, hp(5.0, 4.2, -4.2), hp(5.0, 4.2, 4.2), 1.2, LEATHER)     # the goggle strap
            for z in (-1.9, 1.9):
                disc(d, g.s(hp(5.4, 4.4, z)), 2.0, BRZ)
                disc(d, g.s(hp(5.7, 4.5, z)), 1.2, c(138, 206, 190))
        else:
            head(d, g, p)

    def new_back(d, g, p, fi, side):
        back(d, g, p, fi, side)
        if side > 0 or not o.get("clock"):
            return
        B, bw, bd = g.body, T.BW, T.BD
        poly(d, g, [B(-3 * bd, 17, -4.6 * bw), B(-3 * bd, 17, 4.6 * bw), B(-3 * bd, 4, 4.6 * bw), B(-8.6, 5, 4.2 * bw), B(-8.6, 16, 4.2 * bw), B(-8.6, 16, -4.2 * bw)], BRZ)
        line(d, g, [B(-8.6, 16, 4.2 * bw), B(-3 * bd, 17, 4.6 * bw)], BRZ_HI)
        turn = p.get("tail", 0) * math.pi / 2
        for (u, z, r, sgn) in ((11, 0.6, 4.4, 1), (6.6, -2.4, 2.6, -1)):         # two cogs that turn against each other
            ct = g.s(B(-9.0, u, z * bw))
            disc(d, ct, r, BRZ_HI if sgn > 0 else BRZ)
            disc(d, ct, r * 0.45, c(50, 38, 20))
            for k in range(8):
                a = k * math.pi / 4 + sgn * turn
                d.point((ct[0] + math.cos(a) * (r + 1.1), ct[1] + math.sin(a) * (r + 1.1)), fill=BRZ_HI)
        seg(d, g, B(-9.2, 17.4, 3), B(-9.2, 22, 3), 1.4, IRON)                    # the winding key
        seg(d, g, B(-9.2, 22, 1.6), B(-9.2, 22, 4.4), 1.6, IRON_HI)

    return new_back, torso, skirt, new_head, arm, leg


A.painters = painters


# ---------- the looks ----------
LOOKS = {
    "silahdar": dict(name="Silahdar", base=32, bulk=1.08, coat=tones(140, 34, 40), skirt=15, plate=tones(150, 152, 160), head="kulah", helm=tones(150, 152, 160), plume=RED_HI,
                     sash=GOLD, cape=tones(30, 96, 100), pauldron=tones(170, 150, 90), greaves=tones(128, 130, 138), belt=True,
                     melee="halberd-gun-melee", ranged="halberd-gun-ranged"),
    "janissary-officer": dict(name="Janissary Officer", base=32, bulk=1.08, coat=tones(34, 70, 118), skirt=17, head="bork", cloth=tones(236, 230, 208), plume=RED_HI,
                              sash=RED_HI, belt=True, pauldron=tones(150, 116, 56), cape=tones(150, 40, 40), melee="great-sword-axe", ranged="siege-jezzail"),
    "sipahi-automaton": dict(name="Sipahi Automaton Cavalry", base=32, bulk=1.1, coat=tones(116, 88, 46), skirt=11, plate=tones(172, 136, 68), head="clock", helm=tones(172, 136, 68),
                             pauldron=tones(190, 152, 76), greaves=tones(172, 136, 68), belt=True, clock=True, cape=tones(30, 96, 100),
                             melee="mamluk-great-sword", ranged="mamluk-jezzail"),
    "sultanate-sapper": dict(name="Sultanate Sapper", base=25, coat=tones(168, 146, 100), skirt=12, head="wrap", cloth=tones(214, 198, 160), belt=True, pack=tones(112, 90, 56),
                             tools=True, satchel=True, melee="shovel", ranged="alaybozan"),
}
# the Sipahi sheet carries the weapons of its three loadouts (fixed kit only: Mercenaries p.12)
MORE = {"sipahi-automaton": ["mamluk-great-sword", "mamluk-jezzail", "polearm", "pistol", "sword-axe"]}
FIXED = {"sipahi-automaton"}
A.LOOKS.update(LOOKS)


def kit_of(uid):
    m = K._M[uid]
    out = [w for w in m["weapons"] if w in I.ITEMS] + MORE.get(uid, [])
    if uid not in FIXED:
        for w in A.WEAPONS:
            e = K._W.get(w)
            if not e or w in out or "ARMOURY:SULTANATE" not in e["tags"]:
                continue
            reqs = [t.split(":", 1)[1].split("+") for t in e["tags"] if t.startswith("REQ:") or t.startswith("REQ-SULTANATE:")]
            if all(uid in r or any(x in m["keywords"] for x in r) for r in reqs):
                out.append(w)
    return list(dict.fromkeys(out))


A.kit_of = kit_of

if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in LOOKS] or list(LOOKS)
    if "--peek" not in sys.argv:
        for uid_ in ids:
            A.bake(uid_)
    A.peek(ids, "sultanate-peek.png")
