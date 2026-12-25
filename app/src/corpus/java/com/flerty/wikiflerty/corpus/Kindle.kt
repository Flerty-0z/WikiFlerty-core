package com.flerty.wikiflerty.corpus

import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.random.Random

private class Bin {
    val out = ByteArrayOutputStream()
    val size get() = out.size()
    fun u8(v: Int) = apply { out.write(v) }
    fun u16(v: Int) = apply { out.write(v ushr 8); out.write(v) }
    fun u32(v: Int) = apply { u16(v ushr 16); u16(v) }
    fun raw(b: ByteArray) = apply { out.write(b) }
    fun str(s: String) = raw(s.toByteArray(Charsets.ISO_8859_1))
    fun zeros(n: Int) = apply { repeat(n) { out.write(0) } }
    fun bytes(): ByteArray = out.toByteArray()
}

private fun put32(b: ByteArray, at: Int, v: Int) {
    b[at] = (v ushr 24).toByte(); b[at + 1] = (v ushr 16).toByte(); b[at + 2] = (v ushr 8).toByte(); b[at + 3] = v.toByte()
}

private fun put16(b: ByteArray, at: Int, v: Int) {
    b[at] = (v ushr 8).toByte(); b[at + 1] = v.toByte()
}

private fun vint(v: Int): ByteArray {
    val parts = ArrayList<Int>()
    var x = v
    do { parts += x and 0x7F; x = x ushr 7 } while (x > 0)
    return ByteArray(parts.size) { i -> val p = parts[parts.size - 1 - i]; (if (i == parts.size - 1) p or 0x80 else p).toByte() }
}

private class Strings {
    val recs = ArrayList<Bin>().apply { add(Bin()) }
    fun add(s: String): Int {
        var b = s.toByteArray()
        while (b.size > 480) b = s.take(s.length / 2).toByteArray()
        if (recs.last().size + b.size + 4 > 0xF000) recs += Bin()
        val at = (recs.size - 1) * 0x10000 + recs.last().size
        recs.last().raw(vint(b.size)).raw(b)
        return at
    }
}

private object Indx {
    class E(val ident: String, val control: Int, val values: List<Int>)

    fun build(tags: List<IntArray>, entries: List<E>, strings: Strings?): List<ByteArray> {
        val data = ArrayList<ByteArray>()
        val geometry = ArrayList<Pair<String, Int>>()
        var at = 0
        while (at < entries.size) {
            val body = Bin()
            val offs = ArrayList<Int>()
            var last = ""
            while (at < entries.size && body.size < 0xD000) {
                val e = entries[at++]
                offs += 192 + body.size
                body.u8(e.ident.length).str(e.ident).u8(e.control)
                e.values.forEach { body.raw(vint(it)) }
                last = e.ident
            }
            while (body.size % 4 != 0) body.u8(0)
            val idxt = 192 + body.size
            val h = ByteArray(192)
            "INDX".forEachIndexed { i, c -> h[i] = c.code.toByte() }
            put32(h, 4, 192); put32(h, 12, 1); put32(h, 20, idxt); put32(h, 24, offs.size); put32(h, 28, -1); put32(h, 32, -1)
            val r = Bin().raw(h).raw(body.bytes()).str("IDXT")
            offs.forEach { r.u16(it) }
            while (r.size % 4 != 0) r.u8(0)
            data += r.bytes()
            geometry += last to offs.size
        }
        val tagx = Bin().str("TAGX").u32(12 + (tags.size + 1) * 4).u32(1)
        tags.forEach { t -> t.forEach { tagx.u8(it) } }
        tagx.u8(0).u8(0).u8(0).u8(1)
        val body = Bin()
        val offs = ArrayList<Int>()
        geometry.forEach { (id, n) ->
            offs += 192 + tagx.size + body.size
            body.u8(id.length).str(id).u16(n)
        }
        while (body.size % 4 != 0) body.u8(0)
        val h = ByteArray(192)
        "INDX".forEachIndexed { i, c -> h[i] = c.code.toByte() }
        put32(h, 4, 192); put32(h, 16, 2); put32(h, 20, 192 + tagx.size + body.size); put32(h, 24, data.size); put32(h, 28, 65001); put32(h, 32, -1)
        put32(h, 36, entries.size); put32(h, 52, strings?.recs?.size ?: 0); put32(h, 180, 192)
        val p = Bin().raw(h).raw(tagx.bytes()).raw(body.bytes()).str("IDXT")
        offs.forEach { p.u16(it) }
        while (p.size % 4 != 0) p.u8(0)
        return listOf(p.bytes()) + data + strings?.recs?.map { it.bytes() }.orEmpty()
    }
}

