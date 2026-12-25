package com.flerty.wikiflerty.corpus

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.Deflater
import kotlin.random.Random

class Ttf(val data: ByteArray) {
    private fun u16(at: Int) = (data[at].toInt() and 255 shl 8) or (data[at + 1].toInt() and 255)
    private fun u32(at: Int) = (u16(at) shl 16) or u16(at + 2)
    private val tables = HashMap<String, Int>().apply { repeat(u16(4)) { i -> val p = 12 + i * 16; put(String(data, p, 4, Charsets.US_ASCII), u32(p + 8)) } }
    val em = u16(tables.getValue("head") + 18)
    private val metrics = u16(tables.getValue("hhea") + 34)
    private val hmtx = tables.getValue("hmtx")
    private val sub: Int = run {
        val c = tables.getValue("cmap")
        (0 until u16(c + 2)).map { i -> Triple(u16(c + 4 + i * 8), u16(c + 6 + i * 8), c + u32(c + 8 + i * 8)) }.first { it.first == 3 && it.second == 1 || it.first == 0 && u16(it.third) == 4 }.third
    }
    private val cache = HashMap<Char, Int>()

    fun gid(c: Char): Int = cache.getOrPut(c) {
        val seg = u16(sub + 6) / 2
        val code = c.code
        for (i in 0 until seg) {
            val end = u16(sub + 14 + i * 2)
            if (code > end) continue
            val start = u16(sub + 16 + seg * 2 + i * 2)
            if (code < start) return@getOrPut 0
            val delta = u16(sub + 16 + seg * 4 + i * 2)
            val roAt = sub + 16 + seg * 6 + i * 2
            val ro = u16(roAt)
            if (ro == 0) return@getOrPut (code + delta) and 0xFFFF
            val g = u16(roAt + ro + (code - start) * 2)
            return@getOrPut if (g == 0) 0 else (g + delta) and 0xFFFF
        }
        0
    }

    fun keep(s: String): String = s.filter { it.isWhitespace() || it.code !in 0x200B..0x200F && gid(it) != 0 }

    fun width(g: Int): Int = u16(hmtx + minOf(g, metrics - 1) * 4) * 1000 / em
}

object PdfWriter {
    val langs = setOf("ru", "en", "uk", "be", "de", "fr", "es", "pl", "cs", "tr", "el")

    private class Out(val o: OutputStream) {
        var pos = 0L
        val offs = HashMap<Int, Long>()
        fun raw(b: ByteArray) { o.write(b); pos += b.size }
        fun str(s: String) = raw(s.toByteArray(Charsets.ISO_8859_1))
        fun obj(n: Int, body: String) { offs[n] = pos; str("$n 0 obj\n$body\nendobj\n") }
        fun stream(n: Int, dict: String, data: ByteArray, pack: Boolean) {
            val d = if (pack) deflate(data) else data
            offs[n] = pos
            str("$n 0 obj\n<<$dict/Length ${d.size}${if (pack) "/Filter/FlateDecode" else ""}>>\nstream\n")
            raw(d)
            str("\nendstream\nendobj\n")
        }
    }

    private fun deflate(b: ByteArray): ByteArray {
        val d = Deflater(6)
        d.setInput(b); d.finish()
        val o = ByteArrayOutputStream()
        val buf = ByteArray(65536)
        while (!d.finished()) o.write(buf, 0, d.deflate(buf))
        d.end()
        return o.toByteArray()
    }

    private fun hex(s: String) = "<FEFF" + s.map { "%04X".format(it.code) }.joinToString("") + ">"

