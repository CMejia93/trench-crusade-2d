"""APP-146: the Sultanate's figures, drawn in parts from units/sultanate.json. Original designs: no book picture is copied or traced.

`python sultanate.py design janissary [folder]` makes the approval picture of a unit's design."""
import math
from paint import Mat, Pen, bone
from weapons import BRASS, IRON, STEEL, WOOD

RED = Mat((166, 42, 40), (104, 24, 38), (208, 74, 54))
PLATE = Mat((82, 86, 104), (46, 48, 66), (126, 132, 148), (196, 202, 208))
MAIL = Mat((92, 96, 110), (56, 58, 74), (92, 96, 110))
RING = (148, 154, 164)
BOOT = Mat((104, 66, 44), (62, 38, 34), (146, 98, 64))
BELT = Mat((78, 52, 42), (48, 32, 32), (118, 82, 58))
CLOTH = Mat((54, 48, 62), (34, 30, 44), (78, 70, 84))
GLOVE = Mat((84, 60, 50), (50, 36, 38), (124, 92, 70))
FUR = Mat((204, 156, 84), (150, 100, 58), (234, 196, 122))
SPOT = (74, 44, 34)
LINING = Mat((50, 44, 54), (34, 30, 40), (66, 58, 68))
PLUME = Mat((172, 172, 168), (112, 112, 122), (220, 220, 210))
GEM, GEM_HI = (44, 160, 128), (150, 232, 196)
DARK = (26, 18, 26)


def mail(pen, pts, step=2.3):
    """rows of rings on a dark ground"""
    s = pen.fill(pts, MAIL, shade=2, light=0)
    x0, x1 = min(p[0] for p in pts), max(p[0] for p in pts)
    y0, y1 = min(p[1] for p in pts), max(p[1] for p in pts)
    ring = pen.col(Mat(RING)).base
    y, k = y0, 0
    while y < y1:
        x = x0 + (step / 2 if k % 2 else 0)
        while x < x1:
            pen.dot((x, y), 0.62, ring, on=s)
            x += step
        y, k = y + step * 0.75, k + 1
    return s


def spots(pen, s, pts):
    for x, y, r in pts:
        pen.dot((x, y), r, SPOT, on=s)


def lerp(a, b, t):
    return a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t