object MobiWriter {
    fun palmdoc(src: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(src.size)
        val heads = HashMap<Int, Int>()
        val prev = IntArray(src.size) { -1 }
        fun key(i: Int) = (src[i].toInt() and 255 shl 16) or (src[i + 1].toInt() and 255 shl 8) or (src[i + 2].toInt() and 255)
        fun note(i: Int) { if (i + 2 < src.size) { val k = key(i); prev[i] = heads[k] ?: -1; heads[k] = i } }
        var i = 0
        while (i < src.size) {
            if (i + 2 < src.size) {
                var best = 0
                var bestAt = -1
                var c = heads[key(i)] ?: -1
                var tries = 0
                while (c >= 0 && i - c <= 2047 && tries++ < 12) {
                    var n = 0
                    while (n < 10 && i + n < src.size && src[c + n] == src[i + n]) n++
                    if (n > best) { best = n; bestAt = c }
                    if (n == 10) break
                    c = prev[c]
                }
                if (best >= 3) {
                    val m = 0x8000 or ((i - bestAt) shl 3) or (best - 3)
                    out.write(m ushr 8); out.write(m)
                    repeat(best) { note(i + it) }
                    i += best
                    continue
                }
            }
            val b = src[i].toInt() and 255
            if (b == 32 && i + 1 < src.size && (src[i + 1].toInt() and 255) in 0x40..0x7F) {
                out.write((src[i + 1].toInt() and 255) xor 0x80)
                note(i); note(i + 1)
                i += 2
                continue
            }
            if (b == 0 || b in 9..0x7F) { out.write(b); note(i); i++ } else {
                var n = 0
                while (n < 8 && i + n < src.size) { val x = src[i + n].toInt() and 255; if (x == 0 || x in 9..0x7F) break; n++ }
                out.write(n)
                repeat(n) { out.write(src[i + it].toInt()); note(i + it) }
                i += n
            }
        }
        return out.toByteArray()
    }

    private fun huff(): List<ByteArray> {
        val h = Bin().str("HUFF").u32(24).u32(24).u32(24 + 1024).u32(24).u32(24 + 1024)
        repeat(256) { h.u32((255 shl 8) or 0x80 or 8) }
        for (len in 1..32) if (len == 8) h.u32(0).u32(255) else if (len < 8) h.u32((1 shl len)).u32((1 shl len) - 1) else h.u32(0).u32(0)
        val c = Bin().str("CDIC").u32(16).u32(256).u32(8)
        repeat(256) { c.u16(512 + it * 3) }
        repeat(256) { c.u16(0x8001).u8(255 - it) }
        return listOf(h.bytes(), c.bytes())
    }

    private fun records(raw: ByteArray, comp: Int, flags: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var at = 0
        while (at < raw.size) {
            val end = minOf(raw.size, at + 4096)
            val part = raw.copyOfRange(at, end)
            val b = Bin().raw(when (comp) { 1 -> part; 2 -> palmdoc(part); else -> part })
            if (flags and 1 != 0) {
                var over = 0
                while (end + over < raw.size && over < 3 && (raw[end + over].toInt() and 0xC0) == 0x80) over++
                b.raw(raw.copyOfRange(end, end + over)).u8(over)
            }
            if (flags and 2 != 0) b.u8(0x7F).u8(0x7E).u8(0x83)
            out += b.bytes()
            at = end
        }
        return out
    }

