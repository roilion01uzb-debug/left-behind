"""The shadow he throws past you when he stands behind you: his own outline, from the front, sharp at his feet and soft at his head,
as a shadow is that falls a long way. Drawn from the measures of the player model (a head of 8, a body of 8 by 12, arms and legs of 4 by 12).

    python3 dread/tools/fx/shadow.py
"""
import os

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter

OUT = os.path.join(os.path.dirname(__file__), '../../src/client/resources/assets/dread/textures/fx')
W, H = 256, 512


def main():
    big = np.zeros((H * 2, W * 2))
    s = 13.6 * 2    # pixels of the picture to one of the model, twice as fine
    foot, mid = H * 2 - 16, W

    def box(x0, x1, y0, y1, lean=0.0):
        """In pixels of the model, from the middle and from the ground."""
        for row in range(int(foot - y1 * s), int(foot - y0 * s)):
            if 0 <= row < H * 2:
                k = lean * ((foot - row) / s - y1)
                big[row, int(mid + (x0 + k) * s * 0.62):int(mid + (x1 + k) * s * 0.62)] = 1.0
    box(-3.9, -0.15, 0, 12, 0.02)
    box(0.15, 3.9, 0, 12, -0.02)
    box(-4, 4, 12, 24)
    # The arms hang a little away from him.
    box(-8.3, -4.25, 12, 24, 0.075)
    box(4.25, 8.3, 12, 24, -0.075)
    box(-4, 4, 24.3, 32)
    small = big.reshape(H, 2, W, 2).mean(axis=(1, 3))
    # Soft the way the distance makes it: a stack of blurred ones, and each row takes its own.
    soft = [0.7, 1.6, 3.0, 5.0, 7.5, 10.5]
    stack = np.stack([gaussian_filter(small, k) for k in soft])
    out = np.zeros((H, W))
    for row in range(H):
        up = 1.0 - row / H
        k = np.interp(0.7 + 9.8 * up ** 1.25, soft, range(len(soft)))
        i = min(int(k), len(soft) - 2)
        out[row] = stack[i][row] * (1 - (k - i)) + stack[i + 1][row] * (k - i)
        out[row] *= 1.0 - 0.45 * up ** 1.4
    # Nothing at all on the rim: what lies outside the picture has its colour.
    x = np.abs(np.linspace(-1, 1, W))
    y = np.linspace(0, 1, H)
    out *= np.clip((1 - x) / 0.06, 0, 1)[None, :] * np.clip(y / 0.03, 0, 1)[:, None] * np.clip((1 - y) / 0.008, 0, 1)[:, None]
    a = (np.clip(out, 0, 1) * 255 + 0.5).astype(np.uint8)
    Image.fromarray(np.dstack([np.zeros_like(a)] * 3 + [a])).save(os.path.join(OUT, 'his_shadow.png'))
    with open(os.path.join(OUT, 'his_shadow.png.mcmeta'), 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}')


main()
