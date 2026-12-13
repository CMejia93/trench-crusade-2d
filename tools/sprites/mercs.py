"""The three Court Mercenaries (fixed kit). Original designs.
  goetic-warlock      40 mm, ARTIFICIAL: brass-and-iron construct, glowing caged core, flaying iron claws; Necrotic Gaze, Goetic Portal
  scripture-guardian  40 mm, GOLEM, SLOW: stone golem nailed with scripture; Sword-Axe, Trench Club, Vengeful Scripture; helmet fixed
  sin-eater           50 mm, STRONG, TOUGH: bloated butcher demon with a mouth in its belly; Tenderiser Maul; helmet fixed
Run: python3 mercs.py <id>"""
import math, sys
import kit as K
import layers as L
import items as I
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor_grim as G

WHICH = sys.argv[1] if len(sys.argv) > 1 else "goetic-warlock"
BRASS, BRASS_HI, BRASS_SH = (132, 98, 52, 255), (190, 150, 84, 255), (76, 54, 30, 255)
IRON, IRON_HI, IRON_SH = (52, 50, 58, 255), (120, 118, 128, 255), (24, 22, 28, 255)
CORE, CORE_HI = (150, 50, 190, 255), (230, 150, 255, 255)
BONE = Q.BONE


def ring(g, center, rf, rz, u=0.0):
    return [T.v3add(center, (math.cos(a) * rf, u, math.sin(a) * rz)) for a in [k * math.pi / 4 for k in range(8)]]


# ---------------------------------------------------------------- Goetic Warlock
def warlock():
    K.LEGS = "upright"
    T.BW, T.BD, T.LW = 1.35, 1.2, 1.1
    K.LIMB.update(head=7.0, upper=11, fore=10)
    HOOD, HOOD_HI = (44, 30, 40, 255), (70, 50, 64, 255)

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        D0, D1, W0, W1 = 2.4 * bd, 3.8 * bd, 2.8 * bw, 5.8 * bw
        T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], IRON)
        T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], IRON_SH)
        ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
        R.disc(d, g.s(B(ff(10), 10, 0)), 3.4, (30, 10, 40, 255))           # open cage
        R.disc(d, g.s(B(ff(10), 10, 0)), 2.0, CORE)
        d.point(g.s(B(ff(10), 10, 0)), fill=CORE_HI)
        for u in (7, 9, 11, 13):                                            # brass ribs over the core
            T.line(d, g, [B(ff(u), u, -W0 - 0.4 * u / 3), B(ff(u) + 0.4, u + 0.4, 0), B(ff(u), u, W0 + 0.4 * u / 3)], BRASS)
        T.line(d, g, [B(ff(3), 3, 0), B(ff(16), 16, 0)], BRASS_HI)
        T.poly(d, g, ring(g, B(0, 18, 0), 3.6 * bd, 4.8 * bw), BRASS_SH)
        T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], IRON_HI)

    def skirt(d, g, p):
        B = g.body
        sway = (p["fh"] + p["bh"]) * 0.05
        for z in (-2.6, 0, 2.6):                                            # hanging brass plates
            T.poly(d, g, [B(2.8 * T.BD, 1, z * T.BW - 1.2), B(2.8 * T.BD, 1, z * T.BW + 1.2), B(2.8 * T.BD + sway, -8, z * T.BW + 1), B(2.8 * T.BD + sway, -8, z * T.BW - 1)], BRASS if z else BRASS_SH)

    def head(d, g, p):
        c = g.s(g.J["head"])
        hp = g.head_pt
        T.poly(d, g, [hp(-4.6, 7, -4.6), hp(-4.6, 7, 4.6), hp(-6, -5, 5.2), hp(-6, -5, -5.2)], HOOD)
        R.disc(d, c, 5.6, HOOD)
        d.arc([c[0] - 5.6, c[1] - 5.6, c[0] + 5.6, c[1] + 5.6], 190, 290, fill=HOOD_HI)
        T.poly(d, g, [hp(4.4, 3.4, -2.8), hp(4.4, 3.4, 2.8), hp(4.8, -3.8, 2.4), hp(4.8, -3.8, -2.4)], BRASS)     # expressionless mask
        T.line(d, g, [hp(4.6, 3.4, -2.8), hp(4.6, 3.4, 2.8)], BRASS_HI)
        for z, u in ((-1.4, 0.6), (1.4, 0.6), (0, 2.2)):                    # three eye holes
            d.point(g.s(hp(5.0, u, z)), fill=CORE_HI if p.get("eye") else CORE)
        T.line(d, g, [hp(5.0, -2.4, -1.2), hp(5.0, -2.4, 1.2)], BRASS_SH)

    def arm(d, g, s, near):
        J = g.J
        sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
        T.limb(d, g, sh, el, 3.2, IRON if near else IRON_SH, IRON_HI if near else None)
        T.limb(d, g, el, hd, 2.8, BRASS if near else BRASS_SH, BRASS_HI if near else None)
        R.disc(d, g.s(el), 1.8, BRASS_SH)
        fwd = T.sag(g.p[s + "s"] + g.p[s + "e"])
        for k in range(3):                                                 # flaying iron claws
            off = (0, 0, (k - 1) * 1.1)
            T.seg(d, g, T.v3add(hd, off), T.v3add(hd, off, T.v3mul(fwd, 8 - abs(k - 1) * 1.5)), 1.1, (170, 168, 176, 255) if near else IRON_HI)
        R.disc(d, g.s(hd), 1.6, IRON_SH)

    T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = K.NONE, K.NONE, torso, skirt, head, arm, _iron_leg
    lib = dict(K.UPRIGHT, fight_claws=_claw_rake, idle=lambda: K.up_idle(hunch=8), move=lambda: K.up_move(lean=10, stride=18))
    rows = ["idle", "move", "charge", "fight_claws", "cast", "hit", "down", "death"]
    return rows, lib, [], {"melee": None, "ranged": None}, 40, {"fight_claws": {"hit": 3}}