    private fun exth(items: List<Pair<Int, ByteArray>>): ByteArray {
        val body = Bin()
        items.forEach { (t, v) -> body.u32(t).u32(v.size + 8).raw(v) }
        val len = 12 + body.size
        val pad = (4 - len % 4) % 4
        return Bin().str("EXTH").u32(len).u32(items.size).raw(body.bytes()).zeros(pad).bytes()
    }

    private fun meta(plan: Plan, cover: Int?): List<Pair<Int, ByteArray>> {
        val l = ArrayList<Pair<Int, ByteArray>>()
        plan.authors.forEach { l += 100 to it.toByteArray() }
        plan.about?.let { l += 103 to it.toByteArray() }
        l += 503 to plan.title.toByteArray()
        l += 524 to plan.lang.toByteArray()
        if (cover != null) l += 201 to Bin().u32(cover).bytes()
        return l
    }

    private fun head(plan: Plan, comp: Int, textLen: Int, textRecs: Int, version: Int, headerLen: Int, exth: ByteArray): ByteArray {
        val name = plan.title.toByteArray()
        val h = ByteArray(16 + headerLen)
        put16(h, 0, comp); put32(h, 4, textLen); put16(h, 8, textRecs); put16(h, 10, 4096)
        "MOBI".forEachIndexed { i, c -> h[16 + i] = c.code.toByte() }
        put32(h, 20, headerLen); put32(h, 24, 2); put32(h, 28, 65001); put32(h, 32, plan.seed); put32(h, 36, version)
        for (i in 40 until 80 step 4) put32(h, i, -1)
        put32(h, 80, textRecs + 1)
        put32(h, 84, h.size + exth.size); put32(h, 88, name.size); put32(h, 92, 9); put32(h, 104, version); put32(h, 108, -1)
        put32(h, 128, 0x50)
        for (i in intArrayOf(164, 168, 172)) put32(h, i, -1)
        put32(h, 0xF4, -1)
        return Bin().raw(h).raw(exth).raw(name).zeros(2 + (4 - (name.size + 2) % 4) % 4).bytes()
    }

    private fun save(plan: Plan, recs: List<ByteArray>, file: File) {
        val b = Bin()
        b.str("Book_${plan.seed}".take(31).padEnd(32, '\u0000')).u16(0).u16(0).u32(0x5F000000).u32(0x5F000000).u32(0).u32(0).u32(0).u32(0).str("BOOKMOBI").u32(recs.size * 2 + 1).u32(0).u16(recs.size)
        var off = 78 + recs.size * 8 + 2
        recs.forEachIndexed { i, r -> b.u32(off).u32(i * 2); off += r.size }
        b.zeros(2)
        file.outputStream().buffered().use { o -> o.write(b.bytes()); recs.forEach { o.write(it) } }
    }

    private fun html(p: Piece.Para, note: String): String = buildString {
        p.spans.forEach { s ->
            val t = xml(s.text)
            when (s.style) { 'b' -> append("<b>$t</b>"); 'i' -> append("<i>$t</i>"); 'u' -> append("<u>$t</u>"); 's' -> append("<font size=\"2\">$t</font>"); else -> append(t) }
        }
        append(note)
    }

