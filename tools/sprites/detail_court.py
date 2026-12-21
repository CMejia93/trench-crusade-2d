"""APP-146 P1: the Court's detail at 128 px (helpers and rules in detail.py)."""
import math, os
import kit as K
import praetor as R
import praetor32 as Q
import praetor34 as T
import praetor64 as M
from detail import sheet, over, near, px, ln, rim, at, bands, along, rivets

DARK = (20, 12, 14, 255)


def horn_rings(d, g, pts, col, w=2.4):
    """growth rings across a horn given as 3D points"""
    for a, b in zip(pts, pts[1:]):
        bands(d, g, a, b, (0.5,), w, col)


# ---------- Hell Knights ----------
@sheet("hell-knight-a", "hell-knight-b", "hell-knight-c")
def hell_knight():
    import hell_knight as HK
    v = os.environ.get("HK", "a")

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        for u, w in ((4, 3.9), (8, 4.9), (12, 6.0)):                         # side plates and their rivets
            ln(d, [g.s(B(-3.2 * bd, u, w * bw)), g.s(B(3.4 * bd, u, w * bw))], HK.IRON_SH)
            px(d, g.s(B(2.2 * bd, u + 1.4, w * bw)), HK.IRON_HI)

    def tabard(d, g, p):
        B, f0 = g.body, 3.9 * T.BD
        sway = (p["fh"] + p["bh"]) * 0.05
        for z in (-2.0, 1.9):                                                # folds
            ln(d, [g.s(B(f0, -1, z * T.BW)), g.s(B(f0 + sway, -10.5, z * 1.1 * T.BW))], HK.CLOTH_SH)
        ln(d, [g.s(B(f0 + sway, -12, 3.6 * T.BW)), g.s(B(f0 + sway, -10, 0)), g.s(B(f0 + sway, -12, -3.6 * T.BW))], HK.CLOTH_HI)
        px(d, g.s(B(f0, 1.4, 0.4)), HK.HORN, 2, 2)                           # belt buckle

    def arm(d, g, s):
        sh, el, hd = (g.J[s + k] for k in ("sh", "el", "hand"))
        lw, c = T.LW, g.s(sh)
        rim(d, c, 3.7 * lw, 0, 360, HK.IRON_SH)                              # the pauldron's raised rim
        rivets(d, c, 4.3 * lw, (40, 80, 120, 160), HK.IRON_HI)
        bands(d, g, el, hd, (0.3, 0.45), 3.4 * lw, HK.IRON_SH)               # gauntlet lames, a hot seam at the cuff
        bands(d, g, el, hd, (0.72,), 3.4 * lw, HK.SEAM)

    def leg(d, g, s):
        kn, an = g.J[s + "kn"], g.J[s + "an"]
        lw = T.LW
        rim(d, g.s(kn), 2.1 * lw, 180, 330, HK.IRON_HI)                      # knee cop
        along(d, g, kn, an, 0.6 * lw, 0.3, 0.85, HK.IRON_HI)                 # greave ridge
        bands(d, g, kn, an, (0.9,), 3.2 * lw, HK.IRON_SH)

    def head(d, g, p):
        hp = lambda f, u, z: g.head_pt(f * HK.HS, u * HK.HS, z * HK.HS)
        if v == "a":
            path = [hp(0.0, 3.0, 3.6), hp(-0.6, 4.6, 7.0), hp(-1.0, 7.4, 9.6), hp(-0.4, 11.0, 10.4), hp(0.8, 13.6, 9.0)]
            horn_rings(d, g, path, HK.HORN_SH)
            for u in (-1.6, -3.0):                                           # breaths
                px(d, g.s(hp(5.5, u, 2.0)), DARK)
                px(d, g.s(hp(5.5, u, -1.6)), DARK)
        elif v == "b":
            for z in (-1.5, 1.5):                                            # eyes burning in the visor
                px(d, g.s(hp(5.5, 1.0, z)), HK.SEAM_HI)
            ln(d, [g.s(hp(5.7, -2.5, -1.8)), g.s(hp(5.7, -2.5, 1.8))], DARK)
            for z in (-1.3, 0.3):
                px(d, g.s(hp(5.7, -3.3, z)), (240, 232, 210, 255))
        else:
            crest = [hp(0.0, 5.0, 0), hp(-2.0, 9.0, 0), hp(-5.0, 12.0, 0), hp(-9.0, 13.0, 0)]
            horn_rings(d, g, crest, HK.HORN_SH, 2.6)
            for z in (-1.0, 1.0):
                px(d, g.s(hp(5.2, 0.4, z)), HK.SEAM_HI)
            px(d, g.s(hp(5.2, -1.8, 0.4)), DARK)

    over("torso", torso); over("loincloth", tabard); over("arm", near(arm)); over("leg", near(leg)); over("head", head)


