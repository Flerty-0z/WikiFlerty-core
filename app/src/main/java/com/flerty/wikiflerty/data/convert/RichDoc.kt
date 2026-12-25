package com.flerty.wikiflerty.data.convert

import com.flerty.wikiflerty.swap

import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.XHTML_END
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.esc
import com.flerty.wikiflerty.data.convert.EpubBuilder.Companion.xhtmlHead
import java.io.File

class Run(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val sup: Boolean = false,
    val sub: Boolean = false,
    val href: String? = null,
) {
    fun same(o: Run) = bold == o.bold && italic == o.italic && underline == o.underline && sup == o.sup && sub == o.sub && href == o.href

    fun with(text: String = this.text, bold: Boolean = this.bold) = Run(text, bold, italic, underline, sup, sub, href)
}

class TocItem(val title: String, val target: String, val depth: Int)

enum class Align { Start, Center, End }

sealed class Block {
    class Heading(val level: Int, val runs: List<Run>) : Block()
    class Para(val runs: List<Run>, val align: Align = Align.Start, val quote: Boolean = false) : Block()
    class Image(val href: String) : Block()
    object Break : Block()
    object Rule : Block()
    class Anchor(val id: String) : Block()
}

val List<Run>.plain: String get() = joinToString("") { it.text }

fun List<Run>.unbold(): List<Run> = map { it.with(bold = false) }

class LineBuilder {
    private val list = mutableListOf<Run>()
    private var tail: StringBuilder? = null

    val runs: MutableList<Run> get() {
        settle()
        return list
    }

    val isEmpty: Boolean get() = list.all { it.text.isBlank() } && (tail?.isBlank() ?: true)

    private fun settle() {
        val t = tail ?: return
        tail = null
        if (list.isNotEmpty()) list[list.lastIndex] = list.last().with(text = t.toString())
    }

    fun add(text: String, bold: Boolean = false, italic: Boolean = false, underline: Boolean = false, sup: Boolean = false, sub: Boolean = false, href: String? = null) {
        if (text.isEmpty()) return
        val last = list.lastOrNull()
        if (last != null && last.bold == bold && last.italic == italic && last.underline == underline && last.sup == sup && last.sub == sub && last.href == href) {
            (tail ?: StringBuilder(last.text).also { tail = it }).append(text)
        } else {
            settle()
            list += Run(text, bold, italic, underline, sup, sub, href)
        }
    }

    fun take(): List<Run> {
        settle()
        val out = mutableListOf<Run>()
        list.forEach { r ->
            var t = blanks.replace(r.text.replace('\u00a0', ' '), " ")
            if (t.startsWith(" ") && (out.isEmpty() || out.last().text.endsWith(" "))) t = t.substring(1)
            if (t.isNotEmpty()) out += r.with(text = t)
        }
        list.clear()
        while (out.isNotEmpty() && out.first().text.isBlank()) out.removeAt(0)
        while (out.isNotEmpty() && out.last().text.isBlank()) out.removeAt(out.lastIndex)
        if (out.isNotEmpty()) {
            val f = out.first()
            out[0] = f.with(text = f.text.trimStart())
            val l = out.last()
            out[out.lastIndex] = l.with(text = l.text.trimEnd())
        }
        return out.filter { it.text.isNotEmpty() }
    }

    private companion object {
        val blanks = Regex("[ \\t\\r\\n]+")
    }
}

