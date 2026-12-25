package com.flerty.wikiflerty.data.convert

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI

object MhtConverter {
    class Part(val headers: Map<String, String>, val body: ByteArray) {
        val type: String get() = headers["content-type"].orEmpty().substringBefore(';').trim().lowercase()
        val location: String? get() = headers["content-location"]?.trim()?.takeIf { it.isNotEmpty() }
        val id: String? get() = headers["content-id"]?.trim()?.removePrefix("<")?.removeSuffix(">")?.takeIf { it.isNotEmpty() }
        fun param(name: String) = MhtConverter.param(headers["content-type"].orEmpty(), name)
    }

    private val headerLine = Regex("^[A-Za-z][A-Za-z0-9-]*:")

    fun looksLikeMht(sample: String, ext: String): Boolean {
        val head = sample.trimStart('\uFEFF', 'ï', '»', '¿', ' ', '\r', '\n', '\t')
        if (!headerLine.containsMatchIn(head.substringBefore('\n'))) return false
        val top = head.take(4096).substringBefore("\r\n\r\n").substringBefore("\n\n").lowercase()
        val type = Regex("(?m)^content-type:\\s*([a-z/+-]+)").find(top)?.groupValues?.get(1) ?: return false
        if (type == "multipart/related") return true
        return ext in setOf("mht", "mhtml") && (type.startsWith("multipart/") || type == "text/html")
    }

    fun param(value: String, name: String): String? {
        val m = Regex("(?i)(?:^|;)\\s*" + Regex.escape(name) + "\\s*=\\s*(\"([^\"]*)\"|([^;\\s]+))").find(value) ?: return null
        return (m.groups[2]?.value ?: m.groups[3]?.value)?.trim()
    }

    private fun headers(s: String, from: Int, until: Int): Pair<Map<String, String>, Int> {
        val map = LinkedHashMap<String, String>()
        var i = from
        var key: String? = null
        while (i < until) {
            var e = s.indexOf('\n', i)
            if (e < 0 || e > until) e = until
            val line = s.substring(i, e).trimEnd('\r')
            i = e + 1
            if (line.isBlank()) break
            val k = key
            if ((line[0] == ' ' || line[0] == '\t') && k != null) {
                map[k] = map[k] + " " + line.trim()
            } else {
                val c = line.indexOf(':')
                if (c > 0) {
                    key = line.substring(0, c).trim().lowercase()
                    map[key] = line.substring(c + 1).trim()
                }
            }
        }
        return map to i.coerceAtMost(until)
    }

    private fun boundaryAt(s: String, mark: String, from: Int, until: Int): Int {
        var at = s.indexOf(mark, from)
        while (at in 0 until until) {
            if (at == 0 || s[at - 1] == '\n') return at
            at = s.indexOf(mark, at + 1)
        }
        return -1
    }

    private fun expand(s: String, headers: Map<String, String>, from: Int, until: Int, out: MutableList<Part>, depth: Int) {
        val type = headers["content-type"].orEmpty()
        val boundary = param(type, "boundary")
        if (type.trim().lowercase().startsWith("multipart/") && !boundary.isNullOrEmpty() && depth < 5) {
            val mark = "--$boundary"
            var at = boundaryAt(s, mark, from, until)
            while (at >= 0) {
                val after = at + mark.length
                if (s.startsWith("--", after)) break
                val nl = s.indexOf('\n', after)
                if (nl < 0 || nl >= until) break
                val start = nl + 1
                val next = boundaryAt(s, mark, start, until)
                var end = if (next < 0) until else next
                if (end > start && s[end - 1] == '\n') end--
                if (end > start && s[end - 1] == '\r') end--
                val (h, bodyAt) = headers(s, start, end)
                expand(s, h, bodyAt.coerceAtMost(end), end, out, depth + 1)
                at = next
            }
            return
        }
        out += Part(headers, decodeBody(s, from, until, headers["content-transfer-encoding"].orEmpty().trim().lowercase()))
    }

    private fun decodeBody(s: String, from: Int, until: Int, encoding: String): ByteArray = when (encoding) {
        "base64" -> base64(s.substring(from, until))
        "quoted-printable" -> quoted(s, from, until)
        else -> s.substring(from, until).toByteArray(Charsets.ISO_8859_1)
    }

    private fun hex(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'A'..'F' -> c - 'A' + 10
        in 'a'..'f' -> c - 'a' + 10
        else -> -1
    }

