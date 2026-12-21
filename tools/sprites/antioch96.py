"""The ten New Antioch models at 96 px (APP-37): one soldier painter, one look per model. Original designs; no official art is copied.

Run from this folder: `python3 antioch96.py` bakes them all into out96/, `python3 antioch96.py yeoman` one of them, and
`python3 antioch96.py --peek` writes out96/antioch-peek.png, a contact sheet to look at. Then copy the PNG and JSON pairs to
app/src/main/assets/sprites/new-antioch/."""
import json, math, sys
import kit as K
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import bake as B96
import run96

B96.HOT = (18, 10, 0)                                                           # lamplight, not hellfire
T.SMEAR = [(236, 240, 246), (176, 188, 206), (112, 124, 146)]                   # steel swings
_fx = T.fx_layer


class _NoEmbers:
    """the effects pen without the Court's drifting hellfire embers"""
    def __init__(self, d):
        self.d, self.quiet = d, False

    def __getattr__(self, n):
        return getattr(self.d, n)

    def point(self, xy, fill=None):
        if not fill or tuple(fill[:3]) != (214, 76, 24):
            self.d.point(xy, fill=fill)


T.fx_layer = lambda fx, g, p, effects, fi: _fx(_NoEmbers(fx), g, p, effects, fi)

IRON, IRON_HI, IRON_SH = (66, 68, 74, 255), (136, 138, 148, 255), (40, 40, 46, 255)
STEEL, STEEL_HI = (124, 128, 136, 255), (196, 200, 208, 255)
WOOD, WOOD_HI = (92, 62, 36, 255), (134, 94, 56, 255)
BRZ, BRZ_HI = (150, 112, 48, 255), (212, 170, 88, 255)
LEATHER, LEATHER_SH = (84, 58, 38, 255), (52, 36, 26, 255)
BONE, RED, RED_HI = (222, 214, 192, 255), (150, 30, 32, 255), (196, 56, 50, 255)
GOLD, GOLD_HI = (186, 146, 60, 255), (236, 202, 112, 255)
SKIN, SKIN_HI, SKIN_SH = (214, 168, 132, 255), (236, 200, 166, 255), (140, 100, 78, 255)
OLIVE = (74, 78, 56, 255)


# ---------- the weapons of the New Antioch armoury that the Court generator does not draw ----------
def _rifle(p, stock=-14, barrel=18, wood=WOOD, wood_hi=WOOD_HI):
    p.poly([(stock, -1), (stock, 3.2), (-5, 1.6), (-5, -1)], wood)
    p.line([(stock, -1), (-5, -1)], wood_hi)
    p.seg((-5, -0.2), (9, -0.2), 2.4, wood)
    p.seg((-3, -1.6), (barrel, -1.6), 1.4, IRON)
    p.line([(-3, -2.3), (barrel, -2.3)], IRON_HI)


def bolt_action_rifle(p):
    _rifle(p)
    p.seg((-3, -1.4), (-4.6, 1.0), 1.0, STEEL)
    for t in (4, 11):
        p.seg((t, -2.5), (t, 0.9), 0.9, BRZ)


def semi_auto_rifle(p):
    _rifle(p, barrel=16)
    p.poly([(0, 1), (3.4, 1), (3, 4.2), (0.2, 4.2)], IRON_SH)
    p.seg((12, -2.6), (12, -0.6), 0.9, STEEL)


def automatic_rifle(p):
    _rifle(p, stock=-13, barrel=17)
    p.poly([(0, 1), (3.6, 1), (4.6, 6.4), (1.2, 6.6)], IRON)
    p.line([(13, -1), (10.5, 4.4)], STEEL)
    p.seg((14, -1.6), (17.5, -1.6), 2.4, IRON_SH)


def sniper_rifle(p):
    _rifle(p, stock=-15, barrel=23)
    p.seg((-3, -4.2), (6, -4.2), 1.9, IRON_SH)                                  # the scope
    p.dot((6.6, -4.2), (150, 214, 226, 255))
    for t in (-1, 4):
        p.seg((t, -3.2), (t, -2), 0.8, BRZ)
    p.line([(-13, 3.2), (-11, 6)], BONE)                                        # a prayer strip on the stock


def submachine_gun(p):
    p.poly([(-11, -1), (-11, 3), (-3, 1.4), (-3, -1)], WOOD)
    p.seg((-3, -0.6), (6, -0.6), 2.6, IRON)
    p.seg((6, -0.8), (13, -0.8), 2.2, IRON_SH)
    for t in (7.5, 9.5, 11.5):
        p.dot((t, -0.9), IRON_HI)
    p.disc((2, 3), 2.5, IRON)                                                   # snail drum
    p.line([(-3, -2), (6, -2)], IRON_HI)


def automatic_pistol(p):
    I.pistol(p)
    p.poly([(1.4, 0.4), (3.6, 0.4), (4.2, 5), (2, 5.2)], IRON_SH)


def automatic_shotgun(p):
    I.shotgun(p)
    p.disc((0.6, 2.8), 2.7, IRON)
    p.dot((0.6, 2.8), BRZ_HI)


def heavy_shotgun(p):
    p.poly([(-13, -1.4), (-13, 3.6), (-4, 2), (-4, -1.4)], WOOD)
    p.seg((-4, -0.6), (3, -0.6), 3.4, IRON)
    for s in (-2.4, -0.4, 1.4):
        p.seg((3, s), (13.5, s), 1.5, IRON if s < 0 else IRON_SH)
    p.line([(-4, -3.2), (13.5, -3.2)], IRON_HI)
    p.seg((12.6, -3), (12.6, 2), 1, BRZ)


def grenade_launcher(p):
    p.poly([(-12, -1), (-12, 3.2), (-4, 1.8), (-4, -1)], WOOD)
    p.disc((-1, 0), 3.4, IRON)
    p.disc((-1, 0), 1.2, BRZ)
    p.seg((2, -0.8), (12, -0.8), 3.2, IRON)
    p.line([(2, -2.4), (12, -2.4)], IRON_HI)
    p.seg((11.4, -2.8), (11.4, 1.2), 1.1, BRZ)


