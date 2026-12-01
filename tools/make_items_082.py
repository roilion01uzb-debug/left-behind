"""0.8.2 items and blocks: the old gear, the woven bandage, the surveyor's chalk, the two discs, the amber lantern,
the chalk mark, the seized lock and the six old maps. Our own pixel art, drawn here.
Run from the repository root: python3 tools/make_items_082.py
"""
import math
import os
import random
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(__file__))
from make_items import from_map, save, write  # noqa: E402

T = (0, 0, 0, 0)

# ---- the old gear -------------------------------------------------------------------------------
GEAR = [
    "................",
    "......yY.yY.....",
    "...yY.YYYYY.yY..",
    "...YYYYYYYYYYY..",
    "....YYWYYYYYo...",
    "..yYYWYYooYYYoo.",
    "..YYYWYo..oYYYo.",
    "....YYo....oYo..",
    "....YYo....oYo..",
    "..yYYYYo..oYYYo.",
    "..YYYYYYooYYYoo.",
    "....YYYYYYYYo...",
    "...YYYYYYYYYYo..",
    "...oo.YYYYo.oo..",
    "......oo.oo.....",
    "................",
]
GEAR_PAL = {"Y": (196, 150, 64, 255), "y": (226, 186, 96, 255), "W": (248, 224, 150, 255), "o": (124, 88, 36, 255)}

# ---- the woven bandage --------------------------------------------------------------------------
BANDAGE = [
    "................",
    "................",
    "......wwww......",
    "....wWgWWgWw....",
    "...wWWgWWgWWw...",
    "...WggggggggW...",
    "..wWWgWWgWWgWw..",
    "..WWWgWddgWgWW..",
    "..WggggdDggggW..",
    "..wWWgWddgWgWW..",
    "...WWWgWWgWWWs..",
    "...wggggggggWss.",
    "....wWgWWgWw.ss.",
    "......wwww....s.",
    "................",
    "................",
]
BANDAGE_PAL = {"W": (222, 208, 170, 255), "w": (180, 164, 126, 255), "g": (118, 146, 70, 255),
               "d": (150, 132, 96, 255), "D": (96, 82, 58, 255), "s": (200, 186, 150, 255)}

# ---- the surveyor's chalk -----------------------------------------------------------------------
CHALK = [
    "................",
    "............aW..",
    "...........aWWW.",
    "..........aWWWc.",
    ".........aWWWc..",
    "........aWWWc...",
    ".......aWWWc....",
    "......ttWWc.....",
    ".....tTTtc......",
    "....aWtTTt......",
    "...aWWWtt.......",
    "..aWWWc.........",
    "..WWWc..........",
    "..dWc...........",
    "...d............",
    "................",
]
CHALK_PAL = {"W": (238, 236, 226, 255), "a": (255, 255, 250, 255), "c": (190, 186, 172, 255),
             "t": (132, 96, 58, 255), "T": (170, 128, 80, 255), "d": (210, 206, 194, 255)}


def disc(label, mark=None):
    img = Image.new("RGBA", (16, 16), T)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 7.2:
                continue
            if d < 1.0:
                continue
            if d < 3.4:
                img.putpixel((x, y), label)
                continue
            groove = 34 + int(10 * (math.sin(d * 3.1) > 0.6))
            shine = 30 if (x - y) in (-1, 0) and d > 4 else 0
            img.putpixel((x, y), (groove + shine, groove + shine, groove + 6 + shine, 255))
    if mark:
        for (x, y) in mark[1]:
            img.putpixel((x, y), mark[0])
    return img


def lantern_block(glass, glow):
    """The amber lantern in vanilla's lantern layout: body sides at (0,2)-(6,9), top and bottom (0,9)-(6,15),
    cap sides (1,0)-(5,2), cap top (1,10)-(5,14), handle (11,1)-(14,5) and (11,6)-(14,12)."""
    img = Image.new("RGBA", (16, 16), T)
    iron = (52, 48, 46, 255)
    iron_l = (88, 82, 76, 255)
    # body side: frame with glass
    for y in range(2, 9):
        for x in range(0, 6):
            edge = x in (0, 5) or y in (2, 8)
            if edge:
                img.putpixel((x, y), iron if y != 2 else iron_l)
            else:
                k = 1.0 - abs(x - 2.5) / 3.5
                c = tuple(int(glass[i] + (glow[i] - glass[i]) * k * (0.6 + 0.4 * (y - 3) / 4)) for i in range(3)) + (255,)
                img.putpixel((x, y), c)
    # top and bottom
    for y in range(9, 15):
        for x in range(0, 6):
            edge = x in (0, 5) or y in (9, 14)
            img.putpixel((x, y), iron if edge else iron_l)
    for y in range(10, 14):
        for x in range(1, 5):
            img.putpixel((x, y), iron_l if (x + y) % 2 else iron)
    # cap sides
    for y in range(0, 2):
        for x in range(1, 5):
            img.putpixel((x, y), iron_l if y == 0 else iron)
    # handle
    for x in range(11, 14):
        for y in range(1, 5):
            if y == 1 or x in (11, 13):
                img.putpixel((x, y), iron)
        for y in range(6, 12):
            if x == 12:
                img.putpixel((x, y), iron if y % 2 else iron_l)
    return img


