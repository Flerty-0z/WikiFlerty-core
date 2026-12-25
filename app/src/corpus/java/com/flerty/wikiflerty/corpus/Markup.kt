package com.flerty.wikiflerty.corpus

import java.io.File
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

fun xml(s: String): String = buildString(s.length + 16) {
    s.forEach { c -> when (c) { '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); else -> append(c) } }
}

class ZipBox(file: File) : AutoCloseable {
    private val zip = ZipOutputStream(file.outputStream().buffered(1 shl 16))

    fun store(name: String, data: ByteArray) {
        zip.putNextEntry(ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = size
            crc = CRC32().apply { update(data) }.value
            time = STAMP
        })
        zip.write(data)
        zip.closeEntry()
    }

    fun put(name: String, data: ByteArray) {
        zip.putNextEntry(ZipEntry(name).apply { time = STAMP })
        zip.write(data)
        zip.closeEntry()
    }

    fun put(name: String, text: String) = put(name, text.toByteArray())

    fun dir(name: String) {
        zip.putNextEntry(ZipEntry(name).apply { time = STAMP })
        zip.closeEntry()
    }

    override fun close() = zip.close()

    private companion object {
        const val STAMP = 315_532_800_000L + 43_200_000L
    }
}

object EpubWriter {
    class Opts(
        val v2: Boolean, val root: String, val textDir: String, val enc: String, val doctype: Int, val entities: Boolean,
        val single: Boolean, val font: Boolean, val coverPage: Boolean, val odd: Boolean, val stored: Boolean, val ext: String,
    )

    fun opts(r: Random, plan: Plan): Opts {
        val v2 = r.nextInt(2) == 0
        val plainEnc = plan.lang in setOf("ru", "en") && "special" !in plan.traits
        return Opts(
            v2 = v2,
            root = listOf("OEBPS/", "", "EPUB/", "content/книга 1/", "OPS/", "item/")[r.nextInt(6)],
            textDir = listOf("", "text/", "xhtml/", "Глава/")[r.nextInt(4)],
            enc = if (plan.simple) "UTF-8" else if (plainEnc && r.nextInt(5) == 0) "windows-1251" else if (r.nextInt(12) == 0) "UTF-16" else if (r.nextInt(9) == 0) "utf8bom" else "UTF-8",
            doctype = if (v2) 1 + r.nextInt(2) else r.nextInt(2) * 3,
            entities = v2 && r.nextInt(3) == 0,
            single = r.nextInt(8) == 0,
            font = r.nextInt(12) == 0,
            coverPage = r.nextInt(2) == 0,
            odd = r.nextInt(6) == 0,
            stored = r.nextInt(6) == 0,
            ext = if (v2) listOf("html", "xhtml", "htm", "xml")[r.nextInt(4)] else "xhtml",
        )
    }

    private fun spans(p: Piece.Para, o: Opts): String = buildString {
        p.spans.forEach { s ->
            val t = xml(s.text).let { if (o.entities) it.replace("—", "&mdash;").replace("«", "&laquo;").replace("»", "&raquo;").replace("…", "&hellip;") else it }
            when (s.style) {
                'b' -> append("<b>").append(t).append("</b>")
                'i' -> append("<em>").append(t).append("</em>")
                'u' -> append("<span style=\"text-decoration:underline\">").append(t).append("</span>")
                's' -> append("<span class=\"sm\">").append(t).append("</span>")
                else -> append(t)
            }
        }
        if (p.note > 0) append("<sup><a ${if (o.v2) "" else "epub:type=\"noteref\" "}href=\"${up(o)}notes.${o.ext}#fn${p.note}\" id=\"r${p.note}\">${p.note}</a></sup>")
    }

    private fun up(o: Opts) = ""

    fun chapterBody(plan: Plan, c: Chapter, k: Int, o: Opts): String = buildString {
        append(if (o.v2) "<div id=\"ch$k\">" else "<section id=\"ch$k\" epub:type=\"chapter\">")
        if (c.title.isNotEmpty()) append("<h${if (k % 5 == 4) 2 else 1}>").append(xml(c.title)).append("</h${if (k % 5 == 4) 2 else 1}>\n")
        c.pieces.forEach { p ->
            when (p) {
                is Piece.Para -> when (p.kind) {
                    'l' -> append("<ul><li>").append(spans(p, o)).append("</li></ul>\n")
                    'q' -> append("<blockquote><p>").append(spans(p, o)).append("</p></blockquote>\n")
                    else -> append("<p>").append(spans(p, o)).append("</p>\n")
                }
                is Piece.Sub -> append("<h3>").append(xml(p.text)).append("</h3>\n")
                is Piece.Table -> {
                    append("<table><tbody>")
                    p.rows.forEach { row -> append("<tr>"); row.forEach { append("<td>").append(xml(it)).append("</td>") }; append("</tr>") }
                    append("</tbody></table>\n")
                }
                is Piece.Pic -> append("<div class=\"img\"><img src=\"${if (o.textDir.isEmpty()) "" else "../"}images/${plan.pics[p.index].name}\" alt=\"\"/></div>\n")
            }
        }
        append(if (o.v2) "</div>" else "</section>")
    }

    fun page(title: String, body: String, o: Opts, lang: String): ByteArray {
        val enc = if (o.enc == "utf8bom") "UTF-8" else o.enc
        val dt = when (o.doctype) {
            1 -> "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.1//EN\" \"http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd\">\n"
            2 -> "<!DOCTYPE html PUBLIC \"-//W3C//DTD XHTML 1.0 Strict//EN\" \"http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd\">\n"
            3 -> "<!DOCTYPE html>\n"
            else -> ""
        }
        val s = "<?xml version=\"1.0\" encoding=\"$enc\"?>\n$dt<html xmlns=\"http://www.w3.org/1999/xhtml\"${if (o.v2) "" else " xmlns:epub=\"http://www.idpf.org/2007/ops\""} xml:lang=\"$lang\">\n<head><title>${xml(title)}</title><link rel=\"stylesheet\" type=\"text/css\" href=\"${if (o.textDir.isEmpty()) "" else "../"}style.css\"/></head>\n<body>\n$body\n</body></html>"
        return when (o.enc) {
            "utf8bom" -> byteArrayOf(-17, -69, -65) + s.toByteArray()
            "UTF-16" -> byteArrayOf(-1, -2) + s.toByteArray(Charsets.UTF_16LE)
            "windows-1251" -> buildString { val e = charset("windows-1251").newEncoder(); s.forEach { c -> if (Lab.fits(e, c)) append(c) else append("&#${c.code};") } }.toByteArray(charset("windows-1251"))
            else -> s.toByteArray()
        }
    }

    fun write(plan: Plan, file: File) {
        val r = plan.rnd
        val o = opts(r, plan)
        val font = if (o.font) ByteArray(2000).also { r.nextBytes(it) } else null
        ZipBox(file).use { z ->
            z.store("mimetype", "application/epub+zip".toByteArray())
            if (o.odd) z.dir("META-INF/")
            val opfPath = o.root + "content.opf"
            z.put("META-INF/container.xml", "<?xml version=\"1.0\"?><container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"$opfPath\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>")
            val put: (String, ByteArray) -> Unit = { n, b -> if (o.stored) z.store(o.root + n, b) else z.put(o.root + n, b) }
            val man = StringBuilder()
            val spine = StringBuilder()
            put("style.css", ("body{margin:1em}.sm{font-variant:small-caps}" + if (font != null) "@font-face{font-family:F;src:url(fonts/f.ttf)}" else "").toByteArray())
            man.append("<item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>")
            if (font != null) {
                put("fonts/f.ttf", font)
                man.append("<item id=\"font\" href=\"fonts/f.ttf\" media-type=\"application/vnd.ms-opentype\"/>")
            }
            plan.pics.forEachIndexed { k, p ->
                put("images/${p.name}", p.bytes)
                man.append("<item id=\"im$k\" href=\"images/${p.name}\" media-type=\"${p.mime}\"/>")
            }
            plan.cover?.let {
                put("images/${it.name}", it.bytes)
                man.append("<item id=\"cover-img\" href=\"images/${it.name}\" media-type=\"${it.mime}\"${if (o.v2) "" else " properties=\"cover-image\""}/>")
                if (o.coverPage) {
                    put("${o.textDir}cover.${o.ext}", page("Cover", "<div><img src=\"${if (o.textDir.isEmpty()) "" else "../"}images/${it.name}\" alt=\"\"/></div>", o, plan.lang))
                    man.append("<item id=\"coverpg\" href=\"${o.textDir}cover.${o.ext}\" media-type=\"application/xhtml+xml\"/>")
                    spine.append("<itemref idref=\"coverpg\"/>")
                }
            }
            val hrefs = ArrayList<String>()
            if (o.single) {
                put("${o.textDir}book.${o.ext}", page(plan.title, plan.chapters.mapIndexed { k, c -> chapterBody(plan, c, k, o) }.joinToString("\n"), o, plan.lang))
                man.append("<item id=\"book\" href=\"${o.textDir}book.${o.ext}\" media-type=\"application/xhtml+xml\"/>")
                spine.append("<itemref idref=\"book\"/>")
                plan.chapters.indices.forEach { hrefs += "${o.textDir}book.${o.ext}#ch$it" }
            } else plan.chapters.forEachIndexed { k, c ->
                val n = "${o.textDir}ch${k + 1}.${o.ext}"
                put(n, page(c.title.ifEmpty { plan.title }, chapterBody(plan, c, k, o), o, plan.lang))
                man.append("<item id=\"c$k\" href=\"$n\" media-type=\"application/xhtml+xml\"/>")
                spine.append("<itemref idref=\"c$k\"/>")
                hrefs += n
            }
            if (plan.notes.isNotEmpty()) {
                put("${o.textDir}notes.${o.ext}", page("Notes", plan.notes.mapIndexed { k, n -> "<div class=\"note\" id=\"fn${k + 1}\"><p>${xml(n)}</p></div>" }.joinToString("\n"), o, plan.lang))
                man.append("<item id=\"notes\" href=\"${o.textDir}notes.${o.ext}\" media-type=\"application/xhtml+xml\"/>")
                spine.append("<itemref idref=\"notes\" linear=\"${if (r.nextBoolean()) "no" else "yes"}\"/>")
            }
            val entries = plan.chapters.mapIndexedNotNull { k, c -> c.title.takeIf { it.isNotEmpty() }?.let { it to hrefs[k] } }.ifEmpty { listOf(plan.title to hrefs.first()) }
            if (o.v2 || r.nextBoolean()) {
                put("toc.ncx", ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><ncx xmlns=\"http://www.daisy.org/z3986/2005/ncx/\" version=\"2005-1\"><head/><docTitle><text>${xml(plan.title)}</text></docTitle><navMap>" +
                    entries.mapIndexed { k, e -> "<navPoint id=\"n$k\" playOrder=\"${k + 1}\"><navLabel><text>${xml(e.first)}</text></navLabel><content src=\"${e.second}\"/></navPoint>" }.joinToString("") + "</navMap></ncx>").toByteArray())
                man.append("<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>")
            }
            val ncx = man.contains("id=\"ncx\"")
            if (!o.v2) {
                put("nav.xhtml", ("<?xml version=\"1.0\" encoding=\"UTF-8\"?><html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"><head><title>TOC</title></head><body><nav epub:type=\"toc\"><ol>" +
                    entries.joinToString("") { "<li><a href=\"${it.second}\">${xml(it.first)}</a></li>" } + "</ol></nav></body></html>").toByteArray())
                man.append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
            }
            val meta = StringBuilder()
            meta.append("<dc:identifier id=\"uid\">urn:test:${plan.seed}</dc:identifier><dc:title>${xml(plan.title)}</dc:title><dc:language>${plan.lang}</dc:language>")
            plan.authors.forEach { meta.append(if (o.v2) "<dc:creator opf:role=\"aut\">${xml(it)}</dc:creator>" else "<dc:creator>${xml(it)}</dc:creator>") }
            plan.about?.let { meta.append("<dc:description>${xml(it)}</dc:description>") }
            if (plan.cover != null) meta.append("<meta name=\"cover\" content=\"cover-img\"/>")
            plan.series?.let {
                if (o.v2) meta.append("<meta name=\"calibre:series\" content=\"${xml(it)}\"/><meta name=\"calibre:series_index\" content=\"${plan.seriesNo}\"/>")
                else meta.append("<meta property=\"belongs-to-collection\" id=\"s\">${xml(it)}</meta><meta refines=\"#s\" property=\"collection-type\">series</meta><meta refines=\"#s\" property=\"group-position\">${plan.seriesNo}</meta>")
            }
            if (!o.v2) meta.append("<meta property=\"dcterms:modified\">2024-01-01T00:00:00Z</meta>")
            z.put(opfPath, "<?xml version=\"1.0\" encoding=\"UTF-8\"?><package xmlns=\"http://www.idpf.org/2007/opf\" version=\"${if (o.v2) "2.0" else "3.0"}\" unique-identifier=\"uid\"><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:opf=\"http://www.idpf.org/2007/opf\">$meta</metadata><manifest>$man</manifest><spine${if (ncx) " toc=\"ncx\"" else ""}>$spine</spine></package>")
        }
    }
}

