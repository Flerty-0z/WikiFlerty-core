package com.flerty.wikiflerty.corpus

import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

class Sample(val id: String, val fmt: Fmt, val file: File, val plan: Plan?, val traits: String, val expect: Expect)

enum class Expect { Opens, KeepsText, Graceful }

object Lab {
    fun fits(e: java.nio.charset.CharsetEncoder, c: Char): Boolean = c.code < 128 || e.canEncode(c) && !c.isSurrogate() && String(c.toString().toByteArray(e.charset()), e.charset()) == c.toString()

    const val VALID = 500
    const val BROKEN = 100

    fun seed(fmt: Fmt, i: Int) = fmt.ordinal * 1_000_003 + i * 9973 + 41

    fun shape(i: Int): Shape = when (i % 50) {
        47 -> if (i % 100 < 50) Shapes.heavy[0] else Shapes.heavy[1]
        48 -> Shapes.heavy[2]
        49 -> Shapes.heavy[3]
        else -> Shapes.all[i % Shapes.all.size]
    }

    fun plan(fmt: Fmt, i: Int): Plan = when (fmt) {
        Fmt.Cbz, Fmt.Cbr -> when (i % 50) {
            49 -> ComicWriter.plan(i, seed(fmt, i), 900..1400, 900)
            48 -> ComicWriter.plan(i, seed(fmt, i), 20..60, 400_000)
            0 -> ComicWriter.plan(i, seed(fmt, i), 2..2, 3_000)
            else -> ComicWriter.plan(i, seed(fmt, i), 2..90, listOf(2_000, 12_000, 60_000)[i % 3])
        }
        Fmt.Pdf -> {
            var s = seed(fmt, i)
            val sh = if (i % 50 >= 47 && i % 50 != 48) Shapes.all[3] else if (shape(i).name == "many") Shapes.all[4] else shape(i)
            var p = Planner.make(fmt, i, sh, s)
            while (p.lang !in PdfWriter.langs) { s += 77_777; p = Planner.make(fmt, i, sh, s) }
            p
        }
        else -> Planner.make(fmt, i, shape(i), seed(fmt, i))
    }

    fun write(fmt: Fmt, plan: Plan, file: File, font: Ttf?) = when (fmt) {
        Fmt.Epub -> EpubWriter.write(plan, file)
        Fmt.Fb2 -> Fb2Writer.write(plan, file)
        Fmt.Fb2Zip -> Fb2Writer.writeZip(plan, file)
        Fmt.Txt -> TextWriters.txt(plan, file)
        Fmt.Html -> TextWriters.html(plan, file)
        Fmt.Mht -> TextWriters.mht(plan, file)
        Fmt.Md -> TextWriters.md(plan, file)
        Fmt.Docx -> DocxWriter.write(plan, file)
        Fmt.Odt -> OdtWriter.write(plan, file)
        Fmt.Rtf -> RtfWriter.write(plan, file)
        Fmt.Mobi -> MobiWriter.mobi(plan, file)
        Fmt.Azw3 -> MobiWriter.azw3(plan, file)
        Fmt.Cbz -> ComicWriter.cbz(plan, file)
        Fmt.Cbr -> ComicWriter.cbr(plan, file)
        Fmt.Pdf -> PdfWriter.write(plan, file, font!!)
    }

    fun valid(fmt: Fmt, i: Int, dir: File, font: Ttf?): Sample {
        val plan = plan(fmt, i)
        val id = "${fmt.name.lowercase()}-v%03d".format(i)
        val file = File(dir, "$id.${fmt.ext}")
        write(fmt, plan, file, font)
        return Sample(id, fmt, file, plan, plan.traits.joinToString(","), Expect.Opens)
    }

    val ladder = listOf(3, 8, 18, 38, 75, 150, 350, 700, 1100)

    fun big(fmt: Fmt, step: Int, dir: File, font: Ttf?): Sample? {
        val mb = ladder[step]
        val sd = seed(fmt, 9000 + step)
        val textual = fmt in setOf(Fmt.Txt)
        val limit = when (fmt) { Fmt.Epub, Fmt.Cbz, Fmt.Cbr, Fmt.Pdf -> 1100; Fmt.Rtf, Fmt.Md, Fmt.Html, Fmt.Txt, Fmt.Mht, Fmt.Fb2Zip -> 75; else -> 350 }
        if (mb > limit) return null
        val bytes = mb * 1024L * 1024L
        val inflate = when (fmt) { Fmt.Fb2, Fmt.Html, Fmt.Mht, Fmt.Md -> 0.72; Fmt.Rtf -> 0.49; else -> 0.97 }
        val nPics = (mb / 2).coerceIn(4, 260)
        val plan = when {
            fmt == Fmt.Cbz || fmt == Fmt.Cbr -> ComicWriter.plan(step, sd, nPics..nPics, (bytes / nPics).toInt())
            textual -> Planner.make(fmt, 0, Shape("big", (mb * 3)..(mb * 3), 300..300, 95..100), sd)
            fmt == Fmt.Pdf -> { var q = sd; var p = Planner.make(fmt, 0, Shape("big", 6..6, 20..20, 20..60), q); while (p.lang !in PdfWriter.langs) { q += 77_777; p = Planner.make(fmt, 0, Shape("big", 6..6, 20..20, 20..60), q) }; p }
            else -> Planner.make(fmt, 0, Shape("big", 10..10, 20..20, 20..60, pics = nPics..nPics, picBytes = (bytes * inflate / nPics).toInt()), sd)
        }
        val id = "${fmt.name.lowercase()}-big$mb"
        val file = File(dir, "$id.${fmt.ext}")
        if (fmt == Fmt.Pdf) PdfWriter.write(plan, file, font!!, (bytes / 40).toInt()) else if (fmt == Fmt.Fb2) Fb2Writer.stream(plan, file) else write(fmt, plan, file, font)
        return Sample(id, fmt, file, plan, "big", Expect.Opens)
    }

