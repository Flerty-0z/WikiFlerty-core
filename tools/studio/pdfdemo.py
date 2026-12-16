import sys, math, random
from PIL import Image, ImageDraw, ImageFont

def font(size, bold=False):
    for p in (["/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"] if bold else []) + ["/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]:
        try:
            return ImageFont.truetype(p, size)
        except Exception:
            pass
    return ImageFont.load_default()

W, H = 1240, 1754
pages = []
random.seed(3)
paper = (250, 246, 236)
ink = (40, 34, 30)

p = Image.new("RGB", (W, H), paper); d = ImageDraw.Draw(p)
d.rectangle((70, 70, W - 70, H - 70), outline=(150, 120, 80), width=4)
d.text((W / 2, 300), "АТЛАС", font=font(120, True), fill=ink, anchor="mm")
d.text((W / 2, 430), "звёздного неба", font=font(64), fill=ink, anchor="mm")
cx, cy, R = W / 2, 1000, 330
d.ellipse((cx - R, cy - R, cx + R, cy + R), fill=(28, 36, 70))
for _ in range(260):
    a = random.random() * 6.283; r = R * math.sqrt(random.random())
    x, y = cx + r * math.cos(a), cy + r * math.sin(a); s = random.choice([1, 1, 2, 3])
    d.ellipse((x - s, y - s, x + s, y + s), fill=(255, 245, 210))
pts = [(cx - 180, cy - 90), (cx - 60, cy - 140), (cx + 40, cy - 60), (cx + 160, cy - 110), (cx + 120, cy + 60), (cx - 20, cy + 120)]
d.line(pts, fill=(255, 220, 140), width=3)
for x, y in pts:
    d.ellipse((x - 8, y - 8, x + 8, y + 8), fill=(255, 230, 160))
d.text((W / 2, 1520), "Издание для любителей астрономии", font=font(40), fill=(110, 90, 70), anchor="mm")
pages.append(p)

p = Image.new("RGB", (W, H), paper); d = ImageDraw.Draw(p)
d.text((110, 140), "Глава 1. Ярчайшие звёзды", font=font(58, True), fill=ink)
rows = [("Звезда", "Созвездие", "Блеск", "Расстояние"), ("Сириус", "Большой Пёс", "−1,46", "8,6 св. лет"), ("Канопус", "Киль", "−0,74", "310 св. лет"), ("Арктур", "Волопас", "−0,05", "37 св. лет"), ("Вега", "Лира", "0,03", "25 св. лет"), ("Капелла", "Возничий", "0,08", "43 св. лет"), ("Ригель", "Орион", "0,13", "860 св. лет")]
x0, y0, cw, rh = 110, 300, [300, 320, 180, 220], 90
for i, row in enumerate(rows):
    y = y0 + i * rh
    if i == 0:
        d.rectangle((x0, y, x0 + sum(cw), y + rh), fill=(232, 220, 196))
    x = x0
    for j, cell in enumerate(row):
        d.rectangle((x, y, x + cw[j], y + rh), outline=(150, 130, 100), width=2)
        d.text((x + 18, y + rh / 2), cell, font=font(36, i == 0), fill=ink, anchor="lm")
        x += cw[j]
text = ["Сириус — самая яркая звезда ночного неба.", "Её свет идёт до Земли почти девять лет.", "Зимой её легко найти левее и ниже Ориона:", "три звезды пояса указывают прямо на неё."]
for i, t in enumerate(text):
    d.text((110, 1000 + i * 62), t, font=font(40), fill=ink)
cx, cy = W - 330, 1450
for k in range(5, 0, -1):
    r = 40 * k
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(255 - 18 * k, 235 - 22 * k, 200 - 30 * k))
d.text((cx, cy + 250), "Рис. 1. Сириус A и B", font=font(32), fill=(110, 90, 70), anchor="mm")
pages.append(p)

p = Image.new("RGB", (W, H), paper); d = ImageDraw.Draw(p)
d.text((110, 140), "Глава 2. Планеты", font=font(58, True), fill=ink)
planets = [("Меркурий", 18, (170, 160, 150)), ("Венера", 30, (230, 200, 140)), ("Земля", 32, (90, 150, 220)), ("Марс", 24, (210, 110, 70)), ("Юпитер", 80, (215, 170, 120)), ("Сатурн", 68, (230, 205, 150))]
x = 150
d.ellipse((-420, 500, 120, 1040), fill=(255, 200, 90))
for name, r, c in planets:
    x += r + 40
    d.ellipse((x - r, 770 - r, x + r, 770 + r), fill=c)
    if name == "Сатурн":
        d.ellipse((x - r * 1.7, 770 - r * 0.45, x + r * 1.7, 770 + r * 0.45), outline=(190, 160, 110), width=6)
    d.text((x, 770 + r + 60), name, font=font(30), fill=ink, anchor="mm")
    x += r + 20
for i, t in enumerate(["Восемь планет обращаются вокруг Солнца.", "Юпитер больше всех остальных вместе взятых,", "а кольца Сатурна видны даже в небольшой телескоп."]):
    d.text((110, 1150 + i * 62), t, font=font(40), fill=ink)
pages.append(p)

pages[0].save(sys.argv[1], save_all=True, append_images=pages[1:], resolution=150, title="Атлас звёздного неба", author="Студия")