object Fb2Writer {
    private fun spans(p: Piece.Para): String = buildString {
        p.spans.forEach { s ->
            val t = xml(s.text)
            when (s.style) {
                'b' -> append("<strong>$t</strong>")
                'i' -> append("<emphasis>$t</emphasis>")
                'u' -> append("<style name=\"u\">$t</style>")
                's' -> append("<strikethrough>$t</strikethrough>")
                else -> append(t)
            }
        }
        if (p.note > 0) append("<a l:href=\"#n_${p.note}\" type=\"note\">[${p.note}]</a>")
    }

    private fun section(names: List<String>, c: Chapter): String = buildString {
        append("<section>")
        if (c.title.isNotEmpty()) append("<title><p>${xml(c.title)}</p></title>\n")
        c.pieces.forEach { p ->
            when (p) {
                is Piece.Para -> when (p.kind) {
                    'q' -> append("<cite><p>${spans(p)}</p></cite>\n")
                    else -> append("<p>${spans(p)}</p>\n")
                }
                is Piece.Sub -> append("<subtitle>${xml(p.text)}</subtitle>\n")
                is Piece.Table -> append(p.rows.joinToString("", "<table>", "</table>\n") { r -> r.joinToString("", "<tr>", "</tr>") { "<td>${xml(it)}</td>" } })
                is Piece.Pic -> append("<image l:href=\"#${names[p.index]}\"/>\n")
            }
        }
        append("</section>\n")
    }

