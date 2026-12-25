package com.flerty.wikiflerty.corpus

import java.io.File
import kotlin.random.Random

object DocxWriter {
    private const val NS = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" xmlns:wp=\"http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing\" xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\" xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\""

    private fun run(t: String, pr: String = "") = "<w:r>${if (pr.isEmpty()) "" else "<w:rPr>$pr</w:rPr>"}<w:t xml:space=\"preserve\">${xml(t)}</w:t></w:r>"

    fun write(plan: Plan, file: File) {
        val r = plan.rnd
        val outline = r.nextInt(3) == 0
        val ruStyles = r.nextInt(4) == 0
        val ins = r.nextInt(5) == 0
        val sdt = r.nextInt(6) == 0
        val body = StringBuilder()
        val rels = StringBuilder()
        plan.chapters.forEachIndexed { k, c ->
            if (c.title.isNotEmpty()) body.append("<w:p><w:pPr>${if (outline) "<w:outlineLvl w:val=\"0\"/>" else "<w:pStyle w:val=\"${if (ruStyles) "1" else "Heading1"}\"/>"}</w:pPr><w:bookmarkStart w:id=\"$k\" w:name=\"ch$k\"/>${run(c.title)}<w:bookmarkEnd w:id=\"$k\"/></w:p>")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        val runs = p.spans.joinToString("") { s ->
                            val x = run(s.text, when (s.style) { 'b' -> "<w:b/>"; 'i' -> "<w:i/>"; 'u' -> "<w:u w:val=\"single\"/>"; 's' -> "<w:smallCaps/>"; else -> "" })
                            if (ins && s.style != ' ') "<w:ins w:id=\"9\" w:author=\"a\">$x</w:ins>" else x
                        } + if (p.note > 0) "<w:r><w:rPr><w:vertAlign w:val=\"superscript\"/></w:rPr><w:footnoteReference w:id=\"${p.note + 1}\"/></w:r>" else ""
                        val pr = when (p.kind) { 'l' -> "<w:pPr><w:numPr><w:ilvl w:val=\"0\"/><w:numId w:val=\"1\"/></w:numPr></w:pPr>"; 'q' -> "<w:pPr><w:jc w:val=\"right\"/></w:pPr>"; else -> "<w:pPr><w:jc w:val=\"both\"/><w:ind w:firstLine=\"709\"/></w:pPr>" }
                        val pp = "<w:p>$pr$runs</w:p>"
                        body.append(if (sdt && r.nextInt(5) == 0) "<w:sdt><w:sdtContent>$pp</w:sdtContent></w:sdt>" else pp)
                    }
                    is Piece.Sub -> body.append("<w:p><w:pPr><w:pStyle w:val=\"${if (ruStyles) "2" else "Heading2"}\"/></w:pPr>${run(p.text)}</w:p>")
                    is Piece.Table -> body.append("<w:tbl><w:tblPr/>").append(p.rows.joinToString("") { row -> row.joinToString("", "<w:tr>", "</w:tr>") { "<w:tc><w:p>${run(it)}</w:p></w:tc>" } }).append("</w:tbl>")
                    is Piece.Pic -> body.append("<w:p><w:r><w:drawing><wp:inline><a:graphic><a:graphicData uri=\"x\"><pic:pic><pic:blipFill><a:blip r:embed=\"rIm${p.index}\"/></pic:blipFill></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>")
                }
            }
        }
        plan.pics.forEachIndexed { k, p -> rels.append("<Relationship Id=\"rIm$k\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"${if (k % 3 == 2) "/word/media/" else "media/"}${p.name}\"/>") }
        val names = if (ruStyles) "<w:style w:type=\"paragraph\" w:styleId=\"1\"><w:name w:val=\"heading 1\"/></w:style><w:style w:type=\"paragraph\" w:styleId=\"2\"><w:name w:val=\"heading 2\"/></w:style>"
        else "<w:style w:type=\"paragraph\" w:styleId=\"Heading1\"><w:name w:val=\"heading 1\"/><w:pPr><w:outlineLvl w:val=\"0\"/></w:pPr></w:style><w:style w:type=\"paragraph\" w:styleId=\"Heading2\"><w:name w:val=\"heading 2\"/><w:pPr><w:outlineLvl w:val=\"1\"/></w:pPr></w:style>"
        ZipBox(file).use { z ->
            val h = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
            z.put("[Content_Types].xml", h + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Default Extension=\"png\" ContentType=\"image/png\"/><Default Extension=\"gif\" ContentType=\"image/gif\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/><Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/><Override PartName=\"/word/footnotes.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml\"/><Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/></Types>")
            z.put("_rels/.rels", h + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"r1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/><Relationship Id=\"r2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/></Relationships>")
            z.put("docProps/core.xml", h + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:title>${xml(plan.title)}</dc:title>${if (plan.authors.isNotEmpty()) "<dc:creator>${xml(plan.authors.joinToString(", "))}</dc:creator>" else ""}</cp:coreProperties>")
            z.put("word/document.xml", "$h<w:document $NS><w:body>$body<w:sectPr/></w:body></w:document>")
            z.put("word/styles.xml", "$h<w:styles $NS>$names</w:styles>")
            z.put("word/footnotes.xml", "$h<w:footnotes $NS><w:footnote w:type=\"separator\" w:id=\"0\"><w:p/></w:footnote><w:footnote w:type=\"continuationSeparator\" w:id=\"1\"><w:p/></w:footnote>" + plan.notes.mapIndexed { k, n -> "<w:footnote w:id=\"${k + 2}\"><w:p><w:r><w:footnoteRef/></w:r>${run(" $n")}</w:p></w:footnote>" }.joinToString("") + "</w:footnotes>")
            z.put("word/_rels/document.xml.rels", "$h<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"s1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/><Relationship Id=\"f1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes\" Target=\"footnotes.xml\"/>$rels</Relationships>")
            plan.pics.forEach { z.put("word/media/${it.name}", it.bytes) }
        }
    }
}