    fun mobi(plan: Plan, file: File) {
        val r = plan.rnd
        val body = ByteArrayOutputStream()
        val patches = ArrayList<Pair<Int, String>>()
        val marks = HashMap<String, Int>()
        fun w(s: String) = body.write(s.toByteArray())
        fun ref(id: String) { patches += body.size() to id; w("0000000000") }
        val ncx = r.nextInt(3) != 0
        val inlineToc = !ncx || r.nextInt(4) == 0
        w("<html><head><guide>")
        if (inlineToc) { w("<reference type=\"toc\" title=\"TOC\" filepos="); ref("toc"); w(" />") }
        w("</guide></head><body>")
        val lens = ArrayList<Int>()
        plan.chapters.forEachIndexed { k, c ->
            if (k > 0) w("<mbp:pagebreak/>")
            marks["ch$k"] = body.size()
            if (c.title.isNotEmpty()) w("<h2>${xml(c.title)}</h2>")
            c.pieces.forEach { p ->
                when (p) {
                    is Piece.Para -> {
                        w(if (p.kind == 'q') "<blockquote width=\"0\">" else if (p.kind == 'l') "<ul><li>" else "<p height=\"0pt\" width=\"1em\" align=\"justify\">")
                        w(html(p, ""))
                        if (p.note > 0) { w("<sup><a filepos="); ref("n${p.note}"); w(">${p.note}</a></sup>") }
                        w(if (p.kind == 'q') "</blockquote>" else if (p.kind == 'l') "</li></ul>" else "</p>")
                    }
                    is Piece.Sub -> w("<h4>${xml(p.text)}</h4>")
                    is Piece.Table -> w(p.rows.joinToString("", "<table>", "</table>") { row -> row.joinToString("", "<tr>", "</tr>") { "<td>${xml(it)}</td>" } })
                    is Piece.Pic -> w("<p><img recindex=\"%05d\" align=\"baseline\"/></p>".format(p.index + 1))
                }
            }
            lens += body.size() - marks.getValue("ch$k")
        }
        if (plan.notes.isNotEmpty()) {
            w("<mbp:pagebreak/>")
            plan.notes.forEachIndexed { k, n -> marks["n${k + 1}"] = body.size(); w("<p>${xml(n)}</p>") }
        }
        if (inlineToc) {
            w("<mbp:pagebreak/>")
            marks["toc"] = body.size()
            plan.chapters.forEachIndexed { k, c -> w("<p><a filepos="); ref("ch$k"); w(">${xml(c.title.ifEmpty { "Start" })}</a></p>") }
        }
        w("</body></html>")
        val raw = body.toByteArray()
        patches.forEach { (at, id) -> "%010d".format(marks.getValue(id)).forEachIndexed { i, c -> raw[at + i] = c.code.toByte() } }
        val comp = when (r.nextInt(8)) { 0 -> 1; 1 -> 17480; else -> 2 }
        val flags = if (r.nextInt(3) == 0) 0 else if (r.nextInt(2) == 0) 1 else 3
        val text = records(raw, comp, flags)
        val recs = ArrayList<ByteArray>()
        recs += ByteArray(0)
        recs += text
        var hAt = 0
        if (comp == 17480) { hAt = recs.size; recs += huff() }
        var nAt = -1
        if (ncx) {
            val st = Strings()
            val list = plan.chapters.mapIndexed { k, c -> Indx.E("%03X".format(k), 0x0F, listOf(marks.getValue("ch$k"), lens[k], st.add(c.title.ifEmpty { plan.title }), 0)) }
            nAt = recs.size
            recs += Indx.build(listOf(intArrayOf(1, 1, 1, 0), intArrayOf(2, 1, 2, 0), intArrayOf(3, 1, 4, 0), intArrayOf(4, 1, 8, 0)), list, st)
        }
        val firstImage = recs.size
        plan.pics.forEach { recs += it.bytes }
        plan.cover?.let { recs += it.bytes }
        recs += byteArrayOf(-23, -114, 13, 10)
        val h = head(plan, comp, raw.size, text.size, 6, 232, exth(meta(plan, plan.cover?.let { plan.pics.size })))
        if (plan.pics.isNotEmpty() || plan.cover != null) put32(h, 108, firstImage)
        if (hAt > 0) { put32(h, 112, hAt); put32(h, 116, 2) }
        put16(h, 0xF2, flags)
        put32(h, 0xF4, nAt)
        recs[0] = h
        save(plan, recs, file)
    }