LANTERN_ITEM = [
    "................",
    "......kkkk......",
    "......k..k......",
    "......kkkk......",
    ".....iiiiii.....",
    "....iIIIIIIi....",
    "....iAaaaaAi....",
    "....iAaGGaAi....",
    "....iAaGGaAi....",
    "....iAaGGaAi....",
    "....iAaaaaAi....",
    "....iAAAAAAi....",
    "....iIIIIIIi....",
    ".....iiiiii.....",
    "................",
    "................",
]
LANTERN_PAL = {"k": (56, 52, 50, 255), "i": (52, 48, 46, 255), "I": (92, 86, 80, 255),
               "A": (196, 118, 30, 255), "a": (236, 162, 52, 255), "G": (255, 222, 132, 255)}


def chalk_mark():
    """An arrow drawn in chalk, pointing north (up the texture)."""
    img = Image.new("RGBA", (16, 16), T)
    rnd = random.Random(7)
    pts = [(8, y) for y in range(3, 14)] + [(8 - d, 3 + d) for d in range(1, 5)] + [(8 + d, 3 + d) for d in range(1, 5)]
    pts += [(7, y) for y in range(5, 13)]
    pts += [(8 - d, 4 + d) for d in range(1, 4)] + [(7 + d, 4 + d) for d in range(1, 4)]
    for (x, y) in pts:
        a = rnd.randint(150, 235)
        img.putpixel((x, y), (240, 238, 228, a))
    # a tick across the tail: counted
    for x in range(5, 11):
        img.putpixel((x, 12), (236, 234, 224, rnd.randint(120, 200)))
    return img


def seized_lock():
    img = Image.new("RGBA", (16, 16), T)
    rnd = random.Random(31)
    for y in range(16):
        for x in range(16):
            base = 58 + rnd.randint(-6, 6)
            c = (base, base - 2, base - 4)
            rust = (math.sin(x * 0.9 + y * 0.4) + math.cos(y * 1.3 - x * 0.2) + rnd.random()) > 1.3
            if rust:
                c = (150 + rnd.randint(-20, 20), 76 + rnd.randint(-12, 12), 34 + rnd.randint(-8, 8))
            if x in (0, 15) or y in (0, 15):
                c = (40, 38, 36)
            img.putpixel((x, y), c + (255,))
    for (x, y) in [(2, 2), (13, 2), (2, 13), (13, 13)]:
        img.putpixel((x, y), (120, 116, 108, 255))
        img.putpixel((x + 1, y + 1), (30, 28, 26, 255))
    # The mechanism: a ring, and an empty socket where a gear should sit.
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if 4.0 <= d < 5.0:
                img.putpixel((x, y), (102, 98, 92, 255))
            elif d < 4.0:
                ang = math.atan2(y - 7.5, x - 7.5)
                tooth = math.cos(ang * 8) > 0.3
                if d < 1.2:
                    img.putpixel((x, y), (124, 120, 112, 255))
                elif d < 2.6 or (tooth and d < 3.6):
                    img.putpixel((x, y), (16, 14, 14, 255))
                else:
                    img.putpixel((x, y), (70, 66, 62, 255))
    return img


# ---- the old maps -------------------------------------------------------------------------------
PAPER = (214, 196, 156)
INK = (62, 46, 34)


def paper(seed):
    img = Image.new("RGBA", (32, 32), T)
    rnd = random.Random(seed)
    for y in range(32):
        for x in range(32):
            edge = min(x, y, 31 - x, 31 - y)
            if edge == 0 and rnd.random() < 0.35:
                continue
            tone = rnd.randint(-10, 8) - (10 if edge <= 1 else 0)
            img.putpixel((x, y), (PAPER[0] + tone, PAPER[1] + tone, PAPER[2] + tone - 4, 255))
    # pin at the top
    img.putpixel((15, 1), (150, 40, 36, 255))
    img.putpixel((16, 1), (190, 60, 52, 255))
    return img


