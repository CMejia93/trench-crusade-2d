"""APP-146: Christian's conversion of a high-resolution picture to 160 x 160 px pixel art, step by step as the plan writes it
(docs/plans/2026-12-21-app-146-generated-sprites-160.md, "Christian's conversion method"), and the GIF previews."""
import math
import numpy as np
from PIL import Image

N = 160
OUTLINE = (14, 10, 16, 255)


def rnd(v):
    """JavaScript's Math.round"""
    return math.floor(v + 0.5)


def resample(src, ox=0, oy=0, mirror=False):
    """Step 1: nearest neighbour, the source drawn at (ox, oy) scaled to 160 x 160"""
    h, w = src.shape[:2]
    c = np.arange(N) + 0.5
    sx = np.floor(((N - c + ox) if mirror else (c - ox)) * w / N).astype(int)
    sy = np.floor((c - oy) * h / N).astype(int)
    out = np.zeros((N, N, 4), np.uint8)
    okx, oky = (sx >= 0) & (sx < w), (sy >= 0) & (sy < h)
    out[np.ix_(oky, okx)] = src[np.ix_(sy[oky], sx[okx])]
    return out


def chroma(a, mode=None, t=18):
    """Step 2: black, white or both made transparent"""
    if mode:
        rgb = a[..., :3].astype(int)
        black, white = (rgb <= t).all(2), (rgb >= 255 - t).all(2)
        hit = {"black": black, "white": white, "both": black | white}[mode]
        a[hit & (a[..., 3] > 0), 3] = 0
    return a


def cutoff(a):
    """Step 3: alpha is 0 or 255"""
    a[..., 3] = np.where(a[..., 3] >= 128, 255, 0)
    return a


def outline(a):
    """Step 4: one dark pixel around the figure, read from a copy of the alpha so it does not spread"""
    op = np.pad(a[..., 3] > 0, 1)
    near = op[1:-1, :-2] | op[1:-1, 2:] | op[:-2, 1:-1] | op[2:, 1:-1]
    a[near & ~op[1:-1, 1:-1]] = OUTLINE
    return a


def align(a):
    """Step 5: the offsets that centre the figure's box and stand its feet on row 158"""
    ys, xs = np.nonzero(a[..., 3] > 0)
    if not len(xs):
        return 0, 0
    return rnd((N - 1) / 2 - (int(xs.min()) + int(xs.max())) / 2), N - 2 - int(ys.max())


def tint(a, kind):
    """Step 6: 'flash' or 'rage' on the opaque pixels"""
    if kind:
        v = a[..., :3].astype(float)
        if kind == "flash":
            v = np.minimum(255, np.floor(v * 0.25 + 255 * 0.75 + 0.5))
        else:
            v = np.stack([np.minimum(255, np.floor(v[..., 0] * 0.35 + 220 * 0.65 + 0.5)), np.floor(v[..., 1] * 0.25 + 0.5), np.floor(v[..., 2] * 0.25 + 0.5)], 2)
        op = a[..., 3] > 0
        a[op, :3] = v[op].astype(np.uint8)
    return a


def convert(src, ox=0, oy=0, mirror=False, key=None, t=18, line=True, fit=False, colour=None):
    """Steps 1 to 6. Returns the 160 px frame and the offsets it was drawn at (fit=True finds them)."""
    src = np.asarray(src, np.uint8)

    def run(x, y):
        a = cutoff(chroma(resample(src, x, y, mirror), key, t))
        return outline(a) if line else a
    a = run(ox, oy)
    if fit:
        dx, dy = align(a)
        if dx or dy:
            ox, oy = ox + dx, oy + dy
            a = run(ox, oy)
    return tint(a, colour), (ox, oy)


# ---------- Step 7: GIF previews ----------
def palette(cols, counts, size):
    """median cut: split the box with the widest channel, weighted by how many pixels it holds"""
    if len(cols) <= size:
        return cols
    boxes = [(cols, counts)]
    while len(boxes) < size:
        score = [(b[0].max(0) - b[0].min(0)).max() * math.log2(b[1].sum() + 2) if len(b[0]) > 1 else -1 for b in boxes]
        i = int(np.argmax(score))
        if score[i] < 0:
            break
        c, n = boxes.pop(i)
        o = np.argsort(c[:, int(np.argmax(c.max(0) - c.min(0)))], kind="stable")
        c, n = c[o], n[o]
        cut = min(len(c) - 1, max(1, int(np.searchsorted(np.cumsum(n), n.sum() / 2)) + 1))
        boxes += [(c[:cut], n[:cut]), (c[cut:], n[cut:])]
    return np.array([np.floor((c * n[:, None]).sum(0) / n.sum() + 0.5) for c, n in boxes]).astype(int)


def gif(frames, path, ms, matte=(28, 27, 34), scale=1):
    """ms: one duration or one a frame. matte=None keeps the background transparent."""
    out = []
    for f in frames:
        f = np.asarray(f)
        op = f[..., 3] > 0
        rgb = f[..., :3].astype(int).copy()
        if matte is not None:
            rgb[~op] = matte
            op = np.ones(op.shape, bool)
        cols, inv, counts = np.unique(rgb[op], axis=0, return_inverse=True, return_counts=True)
        pal = palette(cols, counts, 256 if matte is not None else 255)
        near = np.concatenate([((c[:, None] - pal[None]) ** 2).sum(2).argmin(1) for c in np.array_split(cols, max(1, len(cols) // 2048))])
        idx = np.full(op.shape, 255, np.uint8)
        idx[op] = near[inv.reshape(-1)]
        im = Image.fromarray(np.kron(idx, np.ones((scale, scale), np.uint8)), "P")
        flat = np.zeros(768, np.uint8)
        flat[:pal.size] = pal.reshape(-1)
        im.putpalette(flat.tobytes())
        out.append(im)
    kw = {} if matte is not None else {"transparency": 255}
    out[0].save(path, save_all=True, append_images=out[1:], duration=ms, loop=0, disposal=2, optimize=False, **kw)
