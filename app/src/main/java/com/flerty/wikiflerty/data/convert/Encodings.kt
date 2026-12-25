package com.flerty.wikiflerty.data.convert

import java.nio.charset.Charset

object Encodings {
    private val label = Regex("(?i)(?:charset|encoding)\\s*=\\s*[\"']?\\s*([A-Za-z0-9_:.\\-]+)")
    private val alias = mapOf(
        "win-1251" to "windows-1251", "win1251" to "windows-1251", "cp-1251" to "windows-1251", "windows1251" to "windows-1251", "x-cp1251" to "windows-1251", "ansi" to "windows-1251",
        "utf8" to "UTF-8", "unicode" to "UTF-16LE", "koi8" to "KOI8-R", "dos-866" to "IBM866", "cp866" to "IBM866", "x-sjis" to "windows-31j", "shift_jis" to "windows-31j", "shift-jis" to "windows-31j", "sjis" to "windows-31j",
        "gb2312" to "GB18030", "gbk" to "GB18030", "x-gbk" to "GB18030", "ks_c_5601-1987" to "x-windows-949", "euc-kr" to "x-windows-949", "iso-8859-1" to "windows-1252", "latin1" to "windows-1252", "us-ascii" to "windows-1252", "iso-8859-9" to "windows-1254",
    )

    fun named(name: String?): Charset? {
        val n = name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        return alias[n]?.let { a -> runCatching { Charset.forName(a) }.getOrNull() } ?: runCatching { Charset.forName(n) }.getOrNull()
    }

    fun bom(b: ByteArray): Pair<Charset, Int>? = when {
        b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte() -> Charsets.UTF_8 to 3
        b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte() -> Charsets.UTF_16LE to 2
        b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte() -> Charsets.UTF_16BE to 2
        else -> null
    }

    fun wide(b: ByteArray, size: Int = b.size): Charset? {
        val n = minOf(size, 4096) and 1.inv()
        if (n < 4) return null
        var even = 0
        var odd = 0
        for (i in 0 until n) if (b[i] == 0.toByte()) if (i and 1 == 0) even++ else odd++
        val half = n / 2
        if (odd * 5 >= half && even * 20 <= odd) return Charsets.UTF_16LE
        if (even * 5 >= half && odd * 20 <= even) return Charsets.UTF_16BE
        var le = 0
        var be = 0
        var i = 0
        while (i + 1 < n) {
            val a = b[i].toInt() and 0xFF
            val c = b[i + 1].toInt() and 0xFF
            if (c == 4 && a != 4 || c == 0 && a in 9..127) le++
            if (a == 4 && c != 4 || a == 0 && c in 9..127) be++
            i += 2
        }
        return when {
            le * 10 > half * 9 && be * 10 < half -> Charsets.UTF_16LE
            be * 10 > half * 9 && le * 10 < half -> Charsets.UTF_16BE
            else -> null
        }
    }

    class Utf8(val bad: Int, val multi: Int)

    fun utf8(b: ByteArray, from: Int = 0, until: Int = b.size): Utf8 {
        var i = from
        var bad = 0
        var multi = 0
        while (i < until) {
            val c = b[i].toInt() and 0xFF
            if (c < 0x80) { i++; continue }
            val need = when { c in 0xC2..0xDF -> 1; c in 0xE0..0xEF -> 2; c in 0xF0..0xF4 -> 3; else -> 0 }
            if (need == 0) { bad++; i++; continue }
            var k = 1
            while (k <= need && i + k < until && (b[i + k].toInt() and 0xC0) == 0x80) k++
            if (k > need) { multi++; i += k } else { if (i + k < until) bad++; i += k }
        }
        return Utf8(bad, multi)
    }

    fun plainUtf8(b: ByteArray): Boolean = bom(b) == null && utf8(b).let { it.bad == 0 }

    fun read(b: ByteArray, cs: Charset, from: Int = 0): String {
        val body = if (cs.name().equals("GB18030", true)) euro(b, from) else null
        return if (body != null) String(body, cs) else String(b, from, b.size - from, cs)
    }

    private fun euro(b: ByteArray, from: Int): ByteArray? {
        var out: java.io.ByteArrayOutputStream? = null
        var copied = from
        var i = from
        while (i < b.size) {
            val c = b[i].toInt() and 0xFF
            if (c == 0x80) {
                val o = out ?: java.io.ByteArrayOutputStream(b.size + 64).also { out = it }
                o.write(b, copied, i - copied)
                o.write(0xA2)
                o.write(0xE3)
                copied = i + 1
                i++
            } else if (c > 0x80) i += if (i + 1 < b.size && b[i + 1] in 0x30..0x39) 4 else 2
            else i++
        }
        val o = out ?: return null
        if (copied < b.size) o.write(b, copied, b.size - copied)
        return o.toByteArray()
    }