def machine_gun(p):
    p.seg((-9, 0), (5, 0), 4, IRON)
    p.seg((-5, 2), (-5, 5.8), 1.8, WOOD)
    p.seg((5, -0.6), (17, -0.6), 3, OLIVE)                                      # water jacket
    p.seg((17, -0.6), (20, -0.6), 1.4, IRON_SH)
    p.line([(-9, -2), (17, -2)], IRON_HI)
    p.poly([(-2, 2), (3, 2), (2.4, 6.6), (-1.6, 6.6)], BRZ)                     # ammunition box and belt
    p.line([(15, 1), (12.5, 6)], STEEL)


def anti_materiel_rifle(p):
    _rifle(p, stock=-14, barrel=24)
    p.seg((-3, -1.4), (10, -1.4), 3.2, IRON)
    p.seg((22, -3), (22, 0), 1.6, IRON_SH)
    p.line([(13, -0.6), (10, 5)], STEEL)


def shovel(p):
    p.seg((-6, 0), (9, 0), 1.8, WOOD)
    p.poly([(9, -3), (15, -2.8), (17, 0), (15, 2.8), (9, 3)], IRON)
    p.line([(9, -3), (15, -2.8), (17, 0)], IRON_HI)


def misericordia(p):
    p.seg((-3, 0), (2, 0), 1.8, LEATHER)
    p.seg((2, -2.2), (2, 2.2), 1.1, BRZ)
    p.poly([(2.4, -0.9), (14, 0), (2.4, 0.9)], STEEL)
    p.line([(2.4, -0.9), (14, 0)], STEEL_HI)


def bayonet(p):
    _rifle(p, barrel=14)
    p.poly([(14, -2.4), (23, -1.4), (14, -0.6)], STEEL)
    p.line([(14, -2.4), (23, -1.4)], STEEL_HI)


def frag_grenade(p):
    p.seg((-4, 0), (2, 0), 1.4, WOOD)                                           # a stick grenade
    p.seg((2, 0), (6.4, 0), 3.2, IRON)
    p.line([(2, -1.6), (6.4, -1.6)], IRON_HI)


def satchel_charge(p):
    p.poly([(-1, -3.4), (6.6, -3.4), (6.6, 3.4), (-1, 3.4)], LEATHER)
    p.line([(-1, -3.4), (6.6, -3.4)], (126, 92, 62, 255))
    p.seg((-1, 0), (6.6, 0), 1, LEATHER_SH)
    p.dot((7.4, -3.6), R.FL2)


def _it(fn, pose, muzzle=None, **kw):
    d = dict(socket="main", pose=pose, **kw)
    if muzzle:
        d.update(muzzle=muzzle, fx="muzzle-flash")
    return fn, d


I.ITEMS.update({
    "bolt-action-rifle": _it(bolt_action_rifle, "long", [18.6, -1.6]), "bolt-action-rifle-yeoman": _it(bolt_action_rifle, "long", [18.6, -1.6]),
    "semi-automatic-rifle": _it(semi_auto_rifle, "long", [16.6, -1.6]), "automatic-rifle": _it(automatic_rifle, "long", [18, -1.6]),
    "sniper-rifle": _it(sniper_rifle, "long", [23.6, -1.6], scale=1.15), "submachine-gun": _it(submachine_gun, "heavy", [13.6, -0.8]),
    "automatic-pistol": _it(automatic_pistol, "pistol", [8.8, -1]), "automatic-shotgun": _it(automatic_shotgun, "long", [14.6, -1.3]),
    "heavy-shotgun": _it(heavy_shotgun, "long", [14, -0.8]), "grenade-launcher": _it(grenade_launcher, "long", [12.6, -0.8]),
    "machine-gun": _it(machine_gun, "heavy", [20.6, -0.6]), "anti-materiel-rifle": _it(anti_materiel_rifle, "long", [24.6, -1.5], scale=1.15),
    "shovel": _it(shovel, "melee1"), "misericordia": _it(misericordia, "melee1"), "bayonet": _it(bayonet, "melee2", scale=0.95),
    "frag-grenade": _it(frag_grenade, "grenade"), "satchel-charge": _it(satchel_charge, "grenade"),
})


# ---------- the looks ----------
def c(r, g, b):
    return (r, g, b, 255)


def tones(r, g, b):
    """cloth, its light and its shadow"""
    return c(r, g, b), c(min(255, int(r * 1.35 + 8)), min(255, int(g * 1.35 + 8)), min(255, int(b * 1.35 + 8))), c(int(r * 0.6), int(g * 0.6), int(b * 0.62))


