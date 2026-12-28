#!/usr/bin/env python3
"""Real smoke for Dread: a small 3D gas simulation, lit and drawn to a sheet of pictures (a flipbook) the game plays.

The gas is pushed around by its own swirls, rises where it is hot and can't go through the ground. Air can't be squeezed, which
is solved exactly with Fourier transforms. Each picture is then looked at from the side, with light falling through the smoke.

  python3 smoke.py burst|puff|wisp|fire|all [size of the grid]
"""
import os
import sys

import numpy as np
from numba import njit, prange
from PIL import Image
from scipy import fft
from scipy.ndimage import gaussian_filter, map_coordinates, zoom

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.environ.get('OUT') or os.path.join(HERE, '..', '..', 'src', 'client', 'resources', 'assets', 'dread', 'textures', 'fx')


@njit(parallel=True, fastmath=True, cache=True)
def carry(f, u, v, w, dt, odd):
    """Where did what is here now come from? odd: it turns round at the ground (the upward speed)."""
    nx, ny, nz = f.shape
    out = np.empty_like(f)
    for i in prange(nx):
        for j in range(ny):
            for k in range(nz):
                x, y, z = i - dt * u[i, j, k], j - dt * v[i, j, k], k - dt * w[i, j, k]
                s = 1.0
                if z < 0.0:
                    z = -z - 1.0 if z < -1.0 else 0.0
                    s = -1.0 if odd else 1.0
                x, y, z = min(max(x, 0.0), nx - 1.001), min(max(y, 0.0), ny - 1.001), min(max(z, 0.0), nz - 1.001)
                a, b, c = int(x), int(y), int(z)
                p, q, r = x - a, y - b, z - c
                low = (f[a, b, c] * (1 - p) + f[a + 1, b, c] * p) * (1 - q) + (f[a, b + 1, c] * (1 - p) + f[a + 1, b + 1, c] * p) * q
                high = (f[a, b, c + 1] * (1 - p) + f[a + 1, b, c + 1] * p) * (1 - q) + (f[a, b + 1, c + 1] * (1 - p) + f[a + 1, b + 1, c + 1] * p) * q
                out[i, j, k] = s * (low * (1 - r) + high * r)
    return out


@njit(parallel=True, fastmath=True, cache=True)
def bounded(f, new, u, v, w, dt):
    """What was carried may not be more or less than anything it came from."""
    nx, ny, nz = f.shape
    for i in prange(nx):
        for j in range(ny):
            for k in range(nz):
                a = int(min(max(i - dt * u[i, j, k], 0.0), nx - 1.001))
                b = int(min(max(j - dt * v[i, j, k], 0.0), ny - 1.001))
                c = int(min(max(k - dt * w[i, j, k], 0.0), nz - 1.001))
                lo, hi = f[a, b, c], f[a, b, c]
                for d in range(8):
                    q = f[a + (d & 1), b + ((d >> 1) & 1), c + (d >> 2)]
                    lo, hi = min(lo, q), max(hi, q)
                new[i, j, k] = min(max(new[i, j, k], lo), hi)
    return new


def sharp(f, u, v, w, dt, odd=False):
    """Carried there and back again; what got blurred on the way is put back (MacCormack)."""
    there = carry(f, u, v, w, dt, odd)
    back = carry(there, u, v, w, -dt, odd)
    return bounded(f, there + 0.5 * (f - back), u, v, w, dt)