def world_map(stage):
    """The same land four times: the four regions split by the cross of the walls, the edge eaten further each time."""
    img = paper(100 + stage)
    rnd = random.Random(stage * 13 + 5)
    cols = {"paradise": (112, 150, 74), "woods": (62, 102, 58), "hell": (150, 64, 44), "remains": (120, 132, 150)}
    lo, hi = 4, 27
    shrink = [0, 1, 3, 5][stage]
    for y in range(lo, hi + 1):
        for x in range(lo, hi + 1):
            east = x >= 16
            south = y >= 16
            region = "paradise" if east and south else "woods" if south else "hell" if not east else "remains"
            # The edge creeps in; the far east (the Remains) goes first.
            limit = shrink + (2 if region == "remains" and stage >= 1 else 0) + (1 if region == "woods" and stage >= 2 else 0)
            edge = min(x - lo, y - lo, hi - x, hi - y)
            if edge < limit + rnd.random() * 1.4:
                continue
            if region == "remains" and rnd.random() < 0.25 + 0.15 * stage:
                continue
            c = cols[region]
            t = rnd.randint(-10, 10)
            img.putpixel((x, y), (c[0] + t, c[1] + t, c[2] + t, 255))
    for i in range(lo + shrink, hi - shrink + 1):
        img.putpixel((15, i), INK + (255,))
        img.putpixel((16, i), INK + (255,))
        img.putpixel((i, 15), INK + (255,))
        img.putpixel((i, 16), INK + (255,))
    # the house: a tiny square
    img.putpixel((19, 19), (40, 30, 24, 255))
    img.putpixel((20, 19), (40, 30, 24, 255))
    # tally marks along the bottom: which map this is
    for k in range(stage + 1):
        img.putpixel((5 + k * 2, 29), INK + (255,))
        img.putpixel((5 + k * 2, 30), INK + (255,))
    return img


def sketch_woods():
    img = paper(200)
    d = ImageDraw.Draw(img)
    pencil = (78, 74, 70, 255)
    for tx in (5, 11, 20, 26):
        d.line([(tx, 26), (tx, 15)], fill=pencil)
        d.polygon([(tx - 3, 19), (tx, 10), (tx + 3, 19)], outline=pencil)
    # birds
    for (bx, by) in ((9, 6), (15, 4), (22, 7)):
        d.point([(bx - 1, by), (bx, by + 1), (bx + 1, by)], fill=pencil)
    d.line([(3, 27), (28, 27)], fill=pencil)
    return img


def sketch_figure():
    """Beast Boy's other drawing: the edge of the trees, and a tall figure standing in them. Two white eyes."""
    img = paper(201)
    d = ImageDraw.Draw(img)
    pencil = (70, 66, 62, 255)
    dark = (44, 40, 38, 255)
    for tx in (4, 9, 23, 28):
        d.line([(tx, 27), (tx, 12)], fill=pencil)
        d.polygon([(tx - 3, 17), (tx, 7), (tx + 3, 17)], outline=pencil)
    # the figure, shaded in
    d.rectangle([14, 9, 17, 12], fill=dark)       # head
    d.rectangle([13, 13, 18, 20], fill=dark)      # body
    d.rectangle([12, 13, 12, 19], fill=dark)      # arm
    d.rectangle([19, 13, 19, 19], fill=dark)      # arm
    d.rectangle([14, 21, 15, 26], fill=dark)      # legs
    d.rectangle([16, 21, 17, 26], fill=dark)
    img.putpixel((14, 10), (250, 250, 246, 255))  # the eyes, left as paper
    img.putpixel((17, 10), (250, 250, 246, 255))
    d.line([(3, 27), (28, 27)], fill=pencil)
    # pressed hard: the pencil went over it again and again
    for i in range(6):
        img.putpixel((20 + i % 3, 5 + i), pencil)
    return img


