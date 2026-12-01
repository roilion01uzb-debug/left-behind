#!/usr/bin/env python3
"""Shapes and paints the eight creatures of the World That Left Behind. All our own pixel art, no copied pixels.

Each creature is a list of parts made of boxes, like a vanilla entity model. This script packs the boxes onto a
texture, paints every face, and writes two things per creature:

    src/main/resources/assets/leftbehind/textures/entity/<name>.png   the texture
    src/main/resources/assets/leftbehind/geo/<name>.json              the shape, read by the mod's client

so the shape and the paint can never disagree. A preview sheet goes to build/creature_preview.png.

Run from the repository root: python3 tools/make_creatures.py
Model space is the game's: 16 units a block, y grows downward, the ground is at y 24, the creature faces -Z.
"""
import json
import math
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src/main/resources/assets/leftbehind/textures/entity")
GEO = os.path.join(ROOT, "src/main/resources/assets/leftbehind/geo")


# ---- small helpers -------------------------------------------------------------------------------

def h2(x, y, seed):
    """Hash noise in [0, 1)."""
    n = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65536.0


def vnoise(x, y, scale, seed):
    """Smooth value noise in [0, 1)."""
    fx, fy = x / scale, y / scale
    x0, y0 = math.floor(fx), math.floor(fy)
    tx, ty = fx - x0, fy - y0
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a = h2(x0, y0, seed)
    b = h2(x0 + 1, y0, seed)
    c = h2(x0, y0 + 1, seed)
    d = h2(x0 + 1, y0 + 1, seed)
    return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(int(round(a[i] * (1 - t) + b[i] * t)) for i in range(3))


def mul(c, f):
    return tuple(max(0, min(255, int(round(v * f)))) for v in c[:3])


def jitter(c, gx, gy, seed, amount=0.07):
    return mul(c, 1 + (h2(gx, gy, seed) - 0.5) * 2 * amount)


# ---- the model description -----------------------------------------------------------------------

class Cube:
    def __init__(self, origin, size, mat, faces=None, inflate=0.0, name=None):
        self.origin = origin
        self.size = size
        self.mat = mat
        self.faces = faces or {}
        self.inflate = inflate
        self.uv = None
        self.name = name


class Part:
    def __init__(self, name, parent, pivot, rot=(0, 0, 0), cubes=()):
        self.name = name
        self.parent = parent
        self.pivot = pivot
        self.rot = rot
        self.cubes = list(cubes)


def footprint(size):
    w, h, d = (int(math.ceil(s)) for s in size)
    return 2 * (d + w), d + h


def faces_of(cube):
    u, v = cube.uv
    w, h, d = (int(math.ceil(s)) for s in cube.size)
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h),
    }


def pack(parts):
    """Shelf-packs every box's net onto the smallest texture that holds them all."""
    cubes = [c for p in parts for c in p.cubes]
    widest = max(footprint(c.size)[0] for c in cubes)
    width = 64 if widest <= 64 else 128
    order = sorted(cubes, key=lambda c: (-footprint(c.size)[1], -footprint(c.size)[0]))
    x = y = shelf = 0
    for c in order:
        fw, fh = footprint(c.size)
        if x + fw > width:
            x = 0
            y += shelf
            shelf = 0
        c.uv = (x, y)
        x += fw
        shelf = max(shelf, fh)
    height = 32
    while height < y + shelf:
        height *= 2
    return width, height


class Ctx:
    """Where a texel is: which face of which box, and where on that face."""

    def __init__(self, cube, face, fx, fy, fw, fh, gx, gy):
        self.cube, self.face, self.fx, self.fy, self.fw, self.fh, self.gx, self.gy = cube, face, fx, fy, fw, fh, gx, gy

    @property
    def side(self):
        return self.face in ("right", "front", "left", "back")

    @property
    def ty(self):
        """0 at the top of a side face, 1 at the bottom."""
        return self.fy / max(1, self.fh - 1)

    @property
    def tx(self):
        return self.fx / max(1, self.fw - 1)


def paint(parts, width, height, mats):
    img = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    for p in parts:
        for c in p.cubes:
            for face, (u, v, fw, fh) in faces_of(c).items():
                mat = mats[c.faces.get(face, c.mat)]
                for fy in range(fh):
                    for fx in range(fw):
                        col = mat(Ctx(c, face, fx, fy, fw, fh, u + fx, v + fy))
                        if col is None:
                            continue
                        if len(col) == 3:
                            col = tuple(col) + (255,)
                        img.putpixel((u + fx, v + fy), col)
    return img


def write(name, parts, mats, extra=None):
    width, height = pack(parts)
    img = paint(parts, width, height, mats)
    os.makedirs(TEX, exist_ok=True)
    img.save(os.path.join(TEX, name + ".png"))
    geo = {"texture": [width, height], "parts": []}
    for p in parts:
        geo["parts"].append({
            "name": p.name, "parent": p.parent, "pivot": list(p.pivot), "rotation": list(p.rot),
            "cubes": [{"uv": list(c.uv), "origin": list(c.origin), "size": list(c.size), "inflate": c.inflate}
                      for c in p.cubes],
        })
    os.makedirs(GEO, exist_ok=True)
    with open(os.path.join(GEO, name + ".json"), "w") as f:
        json.dump(geo, f, indent=1)
        f.write("\n")
    if extra:
        for suffix, mats2 in extra.items():
            paint(parts, width, height, mats2).save(os.path.join(TEX, name + "_" + suffix + ".png"))
    return img