    fun broken(fmt: Fmt, i: Int, dir: File, font: Ttf?): Sample {
        val r = Random(seed(fmt, i) + 500_009)
        val base = when (fmt) {
            Fmt.Cbz, Fmt.Cbr -> ComicWriter.plan(i, seed(fmt, 5000 + i), 3..12, 4_000)
            else -> { var s = seed(fmt, 5000 + i); var p = Planner.make(fmt, i, Shapes.all[if (i % 2 == 0) 2 else 8], s); while (fmt == Fmt.Pdf && p.lang !in PdfWriter.langs) { s += 77_777; p = Planner.make(fmt, i, Shapes.all[2], s) }; p }
        }
        val id = "${fmt.name.lowercase()}-b%03d".format(i)
        val src = File(dir, "$id.base")
        val markup = fmt in setOf(Fmt.Epub, Fmt.Fb2, Fmt.Html)
        base.simple = markup && i % 3 == 0
        write(fmt, base, src, font)
        val out = File(dir, "$id.${fmt.ext}")
        val zip = fmt in Broken.zipped
        var keeps = false
        val name = when {
            markup && i % 3 == 0 -> Broken.text(i / 3 % Broken.markup.size, src, fmt, out, r).let { keeps = it.keeps; it.name }
            zip && i % 3 == 1 -> Broken.rezip(i / 3 % Broken.zipKinds.size, src, out, r)
            i % 20 == 19 -> {
                val other = Fmt.entries.filter { it != fmt && it != Fmt.Pdf && it != Fmt.Txt && it != Fmt.Md && it.name.take(3) != fmt.name.take(3) }[i / 20 % 8]
                val p2 = if (other == Fmt.Cbz || other == Fmt.Cbr) ComicWriter.plan(i, seed(fmt, 7000 + i), 3..9, 3_000) else Planner.make(other, i, Shapes.all[2], seed(fmt, 7000 + i))
                write(other, p2, out, font)
                "content-of-${other.ext}"
            }
            else -> Broken.generic(i % Broken.GENERIC, src, out, r)
        }
        src.delete()
        return Sample(id, fmt, out, if (keeps) base else null, "broken,$name", if (keeps) Expect.KeepsText else Expect.Graceful)
    }

    fun sha(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 16); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

object Compare {
    fun norm(s: String): String = squeeze(s)

    private fun squeeze(s: CharSequence): String {
        val out = CharArray(s.length + s.count { it == '…' } * 2)
        var n = 0
        var space = true
        for (c in s) {
            if (c.isWhitespace() || c == '\u00a0') { if (!space) { out[n++] = ' '; space = true } }
            else if (c == '…') { repeat(3) { out[n++] = '.' }; space = false }
            else { out[n++] = c; space = false }
        }
        if (n > 0 && out[n - 1] == ' ') n--
        return String(out, 0, n)
    }

    fun tight(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC).let { t -> buildString(t.length) { t.forEach { c -> if (!c.isWhitespace() && c != '\u00a0' && c != '\u00ad') if (c == '…') append("...") else append(c) } } }

    class Diff(val missing: Int, val moved: Int, val doubled: Int, val total: Int, val first: String)

    fun run(probes: List<String>, text: CharSequence, loose: Boolean = false): Diff {
        val f: (String) -> String = if (loose) ::tight else ::norm
        val t = if (loose) tight(text.toString()) else squeeze(text)
        var at = 0
        var missing = 0
        var moved = 0
        var doubled = 0
        var first = ""
        val mark = Regex("x[0-9a-z]+q[0-9a-z]+x")
        probes.forEach { p ->
            val q = f(p)
            if (q.isEmpty()) return@forEach
            val k = t.indexOf(q, at)
            if (k >= 0) at = k + q.length else {
                val any = t.indexOf(q)
                if (any >= 0) moved++ else missing++
                if (first.isEmpty()) first = (if (any >= 0) "moved: " else "missing: ") + q.take(90) + mark.find(q)?.value?.let { m -> t.indexOf(m).let { z -> if (z < 0) " | marker absent" else " | got: " + t.substring(z, minOf(t.length, z + 110)) + q.commonPrefixWith(t.substring(z, minOf(t.length, z + q.length))).length.let { c -> " | parts at $c: '" + q.substring((c - 12).coerceAtLeast(0), minOf(q.length, c + 40)) + "' / '" + t.substring((z + c - 12).coerceAtLeast(0), minOf(t.length, z + c + 40)) + "'" } } }.orEmpty()
            }
        }
        val seen = HashMap<String, Int>()
        Regex("(?<![a-z0-9])x[0-9a-z]+q[0-9a-z]+x(?= |[^0-9a-z_])").findAll(t).forEach { seen.merge(it.value, 1, Int::plus) }
        val expect = HashMap<String, Int>()
        probes.forEach { p -> Regex("^x[0-9a-z]+q[0-9a-z]+x").find(p)?.let { expect.merge(it.value, 1, Int::plus) } }
        expect.forEach { (m, n) -> if ((seen[m] ?: 0) > n) { doubled++; if (first.isEmpty()) first = "doubled: $m" } }
        return Diff(missing, moved, doubled, probes.size, first)
    }
}