def main():
    save(from_map(GEAR, GEAR_PAL), "item", "old_gear.png")
    save(from_map(BANDAGE, BANDAGE_PAL), "item", "woven_bandage.png")
    save(from_map(CHALK, CHALK_PAL), "item", "surveyors_chalk.png")
    save(disc((196, 188, 168, 255)), "item", "blank_music_disc.png")
    save(disc((146, 186, 206, 255), ((236, 162, 52, 255), [(7, 6), (8, 6), (6, 7), (9, 7)])), "item", "memory_disc_quiet_lake.png")
    save(from_map(LANTERN_ITEM, LANTERN_PAL), "item", "amber_lantern.png")
    save(lantern_block((178, 102, 26), (255, 210, 110)), "block", "amber_lantern.png")
    save(chalk_mark(), "block", "chalk_mark.png")
    save(seized_lock(), "block", "seized_lock.png")
    maps = [world_map(0), world_map(1), world_map(2), world_map(3), sketch_woods(), sketch_figure()]
    for i, m in enumerate(maps):
        save(m, "block", "old_map_%d.png" % i)
    save(Image.new("RGBA", (16, 16), (186, 168, 128, 255)), "block", "old_map_back.png")

    for name in ("old_gear", "woven_bandage", "surveyors_chalk", "blank_music_disc", "memory_disc_quiet_lake"):
        write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:item/" + name}}, "models", "item", name + ".json")
        write({"model": {"type": "minecraft:model", "model": "leftbehind:item/" + name}}, "items", name + ".json")

    # The amber lantern: vanilla's lantern shapes, our texture.
    write({"parent": "minecraft:block/template_lantern", "textures": {"lantern": "leftbehind:block/amber_lantern"}}, "models", "block", "amber_lantern.json")
    write({"parent": "minecraft:block/template_hanging_lantern", "textures": {"lantern": "leftbehind:block/amber_lantern"}},
          "models", "block", "amber_lantern_hanging.json")
    write({"variants": {"hanging=false": {"model": "leftbehind:block/amber_lantern"},
                        "hanging=true": {"model": "leftbehind:block/amber_lantern_hanging"}}}, "blockstates", "amber_lantern.json")
    write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:item/amber_lantern"}}, "models", "item", "amber_lantern.json")
    write({"model": {"type": "minecraft:model", "model": "leftbehind:item/amber_lantern"}}, "items", "amber_lantern.json")

    # The chalk mark: flat on the ground, turned by its facing.
    write({"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "leftbehind:block/chalk_mark", "mark": "leftbehind:block/chalk_mark"},
           "elements": [{"from": [0, 0.1, 0], "to": [16, 0.1, 16], "shade": False,
                         "faces": {"up": {"uv": [0, 0, 16, 16], "texture": "#mark"}, "down": {"uv": [0, 16, 16, 0], "texture": "#mark"}}}]},
          "models", "block", "chalk_mark.json")
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    write({"variants": {"facing=" + f: {"model": "leftbehind:block/chalk_mark", "y": r} for f, r in rot.items()}}, "blockstates", "chalk_mark.json")

    # The seized lock: a plain cube.
    write({"parent": "minecraft:block/cube_all", "textures": {"all": "leftbehind:block/seized_lock"}}, "models", "block", "seized_lock.json")
    write({"variants": {"": {"model": "leftbehind:block/seized_lock"}}}, "blockstates", "seized_lock.json")
    write({"parent": "leftbehind:block/seized_lock"}, "models", "item", "seized_lock.json")

    # The old maps: a sheet pinned flat against the wall behind it.
    for i in range(6):
        write({"parent": "minecraft:block/block", "textures": {"particle": "leftbehind:block/old_map_%d" % i, "map": "leftbehind:block/old_map_%d" % i,
                                                              "back": "leftbehind:block/old_map_back"},
               "elements": [{"from": [0, 0, 15.2], "to": [16, 16, 16],
                             "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#map"}, "south": {"uv": [0, 0, 16, 16], "texture": "#back"},
                                       "east": {"uv": [0, 0, 1, 16], "texture": "#back"}, "west": {"uv": [0, 0, 1, 16], "texture": "#back"},
                                       "up": {"uv": [0, 0, 16, 1], "texture": "#back"}, "down": {"uv": [0, 0, 16, 1], "texture": "#back"}}}]},
              "models", "block", "old_map_%d.json" % i)
        write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:block/old_map_%d" % i}}, "models", "item", "old_map_%d.json" % i)
    variants = {}
    for f, r in rot.items():
        for i in range(6):
            v = {"model": "leftbehind:block/old_map_%d" % i}
            if r:
                v["y"] = r
            variants["facing=%s,variant=%d" % (f, i)] = v
    write({"variants": variants}, "blockstates", "old_map.json")
    write({"model": {"type": "minecraft:select", "property": "minecraft:block_state", "block_state_property": "variant",
                     "cases": [{"when": str(i), "model": {"type": "minecraft:model", "model": "leftbehind:item/old_map_%d" % i}} for i in range(1, 6)],
                     "fallback": {"type": "minecraft:model", "model": "leftbehind:item/old_map_0"}}}, "items", "old_map.json")


if __name__ == "__main__":
    main()