def _iron_leg(d, g, s, near):
    J = g.J
    hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
    T.limb(d, g, hp, kn, 3.6, IRON if near else IRON_SH, IRON_HI if near else None)
    T.limb(d, g, kn, an, 3.0, BRASS if near else BRASS_SH, BRASS_HI if near else None)
    R.disc(d, g.s(kn), 1.9, BRASS_SH)
    T.seg(d, g, T.v3add(an, (-1, 0.4, 0)), T.v3add(an, (3.6, 0, 0)), 2.4, IRON_SH)


def _claw_rake():
    seq = K.up_fight1h()
    seq[3] = (seq[3][0], [("smear", 240, 100, 220), ("blood", 0)])
    seq[4] = (seq[4][0], [("smear", 160, 12, 110), ("blood", 1)])
    return seq


# ---------------------------------------------------------------- Scripture Guardian
def guardian():
    K.LEGS = "upright"
    T.BW, T.BD, T.LW = 1.9, 1.6, 1.8
    K.LIMB.update(head=6.6, neck=18.5)
    STONE, STONE_HI, STONE_SH = (112, 104, 94, 255), (156, 148, 134, 255), (64, 58, 52, 255)
    PAGE, WAX = (206, 192, 156, 255), (150, 24, 24, 255)

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        D0, D1, W0, W1 = 3.6 * bd, 4.4 * bd, 4.2 * bw, 6.4 * bw
        T.poly(d, g, [B(D0, 0, W0), B(-D0, 0, W0), B(-D1, 17, W1), B(D1, 17, W1)], STONE)
        T.poly(d, g, [B(D0, 0, -W0), B(D0, 0, W0), B(D1, 17, W1), B(D1, 17, -W1)], STONE_SH)
        ff = lambda u: D0 + (D1 - D0) * u / 17 + 0.3
        T.line(d, g, [B(ff(15), 15, -2), B(ff(11), 11, 1), B(ff(8), 8, -1), B(ff(4), 4, 2)], (40, 36, 32, 255))   # crack
        for u, z in ((12, -4), (6, 4.4), (14, 5)):                          # nailed scripture pages with seals
            q = [B(ff(u), u + 2, z - 1.6), B(ff(u), u + 2, z + 1.6), B(ff(u - 3), u - 3, z + 1.4), B(ff(u - 3), u - 3, z - 1.4)]
            T.poly(d, g, q, PAGE)
            d.point(g.s(B(ff(u - 1.6), u - 1.6, z)), fill=WAX)
            T.line(d, g, [B(ff(u) + 0.2, u + 0.6, z - 0.8), B(ff(u) + 0.2, u + 0.6, z + 0.8)], (120, 110, 90, 255))
        T.line(d, g, [B(D0, 0.5, W0), B(D1, 16.5, W1)], STONE_HI)
        T.poly(d, g, ring(g, B(0, 18, 0), 4.0 * bd, 5.6 * bw), STONE_HI)

    def head(d, g, p):
        c = g.s(g.J["head"])
        hp = g.head_pt
        T.poly(d, g, [hp(4.2, 4, -3.6), hp(4.2, 4, 3.6), hp(4.6, -4.4, 3.6), hp(4.6, -4.4, -3.6), hp(-3.6, -4.4, -3.6), hp(-3.6, 4, -3.6)], STONE)
        T.line(d, g, [hp(4.2, 4, -3.6), hp(4.2, 4, 3.6)], STONE_HI)
        for z in (-1.6, 1.6):
            d.point(g.s(hp(4.8, 0.8, z)), fill=(255, 220, 140, 255))      # holy light in the eye slits
        T.line(d, g, [hp(4.8, -2.4, -1.4), hp(4.8, -2.4, 1.4)], STONE_SH)

    def arm(d, g, s, near):
        J = g.J
        sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
        lw = T.LW
        T.limb(d, g, sh, el, 4.2 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
        T.limb(d, g, el, hd, 3.8 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
        R.disc(d, g.s(el), 2.2 * lw, STONE_SH)
        R.disc(d, g.s(hd), 2.2 * lw, STONE_SH)
        R.disc(d, g.s(sh), (4.0 if near else 3.4) * lw, STONE if near else STONE_SH)

    def leg(d, g, s, near):
        J = g.J
        hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
        lw = T.LW
        T.limb(d, g, hp, kn, 5.0 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
        T.limb(d, g, kn, an, 4.6 * lw, STONE if near else STONE_SH, STONE_HI if near else None)
        T.seg(d, g, T.v3add(an, (-1.8, 0.6, 0)), T.v3add(an, (4.0, 0.2, 0)), 3.6 * lw, STONE_SH)

    def loin(d, g, p):
        B = g.body
        f0 = 3.8 * T.BD
        T.poly(d, g, [B(f0, 1, -3 * T.BW), B(f0, 1, 3 * T.BW), B(f0, -7, 2.6 * T.BW), B(f0, -7, -2.6 * T.BW)], PAGE)    # a long scripture scroll
        for u in (-1.5, -3.5, -5.5):
            T.line(d, g, [B(f0 + 0.2, u, -1.8 * T.BW), B(f0 + 0.2, u, 1.8 * T.BW)], (120, 104, 80, 255))

    T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = K.NONE, K.NONE, torso, loin, head, arm, leg
    lib = dict(K.UPRIGHT, move=lambda: K.up_move(lean=4, stride=14), shoot_tome=_tome)
    kit = ["sword-axe", "trench-club", "vengeful-scripture", "combat-helmet"]
    rows = ["idle", "move", "charge", "fight", "shoot_tome", "hit", "down", "death"]
    return rows, lib, kit, {"melee": "sword-axe", "ranged": "vengeful-scripture", "gear": ["combat-helmet"]}, 40, {}


def _tome():
    rest = K.UP(**K.UREST)
    lift = K.UP(lean=2, head=-6, fh=10, fk=8, bh=-12, bk=8, grip="far", bs=60, be=30, wa=80, fs=20, fe=40)
    hold = K.UP(lean=0, head=-8, fh=12, fk=8, bh=-14, bk=8, grip="far", bs=84, be=6, wa=90, fs=30, fe=50)
    fire = dict(hold, lean=-3, muzzle=1, x=39)
    return [(rest, []), (lift, []), (hold, []), (hold, []), (fire, []), (fire, []), (lift, []), (rest, [])]


# ---------------------------------------------------------------- Sin Eater
def sin_eater():
    K.LEGS = "upright"
    T.BW, T.BD, T.LW = 2.5, 2.1, 1.9
    K.LIMB.update(head=5.6, neck=18.5, thigh=10, shin=10)
    FAT, FAT_HI, FAT_SH = (150, 112, 108, 255), (190, 152, 140, 255), (92, 62, 62, 255)
    APRON, APRON_HI = (70, 46, 34, 255), (100, 68, 48, 255)
    BLOODC = G.BLOOD

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        D0, D1, W0, W1 = 3.8 * bd, 3.6 * bd, 5.6 * bw, 5.4 * bw
        T.poly(d, g, [B(D0, -2, W0), B(-D0, -2, W0), B(-D1, 17, W1), B(D1, 17, W1)], FAT)
        T.poly(d, g, [B(D0, -2, -W0), B(D0, -2, W0), B(D1, 17, W1), B(D1, 17, -W1)], FAT_SH)
        belly = g.s(B(D0 + 2.6, 6, 0))
        R.disc(d, belly, 7.2 * bw / 2.5 * 1.6, FAT)                            # huge belly
        d.arc([belly[0] - 11, belly[1] - 11, belly[0] + 11, belly[1] + 11], 190, 290, fill=FAT_HI)
        maw = p.get("maw", 0.25)
        top, bot = g.s(B(D0 + 5.6, 12, 0)), g.s(B(D0 + 5.6, 1.0 - 3 * maw, 0))
        w = 2.2 + 4.2 * maw
        d.polygon([top, (top[0] + w, (top[1] + bot[1]) / 2), bot, (top[0] - w, (top[1] + bot[1]) / 2)], fill=(30, 6, 10, 255))   # belly mouth
        for k in range(4):
            y = top[1] + (bot[1] - top[1]) * (k + 0.5) / 4
            d.point((top[0] - w * 0.6, y), fill=BONE)
            d.point((top[0] + w * 0.6, y), fill=BONE)
        T.line(d, g, [B(D1 + 0.3, 16, -W1 * 0.6), B(D1 + 0.3, 16, W1 * 0.6)], (110, 70, 66, 255))
        T.poly(d, g, ring(g, B(0, 17.6, 0), 3.6 * bd, 4.6 * bw), FAT)

    def apron(d, g, p):
        B = g.body
        f0 = 3.9 * T.BD + 3.0
        sway = (p["fh"] + p["bh"]) * 0.05
        T.poly(d, g, [B(f0, 0, -4 * T.BW), B(f0, 0, 4 * T.BW), B(f0 + sway, -10, 3.6 * T.BW), B(f0 + sway, -10, -3.6 * T.BW)], APRON)
        T.line(d, g, [B(f0, 0, 4 * T.BW), B(f0 + sway, -10, 3.6 * T.BW)], APRON_HI)
        for z, u in ((-3, -4), (2, -7), (4, -2)):
            d.point(g.s(B(f0 + 0.2, u, z)), fill=BLOODC)
        hook = B(f0, -1, -4.4 * T.BW)
        T.seg(d, g, hook, T.v3add(hook, (0.4, -4, 0)), 1.0, IRON_HI)          # meat hook at the hip

    def head(d, g, p):
        c = g.s(g.J["head"])
        hp = g.head_pt
        R.disc(d, c, 4.0, FAT)
        d.arc([c[0] - 4, c[1] - 4, c[0] + 4, c[1] + 4], 190, 290, fill=FAT_HI)
        for z in (-1.3, 1.3):
            d.point(g.s(hp(3.8, 0.6, z)), fill=(255, 210, 60, 255))
        T.line(d, g, [hp(3.6, -1.8, -1.6), hp(3.6, -1.8, 1.6)], (60, 20, 24, 255))
        T.poly(d, g, ring(g, T.v3add(g.J["neck"], (0, -1.5, 0)), 4.4, 5.6), FAT_SH)   # rolls of the neck

    def arm(d, g, s, near):
        J = g.J
        sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
        lw = T.LW
        T.limb(d, g, sh, el, 4.6 * lw, FAT if near else FAT_SH, FAT_HI if near else None)
        T.limb(d, g, el, hd, 4.0 * lw, FAT if near else FAT_SH, FAT_HI if near else None)
        R.disc(d, g.s(hd), 2.4 * lw, FAT_SH)
        if near:
            T.line(d, g, [el, hd], BLOODC)

    def leg(d, g, s, near):
        J = g.J
        hp, kn, an = J[s + "hp"], J[s + "kn"], J[s + "an"]
        lw = T.LW
        T.limb(d, g, hp, kn, 6.0 * lw, FAT if near else FAT_SH, FAT_HI if near else None)
        T.limb(d, g, kn, an, 5.0 * lw, FAT if near else FAT_SH, None)
        T.seg(d, g, T.v3add(an, (-2, 0.6, 0)), T.v3add(an, (4, 0.2, 0)), 3.6 * lw, (60, 40, 36, 255))

    T.wings, T.tail, T.torso, T.loincloth, T.head, T.arm, T.leg = K.NONE, K.NONE, torso, apron, head, arm, leg
    lib = dict(K.UPRIGHT, idle=lambda: [(dict(p, maw=0.2 + 0.15 * (i % 4 == 2)), fx) for i, (p, fx) in enumerate(K.up_idle(hunch=4))],
               move=lambda: K.up_move(lean=6, stride=12), devour=_devour)
    kit = ["tenderiser-maul", "combat-helmet"]
    rows = ["idle", "move", "charge", "fight2h", "devour", "hit", "down", "death"]
    return rows, lib, kit, {"melee": "tenderiser-maul", "ranged": None, "gear": ["combat-helmet"]}, 50, {"devour": {"devour": 5}}


def _devour():
    rest = K.UP(**K.UREST)
    reach = K.UP(lean=30, head=-10, fh=20, fk=24, bh=-16, bk=20, fs=20, fe=40, wa=50, bs=70, be=10, maw=0.4)
    grab = dict(reach, lean=36, bs=40, be=30, maw=0.7)
    lift = K.UP(lean=8, head=-14, fh=12, fk=14, bh=-14, bk=14, fs=20, fe=40, wa=50, bs=120, be=40, maw=1.0)
    stuff = K.UP(lean=14, head=-4, fh=12, fk=14, bh=-14, bk=14, fs=20, fe=40, wa=50, bs=70, be=90, maw=1.0)
    chew = dict(stuff, bs=40, be=60, maw=0.3)
    return [(rest, []), (reach, []), (grab, []), (lift, []), (stuff, [("blood", 0)]), (dict(stuff, maw=0.1), [("blood", 1)]),
            (dict(chew, maw=0.6), []), (chew, []), (rest, [])]


if __name__ == "__main__":
    rows, lib, kit, default, base, events = {"goetic-warlock": warlock, "scripture-guardian": guardian, "sin-eater": sin_eater}[WHICH]()
    # the renderer needs the pose on the rig for the claws' direction
    _solve = T.solve

    def solve_keep(p):
        g = _solve(p)
        g.p = p
        return g
    T.solve = solve_keep
    K.FPS.update(fight_claws=12, devour=9)
    body, atlas = K.build(WHICH, rows, lib, kit, default, base, events)
    print(WHICH, body.size, list(atlas["animations"]))