    fun azw3(plan: Plan, file: File) {
        val r = plan.rnd
        val flow = ByteArrayOutputStream()
        class Chunk(val insert: Int, val file: Int, val seq: Int, val start: Int, val length: Int)
        val chunks = ArrayList<Chunk>()
        class Skel(val count: Int, val start: Int, val length: Int)
        val skels = ArrayList<Skel>()
        val chapterChunk = ArrayList<Int>()
        class Fix(val at: Int, val id: String)
        val fixes = ArrayList<Fix>()
        val marks = HashMap<String, Pair<Int, Int>>()
        val limit = 3000 + r.nextInt(6000)
        fun page(blocks: List<Pair<String, ByteArray>>, title: String) {
            val start = flow.size()
            val headHtml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE html>\n<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>${xml(title)}</title><link href=\"kindle:flow:0001?mime=text/css\" rel=\"stylesheet\" type=\"text/css\"/></head><body aid=\"0\">".toByteArray()
            val tail = "</body></html>".toByteArray()
            flow.write(headHtml); flow.write(tail)
            val parts = ArrayList<ArrayList<Pair<String, ByteArray>>>()
            var size = 0
            blocks.forEach { b ->
                if (parts.isEmpty() || size > limit) { parts += ArrayList<Pair<String, ByteArray>>(); size = 0 }
                parts.last() += b
                size += b.second.size
            }
            var inserted = 0
            parts.forEachIndexed { s, part ->
                val cs = flow.size()
                part.forEach { (id, bytes) ->
                    if (id.isNotEmpty()) marks[id] = chunks.size to flow.size() - cs
                    flow.write(bytes)
                }
                val len = flow.size() - cs
                chunks += Chunk(start + headHtml.size + inserted, skels.size, s, inserted, len)
                inserted += len
            }
            skels += Skel(parts.size, start, headHtml.size + tail.size)
        }
        fun link(id: String) = "kindle:pos:fid:@@@@:off:%-10s".format(id).replace(' ', '~')
        plan.chapters.forEachIndexed { k, c ->
            val blocks = ArrayList<Pair<String, ByteArray>>()
            if (c.title.isNotEmpty()) blocks += "ch$k" to "<h1 id=\"ch$k\">${xml(c.title)}</h1>".toByteArray()
            c.pieces.forEachIndexed { q, p ->
                val id = if (q == 0 && c.title.isEmpty()) "ch$k" else ""
                val s = when (p) {
                    is Piece.Para -> {
                        val t = p.spans.joinToString("") { s -> val e = xml(s.text); when (s.style) { 'b' -> "<b>$e</b>"; 'i' -> "<i>$e</i>"; 'u' -> "<u>$e</u>"; 's' -> "<span class=\"sm\">$e</span>"; else -> e } } +
                            if (p.note > 0) "<sup><a href=\"${link("n${p.note}")}\">${p.note}</a></sup>" else ""
                        when (p.kind) { 'l' -> "<ul><li>$t</li></ul>"; 'q' -> "<blockquote><p>$t</p></blockquote>"; else -> "<p class=\"t\">$t</p>" }
                    }
                    is Piece.Sub -> "<h3>${xml(p.text)}</h3>"
                    is Piece.Table -> p.rows.joinToString("", "<table>", "</table>") { row -> row.joinToString("", "<tr>", "</tr>") { "<td>${xml(it)}</td>" } }
                    is Piece.Pic -> "<div><img src=\"kindle:embed:${(p.index + 1).toString(32).uppercase().padStart(4, '0')}?mime=${plan.pics[p.index].mime}\" alt=\"\"/></div>"
                }
                blocks += id to s.toByteArray()
            }
            if (blocks.isEmpty()) blocks += "ch$k" to "<p>.</p>".toByteArray()
            page(blocks, c.title.ifEmpty { plan.title })
        }
        if (plan.notes.isNotEmpty()) page(plan.notes.mapIndexed { k, n -> "n${k + 1}" to "<p id=\"n${k + 1}\">${xml(n)}</p>".toByteArray() }, "Notes")
        val text0 = String(flow.toByteArray(), Charsets.ISO_8859_1)
        val fixed = Regex("fid:@@@@:off:([a-z0-9]+)~*").replace(text0) { m ->
            val (c, o) = marks.getValue(m.groupValues[1])
            "fid:${c.toString(32).uppercase().padStart(4, '0')}:off:${o.toString(32).uppercase().padStart(10, '0')}"
        }
        val flow0 = fixed.toByteArray(Charsets.ISO_8859_1)
        check(flow0.size == flow.size())
        val css = ".sm{font-variant:small-caps}.t{text-indent:1em}".toByteArray()
        val raw = flow0 + css
        val comp = when (r.nextInt(8)) { 0 -> 1; 1 -> 17480; else -> 2 }
        val flags = if (r.nextInt(3) == 0) 0 else 1
        val text = records(raw, comp, flags)
        val recs = ArrayList<ByteArray>()
        recs += ByteArray(0)
        recs += text
        var hAt = 0
        if (comp == 17480) { hAt = recs.size; recs += huff() }
        val st = Strings()
        val ncx = plan.chapters.mapIndexed { k, c ->
            val (cn, off) = marks.getValue("ch$k")
            Indx.E("%03X".format(k), 0x8F, listOf(chunks[cn].insert + off, 100, st.add(c.title.ifEmpty { plan.title }), 0, cn, off))
        }
        val nAt = recs.size
        recs += Indx.build(listOf(intArrayOf(1, 1, 1, 0), intArrayOf(2, 1, 2, 0), intArrayOf(3, 1, 4, 0), intArrayOf(4, 1, 8, 0), intArrayOf(21, 1, 16, 0), intArrayOf(22, 1, 32, 0), intArrayOf(23, 1, 64, 0), intArrayOf(6, 2, 128, 0)), ncx, st)
        val cs = Strings()
        val sel = cs.add("P-//*[@aid='0']")
        val fAt = recs.size
        recs += Indx.build(listOf(intArrayOf(2, 1, 1, 0), intArrayOf(3, 1, 2, 0), intArrayOf(4, 1, 4, 0), intArrayOf(6, 2, 8, 0)), chunks.map { Indx.E("%010d".format(it.insert), 0x0F, listOf(sel, it.file, it.seq, it.start, it.length)) }, cs)
        val sAt = recs.size
        recs += Indx.build(listOf(intArrayOf(1, 1, 3, 0), intArrayOf(6, 2, 12, 0)), skels.mapIndexed { k, s -> Indx.E("SKEL%010d".format(k), 0x0A, listOf(s.count, s.count, s.start, s.length, s.start, s.length)) }, null)
        val dAt = recs.size
        recs += Bin().str("FDST").u32(12).u32(2).u32(0).u32(flow0.size).u32(flow0.size).u32(raw.size).bytes()
        val firstImage = recs.size
        plan.pics.forEach { recs += it.bytes }
        plan.cover?.let { recs += it.bytes }
        recs += byteArrayOf(-23, -114, 13, 10)
        val h = head(plan, comp, raw.size, text.size, 8, 264, exth(meta(plan, plan.cover?.let { plan.pics.size })))
        if (plan.pics.isNotEmpty() || plan.cover != null) put32(h, 108, firstImage)
        if (hAt > 0) { put32(h, 112, hAt); put32(h, 116, 2) }
        put32(h, 0xC0, dAt); put32(h, 0xC4, 2)
        put16(h, 0xF2, flags)
        put32(h, 0xF4, nAt); put32(h, 0xF8, fAt); put32(h, 0xFC, sAt); put32(h, 0x100, -1); put32(h, 0x104, -1)
        recs[0] = h
        save(plan, recs, file)
    }
}