object Entities {
    private val entity = Regex("&(#[xX][0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);")
    private const val TABLE = "nbsp160 iexcl161 cent162 pound163 curren164 yen165 brvbar166 sect167 uml168 copy169 ordf170 laquo171 not172 shy173 reg174 macr175 deg176 plusmn177 sup2178 sup3179 acute180 " +
        "micro181 para182 middot183 cedil184 sup1185 ordm186 raquo187 frac14188 frac12189 frac34190 iquest191 Agrave192 Aacute193 Acirc194 Atilde195 Auml196 Aring197 AElig198 " +
        "Ccedil199 Egrave200 Eacute201 Ecirc202 Euml203 Igrave204 Iacute205 Icirc206 Iuml207 ETH208 Ntilde209 Ograve210 Oacute211 Ocirc212 Otilde213 Ouml214 times215 Oslash216 " +
        "Ugrave217 Uacute218 Ucirc219 Uuml220 Yacute221 THORN222 szlig223 agrave224 aacute225 acirc226 atilde227 auml228 aring229 aelig230 ccedil231 egrave232 eacute233 ecirc234 " +
        "euml235 igrave236 iacute237 icirc238 iuml239 eth240 ntilde241 ograve242 oacute243 ocirc244 otilde245 ouml246 divide247 oslash248 ugrave249 uacute250 ucirc251 uuml252 " +
        "yacute253 thorn254 yuml255 OElig338 oelig339 Scaron352 scaron353 Yuml376 fnof402 circ710 tilde732 Alpha913 Beta914 Gamma915 Delta916 Epsilon917 Zeta918 Eta919 Theta920 " +
        "Iota921 Kappa922 Lambda923 Mu924 Nu925 Xi926 Omicron927 Pi928 Rho929 Sigma931 Tau932 Upsilon933 Phi934 Chi935 Psi936 Omega937 alpha945 beta946 gamma947 delta948 epsilon949 " +
        "zeta950 eta951 theta952 iota953 kappa954 lambda955 mu956 nu957 xi958 omicron959 pi960 rho961 sigmaf962 sigma963 tau964 upsilon965 phi966 chi967 psi968 omega969 thetasym977 " +
        "upsih978 piv982 ensp8194 emsp8195 thinsp8201 zwnj8204 zwj8205 lrm8206 rlm8207 ndash8211 mdash8212 lsquo8216 rsquo8217 sbquo8218 ldquo8220 rdquo8221 bdquo8222 dagger8224 " +
        "Dagger8225 bull8226 hellip8230 permil8240 prime8242 Prime8243 lsaquo8249 rsaquo8250 oline8254 frasl8260 euro8364 image8465 weierp8472 real8476 trade8482 alefsym8501 " +
        "larr8592 uarr8593 rarr8594 darr8595 harr8596 crarr8629 lArr8656 uArr8657 rArr8658 dArr8659 hArr8660 forall8704 part8706 exist8707 empty8709 nabla8711 isin8712 notin8713 " +
        "ni8715 prod8719 sum8721 minus8722 lowast8727 radic8730 prop8733 infin8734 ang8736 and8743 or8744 cap8745 cup8746 int8747 there48756 sim8764 cong8773 asymp8776 ne8800 " +
        "equiv8801 le8804 ge8805 sub8834 sup8835 nsub8836 sube8838 supe8839 oplus8853 otimes8855 perp8869 sdot8901 lceil8968 rceil8969 lfloor8970 rfloor8971 lang9001 rang9002 " +
        "loz9674 spades9824 clubs9827 hearts9829 diams9830"

    private val named: Map<String, String> = HashMap<String, String>().apply {
        TABLE.split(' ').forEach { e ->
            val at = e.length - e.reversed().indexOfFirst { !it.isDigit() }
            var k = at
            if (e.startsWith("frac")) k = 6
            if (e.startsWith("sup1") || e.startsWith("sup2") || e.startsWith("sup3") || e.startsWith("there4")) k = if (e.startsWith("there4")) 6 else 4
            put(e.substring(0, k), String(Character.toChars(e.substring(k).toInt())))
        }
        put("amp", "&")
        put("lt", "<")
        put("gt", ">")
        put("quot", "\"")
        put("apos", "'")
        put("nbsp", "\u00a0")
        put("shy", "")
        put("zwj", "")
        put("zwnj", "")
        put("thinsp", " ")
        put("ensp", " ")
        put("emsp", " ")
    }

    fun find(name: String): String? = when (name) {
        "shy" -> "\u00ad"
        "zwj" -> "\u200d"
        "zwnj" -> "\u200c"
        else -> named[name] ?: named[name.lowercase()]
    }

