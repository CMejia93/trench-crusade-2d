"""Goetic Warlock at 96 px, redesigned: two huge iron-and-brass arms ending in great metal claws, and a Goetic Portal
teleport (a sigil opens, it sinks into shadow and re-forms). Body from mercs.py."""
import math
import kit as K
import mercs as MC
import praetor as R
import praetor34 as T

UID, NAME, BASE = "goetic-warlock", "Goetic Warlock", 40
ROWS_, LIB_, KIT_, DEF_, _, EV_ = MC.warlock()
K.LIMB.update(upper=12.5, fore=12.5)
CLAW, CLAW_HI = (88, 86, 98, 255), (190, 188, 200, 255)


def arm(d, g, s, near):
    J = g.J
    sh, el, hd = J[s + "sh"], J[s + "el"], J[s + "hand"]
    T.limb(d, g, sh, el, 6.4, MC.IRON if near else MC.IRON_SH, MC.IRON_HI if near else None)
    T.limb(d, g, el, hd, 6.0, MC.BRASS if near else MC.BRASS_SH, MC.BRASS_HI if near else None)
    for t in (0.3, 0.6):                                                     # iron bands round the forearm
        q = tuple(el[i] + (hd[i] - el[i]) * t for i in range(3))
        R.disc(d, g.s(q), 3.2, MC.IRON if near else MC.IRON_SH)
    R.disc(d, g.s(el), 3.4, MC.BRASS_SH)
    R.disc(d, g.s(sh), 5.0 if near else 4.2, MC.BRASS if near else MC.BRASS_SH)   # shoulder hub
    R.disc(d, g.s(sh), 1.6, MC.CORE)
    R.disc(d, g.s(hd), 3.6, MC.IRON_SH)                                       # great iron hand
    fwd = T.sag(g.p[s + "s"] + g.p[s + "e"])
    for k in range(4):                                                        # four long metal claws, curved
        off = (0, 0, (k - 1.5) * 3.6)
        mid = T.v3add(hd, off, T.v3mul(fwd, 7.5 - abs(k - 1.5)))
        tip = T.v3add(mid, T.v3mul(T.sag(g.p[s + "s"] + g.p[s + "e"] - 25), 7 - abs(k - 1.5) * 1.2))
        T.seg(d, g, T.v3add(hd, off), mid, 1.3, CLAW if near else MC.IRON)
        T.seg(d, g, mid, tip, 0.9, CLAW if near else MC.IRON)
        d.point(g.s(tip), fill=CLAW_HI if near else MC.IRON_HI)
        if near:
            d.point(g.s(mid), fill=CLAW_HI)


_solve = T.solve


def solve(p):
    g = _solve(p)
    g.p = p
    return g


T.solve = solve
T.arm = arm

# APP-146 look brief (Mercenaries p.13): a captured priest burned down to a still-living skeleton, sealed in an infernal suit of
# armour stamped with Goetic runes. The brass mask is gone: a skull looks out of the priest's cowl, a torn stole hangs on the plate.
BONE, BONE_HI, BONE_SH = (214, 204, 178, 255), (240, 232, 210, 255), (140, 128, 104, 255)
RUNE, RUNE_HI = (150, 50, 190, 255), (230, 150, 255, 255)
STOLE, STOLE_HI = (150, 30, 34, 255), (196, 60, 54, 255)
HOOD, HOOD_HI = (44, 30, 40, 255), (70, 50, 64, 255)