LOOKS = {
    # coat: cloth of the torso, arms and skirt; skirt: its length; plate: breastplate tones or None; boots; head: which headgear; the rest are extras
    "lieutenant": dict(name="Lieutenant", base=32, coat=tones(62, 76, 92), skirt=15, plate=tones(128, 130, 136), head="crest", cape=tones(112, 26, 30), sash=GOLD,
                       pauldron=tones(128, 130, 136), melee="sword-axe", ranged="pistol"),
    "sniper-priest": dict(name="Sniper Priest", base=25, coat=tones(84, 84, 64), skirt=13, head="hood", hood=tones(70, 72, 54), cape=tones(70, 72, 54), beads=True,
                          ragged=True, melee="trench-knife", ranged="sniper-rifle"),
    "trench-cleric": dict(name="Trench Cleric", base=32, coat=tones(44, 42, 48), skirt=18, surplice=tones(196, 188, 168), stole=(GOLD, GOLD_HI), head="halo", beads=True,
                          melee="sword-axe", ranged="pistol"),
    "feldkaplan": dict(name="Feldkaplan", base=32, coat=tones(92, 98, 94), skirt=17, stole=(c(96, 44, 118), c(142, 82, 168)), head="spike", belt=True, book=True,
                       pauldron=tones(60, 62, 66), melee="sword-axe", ranged="pistol"),
    "yeoman": dict(name="Yeoman", base=25, coat=tones(132, 110, 74), skirt=9, head="kettle", helm=tones(96, 94, 70), belt=True, armband=True, pack=tones(98, 80, 54),
                   puttees=tones(150, 132, 98), melee="trench-knife", ranged="bolt-action-rifle-yeoman"),
    "shock-trooper": dict(name="Shock Trooper", base=25, coat=tones(74, 72, 72), skirt=8, plate=tones(112, 116, 122), head="greathelm", helm=tones(112, 116, 122), tabard=(RED, BONE),
                          pauldron=tones(142, 34, 34), greaves=tones(96, 98, 104), melee="sword-axe", ranged="shotgun"),
    "combat-engineer": dict(name="Combat Engineer", base=25, bulk=1.22, coat=tones(110, 88, 50), skirt=7, plate=tones(88, 84, 72), head="welder", helm=tones(88, 84, 72), belt=True,
                            pauldron=tones(88, 84, 72), greaves=tones(88, 84, 72), pack=tones(74, 60, 44), tools=True, melee="shovel", ranged="shotgun"),
    "mech-infantry": dict(name="Mechanized Heavy Infantry", base=40, bulk=1.62, coat=tones(52, 56, 60), skirt=5, plate=tones(86, 104, 108), head="barrel", helm=tones(86, 104, 108),
                          cross=BONE, pauldron=tones(86, 104, 108), big=True, greaves=tones(86, 104, 108), engine=True, melee="trench-club", ranged="pistol"),
    "combat-medic": dict(name="Combat Medic", base=25, coat=tones(190, 182, 160), skirt=13, plate=tones(150, 146, 132), head="mask", helm=tones(150, 146, 132), cross=RED_HI, armband=RED_HI,
                         satchel=True, belt=True, melee="misericordia", ranged=None),
    "holy-warrior": dict(name="Holy Warrior", base=32, bulk=1.1, coat=tones(150, 152, 160), skirt=14, surcoat=tones(206, 200, 184), head="crowned", helm=tones(166, 168, 176), cross=GOLD,
                         cape=tones(196, 190, 174), pauldron=tones(166, 168, 176), greaves=tones(150, 152, 160), melee="sword-axe", ranged="pistol"),
}