class Janissary:
    """tall red cap and feather, brass war mask, steel and mail, red split coat, leopard skin cloak"""
    bare = False                     # True: without the feather, to measure the body
    build = dict(sh_n=-11, sh_f=10, thigh=22, shin=21.5, height=48)

    # ---------- behind ----------
    def back(self, p, J, pose):
        lean = J["a_chest"]
        if lean > 60:                                                  # fallen on his face: the cloak lies on his back (front)
            return
        k = min(1.0, max(0.0, (lean - 35) / 30))
        a = math.radians(lean)
        dx, dy = (1 - k) * (-0.12 - max(0, lean) * 0.012 - 0.004 * pose["fn"][0]) - k * math.sin(a), -(1 - k) - k * math.cos(a)
        d = math.hypot(dx, dy)
        dx, dy = dx / d, dy / d
        chest, w = Pen(p, J["neck"], -lean), Pen(p)
        n, f = chest.world((-10, -3)), chest.world((9, -3))
        def hang(o, down, side):                                      # a point of the cloth, never under the ground
            x, h = o[0] + dx * down - dy * side, o[1] + dy * down + dx * side
            return x, max(3.0, h)
        long = 50 if k < 0.5 else 44
        s = w.fill([n, hang(n, 16, -4), hang(n, 34, -7), hang(n, long - 1, -9), hang(n, long + 2, -2), hang(n, long - 2, 5), hang(n, long + 1, 12), hang(n, long - 3, 19), hang(f, 34, 3), hang(f, 14, 2), f], LINING, shade=3, light=0)
        for t in (3, 10, 16):
            w.stroke([hang(n, 24, t - 2), hang(n, 38, t - 1), hang(n, long, t)], LINING.shade, 1.4, on=s)
        e = w.area([hang(n, 6, -6), hang(n, 20, -9), hang(n, 40, -12), hang(n, long + 5, -11), hang(n, long + 5, 24), hang(n, long - 5, 20), hang(n, long - 3, 12), hang(n, long - 6, 5), hang(n, long - 3, -2), hang(n, 32, -4), hang(n, 16, -1)], FUR.base, on=s)
        w.stroke([hang(n, long - 3, -2), hang(n, long - 6, 5), hang(n, long - 3, 12), hang(n, long - 6, 20)], FUR.shade, 1.3, on=e)
        for d1, s1 in ((12, -3), (19, -5), (26, -5), (33, -7), (40, -6), (long - 1, -6), (long - 1, 0), (long - 3, 7), (long - 1, 13), (long - 4, 18)):
            w.dot(hang(n, d1, s1), 1.05, SPOT, on=e)

    # ---------- legs ----------
    def leg(self, p, J, s, far):
        pen, n = bone(p, J, s + "_hip", s + "_knee", far)
        pen.fill([(-3, 0), (0, 5), (n * 0.55, 5), (n + 1, 4), (n + 2, 0), (n, -4.4), (n * 0.5, -5.4), (0, -5)], CLOTH, shade=2.4)
        pen, n = bone(p, J, s + "_knee", s + "_ank", far)
        b = pen.fill([(0.5, -4.4, 1), (6, -5), (12, -3.6), (n + 2, -3), (n + 2, 3), (12, 3.4), (5, 3.9), (-0.8, 4.4, 1)], BOOT, shade=2.2, light=1.3)
        c = pen.col(BOOT)
        pen.stroke([(9, -4), (10.4, 0), (9, 3.4)], c.shade, 1.1, on=b)
        pen.stroke([(14, -3), (15.2, 1), (14.4, 3)], c.shade, 1.1, on=b)
        pen.stroke([(0.8, -4.4), (3.4, 1), (0, 4.4)], pen.col(BRASS).base, 1.3, on=b)
        foot = Pen(p, J[s + "_ank"], J[s + "_a_foot"], far=far)
        f = foot.fill([(-3.6, 1.4), (-1, 3.2), (2.8, 2.6), (5.4, 0.8), (9, -0.7), (10.3, -2.4), (9.8, -4, 1), (-4, -4, 1), (-4.2, -1)], BOOT, shade=1.2, light=1.1)
        foot.stroke([(-4, -3.7), (10, -3.7)], foot.col(BELT).shade, 1.1, on=f)
        foot.stroke([(3.4, 2.2), (4.6, -1)], c.shade, 1.1, on=f)
        knee, _ = bone(p, J, s + "_knee", s + "_ank", far)
        knee.fill([(-2.6, -4.8, 1), (-2.2, 4.8, 1), (0.6, 4.6, 1), (0.6, -4.6, 1)], RED, shade=1, light=0.9)
        if not far:
            knee.stroke([(-0.6, -4.6), (3.4, -6.6)], RED.base, 1.6)
            knee.stroke([(-0.6, -4.6), (4.2, -4.8)], RED.shade, 1.4)

    def far_leg(self, p, J, pose): self.leg(p, J, "f", True)
    def near_leg(self, p, J, pose): self.leg(p, J, "n", False)

    def skirt(self, p, J, s, far):
        """one half of the split coat, hanging on its thigh"""
        hip, knee, ank = J[s + "_hip"], J[s + "_knee"], J[s + "_ank"]
        n = math.hypot(knee[0] - hip[0], knee[1] - hip[1])
        ux, uy = (knee[0] - hip[0]) / n, (knee[1] - hip[1]) / n
        fall = abs(ux) * 4.5                                           # cloth over a raised thigh hangs down from it

        def on(t, side):
            x, h = hip[0] + ux * n * t - uy * side, hip[1] + uy * n * t + ux * side
            return x, max(3.0, h - (fall if side < 0 else 0))
        w, pel = Pen(p, far=far), Pen(p, J["pelvis"], -J["a_torso"])
        x0, x1 = (-9, 1.5) if s == "n" else (0.5, 9)
        top = [pel.world((x0, 3)), pel.world((x1, 3))]
        fr, bk = (6.6, -8.4) if s == "n" else (6.6, -5.6)
        pts = [top[0] + (1,), top[1] + (1,), on(0.45, fr - 1.6), on(0.84, fr) + (() if far else (1,)), on(0.93, fr * 0.35), on(0.86, bk * 0.3), on(0.94, bk * 0.7), on(0.84, bk) + (1,), on(0.45, bk * 0.86)]
        k = w.fill(pts, RED, shade=2.6, light=1.5)
        c = w.col(RED)
        for t0, side, t1, s1 in ((0.25, bk * 0.35, 1.1, bk * 0.36), (0.1, fr * 0.15, 1.1, fr * 0.2)):
            w.area([on(t0, side), on(0.7, side + 0.4), on(t1, s1 + 1.3) + (1,), on(t1, s1 - 0.9) + (1,), on(0.7, side - 0.6)], c.shade, on=k)
        w.stroke([on(0.35, fr * 0.55), on(0.82, fr * 0.62)], c.light, 1.1, on=k)
        g = w.col(BRASS)
        w.stroke([on(0.84, bk), on(0.94, bk * 0.7), on(0.86, bk * 0.3), on(0.93, fr * 0.35), on(0.84, fr)], g.base, 1.7, on=k)
        w.stroke([on(0.84, fr), on(0.45, fr - 1.6), top[1]], g.base, 1.5, on=k)
        w.stroke([on(0.94, bk * 0.7), on(0.86, bk * 0.3)], g.light, 1, on=k)

    # ---------- body ----------
    def torso(self, p, J, pose):
        self.skirt(p, J, "f", True)
        self.skirt(p, J, "n", False)
        pel, ch = Pen(p, J["pelvis"], -J["a_torso"]), Pen(p, J["waist"], -J["a_chest"])
        mail(pel, [(-8.6, 6, 1), (8.6, 6, 1), (9, -1), (6.4, -3.4, 1), (2.4, -0.6), (-1, -3.6, 1), (-5.4, -1.2), (-9.4, -4, 1)])
        c = ch.fill([(-11, 10), (-7, 14.6), (-1, 16), (5, 15.4), (10, 11.6), (9.4, 5), (8, -2, 1), (-8, -2, 1), (-9.6, 4)], PLATE, shade=3.2, light=1.7)
        for y in (2.2, 5.6):                                           # the lower plates overlap like a carapace
            ch.stroke([(-10, y - 0.6), (0, y - 1.6), (9.6, y)], PLATE.line, 1.1, on=c)
            ch.stroke([(-9, y - 1.8), (0, y - 2.7), (5, y - 2)], PLATE.light, 1.05, on=c)
        ch.stroke([(2.8, 15), (3.8, 10.5), (3.2, 6.4)], PLATE.shade, 1.2, on=c)
        ch.area([(-7.5, 11.6), (-4.4, 13), (-4.6, 9.4), (-7.6, 7.8)], PLATE.spec, on=c)
        ch.stroke([(-9, 7.4), (0, 6.4), (9.6, 7.8)], BRASS.base, 1.2, on=c)
        if pose["torso"] == "bent":                                    # folded forward: the plates close up over the belly
            ch.area([(1, 6.4), (9.6, 7), (9.4, 0), (4, -2), (2.4, 2)], PLATE.shade, on=c)
            for y in (0.4, 2.6, 4.8):
                ch.stroke([(1.6, y + 0.8), (9.6, y + 0.2)], PLATE.line, 1.05, on=c)
        # bandolier, from the far shoulder to the near hip
        b = ch.fill([(5, 14.6, 1), (8.4, 12.6, 1), (-5, -2, 1), (-9, -2, 1)], BELT, shade=0.9, light=0.8)
        for t in (0.24, 0.42, 0.6, 0.78):
            x, y = lerp((6.7, 13.6), (-7, -2), t)
            ch.stroke([(x - 1, y + 1.1), (x + 1, y - 1.1)], BRASS.light if t in (0.24, 0.6) else BRASS.base, 1.3, on=b)
        # gorget
        for y, m in ((13.4, BRASS), (15.4, BRASS)):
            ch.fill([(-4.6, y), (2.4, y - 1.7), (7.4, y + 0.4), (6.6, y + 2.6), (2, y + 1.6), (-4, y + 2.6)], m, shade=0.9, light=0.8)
        # sash, belt, pouches and the pistol
        s = pel.fill([(-9, 10.6), (0, 9.4), (8.8, 10.8), (9, 6), (0, 4.8), (-9.2, 5.6)], RED, shade=1.5, light=1.2)
        pel.stroke([(-8, 8.6), (0, 7.2), (8, 8.8)], RED.shade, 1.1, on=s)
        l = pel.fill([(-9.8, 6.2, 1), (0, 4.8), (9.4, 6.4, 1), (9.4, 2.8, 1), (0, 1.2), (-9.8, 2.6, 1)], BELT, shade=1, light=0.9)
        pel.fill([(1.2, 5.8, 1), (5.4, 6.1, 1), (5.4, 1.2, 1), (1.2, 0.9, 1)], BRASS, shade=1, light=1)
        pel.dot((3.3, 3.5), 0.75, BRASS.line)
        for x in (-9.4, -5.4):
            q = pel.fill([(x, 3.4, 1), (x + 3.6, 3, 1), (x + 3.6, -1.8, 1), (x, -1.4, 1)], BELT, shade=1, light=0.9)
            pel.stroke([(x, 1.2), (x + 3.6, 0.9)], BELT.line, 1, on=q)
            pel.dot((x + 1.8, 0.4), 0.65, BRASS.light)
        pel.fill([(8.6, 0.6, 1), (10.4, 2, 1), (8.2, 6.6), (4.6, 9.6), (2.4, 9.8), (2.6, 7.4), (5.4, 6)], WOOD, shade=0.9, light=0.8)
        pel.fill([(4.2, 10.4), (1.6, 11), (0.8, 8.8), (2.8, 6.8), (4, 8)], BRASS, shade=0.8, light=0.9)

    def front(self, p, J, pose):
        self.pelt(p, J)
        if J["a_chest"] > 60:
            pen = Pen(p, J["waist"], -J["a_chest"])
            s = pen.fill([(-7, 15), (-11.5, 6), (-11, -10), (-9.6, -22), (-7, -34, 1), (-2, -31), (2, -35, 1), (3.4, -26), (1.4, -18), (4.6, -9), (3, 0), (5.4, 8), (0, 15)], FUR, shade=3, light=1.6)
            pen.stroke([(-5, 10), (-3, 0), (-5, -12), (-3, -24)], FUR.shade, 1.3, on=s)
            spots(pen, s, [(-8, 9, 1.2), (-3, 8, 1.1), (1.6, 9, 1.2), (-8.6, 1.5, 1.1), (0.6, 3, 1.1), (-7.4, -5, 1.2), (0.8, -4, 1.2), (-1.6, -9, 1), (-8, -12, 1.1), (1, -13, 1.1),
                           (-6, -18, 1.1), (-0.8, -20, 1.2), (-5.4, -26, 1.1), (0.8, -27, 1.1)])

    def pelt(self, p, J):
        """the leopard skin over the far shoulder, held by a clasp"""
        pen = Pen(p, J["f_sh"], -J["a_chest"])
        s = pen.fill([(-6.4, 5.4), (-2, 7.8), (3, 6.4), (6.4, 2), (6.8, -4, 1), (4.2, -3), (2.6, -6.4, 1), (0, -3.6), (-2.4, -5.4, 1), (-4, -1), (-7, 1.6)], FUR, shade=1.8, light=1.4)
        spots(pen, s, ((-3, 4.8, 1.05), (0.8, 5, 0.95), (3.8, 3, 1.1), (-0.4, 1.6, 1.15), (4.8, -1, 0.95), (2, -2, 1.05), (-3.6, 1, 0.9)))
        pen.dot((-6, 2.6), 1.9, BRASS, line=True)
        pen.dot((-6.1, 2.8), 0.75, GEM)

    # ---------- head ----------
    def head(self, p, J, pose):
        pen = Pen(p, J["head"], -J["a_head"])
        d = Pen(p, J["head"], -J["a_head"] * (0.6 + 0.4 * min(1, max(0, (J["a_head"] - 25) / 25))))
        s = d.fill([(-4, 21), (-8, 18), (-10.4, 8), (-11, -3), (-12.4, -13, 1), (-7.6, -12), (-4, -14, 1), (-3, -4), (-2, 10)], RED, shade=0, light=1.4)       # the cap falls behind
        for x in (-8, -5.4):
            d.stroke([(x + 1.6, 14), (x, 2), (x - 0.6, -12)], RED.shade, 1.6, on=s)
        mail(pen, [(-6.6, 2, 1), (3, 2, 1), (5.4, -7), (3.4, -9.6), (-2, -9.8), (-7, -7.6)])
        cap = pen.fill([(-6.6, 3, 1), (-7.4, 12), (-7, 19.6), (-3.4, 22.4), (2.6, 22.6), (6.8, 20), (7.6, 12), (7.4, 3, 1)], RED, shade=2.6, light=1.7)
        pen.area([(-2.4, 21), (-1, 14), (-2.4, 8), (-0.6, 8), (0.8, 14), (0, 21)], RED.shade, on=cap)
        pen.stroke([(-6.6, 18.6), (0, 20.2), (7, 18)], RED.shade, 1.2, on=cap)
        # feather
        f = None if self.bare else pen.fill([(3.3, 11, 1), (0.9, 15), (1.4, 18.6), (-0.4, 19.6, 1), (0.6, 23), (-1.2, 25.4, 1), (0.2, 28.6), (-0.6, 32), (1.8, 35.4), (3.6, 34.6), (5.6, 31), (5.8, 28), (7.8, 25.4, 1), (6.6, 22.6), (8, 19.4, 1), (6.6, 17.4), (6.6, 14.6), (4.7, 11, 1)], PLUME, shade=1.4, light=1.1)
        for y in () if self.bare else (17, 21, 25, 29):
            pen.stroke([(3.9 - (y - 17) * 0.06, y), (0.4 - (y - 17) * 0.05, y + 2)], PLUME.shade, 1.0, on=f)
        if f:
            pen.stroke([(4, 11), (4, 20), (3, 27), (1.6, 34)], (92, 88, 92), 1.1, on=f)
        # face: bowed, its features sit lower and the band covers the brow; thrown back, higher
        v = {"level": 0.0, "bowed": -1.1, "back": 1.0}[pose["skull"]]
        up = lambda q: [(x, y + v) for x, y in q]
        m = pen.fill([(-4.4, 3, 1), (7.8, 3, 1), (8, -1.6), (7.2, -5.6), (4.6, -8.6), (1, -8.2), (-2.6, -5.4), (-4.2, -1)], BRASS, shade=1.9, light=1.2)
        pen.stroke(up([(-0.8, 0.9), (2, 1.5), (3.6, 0.6)]), BRASS.shade, 1.1, on=m)
        pen.stroke(up([(-0.2, -0.6), (2.6, -0.8)]), DARK, 1.5, on=m)
        pen.stroke(up([(6, -0.8), (7.8, -0.7)]), DARK, 1.5, on=m)
        pen.stroke(up([(4.5, 1.4), (4.7, -2.6)]), BRASS.spec, 1.2, on=m)
        pen.stroke(up([(5.6, -1.6), (5.6, -2.9)]), BRASS.shade, 1, on=m)
        pen.stroke(up([(-0.8, -5.2), (2, -3.8), (4.8, -3.9), (7.2, -5)]), BRASS.line, 1.35, on=m)
        pen.stroke(up([(3.4, -6.1), (6, -6.1)]), DARK, 1.05, on=m)
        # brow band with its stones
        b = pen.fill([(-7.2, 1.6, 1), (0, 0.9), (8.2, 1.7, 1), (8.4, 6.2, 1), (6.4, 6.4), (4.2, 9.6, 1), (1.8, 6.4), (-7.4, 6.4, 1)], BRASS, shade=1.1, light=1.1)
        for x in (-5, -2.2, 0.7, 6.9):
            pen.stroke([(x, 2.4), (x, 5.2)], BRASS.shade, 1.05, on=b)
        for y in (3.4, 7.2, 11.2):
            pen.dot((4, y), 1.5, BRASS, line=True)
            pen.dot((4, y), 1.05, GEM)
            pen.dot((3.6, y + 0.4), 0.6, GEM_HI)

    # ---------- arms ----------
    def upper(self, p, J, s, far):
        pen, n = bone(p, J, s + "_sh", s + "_elb", far)
        mail(pen, [(2, -3.6), (n * 0.6, -3.8), (n + 1.4, -3), (n + 1.8, 0), (n + 1.4, 3), (n * 0.6, 3.8), (2, 3.6)])
        k = pen.fill([(-2, -4.2), (4, -4.8), (8.6, -5.8, 1), (7.6, -2), (9.4, 1.4, 1), (8, 5.4, 1), (3, 4.6), (-2, 4.2)], RED, shade=1.7, light=1.3)
        pen.stroke([(8.6, -5.8), (7.6, -2), (9.4, 1.4), (8, 5.4)], pen.col(BRASS).base, 1.3, on=k)

    def fore(self, p, J, s, far):
        pen, n = bone(p, J, s + "_elb", s + "_hand", far)
        c = pen.col(PLATE)
        v = pen.fill([(0, -3.6), (4, -4.2), (n - 2, -2.9), (n - 1, 0), (n - 2, 2.9), (4, 4.2), (0, 3.6), (-1.6, 0)], PLATE, shade=1.8, light=1.3)
        pen.stroke([(3.4, -4.4), (3.9, 0), (3.4, 4.4)], pen.col(BRASS).base, 1.3, on=v)
        pen.stroke([(n - 2.8, -3), (n - 2.8, 3)], pen.col(BRASS).base, 1.4, on=v)
        if c.spec:
            pen.stroke([(5.4, 1.4), (n - 4.4, 1)], c.spec, 1.1, on=v)
        Pen(p, J[s + "_elb"], far=far).dot((0, 0), 2.7, PLATE, line=True)

    def far_arm(self, p, J, pose):
        self.upper(p, J, "f", True)
        self.pelt(p, J)
        self.fore(p, J, "f", True)
        if pose["hf"] != "grip":
            self.hand(p, J, pose, "f")

    def near_arm(self, p, J, pose):
        self.upper(p, J, "n", False)
        self.fore(p, J, "n", False)
        a = math.degrees(math.atan2(J["n_elb"][1] - J["n_sh"][1], J["n_elb"][0] - J["n_sh"][0]))
        turn = (a + 90 + J["a_chest"] + 180) % 360 - 180                # the shoulder plate follows the arm part of the way
        pen = Pen(p, J["n_sh"], -J["a_chest"] + turn * 0.45)
        s = pen.fill([(-6.6, -5), (-7, 0.6), (-4, 5), (1, 6), (5.4, 3.4), (6.4, -1.6), (5.4, -5.4), (-0.6, -6.6)], PLATE, shade=2.4, light=1.6)
        pen.stroke([(-6.8, -4.2), (-0.6, -5.8), (6, -4.6)], BRASS.base, 1.6, on=s)
        pen.stroke([(-5.6, -1.2), (0, -2.4), (6, -1.2)], PLATE.line, 1.05, on=s)
        pen.area([(-4.4, 2.6), (-1.6, 4.4), (0.6, 4), (-2.4, 1.6)], PLATE.spec, on=s)
        for x in (-4, 0, 4):
            pen.dot((x, -3.7 - (0.6 if x == 0 else 0)), 0.65, BRASS.light, on=s)

    def hand(self, p, J, pose, s):
        kind, far = pose["hand_" + s], s == "f"
        pen, _ = bone(p, J, s + "_elb", s + "_hand", far)
        cuff = pen.at
        if kind == "grip":
            pen = Pen(p, J[s + "_hand"], J["a_weapon"], far=far)
            h = pen.fill([(-3.4, -2.2), (-3, 2.4), (0, 3.3), (3.2, 2.4), (3.4, -2.2), (0, -3.3)], GLOVE, shade=1.4, light=1.1)
            for x in (-1.3, 1.2):
                pen.stroke([(x, -2.2), (x, 2)], pen.col(GLOVE).shade, 1, on=h)
            return
        pen = Pen(p, J[s + "_hand"], pen.ang, far=far)
        if kind == "fist":
            h = pen.fill([(-2.4, -2.6), (-2.2, 2.6), (1.4, 3.2), (4, 2), (4.2, -1.6), (1.6, -3.2)], GLOVE, shade=1.4, light=1.1)
            pen.stroke([(1.4, 1.8), (4, 1.2)], pen.col(GLOVE).shade, 1, on=h)
        else:
            pen.fill([(-2.4, -2.4), (-2, 2.4), (1.6, 3), (5.6, 2), (7.4, 0.4), (6.8, -1.2), (2.6, -3)], GLOVE, shade=1.2, light=1)
            pen.stroke([(1, 2.6), (3.6, 4.6)], pen.col(GLOVE).base, 1.7)
            pen.stroke([(4, 0.4), (7, 0)], pen.col(GLOVE).shade, 1)


UNITS = {"janissary": Janissary}


if __name__ == "__main__":
    import sys
    import design
    if len(sys.argv) > 2 and sys.argv[1] == "design":
        print(design.sheet("sultanate", sys.argv[2], UNITS[sys.argv[2]](), *sys.argv[3:4]))