    private fun quoted(s: String, from: Int, until: Int): ByteArray {
        val out = ByteArrayOutputStream(until - from)
        var i = from
        while (i < until) {
            val c = s[i]
            if (c == '=') {
                var j = i + 1
                while (j < until && (s[j] == ' ' || s[j] == '\t')) j++
                if (j < until && s[j] == '\n') { i = j + 1; continue }
                if (j + 1 < until && s[j] == '\r' && s[j + 1] == '\n') { i = j + 2; continue }
                if (j >= until) { i = j; continue }
                if (i + 2 < until) {
                    val hi = hex(s[i + 1])
                    val lo = hex(s[i + 2])
                    if (hi >= 0 && lo >= 0) {
                        out.write(hi * 16 + lo)
                        i += 3
                        continue
                    }
                }
            }
            out.write(c.code and 0xFF)
            i++
        }
        return out.toByteArray()
    }

    fun parts(bytes: ByteArray): Pair<Map<String, String>, List<Part>> {
        val s = String(bytes, Charsets.ISO_8859_1)
        var from = 0
        if (s.startsWith("\u00EF\u00BB\u00BF")) from = 3
        while (from < s.length && s[from].isWhitespace()) from++
        val (top, bodyAt) = headers(s, from, s.length)
        val out = ArrayList<Part>()
        expand(s, top, bodyAt, s.length, out, 0)
        return top to out
    }

    private fun text(part: Part): String {
        val cs = Encodings.named(part.param("charset"))
        if (cs == null || Encodings.bom(part.body) != null) return Encodings.markup(part.body)
        if (cs == Charsets.UTF_8 && Encodings.utf8(part.body).let { it.bad > it.multi }) return Encodings.markup(part.body)
        return String(part.body, cs)
    }

    private fun norm(s: String): String {
        val t = s.trim().replace('\\', '/')
        val d = runCatching { java.net.URLDecoder.decode(t.replace("+", "%2B"), "UTF-8") }.getOrDefault(t)
        return d.lowercase()
    }

    private fun nameOf(s: String) = norm(s).substringBefore('#').substringBefore('?').trimEnd('/').substringAfterLast('/')

    fun read(file: File, fallbackTitle: String): RichDoc {
        val (top, parts) = parts(file.readBytes())
        val start = param(top["content-type"].orEmpty(), "start")?.removePrefix("<")?.removeSuffix(">")
        val root = top["snapshot-content-location"] ?: top["content-location"]
        val html = parts.filter { it.type == "text/html" || it.type == "application/xhtml+xml" }
        val main = start?.let { id -> parts.firstOrNull { it.id == id } }
            ?: root?.let { r -> html.firstOrNull { p -> p.location?.let { norm(it) } == norm(r) } }
            ?: html.firstOrNull()
            ?: throw NotABookException()
        val byLocation = HashMap<String, Part>()
        val byName = HashMap<String, Part>()
        val byId = HashMap<String, Part>()
        parts.forEach { p ->
            if (p === main) return@forEach
            p.location?.let { l ->
                byLocation.putIfAbsent(norm(l), p)
                nameOf(l).takeIf { it.isNotEmpty() }?.let { byName.putIfAbsent(it, p) }
            }
            p.id?.let { byId.putIfAbsent(it, p) }
        }
        val base = main.location?.replace('\\', '/')
        fun find(src: String): Part? {
            val s = Entities.unescape(src).trim()
            if (s.isEmpty()) return null
            if (s.startsWith("cid:", ignoreCase = true)) return byId[s.substring(4)]
            byLocation[norm(s)]?.let { return it }
            if (base != null) {
                val resolved = runCatching { URI(base.replace(" ", "%20")).resolve(s.replace('\\', '/').replace(" ", "%20")).toString() }.getOrNull()
                resolved?.let { r -> byLocation[norm(r)]?.let { return it } }
            }
            return byName[nameOf(s)]
        }
        val page = text(main)
        val css = Regex("(?is)<link\\b[^>]*>").findAll(page).mapNotNull { m ->
            val tag = m.value
            if (!Regex("(?i)rel\\s*=\\s*[\"']?stylesheet").containsMatchIn(tag)) return@mapNotNull null
            val href = Regex("(?i)href\\s*=\\s*[\"']([^\"']+)").find(tag)?.groupValues?.get(1) ?: return@mapNotNull null
            find(href)?.takeIf { it.type == "text/css" }?.let { text(it) }
        }.take(8).joinToString("\n")
        val doc = HtmlConverter.build(page, fallbackTitle, false, css) { src -> find(src)?.takeIf { !it.type.startsWith("text/") }?.body }
        if (!doc.hasText() && doc.imageCount() == 0) throw NotABookException()
        return doc
    }
}
