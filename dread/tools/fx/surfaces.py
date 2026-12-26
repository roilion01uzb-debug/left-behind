#!/usr/bin/env python3
"""What the inside of the split ground, burnt earth, lava, lightning and the edge of a hole in the air look like.

Rock and earth are photographs from Poly Haven (public domain, CC0), relit: what looks down is lit by what burns below it.

  python3 surfaces.py [wall|lava|scorch|light|rift|face|ash ...]
"""
import json
import os
import sys
import urllib.request

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '..', '..', 'src', 'client', 'resources', 'assets', 'dread', 'textures', 'fx')
CACHE = os.path.expanduser('~/.cache/dread-photos')


def photo(name, kind, size=1024):
    path = os.path.join(CACHE, f'{name}_{kind}.jpg')
    if not os.path.exists(path):
        os.makedirs(CACHE, exist_ok=True)
        ask = lambda u: urllib.request.urlopen(urllib.request.Request(u, headers={'User-Agent': 'texture-tool'})).read()
        files = json.loads(ask(f'https://api.polyhaven.com/files/{name}'))
        open(path, 'wb').write(ask(files[kind]['1k']['jpg']['url']))
    im = Image.open(path)
    x = np.asarray(im.convert('RGB' if im.mode == 'RGB' and kind in ('Diffuse', 'nor_gl') else 'F').resize((size, size)), np.float32)
    return x / (x.max() if x.max() > 255 else 255.0)


