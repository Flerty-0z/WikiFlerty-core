import html
import os
import re
import sys
import zipfile

BOOKS = [
    ("night", "Ночь перед Рождеством", "Николай Гоголь", "Кузнец Вакула летит в Петербург за черевичками для Оксаны, а чёрт крадёт месяц с неба."),
    ("belyklyk", "Белый Клык", "Джек Лондон", ""),
    ("captain", "Капитанская дочка", "Александр Пушкин", ""),
    ("zov", "Зов предков", "Джек Лондон", ""),
    ("princess", "Маленькая принцесса", "Фрэнсис Бёрнетт", ""),
    ("anna", "Анна Каренина", "Лев Толстой", ""),
    ("holmes", "Приключения Шерлока Холмса", "Артур Конан Дойл", ""),
    ("pride", "Гордость и предубеждение", "Джейн Остин", ""),
    ("ostrov", "Остров сокровищ", "Роберт Льюис Стивенсон", ""),
    ("onegin", "Евгений Онегин", "Александр Пушкин", ""),
    ("dracula", "Дракула", "Брэм Стокер", ""),
    ("pereval", "Грозовой перевал", "Эмили Бронте", ""),
    ("dorian", "Портрет Дориана Грея", "Оскар Уайльд", ""),
    ("prestup", "Преступление и наказание", "Фёдор Достоевский", ""),
    ("moby", "Моби Дик", "Герман Мелвилл", ""),
    ("dushi", "Мёртвые души", "Николай Гоголь", ""),
    ("vishnya", "Вишнёвый сад", "Антон Чехов", ""),
]


def paragraphs(z, name):
    page = z.read(f"OEBPS/{name}.xhtml").decode("utf-8")
    found = [html.unescape(re.sub("<[^>]+>", "", p)) for p in re.findall("<p>(.*?)</p>", page, re.S)]
    return [re.sub(r"\s*--\s*", " — ", p).strip().replace("Пугачев", "Пугачёв") for p in found]


def epub(path, title, author, note, chaps, jpg, uid):
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr(zipfile.ZipInfo("mimetype"), "application/epub+zip", compress_type=zipfile.ZIP_STORED)
        z.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>')
        items, spine, nav = [], [], []
        for i, (name, paras) in enumerate(chaps):
            items.append(f'<item id="c{i}" href="c{i}.xhtml" media-type="application/xhtml+xml"/>')
            spine.append(f'<itemref idref="c{i}"/>')
            nav.append(f'<li><a href="c{i}.xhtml">{html.escape(name)}</a></li>')
            body = "".join(f"<p>{html.escape(p, quote=False)}</p>" for p in paras)
            z.writestr(f"OEBPS/c{i}.xhtml", f'<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xml:lang="ru"><head><title>{html.escape(name)}</title></head><body><h2>{html.escape(name)}</h2>{body}</body></html>')
        z.write(jpg, "OEBPS/cover.jpg")
        z.writestr("OEBPS/nav.xhtml", f'<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>{title}</title></head><body><nav epub:type="toc"><ol>{"".join(nav)}</ol></nav></body></html>')
        about = f"<dc:description>{html.escape(note)}</dc:description>" if note else ""
        z.writestr("OEBPS/content.opf", f'<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:wf-winter:{uid}</dc:identifier><dc:title>{title}</dc:title><dc:creator>{author}</dc:creator><dc:language>ru</dc:language>{about}<meta name="cover" content="cover"/><meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata><manifest><item id="cover" href="cover.jpg" media-type="image/jpeg" properties="cover-image"/><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>{"".join(items)}</manifest><spine>{"".join(spine)}</spine></package>')


def main():
    source, covers, out, files = sys.argv[1:5]
    os.makedirs(out, exist_ok=True)
    os.makedirs(files, exist_ok=True)
    with zipfile.ZipFile(source) as z:
        ninth = paragraphs(z, "c9")
        parts = [("Глава IX. Разлука", ninth[26:]), ("Глава XII. Сирота", paragraphs(z, "c12")), ("Глава II. Вожатый", paragraphs(z, "c2"))]
        for i, (key, title, author, note) in enumerate(BOOKS):
            chaps = parts if key == "captain" else [(f"Глава {n + 1}", c[1][n:]) for n, c in enumerate(parts)]
            epub(os.path.join(out, f"{i + 1:02d}.epub"), title, author, note, chaps, os.path.join(covers, key + ".jpg"), i)
    for name in ("back_photo.jpg", "night_spine.jpg"):
        with open(os.path.join(covers, name), "rb") as a, open(os.path.join(files, name), "wb") as b:
            b.write(a.read())
    sound = covers.rstrip("/") + "audio"
    for name in os.listdir(sound) if os.path.isdir(sound) else []:
        with open(os.path.join(sound, name), "rb") as a, open(os.path.join(files, "audio_" + name), "wb") as b:
            b.write(a.read())


main()