    fun unescape(s: String): String {
        if (s.indexOf('&') < 0) return s
        return entity.swap(s) { m ->
            val v = m.groupValues[1]
            when {
                v.startsWith("#x") || v.startsWith("#X") -> v.substring(2).toIntOrNull(16)?.let { code(it) } ?: m.value
                v.startsWith("#") -> v.substring(1).toIntOrNull()?.let { code(it) } ?: m.value
                else -> named[v] ?: named[v.lowercase()] ?: m.value
            }
        }
    }

    private fun code(c: Int): String? = runCatching { if (c in 1..0x10FFFF) String(Character.toChars(c)) else null }.getOrNull()
}

class RichDoc(var title: String, var authors: List<String> = emptyList(), var language: String? = null) {
    val blocks = mutableListOf<Block>()
    private val images = LinkedHashMap<String, Pair<String, Spool.Slice>>()
    var cover: String? = null
    var description: String? = null
    val toc = mutableListOf<TocItem>()

    fun addImage(data: ByteArray): String? {
        val (mime, ext) = imageType(data) ?: return null
        val href = "img/i${images.size + 1}.$ext"
        images[href] = mime to Spool.hold(data)
        return href
    }

    fun hasText(): Boolean = blocks.any { it is Block.Para || it is Block.Heading }

    fun imageCount(): Int = images.size