    fun write(plan: Plan, file: File, font: Ttf, pageBytes: Int = 0) {
        val r = plan.rnd
        val pack = r.nextInt(4) != 0
        val size = listOf(10.0, 11.0, 12.0)[r.nextInt(3)]
        val pw = listOf(595, 420, 612)[r.nextInt(3)]
        val ph = listOf(842, 595, 792)[r.nextInt(3)]
        val margin = 50
        val lead = size * 1.35
        class Page(val ops: StringBuilder = StringBuilder(), val pics: MutableList<Int> = mutableListOf())
        val pages = ArrayList<Page>()
        var y = 0.0
        val used = java.util.TreeMap<Int, Char>()
        fun newPage() { pages += Page(); y = (ph - margin).toDouble() }
        newPage()
        fun line(t: String, s: Double, x: Double) {
            if (y - s < margin) newPage()
            y -= s * 1.35
            val h = StringBuilder()
            t.forEach { c -> val g = if (c.code in 0x200B..0x200F) 0 else font.gid(c); if (g != 0) { used[g] = c; h.append("%04X".format(g)) } }
            pages.last().ops.append("BT /F1 $s Tf 1 0 0 1 $x ${"%.2f".format(java.util.Locale.US, y)} Tm <$h> Tj ET\n")
        }
        fun para(t: String, s: Double, indent: Double) {
            val max = (pw - 2 * margin) * 1000 / s
            var cur = StringBuilder()
            var w = indent * 1000 / s
            var first = true
            t.split(' ').forEach { word ->
                val ww = word.sumOf { font.width(font.gid(it)) }.toDouble()
                val sp = font.width(font.gid(' '))
                if (cur.isNotEmpty() && w + sp + ww > max) {
                    line(cur.toString(), s, margin + if (first) indent else 0.0)
                    first = false
                    cur = StringBuilder(); w = 0.0
                }
                if (cur.isNotEmpty()) { cur.append(' '); w += sp }
                cur.append(word); w += ww
            }
            if (cur.isNotEmpty()) line(cur.toString(), s, margin + if (first) indent else 0.0)
        }
        val outline = ArrayList<Pair<String, Int>>()
        val gap = r.nextBoolean()
        plan.chapters.forEachIndexed { k, c ->
            if (k > 0 && (r.nextInt(3) != 0)) newPage()
            if (c.title.isNotEmpty()) {
                if (y < margin + 80) newPage()
                y -= 10
                para(c.title, size * 1.6, 0.0)
                y -= 10
                outline += c.title to pages.size - 1
            }
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> { para(p.text, size, 18.0); if (gap) y -= lead * 0.6 }
                    is Piece.Sub -> { y -= 6; para(p.text, size * 1.2, 0.0); y -= 4 }
                    is Piece.Table -> p.rows.forEach { row -> row.forEach { para(it, size, 30.0) } }
                    is Piece.Pic -> { if (y - 130 < margin) newPage(); y -= 120; pages.last().pics += p.index; pages.last().ops.append("q 100 0 0 100 $margin ${"%.2f".format(java.util.Locale.US, y)} cm /I${p.index} Do Q\n") }
                }
            }
        }
        file.outputStream().buffered(1 shl 16).use { os ->
            val o = Out(os)
            o.str("%PDF-1.${listOf(4, 5, 7)[r.nextInt(3)]}\n%\u00e2\u00e3\u00cf\u00d3\n")
            val nPages = pages.size
            val base = 10
            val pageObj = { i: Int -> base + i * 2 }
            val imgBase = base + nPages * 2
            val outBase = imgBase + plan.pics.size
            val hasOut = outline.isNotEmpty() && r.nextInt(3) != 0
            o.obj(1, "<</Type/Catalog/Pages 2 0 R${if (hasOut) "/Outlines 9 0 R" else ""}>>")
            o.obj(2, "<</Type/Pages/Count $nPages/Kids[${(0 until nPages).joinToString(" ") { "${pageObj(it)} 0 R" }}]>>")
            val name = "ABCDEF+LiberationSans"
            o.obj(3, "<</Type/Font/Subtype/Type0/BaseFont/$name/Encoding/Identity-H/DescendantFonts[4 0 R]/ToUnicode 7 0 R>>")
            o.obj(4, "<</Type/Font/Subtype/CIDFontType2/BaseFont/$name/CIDSystemInfo<</Registry(Adobe)/Ordering(Identity)/Supplement 0>>/FontDescriptor 5 0 R/CIDToGIDMap/Identity/DW 600/W[${used.keys.joinToString(" ") { "$it[${font.width(it)}]" }}]>>")
            o.obj(5, "<</Type/FontDescriptor/FontName/$name/Flags 4/FontBBox[-500 -300 1500 1000]/ItalicAngle 0/Ascent 905/Descent -212/CapHeight 700/StemV 80/FontFile2 6 0 R>>")
            o.stream(6, "/Length1 ${font.data.size}", font.data, true)
            o.stream(7, "", ("/CIDInit /ProcSet findresource begin 12 dict begin begincmap /CMapName /T def /CMapType 2 def 1 begincodespacerange <0000> <FFFF> endcodespacerange\n" +
                used.entries.chunked(90).joinToString("") { part -> "${part.size} beginbfchar\n" + part.joinToString("") { "<%04X> <%04X>\n".format(it.key, it.value.code) } + "endbfchar\n" } + "endcmap CMapName currentdict /CMap defineresource pop end end").toByteArray(), pack)
            o.obj(8, "<</Title${hex(plan.title)}${if (plan.authors.isNotEmpty()) "/Author${hex(plan.authors.joinToString(", "))}" else ""}/Producer(Test)>>")
            if (hasOut) o.obj(9, "<</Type/Outlines/First $outBase 0 R/Last ${outBase + outline.size - 1} 0 R/Count ${outline.size}>>") else o.obj(9, "null")
            pages.forEachIndexed { i, p ->
                val pics = p.pics.joinToString("") { "/I$it ${imgBase + it} 0 R" }
                o.obj(pageObj(i), "<</Type/Page/Parent 2 0 R/MediaBox[0 0 $pw $ph]/Resources<</Font<</F1 3 0 R>>/XObject<<$pics>>>>/Contents ${pageObj(i) + 1} 0 R>>")
                val ops = p.ops.toString().toByteArray(Charsets.ISO_8859_1)
                o.stream(pageObj(i) + 1, "", if (pageBytes > 0) ops + "%".toByteArray() + ByteArray(pageBytes) { (32 + r.nextInt(90)).toByte() } + 10 else ops, pack && pageBytes == 0)
            }
            plan.pics.forEachIndexed { k, _ ->
                val side = 40 + r.nextInt(60)
                o.stream(imgBase + k, "/Type/XObject/Subtype/Image/Width $side/Height $side/ColorSpace/DeviceRGB/BitsPerComponent 8", ByteArray(side * side * 3).also { r.nextBytes(it) }, pack)
            }
            if (hasOut) outline.forEachIndexed { k, e ->
                o.obj(outBase + k, "<</Title${hex(e.first)}/Parent 9 0 R${if (k > 0) "/Prev ${outBase + k - 1} 0 R" else ""}${if (k < outline.size - 1) "/Next ${outBase + k + 1} 0 R" else ""}/Dest[${pageObj(e.second)} 0 R/XYZ null null null]>>")
            }
            val n = outBase + if (hasOut) outline.size else 0
            val xref = o.pos
            o.str("xref\n0 $n\n0000000000 65535 f \n")
            for (i in 1 until n) o.str("%010d 00000 n \n".format(o.offs[i] ?: 0))
            o.str("trailer\n<</Size $n/Root 1 0 R/Info 8 0 R>>\nstartxref\n$xref\n%%EOF\n")
        }
    }
}
