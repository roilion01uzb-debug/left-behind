"""glass shards: pale see-through glass with a few soft streaks and clearer edges of light"""
import os
import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter
r = np.random.default_rng(4)
n = 64
y, x = np.mgrid[0:n, 0:n]
streak = gaussian_filter(r.normal(size=(n, n)), (0, 5), mode='wrap')
d = (x + y) % n
line = np.exp(-((d - 20) / 5.0) ** 2) + .6 * np.exp(-((d - 44) / 2.5) ** 2)
a = .30 + .05 * streak / streak.std() + .38 * line
rgb = np.clip(np.stack([.86 + .14 * line, .94 + .06 * line, .96 + .04 * line], -1), 0, 1)
im = np.dstack([rgb, np.clip(a, .16, .85)])
out = os.path.join(os.path.dirname(__file__), '../src/client/resources/assets/crumble/textures/fx/shard.png')
Image.fromarray((im * 255).astype('uint8'), 'RGBA').save(out)