# ---------- Praetor ----------
@sheet("praetor")
def praetor():
    def torso(d, g, p):
        B, bw = g.body, T.BW
        for u in (4, 11, 14):                                                # side plates
            w = 4.6 + u * 0.12
            ln(d, [g.s(B(-2.6 * T.BD, u, w * bw)), g.s(B(2.8 * T.BD, u, w * bw))], T.IRON_HI if u == 14 else T.IRON_SH)
        for u, z in ((15.4, -4.2), (15.4, 4.2), (4.0, 3.6)):
            px(d, g.s(B(M.ff(u, 0.4), u, z * bw)), T.BRZ_HI)

    def arm(d, g, s):
        sh, el, hd = (g.J[s + k] for k in ("sh", "el", "hand"))
        lw, c = T.LW, g.s(sh)
        rim(d, c, 2.9 * lw, 30, 170, T.BRZ)
        rivets(d, c, 3.5 * lw, (50, 100, 150), T.BRZ_HI)
        bands(d, g, el, hd, (0.25, 0.5), 3.0 * lw, T.IRON_HI)

    def leg(d, g, s):
        kn, hk = g.J[s + "kn"], g.J[s + "hk"]
        bands(d, g, kn, hk, (0.35, 0.6), 3.6 * T.LW, T.IRON_SH)              # greave lames
        bands(d, g, kn, hk, (0.85,), 3.4 * T.LW, T.BRZ)

    def head(d, g, p):
        for z in (-1.6, 1.6):
            px(d, g.s(g.head_pt(4.7, 1.2, z)), (255, 120, 60, 255), 1, 1)
        horn_rings(d, g, [g.head_pt(f, u, z) for f, u, z in T.HORN_PATH[:4]], T.HORN_FAR)

    over("torso", torso); over("arm", near(arm)); over("leg", near(leg)); over("head", head)


# ---------- Yoke Fiends ----------
@sheet("wretched")
def wretched():
    import wretched as W

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        for t, u in ((0.45, 7.5), (0.6, 10), (0.75, 12.5)):                  # ribs round the flank
            w = 3.8 * bw + (1.6 * bw) * u / 17 + 0.2
            ln(d, [g.s(B(-1.6 * bd, u, w)), g.s(B(2.6 * bd, u - 0.8, w))], W.SKIN_SH)
        ln(d, [g.s(B(-2.0 * bd, 5.5, 4.4 * bw)), g.s(B(1.0 * bd, 8.8, 4.7 * bw))], W.SCAR)   # a lash mark

    def rags(d, g, p):
        B, f0 = g.body, 2.9 * T.BD
        sway = (p["fh"] + p["bh"]) * 0.05
        ln(d, [g.s(B(f0, 0.5, 1.4 * T.BW)), g.s(B(f0 + sway, -5.5, 1.8 * T.BW))], (56, 44, 32, 255))
        ln(d, [g.s(B(f0, 0.5, -1.6 * T.BW)), g.s(B(f0 + sway, -5, -1.8 * T.BW))], (56, 44, 32, 255))
        px(d, g.s(B(f0 + sway, -3.4, 0.1)), W.RAG_HI, 2, 2)                  # a patch

    def head(d, g, p):
        hp = g.head_pt
        for z in (-1.6, 1.6):                                                # a glint in each sunken eye
            px(d, g.s(hp(4.8, 0.9, z)), (206, 196, 170, 255))
        ln(d, [g.s(hp(4.9, 0.2, 0.1)), g.s(hp(5.2, -1.2, 0.1))], W.SKIN_SH)  # nose
        px(d, g.s(hp(0.4, 0.2, 4.8)), W.SKIN_SH, 1, 2)                       # ear
        n = g.J["neck"]
        for a in (20, 70, 120):                                              # collar rivets
            r = math.radians(a)
            px(d, g.s(T.v3add(n, (math.cos(r) * 3.6, -0.9, math.sin(r) * 4.0))), W.IRON_HI)

    def arm(d, g, s):
        sh, el, hd = (g.J[s + k] for k in ("sh", "el", "hand"))
        bands(d, g, sh, el, (0.92,), 2.2, W.SKIN_SH)                         # elbow
        bands(d, g, el, hd, (0.72,), 2.8, W.IRON)                            # the manacle, closed round the wrist
        bands(d, g, el, hd, (0.62,), 2.6, W.IRON_HI)

    over("torso", torso); over("loincloth", rags); over("head", head); over("arm", near(arm))