object OdtWriter {
    private const val NS = "xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\" xmlns:text=\"urn:oasis:names:tc:opendocument:xmlns:text:1.0\" xmlns:style=\"urn:oasis:names:tc:opendocument:xmlns:style:1.0\" xmlns:fo=\"urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0\" xmlns:table=\"urn:oasis:names:tc:opendocument:xmlns:table:1.0\" xmlns:draw=\"urn:oasis:names:tc:opendocument:xmlns:drawing:1.0\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:meta=\"urn:oasis:names:tc:opendocument:xmlns:meta:1.0\""

    fun write(plan: Plan, file: File) {
        val body = StringBuilder()
        val spaces = plan.rnd.nextInt(4) == 0
        plan.chapters.forEach { c ->
            if (c.title.isNotEmpty()) body.append("<text:h text:style-name=\"H1\" text:outline-level=\"1\">${xml(c.title)}</text:h>")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        val t = p.spans.joinToString("") { s ->
                            val e = xml(s.text).let { if (spaces) it.replace("? ", "?<text:s/>") else it }
                            when (s.style) { 'b' -> "<text:span text:style-name=\"B\">$e</text:span>"; 'i' -> "<text:span text:style-name=\"I\">$e</text:span>"; 'u' -> "<text:span text:style-name=\"U\">$e</text:span>"; 's' -> "<text:span text:style-name=\"S\">$e</text:span>"; else -> e }
                        } + if (p.note > 0) "<text:note text:id=\"f${p.note}\" text:note-class=\"footnote\"><text:note-citation>${p.note}</text:note-citation><text:note-body><text:p>${xml(plan.notes[p.note - 1])}</text:p></text:note-body></text:note>" else ""
                        body.append(if (p.kind == 'l') "<text:list><text:list-item><text:p>$t</text:p></text:list-item></text:list>" else "<text:p text:style-name=\"${if (p.kind == 'q') "Q" else "P"}\">$t</text:p>")
                    }
                    is Piece.Sub -> body.append("<text:h text:outline-level=\"2\">${xml(p.text)}</text:h>")
                    is Piece.Table -> body.append("<table:table>").append(p.rows.joinToString("") { row -> row.joinToString("", "<table:table-row>", "</table:table-row>") { "<table:table-cell><text:p>${xml(it)}</text:p></table:table-cell>" } }).append("</table:table>")
                    is Piece.Pic -> body.append("<text:p><draw:frame><draw:image xlink:href=\"Pictures/${plan.pics[p.index].name}\"/></draw:frame></text:p>")
                }
            }
        }
        val h = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
        ZipBox(file).use { z ->
            z.store("mimetype", "application/vnd.oasis.opendocument.text".toByteArray())
            z.put("META-INF/manifest.xml", h + "<manifest:manifest xmlns:manifest=\"urn:oasis:names:tc:opendocument:xmlns:manifest:1.0\"><manifest:file-entry manifest:full-path=\"/\" manifest:media-type=\"application/vnd.oasis.opendocument.text\"/><manifest:file-entry manifest:full-path=\"content.xml\" manifest:media-type=\"text/xml\"/></manifest:manifest>")
            z.put("content.xml", "$h<office:document-content $NS office:version=\"1.2\"><office:automatic-styles><style:style style:name=\"P\" style:family=\"paragraph\"/><style:style style:name=\"Q\" style:family=\"paragraph\"><style:paragraph-properties fo:text-align=\"end\"/></style:style><style:style style:name=\"B\" style:family=\"text\"><style:text-properties fo:font-weight=\"bold\"/></style:style><style:style style:name=\"I\" style:family=\"text\"><style:text-properties fo:font-style=\"italic\"/></style:style><style:style style:name=\"U\" style:family=\"text\"><style:text-properties style:text-underline-style=\"solid\"/></style:style><style:style style:name=\"S\" style:family=\"text\"/></office:automatic-styles><office:body><office:text>$body</office:text></office:body></office:document-content>")
            z.put("meta.xml", "$h<office:document-meta $NS><office:meta><dc:title>${xml(plan.title)}</dc:title>${if (plan.authors.isNotEmpty()) "<dc:creator>${xml(plan.authors.joinToString(", "))}</dc:creator>" else ""}</office:meta></office:document-meta>")
            plan.pics.forEach { z.put("Pictures/${it.name}", it.bytes) }
        }
    }
}

