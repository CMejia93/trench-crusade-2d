"""APP-146: the painter. A part is drawn as curved outlines in its own coordinates; each outline is moved to its joint as a shape and only
then painted, on a 1280 px canvas (8 px for each final pixel), so nothing is a rotated bitmap and the light always comes from the upper left.
Flat tones, hard edges, no anti-aliasing: `convert.py` keeps one pixel of each 8 x 8 block, so no mark is thinner than 8 px."""
import math
import numpy as np
from PIL import Image, ImageDraw
import convert as C

BIG = 1280
U = BIG // C.N                 # canvas pixels in one final pixel
UNDER = 8 * U                  # room below the picture, for a knee or a hem that dips under the ground (`grounded` lifts it)
AX, AY = 80, 158               # the ground point between the feet, in final pixels
LIGHT = (-0.62, -0.78)         # where the light comes from, on the canvas


# ---------- colours ----------
class Mat:
    """line, shade, base, light and spec: the dark line between two parts, three hard tones, and the glint metal has"""

    def __init__(self, base, shade=None, light=None, spec=None, line=None):
        self.base = tuple(base)
        self.shade = tuple(shade) if shade else tuple(int(v * f + a) for v, f, a in zip(base, (0.56, 0.54, 0.64), (2, 0, 8)))
        self.light = tuple(light) if light else tuple(min(255, int(v * 1.22 + a)) for v, a in zip(base, (16, 13, 6)))
        self.spec = tuple(spec) if spec else None
        self.line = tuple(line) if line else tuple(int(v * 0.24 + a) for v, a in zip(base, (8, 4, 10)))

    def far(self):
        """one tone darker, for the side away from the viewer"""
        d = lambda c: tuple(int(v * f + a) for v, f, a in zip(c, (0.7, 0.69, 0.76), (0, 0, 5)))
        return Mat(d(self.base), d(self.shade), d(self.light), d(self.spec) if self.spec else None, self.line)


# ---------- outlines ----------
def curve(pts, closed=True, n=7):
    """a smooth line through the points (Catmull-Rom); a point with a third value is a sharp corner"""
    m = len(pts)
    xy = [(float(p[0]), float(p[1])) for p in pts]
    sharp = [len(p) > 2 for p in pts]
    out = []
    for i in range(m if closed else m - 1):
        j = (i + 1) % m
        a, b = xy[i], xy[j]
        z = a if sharp[i] or (not closed and i == 0) else xy[i - 1]
        c = b if sharp[j] or (not closed and j == m - 1) else xy[(j + 1) % m]
        if sharp[i] and sharp[j]:
            out.append(a)
            continue
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * q + (r - p) * t + (2 * p - 5 * q + 4 * r - s) * t * t + (3 * q - p - 3 * r + s) * t ** 3) for p, q, r, s in zip(z, a, b, c)))
    if not closed:
        out.append(xy[-1])
    return out


class Shape:
    """a painted outline: its mask on the canvas, so details can be kept inside it"""

    def __init__(self, box, mask):
        self.box, self.mask = box, mask


class Painter:
    def __init__(self):
        self.px = np.zeros((BIG + UNDER, BIG, 4), np.uint8)

    def _mask(self, polys, lines=(), width=0, pad=24):
        pts = [p for q in list(polys) + list(lines) for p in q]
        x0, y0 = int(min(p[0] for p in pts)) - pad - width, int(min(p[1] for p in pts)) - pad - width
        x1, y1 = int(max(p[0] for p in pts)) + pad + width, int(max(p[1] for p in pts)) + pad + width
        im = Image.new("1", (max(1, x1 - x0), max(1, y1 - y0)))
        d = ImageDraw.Draw(im)
        for q in polys:
            d.polygon([(x - x0, y - y0) for x, y in q], fill=1)
        for q in lines:
            q = [(x - x0, y - y0) for x, y in q]
            if len(q) > 1:
                d.line(q, fill=1, width=width, joint="curve")
            r = width / 2
            for x, y in q:
                d.ellipse((x - r, y - r, x + r, y + r), fill=1)
        return (x0, y0), np.asarray(im)

    def put(self, box, mask, colour):
        x, y = box
        h, w = mask.shape
        a, b, c, d = max(0, y), min(BIG + UNDER, y + h), max(0, x), min(BIG, x + w)
        if a < b and c < d:
            self.px[a:b, c:d][mask[a - y:b - y, c - x:d - x]] = tuple(colour) + (255,)

    def under(self, box, shape):
        """what is already painted under a mask"""
        x, y = box
        h, w = shape
        out = np.zeros(shape, bool)
        a, b, c, d = max(0, y), min(BIG + UNDER, y + h), max(0, x), min(BIG, x + w)
        if a < b and c < d:
            out[a - y:b - y, c - x:d - x] = self.px[a:b, c:d, 3] > 0
        return out


