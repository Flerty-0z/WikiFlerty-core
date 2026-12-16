import random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageChops

W, H = 1080, 2400
random.seed(7)
base = Image.new("RGB", (W, H))
d = ImageDraw.Draw(base)
for y in range(H):
    k = y / H
    d.line([(0, y), (W, y)], fill=(int(30 + 90 * k), int(48 + 20 * k), int(92 - 30 * k)))
glow = Image.new("RGB", (W, H), (0, 0, 0))
g = ImageDraw.Draw(glow)
warm = [(255, 196, 120), (255, 160, 110), (250, 220, 170), (230, 130, 170), (150, 200, 255), (255, 235, 200)]
for _ in range(46):
    r = random.randint(50, 150)
    x = random.randint(-80, W + 80)
    y = int(H * (0.15 + 0.75 * random.random() ** 0.8))
    c = random.choice(warm)
    a = random.uniform(0.25, 0.6)
    g.ellipse((x - r, y - r, x + r, y + r), fill=tuple(int(v * a) for v in c))
glow = glow.filter(ImageFilter.GaussianBlur(22))
sp = Image.new("RGB", (W, H), (0, 0, 0))
sd = ImageDraw.Draw(sp)
for _ in range(260):
    x = random.randint(0, W); y = int(H * (0.3 + 0.6 * random.random()))
    r = random.choice([2, 3, 4, 6])
    sd.ellipse((x - r, y - r, x + r, y + r), fill=random.choice(warm))
sp = sp.filter(ImageFilter.GaussianBlur(2.5))
glow = ImageChops.add(glow, sp)
out = Image.blend(base, Image.composite(glow, base, glow.convert("L")), 0.85)
from PIL import ImageChops
out = ImageChops.add(base, glow.point(lambda v: int(v * 0.9)))
vig = Image.new("L", (W, H), 0)
ImageDraw.Draw(vig).ellipse((-W * 0.3, -H * 0.1, W * 1.3, H * 1.1), fill=255)
vig = vig.filter(ImageFilter.GaussianBlur(220))
out = Image.composite(out, Image.new("RGB", (W, H), (8, 6, 10)), vig)
out.save(sys.argv[1], quality=88)
