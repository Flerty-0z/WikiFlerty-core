import sys, random
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen import canvas

out = sys.argv[1]
pages = int(sys.argv[2]) if len(sys.argv) > 2 else 1180
pdfmetrics.registerFont(TTFont("Serif", "/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf"))
pdfmetrics.registerFont(TTFont("SerifB", "/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf"))
random.seed(7)
words = ("и в не на он что с как она я по это его но они к у же вы за бы так все то от мы из ее был ты было когда только еще сказал теперь даже меня тебя "
         "дверь машина город дорога ночь свет окно руки голос люди шаг время дом улица мост ветер дождь сердце взгляд тишина небо грузовик зараженные").split()
c = canvas.Canvas(out, pagesize=A4)
c.setTitle("Большая проверка")
W, H = A4
part = 0
for p in range(pages):
    y = H - 60
    if p % 14 == 0:
        part += 1
        c.bookmarkPage(f"p{part}")
        c.addOutlineEntry(f"Часть {part}", f"p{part}", level=0)
        c.setFont("SerifB", 18)
        c.drawString(60, y, f"Часть {part}")
        y -= 40
    c.setFont("Serif", 11)
    while y > 60:
        line = " ".join(random.choice(words) for _ in range(13)).capitalize()
        c.drawString(60, y, line)
        y -= 15
    c.setFont("Serif", 8)
    c.drawString(W / 2, 30, str(p + 1))
    c.showPage()
c.save()
