import os, re, sys, zipfile, html

src, out = sys.argv[1], sys.argv[2]
z = zipfile.ZipFile(src)
names = [n for n in z.namelist() if re.search(r"\.x?html?$", n) and "nav" not in n.lower()]
paras = []
for n in sorted(names):
    t = z.read(n).decode("utf-8", "ignore")
    paras += re.findall(r"<p[^>]*>.*?</p>", t, re.S)
paras = [p for p in paras if len(re.sub(r"<[^>]+>", "", p)) > 40]
body, size = [], 0
while size < 2_100_000 and paras:
    for p in paras:
        body.append(p)
        size += len(p)
        if size >= 2_100_000:
            break
doc = '<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xml:lang="ru"><head><title>Глава 1</title></head><body><div class="body">' + "<h1>Глава 1</h1>" + "".join(body) + "</div></body></html>"
with zipfile.ZipFile(out, "w") as w:
    w.writestr("mimetype", "application/epub+zip", compress_type=zipfile.ZIP_STORED)
    w.writestr("META-INF/container.xml", '<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>', compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/chapter-1.xhtml", doc, compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/nav.xhtml", '<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>toc</title></head><body><nav epub:type="toc"><ol><li><a href="chapter-1.xhtml">Глава 1</a></li></ol></nav></body></html>', compress_type=zipfile.ZIP_DEFLATED)
    w.writestr("OPS/content.opf", '<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">urn:wf-demo:onechapter</dc:identifier><dc:title>Одна большая глава</dc:title><dc:creator>Студия</dc:creator><dc:language>ru</dc:language><meta property="dcterms:modified">2026-01-01T00:00:00Z</meta></metadata><manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="c1" href="chapter-1.xhtml" media-type="application/xhtml+xml"/></manifest><spine><itemref idref="c1"/></spine></package>', compress_type=zipfile.ZIP_DEFLATED)
print("onechapter", size, len(body))