    fun write(target: File, identifier: String) {
        val text = blocks.asSequence().mapNotNull { (it as? Block.Para)?.runs?.plain ?: (it as? Block.Heading)?.runs?.plain }.take(400).joinToString(" ")
        val lang = language?.takeIf { it.isNotBlank() }?.substringBefore('-')?.lowercase()
            ?: if (Regex("[а-яё]", RegexOption.IGNORE_CASE).containsMatchIn(text)) "ru" else "en"
        val book = EpubBuilder(identifier, title.ifBlank { "Без названия" }, authors.filter { it.isNotBlank() }, lang)
        book.description = description
        images.forEach { (href, v) -> book.addImage(href, v.first, v.second, cover = href == cover) }
        var norm = normalize(blocks, true)
        val known = norm.mapNotNullTo(HashSet()) { (it as? Block.Anchor)?.id }
        val explicit = toc.filter { it.target in known && it.title.isNotBlank() && !noteText.matches(it.title.trim()) }.distinctBy { it.target to it.title }
        val manual = explicit.size >= 2
        fun cut() = if (manual) splitAt(norm, explicit.mapTo(HashSet()) { it.target }) else split(norm)
        var chapters = cut()
        if (headless && (manual || cover != null || chapters.any { it.title != null })) {
            norm = normalize(blocks, false)
            chapters = cut()
        }
        class Plan(val href: String, val chapter: Chapter, val blocks: List<Block>, val first: Boolean, val ci: Int)
        val plans = ArrayList<Plan>()
        var page = 0
        if (cover != null) {
            page++
            book.addPage("c0.xhtml", xhtmlHead(title, lang) + """<div class="cover"><img src="${esc(cover!!)}" alt=""/></div>""" + "\n" + XHTML_END)
        }
        chapters.forEachIndexed { ci, chapter ->
            chapter.blocks.chunked(700).forEachIndexed { pi, part ->
                page++
                plans += Plan("c$page.xhtml", chapter, part, pi == 0, ci)
            }
        }
        val where = HashMap<String, String>()
        val leading = HashSet<String>()
        plans.forEach { plan ->
            var content = false
            plan.blocks.forEach { b ->
                if (b is Block.Anchor) {
                    where.putIfAbsent(safeId(b.id), plan.href)
                    if (!content) leading += safeId(b.id)
                } else if (b !is Block.Break) content = true
            }
        }
        val resolve: (String) -> String? = { href ->
            when {
                href.startsWith("#") -> safeId(href.substring(1)).let { id -> where[id]?.let { f -> "$f#$id" } }
                href.startsWith("http://", true) || href.startsWith("https://", true) || href.startsWith("mailto:", true) -> href
                else -> null
            }
        }
        var anchor = 0
        plans.forEach { plan ->
            val chapter = plan.chapter
            val href = plan.href
            val html = StringBuilder(xhtmlHead(chapter.title ?: title, lang))
            if (!manual && plan.ci == 0 && plan.first && chapter.title == null && cover == null && !chapters.any { it.title != null }) {
                html.append("<h1>${esc(title)}</h1>\n")
            }
            var entry: TocEntry? = null
            if (!manual && plan.first && chapter.title != null) {
                entry = TocEntry(clean(chapter.title), href)
                book.toc += entry
            }
            val pending = ArrayList<String>()
            fun ids(): Pair<String, String> {
                if (pending.isEmpty()) return "" to ""
                val first = " id=\"${esc(pending[0])}\""
                val rest = pending.drop(1).joinToString("") { "<span id=\"${esc(it)}\"></span>" }
                pending.clear()
                return first to rest
            }
            plan.blocks.forEach { b ->
                when (b) {
                    is Block.Anchor -> safeId(b.id).let { if (it !in pending) pending += it }
                    is Block.Heading -> {
                        val level = b.level.coerceIn(1, 6)
                        if (!manual && b === chapter.head) {
                            val (id, extra) = ids()
                            html.append("<h2$id>").append(extra).append(render(b.runs.unbold(), resolve)).append("</h2>\n")
                        } else {
                            if (pending.isEmpty()) pending += "h${++anchor}"
                            val own = pending[0]
                            val (id, extra) = ids()
                            val tag = "h${(level + 1).coerceAtMost(6)}"
                            html.append("<$tag$id>").append(extra).append(render(b.runs.unbold(), resolve)).append("</$tag>\n")
                            val t = clean(b.runs.filter { it.href == null }.plain).take(120)
                            if (!manual && t.isNotEmpty() && level <= chapter.level + 1) {
                                val child = TocEntry(t, "$href#$own")
                                if (entry != null) entry.children += child else book.toc += child
                            }
                        }
                    }
                    is Block.Para -> {
                        val body = render(b.runs, resolve)
                        val style = when (b.align) {
                            Align.Center -> " style=\"text-align:center;text-indent:0\""
                            Align.End -> " style=\"text-align:right;text-indent:0\""
                            Align.Start -> ""
                        }
                        val (id, extra) = ids()
                        if (b.quote) html.append("<blockquote$id><p$style>$extra$body</p></blockquote>\n") else html.append("<p$id$style>$extra$body</p>\n")
                    }
                    is Block.Image -> {
                        val (id, extra) = ids()
                        html.append("<div class=\"image\"$id>$extra<img src=\"${esc(b.href)}\" alt=\"\"/></div>\n")
                    }
                    Block.Rule -> {
                        val (id, extra) = ids()
                        html.append("<p class=\"subtitle\"$id>$extra* * *</p>\n")
                    }
                    Block.Break -> Unit
                }
            }
            if (pending.isNotEmpty()) html.append(pending.joinToString("") { "<span id=\"${esc(it)}\"></span>" }).append('\n')
            html.append(XHTML_END)
            book.addPage(href, html.toString())
        }
        if (page == 0) book.addPage("c1.xhtml", xhtmlHead(title, lang) + "<h1>${esc(title)}</h1>\n" + XHTML_END)
        if (manual) {
            val stack = ArrayList<Pair<Int, TocEntry>>()
            explicit.forEach { item ->
                val id = safeId(item.target)
                val file = where[id] ?: return@forEach
                val link = if (id in leading) file else "$file#$id"
                val e = TocEntry(clean(item.title).take(160), link)
                while (stack.isNotEmpty() && stack.last().first >= item.depth) stack.removeAt(stack.lastIndex)
                if (stack.isEmpty()) book.toc += e else stack.last().second.children += e
                stack += item.depth to e
            }
        } else if (book.toc.isNotEmpty() && chapters.firstOrNull()?.title == null && chapters.first().blocks.any { it is Block.Para || it is Block.Image }) {
            book.toc.add(0, TocEntry("Начало", if (cover != null) "c2.xhtml" else "c1.xhtml"))
        }
        book.write(target)
    }

