"""0.8.3 items, blocks and pictures: what the witnesses give (Rana's locket, Black Steve's hammer, Beast Boy's field map,
Steve's strip of the canvas), the bridge supports, the Torn Canvas in all sixteen states, and the two screens' paper.
Our own pixel art, drawn here. Run from the repository root: python3 tools/make_items_083.py
"""
import math
import os
import random
import sys

from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(__file__))
from make_items import from_map, save, write  # noqa: E402

T = (0, 0, 0, 0)

# ---- Rana's locket -------------------------------------------------------------------------------
LOCKET = [
    "......cc........",
    ".....c..c.......",
    "....c....c......",
    "....c....c......",
    ".....c..c.......",
    "......kk........",
    ".....oGGo.......",
    "....oGyyGo......",
    "...oGyrRyGo.....",
    "...oGyRryGo.....",
    "...oGygyyGo.....",
    "....oGyyGo......",
    ".....oGGo.......",
    "......oo........",
    "................",
    "................",
]
LOCKET_PAL = {"c": (190, 178, 150, 255), "k": (150, 120, 60, 255), "G": (214, 168, 70, 255), "y": (240, 206, 112, 255),
              "o": (132, 96, 36, 255), "r": (200, 40, 46, 255), "R": (150, 24, 34, 255), "g": (80, 130, 60, 255)}

# ---- Black Steve's hammer ------------------------------------------------------------------------
HAMMER = [
    "................",
    "........iiIii...",
    ".......iWWWWIi..",
    "......iWWWWWIid.",
    ".......iWWWIidd.",
    "........iIiddd..",
    ".......tTiddd...",
    "......tTt.d.....",
    ".....gGt........",
    "....gGg.........",
    "...tTg..........",
    "..tTt...........",
    ".tTt............",
    ".tt.............",
    "................",
    "................",
]
HAMMER_PAL = {"i": (120, 120, 126, 255), "I": (90, 90, 96, 255), "W": (196, 198, 204, 255), "d": (70, 70, 76, 255),
              "t": (104, 72, 44, 255), "T": (140, 100, 62, 255), "g": (84, 126, 44, 255), "G": (112, 162, 60, 255)}

# ---- Beast Boy's field map ------------------------------------------------------------------------
FIELD_MAP = [
    "................",
    ".PPPPPPpPPPPPPp.",
    ".PwwwwwKwwrwwwp.",
    ".PwgwwwKwwwwbwp.",
    ".PwwgwwKwwwbbwp.",
    ".PwgggwKwwwwwwp.",
    ".PwwgwwKwrwwwwp.",
    ".PKKKKKXKKKKKKp.",
    ".PwwwwwKwwwwwwp.",
    ".PwgwrwKwwwhwwp.",
    ".PwggwwKwwhhhwp.",
    ".PwwgwwKwwwhwwp.",
    ".PwwwwwKwwwwwwp.",
    ".ppppppPpppppppp",
    "................",
    "................",
]
FIELD_MAP_PAL = {"P": (214, 196, 150, 255), "p": (170, 150, 108, 255), "w": (232, 218, 178, 255), "K": (60, 48, 40, 255),
                 "X": (150, 30, 30, 255), "g": (70, 120, 52, 255), "r": (190, 40, 40, 255), "b": (110, 130, 160, 255),
                 "h": (150, 70, 50, 255)}

# ---- Steve's strip of the canvas -------------------------------------------------------------------
STRIP = [
    "......nNn.......",
    ".....nssssn.....",
    ".....sBBBBs.....",
    ".....sBhhBs.....",
    ".....shehes.....",
    ".....sffffs.....",
    ".....sffffn.....",
    "......cccc......",
    ".....ncCCcs.....",
    ".....sccccs.....",
    ".....sccccn.....",
    ".....nRRRRs.....",
    ".....sRRRRs.....",
    "......sssn......",
    ".......n........",
    "................",
]
STRIP_PAL = {"n": (170, 150, 110, 255), "N": (130, 110, 80, 255), "s": (210, 192, 150, 255), "B": (30, 30, 52, 255),
             "h": (84, 56, 36, 255), "e": (240, 240, 240, 255), "f": (196, 140, 100, 255), "c": (64, 170, 170, 255),
             "C": (100, 200, 200, 255), "R": (60, 64, 140, 255)}