def head(d, g, p):
    c = g.s(g.J["head"])
    hp = g.head_pt
    T.poly(d, g, [hp(-4.6, 7, -4.6), hp(-4.6, 7, 4.6), hp(-6, -5, 5.2), hp(-6, -5, -5.2)], HOOD)          # the priest's cowl
    R.disc(d, c, 5.6, HOOD)
    d.arc([c[0] - 5.6, c[1] - 5.6, c[0] + 5.6, c[1] + 5.6], 190, 290, fill=HOOD_HI)
    T.poly(d, g, [hp(3.6, 3.6, -3.0), hp(3.6, 3.6, 3.0), hp(4.8, 0.0, 3.0), hp(4.4, -2.6, 2.0), hp(4.6, -5.0, 1.4), hp(4.6, -5.0, -1.4),
                  hp(4.4, -2.6, -2.0), hp(4.8, 0.0, -3.0)], BONE)                                          # the skull
    T.line(d, g, [hp(3.8, 3.6, 3.0), hp(4.9, 0.0, 3.0)], BONE_HI)
    for z in (-1.4, 1.4):                                                                                 # empty sockets, a rune-light in each
        R.disc(d, g.s(hp(5.0, 0.8, z)), 1.2, (18, 10, 18, 255))
        d.point(g.s(hp(5.1, 0.8, z)), fill=RUNE_HI if p.get("eye") else RUNE)
    d.polygon([g.s(hp(5.0, -0.6, -0.5)), g.s(hp(5.0, -0.6, 0.5)), g.s(hp(5.0, -1.8, 0))], fill=(30, 18, 18, 255))
    T.line(d, g, [hp(4.9, -3.4, -1.3), hp(4.9, -3.4, 1.3)], (40, 26, 22, 255))                          # clenched teeth
    for z in (-0.9, 0.0, 0.9):
        d.point(g.s(hp(4.9, -3.0, z)), fill=BONE_SH)


_torso = T.torso


def torso(d, g, p):
    _torso(d, g, p)
    B, bw, bd = g.body, T.BW, T.BD
    ff = lambda u: 2.4 * bd + 1.4 * bd * u / 17 + 0.4
    for u, z in ((15, 4.2), (5, 4.6), (14, -4.0), (4, -4.4)):                                             # Goetic runes stamped into the plate
        q = g.s(B(ff(u), u, z * bw / 1.35))
        d.line([(q[0] - 1.4, q[1] - 1.4), (q[0] + 1.4, q[1] + 1.4)], fill=RUNE)
        d.line([(q[0] - 1.4, q[1] + 1.4), (q[0], q[1] - 2.0)], fill=RUNE_HI)
    for zs in (-1, 1):                                                                                    # the torn stole of its old office
        z = zs * 1.9 * bw
        T.poly(d, g, [B(ff(17), 17.5, z - 0.9), B(ff(17), 17.5, z + 0.9), B(ff(1) + 0.3, -4 - (zs > 0) * 1.5, z + 1.0),
                      B(ff(1) + 0.3, -2.5, z), B(ff(1) + 0.3, -4.5, z - 1.0)], STOLE)
        T.line(d, g, [B(ff(17), 17.5, z + 0.9), B(ff(1) + 0.3, -4 - (zs > 0) * 1.5, z + 1.0)], STOLE_HI)
        q = g.s(B(ff(9), 9, z))
        d.line([(q[0], q[1] - 1.6), (q[0], q[1] + 1.6)], fill=(220, 200, 150, 255))                       # a cross, defaced
        d.line([(q[0] - 1, q[1] - 0.6), (q[0] + 1, q[1] - 0.2)], fill=(220, 200, 150, 255))


T.head, T.torso = head, torso


def teleport():
    rest = K.UP(**dict(K.UREST, lean=10))
    brace = K.UP(lean=16, head=-14, fh=10, fk=18, bh=-12, bk=18, fs=150, fe=20, wa=60, bs=140, be=20, eye=1)
    seq = [(dict(rest, sigil=0.0), []), (dict(brace, sigil=0.3), [("runes",)]), (dict(brace, sigil=0.7), [("runes",)])]
    for t in (0.2, 0.5, 0.8, 1.05):
        seq.append((dict(brace, sigil=1.0, shade=t), [("runes",)]))
    for t in (0.7, 0.35):
        seq.append((dict(brace, sigil=0.8, shade=t), [("runes",)]))
    return seq + [(dict(rest, sigil=0.3), []), (rest, [])]


LIB = dict(LIB_, teleport=teleport)
BASE_ROWS = ["idle", "move", "charge", "fight_claws", "cast", "teleport", "hit", "down", "death"]
WEAPONS = []
DEFAULT = {"melee": None, "ranged": None}
EVENTS = {"fight_claws": {"hit": 3}, "teleport": {"vanish": 6, "appear": 7}}
FPS = {"fight_claws": 12}
SCALE = {"zoom": 1.1}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it (tools/sprites/README.md)
