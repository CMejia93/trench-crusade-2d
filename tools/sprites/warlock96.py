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
SCALE = {"zoom": 1.08}   # APP-146: drawn bigger in its 128 px frame, as far as its attack rows stay inside it
