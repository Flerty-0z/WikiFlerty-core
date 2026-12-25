package com.flerty.wikiflerty.data.convert

import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.XHTML_END
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.esc
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.xhtmlHead
import java.io.File

class TxtConverter(private val identifier: String) {
    fun convert(bytes: ByteArray, target: File, title: String) {
        val text = Encodings.text(bytes).removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').replace("\u0000", "")
        if (text.none { it.isLetterOrDigit() }) throw IllegalArgumentException("В файле не нашлось текста")
        val language = if (Regex("[а-яё]", RegexOption.IGNORE_CASE).containsMatchIn(text.take(20_000))) "ru" else "en"
        val paragraphs = paragraphs(text)
        val book = EpubBuilder(identifier, title, emptyList(), language)

        val parts = mutableListOf<Pair<String?, MutableList<String>>>()
        var current: Pair<String?, MutableList<String>> = null to mutableListOf()
        parts += current
        paragraphs.forEach { p ->
            if (isHeading(p)) {
                current = p to mutableListOf()
                parts += current
            } else {
                if (current.second.size >= 400 && current.first == null) {
                    current = null to mutableListOf()
                    parts += current
                }
                current.second += p
            }
        }

        var index = 0
        parts.filter { it.first != null || it.second.isNotEmpty() }.forEach { (heading, body) ->
            index++
            val href = "part$index.xhtml"
            val html = StringBuilder(xhtmlHead(title, language))
            if (index == 1 && heading == null) html.append("<h1>${esc(title)}</h1>\n")
            if (heading != null) {
                html.append("<h2>${esc(heading)}</h2>\n")
                book.toc += TocEntry(heading, href)
            }
            body.forEach { html.append("<p>${esc(it)}</p>\n") }
            html.append(XHTML_END)
            book.addPage(href, html.toString())
        }
        if (index == 0) book.addPage("part1.xhtml", xhtmlHead(title, language) + "<h1>${esc(title)}</h1>\n" + XHTML_END)
        if (book.toc.isNotEmpty() && parts.first().second.isNotEmpty()) book.toc.add(0, TocEntry("Начало", "part1.xhtml"))
        book.write(target)
    }

    private fun paragraphs(text: String): List<String> {
        val lines = text.lines()
        val blank = lines.count { it.isBlank() }
        val byBlank = blank > lines.size * 0.15
        val result = mutableListOf<String>()
        if (byBlank) {
            val buffer = StringBuilder()
            lines.forEach { line ->
                if (line.isBlank()) {
                    if (buffer.isNotBlank()) result += buffer.toString().trim()
                    buffer.setLength(0)
                } else {
                    if (buffer.isNotEmpty()) buffer.append(' ')
                    buffer.append(line.trim())
                }
            }
            if (buffer.isNotBlank()) result += buffer.toString().trim()
        } else {
            lines.forEach { if (it.isNotBlank()) result += it.trim() }
        }
        return result.map { spaces.replace(it, " ") }
    }

    private val spaces = Regex("[ \\t]{2,}")
    private var lastNumber = 0

    private fun isHeading(p: String): Boolean {
        if (!ChapterHeading.isHeading(p)) return false
        val n = ChapterHeading.number(p) ?: return true
        if (n == 1 || n == lastNumber + 1) {
            lastNumber = n
            return true
        }
        return false
    }
}
