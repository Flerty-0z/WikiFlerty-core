package com.flerty.wikiflerty.data.convert

import com.flerty.wikiflerty.scan
import com.flerty.wikiflerty.swap

import android.util.Base64
import android.util.Xml
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.XHTML_END
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.esc
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.xhtmlHead
import java.io.File
import java.io.InputStream
import org.xmlpull.v1.XmlPullParser

class Fb2Converter(private val identifier: String) {
    private companion object {
        const val SAMPLE = 65_536
    }

    private class El(val name: String, val attrs: Map<String, String>) {
        val children: MutableList<Any> = ArrayList(2)
        var data: Spool.Slice? = null

        fun unpack() {
            data = runCatching { Base64.decode(text(), Base64.DEFAULT) }.getOrNull()?.let { Spool.hold(it) }
            children.clear()
        }

        fun attr(local: String): String? =
            attrs[local] ?: attrs.entries.firstOrNull { it.key.substringAfter(':') == local }?.value

        fun child(name: String): El? = children.firstOrNull { it is El && it.name == name } as El?
        fun all(name: String): List<El> = children.filterIsInstance<El>().filter { it.name == name }
        fun text(): String = buildString { collect(this@El, this) }

        private fun collect(el: El, out: StringBuilder) {
            el.children.forEach { if (it is String) out.append(it) else collect(it as El, out) }
        }
    }

    private class Image(val href: String, val mediaType: String, val data: Spool.Slice)

    private val images = mutableMapOf<String, Image>()
    private var noteIds = setOf<String>()
    private var language = "ru"
    var meta: com.flerty.wikiflerty.data.FileMeta? = null
        private set
    private var sectionCounter = 0

