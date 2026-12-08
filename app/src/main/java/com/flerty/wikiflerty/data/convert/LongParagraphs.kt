package com.flerty.wikiflerty.data.convert

object LongParagraphs {
    private const val LIMIT = 2400
    private const val SOFT = 1200
    private const val HARD = 3600
    private val void = setOf("br", "img", "hr", "wbr", "input", "meta", "link", "col", "area", "source")

    fun split(html: String): String {
        if (html.length < LIMIT * 2) return html
        var out: StringBuilder? = null
        var copied = 0
        var i = 0
        val closer = Closer(html)
        while (true) {
            val open = nextP(html, i)
            if (open < 0) break
            val gt = html.indexOf('>', open)
            if (gt < 0) break
            if (html[gt - 1] == '/') {
                i = gt + 1
                continue
            }
            val close = closer.after(gt)
            if (close < 0) break
            if (close - gt - 1 > LIMIT) {
                val parts = cut(html, gt + 1, close)
                if (parts.size > 1) {
                    val sb = out ?: StringBuilder(html.length + 2048).also { out = it }
                    sb.append(html, copied, gt + 1)
                    parts.forEachIndexed { k, part ->
                        if (k > 0) sb.append("</p>\n<p>")
                        sb.append(part)
                    }
                    copied = close
                }
            }
            i = close + 4
        }
        val sb = out ?: return html
        sb.append(html, copied, html.length)
        return sb.toString()
    }

    private fun nextP(s: String, from: Int): Int {
        var i = from
        while (true) {
            val at = s.indexOf('<', i)
            if (at < 0 || at + 2 >= s.length) return -1
            val c = s[at + 1]
            if ((c == 'p' || c == 'P') && (s[at + 2] == '>' || s[at + 2].isWhitespace())) return at
            i = at + 1
        }
    }

    private class Closer(private val s: String) {
        private var lower = -2
        private var upper = -2

        fun after(from: Int): Int {
            if (lower != -1 && lower < from) lower = s.indexOf("</p>", from)
            if (upper != -1 && upper < from) upper = s.indexOf("</P>", from)
            return when {
                lower < 0 -> upper
                upper < 0 -> lower
                else -> minOf(lower, upper)
            }
        }
    }

    private fun cut(s: String, start: Int, end: Int): List<String> {
        val parts = ArrayList<String>()
        var depth = 0
        var chunk = start
        var lastSpace = -1
        var i = start
        while (i < end) {
            val c = s[i]
            if (c == '<') {
                val gt = s.indexOf('>', i)
                if (gt < 0 || gt >= end) break
                val closing = i + 1 < end && s[i + 1] == '/'
                val nameStart = if (closing) i + 2 else i + 1
                var nameEnd = nameStart
                while (nameEnd < gt && (s[nameEnd].isLetterOrDigit() || s[nameEnd] == ':')) nameEnd++
                val name = s.substring(nameStart, nameEnd).lowercase().substringAfter(':')
                if (closing) depth = (depth - 1).coerceAtLeast(0)
                else if (s[gt - 1] != '/' && name !in void && !s.startsWith("<!", i)) depth++
                i = gt + 1
                continue
            }
            if (depth == 0 && c.isWhitespace()) {
                val len = i - chunk
                val prev = if (i > start) s[i - 1] else ' '
                val sentence = prev == '.' || prev == '!' || prev == '?' || prev == '…' || prev == '»' || prev == '"'
                if ((sentence && len >= SOFT) || (len >= HARD && lastSpace > chunk)) {
                    val at = if (sentence || lastSpace <= chunk) i else lastSpace
                    parts += s.substring(chunk, at)
                    var next = at
                    while (next < end && s[next].isWhitespace()) next++
                    chunk = next
                    lastSpace = -1
                    i = maxOf(i, next)
                    continue
                }
                lastSpace = i
            }
            i++
        }
        if (chunk < end) parts += s.substring(chunk, end)
        return parts.filter { it.isNotBlank() }.ifEmpty { listOf(s.substring(start, end)) }
    }
}
