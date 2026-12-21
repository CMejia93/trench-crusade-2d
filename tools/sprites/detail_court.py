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