    fun text(plan: Plan, encName: String, names: List<String> = plan.pics.map { it.name }): String {
        val r = plan.rnd
        val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"$encName\"?>\n<FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\" xmlns:l=\"http://www.w3.org/1999/xlink\">\n")
        sb.append("<description><title-info><genre>prose_contemporary</genre>")
        plan.authors.forEach { a ->
            val parts = a.split(' ')
            sb.append("<author><first-name>${xml(parts.first())}</first-name>${if (parts.size > 1) "<last-name>${xml(parts.drop(1).joinToString(" "))}</last-name>" else ""}</author>")
        }
        sb.append("<book-title>${xml(plan.title)}</book-title>")
        plan.about?.let { sb.append("<annotation><p>${xml(it)}</p></annotation>") }
        if (plan.cover != null) sb.append("<coverpage><image l:href=\"#cover.png\"/></coverpage>")
        sb.append("<lang>${plan.lang}</lang>")
        plan.series?.let { sb.append("<sequence name=\"${xml(it)}\" number=\"${plan.seriesNo}\"/>") }
        sb.append("</title-info></description>\n<body>")
        if (r.nextInt(2) == 0) sb.append("<title><p>${xml(plan.title)}</p></title>\n")
        val nest = r.nextInt(5) == 0 && plan.chapters.size > 6 && plan.chapters.all { it.title.isNotEmpty() }
        if (nest) plan.chapters.chunked(5).forEachIndexed { k, part ->
            sb.append("<section><title><p>Part ${k + 1}</p></title>")
            part.forEach { sb.append(section(names, it)) }
            sb.append("</section>\n")
        } else plan.chapters.forEach { sb.append(section(names, it)) }
        sb.append("</body>\n")
        if (plan.notes.isNotEmpty()) {
            sb.append("<body name=\"notes\"><title><p>Примечания</p></title>")
            plan.notes.forEachIndexed { k, n -> sb.append("<section id=\"n_${k + 1}\"><title><p>${k + 1}</p></title><p>${xml(n)}</p></section>\n") }
            sb.append("</body>\n")
        }
        val enc = if (r.nextBoolean()) Base64.getMimeEncoder() else Base64.getEncoder()
        (plan.pics + listOfNotNull(plan.cover)).forEach { sb.append("<binary id=\"${it.name}\" content-type=\"${it.mime}\">").append(enc.encodeToString(it.bytes)).append("</binary>\n") }
        sb.append("</FictionBook>")
        return sb.toString()
    }

    fun bytes(plan: Plan): ByteArray {
        val r = Random(plan.seed + 5)
        val single = plan.lang in setOf("ru", "en") && r.nextInt(3) == 0
        if (plan.simple) return text(plan, "UTF-8").toByteArray()
        return when {
            single -> buildString { val e = charset("windows-1251").newEncoder(); text(plan, "windows-1251").let { t ->
                var i = 0
                while (i < t.length) {
                    val cp = t.codePointAt(i)
                    if (cp < 0x10000 && Lab.fits(e, cp.toChar())) append(cp.toChar()) else append("&#$cp;")
                    i += Character.charCount(cp)
                }
            } }.toByteArray(charset("windows-1251"))
            r.nextInt(14) == 0 -> byteArrayOf(-1, -2) + text(plan, "UTF-16").toByteArray(Charsets.UTF_16LE)
            r.nextInt(6) == 0 -> byteArrayOf(-17, -69, -65) + text(plan, "utf-8").toByteArray()
            else -> text(plan, "UTF-8").toByteArray()
        }
    }

    fun write(plan: Plan, file: File) = file.writeBytes(bytes(plan))

    fun stream(plan: Plan, file: File) = file.outputStream().buffered(1 shl 16).use { o ->
        val bare = Plan(plan.title, plan.authors, plan.lang, plan.chapters, plan.notes, emptyList(), null, plan.series, plan.seriesNo, plan.about, plan.traits, plan.seed)
        o.write(text(bare, "UTF-8", plan.pics.map { it.name }).removeSuffix("</FictionBook>").toByteArray())
        plan.pics.forEach { p -> o.write("<binary id=\"${p.name}\" content-type=\"${p.mime}\">".toByteArray()); o.write(Base64.getEncoder().encode(p.bytes)); o.write("</binary>\n".toByteArray()) }
        o.write("</FictionBook>".toByteArray())
    }

    fun writeZip(plan: Plan, file: File) = ZipBox(file).use { z ->
        val name = listOf("book.fb2", "Книга ${plan.seed}.fb2", "dir/book.FB2")[plan.seed.mod(3)]
        z.put(name, bytes(plan))
        if (plan.seed.mod(5) == 0) z.put("read.nfo", "info ${plan.seed}")
    }
}

