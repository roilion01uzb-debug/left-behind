"""Draws the journal book for 0.9.5: a worn leather cover with two parchment pages, 512x320."""
import random
from PIL import Image, ImageDraw, ImageFilter

W, H = 512, 320
OUT = "src/main/resources/assets/leftbehind/textures/gui/journal.png"
random.seed(95)


def noise(img, amount):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            n = random.randint(-amount, amount)
            px[x, y] = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)


img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
# Cover: dark leather, rounded, with a stitched inner line.
d.rounded_rectangle((0, 0, W - 1, H - 1), radius=14, fill=(62, 38, 22, 255))
d.rounded_rectangle((3, 3, W - 4, H - 4), radius=12, outline=(84, 54, 32, 255), width=2)
noise(img, 9)
for x in range(10, W - 10, 6):
    d.line((x, 7, x + 3, 7), fill=(120, 86, 52, 255))
    d.line((x, H - 8, x + 3, H - 8), fill=(120, 86, 52, 255))

# Pages: a few stacked edges under each page, then the page itself.
pages = Image.new("RGBA", (W, H), (0, 0, 0, 0))
pd = ImageDraw.Draw(pages)
L = (16, 13, 253, 307)
R = (259, 13, 496, 307)
for i in range(3, 0, -1):
    shade = (196 - i * 14, 182 - i * 14, 150 - i * 14, 255)
    pd.rectangle((L[0] - i, L[1] + i, L[2], L[3] + i), fill=shade)
    pd.rectangle((R[0], R[1] + i, R[2] + i, R[3] + i), fill=shade)
pd.rectangle(L, fill=(228, 214, 182, 255))
pd.rectangle(R, fill=(228, 214, 182, 255))
noise(pages, 7)

# Age: darker toward the outer edges, stains, a shadow in the gutter.
shade = Image.new("L", (W, H), 0)
sd = ImageDraw.Draw(shade)
for (x0, y0, x1, y1) in (L, R):
    for i in range(18):
        a = int(70 * (1 - i / 18) ** 2)
        sd.rectangle((x0 + i, y0 + i, x1 - i, y1 - i), outline=a)
for _ in range(14):
    cx, cy, r = random.randint(30, W - 30), random.randint(30, H - 30), random.randint(6, 26)
    sd.ellipse((cx - r, cy - r, cx + r, cy + r), outline=random.randint(18, 34), width=random.randint(1, 3))
    sd.ellipse((cx - r + 3, cy - r + 3, cx + r - 3, cy + r - 3), fill=random.randint(4, 12))
for i in range(22):
    a = int(80 * (1 - i / 22) ** 1.6)
    sd.line((256 - i, 13, 256 - i, 307), fill=a)
    sd.line((256 + i, 13, 256 + i, 307), fill=a)
shade = shade.filter(ImageFilter.GaussianBlur(2))
brown = Image.new("RGBA", (W, H), (70, 44, 20, 255))
mask = Image.new("L", (W, H), 0)
pm = pages.split()[3]
mask.paste(shade, (0, 0))
mask = Image.composite(mask, Image.new("L", (W, H), 0), pm)
pages = Image.composite(brown, pages, mask.point(lambda v: v))
pages.putalpha(pm)
img.alpha_composite(pages)

# The binding down the middle, and a red ribbon in the gutter hanging out of the bottom.
d = ImageDraw.Draw(img)
d.line((256, 13, 256, 307), fill=(120, 92, 60, 255), width=1)
d.polygon([(248, 13), (253, 13), (253, 318), (250, 314), (248, 318)], fill=(128, 24, 26, 255))
d.line((249, 13, 249, 316), fill=(150, 40, 40, 255))
img.save(OUT)
print("wrote", OUT, img.size)
