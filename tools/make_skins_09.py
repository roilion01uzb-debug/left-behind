#!/usr/bin/env python3
"""Draws Alex's skin for 0.9 from scratch (no copied pixels): a traveller with copper hair in a tail, a green-grey
jacket with a satchel strap, rolled sleeves, brown trousers and worn boots. Slim arms (3 wide), and a 64 by 80 sheet
so the tail of hair has room at the bottom.

Usage: python3 tools/make_skins_09.py
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_skins import Skin, paper_doll, ROOT  # noqa: E402
from PIL import Image  # noqa: E402


def alex():
    s = Skin(height=80, seed=61)
    s.extra["rarm"] = (40, 16, 3, 12, 4)
    s.extra["larm"] = (32, 48, 3, 12, 4)
    s.extra["rsleeve"] = (40, 32, 3, 12, 4)
    s.extra["lsleeve"] = (48, 48, 3, 12, 4)
    s.extra["tail"] = (0, 64, 3, 6, 2)
    skin, skin_d = (240, 204, 176), (220, 180, 152)
    freckle = (204, 150, 118)
    hair, hair_d, hair_l = (176, 84, 40), (138, 60, 28), (204, 112, 58)
    eye = (74, 128, 92)
    jacket, jacket_d, jacket_l = (92, 112, 92), (70, 88, 72), (112, 134, 110)
    shirt = (226, 214, 188)
    strap, strap_d = (120, 78, 46), (96, 60, 34)
    trousers, trousers_d = (112, 82, 58), (88, 64, 44)
    boot, boot_d = (62, 48, 40), (44, 34, 28)
    tie = (52, 60, 56)

    # head: hair over the top, back and sides, a fringe swept to one side
    s.box("head", skin)
    s.fill("head", "top", hair)
    s.fill("head", "back", hair)
    s.rect("head", "back", 2, 0, 5, 7, hair_d, 4)
    for side in ("right", "left"):
        s.fill("head", side, hair)
        ear = 4 if side == "right" else 3
        s.rect("head", side, ear - 1, 4, ear, 5, skin)
        s.rect("head", side, 0, 6, 7, 7, hair_d)
    s.fill("head", "bottom", skin_d)
    s.rect("head", "front", 0, 0, 7, 1, hair)
    s.rect("head", "front", 0, 2, 4, 2, hair)
    s.rect("head", "front", 5, 2, 7, 2, hair_l, 3)
    s.px("head", "front", 0, 3, hair)
    s.px("head", "front", 7, 3, hair_d)
    s.px("head", "front", 0, 4, hair_d)
    s.px("head", "front", 7, 4, hair_d)
    s.rect("head", "front", 1, 3, 3, 3, hair_d, 2)   # the fringe falls over one brow
    s.px("head", "front", 2, 4, (250, 250, 248)); s.px("head", "front", 1, 4, eye)
    s.px("head", "front", 5, 4, (250, 250, 248)); s.px("head", "front", 6, 4, eye)
    s.px("head", "front", 1, 5, freckle); s.px("head", "front", 3, 5, freckle)
    s.px("head", "front", 4, 5, freckle); s.px("head", "front", 6, 5, freckle)
    s.rect("head", "front", 3, 6, 4, 6, (196, 120, 106), 2)
    # hat layer: loose strands that stand off the head
    s.rect("hat", "front", 4, 0, 7, 1, hair_l, 4)
    s.px("hat", "front", 7, 2, hair_l)
    s.rect("hat", "top", 0, 0, 7, 7, hair_l, 8)
    for x in range(0, 8, 2):
        s.px("hat", "top", x, 3, (0, 0, 0, 0), 0)
        s.px("hat", "top", x + 1, 5, (0, 0, 0, 0), 0)
    s.rect("hat", "back", 3, 1, 4, 1, tie, 2)          # where the tail is tied
    # the tail of hair (an extra cube at the back of the head)
    s.box("tail", hair, 8)
    s.rect("tail", "back", 0, 0, 2, 0, tie, 2)
    s.rect("tail", "front", 0, 0, 2, 0, tie, 2)
    s.rect("tail", "back", 1, 2, 1, 5, hair_d, 3)
    s.fill("tail", "bottom", hair_l)

    # body: jacket open over a shirt, the satchel strap from one shoulder to the other hip
    s.box("body", jacket)
    s.rect("body", "front", 3, 0, 4, 11, shirt)
    s.rect("body", "front", 2, 0, 2, 11, jacket_d, 3)
    s.rect("body", "front", 5, 0, 5, 11, jacket_d, 3)
    s.rect("body", "front", 3, 0, 4, 0, skin_d, 2)
    for i in range(8):
        s.px("body", "front", 7 - i, i + 1, strap)
        s.px("body", "front", 7 - i, i + 2, strap_d)
    for i in range(8):
        s.px("body", "back", i, i + 1, strap)
        s.px("body", "back", i, i + 2, strap_d)
    s.band("body", 10, 10, jacket_d)
    s.rect("body", "front", 0, 9, 1, 11, strap, 3)        # the satchel itself, at the hip
    s.px("body", "front", 1, 10, (200, 180, 120))
    s.fill("body", "top", jacket_l)
    s.fill("body", "bottom", trousers_d)
    s.darken_gradient("body", 0.12)
    # jacket layer: a collar
    s.rect("jacket", "front", 1, 0, 2, 1, jacket_l, 3)
    s.rect("jacket", "front", 5, 0, 6, 1, jacket_l, 3)

    def arm(part):
        s.box(part, skin)
        s.band(part, 0, 5, jacket)
        s.band(part, 5, 6, jacket_l)          # the rolled sleeve
        s.band(part, 6, 6, jacket_d)
        s.fill(part, "top", jacket)
        s.band(part, 11, 11, skin_d, 3)
        s.fill(part, "bottom", skin_d)
    arm("rarm"); arm("larm")

    def leg(part):
        s.box(part, trousers)
        s.band(part, 0, 0, trousers_d)
        s.band(part, 8, 11, boot)
        s.band(part, 8, 8, boot_d)
        s.band(part, 11, 11, boot_d)
        s.fill(part, "top", trousers)
        s.fill(part, "bottom", boot_d)
        s.darken_gradient(part, 0.1)
    leg("rleg"); leg("lleg")
    s.rect("rleg", "front", 1, 3, 2, 4, trousers_d, 3)     # a patch on one knee
    s.save("alex")
    return s


if __name__ == "__main__":
    s = alex()
    os.makedirs(os.path.join(ROOT, "build"), exist_ok=True)
    doll = paper_doll(s)
    Image.Image.save(doll, os.path.join(ROOT, "build/alex_preview.png"))
    print("alex written")
