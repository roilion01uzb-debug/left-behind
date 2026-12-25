#!/usr/bin/env python3
"""Dread's screen textures: textures/gui/vignette.png, grain_0..3.png, glow.png. (The sounds: make_sounds.py.)

Usage: python3 dread/tools/make_textures.py
"""
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '..', 'src', 'client', 'resources', 'assets', 'dread')


def textures():
    gui = os.path.join(ASSETS, 'textures', 'gui')
    os.makedirs(gui, exist_ok=True)
    w, h = 512, 288
    yy, xx = np.mgrid[0:h, 0:w]
    dx = (xx - w / 2) / (w / 2)
    dy = (yy - h / 2) / (h / 2)
    r = np.sqrt(dx ** 2 * 0.85 + dy ** 2)
    a = np.clip((r - 0.45) / 0.85, 0, 1) ** 1.6
    img = np.zeros((h, w, 4), np.uint8)
    img[..., 3] = (a * 255).astype(np.uint8)
    Image.fromarray(img, 'RGBA').save(os.path.join(gui, 'vignette.png'))
    for i in range(4):
        r2 = np.random.default_rng(100 + i)
        v = r2.random((128, 128))
        img = np.zeros((128, 128, 4), np.uint8)
        light = v > 0.5
        img[..., 0:3] = np.where(light[..., None], 255, 0)
        img[..., 3] = (np.abs(v - 0.5) * 2 * 150).astype(np.uint8)
        Image.fromarray(img, 'RGBA').save(os.path.join(gui, f'grain_{i}.png'))
    g = 128
    yy, xx = np.mgrid[0:g, 0:g]
    rr = np.sqrt(((xx - g / 2 + 0.5) / (g / 2)) ** 2 + ((yy - g / 2 + 0.5) / (g / 2)) ** 2)
    glow = np.zeros((g, g, 4), np.uint8)
    glow[..., 0:3] = 255
    glow[..., 3] = (np.clip(1 - rr, 0, 1) ** 2.2 * 255).astype(np.uint8)
    Image.fromarray(glow, 'RGBA').save(os.path.join(gui, 'glow.png'))
    print('wrote textures')


if __name__ == '__main__':
    textures()