def save(name, rgb, alpha=None):
    os.makedirs(OUT, exist_ok=True)
    x = np.clip(rgb, 0, 1) if alpha is None else np.concatenate([np.clip(rgb, 0, 1), np.clip(alpha, 0, 1)[..., None]], -1)
    path = os.path.join(OUT, name + '.png')
    Image.fromarray((x * 255 + 0.5).astype(np.uint8)).save(path, compress_level=9)
    with open(path + '.mcmeta', 'w') as f:
        json.dump({'texture': {'blur': True, 'clamp': False}}, f)
    print(name, x.shape, os.path.getsize(path) // 1024, 'KB')


def cloud(shape, size, seed, octaves=5):
    """Random hills that fit together at the edges, about 0 on average and 1 high."""
    r = np.random.default_rng(seed)
    total = np.zeros(shape, np.float32)
    for o in range(octaves):
        total += gaussian_filter(r.normal(size=shape), size / 2 ** o, mode='wrap') * (size / 2 ** o) / 2 ** (o * 0.9)
    return total / total.std()


def ember(t):
    t = np.clip(t, 0, None)
    return np.stack([1 - np.exp(-3.2 * t), 1 - np.exp(-1.05 * t ** 1.45), 1 - np.exp(-0.30 * t ** 2.1)], -1)


def grey(rgb, much):
    g = rgb @ np.array([0.3, 0.59, 0.11], np.float32)
    return rgb * (1 - much) + g[..., None] * much


def wall():
    """The side of a crack, from its lip at the top down to where it burns."""
    size = 1024
    stone, n, shut = photo('cliff_side', 'Diffuse'), photo('cliff_side', 'nor_gl') * 2 - 1, photo('cliff_side', 'AO')
    down = np.linspace(0, 1, size, dtype=np.float32)[:, None]
    rough = np.clip(down + 0.05 * cloud((size, size), 60, 1), 0, 1)
    # Daylight only gets a little way in.
    day = (0.95 * np.exp(-rough / 0.22) + 0.05) * (0.55 + 0.6 * np.clip(n[..., 1], 0, 1)) * shut
    burnt = 0.45 + 0.55 * np.clip((rough - 0.02) / 0.05, 0, 1)
    save('crack_wall', (grey(stone, 0.72) * 1.05 * (day * burnt)[..., None])[::2, ::2])
    # What burns below lights whatever faces it, and sits in the deep joints.
    under = np.clip(-n[..., 1] * 1.6 + 0.24, 0, 1.4)
    near = np.exp(-(1 - rough) / 0.23)
    joints = np.clip((0.62 - shut) * 3.2, 0, 1) * np.clip((rough - 0.42) / 0.4, 0, 1)
    heat = near * (0.10 + 1.25 * under) * (0.4 + stone.mean(-1)) + joints * 1.5 * near ** 0.4 + np.clip((rough - 0.93) / 0.07, 0, 1) * 2.4
    save('crack_heat', ember(heat * 1.35)[::2, ::2])


def lava():
    """Crust that has broken into plates, and what shows between them."""
    size = 512
    deep, skin = photo('mud_cracked_dry_03', 'Displacement', size), photo('dark_rock_02', 'Diffuse', size)
    deep = (deep - deep.min()) / (deep.max() - deep.min())
    seam = np.clip((np.percentile(deep, 38) - deep) / 0.22, 0, 1)
    soft = gaussian_filter(seam, 9, mode='wrap')
    alive = np.clip(0.55 + 0.5 * cloud((size, size), 52, 3), 0.04, 1.5)
    heat = 1.5 * seam ** 1.6 * alive ** 1.5 + 0.9 * soft * alive + 0.5 * np.clip(alive - 0.75, 0, 1)
    save('lava', ember(heat) * (0.55 + 0.9 * skin.mean(-1, keepdims=True)) + 0.02 * skin)


def scorch():
    """Burnt ground along the lip of a crack: the top of the picture is the lip, further down it thins out."""
    h, w = 256, 1024
    earth = photo('burned_ground_01', 'Diffuse')[:h]
    away = np.linspace(0, 1, h, dtype=np.float32)[:, None]
    ragged = away + 0.16 * cloud((h, w), 34, 7) + 0.05 * cloud((h, w), 7, 8)
    alpha = np.clip(1.15 - ragged * 1.15, 0, 1) ** 1.3 * np.clip((1 - away) / 0.2, 0, 1)
    save('scorch', grey(earth, 0.55) * (0.16 + 0.42 * np.clip(ragged, 0, 1))[..., None], alpha * 0.94)


def light():
    """A line of light across its width, a point of light, and the ragged fire at the edge of a hole burnt into the air."""
    x = np.abs(np.linspace(-1, 1, 256, dtype=np.float32))
    line = np.exp(-(x / 0.035) ** 2) + 0.42 * np.exp(-(x / 0.10) ** 1.5) + 0.12 * np.exp(-x / 0.22)
    line = np.clip((line - line[0]) / (line.max() - line[0]), 0, 1)
    save('beam', np.repeat(np.repeat(line[None, :, None], 8, 0), 3, 2))
    y, z = np.mgrid[-1:1:256j, -1:1:256j].astype(np.float32)
    r, a = np.hypot(y, z), np.arctan2(y, z)
    rays = 1 + 0.5 * np.interp(a, np.linspace(-np.pi, np.pi, 240), np.r_[(q := gaussian_filter(np.random.default_rng(2).normal(size=239), 1.2, mode='wrap') / 0.4), q[:1]])
    dot = 0.55 * np.exp(-(r / 0.09) ** 2) + 0.42 * np.exp(-r / 0.13) + 0.10 * np.exp(-r / 0.30) * np.clip(0.8 + 0.2 * rays, 0, 3)
    dot *= np.clip((1 - r) / 0.35, 0, 1) ** 1.5
    save('flare', np.repeat(np.clip(dot, 0, 1)[..., None], 3, 2))


def film(name, frames, size=224):
    """Thirty-six pictures on one sheet, six by six."""
    page = np.zeros((6 * size, 6 * size, frames[0].shape[2]), np.uint8)
    for i, f in enumerate(frames):
        page[i // 6 * size: (i // 6 + 1) * size, i % 6 * size: (i % 6 + 1) * size] = np.clip(f * 255 + 0.5, 0, 255).astype(np.uint8)
    path = os.path.join(OUT, name + '.png')
    Image.fromarray(page).save(path, compress_level=9)
    with open(path + '.mcmeta', 'w') as f:
        json.dump({'texture': {'blur': True, 'clamp': True}}, f)
    print(name, page.shape, os.path.getsize(path) // 1024, 'KB')


def moving(size, much, seed, octaves=5, time=36):
    """Random hills that change and after a while are what they were: (time, height, width)."""
    r = np.random.default_rng(seed)
    total = np.zeros((time, size, size), np.float32)
    for o in range(octaves):
        k = much / 2 ** o
        n = gaussian_filter(r.normal(size=(time, size, size)).astype(np.float32), (max(1.2, 5.0 / 1.5 ** o), k, k), mode='wrap')
        total += n / n.std() * 0.62 ** o
    return total / total.std()


def rift():
    """A hole burnt into the air, taller than wide. The first eight pictures open it, the others go round and round."""
    size = 224
    y, x = np.mgrid[-1:1:size * 1j, -1:1:size * 1j].astype(np.float32)
    rough, fine = moving(size, 26, 41), moving(size, 7, 42, 4)
    curl = moving(size, 18, 43)
    dark, hot = [], []
    for t in range(36):
        open_ = 1.0 if t >= 8 else ((t + 0.6) / 8.6) ** 0.7
        bend = 0.05 * np.sin(y * 3.1 + 0.6)
        far = np.sqrt(((x + bend) / (0.33 * open_)) ** 2 + (np.abs(y) / (0.73 * open_ ** 0.5)) ** 2.3) - 1
        far = far * 0.33 * open_ + 0.050 * rough[t] * open_ ** 0.5 + 0.016 * fine[t]
        hole = np.clip(-far / 0.012, 0, 1)
        # Outside of the rim everything is charred, and thin black smoke curls off it.
        char = np.exp(-np.clip(far, 0, None) / 0.035)
        smoke = np.clip(0.75 - far / 0.30 + 0.55 * curl[t], 0, 1) ** 2 * np.exp(-np.clip(far, 0, None) / 0.13) * 0.62
        edge = np.clip((1 - np.maximum(np.abs(x), np.abs(y))) / 0.14, 0, 1)
        alpha = np.clip(np.maximum(hole, np.maximum(char, smoke)), 0, 1) * edge
        dark.append(np.concatenate([np.full((size, size, 3), 0.035, np.float32) * (1 - hole)[..., None], alpha[..., None]], -1))
        glow = np.exp(-(far / 0.010) ** 2) * (1.6 + 0.9 * fine[t]) + 0.75 * np.exp(-np.abs(far) / 0.022) * np.clip(1 + 0.6 * rough[t], 0.1, 3) + 0.17 * np.exp(-np.abs(far) / 0.085)
        # Glowing threads on their way in, where the rim is being eaten.
        glow += 0.9 * np.clip(1 - np.abs(fine[t]) / 0.10, 0, 1) * np.exp(-np.clip(-far, 0, None) / 0.05) * (far < 0)
        hot.append(ember(np.clip(glow, 0, None) * 1.25 * edge * (1.5 if t < 8 else 1.0)))
    film('rift', dark)
    film('rift_fire', hot)


def face():
    """A storm cloud with a head's shape in it, as wide as a hill, and what burns behind its eyes."""
    from smoke import shade
    n, size = 112, 224
    from scipy.ndimage import zoom
    x, y, z = np.meshgrid(np.linspace(-1, 1, n), np.linspace(-1, 1, n), np.linspace(-1, 1, n), indexing='ij')
    box = lambda cx, cy, cz, a, b, c, r: (lambda q: np.sqrt((np.clip(q, 0, None) ** 2).sum(0)) + np.minimum(q.max(0), 0) - r)(np.stack([np.abs(x - cx) - a + r, np.abs(y - cy) - b + r, np.abs(z - cz) - c + r]))
    # Eight by eight, like his face: eyes two wide and one high.
    u = 0.125 * 0.98
    head = box(0, 0.12, 0.06, 4 * u, 0.42, 4 * u, 0.13)
    bank = np.sqrt((x / 0.92) ** 2 + ((y - 0.1) / 0.7) ** 2 + ((z + 0.72) / 0.26) ** 2) - 1
    sockets = np.minimum(box(-2 * u, -0.34, 0.02, 1.25 * u, 0.20, 0.80 * u, 0.03), box(2 * u, -0.34, 0.02, 1.25 * u, 0.20, 0.80 * u, 0.03))
    mouth = box(0, -0.32, 0.02 - 2.3 * u, 2.0 * u, 0.07, 0.45 * u, 0.03)
    r = np.random.default_rng(77)
    def clouds(seed):
        q = np.random.default_rng(seed)
        total = np.zeros((n, n, n), np.float32)
        for o in range(5):
            f = gaussian_filter(q.normal(size=(n, n, n)).astype(np.float32), 9 / 2 ** o, mode='wrap')
            total += f / f.std() * 0.62 ** o
        return total / total.std()
    a, b = clouds(1), clouds(2)
    eyes = [(-2 * u, -0.14, 0.02), (2 * u, -0.14, 0.02)]
    field = sum(0.03 / (0.012 + (x - ex) ** 2 * 0.55 + (y - ey) ** 2 + (z - ez) ** 2 * 1.3) for ex, ey, ez in eyes).astype(np.float32)
    lit = np.zeros((n, n), np.float32)
    for ex, _, ez in eyes:
        lit += np.clip((1.0 * u - np.abs(x[:, 0, :] - ex)) / 0.03 + 0.5, 0, 1) * np.clip((0.5 * u - np.abs(z[:, 0, :] - ez)) / 0.03 + 0.5, 0, 1)
    dark, hot = [], []
    for t in range(36):
        w = 2 * np.pi * t / 36
        c = (np.roll(a, t * n // 36, 0) * np.cos(w / 2) ** 2 + np.roll(b, (t + 18) % 36 * n // 36, 0) * np.sin(w / 2) ** 2) / 0.8
        solid = np.clip((-head + 0.052 * c) / 0.05, 0, 1) * np.clip((np.minimum(sockets, mouth) + 0.02 * c) / 0.03, 0, 1)
        loose = np.clip((-bank * 0.4 + 0.13 * c - 0.02) / 0.12, 0, 1) * 0.55
        haze = np.clip((-head - 0.12 + 0.17 * c) / 0.2 + 0.25, 0, 1) * 0.10
        d = (np.maximum(np.maximum(solid, loose), haze) * 0.34).astype(np.float32)
        # A little of the moon from above, and thunder somewhere behind it.
        moon = np.exp(-0.9 * shade(d, 0.25, -0.35, 0.9, 2.0, 16))
        front = np.cumsum(d, 1) - d
        seen = np.exp(-front) * (1 - np.exp(-d))
        alpha = 1 - np.exp(-d.sum(1))
        grey = (seen * (0.05 + 0.40 * moon)).sum(1) / np.maximum(alpha, 1e-3)
        inside = (seen * field).sum(1) * 0.55
        through = np.exp(-d[:, : int(n * 0.43)].sum(1))
        up = lambda f: np.clip(zoom(f.T[::-1], size / n, order=3), 0, None)
        g, al, i, e = up(grey), np.clip(up(alpha), 0, 1), up(inside), up(lit * through)
        yy, xx = np.mgrid[-1:1:size * 1j, -1:1:size * 1j]
        edge = np.clip((1 - np.maximum(np.abs(xx), np.abs(yy))) / 0.2, 0, 1)
        dark.append(np.stack([g * 0.80, g * 0.86, g, al * edge], -1))
        glow = (0.95 * i + 0.25 * gaussian_filter(e, 9) + 0.12 * gaussian_filter(e, 24) * 3) * edge
        hot.append(np.stack([1 - np.exp(-(0.75 * glow + 2.6 * e)), 1 - np.exp(-(0.88 * glow + 2.6 * e)), 1 - np.exp(-(1.15 * glow + 2.7 * e))], -1))
    film('sky_face', dark)
    film('sky_eyes', hot)


def ash():
    """Four flakes of ash."""
    size = 64
    y, x = np.mgrid[-1:1:size * 1j, -1:1:size * 1j].astype(np.float32)
    row = []
    for i in range(4):
        n, f = cloud((size, size), 10, 60 + i), cloud((size, size), 3, 70 + i)
        a = np.clip((0.55 - np.hypot(x * (1 + 0.5 * (i % 2)), y) + 0.20 * n + 0.05 * f) / 0.09, 0, 1)
        g = 0.42 + 0.16 * f
        row.append(np.stack([g, g, g * 1.02, a], -1))
    save('ash', np.concatenate(row, 1)[..., :3], np.concatenate(row, 1)[..., 3])


ALL = {'wall': wall, 'lava': lava, 'scorch': scorch, 'light': light, 'rift': rift, 'face': face, 'ash': ash}
if __name__ == '__main__':
    for name in sys.argv[1:] or ALL:
        ALL[name]()
