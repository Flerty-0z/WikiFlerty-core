package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.scan
import com.flerty.wikiflerty.swap

import java.io.File
import org.readium.r2.shared.publication.Href
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.resource.InMemoryResource
import org.readium.r2.shared.util.resource.Resource

object ChapterSplit {
    private const val LIMIT = 240_000
    private const val PART = 80_000
    private val BLOCKS = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "section", "article", "pre", "hr", "table", "ul", "ol", "dl", "figure")
    private val WRAPPERS = setOf("div", "section", "article", "main", "span", "font", "center")
    private val VOID = setOf("br", "img", "hr", "meta", "link", "input", "col", "area", "base", "wbr", "source", "embed", "param", "track", "image")
    private val TAG = Regex("<(/?)([a-zA-Z][\\w:.-]*)([^>]*?)(/?)>")
    private val ID = Regex("\\sid\\s*=\\s*[\"']([^\"']+)[\"']")
    private val PART_NAME = Regex("\\.wfp\\d+(?=\\.[^./]*$|$)")
    private val LOCAL_HREF = Regex("href\\s*=\\s*\"#([^\"]+)\"")

    class Part(val start: Int, val end: Int, val prefix: String, val suffix: String)

    class Plan(val path: String, private val text: String, private val head: String, private val tail: String, val parts: List<Part>, private val ids: Map<String, Int>) {
        private val cache = object : LinkedHashMap<Int, ByteArray>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ByteArray>?): Boolean = size > 6
        }
        val bodyStart: Int get() = parts.first().start
        val bodyEnd: Int get() = parts.last().end

        fun name(k: Int): String {
            val dot = path.lastIndexOf('.')
            return if (dot > path.lastIndexOf('/')) path.substring(0, dot) + ".wfp" + k + path.substring(dot) else "$path.wfp$k"
        }

        private fun fileName(k: Int): String = name(k).substringAfterLast('/')

        fun slice(from: Int, to: Int): String = text.substring(from, to)

        fun partOf(id: String): Int? = ids[id]

        @Synchronized
        fun bytes(k: Int): ByteArray {
            cache[k]?.let { return it }
            val p = parts[k]
            var body = text.substring(p.start, p.end)
            if (ids.isNotEmpty()) {
                body = LOCAL_HREF.swap(body) { m ->
                    val target = ids[m.groupValues[1]]
                    if (target == null || target == k) m.value else "href=\"" + fileName(target) + "#" + m.groupValues[1] + "\""
                }
            }
            val out = (head + p.prefix + body + p.suffix + tail).toByteArray(Charsets.UTF_8)
            cache[k] = out
            return out
        }

        fun locate(progression: Double): Pair<Int, Double> {
            val pos = bodyStart + ((bodyEnd - bodyStart) * progression.coerceIn(0.0, 1.0)).toInt()
            val k = parts.indexOfFirst { pos < it.end }.let { if (it < 0) parts.size - 1 else it }
            val part = parts[k]
            val local = (pos - part.start).toDouble() / (part.end - part.start).coerceAtLeast(1)
            return k to local.coerceIn(0.0, 1.0)
        }

        fun find(snippet: String, near: Int): Int? {
            if (snippet.length < 6) return null
            val key = snippet.take(24)
            val lo = (near - 1).coerceAtLeast(0)
            val hi = (near + 1).coerceAtMost(parts.size - 1)
            for (k in listOf(near) + (lo..hi).filter { it != near }) {
                val p = parts[k]
                if (text.indexOf(key, p.start).let { it in p.start until p.end }) return k
            }
            return null
        }
    }

    @Volatile
    var active: Map<String, Plan> = emptyMap()
        private set

    private val names = mutableMapOf<String, Pair<Plan, Int>>()

    fun prepare(file: File) {
        val plans = mutableMapOf<String, Plan>()
        runCatching {
            java.util.zip.ZipFile(file).use { zip ->
                val entries = zip.entries().toList()
                val own = zip.getEntry("OEBPS/content.opf")?.let { e -> zip.getInputStream(e).use { i -> ByteArray(700).let { b -> String(b, 0, i.read(b).coerceAtLeast(0), Charsets.ISO_8859_1) } } }?.contains(OWN) == true
                for (e in entries) {
                    val n = e.name.lowercase()
                    val named = n.endsWith(".xhtml") || n.endsWith(".html") || n.endsWith(".htm")
                    if (!named && !n.endsWith(".xml")) continue
                    if (e.size in 0..LIMIT.toLong()) continue
                    val bytes = zip.getInputStream(e).use { it.readBytes() }
                    if (!named && !CleanPage.looksLikePage(bytes)) continue
                    val text = com.flerty.wikiflerty.data.convert.LongParagraphs.split((if (own) bytes else CleanPage.fix(bytes)).toString(Charsets.UTF_8))
                    if (text.length < LIMIT) continue
                    plan(e.name, text)?.let { plans[e.name] = it }
                }
            }
        }
        synchronized(names) {
            names.clear()
            plans.values.forEach { p -> p.parts.indices.forEach { k -> names[p.name(k)] = p to k } }
        }
        active = plans
    }

    private fun plan(path: String, text: String): Plan? {
        val open = Regex("<body[^>]*>", RegexOption.IGNORE_CASE).find(text) ?: return null
        val close = text.lastIndexOf("</body>", ignoreCase = true).takeIf { it > open.range.last } ?: return null
        val bodyStart = open.range.last + 1
        val stack = ArrayList<Pair<String, String>>()
        val parts = ArrayList<Part>()
        var start = bodyStart
        var prefix = ""
        for (m in TAG.scan(text, bodyStart)) {
            if (m.range.first >= close) break
            val closing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            val selfClose = m.groupValues[4] == "/" || name in VOID
            if (closing) {
                val at = stack.indexOfLast { it.first == name }
                if (at >= 0) while (stack.size > at) stack.removeAt(stack.size - 1)
                val end = m.range.last + 1
                if (name in BLOCKS && end - start >= PART && close - end > PART / 3 && stack.all { it.first in WRAPPERS }) {
                    val suffix = stack.asReversed().joinToString("") { "</" + it.first + ">" }
                    parts.add(Part(start, end, prefix, suffix))
                    prefix = stack.joinToString("") { it.second }
                    start = end
                }
            } else if (!selfClose) {
                stack.add(name to m.value)
            }
        }
        parts.add(Part(start, close, prefix, ""))
        if (parts.size < 2) return null
        val ids = HashMap<String, Int>()
        var k = 0
        for (m in ID.scan(text, bodyStart)) {
            while (k < parts.size - 1 && m.range.first >= parts[k].end) k++
            ids[m.groupValues[1]] = k
        }
        return Plan(path, text, text.substring(0, bodyStart), text.substring(close), parts, ids)
    }

    fun clear() {
        active = emptyMap()
        synchronized(names) { names.clear() }
    }

    fun raw(url: Url): ByteArray? {
        val (plan, k) = synchronized(names) { names[decoded(url)] } ?: return null
        val p = plan.parts[k]
        return plan.slice(p.start, p.end).toByteArray(Charsets.UTF_8)
    }

    fun decoded(url: Url): String = runCatching { java.net.URLDecoder.decode(url.toString().substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8") }.getOrDefault(url.toString())

    fun planFor(url: Url): Plan? {
        val path = decoded(url)
        return active[path] ?: active.values.firstOrNull { path.endsWith(it.path) || it.path.endsWith(path) }
    }

    fun readingOrder(list: List<Link>): List<Link> {
        if (active.isEmpty()) return list
        return list.flatMap { link ->
            val plan = planFor(link.url()) ?: return@flatMap listOf(link)
            plan.parts.indices.mapNotNull { k ->
                Url.fromDecodedPath(plan.name(k))?.let { link.copy(href = Href(it)) }
            }
        }
    }

    fun toc(list: List<Link>): List<Link> {
        if (active.isEmpty()) return list
        return list.map { link ->
            val kids = toc(link.children)
            val plan = planFor(link.url())
            if (plan == null) link.copy(children = kids) else {
                val frag = link.href.toString().substringAfter('#', "")
                val k = if (frag.isNotEmpty()) plan.partOf(frag) ?: 0 else 0
                val base = Url.fromDecodedPath(plan.name(k))
                if (base == null) link.copy(children = kids) else {
                    val href = if (frag.isNotEmpty()) Url(base.toString() + "#" + frag) ?: base else base
                    link.copy(href = Href(href), children = kids)
                }
            }
        }
    }

    fun sibling(a: Url, b: Url): Boolean {
        val x = synchronized(names) { names[decoded(a)] } ?: return false
        val y = synchronized(names) { names[decoded(b)] } ?: return false
        return x.first === y.first
    }

    fun container(inner: Container<Resource>): Container<Resource> = if (active.isEmpty()) inner else SplitContainer(inner)

    private class SplitContainer(private val inner: Container<Resource>) : Container<Resource> {
        override val entries: Set<Url>
            get() = inner.entries + synchronized(names) { names.keys.mapNotNull { Url.fromDecodedPath(it) } }

        override fun get(url: Url): Resource? {
            val path = runCatching { java.net.URLDecoder.decode(url.toString().substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8") }.getOrDefault(url.toString())
            val hit = synchronized(names) { names[path] ?: names.entries.firstOrNull { path.endsWith(it.key) }?.value }
            if (hit != null) {
                val (plan, k) = hit
                return InMemoryResource(plan.bytes(k))
            }
            return inner[url]
        }

        override fun close() = inner.close()
    }

    suspend fun settle(publication: Publication, loc: Locator, progress: Double): Locator {
        if (Probe.mask and 8 != 0) return loc
        val path = decoded(loc.href)
        if (publication.readingOrder.isEmpty() || publication.readingOrder.any { decoded(it.url()) == path }) return loc
        return publication.locateProgression((loc.locations.totalProgression ?: progress).coerceIn(0.0, 1.0)) ?: publication.locatorFromLink(publication.readingOrder.first()) ?: loc
    }

    fun fix(loc: Locator?): Locator? {
        if (loc == null) return null
        val path = decoded(loc.href)
        PART_NAME.find(path)?.let { m ->
            if (synchronized(names) { names.containsKey(path) || names.keys.any { path.endsWith(it) } }) return loc
            val base = path.removeRange(m.range)
            val plan = active[base]
            val href = Url.fromDecodedPath(plan?.let { it.name(it.parts.size - 1) } ?: base) ?: return loc
            return loc.copy(href = href).copyWithLocations(progression = if (plan != null) 0.98 else loc.locations.progression ?: 0.0)
        }
        if (active.isEmpty()) return loc
        val plan = planFor(loc.href) ?: return loc
        val frag = loc.locations.fragments.firstOrNull()
        var k: Int
        var local: Double
        if (frag != null && plan.partOf(frag) != null) {
            k = plan.partOf(frag)!!
            local = 0.0
        } else {
            val (pk, pl) = plan.locate(loc.locations.progression ?: 0.0)
            k = pk
            local = pl
            val snippet = loc.text.highlight ?: loc.text.after
            if (snippet != null) plan.find(snippet.trim(), k)?.let { if (it != k) { k = it; local = if (it < pk) 0.98 else 0.02 } }
        }
        val href = Url.fromDecodedPath(plan.name(k)) ?: return loc
        return loc.copy(href = href).copyWithLocations(progression = local)
    }
}
