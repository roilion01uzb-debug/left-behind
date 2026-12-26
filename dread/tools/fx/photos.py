#!/usr/bin/env python3
"""Frost, broken glass, lightning and storm clouds, taken from photographs.

All of them are CC0 (nobody has to be asked or named), found in PD12M, a collection of 12.4 million public domain and CC0
pictures with captions: https://huggingface.co/datasets/Spawning/PD12M

  python3 photos.py [frost|glass|bolts|storm ...]

Needs numpy, scipy, scikit-image and Pillow. The photographs are kept in ~/.cache/dread-photos."""
import json, os, subprocess, sys

import numpy as np
from PIL import Image
from scipy import ndimage as nd

HERE = os.path.dirname(os.path.abspath(__file__))
TEX = os.environ.get('OUT') or os.path.join(HERE, '../../src/client/resources/assets/dread/textures')
CACHE = os.path.expanduser('~/.cache/dread-photos')
PHOTOS = {
    'frost': 'b854ae22-d74a-5e21-b6cb-084853ee02fa',
    'glass': '8e669ce2-9c28-5414-898c-8d10657f50b8',
    'bolt_a': '8e7e9ea9-fd36-54f5-9e63-01fce9a8c612',
    'bolt_b': '62864087-3dd5-5cb6-aeaa-1607e129def9',
    'bolt_c': 'b3dd21bd-64b0-5b90-9416-5377ea66559f',
    'bolt_d': '4dd3072e-5d10-5d95-92a6-bd89d2a1c22d',
    'storm_15': 'c0c0c560-e631-58c5-9558-1129c7132131',
    'storm_51': '480f4f5a-7fd8-5e6f-9db2-9c9ddc09f5c1',
    'storm_89': 'a1bdfc65-8774-55d5-95f6-a87653381d7a',
    'storm_49': '4ee8afc3-58d5-58c0-a3d0-b154b24bb9e7',
}


def photo(name):
    os.makedirs(CACHE, exist_ok=True)
    f = f'{CACHE}/{name}.jpg'
    if not os.path.exists(f):
        subprocess.run(['curl', '-sfL', '-m', '120', '-o', f, f'https://pd12m.s3.us-west-2.amazonaws.com/images/{PHOTOS[name]}.jpeg'], check=True)
    im = Image.open(f)
    return im.convert('RGB')


def grey(im):
    a = np.asarray(im, np.float32) / 255
    return a @ np.array([0.3, 0.59, 0.11], np.float32)