def painters(o):
    """the body painters for one look"""
    CO, CO_HI, CO_SH = o["coat"]
    BOOT, BOOT_SH = o.get("boots", (LEATHER, LEATHER_SH))
    line, poly, seg, disc = T.line, T.poly, T.seg, R.disc

    def back(d, g, p, fi, side):
        if side > 0:
            return
        B, bw, bd = g.body, T.BW, T.BD
        wind = math.sin(p.get("tail", 0) * 2 * math.pi) * 0.9 + max(0, p["lean"] - 8) * 0.16
        if o.get("cape"):
            CA, CA_HI, CA_SH = o["cape"]
            pts = [B(-3.2 * bd, 17.5, -5.4 * bw), B(-3.2 * bd, 17.5, 5.4 * bw)]
            for k in range(7):
                z = 6.6 * bw - k * 2.2 * bw
                pts.append(B(-5.6 - wind, -11 + (k % 2) * (3.4 if o.get("ragged") else 1.2), z))
            poly(d, g, pts, CA)
            for z in (-2.4, 1.2, 4.4):
                line(d, g, [B(-3.5 * bd, 15, z * bw), B(-5.7 - wind, -9.5, z * 1.15 * bw)], CA_SH)
            line(d, g, [B(-3.2 * bd, 17.5, 5.4 * bw), B(-5.6 - wind, -11, 6.6 * bw)], CA_HI)
        if o.get("pack"):
            PK, PK_HI, PK_SH = o["pack"]
            poly(d, g, [B(-3 * bd, 15.5, -4 * bw), B(-3 * bd, 15.5, 4 * bw), B(-3 * bd, 4.5, 4 * bw), B(-7.4, 4.5, 4 * bw), B(-7.4, 15.5, 4 * bw), B(-7.4, 15.5, -4 * bw)], PK)
            line(d, g, [B(-7.4, 15.5, 4 * bw), B(-3 * bd, 15.5, 4 * bw)], PK_HI)
            seg(d, g, B(-5.2, 17.2, -4.6 * bw), B(-5.2, 17.2, 4.6 * bw), 3.0, PK_SH)      # the rolled blanket
        if o.get("tools"):
            seg(d, g, B(-6.4, 4, -3), B(-6.4, 23, -5), 1.5, WOOD)
            seg(d, g, B(-8.6, 22, -5), B(-4.0, 23.4, -5), 2.2, IRON)                      # a pick across the pack
        if o.get("engine"):
            poly(d, g, [B(-4 * bd, 18, -5 * bw), B(-4 * bd, 18, 5 * bw), B(-4 * bd, 4, 5 * bw), B(-9.4, 5, 4.4 * bw), B(-9.4, 17, 4.4 * bw), B(-9.4, 17, -4.4 * bw)], IRON)
            line(d, g, [B(-9.4, 17, 4.4 * bw), B(-4 * bd, 18, 5 * bw)], IRON_HI)
            for z in (-3.4, 3.4):                                                         # exhaust pipes, one puff each
                seg(d, g, B(-7.4, 15, z * bw), B(-8.0, 24.5, z * bw), 2.4, IRON_SH)
                disc(d, g.s(B(-8.0, 24.8, z * bw)), 1.4, BRZ)
            puff = (p.get("tail", 0) * 8) % 4
            disc(d, g.s(B(-9 - puff, 27 + puff * 1.6, 2)), 1.3 + puff * 0.35, c(104, 102, 104))

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        D0, D1, W0, W1 = 2.9 * bd, 3.7 * bd, 4.0 * bw, 5.9 * bw
        A, A_HI, A_SH = o.get("plate") or o.get("surcoat") or (CO, CO_HI, CO_SH)
        ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
        poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], A)
        poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], A)
        if o.get("plate"):
            poly(d, g, [B(ff(1), 1, -W0), B(ff(6), 6, -W0 * 1.06), B(ff(6), 6, W0 * 1.06), B(ff(1), 1, W0)], CO)     # cloth below the breastplate
            line(d, g, [B(ff(6), 6, -W0 * 1.06), B(ff(6), 6, W0 * 1.06)], A_SH)
            line(d, g, [B(ff(16), 16, 0), B(ff(6), 6, 0)], A_HI)                           # the keel
            for z in (-0.82, 0.82):
                for u in (8, 14):
                    d.point(g.s(B(ff(u), u, z * W1)), fill=A_SH)
        else:
            line(d, g, [B(ff(16), 16, 0), B(ff(1), 1, 0)], A_SH)                           # the buttoned front
            for u in (4, 8, 12):
                d.point(g.s(B(ff(u), u, 1.1)), fill=BRZ_HI)
        if o.get("surplice"):
            S_, S_HI, S_SH = o["surplice"]
            poly(d, g, [B(ff(17), 17, -W1 * 0.86), B(ff(17), 17, W1 * 0.86), B(ff(2), 2, W0 * 1.1), B(ff(2), 2, -W0 * 1.1)], S_)
            for z in (-0.45, 0.4):
                line(d, g, [B(ff(14), 14, z * W1), B(ff(2), 2, z * W0)], S_SH)
        if o.get("sash"):
            line(d, g, [B(ff(16), 16, -W1 * 0.8), B(ff(1), 1, W0 * 0.8)], o["sash"])
        if o.get("tabard"):
            poly(d, g, [B(ff(16.5), 16.5, -2.6 * bw), B(ff(16.5), 16.5, 2.6 * bw), B(ff(1), 1, 2.6 * bw), B(ff(1), 1, -2.6 * bw)], o["tabard"][0])
        x = o["tabard"][1] if o.get("tabard") else o.get("cross")
        if x:
            seg(d, g, B(ff(14.6), 14.6, 0), B(ff(6.4), 6.4, 0), 1.6, x)
            seg(d, g, B(ff(12), 12, -2.3 * bw), B(ff(12), 12, 2.3 * bw), 1.6, x)
        if o.get("stole"):
            for zs in (-1, 1):
                poly(d, g, [B(ff(17), 17, zs * 1.4), B(ff(17), 17, zs * 3.2), B(ff(0), -11, zs * 2.9), B(ff(0), -11, zs * 1.2)], o["stole"][0])
                line(d, g, [B(ff(17), 17, zs * 3.2), B(ff(0), -11, zs * 2.9)], o["stole"][1])
                d.point(g.s(B(ff(9), 9, zs * 2.2)), fill=BONE)
        if o.get("belt") or o.get("plate"):
            seg(d, g, B(D0 + 0.3, 1.4, -W0), B(D0 + 0.3, 1.4, W0), 1.7, LEATHER_SH)
            d.point(g.s(B(D0 + 0.7, 1.4, 0)), fill=BRZ_HI)
            for z in (-0.62, 0.62):
                seg(d, g, B(D0 + 0.8, 1.0, z * W0 - 0.7), B(D0 + 0.8, 1.0, z * W0 + 0.7), 2.4, LEATHER)                # pouches
        if o.get("beads"):
            for k in range(9):
                a = math.pi * k / 8
                d.point(g.s(B(ff(12) + 0.4, 15.4 - 5.4 * math.sin(a), math.cos(a) * 3.4 * bw)), fill=BONE if k % 2 else BRZ)
            line(d, g, [B(ff(9) + 0.6, 9.8, 0), B(ff(7) + 0.6, 6.6, 0)], GOLD_HI)
        if o.get("satchel"):
            line(d, g, [B(ff(16), 16, -W1 * 0.7), B(ff(2), 2, W0)], LEATHER)
            poly(d, g, [B(1.6, 2, W0 + 1), B(-3.6, 2, W0 + 1), B(-3.6, -5, W0 + 1.4), B(1.6, -5, W0 + 1.4)], LEATHER)
            line(d, g, [B(-1, 0.4, W0 + 1.6), B(-1, -3.4, W0 + 1.6)], BONE)
            line(d, g, [B(0.6, -1.4, W0 + 1.6), B(-2.6, -1.4, W0 + 1.6)], BONE)
        if o.get("book"):
            poly(d, g, [B(1.8, 1, W0 + 0.8), B(-2, 1, W0 + 0.8), B(-2, -4, W0 + 1), B(1.8, -4, W0 + 1)], c(84, 30, 30))
            line(d, g, [B(1.8, 1, W0 + 1), B(1.8, -4, W0 + 1.2)], GOLD_HI)
        line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], A_HI)

    def skirt(d, g, p):
        B, bw = g.body, T.BW
        n = o["skirt"]
        f0 = 3.1 * T.BD
        sway = (p["fh"] + p["bh"]) * 0.05
        fl, bl = math.sin(math.radians(max(p["fh"], p["bh"]))) * n * 0.5, math.sin(math.radians(min(p["fh"], p["bh"]))) * n * 0.5
        A, A_HI, A_SH = o.get("surcoat") or (CO, CO_HI, CO_SH)
        side = [B(f0, 1.5, 4.2 * bw), B(-f0, 1.5, 4.2 * bw), B(-f0 + bl - 1, -n, 4.8 * bw), B(f0 + fl, -n, 4.8 * bw)]
        front = [B(f0, 1.5, -4.2 * bw), B(f0, 1.5, 4.2 * bw), B(f0 + fl + sway, -n, 4.8 * bw), B(f0 + fl + sway, -n + 1.4, 0.4), B(f0 + fl + sway, -n, -4.6 * bw)]
        poly(d, g, side, A_SH)
        poly(d, g, front, A)
        line(d, g, [B(f0, 1.5, 4.2 * bw), B(f0 + fl + sway, -n, 4.8 * bw)], A_HI)
        line(d, g, [B(f0, 1, 0.4), B(f0 + fl + sway, -n + 1.4, 0.4)], A_SH)
        if o.get("surplice"):
            S_, S_HI, S_SH = o["surplice"]
            poly(d, g, [B(f0 + 0.3, 2, -4.2 * bw), B(f0 + 0.3, 2, 4.2 * bw), B(f0 + fl * 0.5 + 0.4, -n * 0.48, 4.6 * bw), B(f0 + fl * 0.5 + 0.4, -n * 0.48, -4.5 * bw)], S_)
            line(d, g, [B(f0 + fl * 0.5 + 0.5, -n * 0.48, -4.5 * bw), B(f0 + fl * 0.5 + 0.5, -n * 0.48, 4.6 * bw)], GOLD)
        if o.get("tabard"):
            poly(d, g, [B(f0 + 0.4, 1, -2.6 * bw), B(f0 + 0.4, 1, 2.6 * bw), B(f0 + fl + 0.6, -n - 1.6, 2.4 * bw), B(f0 + fl + 0.6, -n - 1.6, -2.4 * bw)], o["tabard"][0])
        if o.get("surcoat"):
            line(d, g, [B(f0 + fl + sway, -n + 0.6, -4.6 * bw), B(f0 + fl + sway, -n + 0.6, 4.8 * bw)], GOLD)

    def face(d, g, lit=True):
        hp = g.head_pt
        ct = g.s(g.J["head"])
        disc(d, ct, 4.8, SKIN)
        fp = lambda u, z: g.s(hp(4.5, u, z))
        for z in (-1.5, 1.5):
            disc(d, fp(0.6, z), 0.8, c(40, 28, 26))
        d.line([fp(-2.2, -1.0), fp(-2.2, 1.0)], fill=SKIN_SH)

    def helm_tones():
        return o.get("helm") or (STEEL, STEEL_HI, IRON)

    def head(d, g, p):
        hp, h = g.head_pt, o["head"]
        H, H_HI, H_SH = helm_tones()
        box = lambda top, low, w, col, f=4.6, bk=-4.2: (
            poly(d, g, [hp(f, top, w), hp(bk, top, w), hp(bk, low, w), hp(f, low, w)], col),
            poly(d, g, [hp(f, top, -w), hp(f, top, w), hp(f, low, w), hp(f, low, -w)], col))
        if h == "crest":                                                        # an officer's open helm, gold brow and a red horsehair crest
            face(d, g)
            poly(d, g, [hp(-5, 0.6, 4.2), hp(-4.4, 5.4, 3.4), hp(0, 7.4, 1.6), hp(4.4, 5.6, 3.2), hp(5.4, 1.8, 4.2), hp(5.4, 1.8, -4.2), hp(4.4, 5.6, -3.2), hp(0, 7.4, -1.6)], H)
            poly(d, g, [hp(-5, 0.8, 4.3), hp(-1.6, 1.4, 4.5), hp(-1.8, -4.2, 4.0), hp(-5, -4.6, 3.6)], H)
            line(d, g, [hp(5.2, 2.6, -3.2), hp(5.2, 2.6, 3.8)], GOLD)
            line(d, g, [hp(-4.4, 5.4, 3.4), hp(0, 7.4, 1.6), hp(4.4, 5.6, 3.2)], H_HI)
            for k in range(7):
                t = k / 6
                a = hp(4.2 - 10.5 * t, 7.0 + 1.6 * math.sin(math.pi * t) - 3.4 * t * t, 0)
                seg(d, g, a, hp(3.6 - 11.4 * t, 10.6 + 1.4 * math.sin(math.pi * t) - 5.4 * t * t, 0), 2.6, RED if k % 2 else RED_HI)
        elif h == "hood":                                                       # a deep hood, the shot eye alight in the dark
            HD, HD_HI, HD_SH = o["hood"]
            poly(d, g, [hp(5.2, 4.8, 0), hp(3.8, 5.4, 4.0), hp(-2.2, 6.8, 2.6), hp(-6.4, 2.0, 0), hp(-5.6, -5.4, 3.6), hp(1.6, -5.8, 4.8), hp(4.8, -1.0, 4.4)], HD)
            poly(d, g, [hp(5.2, 4.8, 0), hp(3.8, 5.4, 4.0), hp(4.8, -1.0, 4.4), hp(4.0, -5.4, 2.4), hp(4.0, -5.4, -2.4), hp(4.8, -1.0, -4.0), hp(3.8, 5.4, -3.6)], HD)
            poly(d, g, [hp(5.4, 3.2, 0), hp(5.2, 2.4, 2.6), hp(5.2, -2.2, 2.6), hp(5.2, -4.2, 0), hp(5.2, -2.2, -2.6), hp(5.2, 2.4, -2.6)], c(20, 16, 16))
            line(d, g, [hp(5.2, 4.8, 0), hp(3.8, 5.4, 4.0), hp(4.8, -1.0, 4.4)], HD_HI)
            disc(d, g.s(hp(5.6, 0.4, 1.3)), 1.0, c(250, 232, 170))
            line(d, g, [hp(5.6, -2.0, -1.8), hp(5.6, -2.0, 1.8)], SKIN_SH)
        elif h == "halo":                                                       # tonsured, with an iron halo of nails behind
            hc = hp(-2.6, 3.0, 0)
            for k in range(12):
                a = k * math.pi / 6
                q = hp(-2.8, 2.6 + 8.2 * math.sin(a), 8.2 * math.cos(a))
                seg(d, g, hp(-2.8, 2.6 + 6.8 * math.sin(a), 6.8 * math.cos(a)), q, 1.2, GOLD_HI if k % 3 == 0 else GOLD)
            ring = [hp(-2.8, 2.6 + 6.8 * math.sin(k * math.pi / 8), 6.8 * math.cos(k * math.pi / 8)) for k in range(17)]
            for a, b in zip(ring, ring[1:]):
                seg(d, g, a, b, 1.3, GOLD)
            face(d, g)
            poly(d, g, [hp(-4.8, 3.0, 3.6), hp(-1.0, 3.2, 4.6), hp(-0.6, -1.4, 4.8), hp(-4.6, -3.2, 3.4)], c(70, 48, 34))
            poly(d, g, [hp(3.6, -2.6, -2.6), hp(3.6, -2.6, 2.8), hp(3.4, -7.0, 1.2), hp(3.4, -7.0, -1.0)], c(70, 48, 34))       # beard
        elif h == "spike":                                                      # a black leather spiked helmet
            face(d, g)
            poly(d, g, [hp(3.8, -2.4, -2.4), hp(3.8, -2.4, 2.4), hp(4.0, -4.6, 1.8), hp(4.0, -4.6, -1.8)], c(120, 112, 100))    # grey beard
            poly(d, g, [hp(-5.6, -0.8, 4.2), hp(-4.6, 4.6, 3.4), hp(0, 6.8, 1.6), hp(4.4, 4.8, 3.2), hp(6.4, 1.2, 3.8), hp(6.4, 1.2, -3.8), hp(4.4, 4.8, -3.2), hp(0, 6.8, -1.6)], c(40, 38, 42))
            line(d, g, [hp(-4.6, 4.6, 3.4), hp(0, 6.8, 1.6), hp(4.4, 4.8, 3.2)], c(112, 108, 116))
            line(d, g, [hp(6.4, 1.2, -3.8), hp(6.4, 1.2, 3.8)], GOLD)
            seg(d, g, hp(0, 6.6, 0), hp(0, 12.6, 0), 1.6, GOLD_HI)
            disc(d, g.s(hp(0, 7.0, 0)), 1.6, GOLD)
            disc(d, g.s(hp(4.9, 3.4, 0)), 1.3, GOLD_HI)
        elif h == "kettle":                                                     # the plain soldier's kettle hat and a scarf
            face(d, g)
            poly(d, g, [hp(4.0, -2.2, -3.2), hp(4.0, -2.2, 3.4), hp(0, -2.4, 4.8), hp(-3, -6.4, 4.2), hp(3.2, -6.6, 2.6), hp(3.2, -6.6, -2.4)], c(112, 60, 44))
            poly(d, g, [hp(-4.2, 2.4, 3.8), hp(-3.4, 5.4, 2.8), hp(0, 6.6, 1.2), hp(3.6, 5.4, 2.8), hp(4.6, 2.4, 3.8), hp(4.6, 2.4, -3.8), hp(3.6, 5.4, -2.8), hp(0, 6.6, -1.2)], H)
            brim = [hp(math.cos(k * math.pi / 8) * 7.2 + 0.4, 2.0, math.sin(k * math.pi / 8) * 6.6) for k in range(16)]
            poly(d, g, brim, H)
            line(d, g, brim[:5], H_HI)
            line(d, g, [hp(-3.4, 5.4, 2.8), hp(0, 6.6, 1.2), hp(3.6, 5.4, 2.8)], H_HI)
        elif h in ("greathelm", "crowned"):                                     # a flat-topped great helm, cross-slit; the Holy Warrior's wears a gold crown
            box(5.6, -5.4, 4.2, H, 5.2, -4.6)
            poly(d, g, [hp(5.2, 5.6, 4.2), hp(-4.6, 5.6, 4.2), hp(-4.6, 5.6, -4.2), hp(5.2, 5.6, -4.2)], H_HI)
            xc = GOLD if h == "crowned" else H_SH
            seg(d, g, hp(5.5, 5.2, 0), hp(5.5, -5.0, 0), 1.2, xc)
            seg(d, g, hp(5.5, 1.2, -4.0), hp(5.5, 1.2, 4.0), 1.2, xc)
            for z in (-2.2, 2.2):
                line(d, g, [hp(5.8, 1.2, z - 1.1), hp(5.8, 1.2, z + 1.1)], c(12, 10, 12))
            for u in (-2, -3.6):
                d.point(g.s(hp(5.8, u, 2.0)), fill=c(12, 10, 12))
            line(d, g, [hp(5.3, 5.6, 4.2), hp(5.3, -5.4, 4.2)], H_HI)
            if h == "crowned":
                for k in range(8):
                    a = k * math.pi / 4 + 0.2
                    f, z = math.cos(a) * 4.9 + 0.3, math.sin(a) * 4.3
                    seg(d, g, hp(f, 5.6, z), hp(f * 1.08, 9.4 if k % 2 else 8.0, z * 1.08), 1.8, GOLD_HI if k % 2 else GOLD)
        elif h == "turban":                                                     # a spiked steel cap wound in cloth, a veil across the chin (APP-63 P1)
            CL, CL_HI, CL_SH = o.get("cloth") or (BONE, c(246, 240, 222), c(170, 160, 138))
            face(d, g)
            poly(d, g, [hp(4.6, -1.4, -3.2), hp(4.6, -1.4, 3.4), hp(3.8, -4.8, 2.2), hp(3.8, -4.8, -2.2)], CL_SH)
            poly(d, g, [hp(-5.2, 0.8, 4.4), hp(-4.6, 5.4, 3.6), hp(0, 7.8, 2.0), hp(4.6, 5.6, 3.6), hp(5.6, 2.2, 4.4), hp(5.6, 2.2, -4.4), hp(4.6, 5.6, -3.6), hp(0, 7.8, -2.0)], CL)
            disc(d, g.s(hp(-0.4, 4.4, 0)), 5.2, CL)
            for k in range(3):
                line(d, g, [hp(-4.6, 1.6 + k * 2.1, 3.9), hp(5.2, 2.6 + k * 2.1, 3.0)], CL_SH)
            line(d, g, [hp(-4.6, 5.4, 3.6), hp(0, 7.8, 2.0), hp(4.6, 5.6, 3.6)], CL_HI)
            seg(d, g, hp(5.2, 4.6, 0), hp(5.6, -0.6, 0), 1.2, STEEL_HI)
            seg(d, g, hp(0, 7.4, 0), hp(0, 12.4, 0), 1.5, STEEL_HI)
        elif h == "welder":                                                     # a slab-faced armoured mask with one glass slit
            disc(d, g.s(hp(-0.8, 1.2, 0)), 5.4, H)
            poly(d, g, [hp(5.0, 5.6, -3.8), hp(5.0, 5.6, 3.8), hp(6.2, -1, 4.2), hp(5.0, -6.4, 2.8), hp(5.0, -6.4, -2.8), hp(6.2, -1, -4.2)], H)
            poly(d, g, [hp(5.0, 5.6, 3.8), hp(-1.0, 4.6, 4.8), hp(-1.0, -4.0, 4.8), hp(5.0, -6.4, 2.8), hp(6.2, -1, 4.2)], H_SH)
            line(d, g, [hp(5.0, 5.6, -3.8), hp(5.0, 5.6, 3.8), hp(6.2, -1, 4.2)], H_HI)
            seg(d, g, hp(6.2, 1.8, -2.6), hp(6.2, 1.8, 2.6), 2.2, c(16, 18, 14))
            seg(d, g, hp(6.4, 1.8, -1.9), hp(6.4, 1.8, 1.9), 0.9, c(120, 200, 130))
        elif h == "barrel":                                                     # a sunken barrel helm with lit eye slits and a breather grille
            box(5.0, -5.6, 4.6, H, 5.4, -4.6)
            poly(d, g, [hp(5.4, 5.0, 4.6), hp(0, 7.0, 3.2), hp(-4.6, 5.0, 4.6), hp(-4.6, 5.0, -4.6), hp(0, 7.0, -3.2), hp(5.4, 5.0, -4.6)], H_HI)
            for z in (-2.2, 2.2):
                seg(d, g, hp(5.9, 1.6, z - 1.0), hp(5.9, 1.6, z + 1.0), 1.3, c(255, 206, 120))
            for u in (-1.6, -3.0, -4.4):
                line(d, g, [hp(5.9, u, -2.4), hp(5.9, u, 2.4)], H_SH)
            line(d, g, [hp(5.5, 5.0, 4.6), hp(5.5, -5.6, 4.6)], H_HI)
        elif h == "mask":                                                       # a round helmet over a pale gas mask, big lenses and a filter
            poly(d, g, [hp(4.6, 2.6, -3.4), hp(4.6, 2.6, 3.6), hp(0, 1.8, 4.6), hp(0, -4.0, 4.4), hp(4.6, -5.0, 2.4), hp(4.6, -5.0, -2.4)], c(164, 150, 118))
            for z in (-1.9, 1.9):
                disc(d, g.s(hp(5.0, 0.4, z)), 1.9, c(30, 28, 28))
                disc(d, g.s(hp(5.3, 0.5, z)), 1.1, c(138, 206, 214))
            seg(d, g, hp(5.0, -3.0, 0), hp(8.2, -4.6, 0), 3.2, IRON)
            disc(d, g.s(hp(8.4, -4.8, 0)), 1.7, IRON_HI)
            disc(d, g.s(hp(0.2, 3.4, 0)), 4.9, H)
            poly(d, g, [hp(4.6, 1.8, -3.4), hp(4.6, 1.8, 3.6), hp(1.0, 1.4, 4.4), hp(1.0, -1.4, 4.4), hp(4.6, -1.4, 3.4), hp(4.6, -1.4, -3.4)], c(164, 150, 118))
            for z in (-1.9, 1.9):
                disc(d, g.s(hp(5.0, 0.2, z)), 1.9, c(30, 28, 28))
                disc(d, g.s(hp(5.3, 0.3, z)), 1.1, c(138, 206, 214))
            poly(d, g, [hp(-4.8, 1.6, 4.2), hp(-4.0, 5.6, 3.2), hp(0, 7.2, 1.6), hp(4.2, 5.6, 3.2), hp(5.6, 2.6, 4.2), hp(5.6, 2.6, -4.2), hp(4.2, 5.6, -3.2), hp(0, 7.2, -1.6)], H)
            line(d, g, [hp(-4.0, 5.6, 3.2), hp(0, 7.2, 1.6), hp(4.2, 5.6, 3.2)], H_HI)
            seg(d, g, hp(5.2, 5.6, 0), hp(5.6, 3.0, 0), 1.3, RED_HI)
            seg(d, g, hp(5.4, 4.3, -1.3), hp(5.4, 4.3, 1.3), 1.3, RED_HI)

    def arm(d, g, s, near):
        J, lw = g.J, T.LW
        sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
        T.limb(d, g, sh, el, 4.0 * lw, CO if near else CO_SH, CO_HI if near else None)
        T.limb(d, g, el, hd, 3.5 * lw, CO if near else CO_SH, CO_HI if near else None)
        if o.get("plate") and o.get("greaves"):
            GR = o["greaves"]
            mid = tuple((el[i] + hd[i]) / 2 for i in range(3))
            T.limb(d, g, el, mid, 4.0 * lw, GR[0] if near else GR[2], GR[1] if near else None)
        disc(d, g.s(hd), 1.9 * lw, LEATHER if near else LEATHER_SH)
        if o.get("pauldron"):
            PA, PA_HI, PA_SH = o["pauldron"]
            r = (4.9 if o.get("big") else 3.7) * lw
            ct = g.s(T.v3add(sh, (0, 0.6, 0)))
            disc(d, ct, r if near else r * 0.9, PA if near else PA_SH)
            if near:
                d.arc([ct[0] - r, ct[1] - r, ct[0] + r, ct[1] + r], 190, 290, fill=PA_HI)
                d.arc([ct[0] - r * 0.7, ct[1] - r * 0.7, ct[0] + r * 0.7, ct[1] + r * 0.7], 20, 160, fill=PA_SH)
                if o.get("big"):                                                # the cross on the great pauldron
                    seg(d, g, T.v3add(sh, (0, r * 0.62, 1)), T.v3add(sh, (0, -r * 0.5, 1)), 1.9, BONE)
                    seg(d, g, T.v3add(sh, (-r * 0.42, r * 0.22, 1)), T.v3add(sh, (r * 0.42, r * 0.22, 1)), 1.9, BONE)
        if o.get("armband") and near:
            a = tuple(sh[i] * 0.45 + el[i] * 0.55 for i in range(3))
            b = tuple(sh[i] * 0.2 + el[i] * 0.8 for i in range(3))
            seg(d, g, a, b, 4.0 * lw, BONE)
            m = tuple((a[i] + b[i]) / 2 for i in range(3))
            disc(d, g.s(m), 1.1, RED_HI)

    def leg(d, g, s, near):
        J, lw = g.J, T.LW
        hp_, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
        T.limb(d, g, hp_, kn, 4.6 * lw, CO_SH, CO if near else None)
        LG, LG_HI, LG_SH = o.get("greaves") or o.get("puttees") or (BOOT, c(124, 90, 62), BOOT_SH)
        T.limb(d, g, kn, an, (4.4 if o.get("greaves") else 3.9) * lw, LG if near else LG_SH, LG_HI if near else None)
        if o.get("puttees") and near:
            for t in (0.25, 0.5, 0.75):
                q = tuple(kn[i] * (1 - t) + an[i] * t for i in range(3))
                line(d, g, [T.v3add(q, (-1.6, 0.5, 1.4)), T.v3add(q, (1.6, -0.5, 1.4))], LG_SH)
        if o.get("greaves"):
            disc(d, g.s(kn), 2.5 * lw, LG_HI if near else LG_SH)
        seg(d, g, T.v3add(an, (-1.6, 0.5, 0)), T.v3add(an, (3.9, 0, 0)), 2.9 * lw, BOOT if near else BOOT_SH)

    return back, torso, skirt, head, arm, leg