    fun markup(b: ByteArray): String {
        bom(b)?.let { (cs, skip) -> return read(b, cs, skip) }
        wide(b)?.let { return read(b, it) }
        val head = String(b, 0, minOf(b.size, 4096), Charsets.ISO_8859_1)
        val cs = named(label.find(head)?.groupValues?.get(1))
        val check = utf8(b)
        if (check.bad == 0 && (check.multi > 0 || cs == null)) return String(b, Charsets.UTF_8)
        if (cs != null && cs != Charsets.UTF_8 && cs != Charsets.UTF_16LE && cs != Charsets.UTF_16BE && cs != Charsets.UTF_16) return read(b, cs)
        if (check.multi > check.bad * 4) return String(b, Charsets.UTF_8)
        return guess(b)
    }

    fun text(b: ByteArray): String {
        bom(b)?.let { (cs, skip) -> return read(b, cs, skip) }
        wide(b)?.let { return read(b, it) }
        val check = utf8(b)
        if (check.bad == 0 || check.multi > check.bad * 4) return String(b, Charsets.UTF_8)
        return guess(b)
    }

    private val common = "оеаинтсрвлкмдпуяыьгзбчйхжшюцщэфъё"
    private val vowels = "аеёиоуыэюяіїє"

    private fun score(s: String): Int {
        var sum = 0
        var prev = ' '
        s.forEach { c ->
            val l = c.lowercaseChar()
            when {
                c in 'А'..'я' || c == 'ё' || c == 'Ё' || c == 'і' || c == 'ї' || c == 'є' || c == 'ґ' -> {
                    val at = common.indexOf(l)
                    sum += if (at in 0..11) 3 else if (at in 12..19) 2 else 1
                    if (c.isUpperCase() && prev.isLowerCase()) sum -= 8
                    if (l == prev.lowercaseChar() && l in vowels) sum -= 2
                    if ((l == 'ь' || l == 'ъ' || l == 'ы') && !prev.isLetter()) sum -= 6
                }
                c.code in 0x2500..0x259F || c == '\uFFFD' || c.code in 0x80..0x9F -> sum -= 12
                c.isLetter() && c.code > 127 -> sum -= 1
                c.code > 127 && !c.isLetter() && prev.isLetter() && c !in "»”’…—–.,!?“„«" -> sum -= 3
            }
            prev = c
        }
        return sum
    }

    private fun latin(s: String): Int {
        var sum = 0
        var prev = ' '
        s.forEach { c ->
            if (c.code > 127) {
                if (c.isLetter() && (prev.isLetter() || prev == ' ' || prev == '«' || prev == '\n')) sum += if (c.isUpperCase() && prev.isLowerCase()) -6 else 2
                else if (c in "»«”“’‘„…—–¿¡\u00a0") sum += 1
                else sum -= 4
            }
            prev = c
        }
        return sum
    }

    fun guess(b: ByteArray): String = read(b, guessed(b))

    fun sniff(sample: ByteArray): Pair<Charset, Int> {
        bom(sample)?.let { return it }
        wide(sample)?.let { return it to 0 }
        val cs = named(label.find(String(sample, 0, minOf(sample.size, 1024), Charsets.ISO_8859_1))?.groupValues?.get(1))
        val check = utf8(sample)
        if (check.bad == 0 && (check.multi > 0 || cs == null)) return Charsets.UTF_8 to 0
        if (cs != null && cs != Charsets.UTF_8 && !cs.name().startsWith("UTF-16")) return cs to 0
        if (check.multi > check.bad * 4 || check.bad == 0) return Charsets.UTF_8 to 0
        return guessed(sample) to 0
    }

    private fun guessed(b: ByteArray): Charset {
        val start = (0 until b.size).firstOrNull { b[it] < 0 }?.let { (it - 200).coerceAtLeast(0) } ?: 0
        val sample = b.copyOfRange(start, minOf(b.size, start + 24_000))
        var high = 0
        var ascii = 0
        sample.forEach { x -> if (x < 0) high++ else if (x.toInt().toChar().isLetter()) ascii++ }
        val dense = high > ascii
        val cyr = listOf("windows-1251", "KOI8-R", "IBM866", "x-MacCyrillic").mapNotNull { named(it) ?: runCatching { Charset.forName(it) }.getOrNull() }
        val best = cyr.map { it to score(String(sample, it)) }.maxByOrNull { it.second }
        if (dense || (best != null && high * 3 > ascii && best.second > high * 3 / 2)) return best?.first ?: Charsets.ISO_8859_1
        val west = listOf("windows-1252", "windows-1250", "windows-1254").mapNotNull { runCatching { Charset.forName(it) }.getOrNull() }
        val w = west.map { it to latin(String(sample, it)) }.maxByOrNull { it.second }
        return w?.first ?: Charsets.ISO_8859_1
    }
}
