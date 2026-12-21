"""APP-146: the detail pass at 128 px. The painters were drawn for 96 px frames; this layer draws over their parts the detail 96 px had
no room for: faces, trim, rivets, straps, seams, folds. It keeps each model's colours and silhouette, and only runs at 128 px, so
TC_SPRITE_PX=96 still bakes the old sheets pixel for pixel. `apply(uid)` wraps the unit's parts (T.torso, T.head ...) as its module
left them; run96.py, praetor96.py and saint96.py call it before they bake. One function per sheet, in detail_<faction>.py, registered
with @sheet("uid", ...).

Marks are whole pixels of the final frame: `px` fills exactly w x h of them and `ln` and `rim` are one pixel thick, whatever the scale.
They go straight on the canvas, so the shading in bake.finish still treats them as part of the surface under them."""
import importlib, math
import bake as B
import praetor34 as T
import praetor64 as M

SHEETS = {}
MODULES = ("detail_court", "redraw_court", "redraw_court2")


def sheet(*uids):
    def reg(fn):
        for u in uids:
            SHEETS[u] = fn
        return fn
    return reg


def apply(uid):
    if B.S < 128:
        return
    for m in MODULES:
        importlib.import_module(m)
    if uid in SHEETS:
        SHEETS[uid]()


def over(part, fn):
    """draw fn after the part `part` of the rig ("torso", "head", "arm", "leg", "loincloth", "wings", "tail")"""
    old = getattr(T, part)

    def w(d, g, *a, **kw):
        old(d, g, *a, **kw)
        fn(d, g, *a, **kw)
    setattr(T, part, w)


def near(fn):
    """for arm and leg details: only on the limb nearest the viewer"""
    return lambda d, g, s, n: fn(d, g, s) if n else None


# ---------- marks ----------
def _raw(xy):
    return (xy[0] - M.X0) * M.SC, (xy[1] - M.Y0) * M.SC


def px(d, xy, col, w=1, h=1):
    """exactly w x h pixels of the final frame, the first one holding the screen point xy"""
    x, y = _raw(xy)
    x, y = int(x // M.K) * M.K, int(y // M.K) * M.K
    d.d.rectangle([x, y, x + w * M.K - 1, y + h * M.K - 1], fill=d._f(col))


def ln(d, pts, col):
    d.d.line([_raw(p) for p in pts], fill=d._f(col), width=M.K, joint="curve")


def rim(d, c, r, a0, a1, col):
    x, y = _raw(c)
    r *= M.SC
    d.d.arc([x - r, y - r, x + r, y + r], a0, a1, fill=d._f(col), width=M.K)


def at(a, b, t):
    return a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t


def bands(d, g, a, b, ts, w, col):
    """lines across a limb from a to b (3D points), w wide in model units, at the fractions ts"""
    a, b = g.s(a), g.s(b)
    n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
    nx, ny = -(b[1] - a[1]) / n * w / 2, (b[0] - a[0]) / n * w / 2
    for t in ts:
        x, y = at(a, b, t)
        ln(d, [(x - nx, y - ny), (x + nx, y + ny)], col)


def along(d, g, a, b, off, t0, t1, col):
    """a line down a limb, `off` model units to its side (minus: toward the back)"""
    a, b = g.s(a), g.s(b)
    n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1.0
    ox, oy = (b[1] - a[1]) / n * off, -(b[0] - a[0]) / n * off
    p, q = at(a, b, t0), at(a, b, t1)
    ln(d, [(p[0] + ox, p[1] + oy), (q[0] + ox, q[1] + oy)], col)


def rivets(d, c, r, angles, col):
    for a in angles:
        px(d, (c[0] + math.cos(math.radians(a)) * r, c[1] + math.sin(math.radians(a)) * r), col)
