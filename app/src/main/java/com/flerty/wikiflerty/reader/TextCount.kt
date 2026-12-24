package com.flerty.wikiflerty.reader

import java.io.File

internal object TextCount {
    class Size(val text: Int, val images: Int)

    private val blanks = setOf("nbsp", "ensp", "emsp", "thinsp", "#160", "#xa0", "#xA0", "#8194", "#8195", "#8201", "#32", "#10", "#13", "#9", "#x20")

    fun of(html: String): Size {
        val body = html.indexOf("<body", ignoreCase = true)
        val n = html.length
        var i = if (body >= 0) html.indexOf('>', body).let { if (it < 0) n else it + 1 } else 0
        var text = 0
        var images = 0
        while (i < n) {
            val c = html[i]
            when {
                c == '<' -> {
                    if (html.startsWith("<!--", i)) {
                        val end = html.indexOf("-->", i + 4)
                        i = if (end < 0) n else end + 3
                        continue
                    }
                    if (html.startsWith("<img", i, true) || html.startsWith("<image", i, true)) images++
                    val skip = when {
                        html.startsWith("<script", i, true) -> "</script"
                        html.startsWith("<style", i, true) -> "</style"
                        else -> null
                    }
                    val close = html.indexOf('>', i)
                    if (close < 0) break
                    i = close + 1
                    if (skip != null && html[close - 1] != '/') {
                        val end = html.indexOf(skip, i, true)
                        i = if (end < 0) n else end
                    }
                }
                c == '&' -> {
                    var end = i + 1
                    while (end < n && end - i < 12 && html[end] != ';') end++
                    if (end < n && html[end] == ';') {
                        if (html.substring(i + 1, end) !in blanks) text++
                        i = end + 1
                    } else {
                        text++
                        i++
                    }
                }
                else -> {
                    if (!c.isWhitespace()) text++
                    i++
                }
            }
        }
        return Size(text, images)
    }

    private fun store(root: File, book: String) = File(File(root, "textlen").apply { mkdirs() }, "$book.txt")

    fun load(root: File, book: String): List<Pair<String, Size>>? = runCatching {
        store(root, book).takeIf { it.exists() }?.readLines()?.mapNotNull { line ->
            val p = line.split('\t')
            if (p.size == 3) p[2] to Size(p[0].toInt(), p[1].toInt()) else null
        }
    }.getOrNull()

    fun save(root: File, book: String, list: List<Pair<String, Size>>) {
        runCatching { store(root, book).writeText(list.joinToString("\n") { (href, s) -> "${s.text}\t${s.images}\t$href" }) }
    }
}
