import sys
import numpy as np
from PIL import Image, ImageFilter

W, H = 1080, 2400
rng = np.random.default_rng(11)
yy = np.linspace(0, 1, H)[:, None]
xx = np.linspace(0, 1, W)[None, :]
top = np.array([58, 72, 104.0])
mid = np.array([186, 150, 150.0])
low = np.array([232, 190, 160.0])
sky = np.where(yy[..., None] < 0.42, top + (mid - top) * (yy[..., None] / 0.42), mid + (low - mid) * np.clip((yy[..., None] - 0.42) / 0.2, 0, 1))
sky = sky * np.ones((1, W, 1))
sun = np.exp(-(((xx - 0.62) / 0.16) ** 2 + ((yy - 0.55) / 0.07) ** 2))[..., None] * np.array([70, 50, 25.0])
img = sky + sun


def ridge(base, amp, rough, seed):
    r = np.random.default_rng(seed)
    n = W
    y = np.zeros(n)
    for octv in range(6):
        k = 2 ** octv * 2
        pts = r.uniform(-1, 1, k + 2)
        xs = np.linspace(0, k + 1, n)
        y += np.interp(xs, np.arange(k + 2), pts) * amp * (rough ** octv)
    return base * H + y * H


layers = [(0.56, 0.05, 0.55, (150, 128, 140), 0.55), (0.62, 0.06, 0.55, (112, 98, 120), 0.4), (0.69, 0.07, 0.5, (76, 70, 96), 0.28), (0.78, 0.06, 0.5, (44, 44, 66), 0.15), (0.88, 0.05, 0.45, (26, 28, 44), 0.0)]
Y = np.arange(H)[:, None]
for i, (b, a, r, c, fog) in enumerate(layers):
    line = ridge(b, a, r, 30 + i)[None, :]
    mask = (Y >= line).astype(float)
    m = Image.fromarray((mask * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.2))
    mask = np.asarray(m).astype(float)[..., None] / 255
    col = np.array(c, float)
    shade = col * (1 + 0.08 * np.clip((Y - line) / (0.25 * H), 0, 1)[..., None] * -1)
    img = img * (1 - mask) + shade * mask
    fogband = np.exp(-(((Y - line - 0.015 * H) / (0.03 * H)) ** 2))[..., None] * fog
    img = img * (1 - fogband * 0.6) + np.array([235, 205, 190.0]) * fogband * 0.6
img = img + rng.normal(0, 3.0, img.shape)
Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.6)).save(sys.argv[1], quality=90)