def save(path, a, blur=True):
    path = os.path.join(TEX, path + '.png')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray((np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)).save(path, optimize=True)
    if blur:
        with open(path + '.mcmeta', 'w') as f:
            json.dump({'texture': {'blur': True, 'clamp': True}}, f)
    print(path, a.shape, os.path.getsize(path) // 1024, 'KB')


def smooth(a, lo, hi):
    t = np.clip((a - lo) / (hi - lo), 0, 1)
    return t * t * (3 - 2 * t)


# ---------------------------------------------------------------- frost

def frost():
    """Ice flowers on a real window. Red: how the ice is shaped, 0.5 is flat. Green: how thick it is. Blue: when the frost
    gets there, growing in from the edges along the real feathers."""
    from skimage.graph import MCP_Geometric
    w, h = 1600, 900
    im = photo('frost')
    im = im.crop((0, 200, im.width, 200 + im.width * 9 // 16)).resize((w, h), Image.LANCZOS)
    l = grey(im)
    d = l - nd.gaussian_filter(l, 28)
    d /= np.sqrt(nd.gaussian_filter(d * d, 75)) + 0.01
    ridge = nd.gaussian_filter(d, 2.5) * 1.3
    small = nd.zoom(ridge, 0.5, order=1)
    rng = np.random.default_rng(4)
    ragged = nd.gaussian_filter(rng.standard_normal(small.shape), 26, mode='wrap')
    ragged /= ragged.std()
    # Feathers grow fast along themselves and slowly sideways.
    cost = np.exp(-0.95 * np.clip(small, -1.8, 1.8)) * np.exp(0.35 * ragged) + 0.06
    hh, ww = small.shape
    edge = [(y, x) for y in range(hh) for x in (0, ww - 1)] + [(y, x) for x in range(ww) for y in (0, hh - 1)]
    t, _ = MCP_Geometric(cost).find_costs(edge)
    t = t / np.percentile(t, 99.5)
    t = nd.zoom(t, 2, order=1)[:h, :w]
    thick = smooth(ridge, -0.5, 1.4)
    save('effect/frost', np.stack([0.5 + 0.16 * d, thick, np.clip(t, 0, 1)], -1), False)


# ---------------------------------------------------------------- broken glass

def glass():
    """A real screen that somebody hit. Red and green: which way each piece now leans, 0.5 is not at all. Blue: the cracks and
    the crushed glass, as bright as they are in the photograph."""
    from skimage.segmentation import watershed
    im = photo('glass')
    l = grey(im)
    cx, cy = 1425, 965
    # What isn't glass: the sticker, the name on the frame, the frame itself.
    ok = np.zeros(l.shape, np.float32)
    ok[232:1440, 160:2235] = 1
    ok[1120:1260, 975:1130] = 0
    ok[232:360, 1810:2235] = 0
    ok[780:880, 560:660] = 0
    ok[1310:1440, 765:835] = 0
    ok[1310:1440, 1320:1395] = 0
    ok[1270:1440, 1955:2240] = 0
    thin = l - nd.grey_opening(l, size=(9, 9))
    thin = np.maximum(thin, 0.75 * (nd.gaussian_filter(l, 1.0) - nd.median_filter(l[::2, ::2], 21).repeat(2, 0).repeat(2, 1)[: l.shape[0], : l.shape[1]]))
    yy, xx = np.mgrid[0:l.shape[0], 0:l.shape[1]]
    r = np.hypot(xx - cx, yy - cy)
    # Glass doesn't break along a ruler: those are the edges of the frame and of the plastic over it.
    thin = np.clip(thin - 0.035, 0, 1)
    ruler = np.maximum(nd.grey_opening(nd.maximum_filter(thin, (3, 1)), size=(1, 121)), nd.grey_opening(nd.maximum_filter(thin, (1, 3)), size=(121, 1)))
    thin = np.where(nd.maximum_filter(ruler, 5) > 0.012, np.maximum(thin - 0.12, 0) * (r < 560), thin)
    # Where it was hit it is crushed to white powder.
    crushed = np.clip((l - nd.gaussian_filter(l, 7)) * 1.5 + (l - 0.3) * 0.22, 0, 1) * np.exp(-((r / 60) ** 3))
    thin = np.maximum(thin, crushed)
    soft = nd.gaussian_filter(ok, 10) * ok
    # Round the place it was hit. Where the photograph ends it goes on with its own other side.
    W, H = 2400, 1600
    Y, X = np.mgrid[0:H, 0:W]
    dx, dy = X - W / 2, Y - H / 2

    def take(a, sx, sy, order=1):
        return nd.map_coordinates(a, [cy + sy * dy, cx + sx * dx], order=order, cval=0)
    one, two = take(soft, 1, 1), take(soft, -1, -1)
    three = take(soft, -1, 1)
    c = take(thin, 1, 1) * one
    left = 1 - smooth(one, 0.3, 0.9)
    c = np.maximum(c, take(thin, -1, -1) * two * left)
    left2 = left * (1 - smooth(two, 0.3, 0.9))
    c = np.maximum(c, take(thin, -1, 1) * three * left2)
    c = np.clip(c * 2.4, 0, 1)
    # The pieces lie between the cracks.
    s = nd.zoom(nd.gaussian_filter(c, 1.2), 0.5, order=1)
    wall = smooth(s, 0.05, 0.3)
    far = nd.distance_transform_edt(wall < 0.5)
    R = np.hypot(*(np.mgrid[0:s.shape[0], 0:s.shape[1]] - np.array(s.shape)[:, None, None] / 2))
    size = np.clip(R * 0.12, 5, 46)
    far = nd.gaussian_filter(np.minimum(far, size), 2.0)
    peak = (far == nd.maximum_filter(far, size=25)) & (far > 1.2)
    marks, n = nd.label(nd.binary_dilation(peak, iterations=2))
    piece = watershed(-far + 14 * wall, marks)
    rng = np.random.default_rng(11)
    lean = rng.normal(0, 0.17, (n + 1, 2)).astype(np.float32)
    # Near the middle they are pushed in, and lean toward it.
    mid = np.array(nd.center_of_mass(np.ones_like(piece), piece, np.arange(n + 1)))
    mid = np.nan_to_num(mid) - np.array(s.shape) / 2
    dist = np.hypot(mid[:, 0], mid[:, 1]) + 1
    push = np.exp(-dist / 160)[:, None] * 0.22
    lean += (mid[:, ::-1] / dist[:, None]) * push
    lean *= (0.35 + 0.65 * np.exp(-dist / 420))[:, None]
    g = lean[piece]
    # Only real cracks part it. Where none runs between two pieces, they are one, and it bends from one to the other.
    open_ = 1 - smooth(s, 0.04, 0.16)
    right, down = np.minimum(open_[:, :-1], open_[:, 1:])[..., None], np.minimum(open_[:-1], open_[1:])[..., None]
    for _ in range(900):
        x, y = (g[:, 1:] - g[:, :-1]) * right * 0.24, (g[1:] - g[:-1]) * down * 0.24
        g[:, :-1] += x
        g[:, 1:] -= x
        g[:-1] += y
        g[1:] -= y
    print(n, 'pieces, leaning up to', np.abs(g).max())
    g = np.clip(0.5 + g, 0, 1)
    g = np.stack([nd.zoom(g[..., k], 2, order=0)[:H, :W] for k in (0, 1)])
    a = np.stack([g[0], g[1], c], -1)
    a = np.asarray(Image.fromarray((a * 255 + 0.5).astype(np.uint8)).resize((1920, 1280), Image.BOX), np.float32) / 255
    save('effect/glass', a, False)


# ---------------------------------------------------------------- lightning

# photo: what part of it (left, top, right, bottom), where the bolt meets the ground, how tall the picture gets, and what to
# leave out: (left, top, right, bottom) in the photograph
BOLTS = {
    'bolt_a': ((0, 900, 2088, 2846), (917, 2838), 1580, [(0, 2350, 120, 2500)]),
    'bolt_b': ((740, 60, 2080, 1590), (1793, 1578), 1530, [(740, 60, 1370, 200)]),
    'bolt_c': ((900, 170, 2500, 2380), (1812, 2372), 1792, [(2050, 2150, 2500, 2380)]),
    'bolt_d': ((90, 0, 640, 1056), (489, 1050), 1056, [(90, 975, 415, 1056)]),
    'bolt_e': ((560, 0, 1421, 1118), (881, 1112), 1118, [(560, 1030, 800, 1118), (560, 0, 800, 130)]),
}


def bolts():
    """Real lightning, cut out of the night it was photographed in: only the light of the channel and its branches is left."""
    for name, (box, foot, tall, without) in BOLTS.items():
        src = 'bolt_d' if name == 'bolt_e' else name
        im = photo(src).crop(box)
        k = tall / im.height
        im = im.resize((round(im.width * k), tall), Image.LANCZOS)
        a = np.asarray(im, np.float32) / 255
        l = 0.5 * a.max(-1) + 0.5 * a.mean(-1)
        q = 4
        s = l[: l.shape[0] // q * q, : l.shape[1] // q * q].reshape(l.shape[0] // q, q, l.shape[1] // q, q).mean((1, 3))
        sky = nd.percentile_filter(s, 25, size=int(46 * tall / 1024) | 1)
        sky = nd.gaussian_filter(sky, 6)
        sky = np.asarray(Image.fromarray(sky).resize((l.shape[1], l.shape[0]), Image.BILINEAR))
        d = l - sky
        for a0, b0, a1, b1 in without:
            hole = np.ones_like(d)
            hole[max(0, int((b0 - box[1]) * k)):int((b1 - box[1]) * k), max(0, int((a0 - box[0]) * k)):int((a1 - box[0]) * k)] = 0
            d *= nd.gaussian_filter(hole, 6) * hole
        noise = np.median(np.abs(d)) * 1.48
        d = np.clip(d - 2.4 * noise - 0.012, 0, None)
        top = np.percentile(d[d > 0.1], 90) if (d > 0.1).any() else 1
        c = np.clip(np.maximum(d / top, smooth(l, 0.72, 0.95) * (d > 0.05)), 0, 1.2)
        # Specks that hang on nothing are stars, rain and noise.
        lab, n = nd.label(nd.gaussian_filter(c, 1.0) > 0.03)
        size = nd.sum(np.ones_like(c), lab, np.arange(n + 1))
        c *= ((size > 260 * (tall / 1024) ** 2) & (np.arange(n + 1) > 0))[lab]
        # The grain of the film round the channel would shimmer.
        c = c * smooth(nd.gaussian_filter(c, 1.2), 0.05, 0.2)
        # A photograph shows the channel as one flat white. It is brightest in its middle, and only that is left when it dies.
        inside = nd.distance_transform_edt(c > 0.45)
        most = nd.gaussian_filter(nd.maximum_filter(inside[::2, ::2], 31).repeat(2, 0).repeat(2, 1)[: c.shape[0], : c.shape[1]], 6)
        c = np.minimum(c, 0.3) + 0.7 * np.where(inside > 0, np.clip(inside / (most * 0.85 + 0.5), 0, 1) ** 1.4, 0.0)
        h, w = c.shape
        yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
        c *= smooth(xx / w, 0.0, 0.05) * smooth(1 - xx / w, 0.0, 0.05) * smooth(yy / h, 0.0, 0.18)
        # Its glow ends soon and quickly: a shader pack leaves out what is fainter than a certain light, and in a slow glow that
        # was a hard edge.
        g = 0.6 * nd.gaussian_filter(c, 4 * tall / 1024) + 0.75 * nd.gaussian_filter(c, 12 * tall / 1024)
        g = np.clip(g - 0.05, 0, None) * 1.06
        g *= smooth(xx / w, 0.0, 0.1) * smooth(1 - xx / w, 0.0, 0.1) * smooth(yy / h, 0.0, 0.1)
        core = np.clip(c, 0, 1)[..., None]
        out = core * np.array([0.93, 0.94, 1.0]) + (g[..., None] * np.array([0.46, 0.51, 0.98])) * (1 - 0.6 * core)
        # So faint that a screen can only show it in steps: a little grain hides those.
        out = np.maximum(out - 1.2 / 255, 0)
        out += (out > 0) * np.random.default_rng(1).uniform(-0.5, 0.5, out.shape[:2])[..., None] / 255
        save('fx/' + name, out)
        print('   foot at', round((foot[0] - box[0]) / (box[2] - box[0]), 4), ' wide for its height', round(w / h, 4))


# ---------------------------------------------------------------- the sky behind him while he stares

def storm():
    """Clouds lit from inside by lightning. They are behind him for as long as the light of a strike lasts."""
    for n, (name, box) in enumerate({'storm_15': (300, 0, 3000, 1519), 'storm_51': (0, 90, 3200, 1890), 'storm_89': (300, 0, 5000, 2644), 'storm_49': (0, 1560, 3744, 3666)}.items()):
        a = np.asarray(photo(name).crop(box).resize((1280, 720), Image.LANCZOS), np.float32) / 255
        l = (a @ np.array([0.35, 0.45, 0.2], np.float32))[..., None]
        l = np.clip(l / np.percentile(l, 99.7), 0, 1)
        # All four are the same night: cold, nearly without colour.
        tone = l ** 0.8 * np.array([0.90, 0.93, 1.0]) + 0.16 * (a - a.mean(-1, keepdims=True))
        save(f'gui/storm_{n}', tone)


ALL = {'frost': frost, 'glass': glass, 'bolts': bolts, 'storm': storm}
if __name__ == '__main__':
    for what in sys.argv[1:] or ALL:
        ALL[what]()