# ---- shared materials ----------------------------------------------------------------------------

def fur(base, dark, seed, streak=0.0):
    def m(c):
        n = vnoise(c.gx, c.gy * (2.5 if streak else 1), 2.2, seed)
        col = mix(base, dark, n * 0.55)
        if c.side and c.ty > 0.75:
            col = mul(col, 0.9)
        return jitter(col, c.gx, c.gy, seed + 1, 0.06)
    return m


def solid(col, seed=7, amount=0.05):
    return lambda c: jitter(col, c.gx, c.gy, seed, amount)


EYE = (28, 22, 18)
EYE_SHINE = (210, 200, 180)
CREAM = (232, 218, 186)
CREAM_SHADE = (205, 188, 152)


# ---- Mossback: a small deer with a back of moss ----------------------------------------------------

def mossback():
    parts = [
        Part("body", "root", (0, 13, 1), cubes=[Cube((-3, -3, -7), (6, 6, 13), "hide", {"bottom": "belly"})]),
        Part("moss", "body", (0, 0, 0), cubes=[
            Cube((-3.5, -4.5, -6), (7, 2, 11), "moss"),
            Cube((-2, -5.5, -4), (3, 1, 3), "moss_lit"),
            Cube((0.5, -5.5, 0), (2, 1, 3), "moss_lit"),
            Cube((-2.5, -5.5, 3), (2, 1, 2), "moss_lit")]),
        Part("tail", "body", (0, -2, 6), (35, 0, 0), [Cube((-1, 0, -0.5), (2, 3, 1), "tail")]),
        Part("neck", "root", (0, 11, -5), (28, 0, 0), [Cube((-1.5, -7, -1.5), (3, 8, 3), "hide", {"front": "belly"})]),
        Part("head", "neck", (0, -6, 0), (-28, 0, 0), [
            Cube((-2, -3, -4), (4, 4, 5), "hide", {"front": "face", "left": "head_side", "right": "head_side"}),
            Cube((-1.5, -1.5, -6), (3, 2, 2), "snout", {"front": "nose"})]),
        Part("right_ear", "head", (-2, -2.5, -0.5), (0, 0, 25), [Cube((-2, -0.5, -0.5), (2, 1, 1), "ear")]),
        Part("left_ear", "head", (2, -2.5, -0.5), (0, 0, -25), [Cube((0, -0.5, -0.5), (2, 1, 1), "ear")]),
        Part("right_antler", "head", (-1.2, -3, -1), (0, 0, -12), [
            Cube((-0.5, -4, -0.5), (1, 4, 1), "antler"),
            Cube((-2.5, -4, -0.5), (2, 1, 1), "antler_tip"),
            Cube((-0.5, -2.5, -2), (1, 1, 1.5), "antler_tip")]),
        Part("left_antler", "head", (1.2, -3, -1), (0, 0, 12), [
            Cube((-0.5, -4, -0.5), (1, 4, 1), "antler"),
            Cube((0.5, -4, -0.5), (2, 1, 1), "antler_tip"),
            Cube((-0.5, -2.5, -2), (1, 1, 1.5), "antler_tip")]),
    ]
    for name, x, z in (("right_front_leg", -2, -4), ("left_front_leg", 2, -4), ("right_hind_leg", -2, 5), ("left_hind_leg", 2, 5)):
        parts.append(Part(name, "root", (x, 16, z), cubes=[Cube((-1, 0, -1), (2, 8, 2), "leg")]))

    hide_c = (152, 104, 66)
    hide_d = (118, 78, 48)

    def hide(c):
        col = fur(hide_c, hide_d, 11)(c)
        # Cream spots along the flanks, like a fawn that never grew out of them.
        if c.face in ("left", "right") and c.cube.size[2] >= 10 and 0.2 < c.ty < 0.6:
            if h2(c.fx // 2, c.fy // 2, 31) > 0.78 and (c.fx + c.fy) % 2 == 0:
                col = CREAM
        if c.side and c.ty > 0.8:
            col = mix(col, CREAM_SHADE, 0.35)
        return col

    def belly(c):
        return jitter(mix(CREAM, CREAM_SHADE, vnoise(c.gx, c.gy, 2, 5)), c.gx, c.gy, 3)

    def moss(c):
        n = vnoise(c.gx, c.gy, 2.0, 17)
        col = mix((74, 112, 46), (52, 82, 36), n)
        if h2(c.gx, c.gy, 19) > 0.86:
            col = (118, 158, 68)
        if c.side and c.fy == c.fh - 1 and h2(c.gx, 0, 23) > 0.5:
            return None  # ragged edge where it hangs over the hide
        return col

    def moss_lit(c):
        return jitter(mix((104, 146, 60), (130, 170, 74), h2(c.gx, c.gy, 29)), c.gx, c.gy, 30)

    def face(c):
        col = hide(c)
        # Eyes on the corners of the front, nose stripe of cream.
        if c.fy == 1 and c.fx in (0, c.fw - 1):
            return EYE
        if c.fx in (1, 2) and c.fy >= 2:
            return mix(CREAM, CREAM_SHADE, 0.3)
        return col

    def head_side(c):
        col = hide(c)
        if c.fy == 1 and c.fx == 0:
            return EYE
        if c.fy == 1 and c.fx == 1:
            return (60, 44, 32)
        return col

    def snout(c):
        return jitter(mix(hide_c, CREAM, 0.45), c.gx, c.gy, 41)

    def nose(c):
        return (46, 34, 28) if c.fy == 0 else jitter((90, 66, 50), c.gx, c.gy, 43)

    def ear(c):
        return (190, 140, 110) if c.face == "front" else hide(c)

    def antler(c):
        return jitter(mix((126, 92, 56), (92, 66, 40), vnoise(c.gx, c.gy, 1.5, 51)), c.gx, c.gy, 52)

    def antler_tip(c):
        return jitter((176, 146, 104), c.gx, c.gy, 53)

    def tail(c):
        return CREAM if c.face == "back" or c.ty > 0.6 else hide(c)

    def leg(c):
        col = mix(hide_c, hide_d, 0.4 + vnoise(c.gx, c.gy, 2, 61) * 0.3)
        if c.side and c.fy >= c.fh - 2:
            col = (58, 44, 34)  # hooves
        if c.face == "bottom":
            col = (50, 38, 30)
        return jitter(col, c.gx, c.gy, 62)

    mats = dict(hide=hide, belly=belly, moss=moss, moss_lit=moss_lit, face=face, head_side=head_side, snout=snout,
                nose=nose, ear=ear, antler=antler, antler_tip=antler_tip, tail=tail, leg=leg)
    return write("mossback", parts, mats)


# ---- Stoneback: a tortoise wearing a ruin ----------------------------------------------------------

def stoneback():
    parts = [
        Part("shell", "root", (0, 18, 0), cubes=[
            Cube((-7, -2, -8), (14, 3, 16), "rim"),
            Cube((-6, -5, -7), (12, 3, 14), "cobble"),
            Cube((-4, -7, -5), (8, 2, 10), "cobble_top"),
            Cube((-6, 1, -7), (12, 2, 14), "belly")]),
        Part("plant", "shell", (1, -7, -1), (0, 45, 0), [
            Cube((-2, -4, 0), (4, 4, 0), "plant"),
            Cube((0, -4, -2), (0, 4, 4), "plant")]),
        Part("flower", "shell", (-2, -7, 2), cubes=[Cube((-1, -3, 0), (2, 3, 0), "flower")]),
        Part("head", "root", (0, 19, -8), cubes=[
            Cube((-1.5, -1, -2), (3, 2, 3), "skin"),
            Cube((-2, -2.5, -5), (4, 3, 4), "skin", {"front": "face", "left": "head_side", "right": "head_side"})]),
        Part("tail", "root", (0, 19, 8), (-20, 0, 0), [Cube((-0.5, -0.5, 0), (1, 1, 3), "skin")]),
    ]
    for name, x, z in (("right_front_leg", -5, -5), ("left_front_leg", 5, -5), ("right_hind_leg", -5, 5), ("left_hind_leg", 5, 5)):
        parts.append(Part(name, "root", (x, 20, z), cubes=[Cube((-1.5, 0, -1.5), (3, 4, 3), "leg")]))

    def cobble(c):
        # Rounded stones with dark mortar between, some moss on the upper ones.
        cell_x, cell_y = (c.gx + (c.gy // 3) % 2 * 2) // 4, c.gy // 3
        edge = (c.gx + (c.gy // 3) % 2 * 2) % 4 == 0 or c.gy % 3 == 0
        tone = 0.75 + h2(cell_x, cell_y, 71) * 0.4
        col = mul((128, 126, 120), tone)
        if edge:
            col = (72, 70, 68)
        elif c.face == "top" or (c.side and c.ty < 0.4):
            if vnoise(c.gx, c.gy, 3, 73) > 0.62:
                col = mix((86, 120, 56), (62, 94, 42), h2(c.gx, c.gy, 74))
        return jitter(col, c.gx, c.gy, 75)

    def cobble_top(c):
        col = cobble(c)
        if c.face == "top" and vnoise(c.gx, c.gy, 2, 77) > 0.45:
            col = mix((92, 128, 60), (70, 102, 46), h2(c.gx, c.gy, 78))
        return col

    def rim(c):
        col = mul(cobble(c), 0.82)
        if c.face == "bottom":
            col = (70, 72, 58)
        return col

    def belly(c):
        return jitter(mix((150, 140, 108), (118, 110, 86), (c.gx // 3 + c.gy // 2) % 2 * 0.5), c.gx, c.gy, 81)

    skin_c = (112, 118, 86)

    def skin(c):
        col = mix(skin_c, (84, 90, 64), vnoise(c.gx, c.gy, 1.6, 83))
        if (c.gx + c.gy) % 3 == 0 and h2(c.gx, c.gy, 84) > 0.5:
            col = mul(col, 0.85)  # scales
        return jitter(col, c.gx, c.gy, 85)

    def face(c):
        if c.fy == 0 and c.fx in (0, c.fw - 1):
            return EYE
        if c.fy == c.fh - 1:
            return (64, 66, 48)
        return skin(c)

    def head_side(c):
        if c.fy == 0 and c.fx == 0:
            return EYE
        return skin(c)

    def leg(c):
        col = skin(c)
        if c.side and c.fy == c.fh - 1:
            col = (70, 70, 54)
        return col

    def plant(c):
        # A fern: stem up the middle, leaflets out to the sides.
        mid = c.fw / 2.0
        dx = abs(c.fx + 0.5 - mid)
        if c.face not in ("front", "back", "left", "right"):
            return None
        if dx < 0.6:
            return (64, 104, 40)
        if (c.fy + int(dx)) % 2 == 0 and dx < (c.fh - c.fy) * 0.8 + 0.5:
            return mix((88, 138, 52), (64, 108, 40), h2(c.gx, c.gy, 87))
        return None

    def flower(c):
        if c.face not in ("front", "back"):
            return None
        if c.fy == 0:
            return (222, 214, 120) if c.fx == 0 else (240, 232, 150)
        return (70, 112, 44)

    mats = dict(cobble=cobble, cobble_top=cobble_top, rim=rim, belly=belly, skin=skin, face=face, head_side=head_side,
                leg=leg, plant=plant, flower=flower)
    return write("stoneback", parts, mats)


# ---- Amberwing: a brown moth with an amber mark --------------------------------------------------

def amberwing():
    parts = [
        Part("body", "root", (0, 20, 0), cubes=[
            Cube((-1.5, -1.5, -2), (3, 3, 3), "fuzz"),
            Cube((-1, -1, 1), (2, 2, 4), "abdomen"),
            Cube((-1, -1, -3), (2, 2, 1), "head", {"front": "eyes"})]),
        Part("right_wing", "body", (-1.5, -1, -1), cubes=[Cube((-8, 0, -2), (8, 0, 6), "wing_r")]),
        Part("left_wing", "body", (1.5, -1, -1), cubes=[Cube((0, 0, -2), (8, 0, 6), "wing_l")]),
        Part("right_hind_wing", "body", (-1, -0.8, 1.5), cubes=[Cube((-5, 0, 0), (5, 0, 4), "hind_r")]),
        Part("left_hind_wing", "body", (1, -0.8, 1.5), cubes=[Cube((0, 0, 0), (5, 0, 4), "hind_l")]),
        Part("right_antenna", "body", (-0.5, -1, -3), (-35, 20, 0), [Cube((0, -3, 0), (0, 3, 2), "antenna")]),
        Part("left_antenna", "body", (0.5, -1, -3), (-35, -20, 0), [Cube((0, -3, 0), (0, 3, 2), "antenna")]),
    ]
    brown = (122, 88, 56)
    dark = (86, 60, 38)

    def wing(outward_from_left, glow):
        def m(c):
            if c.face not in ("top", "bottom"):
                return None
            # How far out from the body (0) to the tip (1), and from front (0) to back (1).
            out = (c.fw - 1 - c.fx) / max(1, c.fw - 1) if outward_from_left else c.fx / max(1, c.fw - 1)
            back = 1 - c.fy / max(1, c.fh - 1)  # top-face v grows towards the front
            # Rounded wing outline.
            if (out > 0.85 and (back < 0.15 or back > 0.85)) or (out > 0.95 and back > 0.6):
                return None
            spot = (out - 0.55) ** 2 * 3 + (back - 0.45) ** 2 * 4 < 0.12
            ring = (out - 0.55) ** 2 * 3 + (back - 0.45) ** 2 * 4 < 0.24
            if glow:
                if spot:
                    return (255, 188, 92, 255)
                return (0, 0, 0, 0)
            if spot:
                return (214, 146, 52)
            if ring:
                return (70, 48, 30)
            if out > 0.78:
                return mix(CREAM, CREAM_SHADE, h2(c.gx, c.gy, 91))
            col = mix(brown, dark, vnoise(c.gx, c.gy, 2.0, 92) * 0.7)
            if c.face == "bottom":
                col = mix(col, CREAM_SHADE, 0.35)
            return jitter(col, c.gx, c.gy, 93)
        return m

    def hind(outward_from_left, glow):
        def m(c):
            if c.face not in ("top", "bottom"):
                return None
            out = (c.fw - 1 - c.fx) / max(1, c.fw - 1) if outward_from_left else c.fx / max(1, c.fw - 1)
            if out > 0.8 and (c.fy == 0 or c.fy == c.fh - 1):
                return None
            if glow:
                return (0, 0, 0, 0)
            return jitter(mix((150, 112, 72), CREAM_SHADE, out * 0.6), c.gx, c.gy, 95)
        return m

    def fuzz(c):
        return jitter(mix(CREAM, (176, 140, 98), vnoise(c.gx, c.gy, 1.2, 96)), c.gx, c.gy, 97, 0.12)

    def abdomen(c):
        col = mix((146, 108, 70), (110, 80, 50), (c.gy % 2) * 0.6)
        return jitter(col, c.gx, c.gy, 98)

    def head(c):
        return jitter((110, 80, 54), c.gx, c.gy, 99)

    def eyes(c):
        return (24, 20, 18)

    def antenna(c):
        if c.face not in ("left", "right"):
            return None
        return (168, 136, 96) if (c.fx + c.fy) % 2 == 0 else None

    def blank(c):
        return (0, 0, 0, 0)

    mats = dict(fuzz=fuzz, abdomen=abdomen, head=head, eyes=eyes, antenna=antenna,
                wing_r=wing(True, False), wing_l=wing(False, False), hind_r=hind(True, False), hind_l=hind(False, False))
    glow = dict(fuzz=blank, abdomen=blank, head=blank, eyes=blank, antenna=blank,
                wing_r=wing(True, True), wing_l=wing(False, True), hind_r=hind(True, True), hind_l=hind(False, True))
    return write("amberwing", parts, mats, extra={"glow": glow})


# ---- Bramblefox: a forest fox with a thick cream-tipped tail --------------------------------------

def bramblefox():
    parts = [
        Part("body", "root", (0, 17, 0), cubes=[Cube((-3, -3, -6), (6, 5, 11), "coat", {"bottom": "cream"})]),
        Part("head", "root", (0, 15.5, -6), cubes=[
            Cube((-3.5, -3, -4), (7, 5, 4), "coat", {"front": "face"}),
            Cube((-1.5, -0.5, -7), (3, 2, 3), "muzzle", {"front": "nose"})]),
        Part("right_ear", "head", (-2, -3, -2), (0, 0, -8), [Cube((-1.5, -3, 0), (3, 3, 1), "ear", {"front": "ear_in"})]),
        Part("left_ear", "head", (2, -3, -2), (0, 0, 8), [Cube((-1.5, -3, 0), (3, 3, 1), "ear", {"front": "ear_in"})]),
        Part("tail", "body", (0, -1.5, 5), (12, 0, 0), [Cube((-2, -2, 0), (4, 4, 9), "tail")]),
    ]
    for name, x, z in (("right_front_leg", -1.8, -4), ("left_front_leg", 1.8, -4), ("right_hind_leg", -1.8, 3.5), ("left_hind_leg", 1.8, 3.5)):
        parts.append(Part(name, "root", (x, 19, z), cubes=[Cube((-1, 0, -1), (2, 5, 2), "leg")]))

    red = (172, 86, 44)
    red_dark = (128, 60, 32)

    def coat(c):
        col = mix(red, red_dark, vnoise(c.gx, c.gy, 2.0, 101) * 0.8)
        if c.face == "top":
            col = mul(col, 0.88)
        if c.side and c.ty > 0.7:
            col = mix(col, CREAM, 0.55)
        return jitter(col, c.gx, c.gy, 102)

    def cream(c):
        return jitter(mix(CREAM, CREAM_SHADE, h2(c.gx, c.gy, 103)), c.gx, c.gy, 104)

    def face(c):
        if c.fy == 1 and c.fx in (1, c.fw - 2):
            return (34, 22, 14)
        if c.fy == 1 and c.fx in (2, c.fw - 3):
            return (196, 132, 48)  # amber eyes
        if c.fy >= 3 and (c.fx <= 1 or c.fx >= c.fw - 2):
            return cream(c)
        return coat(c)

    def muzzle(c):
        return cream(c) if c.face != "top" else coat(c)

    def nose(c):
        return (30, 22, 18) if c.fy == 0 and c.fx == 1 else cream(c)

    def ear(c):
        col = mix(red_dark, (70, 40, 26), 0.4)
        if c.fy == 0:
            col = (52, 32, 22)
        return jitter(col, c.gx, c.gy, 105)

    def ear_in(c):
        return (60, 38, 30) if c.fy == 0 else jitter((206, 170, 140), c.gx, c.gy, 106)

    def tail(c):
        # Back end of the tail is the tip: the last three rows on the sides, and the back face.
        tip = False
        if c.face == "back":
            tip = True
        elif c.face in ("left", "right"):
            tip = (c.fx >= c.fw - 3) if c.face == "left" else (c.fx <= 2)
        elif c.face in ("top", "bottom"):
            tip = c.fy <= 2
        if tip:
            return cream(c)
        col = mix(red, red_dark, vnoise(c.gx * 2, c.gy, 2.0, 107))
        return jitter(col, c.gx, c.gy, 108, 0.1)

    def leg(c):
        col = mix((78, 48, 30), (54, 34, 22), vnoise(c.gx, c.gy, 2, 109))
        return jitter(col, c.gx, c.gy, 110)

    mats = dict(coat=coat, cream=cream, face=face, muzzle=muzzle, nose=nose, ear=ear, ear_in=ear_in, tail=tail, leg=leg)
    return write("bramblefox", parts, mats)


# ---- The Cairn: a guardian built like a ruined foundation -----------------------------------------

def cairn():
    parts = [
        Part("body", "root", (0, 12, 0), cubes=[
            Cube((-8, -14, -5), (16, 14, 10), "layers"),
            Cube((-9, -18, -6), (18, 4, 12), "brick"),
            Cube((-6, 0, -4), (12, 4, 8), "clay")]),
        Part("head", "body", (0, -18, -2), cubes=[
            Cube((-3.5, -5, -4), (7, 6, 7), "stone_head", {"front": "face"})]),
        Part("right_arm", "body", (-10.5, -15, 0), cubes=[
            Cube((-3, -2, -3), (5, 19, 6), "arm"),
            Cube((-3.5, 15, -3.5), (6, 6, 7), "fist")]),
        Part("left_arm", "body", (10.5, -15, 0), cubes=[
            Cube((-2, -2, -3), (5, 19, 6), "arm"),
            Cube((-2.5, 15, -3.5), (6, 6, 7), "fist")]),
        Part("right_leg", "root", (-4, 15, 0), cubes=[Cube((-2.5, -1, -3), (5, 10, 6), "leg")]),
        Part("left_leg", "root", (4, 15, 0), cubes=[Cube((-2.5, -1, -3), (5, 10, 6), "leg")]),
    ]

    def stone(c, seed):
        col = mix((128, 124, 116), (96, 92, 86), vnoise(c.gx, c.gy, 2.5, seed))
        if h2(c.gx, c.gy, seed + 1) > 0.93:
            col = (70, 68, 64)
        return jitter(col, c.gx, c.gy, seed + 2)

    def brick(c):
        row = c.gy // 3
        off = 3 if row % 2 else 0
        if c.gy % 3 == 2 or (c.gx + off) % 6 == 5:
            return jitter((176, 166, 150), c.gx, c.gy, 121)  # mortar
        tone = 0.8 + h2((c.gx + off) // 6, row, 122) * 0.35
        col = mul((146, 70, 54), tone)
        if c.face == "top" and vnoise(c.gx, c.gy, 3, 123) > 0.6:
            col = mix((84, 118, 54), (64, 96, 42), h2(c.gx, c.gy, 124))
        return jitter(col, c.gx, c.gy, 125)

    def clay(c):
        return jitter(mix((164, 112, 82), (138, 92, 66), vnoise(c.gx, c.gy, 3, 126)), c.gx, c.gy, 127)

    def layers(c):
        # Courses of stone, clay and old brick, like the side of a dug-out foundation.
        if not c.side:
            return stone(c, 130)
        band = c.fy // 3
        kind = [0, 1, 0, 2, 0][band % 5]
        if kind == 1:
            return clay(c)
        if kind == 2:
            return brick(c)
        col = stone(c, 131)
        if c.fy % 3 == 0:
            col = mul(col, 0.8)
        return col

    def stone_head(c):
        return stone(c, 140)

    def face(c):
        # Two thin slits, dim amber far inside.
        if c.fy == 2 and c.fx in (1, 2, c.fw - 3, c.fw - 2):
            return (150, 104, 50) if c.fx in (2, c.fw - 3) else (36, 30, 26)
        if c.fy == 4 and 2 <= c.fx <= c.fw - 3:
            return (60, 56, 52)
        return stone(c, 141)

    def arm(c):
        col = stone(c, 150)
        if c.side and c.fy % 5 == 0:
            col = mul(col, 0.78)
        if c.side and 6 < c.fy < 9 and vnoise(c.gx, c.gy, 2, 151) > 0.55:
            col = (88, 120, 56)
        return col

    def fist(c):
        return mul(stone(c, 160), 0.92)

    def leg(c):
        col = stone(c, 170)
        if c.side and c.fy >= c.fh - 2:
            col = mul(col, 0.75)
        return col

    mats = dict(layers=layers, brick=brick, clay=clay, stone_head=stone_head, face=face, arm=arm, fist=fist, leg=leg)
    return write("cairn", parts, mats)


# ---- Burrower: a digging beetle as big as a dog ----------------------------------------------------

def burrower():
    parts = [
        Part("thorax", "root", (0, 18, -2), cubes=[Cube((-4.5, -3.5, -3), (9, 6, 6), "shell", {"bottom": "under"})]),
        Part("abdomen", "thorax", (0, 0, 3), cubes=[Cube((-5, -4, 0), (10, 6, 9), "abdomen", {"bottom": "under"})]),
        Part("head", "thorax", (0, 1, -3), cubes=[
            Cube((-3.5, -3, -4), (7, 5, 4), "shell", {"front": "face", "bottom": "under"}),
            Cube((-2.5, 0, -6), (1, 1, 2), "mandible"),
            Cube((1.5, 0, -6), (1, 1, 2), "mandible")]),
        Part("right_claw", "thorax", (-3.5, 2, -4), (-20, 15, 0), [
            Cube((-2, -1, -5), (3, 3, 5), "claw"),
            Cube((-2.5, 0, -7), (4, 2, 2), "claw_tip")]),
        Part("left_claw", "thorax", (3.5, 2, -4), (-20, -15, 0), [
            Cube((-1, -1, -5), (3, 3, 5), "claw"),
            Cube((-1.5, 0, -7), (4, 2, 2), "claw_tip")]),
    ]
    for i, z in enumerate((-1, 2, 5)):
        parts.append(Part("right_leg_%d" % i, "root", (-4, 19, z), (0, (i - 1) * 25, -40), [Cube((-7, -0.5, -0.5), (7, 1, 1), "leg")]))
        parts.append(Part("left_leg_%d" % i, "root", (4, 19, z), (0, -(i - 1) * 25, 40), [Cube((0, -0.5, -0.5), (7, 1, 1), "leg")]))

    def shell(c):
        col = mix((84, 56, 38), (58, 38, 26), vnoise(c.gx, c.gy, 2.2, 181))
        if c.face == "top" and h2(c.gx, c.gy, 182) > 0.8:
            col = (126, 92, 60)  # a shine
        return jitter(col, c.gx, c.gy, 183)

    def abdomen(c):
        col = shell(c)
        seg = c.fy if c.face in ("left", "right") else c.fy
        if c.face in ("left", "right") and c.fx % 3 == 0:
            col = (40, 26, 18)
        if c.face == "top" and c.fy % 3 == 0:
            col = (40, 26, 18)
        return col

    def under(c):
        return jitter(mix((130, 100, 72), (104, 80, 56), (c.gy % 3 == 0) * 0.7), c.gx, c.gy, 185)

    def face(c):
        if c.fy == 1 and c.fx in (0, c.fw - 1):
            return (150, 70, 34)
        return shell(c)

    def mandible(c):
        return (48, 34, 24)

    def claw(c):
        return jitter(mix((70, 48, 32), (52, 36, 24), vnoise(c.gx, c.gy, 1.5, 187)), c.gx, c.gy, 188)

    def claw_tip(c):
        return jitter((188, 168, 138), c.gx, c.gy, 189) if c.face == "front" or c.fy == 0 else claw(c)

    def leg(c):
        return jitter((62, 42, 28), c.gx, c.gy, 190)

    mats = dict(shell=shell, abdomen=abdomen, under=under, face=face, mandible=mandible, claw=claw, claw_tip=claw_tip, leg=leg)
    return write("burrower", parts, mats)


# ---- Thornboar: a wild boar with a ridge of bristles ---------------------------------------------

def thornboar():
    parts = [
        Part("body", "root", (0, 14, 0), cubes=[
            Cube((-5, -4, -8), (10, 9, 15), "hide", {"bottom": "belly"}),
            Cube((-2, -7, -7), (4, 3, 11), "bristles")]),
        Part("head", "root", (0, 13, -8), cubes=[
            Cube((-4, -3, -6), (8, 7, 6), "hide", {"front": "face"}),
            Cube((-2.5, 0.5, -8.5), (5, 3, 3), "snout", {"front": "nose"})]),
        Part("right_tusk", "head", (-2.5, 1.5, -8), cubes=[Cube((-1, -3, -0.5), (1, 3, 1), "tusk")]),
        Part("left_tusk", "head", (2.5, 1.5, -8), cubes=[Cube((0, -3, -0.5), (1, 3, 1), "tusk")]),
        Part("right_ear", "head", (-3.5, -3, -2), (0, 0, -30), [Cube((-1, -2, 0), (2, 2, 1), "ear")]),
        Part("left_ear", "head", (3.5, -3, -2), (0, 0, 30), [Cube((-1, -2, 0), (2, 2, 1), "ear")]),
        Part("tail", "body", (0, -2, 7), (25, 0, 0), [Cube((-0.5, 0, 0), (1, 4, 1), "tail")]),
    ]
    for name, x, z in (("right_front_leg", -3, -5), ("left_front_leg", 3, -5), ("right_hind_leg", -3, 5), ("left_hind_leg", 3, 5)):
        parts.append(Part(name, "root", (x, 19, z), cubes=[Cube((-1.5, 0, -1.5), (3, 5, 3), "leg")]))

    base = (108, 88, 68)
    dark = (72, 58, 44)

    def hide(c):
        col = mix(base, dark, vnoise(c.gx, c.gy * 3, 2.0, 201) * 0.8)
        if c.face == "top":
            col = mix(col, (60, 48, 38), 0.4)
        return jitter(col, c.gx, c.gy, 202, 0.09)

    def belly(c):
        return jitter(mix((132, 112, 92), (110, 94, 78), vnoise(c.gx, c.gy, 2, 203)), c.gx, c.gy, 204)

    def bristles(c):
        # Ragged spikes: on the sides, a jagged top edge; dark with rusty tips.
        if c.side:
            height_here = int(h2(c.fx, 0, 205) * 3)
            if c.fy < height_here:
                return None
            return (150, 92, 52) if c.fy == height_here else jitter((58, 46, 36), c.gx, c.gy, 206)
        if c.face == "top":
            return (150, 92, 52) if h2(c.gx, c.gy, 207) > 0.6 else (64, 50, 38)
        return (58, 46, 36)

    def face(c):
        if c.fy == 2 and c.fx in (1, c.fw - 2):
            return (20, 16, 14)
        return hide(c)

    def snout(c):
        return jitter((150, 120, 104), c.gx, c.gy, 208)

    def nose(c):
        if c.fy == 1 and c.fx in (1, c.fw - 2):
            return (54, 38, 34)
        return jitter((168, 136, 120), c.gx, c.gy, 209)

    def tusk(c):
        return jitter((228, 218, 192) if c.fy < 2 else (200, 186, 156), c.gx, c.gy, 210)

    def ear(c):
        return jitter(dark, c.gx, c.gy, 211)

    def tail(c):
        return (52, 42, 34)

    def leg(c):
        col = mix(dark, (50, 40, 32), 0.5)
        if c.side and c.fy == c.fh - 1:
            col = (36, 30, 26)
        return jitter(col, c.gx, c.gy, 212)

    mats = dict(hide=hide, belly=belly, bristles=bristles, face=face, snout=snout, nose=nose, tusk=tusk, ear=ear, tail=tail, leg=leg)
    return write("thornboar", parts, mats)


# ---- The Hollow Owl: a big night bird with empty eyes ---------------------------------------------

def hollow_owl():
    parts = [
        Part("body", "root", (0, 14, 0), cubes=[Cube((-4, -6, -3.5), (8, 11, 7), "plumage", {"front": "breast"})]),
        Part("head", "body", (0, -6, -0.5), cubes=[
            Cube((-4.5, -7, -4.5), (9, 7, 8), "plumage", {"front": "face"}),
            Cube((-0.5, -3, -5.5), (1, 2, 1), "beak")]),
        Part("right_tuft", "head", (-3.5, -7, -2), (0, 0, -15), [Cube((-1, -3, -0.5), (2, 3, 1), "tuft")]),
        Part("left_tuft", "head", (3.5, -7, -2), (0, 0, 15), [Cube((-1, -3, -0.5), (2, 3, 1), "tuft")]),
        Part("right_wing", "body", (-4, -5, 0), cubes=[Cube((-1, 0, -3), (1, 11, 7), "wing")]),
        Part("left_wing", "body", (4, -5, 0), cubes=[Cube((0, 0, -3), (1, 11, 7), "wing")]),
        Part("tail", "body", (0, 4, 3), (40, 0, 0), [Cube((-3, 0, 0), (6, 1, 5), "tail")]),
        Part("right_leg", "body", (-2, 5, 0), cubes=[Cube((-1, 0, -1), (2, 3, 2), "leg"), Cube((-1, 3, -2), (2, 1, 3), "talon")]),
        Part("left_leg", "body", (2, 5, 0), cubes=[Cube((-1, 0, -1), (2, 3, 2), "leg"), Cube((-1, 3, -2), (2, 1, 3), "talon")]),
    ]
    base = (122, 110, 96)
    bar = (84, 74, 64)

    def plumage(c):
        col = mix(base, bar, vnoise(c.gx, c.gy, 2.0, 221) * 0.6)
        if c.side and c.fy % 3 == 1 and h2(c.gx, c.gy, 222) > 0.35:
            col = bar
        if h2(c.gx, c.gy, 223) > 0.9:
            col = (182, 170, 150)
        return jitter(col, c.gx, c.gy, 224)

    def breast(c):
        col = mix((168, 156, 138), (140, 128, 112), vnoise(c.gx, c.gy, 2, 225))
        if c.fy % 3 == 0 and (c.fx + c.fy // 3) % 2 == 0:
            col = bar
        return jitter(col, c.gx, c.gy, 226)

    def face(c):
        # A pale disc with two deep, empty sockets and a faint pale ring around each.
        cx = [2, c.fw - 3]
        cy = 3
        for ex in cx:
            d = math.hypot(c.fx - ex, c.fy - cy)
            if d < 1.1:
                return (14, 12, 12)
            if d < 1.7:
                return (34, 30, 28)
            if d < 2.3:
                return (198, 190, 172)
        if c.fy <= 1:
            return plumage(c)
        return jitter(mix((176, 166, 148), (150, 140, 124), vnoise(c.gx, c.gy, 2, 227)), c.gx, c.gy, 228)

    def beak(c):
        return (52, 46, 40)

    def tuft(c):
        return jitter(bar, c.gx, c.gy, 229)

    def wing(c):
        col = plumage(c)
        if c.side and c.fy >= c.fh - 3 and (c.fx % 2 == 0):
            col = mul(col, 0.75)  # long flight feathers
        if c.side and c.fx % 3 == 0 and c.fy > 2:
            col = mul(col, 0.88)
        return col

    def tail(c):
        return jitter(bar if c.gx % 2 == 0 else base, c.gx, c.gy, 230)

    def leg(c):
        return jitter((150, 138, 120), c.gx, c.gy, 231)

    def talon(c):
        return (40, 36, 32) if c.face == "front" else (90, 82, 72)

    mats = dict(plumage=plumage, breast=breast, face=face, beak=beak, tuft=tuft, wing=wing, tail=tail, leg=leg, talon=talon)
    return write("hollow_owl", parts, mats)


def preview(images):
    os.makedirs(os.path.join(ROOT, "build"), exist_ok=True)
    scale = 4
    width = sum(i.width * scale + 8 for i in images)
    height = max(i.height * scale for i in images)
    sheet = Image.new("RGBA", (width, height), (40, 40, 44, 255))
    x = 0
    for img in images:
        sheet.paste(img.resize((img.width * scale, img.height * scale), Image.NEAREST), (x, 0), img.resize((img.width * scale, img.height * scale), Image.NEAREST))
        x += img.width * scale + 8
    sheet.save(os.path.join(ROOT, "build", "creature_preview.png"))


if __name__ == "__main__":
    preview([mossback(), stoneback(), amberwing(), bramblefox(), cairn(), burrower(), thornboar(), hollow_owl()])
    print("wrote 8 creatures")
