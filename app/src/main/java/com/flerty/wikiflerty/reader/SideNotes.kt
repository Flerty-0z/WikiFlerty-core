package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.data.convert.Encodings
import java.io.File
import java.util.zip.ZipFile

internal object SideNotes {
    private val rootfile = Regex("full-path\\s*=\\s*[\"']([^\"']+)[\"']")
    private val item = Regex("<(?:[\\w-]+:)?item\\s[^>]*>")
    private val itemref = Regex("<(?:[\\w-]+:)?itemref\\s[^>]*>")
    private val skip = Regex("(^|[^a-z])(cover|toc|nav|title|titlepage|halftitle)([^a-z]|$)")

    private fun attr(tag: String, name: String): String? =
        Regex("\\s$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").find(tag)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }

    fun find(file: File): List<String> = runCatching {
        ZipFile(file).use { zip ->
            fun text(name: String) = zip.getEntry(name)?.let { e -> zip.getInputStream(e).use { Encodings.markup(it.readBytes()) } }
            val opf = text("META-INF/container.xml")?.let { rootfile.find(it)?.groupValues?.get(1) } ?: return emptyList()
            val pack = text(opf) ?: return emptyList()
            if (pack.contains(OWN) || !pack.contains("linear")) return emptyList()
            val hidden = itemref.findAll(pack).map { it.value }.filter { attr(it, "linear") == "no" }.mapNotNull { attr(it, "idref") }.toList()
            if (hidden.isEmpty()) return emptyList()
            val shown = itemref.findAll(pack).map { it.value }.filter { attr(it, "linear") != "no" }.mapNotNull { attr(it, "idref") }.toSet()
            val items = item.findAll(pack).map { it.value }.mapNotNull { t -> attr(t, "id")?.let { it to t } }.toMap()
            val base = opf.substringBeforeLast('/', "")
            hidden.distinct().filter { it !in shown }.mapNotNull { id ->
                val tag = items[id] ?: return@mapNotNull null
                val href = attr(tag, "href") ?: return@mapNotNull null
                if (attr(tag, "properties").orEmpty().contains("nav") || attr(tag, "media-type").orEmpty().startsWith("image")) return@mapNotNull null
                if (skip.containsMatchIn(id.lowercase()) || skip.containsMatchIn(href.substringAfterLast('/').lowercase())) return@mapNotNull null
                val path = path(base, runCatching { java.net.URLDecoder.decode(href.substringBefore('#').replace("+", "%2B"), "UTF-8") }.getOrDefault(href))
                val page = text(path) ?: return@mapNotNull null
                if (TextCount.of(page).text < 40) null else path
            }
        }
    }.getOrDefault(emptyList())

    private fun path(base: String, href: String): String {
        val parts = if (href.startsWith("/")) ArrayList() else base.split('/').filter { it.isNotEmpty() }.toMutableList()
        href.split('/').forEach { p ->
            when (p) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += p
            }
        }
        return parts.joinToString("/")
    }
}