# ---------- Hunter of the Left-Hand Path ----------
@sheet("hunter-left-hand-path")
def hunter():
    import hunter as H

    def cloak(d, g, p, fi, side):
        if side > 0:
            return
        B = g.body
        sway = (R.rnd(fi, 41) - 0.5) * 2 + p["lean"] * 0.12
        for k, (u, z) in enumerate(((13, 5.2), (10, 6.4), (6, 5.6), (3, 6.8), (-1, 6.0), (-4, 7.2))):   # tufts of fur
            q = g.s(B(-4.2 - sway * (14 - u) / 23, u, z * T.BW))
            ln(d, [q, (q[0] - 1.0, q[1] + 2.0)], H.FUR if k % 2 else H.FUR_HI)

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        for z in (-0.7, -0.2, 0.35, 0.8):                                    # the mantle's fringe
            q = g.s(B(3.6 * bd + 0.6, 13.4, 5.6 * bw * z))
            ln(d, [q, (q[0] - 0.3, q[1] + 1.8)], H.FUR_HI)
        ln(d, [g.s(B(-2.0 * bd, 7, 4.4 * bw)), g.s(B(2.6 * bd, 6, 4.4 * bw))], H.SKIN_SH)
        px(d, g.s(B(3.4 * bd, 8.5, 0.6)), H.BONE)                            # the baldric's bone toggle

    def head(d, g, p):
        hp = g.head_pt
        for z in (-1.5, 1.5):
            px(d, g.s(hp(5.5, 0.9, z)), H.EYE)
        ln(d, [g.s(hp(6.2, -0.4, 0.4)), g.s(hp(7.4, -2.8, 0.3))], H.BONE_SH)  # the muzzle's seam
        px(d, g.s(hp(6.8, -3.4, 1.0)), DARK)

    def arm(d, g, s):
        if s != "f":
            return
        el, hd = g.J["fel"], g.J["fhand"]
        bands(d, g, el, hd, (0.25, 0.5, 0.75), 2.8, H.FUR_HI)                # bracer lacing

    over("wings", cloak); over("torso", torso); over("head", head); over("arm", near(arm))


# ---------- Pit Locust ----------
@sheet("goetic-warlock")
def goetic_warlock():
    import mercs as MC

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        for u in (4, 9, 14):
            w = (2.8 + 3.0 * u / 17) * bw + 0.2
            ln(d, [g.s(B(-2.2 * bd, u, w)), g.s(B(2.6 * bd, u, w))], MC.IRON_SH if u != 14 else MC.BRASS)
            px(d, g.s(B(1.4 * bd, u + 1.6, w)), MC.IRON_HI)

    def head(d, g, p):
        hp = g.head_pt
        lit = MC.CORE_HI
        for z, u in ((-1.4, 0.6), (1.4, 0.6), (0, 2.2)):                     # three lit eye holes, each with a dark socket below
            q = g.s(hp(5.0, u, z))
            px(d, q, lit)
        ln(d, [g.s(hp(5.0, -2.2, -1.4)), g.s(hp(5.0, -2.2, 1.4))], DARK)
        for z in (-2.3, 2.3):
            px(d, g.s(hp(4.9, -3.2, z)), MC.BRASS_HI)
        ln(d, [g.s(hp(-1.0, 5.0, 2.4)), g.s(hp(-3.6, 1.0, 4.6)), g.s(hp(-4.6, -3.6, 5.0))], (70, 50, 64, 255))   # the hood's fold

    def arm(d, g, s):
        sh, el, hd = (g.J[s + k] for k in ("sh", "el", "hand"))
        c = g.s(sh)
        rim(d, c, 4.0, 0, 360, MC.BRASS_SH)                                  # the hub: a turned rim and its bolts
        rivets(d, c, 4.5, range(20, 380, 60), MC.BRASS_HI)
        px(d, c, MC.CORE_HI)
        bands(d, g, sh, el, (0.55, 0.8), 5.4, MC.IRON_SH)
        bands(d, g, el, hd, (0.2, 0.45, 0.75), 5.2, MC.BRASS_SH)
        along(d, g, el, hd, 1.6, 0.1, 0.9, MC.BRASS_HI)                      # a piston rod

    def leg(d, g, s):
        kn, an = g.J[s + "kn"], g.J[s + "an"]
        bands(d, g, kn, an, (0.3, 0.6, 0.85), 2.6, MC.BRASS_SH)
        px(d, g.s(kn), MC.BRASS_HI)

    over("torso", torso); over("head", head); over("arm", near(arm)); over("leg", near(leg))


