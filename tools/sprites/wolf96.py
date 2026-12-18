"""The War Wolf of the Heretic Legions at 96 px (APP-63 P3): a hulking construct of gunmetal plate and exposed barbed cable, on the Pit Locust's
four-legged rig (the same rig as the Lion of Jabir, jabir96.py), with a chainsaw where its jaw should be. Original design; no official art is copied.

It carries no items: the bare `fight` row stands for the Chainsaw Mouth and the Shredding Claws (SpriteRows falls back to it for every weapon).

Run from this folder: `python3 wolf96.py` bakes it into out96/ and writes out96/wolf-peek.png.
Then copy the PNG and JSON pair to app/src/main/assets/sprites/heretic-legions/."""
import math, sys
import kit as K
import praetor as R
import praetor34 as T
import antioch96 as A
import jabir96 as J

GUN, GUN_HI, GUN_SH = (92, 96, 106, 255), (158, 164, 176, 255), (52, 54, 62, 255)
BLADE = (190, 196, 204, 255)
BLOOD = (122, 18, 24, 255)
GLOW = (255, 90, 52, 255)

J.CONF["war-wolf"] = dict(name="War Wolf", base=50, bw=1.2, bd=1.55, lw=1.15, hide=(GUN, GUN_HI, GUN_SH), mane=(BLOOD, (176, 40, 44, 255), (70, 10, 14, 255)), d0=3.8, d1=5.0,
                          limb=dict(torso=19, neck=22, head=6.4, upper=9, fore=9, thigh=10, shin=10.5, foot=7.5), lean=76)
_head = J.head


def head(d, g, p):
    o = J._o()
    if o["name"] != "War Wolf":
        return _head(d, g, p)
    H, H_HI, H_SH = o["hide"]
    hp = g.head_pt
    c = g.s(g.J["head"])
    jaw = p.get("jaw", 0.2)
    tt = p.get("tail", 0) * 2 * math.pi
    for k in range(7):                                                                     # a ruff of barbed cable behind the skull
        a = math.pi * (0.2 + 1.3 * k / 6)
        T.seg(d, g, hp(-0.6, 0, -0.4), hp(-1.0 + math.cos(a) * 7.0, math.sin(a) * 6.6, 0.4), 2.0, J.SEAM if k % 2 else GUN_SH)
        d.point(g.s(hp(-1.0 + math.cos(a) * 7.4, math.sin(a) * 7.0, 0.4)), fill=BLADE)
    R.disc(d, c, 5.6, H)
    R.disc(d, g.s(hp(0.4, 0.4, 0.8)), 4.6, H)
    T.poly(d, g, [hp(1.6, 2.8, 2.4), hp(8.4, 1.0, 2.0), hp(8.6, -0.8, 2.0), hp(2.4, -1.6, 2.6)], H)                    # the long upper muzzle plate
    T.line(d, g, [hp(1.6, 2.8, 2.4), hp(8.4, 1.0, 2.0)], H_HI)
    # the chainsaw jaw: a bar hanging under the muzzle, a chain of teeth that crawls along it
    top, tip = hp(2.4, -1.8 - jaw * 2.4, 2.4), hp(10.6, -2.6 - jaw * 4.0, 2.2)
    T.seg(d, g, top, tip, 2.6, GUN_SH)
    n = 6
    for i in range(n):
        t = ((i + p.get("tail", 0) * 8) % n) / n
        pt = tuple(top[j] + (tip[j] - top[j]) * t for j in range(3))
        T.seg(d, g, pt, (pt[0] + g.up[0] * -1.6, pt[1] + g.up[1] * -1.6, pt[2]), 1.0, BLADE)
    R.disc(d, g.s(tip), 1.5, GUN_HI)
    R.disc(d, g.s(hp(2.8, 2.6, 2.6)), 1.4, GLOW)
    d.point(g.s(hp(3.2, 2.8, 2.8)), fill=(255, 236, 190, 255))
    for z in (-1, 1):                                                                      # swept-back blades for ears
        T.poly(d, g, [hp(-1.4, 4.6, z * 3.0), hp(-5.8, 9.4, z * 3.4), hp(-3.0, 4.4, z * 3.0)], BLADE if z > 0 else GUN_HI)


J.head = head

if __name__ == "__main__":
    ids = ["war-wolf"]
    A.LOOKS.update({"war-wolf": dict(name="War Wolf")})
    for uid_ in ids:
        J.bake(uid_)
    A.peek(ids, "wolf-peek.png")