class Air:
    def __init__(self, n, tall):
        self.shape = (n, n, tall)
        self.u, self.v, self.w, self.smoke, self.heat, self.fuel = (np.zeros(self.shape, np.float32) for _ in range(6))
        self.kx = (2 * np.pi * fft.fftfreq(n))[:, None, None].astype(np.float32)
        self.ky = (2 * np.pi * fft.fftfreq(n))[None, :, None].astype(np.float32)
        self.kz = (np.pi * np.arange(tall) / tall)[None, None, :].astype(np.float32)
        self.k2 = self.kx ** 2 + self.ky ** 2 + self.kz ** 2
        self.k2[0, 0, 0] = 1
        e = np.arange(n)
        side = np.clip(np.minimum(e, n - 1 - e) / (n * 0.09), 0, 1)
        top = np.clip((tall - 1 - np.arange(tall)) / (tall * 0.09), 0, 1)
        self.open = (side[:, None, None] * side[None, :, None] * top[None, None, :]).astype(np.float32) ** 0.5
        self.chance = np.random.default_rng(23)
        self.gusts = whirls(self.shape, 23)

    def settle(self):
        """Takes out everything that would squeeze the air."""
        flat = lambda f: fft.fftn(fft.dct(f, 2, axis=2, workers=4), axes=(0, 1), workers=4)
        U, V = flat(self.u), flat(self.v)
        W = fft.fftn(fft.dst(self.w, 2, axis=2, workers=4), axes=(0, 1), workers=4)
        W = np.concatenate([np.zeros_like(W[:, :, :1]), W[:, :, :-1]], 2)
        p = -(1j * self.kx * U + 1j * self.ky * V + self.kz * W) / self.k2
        U -= 1j * self.kx * p
        V -= 1j * self.ky * p
        W += self.kz * p
        W = np.concatenate([W[:, :, 1:], np.zeros_like(W[:, :, :1])], 2)
        up = lambda F, back: back(fft.ifftn(F, axes=(0, 1), workers=4).real, 2, axis=2, workers=4).astype(np.float32)
        self.u, self.v, self.w = up(U, fft.idct), up(V, fft.idct), up(W, fft.idst)

    def swirl(self, much, dt):
        """Small whirls are lost to blur first; this gives them their strength back."""
        d = lambda f, a: np.gradient(f, axis=a)
        a, b, c = d(self.w, 1) - d(self.v, 2), d(self.u, 2) - d(self.w, 0), d(self.v, 0) - d(self.u, 1)
        s = np.sqrt(a * a + b * b + c * c)
        x, y, z = (d(s, i) for i in range(3))
        n = np.sqrt(x * x + y * y + z * z) + 1e-4
        x, y, z = x / n, y / n, z / n
        self.u += dt * much * (y * c - z * b)
        self.v += dt * much * (z * a - x * c)
        self.w += dt * much * (x * b - y * a)

    def stir(self, much):
        """Whirls of every size down to the smallest, wherever there is smoke. Without them it swells up like balloons."""
        roll = tuple(int(q) for q in self.chance.integers(0, self.shape[0], 3))
        here = much * np.clip(self.smoke * 4, 0, 1)
        for f, g in zip((self.u, self.v, self.w), self.chance.permutation(3)):
            f += here * np.roll(self.gusts[g], roll, (0, 1, 2)) * self.chance.choice((-1, 1))

    def step(self, dt, rise, much, cool, thin, weigh=0.0):
        self.w += dt * (rise * self.heat - weigh * self.smoke)
        self.swirl(much, dt)
        self.settle()
        u, v, w = self.u, self.v, self.w
        self.u, self.v, self.w = sharp(u, u, v, w, dt), sharp(v, u, v, w, dt), sharp(w, u, v, w, dt, True)
        self.smoke, self.heat = sharp(self.smoke, u, v, w, dt), sharp(self.heat, u, v, w, dt)
        self.smoke *= np.exp(-thin * dt) * self.open ** (dt * 0.5)
        self.heat *= np.exp(-cool * dt)
        for f in (self.u, self.v, self.w):
            f *= self.open ** (dt * 0.5)


def whirls(shape, seed, big=0.10, fall=1.5):
    """Three random winds with whirls of every size, the big ones strongest, as in real turbulence."""
    r = np.random.default_rng(seed)
    k = np.sqrt(sum((np.fft.fftfreq(q)[tuple(slice(None) if a == i else None for a in range(3))]) ** 2 for i, q in enumerate(shape)))
    least = 1.0 / (big * shape[0])
    much = np.where(k > 0, np.maximum(k, least) ** -(fall + 1.0), 0) * np.exp(-(least / np.maximum(k, 1e-6)) ** 2 * 0.5)
    out = []
    for i in range(3):
        f = fft.ifftn(fft.fftn(r.normal(size=shape).astype(np.float32), workers=4) * much, workers=4).real
        out.append((f / f.std()).astype(np.float32))
    return out


