"""Left Behind teaser poster: grade the in-game render, put the other world in the puddle, add the type."""
import sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

RAW = '/home/user/poster/raw5/'
FONTS = '/home/user/poster/fonts/'
OUT = sys.argv[1] if len(sys.argv) > 1 else '/home/user/poster/poster.png'
cfg = dict(refl_scale=0.36, refl_dy=-150, refl_crop=0.48, refl_gain=0.55, title_y=0.075, exposure=0.9, bloom=0.9)
for a in sys.argv[2:]:
    k, v = a.split('=')
    cfg[k] = float(v)

scene = np.asarray(Image.open(RAW + 'poster_0_scene.png').convert('RGB')).astype(np.float32) / 255
maskshot = np.asarray(Image.open(RAW + 'poster_0_mask.png').convert('RGB')).astype(np.float32) / 255
H, W, _ = scene.shape

# ---- the puddle: where the magenta test block differs, and the pixel is water-blue ----
diff = np.abs(scene - maskshot).sum(2)
water = (diff > 0.15) & (scene[..., 2] > scene[..., 0] + 0.02)
wm = Image.fromarray((water * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(5)).filter(ImageFilter.MaxFilter(3))
wm = wm.filter(ImageFilter.GaussianBlur(1.5))
wmask = np.asarray(wm).astype(np.float32)[..., None] / 255
ys, xs = np.nonzero(np.asarray(wm) > 128)
px0, px1, py0, py1 = xs.min(), xs.max(), ys.min(), ys.max()

# ---- the reflection: the World That Left Behind at midday, upside down ----
dream = Image.open(RAW + 'poster_dream_0.png').convert('RGB')
dream = dream.crop((0, 0, dream.width, int(dream.height * cfg['refl_crop']))).transpose(Image.FLIP_TOP_BOTTOM)
s = cfg['refl_scale']
dream = dream.resize((int(dream.width * s), int(dream.height * s)), Image.LANCZOS).filter(ImageFilter.GaussianBlur(1.2))
refl = np.zeros_like(scene)
cx = (px0 + px1) // 2
ox = cx - dream.width // 2
oy = int(py0 + cfg['refl_dy'])
d = np.asarray(dream).astype(np.float32) / 255
dl = (d * [0.2126, 0.7152, 0.0722]).sum(2, keepdims=True)
d = np.clip(dl + (d - dl) * 1.35, 0, 1)
y0, y1 = max(oy, 0), min(oy + d.shape[0], H)
x0, x1 = max(ox, 0), min(ox + d.shape[1], W)
refl[y0:y1, x0:x1] = d[y0 - oy:y1 - oy, x0 - ox:x1 - ox]
# A little ripple: shift rows sideways by a slow wave.
rows = np.arange(H)
shift = (np.sin(rows / 7.0) * 2.0 + np.sin(rows / 2.3) * 0.8).astype(int)
for y in range(py0, py1 + 1):
    refl[y] = np.roll(refl[y], shift[y], axis=0)
# Dimmer than the real thing, and it fades towards the near edge (we look down into it there).
fade = np.clip(1.0 - (rows - py0) / max(py1 - py0, 1) * 0.55, 0.35, 1.0)[:, None, None]
img = scene * (1 - wmask) + (scene * 0.25 + refl * cfg['refl_gain'] * fade) * wmask

# ---- grade: real night. Darker, cooler; warm light stays warm ----
lum = (img * [0.2126, 0.7152, 0.0722]).sum(2, keepdims=True)
warm = np.clip((img[..., 0:1] - img[..., 2:3]) * 3.0, 0, 1) * np.clip(lum * 2.5, 0, 1)
night = img * cfg['exposure']
night = np.power(np.clip(night, 0, 1), 1.25)
tint = np.array([0.78, 0.92, 1.12], np.float32)
cool = night * tint
cool = cool * 0.85 + lum * cfg['exposure'] * 0.15 * tint  # slightly desaturated
img = cool * (1 - warm * 0.8) + night * np.array([1.08, 0.98, 0.85], np.float32) * (warm * 0.8)
# Keep the puddle's other world clearly daylit (not tinted blue-black as hard).
img = img * (1 - wmask * 0.5) + (scene * 0.25 + refl * cfg['refl_gain'] * fade) * 0.85 * wmask * 0.5

# ---- light: bloom around the lantern, the window, the moon, his eyes ----
lumg = (img * [0.2126, 0.7152, 0.0722]).sum(2)
warmness = np.clip((img[..., 0] - img[..., 2]) * 4.0, 0, 1)
bright = (np.clip((lumg - 0.45) * 3.0, 0, 1) * (0.35 + 0.65 * warmness) + np.clip((lumg - 0.18) * 4, 0, 1) * warmness * 0.6)[..., None] * img
bright = bright * (1 - wmask)  # the puddle glows by itself, no bloom
bl = Image.fromarray((np.clip(bright, 0, 1) * 255).astype(np.uint8))
bloom = sum(np.asarray(bl.filter(ImageFilter.GaussianBlur(r))).astype(np.float32) / 255 * w for r, w in ((5, 0.5), (20, 0.7), (70, 0.8)))
img = img + bloom * cfg['bloom']

# Warm lantern light pool around Steve's feet (the light block already lights the ground; this is the glow in the air).
def glow(cx, cy, r, color, amt):
    yy, xx = np.mgrid[0:H, 0:W]
    g = np.exp(-(((xx - cx) ** 2 + (yy - cy) ** 2) / (2 * r * r)))[..., None]
    return g * np.array(color, np.float32) * amt

# ---- vignette and a dark band behind the type ----
yy, xx = np.mgrid[0:H, 0:W]
r = np.sqrt(((xx - W / 2) / (W * 0.62)) ** 2 + ((yy - H * 0.5) / (H * 0.6)) ** 2)
vig = np.clip(1.0 - np.power(np.clip(r - 0.45, 0, 1), 1.6) * 1.1, 0.15, 1)[..., None]
img = img * vig
top = np.clip(1 - (yy / (H * 0.2)), 0, 1)[..., None] ** 1.5
bot = np.clip((yy - H * 0.84) / (H * 0.16), 0, 1)[..., None] ** 1.3
img = img * (1 - top * 0.55) * (1 - bot * 0.72)

# ---- grain ----
rng = np.random.default_rng(3)
grain = rng.normal(0, 1, (H // 2, W // 2)).astype(np.float32)
grain = np.asarray(Image.fromarray(((grain * 0.18 + 0.5) * 255).clip(0, 255).astype(np.uint8)).resize((W, H), Image.BILINEAR)).astype(np.float32) / 255 - 0.5
img = img + grain[..., None] * 0.09 * (0.4 + 0.6 * (1 - np.clip(lumg[..., None] * 1.5, 0, 1)))
img = np.clip(img, 0, 1)
out = Image.fromarray((img * 255).astype(np.uint8))

# ---- type ----
def tracked(draw, text, font, cx, y, tracking, fill):
    widths = [draw.textlength(ch, font=font) for ch in text]
    total = sum(widths) + tracking * (len(text) - 1)
    x = cx - total / 2
    for ch, w in zip(text, widths):
        draw.text((x, y), ch, font=font, fill=fill)
        x += w + tracking
    return total

layer = Image.new('RGBA', out.size, (0, 0, 0, 0))
dr = ImageDraw.Draw(layer)
title = ImageFont.truetype(FONTS + 'Cinzel.ttf', 150)
title.set_variation_by_name('Bold')
ty = int(H * cfg['title_y'])
tracked(dr, 'LEFT BEHIND', title, W / 2, ty, 26, (226, 228, 222, 255))
# A faint cold glow behind the title.
glowl = layer.filter(ImageFilter.GaussianBlur(14))
tag = ImageFont.truetype(FONTS + 'CormorantGaramond-Italic.ttf', 62)
tag.set_variation_by_name('Medium Italic')
dr.text((W / 2, H * 0.905), 'He remembers everything.', font=tag, fill=(214, 214, 208, 255), anchor='mm')
dr.text((W / 2, H * 0.935), 'Even what you forgot.', font=tag, fill=(214, 214, 208, 255), anchor='mm')
small = ImageFont.truetype(FONTS + 'Cinzel.ttf', 30)
small.set_variation_by_name('Regular')
tracked(dr, 'A HORROR MOD', small, W / 2, H * 0.963, 12, (150, 152, 150, 255))
out = out.convert('RGBA')
g = Image.new('RGBA', out.size, (0, 0, 0, 0))
g.putalpha(glowl.getchannel('A').point(lambda v: int(v * 0.35)))
g = Image.merge('RGBA', (*Image.new('RGB', out.size, (170, 190, 220)).split(), g.getchannel('A')))
out = Image.alpha_composite(out, g)
out = Image.alpha_composite(out, layer).convert('RGB')
out.save(OUT, optimize=True)
print('saved', OUT, out.size, 'puddle', (px0, py0, px1, py1))