object TextWriters {
    private fun flat(plan: Plan): List<String> {
        val out = ArrayList<String>()
        plan.chapters.forEach { c ->
            if (c.title.isNotEmpty()) out += c.title
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> out += p.text
                    is Piece.Sub -> out += p.text
                    is Piece.Table -> p.rows.forEach { r -> out += r.joinToString("\t") }
                    is Piece.Pic -> Unit
                }
            }
        }
        return out
    }

    fun txt(plan: Plan, file: File) {
        val r = plan.rnd
        val lines = flat(plan)
        val nl = if (r.nextBoolean()) "\r\n" else if (r.nextInt(12) == 0) "\r" else "\n"
        val mode = r.nextInt(3)
        val body = when (mode) {
            0 -> lines.joinToString(nl) { "    $it" }
            1 -> lines.joinToString(nl + nl)
            else -> lines.joinToString(nl + nl) { p ->
                val sb = StringBuilder()
                var col = 0
                p.split(' ').forEach { w ->
                    if (col > 0 && col + w.length > 70) { sb.append(nl); col = 0 } else if (col > 0) { sb.append(' '); col++ }
                    sb.append(w)
                    col += w.length
                }
                sb.toString()
            }
        }
        val cyr = plan.lang in setOf("ru", "uk", "be") && "special" !in plan.traits
        val latin = mapOf("de" to 1252, "fr" to 1252, "es" to 1252, "pl" to 1250, "cs" to 1250, "tr" to 1254, "el" to 1253, "he" to 1255, "ar" to 1256)
        val bytes = when {
            cyr && r.nextInt(3) == 0 -> body.replace("…", "...").toByteArray(charset("windows-1251"))
            plan.lang == "ru" && "special" !in plan.traits && r.nextInt(5) == 0 -> body.replace("…", "...").toByteArray(charset("KOI8-R"))
            plan.lang == "ru" && "special" !in plan.traits && r.nextInt(5) == 0 -> body.replace("…", "...").toByteArray(charset("IBM866"))
            r.nextInt(8) == 0 -> byteArrayOf(-1, -2) + body.toByteArray(Charsets.UTF_16LE)
            r.nextInt(12) == 0 -> byteArrayOf(-2, -1) + body.toByteArray(Charsets.UTF_16BE)
            r.nextInt(20) == 0 -> body.toByteArray(Charsets.UTF_16LE)
            r.nextInt(4) == 0 -> byteArrayOf(-17, -69, -65) + body.toByteArray()
            else -> body.toByteArray()
        }
        file.writeBytes(bytes)
    }

    private fun mdEsc(s: String) = s.replace(Regex("([\\\\`*_\\[\\]<>#&])"), "\\\\$1")

    fun md(plan: Plan, file: File) {
        val r = plan.rnd
        val sb = StringBuilder()
        val front = r.nextBoolean()
        if (front) sb.append("---\ntitle: ${plan.title}\n${if (plan.authors.isNotEmpty()) "author: " + plan.authors.joinToString(", ") + "\n" else ""}lang: ${plan.lang}\n---\n\n")
        plan.chapters.forEach { c ->
            if (c.title.isNotEmpty()) sb.append(if (r.nextInt(6) == 0) mdEsc(c.title) + "\n" + "=".repeat(12) + "\n\n" else "## " + mdEsc(c.title) + "\n\n")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        val t = p.spans.joinToString("") { s ->
                            val e = mdEsc(s.text)
                            when (s.style) { 'b' -> "**$e**"; 'i' -> "*$e*"; else -> e }
                        }
                        when (p.kind) { 'l' -> sb.append("- "); 'q' -> sb.append("> ") }
                        sb.append(t).append("\n\n")
                    }
                    is Piece.Sub -> sb.append("### ").append(mdEsc(p.text)).append("\n\n")
                    is Piece.Table -> {
                        p.rows.forEachIndexed { y, row ->
                            sb.append("| ").append(row.joinToString(" | ") { mdEsc(it) }).append(" |\n")
                            if (y == 0) sb.append("|").append("---|".repeat(row.size)).append("\n")
                        }
                        sb.append("\n")
                    }
                    is Piece.Pic -> plan.pics[p.index].let { sb.append("![](data:${it.mime};base64,${Base64.getEncoder().encodeToString(it.bytes)})\n\n") }
                }
            }
        }
        file.writeText(sb.toString())
    }

    fun htmlText(plan: Plan, charsetName: String, src: (Int) -> String): String {
        val r = plan.rnd
        val lax = r.nextInt(3) == 0
        val sb = StringBuilder()
        sb.append(if (r.nextInt(3) == 0) "<!DOCTYPE html PUBLIC \"-//W3C//DTD HTML 4.01//EN\">\n" else "<!DOCTYPE html>\n")
        sb.append("<html lang=\"${plan.lang}\"><head><meta http-equiv=\"Content-Type\" content=\"text/html; charset=$charsetName\"><title>${xml(plan.title)}</title>")
        if (plan.authors.isNotEmpty()) sb.append("<meta name=\"author\" content=\"${xml(plan.authors.joinToString(", "))}\">")
        sb.append("<style>p{text-indent:1em} .b{font-weight:bold}</style><script>var a='<p>no</p>';</script></head>\n<body>\n<!-- comment <p>no</p> -->\n")
        val h = if (r.nextBoolean()) "h1" else "h2"
        plan.chapters.forEachIndexed { k, c ->
            if (c.title.isNotEmpty()) sb.append("<$h id=\"c$k\">${xml(c.title)}</$h>\n")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        val t = p.spans.joinToString("") { s ->
                            val e = xml(s.text).replace("\u00a0", "&nbsp;")
                            when (s.style) { 'b' -> "<b>$e</b>"; 'i' -> "<i>$e</i>"; 'u' -> "<u>$e</u>"; 's' -> "<span class=b>$e</span>"; else -> e }
                        } + if (p.note > 0) "<sup><a href=\"#fn${p.note}\">${p.note}</a></sup>" else ""
                        when (p.kind) {
                            'l' -> sb.append("<ul><li>$t${if (lax) "" else "</li>"}</ul>\n")
                            'q' -> sb.append("<blockquote>$t</blockquote>\n")
                            else -> sb.append("<p>$t${if (lax) "" else "</p>"}\n")
                        }
                    }
                    is Piece.Sub -> sb.append("<h3>${xml(p.text)}</h3>\n")
                    is Piece.Table -> sb.append(p.rows.joinToString("\n", "<table>", "</table>\n") { row -> row.joinToString("", "<tr>", "</tr>") { "<td>${xml(it)}</td>" } })
                    is Piece.Pic -> sb.append("<p><img src=\"${src(p.index)}\"></p>\n")
                }
            }
        }
        plan.notes.forEachIndexed { k, n -> sb.append("<p id=\"fn${k + 1}\">${xml(n)}</p>\n") }
        sb.append("</body></html>")
        return sb.toString()
    }

    fun encodeRef(s: String, cs: String): ByteArray {
        val c = charset(if (cs == "Shift_JIS") "windows-31j" else cs)
        val e = c.newEncoder()
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (cp < 0x10000 && (cp < 128 || e.canEncode(cp.toChar()) && String(cp.toChar().toString().toByteArray(c), c)[0] == cp.toChar())) sb.append(cp.toChar()) else sb.append("&#$cp;")
            i += Character.charCount(cp)
        }
        return sb.toString().toByteArray(c)
    }

    private fun pick(plan: Plan): String {
        val r = Random(plan.seed + 3)
        if (plan.simple || r.nextInt(3) != 0) return "utf-8"
        return when (plan.lang) {
            "ru", "uk", "be" -> if (r.nextInt(3) == 0) "koi8-r" else "windows-1251"
            "de", "fr", "es" -> "iso-8859-1"
            "pl", "cs" -> "windows-1250"
            "ja" -> "Shift_JIS"
            "zh" -> "GB2312"
            "ko" -> "EUC-KR"
            else -> "utf-8"
        }
    }

    fun html(plan: Plan, file: File) {
        val cs = pick(plan)
        val t = htmlText(plan, cs) { k -> plan.pics[k].let { "data:${it.mime};base64,${Base64.getEncoder().encodeToString(it.bytes)}" } }
        file.writeBytes(if (cs == "utf-8") t.toByteArray() else encodeRef(t, cs))
    }

    fun mht(plan: Plan, file: File) {
        val r = Random(plan.seed + 9)
        val cs = pick(plan)
        val cid = r.nextBoolean()
        val base = if (r.nextBoolean()) "file:///C:/doc.htm" else "http://example.com/books/${plan.seed}/index.html"
        val t = htmlText(plan, cs) { k -> if (cid) "cid:img$k@x" else "doc.files/${plan.pics[k].name}" }
        val body = if (cs == "utf-8") t.toByteArray() else encodeRef(t, cs)
        val b = "----=_Part_${plan.seed}"
        val out = java.io.ByteArrayOutputStream(body.size * 2)
        fun w(s: String) = out.write(s.toByteArray(Charsets.ISO_8859_1))
        w("From: <Saved by Test>\r\nSubject: book\r\nMIME-Version: 1.0\r\nContent-Type: multipart/related;\r\n\ttype=\"text/html\";\r\n\tboundary=\"$b\"\r\n\r\nThis is a multi-part message.\r\n\r\n")
        val mode = r.nextInt(3)
        w("--$b\r\nContent-Type: text/html;\r\n\tcharset=\"$cs\"\r\nContent-Transfer-Encoding: ${listOf("quoted-printable", "base64", "8bit")[mode]}\r\nContent-Location: $base\r\n\r\n")
        when (mode) {
            0 -> qp(body, out)
            1 -> out.write(Base64.getMimeEncoder().encode(body))
            else -> out.write(body)
        }
        w("\r\n")
        plan.pics.forEachIndexed { k, p ->
            w("--$b\r\nContent-Type: ${p.mime}\r\nContent-Transfer-Encoding: base64\r\n" + (if (cid) "Content-ID: <img$k@x>" else "Content-Location: ${base.substringBeforeLast('/')}/doc.files/${p.name}") + "\r\n\r\n")
            out.write(Base64.getMimeEncoder().encode(p.bytes))
            w("\r\n")
        }
        w("--$b--\r\n")
        file.writeBytes(out.toByteArray())
    }

    private fun qp(src: ByteArray, out: java.io.ByteArrayOutputStream) {
        var col = 0
        src.forEach { x ->
            val v = x.toInt() and 0xFF
            if (v == 10) { out.write(13); out.write(10); col = 0; return@forEach }
            if (v == 13) return@forEach
            val plain = v in 33..126 && v != 61 || v == 32 && col < 60
            if (col + (if (plain) 1 else 3) > 74) { out.write("=\r\n".toByteArray()); col = 0 }
            if (plain) { out.write(v); col++ } else { out.write("=%02X".format(v).toByteArray()); col += 3 }
        }
    }
}