def noise(shape, size, seed, octaves=3):
    """Soft random clouds between 0 and 1."""
    r = np.random.default_rng(seed)
    total = np.zeros(shape, np.float32)
    for octave in range(octaves):
        s = size / 2 ** octave
        small = r.random([int(np.ceil(a / s)) + 3 for a in shape]).astype(np.float32)
        total += zoom(small, s, order=1)[: shape[0], : shape[1], : shape[2]] / 2 ** octave
    return (total - total.min()) / (total.max() - total.min())


@njit(parallel=True, fastmath=True, cache=True)
def shade(d, lx, ly, lz, step, count):
    """How much smoke lies between each place and the light."""
    nx, ny, nz = d.shape
    out = np.zeros_like(d)
    for i in prange(nx):
        for j in range(ny):
            for k in range(nz):
                s = 0.0
                for q in range(1, count + 1):
                    x, y, z = i + lx * step * q, j + ly * step * q, k + lz * step * q
                    if x < 0 or y < 0 or z < 0 or x >= nx - 1 or y >= ny - 1 or z >= nz - 1:
                        break
                    a, b, c = int(x), int(y), int(z)
                    p, e, r = x - a, y - b, z - c
                    s += ((d[a, b, c] * (1 - p) + d[a + 1, b, c] * p) * (1 - e) + (d[a, b + 1, c] * (1 - p) + d[a + 1, b + 1, c] * p) * e) * (1 - r) \
                        + ((d[a, b, c + 1] * (1 - p) + d[a + 1, b, c + 1] * p) * (1 - e) + (d[a, b + 1, c + 1] * (1 - p) + d[a + 1, b + 1, c + 1] * p) * e) * r
                out[i, j, k] = s * step
    return out


def look(smoke, thick, fire=None):
    """Seen from the side: (height, width, rgba), not yet premultiplied; and what glows by itself on its own."""
    s = thick * smoke
    light = np.array([-0.45, -0.55, 0.70])
    light = light / np.linalg.norm(light)
    through, sky = shade(s, *light, 2.0, 26), shade(s, 0.0, 0.0, 1.0, 2.5, 18)
    # Light that has bounced around inside comes out softer and reaches further.
    lit = 0.86 * np.exp(-1.5 * through) + 0.24 * np.exp(-0.3 * through) + 0.20 * np.exp(-0.8 * sky) + 0.03
    front = np.cumsum(s, 1) - s
    seen = np.exp(-front) * (1 - np.exp(-s))
    alpha = 1 - np.exp(-s.sum(1))
    grey = (seen * lit).sum(1) / np.maximum(alpha, 1e-4)
    glow = None if fire is None else (np.exp(-front * 0.5) * fire).sum(1)
    turn = lambda f: f.T[::-1]
    return turn(grey), turn(alpha), None if glow is None else turn(glow)


def ember(t):
    """The colour of something this hot, from black through deep red and orange to nearly white."""
    t = np.clip(t, 0, None)
    return np.stack([1 - np.exp(-3.2 * t), 1 - np.exp(-1.05 * t ** 1.45), 1 - np.exp(-0.30 * t ** 2.1)], -1)


