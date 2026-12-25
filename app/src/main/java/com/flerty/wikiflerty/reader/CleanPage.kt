package com.flerty.wikiflerty.reader

import com.flerty.wikiflerty.data.convert.Encodings
import com.flerty.wikiflerty.data.convert.Entities
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

internal object CleanPage {
    private val declared = Regex("^\\s*<\\?xml[^>]*\\?>")
    private val root = Regex("<html\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val head = Regex("<head\\b(?!er)[^>]*>", RegexOption.IGNORE_CASE)
    private val emptyHead = Regex("<head\\b(?!er)([^>]*?)/>", RegexOption.IGNORE_CASE)
    private val body = Regex("<body\\b", RegexOption.IGNORE_CASE)
    private val doctype = Regex("<!DOCTYPE[^>\\[]*(\\[.*?]\\s*)?>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val closedTag = Regex("<([a-zA-Z][\\w:.-]*)((?:\\s+[\\w:.-]+(?:\\s*=\\s*(?:\"[^\"<]*\"|'[^'<]*'|[^\\s\"'<>/]+))?)*)\\s*/>")
    private val void = setOf("br", "img", "hr", "meta", "link", "input", "col", "area", "base", "wbr", "source", "embed", "param", "track")
    private val prefix = Regex("[<\\s]/?([a-zA-Z][\\w-]*):[a-zA-Z]")
    private val factory by lazy { SAXParserFactory.newInstance().apply { isNamespaceAware = true } }
    private const val DEEP = 300
    private const val DECL = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
    private const val XHTML = "http://www.w3.org/1999/xhtml"
    private val spaces = mapOf(
        "epub" to "http://www.idpf.org/2007/ops",
        "xlink" to "http://www.w3.org/1999/xlink",
        "svg" to "http://www.w3.org/2000/svg",
        "m" to "http://www.w3.org/1998/Math/MathML",
        "mml" to "http://www.w3.org/1998/Math/MathML",
        "ssml" to "http://www.w3.org/2001/10/synthesis",
        "xsi" to "http://www.w3.org/2001/XMLSchema-instance",
    )

    fun looksLikePage(bytes: ByteArray): Boolean {
        val n = minOf(bytes.size, 2048)
        val s = StringBuilder(n)
        for (i in 0 until n) if (bytes[i] != 0.toByte()) s.append((bytes[i].toInt() and 0xFF).toChar())
        return s.contains("<html", true) || s.contains("<body", true)
    }

    fun fix(bytes: ByteArray): ByteArray {
        if (bytes.isEmpty()) return shell("").toByteArray(Charsets.UTF_8)
        val raw = Encodings.markup(bytes)
        val out = runCatching { fix(raw) }.getOrDefault(raw)
        return if (out === raw && Encodings.plainUtf8(bytes)) bytes else out.toByteArray(Charsets.UTF_8)
    }

    fun fix(source: String): String {
        var text = source
        val decl = declared.find(text)
        if (decl != null) {
            val v = decl.value.trim()
            val fine = decl.range.first == 0 && decl.value.length == v.length && (!v.contains("encoding") || Regex("encoding\\s*=\\s*[\"']utf-?8[\"']", RegexOption.IGNORE_CASE).containsMatchIn(v)) && !v.contains("standalone=\"no\"")
            if (!fine) text = DECL + text.substring(decl.range.last + 1)
        } else if (text.startsWith("\uFEFF") || text.firstOrNull()?.isWhitespace() == true) text = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        text = references(text)
        val bodyAt = text.indexOf("<body").let { if (it < 0) body.find(text)?.range?.first ?: -1 else it }
        val top = text.substring(0, if (bodyAt < 0) minOf(text.length, 20_000) else bodyAt)
        if (bodyAt < 0) return repair(text)
        var head0 = top
        if (head0.contains("<head", true) && emptyHead.containsMatchIn(head0)) head0 = emptyHead.replace(head0, "<head$1></head>")
        val dt = doctype.find(head0)
        if (dt != null && dt.groups[1] != null) head0 = head0.replaceRange(dt.range, "<!DOCTYPE html>")
        val tag = root.find(head0) ?: return repair(text)
        if (!tag.value.contains("xmlns=")) head0 = head0.replaceRange(tag.range, tag.value.dropLast(1) + " xmlns=\"$XHTML\">")
        if (head.find(head0) == null) {
            val at = root.find(head0)!!.range.last + 1
            head0 = head0.substring(0, at) + "<head></head>" + head0.substring(at)
        }
        if (head0 != top) text = head0 + text.substring(bodyAt)
        if (head0.contains("</head>", true) && !text.contains("</BODY>") && !text.contains("</P>") && strict(text)) return text
        return repair(text)
    }

    private fun shell(body: String) = "$DECL\n<!DOCTYPE html>\n<html xmlns=\"$XHTML\"><head><title></title></head><body>$body</body></html>"

    fun strict(text: String): Boolean = runCatching {
        synchronized(factory) { factory.newSAXParser() }.parse(InputSource(StringReader(text)), object : DefaultHandler() {
            private var depth = 0
            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: org.xml.sax.Attributes?) {
                if (Probe.mask and 16 == 0 && ++depth > DEEP) throw IllegalStateException()
            }
            override fun endElement(uri: String?, localName: String?, qName: String?) { depth-- }
            override fun resolveEntity(publicId: String?, systemId: String?): InputSource = InputSource(StringReader(""))
            override fun fatalError(e: org.xml.sax.SAXParseException) = throw e
            override fun skippedEntity(name: String?) = throw IllegalStateException()
        })
        true
    }.getOrDefault(false)

    private fun repair(source: String): String {
        val open = closedTag.replace(source) { m -> if (m.groupValues[1].lowercase() in void) m.value else "<${m.groupValues[1]}${m.groupValues[2]}></${m.groupValues[1]}>" }
        val doc = org.jsoup.Jsoup.parse(declared.replaceFirst(open, ""))
        doc.outputSettings().syntax(org.jsoup.nodes.Document.OutputSettings.Syntax.xml).escapeMode(org.jsoup.nodes.Entities.EscapeMode.xhtml).prettyPrint(false).charset(Charsets.UTF_8)
        val html = doc.selectFirst("html") ?: return shell("")
        html.attr("xmlns", XHTML)
        doc.head()
        flatten(doc.body())
        var out = html.outerHtml()
        val missing = LinkedHashSet<String>()
        prefix.findAll(out).forEach { m -> m.groupValues[1].let { p -> if (p != "xml" && p != "xmlns" && !out.contains("xmlns:$p=")) missing += p } }
        if (missing.isNotEmpty()) {
            val extra = missing.joinToString("") { " xmlns:$it=\"${spaces[it] ?: "urn:$it"}\"" }
            out = out.replaceFirst("<html", "<html$extra")
        }
        out = emptyHead.replace(out, "<head$1></head>")
        val result = "$DECL\n<!DOCTYPE html>\n$out"
        if (strict(result)) return result
        val safe = StringBuilder()
        doc.body().select("h1,h2,h3,h4,h5,h6,p,li,td,th,div,blockquote,pre,img").forEach { e ->
            when {
                e.tagName() == "img" -> safe.append("<div><img src=\"").append(escape(e.attr("src"))).append("\" alt=\"\"/></div>")
                else -> e.ownText().takeIf { it.isNotBlank() }?.let { _ -> if (e.parents().none { p -> p.tagName() in inlineOwners }) safe.append("<p>").append(escape(e.text())).append("</p>") }
            }
        }
        return shell(safe.toString())
    }

    private fun flatten(body: org.jsoup.nodes.Element) {
        val extra = ArrayList<org.jsoup.nodes.Element>()
        org.jsoup.select.NodeTraversor.traverse({ node, depth -> if (depth > DEEP / 3 && node is org.jsoup.nodes.Element && node.tagName() in wrappers) extra.add(node) }, body)
        extra.asReversed().forEach { it.unwrap() }
    }

    private val wrappers = setOf("div", "span", "section", "article", "font", "center", "blockquote", "main")

    private val inlineOwners = setOf("p", "li", "td", "th", "blockquote", "pre", "h1", "h2", "h3", "h4", "h5", "h6")

    private fun escape(s: String) = buildString(s.length) {
        s.forEach { c -> when (c) { '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); else -> append(c) } }
    }

    private fun legal(c: Int) = c == 9 || c == 10 || c == 13 || c in 0x20..0xD7FF || c in 0xE000..0xFFFD || c in 0x10000..0x10FFFF

    private fun references(s: String): String {
        var out: StringBuilder? = null
        var copied = 0
        var i = 0
        val n = s.length
        fun swap(from: Int, to: Int, with: String) {
            val o = out ?: StringBuilder(n + 256).also { out = it }
            o.append(s, copied, from).append(with)
            copied = to
        }
        while (i < n) {
            val c = s[i]
            when {
                c == '<' && s.startsWith("<![CDATA[", i) -> {
                    val end = s.indexOf("]]>", i)
                    i = if (end < 0) n else end + 3
                }
                c == '<' && s.startsWith("<!--", i) -> {
                    val end = s.indexOf("-->", i)
                    i = if (end < 0) n else end + 3
                }
                c == '&' -> {
                    var e = i + 1
                    while (e < n && e - i < 34 && (s[e].isLetterOrDigit() || s[e] == '#')) e++
                    val name = s.substring(i + 1, e)
                    if (e < n && s[e] == ';' && name.isNotEmpty()) {
                        when {
                            name == "amp" || name == "lt" || name == "gt" || name == "quot" || name == "apos" -> Unit
                            name[0] == '#' -> {
                                val code = if (name.length > 2 && (name[1] == 'x' || name[1] == 'X')) name.substring(2).toIntOrNull(16) else name.substring(1).toIntOrNull()
                                if (code == null) swap(i, i + 1, "&amp;")
                                else if (!legal(code)) swap(i, e + 1, if (code in 128..159) windows(code) else "")
                                else if (code in 128..159) swap(i, e + 1, windows(code))
                                else if (name[1] == 'X') swap(i, e + 1, "&#$code;")
                            }
                            else -> {
                                val v = Entities.find(name)
                                if (v != null) swap(i, e + 1, v) else swap(i, i + 1, "&amp;")
                            }
                        }
                        i = e + 1
                    } else {
                        swap(i, i + 1, "&amp;")
                        i++
                    }
                }
                c.code < 0x20 && c != '\n' && c != '\r' && c != '\t' -> { swap(i, i + 1, ""); i++ }
                c.isHighSurrogate() -> if (i + 1 < n && s[i + 1].isLowSurrogate()) i += 2 else { swap(i, i + 1, ""); i++ }
                c.isLowSurrogate() || c == '\uFFFE' || c == '\uFFFF' -> { swap(i, i + 1, ""); i++ }
                else -> i++
            }
        }
        val o = out ?: return s
        o.append(s, copied, n)
        return o.toString()
    }

    private fun windows(code: Int): String = runCatching { String(byteArrayOf(code.toByte()), charset("windows-1252")) }.getOrDefault("")
}