# ---- the bridge supports ----------------------------------------------------------------------------
def support(broken):
    """A spruce post with a rope wrapped round it twice; broken, the top is splinters."""
    rng = random.Random(83 if not broken else 84)
    img = Image.new("RGBA", (16, 16), T)
    wood, wood_d, wood_l = (112, 82, 52), (86, 62, 38), (140, 104, 66)
    rope, rope_d = (196, 170, 112), (150, 126, 80)
    for y in range(16):
        for x in range(16):
            stripe = (x * 3 + (y // 5)) % 7
            c = wood_d if stripe == 0 else wood_l if stripe == 4 else wood
            n = rng.randint(-6, 6)
            img.putpixel((x, y), tuple(max(0, min(255, v + n)) for v in c) + (255,))
    for y0 in (4, 11):
        for y in (y0, y0 + 1):
            for x in range(16):
                c = rope if (x + y) % 3 else rope_d
                img.putpixel((x, y), c + (255,))
    if broken:
        # Torn off above the lower rope: ragged splinters, pale where it broke.
        for x in range(16):
            top = 6 + rng.randint(0, 3) + (2 if x % 4 == 1 else 0)
            for y in range(0, top):
                img.putpixel((x, y), T)
            img.putpixel((x, top), (214, 186, 140, 255))
            if top + 1 < 16:
                img.putpixel((x, top + 1), (180, 150, 104, 255))
    return img


def support_top(broken):
    rng = random.Random(85 if not broken else 86)
    img = Image.new("RGBA", (16, 16), T)
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            ring = int(r * 1.3) % 3 == 0
            c = (176, 140, 96) if broken else (150, 116, 76)
            if ring:
                c = (130, 98, 62)
            if broken and rng.random() < 0.25:
                c = (220, 194, 150)
            img.putpixel((x, y), c + (255,))
    return img


# ---- the Torn Canvas -------------------------------------------------------------------------------
# Four of them on the roof of the House of Four at night, counting stars wrong on purpose. Left to right:
# Steve (pointing at the wrong star), Rana (frog hood), Black Steve (white hair), Beast Boy (green, a tuft).
SKY, SKY_L = (24, 30, 58), (40, 48, 86)
ROOF, ROOF_D, ROOF_L = (120, 54, 40), (92, 38, 30), (146, 72, 52)


def painting():
    rng = random.Random(830)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    px = img.load()
    for y in range(64):
        for x in range(64):
            k = y / 44
            c = tuple(int(SKY[i] * (1 - k) + SKY_L[i] * k) for i in range(3))
            n = rng.randint(-4, 4)
            px[x, y] = tuple(max(0, min(255, v + n)) for v in c) + (255,)
    for _ in range(46):
        x, y = rng.randrange(64), rng.randrange(30)
        b = rng.choice([(250, 240, 200), (220, 220, 255), (255, 255, 255)])
        px[x, y] = b + (255,)
    # The wrong star: one bright one, a little apart.
    for dx, dy in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        px[9 + dx, 5 + dy] = (255, 236, 150, 255)
    # The moon.
    for y in range(4, 12):
        for x in range(46, 56):
            if math.hypot(x - 50.5, y - 7.5) < 3.6 and math.hypot(x - 52.3, y - 6.6) > 3.0:
                px[x, y] = (236, 230, 200, 255)
    # The roof: a ridge across the bottom, shingles in rows.
    for y in range(44, 64):
        for x in range(64):
            row = (y - 44) // 3
            edge = (x + row * 2) % 6 == 0 or (y - 44) % 3 == 0
            c = ROOF_D if edge else (ROOF_L if (x + y) % 11 == 0 else ROOF)
            px[x, y] = tuple(max(0, min(255, v + rng.randint(-5, 5))) for v in c) + (255,)
    for x in range(64):
        px[x, 43] = (70, 30, 24, 255)
    # The four, sitting on the ridge.
    figure(px, 0, head=(214, 168, 120), hair=(70, 46, 30), shirt=(60, 170, 170), shirt_d=(40, 130, 130), point=True)
    figure(px, 16, head=(236, 196, 166), hair=(148, 52, 36), shirt=(118, 168, 62), shirt_d=(88, 132, 46), hood=True)
    figure(px, 32, head=(94, 60, 44), hair=(220, 218, 214), shirt=(150, 34, 32), shirt_d=(116, 24, 26), puff=True)
    figure(px, 48, head=(132, 180, 78), hair=(70, 110, 40), shirt=(170, 120, 70), shirt_d=(130, 90, 50), tuft=True)
    return img


def figure(px, ox, head, hair, shirt, shirt_d, point=False, hood=False, puff=False, tuft=False):
    """One small figure on the ridge, seen from behind and a little to the side, looking up."""
    cx = ox + 8
    # body
    for y in range(34, 44):
        for x in range(cx - 4, cx + 4):
            px[x, y] = (shirt_d if x == cx - 4 or y > 41 else shirt) + (255,)
    # head
    for y in range(26, 34):
        for x in range(cx - 3, cx + 3):
            px[x, y] = head + (255,)
    for x in range(cx - 3, cx + 3):
        px[x, 26] = hair + (255,)
        px[x, 27] = hair + (255,)
    px[cx - 3, 28] = hair + (255,)
    px[cx + 2, 28] = hair + (255,)
    px[cx - 2, 30] = (30, 26, 24, 255)
    px[cx + 1, 30] = (30, 26, 24, 255)
    if hood:
        for y in range(25, 34):
            px[cx - 4, y] = shirt + (255,)
            px[cx + 3, y] = shirt + (255,)
        for x in range(cx - 4, cx + 4):
            px[x, 25] = shirt + (255,)
        for x in (cx - 3, cx + 1):
            px[x, 23] = (240, 240, 236, 255)
            px[x + 1, 23] = (240, 240, 236, 255)
            px[x, 24] = (240, 240, 236, 255)
            px[x + 1, 24] = (20, 20, 24, 255)
    if puff:
        for y in range(22, 27):
            for x in range(cx - 4, cx + 4):
                if (x + y) % 5 != 0 or y > 23:
                    px[x, y] = hair + (255,)
    if tuft:
        for x in range(cx - 2, cx + 2):
            px[x, 25] = hair + (255,)
        px[cx, 24] = hair + (255,)
        px[cx - 1, 23] = hair + (255,)
    # arms: one pointing up for Steve
    if point:
        for i in range(9):
            px[cx + 4 + i // 3, 36 - i] = shirt + (255,)
        px[cx + 7, 27] = head + (255,)
        px[cx + 7, 26] = head + (255,)
    else:
        for y in range(35, 42):
            px[cx + 4, y] = shirt_d + (255,)
            px[cx - 5, y] = shirt_d + (255,)


def torn():
    """The back of the canvas where a strip tore away: linen, threads, ragged edges you can see the wall through."""
    rng = random.Random(831)
    img = Image.new("RGBA", (64, 64), T)
    px = img.load()
    for s in range(4):
        x0 = s * 16
        left = [rng.randint(0, 2) for _ in range(64)]
        right = [rng.randint(0, 2) for _ in range(64)]
        for y in range(64):
            for x in range(x0, x0 + 16):
                lx = x - x0
                if lx < left[y] or lx > 15 - right[y]:
                    continue
                weave = 8 if (x + y) % 2 == 0 else -4
                if y % 4 == 0:
                    weave -= 6
                c = (176 + weave, 160 + weave, 124 + weave)
                if lx <= left[y] or lx >= 15 - right[y]:
                    c = (120, 104, 76)
                px[x, y] = tuple(max(0, min(255, v + rng.randint(-5, 5))) for v in c) + (255,)
        # loose threads hanging off the bottom of the strip that stayed
        for _ in range(3):
            tx = x0 + rng.randint(3, 12)
            for y in range(rng.randint(2, 7)):
                px[tx, 63 - y] = (200, 186, 150, 255)
        # a scrap of paint still clinging at the top
        for y in range(rng.randint(2, 6)):
            for x in range(x0 + 2, x0 + rng.randint(5, 13)):
                px[x, y] = (40, 48, 86, 255)
    return img


def canvas_state(mask, whole, back):
    img = Image.new("RGBA", (64, 64), T)
    for s in range(4):
        src = whole if mask & (1 << s) else back
        img.alpha_composite(src.crop((s * 16, 0, s * 16 + 16, 64)), (s * 16, 0))
    return img


# ---- Beast Boy's map, as paper ----------------------------------------------------------------------
# Drawn in his hand: the four quarters with their own scribbles, the walls through the middle, the edge of the world,
# and red crosses everywhere he saw the man; the middle scribbled over and over.
def field_map_paper():
    rng = random.Random(833)
    W = 256
    img = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for y in range(W):
        for x in range(W):
            n = rng.randint(-7, 7)
            edge = min(x, y, W - 1 - x, W - 1 - y)
            dark = max(0, 10 - edge) * 5
            img.putpixel((x, y), (228 + n - dark, 212 + n - dark, 170 + n - dark, 255))

    def to(v):
        return int((v + 256) / 512 * W)

    # quarter tints
    tints = {(1, 1): (120, 170, 90), (-1, 1): (60, 110, 60), (-1, -1): (170, 80, 60), (1, -1): (120, 140, 170)}
    for (sx, sz), col in tints.items():
        x0, x1 = (to(0), W) if sx > 0 else (0, to(0))
        z0, z1 = (to(0), W) if sz > 0 else (0, to(0))
        for y in range(z0, z1):
            for x in range(x0, x1):
                if rng.random() < 0.22:
                    r, g, b, a = img.getpixel((x, y))
                    img.putpixel((x, y), ((r * 3 + col[0]) // 4, (g * 3 + col[1]) // 4, (b * 3 + col[2]) // 4, 255))
    ink = (56, 44, 36, 255)
    # the woods: little trees
    for _ in range(70):
        x, y = rng.randint(to(-250), to(-8)), rng.randint(to(8), to(250))
        d.polygon([(x, y - 4), (x - 3, y + 2), (x + 3, y + 2)], outline=(50, 90, 50, 255))
    # the remains: island outlines
    for _ in range(14):
        x, y = rng.randint(to(10), to(240)), rng.randint(to(-240), to(-10))
        r = rng.randint(3, 8)
        d.ellipse([x - r, y - r // 2, x + r, y + r // 2], outline=(80, 96, 130, 255))
    # hell: jagged lines
    for _ in range(20):
        x, y = rng.randint(to(-245), to(-12)), rng.randint(to(-245), to(-12))
        pts = [(x + i * 3, y + (2 if i % 2 else -2)) for i in range(4)]
        d.line(pts, fill=(140, 60, 40, 255), width=1)
    # paradise: flower dots and the house
    for _ in range(40):
        x, y = rng.randint(to(10), to(240)), rng.randint(to(10), to(240))
        img.putpixel((x, y), (180, 40, 40, 255))
    hx, hy = to(40), to(48)
    d.rectangle([hx - 3, hy - 2, hx + 3, hy + 3], outline=ink)
    d.line([(hx - 4, hy - 2), (hx, hy - 6), (hx + 4, hy - 2)], fill=ink)
    # the walls: two thick lines through the middle, wobbling as a hand would draw them
    m = to(0)
    for i in range(W):
        wob = int(round(math.sin(i * 0.11) * 0.8))
        for w in (-1, 0, 1):
            img.putpixel((m + w + wob, i), ink)
            img.putpixel((i, m + w - wob), ink)
    d.rectangle([3, 3, W - 4, W - 4], outline=ink)
    # where he saw him
    seen = [(-102, 118), (-40, 30), (-130, 60), (-60, 190), (30, 70), (60, -40), (-150, -120), (120, -180), (-200, 200), (190, 140)]
    for (x, z) in seen:
        cx, cy = to(x), to(z)
        d.line([(cx - 3, cy - 3), (cx + 3, cy + 3)], fill=(170, 30, 30, 255), width=2)
        d.line([(cx - 3, cy + 3), (cx + 3, cy - 3)], fill=(170, 30, 30, 255), width=2)
    # the middle, scribbled over and over
    for i in range(40):
        a = rng.random() * math.pi * 2
        r = rng.uniform(2, 9)
        d.line([(m, m), (m + int(math.cos(a) * r), m + int(math.sin(a) * r))], fill=(150, 24, 24, 255), width=1)
    d.ellipse([m - 10, m - 10, m + 10, m + 10], outline=(150, 24, 24, 255))
    return img


def main():
    save(from_map(LOCKET, LOCKET_PAL), "item", "keepsake_locket.png")
    save(from_map(HAMMER, HAMMER_PAL), "item", "black_steves_hammer.png")
    save(from_map(FIELD_MAP, FIELD_MAP_PAL), "item", "field_map.png")
    save(from_map(STRIP, STRIP_PAL), "item", "canvas_strip.png")
    for name in ("keepsake_locket", "field_map", "canvas_strip"):
        write({"parent": "minecraft:item/generated", "textures": {"layer0": "leftbehind:item/" + name}}, "models", "item", name + ".json")
        write({"model": {"type": "minecraft:model", "model": "leftbehind:item/" + name}}, "items", name + ".json")
    write({"parent": "minecraft:item/handheld", "textures": {"layer0": "leftbehind:item/black_steves_hammer"}}, "models", "item", "black_steves_hammer.json")
    write({"model": {"type": "minecraft:model", "model": "leftbehind:item/black_steves_hammer"}}, "items", "black_steves_hammer.json")

    # The bridge supports: a post; broken, a stump.
    rot = {"north": 0, "east": 90, "south": 180, "west": 270}
    for broken in (False, True):
        name = "bridge_support_broken" if broken else "bridge_support"
        save(support(broken), "block", name + ".png")
        save(support_top(broken), "block", name + "_top.png")
        h = 7 if broken else 16
        write({"parent": "minecraft:block/block", "textures": {"particle": "leftbehind:block/" + name, "side": "leftbehind:block/" + name,
                                                              "top": "leftbehind:block/" + name + "_top"},
               "elements": [{"from": [4, 0, 4], "to": [12, h, 12],
                             "faces": {"north": {"uv": [4, 16 - h, 12, 16], "texture": "#side"}, "south": {"uv": [4, 16 - h, 12, 16], "texture": "#side"},
                                       "east": {"uv": [4, 16 - h, 12, 16], "texture": "#side"}, "west": {"uv": [4, 16 - h, 12, 16], "texture": "#side"},
                                       "up": {"uv": [4, 4, 12, 12], "texture": "#top"}, "down": {"uv": [4, 4, 12, 12], "texture": "#top", "cullface": "down"}}},
                            {"from": [3, 3, 3], "to": [13, 5, 13],
                             "faces": {f: {"uv": [3, 11, 13, 13], "texture": "#side"} for f in ("north", "south", "east", "west")}
                             | {"up": {"uv": [3, 3, 13, 13], "texture": "#top"}, "down": {"uv": [3, 3, 13, 13], "texture": "#top"}}}]},
              "models", "block", name + ".json")
    variants = {}
    for f, r in rot.items():
        for broken in (False, True):
            v = {"model": "leftbehind:block/" + ("bridge_support_broken" if broken else "bridge_support")}
            if r:
                v["y"] = r
            variants["broken=%s,facing=%s" % (str(broken).lower(), f)] = v
    write({"variants": variants}, "blockstates", "bridge_support.json")

    # The Torn Canvas: sixteen states, a 2 by 2 painting hung from one block.
    whole, back = painting(), torn()
    save(whole, "gui", "torn_canvas_whole.png")
    save(back, "gui", "torn_canvas_torn.png")
    save(Image.new("RGBA", (16, 16), (150, 132, 98, 255)), "block", "torn_canvas_back.png")
    for mask in range(16):
        save(canvas_state(mask, whole, back), "block", "torn_canvas_%d.png" % mask)
        write({"parent": "minecraft:block/block", "textures": {"particle": "leftbehind:block/torn_canvas_back",
                                                              "canvas": "leftbehind:block/torn_canvas_%d" % mask,
                                                              "back": "leftbehind:block/torn_canvas_back"},
               "elements": [{"from": [-8, 0, 15.4], "to": [24, 32, 16],
                             "faces": {"north": {"uv": [0, 0, 16, 16], "texture": "#canvas"}, "south": {"uv": [0, 0, 16, 16], "texture": "#back"},
                                       "east": {"uv": [0, 0, 1, 16], "texture": "#back"}, "west": {"uv": [0, 0, 1, 16], "texture": "#back"},
                                       "up": {"uv": [0, 0, 16, 1], "texture": "#back"}, "down": {"uv": [0, 0, 16, 1], "texture": "#back"}}}]},
              "models", "block", "torn_canvas_%d.json" % mask)
    variants = {}
    for f, r in rot.items():
        for mask in range(16):
            v = {"model": "leftbehind:block/torn_canvas_%d" % mask}
            if r:
                v["y"] = r
            variants["facing=%s,restored=%d" % (f, mask)] = v
    write({"variants": variants}, "blockstates", "torn_canvas.json")

    save(field_map_paper(), "gui", "field_map.png")


if __name__ == "__main__":
    main()