    private fun tidyPara(p: Block.Para): Block.Para? {
        val t = p.runs.plain
        val bare = t.trim()
        if (bare.length >= 40 && bare.none { it.isWhitespace() } && bare.all { it.code < 128 } && digits.containsMatchIn(bare) && !bare.contains("://")) return null
        if (parts.none { t.contains(it) }) return p
        val glued = joined.findAll(t).toList()
        if (glued.size < 5) return p
        val first = glued.first().range.first
        val stop = t.substring(0, first).indexOfLast { it == '.' || it == '!' || it == '?' || it == '…' }
        if (stop < 0) return null
        val keep = stop + 1
        val out = ArrayList<Run>()
        var at = 0
        for (r in p.runs) {
            if (at >= keep) break
            val take = minOf(r.text.length, keep - at)
            out += r.with(text = r.text.substring(0, take))
            at += r.text.length
        }
        return if (out.plain.isBlank()) null else Block.Para(out, p.align, p.quote)
    }

    private fun linkNotes(list: MutableList<Block>) {
        if (list.any { b -> (b as? Block.Para)?.runs?.any { it.href != null } == true }) return
        val number = Regex("^[\\[(]?(\\d{1,4})[\\])]?$")
        val lead = Regex("^[\\[(]?(\\d{1,4})[\\].)]\\s+\\S")
        val textOf = { b: Block -> (b as? Block.Heading)?.runs?.plain?.trim() ?: (b as? Block.Para)?.runs?.plain?.trim() }
        val head = list.indexOfLast { b -> b is Block.Heading && notesHead.matches(b.runs.plain.trim()) }
        val from = if (head >= 0) head + 1 else list.size / 2
        val targets = LinkedHashMap<String, Int>()
        for (i in from until list.size) {
            val t = textOf(list[i]) ?: continue
            val n = number.find(t)?.groupValues?.get(1) ?: (if (head >= 0) lead.find(t)?.groupValues?.get(1) else null) ?: continue
            targets.putIfAbsent(n, i)
        }
        if (targets.size < (if (head >= 0) 1 else 3)) return
        var linked = 0
        for (i in 0 until (if (head >= 0) head else from)) {
            val p = list[i] as? Block.Para ?: continue
            if (p.runs.none { it.sup }) continue
            var changed = false
            val runs = p.runs.map { r ->
                val n = if (r.sup && r.href == null) number.find(r.text.trim())?.groupValues?.get(1) else null
                if (n != null && n in targets) {
                    changed = true
                    Run(r.text, r.bold, r.italic, r.underline, r.sup, r.sub, "#note_$n")
                } else r
            }
            if (changed) {
                list[i] = Block.Para(runs, p.align, p.quote)
                linked++
            }
        }
        if (linked == 0) return
        targets.entries.sortedByDescending { it.value }.forEach { (n, at) ->
            val b = list[at]
            if (b is Block.Heading) list[at] = Block.Para(b.runs.unbold().map { it.with(bold = true) }, Align.Start)
            list.add(at, Block.Anchor("note_$n"))
        }
    }

    private fun clean(t: String) = spaces.replace(refs.replace(t, ""), " ").trim().ifEmpty { t.trim() }

    private fun splitAt(src: List<Block>, targets: Set<String>): List<Chapter> {
        val titles = toc.associate { it.target to it.title }
        val out = mutableListOf<Chapter>()
        var current = Chapter(null, null, 1, mutableListOf())
        fun content() = current.blocks.any { it is Block.Para || it is Block.Image || it is Block.Heading || it == Block.Rule }
        src.forEach { b ->
            when {
                b is Block.Anchor && b.id in targets -> {
                    if (content()) {
                        out += current
                        current = Chapter(titles[b.id], null, 1, mutableListOf())
                    } else if (current.title == null) {
                        current = Chapter(titles[b.id], null, 1, current.blocks)
                    }
                    current.blocks += b
                }
                b == Block.Break -> if (content()) {
                    out += current
                    current = Chapter(null, null, 1, mutableListOf())
                }
                else -> current.blocks += b
            }
        }
        if (content() || current.blocks.any { it is Block.Anchor }) out += current
        return out
    }