object RtfWriter {
    private fun esc(s: String, cp1251: Boolean): String = buildString {
        val e = if (cp1251) charset("windows-1251").newEncoder() else null
        s.forEach { c ->
            when {
                c == '\\' || c == '{' || c == '}' -> append('\\').append(c)
                c.code in 32..126 -> append(c)
                e != null && Lab.fits(e, c) -> append("\\'%02x".format(c.toString().toByteArray(charset("windows-1251"))[0].toInt() and 0xFF))
                else -> append("\\u").append(c.code.toShort().toInt()).append('?')
            }
        }
    }

    fun write(plan: Plan, file: File) {
        val r = plan.rnd
        val cyr = plan.lang in setOf("ru", "uk", "be") && r.nextBoolean()
        val sb = StringBuilder("{\\rtf1\\ansi\\ansicpg${if (cyr) 1251 else 1252}\\deff0\\uc1{\\fonttbl{\\f0\\froman\\fcharset${if (cyr) 204 else 0} Times New Roman;}{\\f1\\fswiss Arial;}}{\\colortbl;\\red0\\green0\\blue0;}{\\stylesheet{\\s0 Normal;}{\\s1\\outlinelevel0 heading 1;}{\\s2\\outlinelevel1 heading 2;}}\n")
        sb.append("{\\info{\\title ${esc(plan.title, cyr)}}")
        if (plan.authors.isNotEmpty()) sb.append("{\\author ${esc(plan.authors.joinToString(", "), cyr)}}")
        sb.append("}\n{\\*\\generator Test;}\\viewkind4\n")
        val nl = if (r.nextBoolean()) "\r\n" else "\n"
        plan.chapters.forEach { c ->
            if (c.title.isNotEmpty()) sb.append("\\pard\\s1\\qc\\b ${esc(c.title, cyr)}\\b0\\par$nl")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        sb.append("\\pard\\plain\\f0\\fs24${if (p.kind == 'q') "\\qr" else "\\qj"} ")
                        if (p.kind == 'l') sb.append("{\\pntext\\f1\\'B7\\tab}")
                        p.spans.forEach { s ->
                            val t = esc(s.text, cyr)
                            when (s.style) { 'b' -> sb.append("{\\b $t}"); 'i' -> sb.append("\\i $t\\i0 "); 'u' -> sb.append("{\\ul $t}"); 's' -> sb.append("{\\scaps $t}"); else -> sb.append(t) }
                        }
                        if (p.note > 0) sb.append("{\\super\\chftn}{\\footnote\\pard\\plain {\\super\\chftn} ${esc(plan.notes[p.note - 1], cyr)}}")
                        sb.append("\\par$nl")
                    }
                    is Piece.Sub -> sb.append("\\pard\\s2\\b ${esc(p.text, cyr)}\\b0\\par$nl")
                    is Piece.Table -> p.rows.forEach { row -> sb.append("\\trowd").append(row.indices.joinToString("") { "\\cellx${(it + 1) * 2000}" }).append("\\pard\\intbl ").append(row.joinToString("") { esc(it, cyr) + "\\cell " }).append("\\row$nl") }
                    is Piece.Pic -> plan.pics[p.index].takeIf { it.mime == "image/png" }?.let { im ->
                        sb.append("\\pard{\\pict\\pngblip\\picw100\\pich100 ")
                        im.bytes.forEachIndexed { k, b -> if (k % 64 == 0) sb.append(nl); sb.append(HEX[b.toInt() shr 4 and 15]).append(HEX[b.toInt() and 15]) }
                        sb.append("}\\par$nl")
                    }
                }
            }
        }
        sb.append("}")
        file.writeBytes(sb.toString().toByteArray(Charsets.ISO_8859_1))
    }

    private const val HEX = "0123456789abcdef"
}
