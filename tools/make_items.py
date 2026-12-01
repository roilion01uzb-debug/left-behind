"""Draws the mod's item and block textures (16x16, vanilla scale) and writes their models.

Our own pixel art: the old rose, the faded compass (32 needle frames) and the return bell.
Run from the repository root: python3 tools/make_items.py
"""
import json
import math
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "leftbehind")


def save(img, *path):
    out = os.path.join(ROOT, "textures", *path)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    img.save(out)


def write(obj, *path):
    out = os.path.join(ROOT, *path)
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def from_map(rows, palette):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != "." and ch in palette:
                img.putpixel((x, y), palette[ch])
    return img


# ---- the old rose -------------------------------------------------------------------------------
# A plain red rose on a long stem, the kind the world had before the poppy: a closed cup of petals,
# two leaves, one thorn.
ROSE = [
    "................",
    "................",
    "......aBb.......",
    ".....aRRBb......",
    "....aRrRRBb.....",
    "....RrDRrRB.....",
    "....bRRDRRb.....",
    ".....bRRRb......",
    "......sGs.......",
    ".......G..LL....",
    "..LL...G.LlL....",
    "..LlL..GLL......",
    "...LLL.G........",
    ".......Gt.......",
    ".......G........",
    ".......G........",
]
ROSE_PAL = {
    "R": (196, 28, 36, 255),   # petal
    "r": (226, 62, 58, 255),   # petal, lit
    "B": (138, 14, 24, 255),   # petal, shade
    "b": (104, 10, 20, 255),   # petal edge, deep shade
    "a": (232, 88, 80, 255),   # petal tip in the light
    "D": (88, 6, 16, 255),     # the heart of the cup
    "s": (58, 102, 34, 255),   # sepal
    "G": (66, 120, 38, 255),   # stem
    "L": (78, 140, 46, 255),   # leaf
    "l": (112, 172, 70, 255),  # leaf vein, lit
    "t": (120, 88, 52, 255),   # thorn
}

# ---- the return bell ----------------------------------------------------------------------------
# A small brass hand bell with a turned wooden handle, the kind that sat by a door.
BELL = [
    "................",
    ".......hh.......",
    "......hHHh......",
    ".......hh.......",
    ".......kk.......",
    "......yYYo......",
    ".....yYWYYo.....",
    ".....yYWYYo.....",
    "....yYYWYYYo....",
    "....yYYYYYYo....",
    "...yYYYYYYYYo...",
    "...oooooooooo...",
    "...dddddddddd...",
    "......ccc.......",
    ".......c........",
    "................",
]
BELL_PAL = {
    "h": (92, 62, 38, 255),    # handle
    "H": (128, 90, 56, 255),   # handle, lit
    "k": (70, 50, 30, 255),    # collar
    "y": (164, 120, 42, 255),  # brass edge
    "Y": (206, 160, 62, 255),  # brass
    "W": (246, 222, 150, 255),  # highlight
    "o": (126, 88, 30, 255),   # brass shade
    "d": (96, 64, 24, 255),    # lip
    "c": (70, 60, 52, 255),    # clapper
}


# ---- the faded compass --------------------------------------------------------------------------
# A compass gone pale: a worn tin rim, a face the colour of old paper, a needle whose red has nearly gone.

def compass_frame(angle):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rim_dark = (92, 92, 98, 255)
    rim = (150, 148, 150, 255)
    rim_lit = (190, 188, 184, 255)
    face = (214, 206, 184, 255)
    face_shade = (190, 180, 158, 255)
    tick = (150, 140, 122, 255)
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d <= 7.35:
                if d > 6.0:
                    lit = (x - cx) + (y - cy) < -2
                    shade = (x - cx) + (y - cy) > 3
                    img.putpixel((x, y), rim_lit if lit else rim_dark if shade else rim)
                else:
                    img.putpixel((x, y), face_shade if (x - cx) + (y - cy) > 4 else face)
    for (x, y) in [(7, 2), (8, 2), (2, 7), (2, 8), (13, 7), (13, 8), (7, 13), (8, 13)]:
        img.putpixel((x, y), tick)
    # The needle: faded red to the north, grey to the south. Angle 0 points up.
    red = (176, 92, 86, 255)
    red_tip = (196, 112, 102, 255)
    grey = (104, 104, 110, 255)
    for i in range(0, 50):
        t = i / 49.0
        for sign, colour, length in ((1, red, 4.6), (-1, grey, 3.6)):
            r = t * length
            px = cx + math.sin(angle) * r * sign
            py = cy - math.cos(angle) * r * sign
            xi, yi = int(round(px)), int(round(py))
            if 0 <= xi < 16 and 0 <= yi < 16:
                img.putpixel((xi, yi), red_tip if sign == 1 and t > 0.8 else colour)
    img.putpixel((7, 7), (60, 58, 60, 255))
    img.putpixel((8, 8), (60, 58, 60, 255))
    img.putpixel((7, 8), (80, 78, 80, 255))
    img.putpixel((8, 7), (80, 78, 80, 255))
    return img


def main():
    save(from_map(ROSE, ROSE_PAL), "block", "old_rose.png")
    save(from_map(BELL, BELL_PAL), "item", "return_bell.png")
    for i in range(32):
        # Like vanilla's frames: frame 16 points straight ahead (up), frame 24 to the right, frame 0 back at you.
        save(compass_frame(math.pi * 2 * (i - 16) / 32), "item", "faded_compass_%02d.png" % i)

    write({"variants": {"": {"model": "leftbehind:block/old_rose"}}}, "blockstates", "old_rose.json")
    write({"variants": {"": {"model": "leftbehind:block/potted_old_rose"}}}, "blockstates", "potted_old_rose.json")
    write({"parent": "minecraft:block/cross", "textures": {"cross": "leftbehind:block/old_rose"}}, "models", "block", "old_rose.json")
    write({"parent": "minecraft:block/flower_pot_cross", "textures": {"plant": "leftbehind:block/old_rose"}}, "models", "block", "potted_old_rose.json")
    write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:block/old_rose"}}, "models", "item", "old_rose.json")
    write({"model": {"type": "minecraft:model", "model": "leftbehind:item/old_rose"}}, "items", "old_rose.json")

    write({"parent": "minecraft:item/handheld", "textures": {"layer0": "leftbehind:item/return_bell"}}, "models", "item", "return_bell.json")
    write({"model": {"type": "minecraft:model", "model": "leftbehind:item/return_bell"}}, "items", "return_bell.json")

    for i in range(32):
        write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:item/faded_compass_%02d" % i}},
              "models", "item", "faded_compass_%02d.json" % i)
    # Same layout as vanilla's compass: the needle value runs 0..32, and frame 16 points straight ahead.
    entries = []
    for k in range(33):
        threshold = 0.0 if k == 0 else k - 0.5
        frame = (16 + k) % 32
        entries.append({"model": {"type": "minecraft:model", "model": "leftbehind:item/faded_compass_%02d" % frame}, "threshold": threshold})
    write({"model": {"type": "minecraft:range_dispatch", "property": "minecraft:compass", "target": "lodestone", "scale": 32.0,
                     "entries": entries}}, "items", "faded_compass.json")


if __name__ == "__main__":
    main()