    private class Chapter(val title: String?, val head: Block.Heading?, val level: Int, val blocks: MutableList<Block>)

    private var headless = false

    private fun normalize(input: List<Block>, strip: Boolean): List<Block> {
        val src = input.toMutableList()
        val key = { s: String -> s.lowercase().filter { it.isLetterOrDigit() } }
        val first = src.indexOfFirst { it is Block.Heading || it is Block.Para }
        if (strip && first >= 0 && first < 3) {
            val b = src[first]
            val t = (b as? Block.Heading)?.runs?.plain ?: (b as? Block.Para)?.runs?.plain
            if (t != null && key(t) == key(title) && key(t).isNotEmpty()) {
                src.removeAt(first)
                headless = true
                val next = src.getOrNull(first)
                val nt = (next as? Block.Para)?.runs?.plain ?: (next as? Block.Heading)?.runs?.plain
                if (nt != null && authors.any { key(it) == key(nt) }) src.removeAt(first)
            }
        }
        val out = mutableListOf<Block>()
        src.forEach { b ->
            when (b) {
                is Block.Para -> {
                    val b = tidyPara(b) ?: return@forEach
                    val t = b.runs.plain.trim()
                    if (t.isEmpty()) return@forEach
                    if (stars.matches(t) && t.count { !it.isWhitespace() } in 1..12) out += Block.Rule else out += b
                }
                is Block.Heading -> {
                    val t = b.runs.plain.trim()
                    if (t.isEmpty()) return@forEach
                    if (stars.matches(t) && t.count { !it.isWhitespace() } in 1..12) out += Block.Rule else out += b
                }
                Block.Break -> if (out.lastOrNull() != Block.Break) out += b
                else -> out += b
            }
        }
        linkNotes(out)
        while (out.firstOrNull() == Block.Break) out.removeAt(0)
        while (out.lastOrNull() == Block.Break) out.removeAt(out.lastIndex)
        if (out.none { it is Block.Heading }) {
            var last = 0
            return out.map { b ->
                if (b is Block.Para && !b.quote) {
                    val t = b.runs.plain.trim()
                    if (t.length <= 80 && ChapterHeading.isHeading(t)) {
                        val n = ChapterHeading.number(t)
                        if (n == null || n == 1 || n == last + 1) {
                            if (n != null) last = n
                            return@map Block.Heading(1, b.runs)
                        }
                    }
                }
                b
            }
        }
        return out
    }

    private fun split(src: List<Block>): List<Chapter> {
        val headings = src.filterIsInstance<Block.Heading>()
        var level = headings.minOfOrNull { it.level } ?: 1
        if (headings.count { it.level == level } == 1 && headings.any { it.level > level }) {
            val next = headings.filter { it.level > level }.minOf { it.level }
            if (headings.count { it.level == next } >= 2) level = next
        }
        val out = mutableListOf<Chapter>()
        var current = Chapter(null, null, level, mutableListOf())
        fun push() {
            if (current.blocks.any { it !is Block.Break && it !is Block.Anchor } || current.title != null) out += current
        }
        src.forEach { b ->
            when {
                b is Block.Heading && b.level <= level -> {
                    val t = b.runs.plain.trim()
                    val real = current.blocks.filter { it !is Block.Anchor }
                    val onlyHeadings = real.isNotEmpty() && real.all { it is Block.Heading || it is Block.Image }
                    if (current.title != null && onlyHeadings && real.size <= 2 && real.none { it is Block.Image }) {
                        current.blocks += b
                    } else {
                        val carry = ArrayList<Block>()
                        while (current.blocks.lastOrNull() is Block.Anchor) carry.add(0, current.blocks.removeAt(current.blocks.lastIndex))
                        push()
                        current = Chapter(t.take(120), b, level, (carry + b).toMutableList())
                    }
                }
                b == Block.Break -> {
                    if (current.blocks.any { it is Block.Para || it is Block.Image }) {
                        push()
                        current = Chapter(null, null, level, mutableListOf())
                    }
                }
                else -> current.blocks += b
            }
        }
        push()
        var n = 0
        return out.map { c ->
            if (c.title != null || out.none { it.title != null }) c
            else {
                val first = c.blocks.firstOrNull { it is Block.Para } as? Block.Para
                val t = first?.runs?.plain?.trim()
                val looks = t != null && t.length in 2..80 && (first.align == Align.Center || first.runs.all { it.bold })
                if (looks) Chapter(t, null, c.level, c.blocks) else { n++; c }
            }
        }
    }

