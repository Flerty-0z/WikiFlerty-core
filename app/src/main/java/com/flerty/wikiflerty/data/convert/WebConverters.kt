package com.flerty.wikiflerty.data.convert

import java.io.File

object HtmlConverter {
    fun decode(bytes: ByteArray): String = Encodings.markup(bytes)

    private fun clean(s: String) = Entities.unescape(s.replace(Regex("<[^>]*>"), " ")).replace(Regex("\\s+"), " ").trim()

    private val metaTag = Regex("(?i)<meta\\b(?:[^>\"']|\"[^\"]*\"|'[^']*')*>")

    private fun meta(html: String, name: String): String? = metaTag.findAll(html.take(60_000)).map { HtmlBlocks.attrs(it.value) }
        .firstOrNull { (it["name"] ?: it["property"])?.trim()?.lowercase() == name }?.get("content")?.let(::clean)?.takeIf { it.isNotEmpty() }

    fun titleOf(html: String): String? {
        val og = meta(html, "og:title")
        val h1s = Regex("(?is)<h1\\b[^>]*>(.*?)</h1>").findAll(html).take(2).toList()
        val h1 = h1s.singleOrNull()?.groupValues?.get(1)?.let(::clean)?.takeIf { it.length in 2..160 }
        val t = Regex("(?is)<title\\b[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1)?.let(::clean)
        return (og ?: h1 ?: t)?.replace(Regex("(?i)\\s*[-—|–]\\s*(читать|скачать|онлайн|бесплатно|read online).*$"), "")?.trim()?.takeIf { it.isNotBlank() }
    }

    fun read(file: File, fallbackTitle: String, page: Boolean): RichDoc = build(decode(file.readBytes()), fallbackTitle, page, "") { null }

    fun build(source: String, fallbackTitle: String, page: Boolean, extraCss: String, resource: (String) -> ByteArray?): RichDoc {
        val html = source.replace(Regex("(?i)<!\\[(?:if\\b[^\\]]*|endif)]>"), "")
        val doc = RichDoc(titleOf(html) ?: fallbackTitle)
        meta(html, "author")?.let { doc.authors = listOf(it) }
        Regex("(?is)<html[^>]*\\blang=[\"']([a-zA-Z-]+)").find(html)?.groupValues?.get(1)?.let { doc.language = it }
        val styles = extraCss + "\n" + Regex("(?is)<style\\b[^>]*>(.*?)</style>").findAll(html).joinToString("\n") { it.groupValues[1] }
        val added = HashMap<String, String?>()
        HtmlBlocks.parse(html, doc, HtmlBlocks.css(styles)) { src, _ ->
            if (src.startsWith("data:image", ignoreCase = true) && src.contains(";base64,")) {
                runCatching { base64(src.substringAfter(";base64,")) }.getOrNull()?.let { doc.addImage(it) }
            } else added.getOrPut(src) { resource(src)?.let { doc.addImage(it) } }
        }
        if (page) trimPage(doc)
        return doc
    }

    private fun trimPage(doc: RichDoc) {
        val blocks = doc.blocks
        val long = blocks.indices.filter { i -> (blocks[i] as? Block.Para)?.runs?.plain?.length?.let { it >= 60 } == true }
        if (long.isEmpty()) return
        val from = (long.first() - 3).coerceAtLeast(0)
        val to = (long.last() + 3).coerceAtMost(blocks.size)
        val kept = blocks.subList(from, to).toList()
        blocks.clear()
        blocks += kept
    }
}

object MarkdownConverter {
    private val inline = Regex("\\\\([\\\\`*_{}\\[\\]()#+\\-.!<>&|~\"'$%^=:;,/?@])|`([^`]+)`|!?\\[((?:\\\\.|[^\\]\\\\])*)]\\((?:<([^>]*)>|([^)\\s]*))[^)]*\\)|<(https?://[^>\\s]+|mailto:[^>\\s]+)>|(&(?:#\\d+|#[xX][0-9a-fA-F]+|[a-zA-Z][a-zA-Z0-9]*);)|(\\*{1,3}|_{1,3}|~~)|\\[((?:\\\\.|[^\\]\\\\\\[])*)]\\{[^}\\n]*\\}|(?<=[)`])\\{[.#][^}\\n]*\\}")
    private val marker = Regex("^([-*+])\\s+(?:\\[([ xX])]\\s+)?")
    private val ordered = Regex("^(\\d{1,9})([.)])\\s+")
    private val heading = Regex("^(#{1,6})\\s+(.*?)(?:\\s+#+)?\\s*$")
    private val rule = Regex("^(?:(?:-\\s*){3,}|(?:\\*\\s*){3,}|(?:_\\s*){3,})$")
    private val setext = Regex("^(=+|-+)\\s*$")
    private val divider = Regex("^\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")
    private val picture = Regex("!\\[[^\\]]*]\\(\\s*<?data:image/[^;)]*;base64,([^)>\\s]+)[^)]*\\)", RegexOption.IGNORE_CASE)
    private val note = Regex("^\\[\\^([^\\]]+)]:\\s*(.*)$")

