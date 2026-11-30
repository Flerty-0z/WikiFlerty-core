import sys, zipfile, io
from PIL import Image, ImageDraw, ImageFont
out = sys.argv[1]
font = sys.argv[2] if len(sys.argv) > 2 else None
z = zipfile.ZipFile(out, 'w')
z.writestr('ComicInfo.xml', '<?xml version="1.0"?><ComicInfo><Title>Тестовая манга</Title><Writer>WikiFlerty</Writer><Manga>YesAndRightToLeft</Manga></ComicInfo>')
colors = [(232, 214, 180), (200, 220, 236), (214, 236, 200), (236, 206, 214), (222, 214, 240), (240, 230, 190)]
for i in range(6):
    im = Image.new('RGB', (800, 1200), colors[i])
    d = ImageDraw.Draw(im)
    try:
        f = ImageFont.truetype(font, 260) if font else ImageFont.load_default()
        s = ImageFont.truetype(font, 60) if font else ImageFont.load_default()
    except Exception:
        f = s = ImageFont.load_default()
    d.rectangle([30, 30, 770, 1170], outline=(40, 30, 20), width=10)
    d.text((400, 520), str(i + 1), fill=(40, 30, 20), font=f, anchor='mm')
    d.text((60, 70), 'R', fill=(200, 40, 40), font=s)
    d.polygon([(700, 1050), (620, 1010), (620, 1090)], fill=(40, 30, 20))
    b = io.BytesIO()
    im.save(b, 'JPEG', quality=80)
    z.writestr('%02d.jpg' % (i + 1), b.getvalue())
z.close()
