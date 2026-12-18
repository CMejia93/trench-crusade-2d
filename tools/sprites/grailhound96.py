"""The Grail Hound of the Black Grail at 96 px (APP-63 P7): a starved, flayed hound with bone spurs and a gaping, jointed jaw, on the Pit Locust's
four-legged rig (the same rig as the Lion of Jabir and the War Wolf, jabir96.py). Original design; no official art is copied.

It carries no items: the bare `fight` row stands for its teeth (SpriteRows falls back to it for every weapon).

Run from this folder: `python3 grailhound96.py` bakes it into out96/ and writes out96/grailhound-peek.png.
Then copy the PNG and JSON pair to app/src/main/assets/sprites/black-grail/."""
import math, sys
import kit as K
import praetor as R
import praetor34 as T
import antioch96 as A
import jabir96 as J

FL, FL_HI, FL_SH = (156, 112, 104, 255), (206, 156, 140, 255), (96, 58, 58, 255)
RIB = (214, 206, 176, 255)
SORE = (176, 70, 60, 255)
GLOW = (120, 214, 120, 255)

J.CONF["grail-hound"] = dict(name="Grail Hound", base=60, bw=1.3, bd=1.6, lw=1.2, hide=(FL, FL_HI, FL_SH), mane=(RIB, (240, 234, 206, 255), (150, 142, 116, 255)), d0=3.8, d1=5.0,
                             limb=dict(torso=19, neck=22, head=6.4, upper=9, fore=9, thigh=10, shin=10.5, foot=7.5), lean=76)
_head = J.head


def head(d, g, p):
    o = J._o()
    if o["name"] != "Grail Hound":
        return _head(d, g, p)
    H, H_HI, H_SH = o["hide"]
    hp = g.head_pt
    c = g.s(g.J["head"])
    jaw = p.get("jaw", 0.2) + 0.5
    for k in range(6):                                                                     # a ridge of bone spurs down the neck
        a = math.pi * (0.25 + 1.1 * k / 5)
        T.seg(d, g, hp(-0.6, 0, -0.4), hp(-1.0 + math.cos(a) * 6.6, math.sin(a) * 6.4, 0.4), 1.6, RIB if k % 2 else FL_SH)
    R.disc(d, c, 5.4, H)
    R.disc(d, g.s(hp(0.4, 0.4, 0.8)), 4.4, H)
    T.poly(d, g, [hp(1.6, 2.8, 2.4), hp(8.8, 1.4, 2.0), hp(8.8, -0.4, 2.0), hp(2.4, -1.4, 2.6)], H)                    # the upper muzzle, skin drawn tight
    T.line(d, g, [hp(1.6, 2.8, 2.4), hp(8.8, 1.4, 2.0)], H_HI)
    T.poly(d, g, [hp(2.6, -2.0 - jaw * 2.4, 2.4), hp(9.6, -3.0 - jaw * 4.4, 2.0), hp(9.4, -4.8 - jaw * 4.4, 2.0), hp(2.2, -4.2 - jaw * 2.4, 2.6)], FL_SH)   # the hanging lower jaw
    for k in range(4):
        d.point(g.s(hp(4 + k * 1.6, -1.6 - jaw * 1.6, 2.6)), fill=RIB)
        d.point(g.s(hp(4.4 + k * 1.6, -2.4 - jaw * 2.6, 2.6)), fill=RIB)
    R.disc(d, g.s(hp(3.0, 2.4, 2.8)), 1.3, GLOW)
    d.point(g.s(hp(3.4, 2.6, 3.0)), fill=(236, 255, 220, 255))
    R.disc(d, g.s(hp(0.2, 4.2, 3.2)), 1.2, SORE)
    R.disc(d, g.s(hp(-1.4, 2.0, 3.6)), 1.0, SORE)


J.head = head

if __name__ == "__main__":
    A.LOOKS.update({"grail-hound": dict(name="Grail Hound")})
    J.bake("grail-hound")
    A.peek(["grail-hound"], "grailhound-peek.png")