class Unit:
    """what run96 reads from a unit module"""


WEAPONS = ["trench-club", "trench-knife", "sword-axe", "shovel", "misericordia", "great-sword-axe", "great-hammer-maul", "polearm", "shovel-kit", "bayonet", "pistol", "automatic-pistol",
           "bolt-action-rifle", "bolt-action-rifle-yeoman", "semi-automatic-rifle", "automatic-rifle", "sniper-rifle", "shotgun", "automatic-shotgun", "heavy-shotgun", "grenade-launcher",
           "submachine-gun", "machine-gun", "flamethrower", "heavy-flamethrower", "rocket-propelled-grenade", "frag-grenade", "incendiary-grenade", "gas-grenade", "satchel-charge"]


def kit_of(uid):
    """the New Antioch armoury as far as the model's requirements allow, and its own weapons"""
    m = K._M[uid]
    out = []
    for w in WEAPONS:
        e = K._W.get(w)
        if not e:
            continue
        req = next((t[4:].split("+") for t in e["tags"] if t.startswith("REQ:")), None)
        if w in m["weapons"] or ("ARMOURY:NA" in e["tags"] and (not req or uid in req or any(r in m["keywords"] for r in req))):
            out.append(w)
    return out


def bake(uid):
    o = LOOKS[uid]
    b = o.get("bulk", 1.0)
    K.LEGS = "upright"
    T.BW, T.BD, T.LW = 1.02 * b, 1.0 * b, 1.06 * b
    back, torso, skirt, head, arm, leg = painters(o)
    T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = back, K.NONE, torso, skirt, head, arm, leg
    tag = lambda fn: lambda: [tuple([dict(it[0], tail=i / 8)] + list(it[1:])) for i, it in enumerate(fn())]
    u = Unit()
    u.UID, u.NAME, u.BASE = uid, o["name"], o["base"]
    u.LIB = {k: tag(v) for k, v in dict(K.UPRIGHT, charge=lambda: K.up_charge(lean=16 if b > 1.3 else 22), move=lambda: K.up_move(stride=18 if b > 1.3 else 23)).items()}
    u.BASE_ROWS = ["idle", "move", "charge", "hit", "down", "death"]
    u.EXTRA = [(n, tag(K.UPRIGHT[fam]), ev, []) for n, fam, ev in o.get("extra", ())]   # attack rows that carry no weapon (a bare fist)
    if o.get("bow"):                                                                  # an archer draws the long gun's stance for the bow
        u.LIB["shoot_bow"] = u.LIB["shoot_long"]
    u.WEAPONS = kit_of(uid)
    u.DEFAULT = {"melee": o["melee"], "ranged": o["ranged"]}
    sys.modules["antioch_unit"] = u
    run96.run("antioch_unit", uid)