    private fun runs(text: String, line: LineBuilder, bold0: Boolean = false, italic0: Boolean = false, depth: Int = 0) {
        class Mark(val at: Int, val end: Int, val value: String)
        val hits = inline.findAll(text).toList()
        val closes = HashMap<Int, Int>()
        val open = ArrayList<Pair<Int, Mark>>()
        hits.forEachIndexed { i, m ->
            val v = m.groups[8]?.value ?: return@forEachIndexed
            val before = text.getOrNull(m.range.first - 1)
            val after = text.getOrNull(m.range.last + 1)
            val canClose = before != null && !before.isWhitespace() && (v[0] != '_' || after == null || !after.isLetterOrDigit())
            val canOpen = after != null && !after.isWhitespace() && (v[0] != '_' || before == null || !before.isLetterOrDigit())
            val k = if (canClose) open.indexOfLast { it.second.value == v } else -1
            if (k >= 0) {
                closes[open[k].first] = i
                closes[i] = -1
                while (open.size > k) open.removeAt(open.lastIndex)
            } else if (canOpen) open += i to Mark(m.range.first, m.range.last, v)
        }
        var at = 0
        val state = ArrayList<String>()
        fun put(t: String, href: String? = null) {
            if (t.isEmpty()) return
            val stars = state.filter { it != "~~" }.sumOf { it.length }
            val b = bold0 || state.any { it.length >= 2 && it != "~~" }
            val i = italic0 || (stars and 1) == 1
            line.add(t, bold = b, italic = i, href = href)
        }
        hits.forEachIndexed { i, m ->
            if (m.range.first < at) return@forEachIndexed
            if (m.range.first > at) put(text.substring(at, m.range.first))
            at = m.range.last + 1
            when {
                m.groups[1] != null -> put(m.groupValues[1])
                m.groups[2] != null -> put(m.groupValues[2])
                m.groups[3] != null -> if (!m.value.startsWith("!")) {
                    val to = (m.groups[4]?.value ?: m.groups[5]?.value).orEmpty()
                    val plain = Regex("\\\\(.)").replace(m.groupValues[3], "$1")
                    val href = to.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("mailto:", true) }
                    if (href != null || depth > 3) put(plain, href) else runs(m.groupValues[3], line, bold0, italic0, depth + 1)
                }
                m.groups[6] != null -> put(m.groupValues[6].removePrefix("mailto:"), m.groupValues[6])
                m.groups[7] != null -> put(Entities.unescape(m.value))
                m.groups[9] != null -> if (depth > 3) put(m.groupValues[9]) else runs(m.groupValues[9], line, bold0, italic0, depth + 1)
                m.groups[8] == null -> Unit
                else -> {
                    val pair = closes[i]
                    when {
                        pair == null -> put(m.value)
                        pair >= 0 -> state += m.value
                        else -> state.lastIndexOf(m.value).let { k -> if (k >= 0) state.removeAt(k) }
                    }
                }
            }
        }
        if (at < text.length) put(text.substring(at))
    }

    private fun cells(row: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        val t = row.trim().removePrefix("|")
        while (i < t.length) {
            if (t[i] == '\\' && i + 1 < t.length) {
                cur.append(t[i]).append(t[i + 1])
                i += 2
                continue
            }
            if (t[i] == '|') {
                out += cur.toString().trim()
                cur.setLength(0)
            } else cur.append(t[i])
            i++
        }
        if (cur.isNotBlank()) out += cur.toString().trim()
        return out
    }

