import re, sys, zipfile

src, out = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(src)
names = [n for n in z.namelist() if re.search(r"\.x?html?$", n) and "nav" not in n.lower()]
paras = []
for n in sorted(names):
    t = z.read(n).decode("utf-8", "ignore")
    paras += re.findall(r"<p[^>]*>(.*?)</p>", t, re.S)
paras = [p for p in paras if len(re.sub(r"<[^>]+>", "", p)) > 40][:150]
body, notes = [], []
for i, p in enumerate(paras):
    if i % 2 == 1:
        k = len(notes) + 1
        cut = p.find(". ")
        cut = cut + 1 if cut > 0 else len(p)
        p = p[:cut] + '<a id="r%d" href="notes.xhtml#n%d" epub:type="noteref"><sup>%d</sup></a>' % (k, k, k) + p[cut:]
        notes.append('<aside epub:type="footnote" id="n%d"><p><a href="chapter-1.xhtml#r%d">%d</a> Примечание %d: это пояснение к тексту выше, его нужно показать прямо под абзацем.</p></aside>' % (k, k, k, k))
    body.append("<p>" + p + "</p>")
head = '<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="ru"><head><title>%s</title></head><body>'
doc = head % "Глава 1" + "<h1>Глава 1</h1>" + "".join(body) + "</body></html>"
nd = head % "Примечания" + "<h1>Примечания</h1>" + "".join(notes) + "</body></html>"
with zipfile.ZipFile(out, "w") as w:
    w.writestr("mimetype", "application/epub+zip", compress_type=zipfile.ZIP_STORED)
    w.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>', compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/chapter-1.xhtml", doc, compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/notes.xhtml", nd, compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/nav.xhtml", '<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>toc</title></head><body><nav epub:type="toc"><ol><li><a href="chapter-1.xhtml">Глава 1</a></li><li><a href="notes.xhtml">Примечания</a></li></ol></nav></body></html>', compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/content.opf", '<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:wf-demo:notes</dc:identifier><dc:title>Сноски под абзацем</dc:title><dc:creator>Студия</dc:creator><dc:language>ru</dc:language><meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata><manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="c1" href="chapter-1.xhtml" media-type="application/xhtml+xml"/><item id="n" href="notes.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/><itemref idref="n" linear="no"/></spine></package>', compress_type=zipfile.ZIP_DEFLATED)
print("notes", len(body), len(notes))