    companion object {
        private val digits = Regex("\\d{12,}")
        private val parts = listOf("Глава", "Часть", "Книга", "Chapter", "Part")
        private val joined = Regex("(?<=[\\p{L}\\d])(Глава|Часть|Книга|Chapter|Part)[\\s\\u00a0]?[0-9IVXLC]+")
        private val notesHead = Regex("(?i)^(сноски|примечания|комментарии|notes|footnotes|endnotes)$")
        private val stars = Regex("^[*·•\\-–—~#\\s]{3,}$")
        private val refs = Regex("\\s*[\\[(]\\d{1,4}[\\])]")
        private val spaces = Regex("\\s+")
        private val noteText = Regex("^[\\[({]?(\\d{1,4}|[*†‡]{1,3})[\\])}]?$")

        fun safeId(id: String): String {
            val t = buildString {
                id.forEach { c -> if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-' || c == '.') append(c) else append("_").append(Integer.toHexString(c.code)) }
            }
            return if (t.isEmpty() || t[0] !in 'A'..'Z' && t[0] !in 'a'..'z') "a$t" else t
        }

        private fun piece(r: Run): String {
            var s = esc(r.text)
            if (r.sup) s = "<sup>$s</sup>"
            if (r.sub) s = "<sub>$s</sub>"
            if (r.underline) s = "<u>$s</u>"
            if (r.italic) s = "<i>$s</i>"
            if (r.bold) s = "<b>$s</b>"
            return s
        }

        fun render(runs: List<Run>, resolve: ((String) -> String?)? = null): String = buildString {
            var i = 0
            while (i < runs.size) {
                val href = runs[i].href
                if (href == null) {
                    append(piece(runs[i]))
                    i++
                    continue
                }
                var j = i
                while (j < runs.size && runs[j].href == href) j++
                val group = runs.subList(i, j)
                val target = resolve?.invoke(href)
                if (target == null) group.forEach { append(piece(it)) }
                else {
                    val label = group.plain.trim()
                    val note = !target.contains("://") && !target.startsWith("mailto:") && (noteText.matches(label) || (label.length <= 6 && group.all { it.sup }))
                    append("<a href=\"").append(esc(target)).append('"')
                    if (note) append(" class=\"noteref\" epub:type=\"noteref\"")
                    append('>')
                    group.forEach { append(piece(it)) }
                    append("</a>")
                }
                i = j
            }
        }

        fun imageType(data: ByteArray): Pair<String, String>? {
            if (data.size < 12) return null
            fun b(i: Int) = data[i].toInt() and 0xFF
            return when {
                b(0) == 0xFF && b(1) == 0xD8 -> "image/jpeg" to "jpg"
                b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47 -> "image/png" to "png"
                b(0) == 0x47 && b(1) == 0x49 && b(2) == 0x46 -> "image/gif" to "gif"
                b(0) == 0x52 && b(1) == 0x49 && b(2) == 0x46 && b(3) == 0x46 && b(8) == 0x57 && b(9) == 0x45 && b(10) == 0x42 && b(11) == 0x50 -> "image/webp" to "webp"
                b(0) == 0x42 && b(1) == 0x4D -> "image/bmp" to "bmp"
                else -> {
                    val head = String(data, 0, minOf(data.size, 256), Charsets.ISO_8859_1)
                    if (head.contains("<svg")) "image/svg+xml" to "svg" else null
                }
            }
        }
    }
}