    fun read(file: File, fallbackTitle: String): RichDoc {
        val text = Encodings.text(file.readBytes()).removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val doc = RichDoc(fallbackTitle)
        var body = text
        val front = Regex("^\\s*---\\s*\n(.*?)\n(?:---|\\.\\.\\.)\\s*(?:\n|$)", RegexOption.DOT_MATCHES_ALL).find(body.take(20_000))
            ?.takeIf { m -> m.groupValues[1].lines().any { Regex("^[\\w-]+\\s*:").containsMatchIn(it) } }
        if (front != null) {
            front.groupValues[1].lines().forEach { l ->
                val k = l.substringBefore(':').trim().lowercase()
                val v = l.substringAfter(':', "").trim().trim('"', '\'')
                if (v.isNotEmpty()) when (k) {
                    "title" -> doc.title = v
                    "author", "authors" -> doc.authors = v.removePrefix("[").removeSuffix("]").split(',', ';').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
                    "lang", "language" -> doc.language = v
                    "description" -> doc.description = v
                }
            }
            body = body.substring(front.range.last + 1)
        }
        val para = StringBuilder()
        var quote = false
        var lead = ""
        fun flush() {
            if (para.isBlank()) {
                para.setLength(0)
                lead = ""
                return
            }
            var src = para.toString().trim()
            para.setLength(0)
            val shots = ArrayList<String>()
            if (src.contains("data:image", true)) src = picture.replace(src) { m ->
                runCatching { base64(m.groupValues[1]) }.getOrNull()?.let { doc.addImage(it) }?.let { shots += it }
                ""
            }
            val line = LineBuilder()
            if (lead.isNotEmpty()) line.add(lead)
            runs(src, line)
            val r = line.take()
            if (r.isNotEmpty() && r.plain.trim() != "•") doc.blocks += Block.Para(r, quote = quote)
            shots.forEach { doc.blocks += Block.Image(it) }
            quote = false
            lead = ""
        }
        fun title(level: Int, t: String) {
            val line = LineBuilder()
            runs(t, line)
            val r = line.take()
            if (r.isNotEmpty()) doc.blocks += Block.Heading(level, r)
        }
        var fence: String? = null
        val lines = body.lines()
        var i = 0
        while (i < lines.size) {
            val l = lines[i++].trimEnd()
            val t = l.trim()
            val f = fence
            if (f != null) {
                if (t.startsWith(f) && t.all { it == f[0] }) fence = null else if (l.isNotBlank()) doc.blocks += Block.Para(listOf(Run(l)))
                continue
            }
            if (t.startsWith("```") || t.startsWith("~~~")) {
                flush()
                fence = t.takeWhile { it == t[0] }
                continue
            }
            val h = if (t.startsWith("#")) heading.find(t) else null
            val under = lines.getOrNull(i)?.trim().orEmpty()
            when {
                t.isEmpty() -> flush()
                h != null -> {
                    flush()
                    title(h.groupValues[1].length, h.groupValues[2])
                }
                rule.matches(t) -> {
                    flush()
                    doc.blocks += Block.Rule
                }
                para.isEmpty() && lead.isEmpty() && setext.matches(under) && !t.startsWith("|") && !t.startsWith(">") && !marker.containsMatchIn(t) && !ordered.containsMatchIn(t) && (under[0] == '=' || under.length >= 2) -> {
                    title(if (under[0] == '=') 1 else 2, t)
                    i++
                }
                t.contains('|') && divider.matches(under) && under.contains('|') -> {
                    flush()
                    var row: String? = t
                    i++
                    while (row != null) {
                        val c = cells(row).filter { it.isNotEmpty() }
                        val line = LineBuilder()
                        c.forEachIndexed { k, x ->
                            if (k > 0) line.add("  ·  ")
                            runs(x, line)
                        }
                        line.take().takeIf { it.isNotEmpty() }?.let { doc.blocks += Block.Para(it) }
                        row = lines.getOrNull(i)?.trim()?.takeIf { it.contains('|') }
                        if (row != null) i++
                    }
                }
                marker.containsMatchIn(t) -> {
                    flush()
                    val m = marker.find(t)!!
                    lead = when (m.groupValues[2]) { "" -> "• "; " " -> "☐ "; else -> "☑ " }
                    para.append(t.substring(m.range.last + 1)).append(' ')
                }
                ordered.containsMatchIn(t) && (para.isEmpty() || lead.isNotEmpty() || t.startsWith("1")) -> {
                    flush()
                    val m = ordered.find(t)!!
                    lead = m.groupValues[1] + m.groupValues[2] + " "
                    para.append(t.substring(m.range.last + 1)).append(' ')
                }
                note.containsMatchIn(t) -> {
                    flush()
                    val m = note.find(t)!!
                    lead = "[" + m.groupValues[1] + "] "
                    para.append(m.groupValues[2]).append(' ')
                }
                t.startsWith(">") -> {
                    if (!quote) flush()
                    val inner = t.trimStart('>', ' ')
                    if (inner.isEmpty()) flush() else {
                        quote = true
                        para.append(inner).append(' ')
                    }
                }
                else -> para.append(t).append(' ')
            }
        }
        flush()
        if (front == null) (doc.blocks.firstOrNull() as? Block.Heading)?.takeIf { it.level == 1 && doc.blocks.count { b -> b is Block.Heading && b.level == 1 } == 1 }?.let {
            doc.title = it.runs.plain.trim()
        }
        return doc
    }
}

internal fun base64(text: String): ByteArray {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    val map = IntArray(128) { -1 }
    alphabet.forEachIndexed { i, c -> map[c.code] = i }
    map['-'.code] = 62
    map['_'.code] = 63
    val out = java.io.ByteArrayOutputStream(text.length * 3 / 4)
    var buf = 0
    var bits = 0
    for (c in text) {
        if (c == '=') break
        val v = if (c.code < 128) map[c.code] else -1
        if (v < 0) continue
        buf = (buf shl 6) or v
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out.write((buf shr bits) and 0xFF)
        }
    }
    return out.toByteArray()
}