def sheet(name, frames, across, size):
    rows = int(np.ceil(len(frames) / across))
    page = np.zeros((rows * size, across * size, 4), np.uint8)
    for i, f in enumerate(frames):
        f = np.stack([zoom(f[..., c], size / f.shape[0], order=3)[:size, :size] for c in range(4)], -1)
        # Nothing may touch the edge of its square.
        e = np.minimum(np.arange(size), size - 1 - np.arange(size)) / (size * 0.05)
        fade = np.clip(e, 0, 1)[None, :] * np.clip(np.arange(size) / (size * 0.05), 0, 1)[:, None]
        if (f[..., 3] > 0.99).all():
            f[..., :3] *= fade[..., None]
        else:
            f[..., 3] *= fade
        page[i // across * size: (i // across + 1) * size, i % across * size: (i % across + 1) * size] = np.clip(f * 255 + 0.5, 0, 255).astype(np.uint8)
    os.makedirs(OUT, exist_ok=True)
    # What is only light doesn't need to be see-through.
    Image.fromarray(page[..., :3] if (np.asarray(frames[0])[..., 3] == 1).all() else page).save(os.path.join(OUT, name + '.png'), compress_level=9)
    with open(os.path.join(OUT, name + '.png.mcmeta'), 'w') as f:
        f.write('{"texture": {"blur": true, "clamp": true}}\n')
    print(name, page.shape, os.path.getsize(os.path.join(OUT, name + '.png')) // 1024, 'KB', flush=True)


def place(n, tall):
    x, y, z = np.meshgrid(np.arange(n), np.arange(n), np.arange(tall), indexing='ij')
    return (x - n / 2) / n, (y - n / 2) / n, z / n


def spread(x, y, z, below, seed, fine):
    """The way out of a point below here, and how hard it goes that way: in some directions much harder than in others."""
    q = np.sqrt(x * x + y * y + (z + below) ** 2) + 1e-6
    way = np.stack([x / q, y / q, (z + below) / q])
    lumps = noise((64, 64, 64), 64 / fine, seed)
    hard = map_coordinates(lumps, (way * 0.45 + 0.5) * 60, order=1)
    return q, way, np.clip((hard - 0.32) / 0.45, 0, 1.3) ** 2


def burst(n):
    """Earth thrown up where something hits the ground: a fan of jets that slow down, fall apart and hang there as dust."""
    air = Air(n, n)
    x, y, z = place(n, n)
    r = np.sqrt(x * x + y * y)
    q, way, hard = spread(x, y, z, 0.10, 4, 15)
    lump = noise(air.shape, n * 0.08, 1, 4)
    frames = []
    for f in range(36):
        for sub in range(2):
            if f < 5:
                foot = np.exp(-(r / 0.17) ** 4 - (z / 0.06) ** 2)
                air.smoke = np.maximum(air.smoke, (1.5 * foot * np.clip(lump * 1.7 - 0.25, 0, 1) * (0.25 + hard) * (1 - f / 6)).astype(np.float32))
                push = n * 0.085 * (1 - f / 5) ** 1.5 * foot * (0.30 + hard)
                air.u += (push * 0.95 * way[0]).astype(np.float32)
                air.v += (push * 0.95 * way[1]).astype(np.float32)
                air.w += (push * (0.5 + 1.5 * way[2])).astype(np.float32)
            air.stir(n * 0.0042 * np.exp(-f / 14))
            air.step(0.6, 0.0, 0.16, 0.05, 0.004 + 0.0012 * f, n * 0.00035)
        grey, alpha, _ = look(air.smoke, 0.34)
        frames.append(np.stack([grey, grey, grey, alpha * np.clip((36 - f) / 16, 0, 1)], -1))
    sheet('burst', frames, 6, 224)


def puff(n):
    """A ball of dust that swells, tears and thins out. It has no up or down, so it can be turned any way."""
    air = Air(n, n)
    x, y, z = place(n, n)
    z = z - 0.5
    q, way, hard = spread(x, y, z, 0.0, 9, 6)
    lump = noise(air.shape, n * 0.11, 6, 4)
    frames = []
    for f in range(36):
        for sub in range(2):
            if f < 4:
                ball = np.exp(-(q / 0.15) ** 3)
                air.smoke = np.maximum(air.smoke, (1.4 * ball * np.clip(lump * 1.8 - 0.3, 0, 1) * (0.35 + hard)).astype(np.float32))
                push = n * 0.052 * (1 - f / 4) * ball * (0.15 + hard)
                air.u += (push * way[0]).astype(np.float32)
                air.v += (push * way[1]).astype(np.float32)
                air.w += (push * way[2]).astype(np.float32)
            air.stir(n * 0.0040 * np.exp(-f / 20))
            air.step(0.6, 0.0, 0.14, 0.05, 0.004 + 0.0014 * f)
        grey, alpha, _ = look(air.smoke, 0.24)
        frames.append(np.stack([grey, grey, grey, alpha * np.clip((36 - f) / 18, 0, 1)], -1))
    sheet('puff', frames, 6, 224)


def wisp(n):
    """Slow smoke that never ends: it rises from a small place, curls and comes apart. The end runs into the beginning."""
    air = Air(n, n)
    x, y, z = place(n, n)
    frames, lead, length, over = [], 46, 36, 12
    for f in range(lead + length + over):
        for sub in range(2):
            t = (f + sub / 2) * 0.35
            src = np.zeros(air.shape, np.float32)
            for i in range(3):
                a = i * 2.1 + 0.4 * np.sin(t * 0.7 + i)
                cx, cy = 0.055 * np.cos(a + t * 0.25), 0.055 * np.sin(a + t * 0.25)
                src += np.exp(-((x - cx) ** 2 + (y - cy) ** 2 + (z - 0.07) ** 2) / 0.0007).astype(np.float32)
            air.smoke = np.maximum(air.smoke, src * 0.8)
            air.heat = np.maximum(air.heat, src * 0.9)
            air.u += (n * 0.0007 * np.sin(z * 9 + t * 0.9) * np.cos(y * 5 + t * 0.6) * (z > 0.1)).astype(np.float32)
            air.v += (n * 0.0007 * np.sin(z * 7 - t * 0.8 + 2) * np.cos(x * 6 - t * 0.5) * (z > 0.1)).astype(np.float32)
            air.stir(n * 0.0011)
            air.step(0.6, n * 0.0022, 0.05, 0.016, 0.022)
        if f >= lead:
            grey, alpha, _ = look(air.smoke, 0.30)
            frames.append(np.stack([grey * alpha, grey * alpha, grey * alpha, alpha], -1))
    # The last pictures fade into the ones before the first.
    for i in range(over):
        t = (i + 0.5) / over
        frames[i] = frames[i] * t + frames[length + i] * (1 - t)
    frames = frames[:length]
    # For the light of a fire on it: only how much of it there is, on black.
    sheet('wisp_light', [np.stack([f[..., 0], f[..., 0], f[..., 0], np.ones_like(f[..., 0])], -1) for f in frames], 6, 128)
    for f in frames:
        f[..., :3] /= np.maximum(f[..., 3:], 1e-3)
    sheet('wisp', frames, 6, 224)


def fire(n):
    """A gout of fire that burns out and leaves its smoke. The fire is on a sheet of its own, because it is light and not a thing."""
    air = Air(n, n)
    x, y, z = place(n, n)
    r = np.sqrt(x * x + y * y) + 1e-6
    lump = noise(air.shape, n * 0.10, 5, 4)
    dark, hot = [], []
    chance = np.random.default_rng(11)
    tongues = [(0.13 * np.cos(i * 1.05), 0.13 * np.sin(i * 1.05), int(chance.integers(0, 4)), chance.uniform(0.028, 0.055), chance.uniform(0.6, 1.7), chance.uniform(1.4, 4.4)) for i in range(6)]
    tongues.append((0.01, 0.0, 0, 0.06, 0.0, 3.6))
    for f in range(36):
        for sub in range(2):
            for px, py, late, size, out, up in tongues:
                if not late <= f < late + 8:
                    continue
                q = np.sqrt((x - px) ** 2 + (y - py) ** 2) + 1e-6
                foot = np.exp(-(q / size) ** 2 - ((z - 0.03) / 0.045) ** 2) * (0.35 + np.roll(lump, f * n // 24, 0))
                air.heat = np.maximum(air.heat, (2.2 * foot * (1 - (f - late) / 11)).astype(np.float32))
                air.smoke = np.maximum(air.smoke, (0.7 * foot).astype(np.float32))
                push = n * 0.022 * (1 - (f - late) / 9) * foot
                air.u += (push * out * px / 0.1).astype(np.float32)
                air.v += (push * out * py / 0.1).astype(np.float32)
                air.w += (push * up).astype(np.float32)
            air.stir(n * 0.0050 * np.exp(-f / 24))
            air.step(0.6, n * 0.0030, 0.20, 0.062, 0.020)
        flame = np.clip(air.heat - 0.13, 0, None) ** 1.5
        grey, alpha, glow = look(air.smoke, 0.26, flame)
        dark.append(np.stack([grey * 0.55, grey * 0.52, grey * 0.5, alpha * np.clip((36 - f) / 12, 0, 1)], -1))
        # Black is nothing: it is laid over the picture as light. The hottest of it is still orange, or it would be a white ball.
        hot.append(np.concatenate([ember(glow * 0.34), np.ones_like(glow)[..., None]], -1))
    sheet('fire_smoke', dark, 6, 224)
    sheet('fire', hot, 6, 224)


ALL = {'burst': burst, 'puff': puff, 'wisp': wisp, 'fire': fire}
if __name__ == '__main__':
    n = int(sys.argv[2]) if len(sys.argv) > 2 else 144
    for name in ALL if sys.argv[1] == 'all' else [sys.argv[1]]:
        ALL[name](n)