# ---------- Scripture Guardian ----------
@sheet("sin-eater")
def sin_eater():
    import sin96 as U

    def torso(d, g, p):
        B, bd = g.body, T.BD
        c = g.s(B(3.8 * bd + 2.6, 6, 0))
        rim(d, c, 9.0, 60, 300, U.IRON_SH)                                   # a second plate seam inside the belly's rim
        rivets(d, c, 10.2, range(80, 300, 24), U.IRON_HI)
        for a, r in ((150, 7.4), (200, 7.8), (110, 7.2)):                    # rust running from the rivets
            q = (c[0] + math.cos(math.radians(a)) * r, c[1] + math.sin(math.radians(a)) * r)
            ln(d, [q, (q[0], q[1] + 2.0)], U.RUST)

    def apron(d, g, p):
        B, f0 = g.body, 3.9 * T.BD + 3.2
        for z in (-3.0, 0.0, 3.0):
            for dz in (-1.6, 1.6):
                px(d, g.s(B(f0, -2.4, z * T.BW + dz)), U.IRON_HI)

    def head(d, g, p):
        hp = g.head_pt
        for z in (-2.0, -0.7, 0.7, 2.0):                                     # visor bars lit on one edge
            ln(d, [g.s(hp(4.9, 2.2, z)), g.s(hp(4.9, -3.2, z))], DARK)
        for z in (-1.3, 1.3):
            px(d, g.s(hp(5.0, 0.6, z)), (255, 214, 70, 255), 1, 1)
        for z in (-3.0, -1.0, 1.0, 3.0):
            px(d, g.s(hp(4.6, 4.6, z)), U.IRON_HI)

    def arm(d, g, s):
        sh, el, hd = (g.J[s + k] for k in ("sh", "el", "hand"))
        c, lw = g.s(sh), T.LW
        r = 3.2 * lw
        rim(d, c, r, 0, 360, U.IRON_MID)                                     # the pauldron's rim, its rivets and a dent
        rivets(d, c, r * 1.12, range(15, 375, 45), U.IRON_HI)
        ln(d, [(c[0] - 1.6, c[1] + 0.8), (c[0] + 0.6, c[1] - 1.0)], U.IRON_SH)
        bands(d, g, el, hd, (0.35, 0.6), 3.4 * lw, U.IRON_SH)

    def leg(d, g, s):
        kn, an = g.J[s + "kn"], g.J[s + "an"]
        bands(d, g, kn, an, (0.4, 0.7), 4.0 * T.LW, U.IRON_SH)
        rivets(d, g.s(kn), 1.6 * T.LW, (200, 340), U.IRON_HI)

    over("torso", torso); over("loincloth", apron); over("head", head); over("arm", near(arm)); over("leg", near(leg))


# ---------- Sorcerer ----------
@sheet("sorcerer")
def sorcerer():
    import sorcerer as S
    import sorc96 as U

    def wings(d, g, p, fi, side):
        if side < 0:
            return
        e = math.radians(18 + 64 * p.get("wing", 0.6))                       # shafts of light along the leading edge
        A = T.norm((-0.35, math.sin(e), math.cos(e)))
        root = g.body(-3.4 * T.BD, 15, 2.6 * T.BW)
        for t in (5, 9, 13):
            q = g.s(T.v3add(root, T.v3mul(A, t)))
            ln(d, [q, (q[0] - 0.6, q[1] + 2.6)], S.FEATHER_HI)

    def torso(d, g, p):
        B, bw, bd = g.body, T.BW, T.BD
        hip = g.s(g.J["hip"])
        sway = (p["fh"] + p["bh"]) * 0.06 - p["lean"] * 0.08
        if p.get("lean", 0) < 45:
            ground = min(R.GROUND - 1.5, hip[1] + 22)
            for t in (0.2, 0.36, 0.72, 0.86):                                # the robe's folds
                x1 = hip[0] - 12 * bw + 24 * bw * t + sway * 4
                ln(d, [(hip[0] + (x1 - hip[0]) * 0.45, hip[1] + 4), (x1, ground - 3)], S.ROBE_HI if t in (0.36, 0.86) else S.ROBE_SH)
            for k in range(8):                                               # stitches above the hem
                x = hip[0] - 10.5 * bw + 3 * bw * k + sway * 4
                px(d, (x, ground - 3.4 - abs(k / 7 - 0.5) * 3), S.TRIM)
        for u in (7, 10, 13):                                                # script on the stole
            px(d, g.s(B(3.6 * bd, u, 1.0)), (255, 170, 80, 255))

    def head(d, g, p):
        hp = g.head_pt
        horn = [hp(0.0, 3.2, 3.2), hp(-1.2, 6.0, 5.8), hp(-2.6, 8.6, 6.6), hp(-3.2, 11.4, 5.6), hp(-2.6, 13.4, 3.8)]
        horn_rings(d, g, horn, U.BONE_SH)
        for z in (-1.7, 1.7):
            px(d, g.s(hp(4.8, 1.0, z)), (255, 150, 60, 255))
        for z in (-1.4, 0.0, 1.4):                                           # gaps between the teeth
            px(d, g.s(hp(4.2, -4.6, z)), DARK, 1, 2)
        ln(d, [g.s(hp(3.0, 4.4, 1.8)), g.s(hp(4.2, 3.0, 2.4))], U.BONE_SH)   # a crack in the skull

    over("wings", wings); over("torso", torso); over("head", head)


# ---------- Desecrated Saint ----------
