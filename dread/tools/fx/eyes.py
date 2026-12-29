"""The eyes of his ghost: cold light with smoke moving in it, seeping out at the edges, in two dark hollows.

The smoke is the same simulated gas as everywhere else (puff.png from smoke.py), looked at through the shape of an eye.
  python3 eyes.py      writes ghost_eye.png (36 pictures, 6 x 6, light on black), ghost_hollow.png (dark, with alpha) and halo.png
"""
import os
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, zoom

OUT = os.path.join(os.path.dirname(__file__), '../../src/client/resources/assets/dread/textures/fx')
N = 64            # one picture
LONG, HIGH = 0.40, 0.15   # half the eye, where half the picture is 1 (an eye is two pixels wide and one high)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def main():
    y, x = np.mgrid[0:N, 0:N]
    x, y = (x + 0.5) / N * 2 - 1, (y + 0.5) / N * 2 - 1
    # how far outside the eye: a rectangle with its corners worn off
    r = 0.14
    qx, qy = np.abs(x) - LONG + r, np.abs(y) - HIGH + r
    d = np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) + np.minimum(np.maximum(qx, qy), 0) - r

    puff = np.asarray(Image.open(os.path.join(OUT, 'puff.png')).convert('RGBA')).astype(float) / 255
    size = puff.shape[0] // 6
    gas = [puff[size * (k // 6):size * (k // 6 + 1), size * (k % 6):size * (k % 6 + 1)] for k in range(36)]
    gas = [g[..., :3].mean(axis=2) * g[..., 3] for g in gas]

    def mist(k, shift):
        """The thick middle of a cloud, magnified, a little further on in every picture."""
        g = gas[12 + k % 12]
        c = size // 2
        w = size // 7
        ox, oy = shift
        part = g[c - w + oy:c + w + oy, c - w + ox:c + w + ox]
        part = zoom(part, N / part.shape[0], order=3)[:N, :N]
        lo, hi = np.percentile(part, 3), np.percentile(part, 97)
        return np.clip((part - lo) / (hi - lo + 1e-6), 0, 1)

    sheet = np.zeros((N * 6, N * 6, 3))
    for k in range(36):
        # two films that fade into each other, so the last picture leads back to the first
        a = np.zeros((N, N))
        for film, shift in enumerate(((0, 0), (size // 10, -size // 12), (-size // 9, size // 14))):
            at = (k + film * 12) % 36
            much = np.sin(np.pi * (at + 0.5) / 36) ** 2
            i = int(at / 36 * 12)
            f = at / 36 * 12 - i
            a += much * (mist(i, shift) * (1 - f) + mist(min(i + 1, 11), shift) * f)
        a /= 1.5
        # the edge is where the smoke is, not a line
        edge = d - (a - 0.46) * 0.26 * (1 - 0.4 * np.abs(y) / HIGH * (np.abs(x) < LONG))
        core = smooth(0.09, -0.16, edge)
        lid = 0.62 + 0.38 * smooth(-HIGH, HIGH * 0.5, y)     # the brow keeps the light off its upper part
        inside = core * (0.10 + 0.90 * a ** 1.2) * lid
        seep = 0.17 * np.exp(-np.maximum(edge, 0) / 0.15) * (0.25 + 0.75 * a) * (1 - core)
        gone = smooth(1.0, 0.55, np.hypot(x, y))
        light = (inside + seep) * gone
        light = gaussian_filter(light, 0.7)
        white = np.clip(core * a, 0, 1)[..., None] ** 1.5
        cold = np.array([0.56, 0.77, 1.0])
        sheet[N * (k // 6):N * (k // 6 + 1), N * (k % 6):N * (k % 6 + 1)] = light[..., None] * (cold + (1 - cold) * white * 0.55)
    sheet /= np.percentile(sheet.max(axis=2), 99.7)
    # The pictures of light are read as a screen shows them.
    Image.fromarray((np.clip(sheet, 0, 1) * 255 + 0.5).astype(np.uint8)).save(os.path.join(OUT, 'ghost_eye.png'))

    # the hollow: deepest just over the eye, where the brow is, and gone well before the edge
    q = np.hypot(x / 0.86, (y + 0.10) / 0.62)
    dark = smooth(1.0, 0.25, q)
    a = (dark * 255).astype(np.uint8)
    Image.fromarray(np.dstack([np.zeros_like(a)] * 3 + [a])).save(os.path.join(OUT, 'ghost_hollow.png'))
    # and the breath of light round the eyes of the real one: no edge anywhere
    h = np.exp(-4.2 * (x * x + y * y)) - np.exp(-4.2)
    h = np.clip(h / h.max(), 0, 1) * smooth(1.0, 0.7, np.hypot(x, y))
    Image.fromarray((np.dstack([h] * 3) * 255 + 0.5).astype(np.uint8)).save(os.path.join(OUT, 'halo.png'))
    for n in ('ghost_eye', 'ghost_hollow', 'halo'):
        with open(os.path.join(OUT, n + '.png.mcmeta'), 'w') as f:
            f.write(open(os.path.join(OUT, 'flare.png.mcmeta')).read())


main()