def grounded(px):
    """the 1280 px picture: a figure that kneels or lies a little under the ground line is lifted by whole final pixels until it rests on it"""
    ys = np.nonzero(px[..., 3].any(1))[0]
    n = max(0, -(-(int(ys[-1]) + 1 - (BIG - U)) // U)) * U if len(ys) else 0
    return px[n:n + BIG]


def shift(m, dx, dy):
    out = np.zeros_like(m)
    h, w = m.shape
    dx, dy = int(round(dx)), int(round(dy))
    if abs(dx) < w and abs(dy) < h:
        out[max(0, dy):h + min(0, dy), max(0, dx):w + min(0, dx)] = m[max(0, -dy):h - max(0, dy), max(0, -dx):w - max(0, dx)]
    return out


def same_place(s, box, shape):
    """a Shape's mask cut to another box"""
    out = np.zeros(shape, bool)
    dx, dy = s.box[0] - box[0], s.box[1] - box[1]
    h, w = s.mask.shape
    a, b, c, d = max(0, dy), min(shape[0], dy + h), max(0, dx), min(shape[1], dx + w)
    if a < b and c < d:
        out[a:b, c:d] = s.mask[a - dy:b - dy, c - dx:d - dx]
    return out


class Pen:
    """draws in a part's own coordinates (final pixels, y up) at a joint: turned by `ang` degrees, x scaled by sx and y by sy"""

    def __init__(self, painter, at=(0, 0), ang=0.0, sx=1.0, sy=1.0, far=False):
        self.p, self.at, self.sx, self.sy, self.far, self.ang = painter, at, sx, sy, far, ang
        a = math.radians(ang)
        self.c, self.s = math.cos(a), math.sin(a)

    def world(self, q):
        x, y = q[0] * self.sx, q[1] * self.sy
        return self.at[0] + x * self.c - y * self.s, self.at[1] + x * self.s + y * self.c

    def big(self, q):
        x, h = self.world(q)
        return (AX + x) * U, (AY - h) * U

    def move(self, at=(0, 0), ang=0.0, sx=1.0, sy=1.0):
        """a pen at a point of this one"""
        return Pen(self.p, self.world(at), self.ang + ang, self.sx * sx, self.sy * sy, self.far)

    def col(self, m):
        return m.far() if self.far and isinstance(m, Mat) else m

    def fill(self, pts, m, shade=2.2, light=1.2, on=None, line=True, smooth=True):
        """a part's outline in three tones: shade along its lower right edge, light along its upper left (widths in final pixels).
        A dark line parts it from whatever is already painted behind it; the silhouette's own line is the conversion's."""
        m = self.col(m)
        q = [self.big(p) for p in (curve(pts) if smooth else pts)]
        box, k = self.p._mask([q])
        if on is not None:
            k = k & same_place(on, box, k.shape)
        elif line:
            b2, ring = self.p._mask([q], [q + q[:1]], 2 * U + 1, 24)
            self.p.put(b2, ring & self.p.under(b2, ring.shape), m.line)
        self.p.put(box, k, m.base)
        if shade:
            self.p.put(box, k & ~shift(k, LIGHT[0] * shade * U, LIGHT[1] * shade * U), m.shade)
        if light:
            self.p.put(box, k & ~shift(k, -LIGHT[0] * light * U, -LIGHT[1] * light * U), m.light)
        return Shape(box, k)

    def area(self, pts, colour, on=None, smooth=True):
        """a flat patch of one colour (a fold's shadow, a glint), kept inside `on`"""
        box, k = self.p._mask([[self.big(p) for p in (curve(pts) if smooth else pts)]])
        if on is not None:
            k = k & same_place(on, box, k.shape)
        self.p.put(box, k, colour)
        return Shape(box, k)

    def stroke(self, pts, colour, w=1.25, on=None, smooth=True):
        """a line at least one final pixel wide"""
        q = [self.big(p) for p in (curve(pts, False) if smooth and len(pts) > 2 else pts)]
        box, k = self.p._mask([], [q], max(U + 1, int(round(w * U))))
        if on is not None:
            k = k & same_place(on, box, k.shape)
        self.p.put(box, k, colour)
        return Shape(box, k)

    def dot(self, at, r, m, on=None, line=False):
        """a round stud, bead or eye"""
        n = 14
        pts = [(at[0] + r * math.cos(2 * math.pi * i / n), at[1] + r * math.sin(2 * math.pi * i / n)) for i in range(n)]
        if isinstance(m, Mat):
            return self.fill(pts, m, shade=r * 0.7, light=r * 0.5, on=on, line=line, smooth=False)
        return self.area(pts, m, on, False)


def bone(painter, J, a, b, far=False):
    """a pen on a bone: x runs from joint a to joint b; returns it and the bone's length on the screen"""
    (x0, y0), (x1, y1) = J[a], J[b]
    return Pen(painter, (x0, y0), math.degrees(math.atan2(y1 - y0, x1 - x0)), far=far), math.hypot(x1 - x0, y1 - y0)