    fun convert(open: () -> InputStream, target: File, fallbackTitle: String) {
        val root = load(open)
        val description = root.child("description")
        val info = description?.child("title-info")
        val head = readHead(root, fallbackTitle)
        val title = head.title ?: fallbackTitle
        val authors = head.authors

        root.all("binary").forEach { bin ->
            val id = bin.attr("id") ?: return@forEach
            val type = bin.attr("content-type")?.lowercase() ?: "image/jpeg"
            val data = bin.data ?: return@forEach
            val mediaType = when {
                type.contains("png") -> "image/png"
                type.contains("gif") -> "image/gif"
                type.contains("svg") -> "image/svg+xml"
                type.contains("webp") -> "image/webp"
                else -> "image/jpeg"
            }
            val ext = when (mediaType) {
                "image/png" -> "png"
                "image/gif" -> "gif"
                "image/svg+xml" -> "svg"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            images[id] = Image("images/img${images.size}.$ext", mediaType, data)
        }

        val bodies = root.all("body")
        val main = bodies.firstOrNull { it.attr("name").isNullOrBlank() } ?: bodies.firstOrNull()
        val extra = bodies.filter { it !== main && it.attr("name").isNullOrBlank() }
        val notesBodies = bodies.filter { it !== main && it !in extra }
        noteIds = notesBodies.flatMap { body -> collectIds(body) }.toSet()

        val book = EpubBuilder(identifier, title, authors, language)
        book.description = info?.child("annotation")?.let { annotationText(it) }
        info?.child("sequence")?.let {
            book.series = it.attr("name")
            book.seriesIndex = it.attr("number")
        }

        val coverId = info?.child("coverpage")?.all("image")?.firstOrNull()?.let { imageId(it) }
        val coverImage = coverId?.let { images[it] }
        if (coverImage != null) {
            book.addPage(
                "cover.xhtml",
                xhtmlHead(title, language) + """<div class="cover"><img src="${esc(coverImage.href)}" alt="${esc(title)}"/></div>""" + "\n" + XHTML_END,
            )
        }

        val titlePage = StringBuilder(xhtmlHead(title, language))
        authors.takeIf { it.isNotEmpty() }?.let { titlePage.append("""<p class="book-author">${esc(it.joinToString(", "))}</p>""").append('\n') }
        titlePage.append("<h1>${esc(title)}</h1>\n")
        book.series?.takeIf { it.isNotBlank() }?.let {
            val n = book.seriesIndex?.takeIf { s -> s.isNotBlank() }?.let { s -> " · $s" }.orEmpty()
            titlePage.append("""<p class="book-series">${esc(it + n)}</p>""").append('\n')
        }
        info?.child("annotation")?.let { annotation ->
            titlePage.append("""<div class="annotation">""")
            annotation.children.filterIsInstance<El>().forEach { titlePage.append(block(it, 3)) }
            titlePage.append("</div>\n")
        }
        titlePage.append(XHTML_END)
        book.addPage("title.xhtml", titlePage.toString())

        val chapters = mutableListOf<Pair<String, StringBuilder>>()
        if (main != null) {
            val intro = StringBuilder()
            main.children.filterIsInstance<El>().forEach { el ->
                when (el.name) {
                    "section" -> {}
                    "title" -> {}
                    else -> intro.append(block(el, 2))
                }
            }
            if (intro.isNotBlank()) chapters += "intro.xhtml" to intro
            (listOf(main) + extra).flatMap { it.all("section") }.forEach { section -> emitSection(section, 1, chapters, book.toc) }
        }
        val owner = HashMap<String, String>()
        val idPattern = Regex("""\sid="([^"]+)"""")
        chapters.forEach { (href, body) -> idPattern.scan(body).forEach { owner.putIfAbsent(it.groupValues[1], href) } }
        val linkPattern = Regex("""href="#([^"]+)" data-fb2-target="[^"]*"""")
        chapters.forEach { (href, body) ->
            val html = linkPattern.swap(body) { m ->
                val target = m.groupValues[1]
                val file = owner[EpubBuilder.unescape(target)] ?: owner[target]
                if (file == null || file == href) "href=\"#$target\"" else "href=\"$file#$target\""
            }
            book.addPage(href, xhtmlHead(title, language) + html + XHTML_END)
        }

        if (images.isEmpty() && letters(root) == 0) throw IllegalArgumentException("В файле не нашлось текста")

        if (notesBodies.isNotEmpty()) {
            val notes = StringBuilder()
            notesBodies.forEach { body ->
                body.child("title")?.let { notes.append("<h2>${titleHtml(it)}</h2>\n") }
                body.all("section").forEach { notes.append(noteSection(it)) }
            }
            val heading = notesBodies.firstOrNull()?.child("title")?.text()?.clean()?.takeIf { it.isNotEmpty() } ?: "Примечания"
            book.addPage("notes.xhtml", xhtmlHead(heading, language) + notes + XHTML_END)
            book.toc += TocEntry(heading, "notes.xhtml")
        }

        images.forEach { (id, image) ->
            book.addImage(image.href, image.mediaType, image.data, cover = id == coverId)
        }
        book.write(target)
    }

    private fun emitSection(section: El, depth: Int, chapters: MutableList<Pair<String, StringBuilder>>, toc: MutableList<TocEntry>) {
        val href = "ch${chapters.size + 1}.xhtml"
        val body = StringBuilder()
        chapters += href to body
        val id = section.attr("id")
        val heading = section.child("title")?.text()?.clean().orEmpty()
        val entry = TocEntry(heading.ifBlank { "…" }, href)
        if (heading.isNotBlank()) toc += entry
        val children = section.children.filterIsInstance<El>()
        val splitChildren = depth < 3 && children.count { it.name == "section" } > 0
        body.append("<section")
        if (id != null) body.append(""" id="${esc(id)}"""")
        body.append(">\n")
        children.forEach { el ->
            if (el.name == "section" && splitChildren) return@forEach
            body.append(block(el, depth + 1, if (heading.isNotBlank()) entry.children else toc, href))
        }
        body.append("</section>\n")
        if (splitChildren) {
            children.filter { it.name == "section" }.forEach {
                emitSection(it, depth + 1, chapters, if (heading.isNotBlank()) entry.children else toc)
            }
        }
    }

    private fun block(el: El, level: Int, toc: MutableList<TocEntry>? = null, href: String? = null): String = when (el.name) {
        "title" -> "<h${level.coerceIn(1, 6)}>${titleHtml(el)}</h${level.coerceIn(1, 6)}>\n"
        "p" -> "<p${idAttr(el)}>${inline(el)}</p>\n"
        "empty-line" -> "<p class=\"empty\">&#160;</p>\n"
        "subtitle" -> "<p class=\"subtitle\"${idAttr(el)}>${inline(el)}</p>\n"
        "text-author" -> "<p class=\"text-author\">${inline(el)}</p>\n"
        "date" -> "<p class=\"date\">${inline(el)}</p>\n"
        "epigraph" -> "<blockquote class=\"epigraph\">" + el.children.filterIsInstance<El>().joinToString("") { block(it, level) } + "</blockquote>\n"
        "cite" -> "<blockquote class=\"cite\"${idAttr(el)}>" + el.children.filterIsInstance<El>().joinToString("") { block(it, level) } + "</blockquote>\n"
        "annotation" -> "<div class=\"annotation\">" + el.children.filterIsInstance<El>().joinToString("") { block(it, level) } + "</div>\n"
        "poem" -> "<div class=\"poem\"${idAttr(el)}>" + el.children.filterIsInstance<El>().joinToString("") { block(it, level) } + "</div>\n"
        "stanza" -> "<div class=\"stanza\">" + el.children.filterIsInstance<El>().joinToString("") { child ->
            when (child.name) {
                "v" -> "<p class=\"v\">${inline(child)}</p>\n"
                else -> block(child, level)
            }
        } + "</div>\n"
        "v" -> "<p class=\"v\">${inline(el)}</p>\n"
        "image" -> imageId(el)?.let { images[it] }?.let { "<div class=\"image\"><img src=\"${esc(it.href)}\" alt=\"\"/></div>\n" }.orEmpty()
        "table" -> table(el)
        "section" -> {
            val id = el.attr("id") ?: "s${++sectionCounter}"
            val heading = el.child("title")?.text()?.clean().orEmpty()
            val entry = TocEntry(heading, if (href != null) "$href#$id" else "")
            if (heading.isNotBlank() && toc != null && href != null) toc += entry
            "<section id=\"${esc(id)}\">\n" + el.children.filterIsInstance<El>().joinToString("") {
                block(it, level + 1, if (heading.isNotBlank()) entry.children else toc, href)
            } + "</section>\n"
        }
        else -> if (el.children.isNotEmpty()) "<p>${inline(el)}</p>\n" else ""
    }

    private fun titleHtml(el: El): String {
        val parts = el.children.filterIsInstance<El>().filter { it.name == "p" }.map { inline(it) }
        return if (parts.isNotEmpty()) parts.joinToString("<br/>") else esc(el.text().clean())
    }

    private fun table(el: El): String = buildString {
        append("<table>\n")
        el.all("tr").forEach { tr ->
            append("<tr>")
            tr.children.filterIsInstance<El>().forEach { cell ->
                val tag = if (cell.name == "th") "th" else "td"
                append("<$tag")
                cell.attr("colspan")?.let { append(" colspan=\"${esc(it)}\"") }
                cell.attr("rowspan")?.let { append(" rowspan=\"${esc(it)}\"") }
                append(">").append(inline(cell)).append("</$tag>")
            }
            append("</tr>\n")
        }
        append("</table>\n")
    }

    private fun inline(el: El): String = buildString {
        el.children.forEach { node ->
            if (node is String) {
                append(esc(node))
                return@forEach
            }
            val child = node as El
            when (child.name) {
                "strong" -> append("<strong>").append(inline(child)).append("</strong>")
                "emphasis" -> append("<em>").append(inline(child)).append("</em>")
                "strikethrough" -> append("<del>").append(inline(child)).append("</del>")
                "sub" -> append("<sub>").append(inline(child)).append("</sub>")
                "sup" -> append("<sup>").append(inline(child)).append("</sup>")
                "code" -> append("<code>").append(inline(child)).append("</code>")
                "style" -> append("<span>").append(inline(child)).append("</span>")
                "image" -> imageId(child)?.let { images[it] }?.let { append("<img class=\"inline\" src=\"${esc(it.href)}\" alt=\"\"/>") }
                "a" -> append(link(child))
                else -> append(inline(child))
            }
        }
    }

    private fun link(a: El): String {
        val href = a.attr("href").orEmpty()
        val text = inline(a)
        if (href.startsWith("#")) {
            val id = href.substring(1)
            val isNote = a.attr("type") == "note" || id in noteIds
            return if (isNote) {
                val label = if (a.children.any { it is El && it.name == "sup" }) text else "<sup>$text</sup>"
                """<a class="noteref" epub:type="noteref" href="notes.xhtml#${esc(id)}">$label</a>"""
            } else {
                """<a href="#${esc(id)}" data-fb2-target="${esc(id)}">$text</a>"""
            }
        }
        if (href.startsWith("http://") || href.startsWith("https://") || href.startsWith("mailto:")) {
            return """<a href="${esc(href)}">$text</a>"""
        }
        return text
    }

    private fun noteSection(section: El): String = buildString {
        val id = section.attr("id")
        append("<section class=\"note\"")
        if (id != null) append(" id=\"${esc(id)}\"")
        append(">\n")
        section.children.filterIsInstance<El>().forEach { child ->
            when (child.name) {
                "title" -> append("<p class=\"note-title\">${titleHtml(child)}</p>\n")
                "section" -> append(noteSection(child))
                else -> append(block(child, 4))
            }
        }
        append("</section>\n")
    }

    private fun collectIds(el: El): List<String> =
        listOfNotNull(el.attr("id")) + el.children.filterIsInstance<El>().flatMap { collectIds(it) }

    private fun imageId(el: El): String? = el.attr("href")?.removePrefix("#")?.takeIf { it.isNotBlank() }

    private fun idAttr(el: El): String = el.attr("id")?.let { " id=\"${esc(it)}\"" }.orEmpty()

    class Head(val title: String?, val authors: List<String>, val language: String?, val annotation: String?)

    var head: Head? = null
        private set

    fun describe(open: () -> InputStream) {
        readHead(load(open), "")
    }

    private fun readHead(root: El, fallbackTitle: String): Head {
        val description = root.child("description")
        val info = description?.child("title-info")
        val own = info?.child("book-title")?.text()?.clean()?.takeIf { it.isNotEmpty() }
        val title = own ?: fallbackTitle
        fun person(el: El): String? = listOf("first-name", "middle-name", "last-name")
            .mapNotNull { el.child(it)?.text()?.clean()?.takeIf { s -> s.isNotEmpty() } }
            .joinToString(" ")
            .ifBlank { el.child("nickname")?.text()?.clean() }
            ?.takeIf { it.isNotBlank() }
        val authors = info?.all("author").orEmpty().mapNotNull { person(it) }
        language = info?.child("lang")?.text()?.clean()?.lowercase()?.takeIf { it.matches(Regex("[a-z]{2,3}(-[a-z0-9]+)?")) } ?: "ru"
        meta = runCatching {
            val publish = description?.child("publish-info")
            val facts = LinkedHashMap<String, String>()
            publish?.child("publisher")?.text()?.clean()?.takeIf { it.isNotEmpty() }?.let { facts[com.flerty.wikiflerty.data.BookFacts.Publisher] = it }
            val year = com.flerty.wikiflerty.data.BookMetaReader.year(publish?.child("year")?.text())
                ?: info?.child("date")?.let { com.flerty.wikiflerty.data.BookMetaReader.year(it.attr("value")) ?: com.flerty.wikiflerty.data.BookMetaReader.year(it.text()) }
            year?.let { facts[com.flerty.wikiflerty.data.BookFacts.Year] = it }
            com.flerty.wikiflerty.data.BookMetaReader.isbn(publish?.child("isbn")?.text())?.let { facts[com.flerty.wikiflerty.data.BookFacts.Isbn] = it }
            info?.child("lang")?.text()?.clean()?.takeIf { it.isNotEmpty() }?.let { facts[com.flerty.wikiflerty.data.BookFacts.Language] = com.flerty.wikiflerty.data.BookMetaReader.languageName(it) }
            info?.all("translator").orEmpty().mapNotNull { person(it) }.joinToString(", ").takeIf { it.isNotBlank() }?.let { facts[com.flerty.wikiflerty.data.BookFacts.Translator] = it }
            description?.child("src-title-info")?.child("book-title")?.text()?.clean()?.takeIf { it.isNotEmpty() && !it.equals(title, true) }?.let { facts[com.flerty.wikiflerty.data.BookFacts.Original] = it }
            com.flerty.wikiflerty.data.BookMetaReader.genres(info?.all("genre").orEmpty().map { it.text().clean() }).takeIf { it.isNotEmpty() }
                ?.let { facts[com.flerty.wikiflerty.data.BookFacts.Genres] = it.joinToString("|") }
            val series = (info?.all("sequence").orEmpty() + publish?.all("sequence").orEmpty()).mapNotNull { seq ->
                val name = seq.attr("name")?.clean()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                com.flerty.wikiflerty.data.BookSeries(name, seq.attr("number")?.trim()?.toDoubleOrNull()?.takeIf { it > 0 })
            }.distinctBy { it.name.lowercase() }
            com.flerty.wikiflerty.data.FileMeta("", facts, series)
        }.getOrNull()
        val result = Head(own, authors, info?.child("lang")?.text()?.clean()?.takeIf { it.isNotEmpty() }, info?.child("annotation")?.let { annotationText(it) }?.takeIf { it.isNotBlank() })
        head = result
        return result
    }

    private fun annotationText(el: El): String =
        el.children.filterIsInstance<El>().joinToString("\n") { it.text().clean() }.trim()

    private fun String.clean(): String = replace(Regex("\\s+"), " ").trim()

    private fun letters(root: El): Int = root.all("body").sumOf { b -> b.text().count { it.isLetterOrDigit() } }

    private var broken = false

    private fun load(open: () -> InputStream): El {
        broken = false
        var risky = false
        val first = runCatching {
            open().use { raw ->
                val input = java.io.BufferedInputStream(raw, SAMPLE)
                input.mark(SAMPLE)
                val head = ByteArray(SAMPLE)
                var got = 0
                while (got < SAMPLE) {
                    val n = input.read(head, got, SAMPLE - got)
                    if (n < 0) break
                    got += n
                }
                input.reset()
                val sample = head.copyOf(got)
                val (cs, skip) = Encodings.sniff(sample)
                val top = String(sample, skip, minOf(got - skip, 8192), cs)
                risky = top.contains("<!ENTITY") || !top.trimStart('\uFEFF', ' ', '\r', '\n', '\t').startsWith("<")
                if (risky) return@use null
                repeat(skip) { input.read() }
                val reader = java.io.PushbackReader(java.io.InputStreamReader(input, cs), 1)
                while (true) {
                    val c = reader.read()
                    if (c < 0) break
                    if (c != 0xFEFF && !c.toChar().isWhitespace()) {
                        reader.unread(c)
                        break
                    }
                }
                parse(reader)
            }
        }
        val whole = first.getOrNull()
        if (whole != null && !broken) return whole
        (first.exceptionOrNull() as? OutOfMemoryError)?.let { throw it }
        val fixed = runCatching { salvage(Encodings.markup(open().use { it.readBytes() })) }.getOrNull()
        val best = listOfNotNull(whole, fixed).maxByOrNull { letters(it) }
        return best ?: throw IllegalArgumentException("Пустой файл FB2")
    }

    private fun salvage(text: String): El? {
        val at = text.indexOf("<FictionBook", ignoreCase = true)
        if (at < 0) return null
        val doc = org.jsoup.Jsoup.parse(strayLess.replace(text.substring(at), "&lt;"), "", org.jsoup.parser.Parser.xmlParser())
        val source = doc.children().firstOrNull() ?: return null
        val root = El("FictionBook", emptyMap())
        val stack = ArrayDeque<El>()
        stack.addLast(root)
        fun open(name: String, attrs: Map<String, String>) {
            if (name in blockTags) while (stack.size > 1 && (stack.last().name in inlineTags || (stack.last().name in lineTags && name in lineTags))) {
                stack.removeLast()
            }
            val el = El(name, attrs)
            stack.last().children.add(el)
            stack.addLast(el)
        }
        class Step(val node: org.jsoup.nodes.Node, val leave: Boolean)
        val todo = ArrayList<Step>()
        source.childNodes().asReversed().forEach { todo += Step(it, false) }
        while (todo.isNotEmpty()) {
            val step = todo.removeAt(todo.lastIndex)
            val node = step.node
            if (step.leave) {
                val name = (node as org.jsoup.nodes.Element).tagName().substringAfter(':')
                val k = stack.indexOfLast { it.name == name }
                if (k > 0) {
                    if (name == "binary") stack[k].unpack()
                    while (stack.size > k) stack.removeLast()
                }
                continue
            }
            when (node) {
                is org.jsoup.nodes.TextNode -> words(stack.last(), node.wholeText)
                is org.jsoup.nodes.Element -> {
                    val name = node.tagName().substringAfter(':')
                    if (stack.size < 120) {
                        open(name, node.attributes().associate { it.key to it.value })
                        todo += Step(node, true)
                    }
                    node.childNodes().asReversed().forEach { todo += Step(it, false) }
                }
            }
        }
        return root
    }

    private fun words(parent: El, text: String) {
        if (parent.name !in containerTags) {
            parent.children.add(text)
            return
        }
        if (parent.name !in loose) return
        val last = parent.children.lastOrNull() as? El
        when {
            last != null && last.attrs === own -> last.children.add(text)
            text.isNotBlank() -> parent.children.add(El("p", own).also { it.children.add(text) })
        }
    }

    private val own = HashMap<String, String>(1)
    private val loose = setOf("section", "cite", "epigraph", "annotation", "body")

    private val strayLess = Regex("<(?![a-zA-Z/!?])")

    private fun parse(input: java.io.Reader): El {
        val parser = Xml.newPullParser()
        runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input)
        val stack = ArrayDeque<El>()
        var root: El? = null
        var skipped = 0
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val count = parser.attributeCount
                    val attrs: Map<String, String> = if (count <= 0) emptyMap() else HashMap<String, String>(count * 2).apply {
                        for (i in 0 until count) put(parser.getAttributeName(i), parser.getAttributeValue(i))
                    }
                    val name = parser.name.substringAfter(':')
                    if (name in blockTags) {
                        while (stack.size > 1 && (stack.last().name in inlineTags || (stack.last().name in lineTags && name in lineTags))) stack.removeLast()
                    }
                    val el = El(name, attrs)
                    if (stack.size >= 120) {
                        skipped++
                    } else {
                        stack.lastOrNull()?.children?.add(el)
                        if (root == null) root = el
                        stack.addLast(el)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.substringAfter(':')
                    if (skipped == 0 && name == "binary") stack.lastOrNull()?.takeIf { it.name == name }?.unpack()
                    when {
                        skipped > 0 -> skipped--
                        stack.lastOrNull()?.name == name -> stack.removeLast()
                        stack.any { it.name == name } -> while (stack.isNotEmpty() && stack.removeLast().name != name) Unit
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.ENTITY_REF, XmlPullParser.CDSECT -> {
                    val text = parser.text
                    val parent = stack.lastOrNull()
                    if (text != null && parent != null) words(parent, text)
                }
            }
            event = runCatching { parser.nextToken() }.getOrElse {
                if (it is OutOfMemoryError) throw it
                broken = true
                XmlPullParser.END_DOCUMENT
            }
        }
        root?.children?.forEach { if (it is El && it.name == "binary" && it.data == null) it.unpack() }
        return root ?: throw IllegalArgumentException("Пустой файл FB2")
    }

    private val inlineTags = setOf("emphasis", "strong", "a", "style", "strikethrough", "sub", "sup", "code")

    private val lineTags = setOf("p", "v", "subtitle", "text-author")

    private val blockTags = setOf("p", "v", "subtitle", "text-author", "section", "title", "empty-line", "poem", "stanza", "epigraph", "cite", "image", "table", "body")

    private val containerTags = setOf(
        "FictionBook", "description", "title-info", "document-info", "publish-info", "body", "section",
        "poem", "stanza", "epigraph", "cite", "annotation", "table", "tr", "author", "coverpage",
    )
}