def peek(ids, out="antioch-peek.png"):
    from PIL import Image
    S = B96.S
    rows = ["idle", "move", "charge", "down", "death"]
    sheet = Image.new("RGBA", (S * 13, S * len(ids)), (74, 70, 62, 255))
    for y, uid in enumerate(ids):
        a = json.load(open(f"out96/{uid}.json"))
        im = Image.open(f"out96/{uid}.png")
        an = a["animations"]
        at = [(an["idle"]["row"], 0), (an["idle"]["row"], 4), (an["move"]["row"], 1), (an["move"]["row"], 5), (an["charge"]["row"], 2), (an["hit"]["row"], 1), (an["down"]["row"], an["down"]["frames"] - 1),
              (an["death"]["row"], 5)]
        atk = [n for n in an if ":" in n]
        for k in range(5 if atk else 0):
            n = atk[(k * 7 + y * 3) % len(atk)]
            ev = an[n]["events"]
            at.append((an[n]["row"], next(iter(ev.values()), 3)))
        for x, (r, f) in enumerate(at):
            sheet.alpha_composite(im.crop((f * S, r * S, f * S + S, r * S + S)), (x * S, y * S))
    sheet.resize((sheet.width * 3 // 2, sheet.height * 3 // 2), Image.NEAREST).save("out96/" + out)


if __name__ == "__main__":
    ids = [a for a in sys.argv[1:] if a in LOOKS] or list(LOOKS)
    if "--peek" not in sys.argv:
        for uid_ in ids:
            bake(uid_)
    peek(ids)
