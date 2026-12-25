package com.flerty.wikiflerty.corpus

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.flerty.wikiflerty.data.LibraryRepository
import com.flerty.wikiflerty.reader.BookSearch
import com.flerty.wikiflerty.reader.ChapterSplit
import com.flerty.wikiflerty.reader.ReadiumServices
import com.flerty.wikiflerty.reader.TextCount
import java.io.File
import java.io.StringReader
import javax.xml.parsers.SAXParserFactory
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.getOrElse
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CorpusTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val readium = ReadiumServices(context)

    private class PageText(val text: String, val ids: Set<String>, val images: List<String>)

    private val blocks = setOf("p", "div", "h1", "h2", "h3", "h4", "h5", "h6", "li", "td", "th", "tr", "blockquote", "section", "table", "ul", "ol", "body", "pre", "br", "nav")

    private val dtd = mapOf("nbsp" to 160, "laquo" to 171, "raquo" to 187, "mdash" to 8212, "ndash" to 8211, "hellip" to 8230, "copy" to 169, "shy" to 173)
        .entries.joinToString("") { "<!ENTITY ${it.key} \"&#${it.value};\">" }

    private fun strict(bytes: ByteArray): PageText {
        val sb = StringBuilder()
        val ids = HashSet<String>()
        val images = ArrayList<String>()
        val f = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        var skip = 0
        f.newSAXParser().parse(InputSource(bytes.inputStream()), object : DefaultHandler() {
            override fun startElement(uri: String?, local: String, q: String?, a: Attributes) {
                if (local in blocks) sb.append('\n')
                if (local == "script" || local == "style" || local == "head") skip++
                a.getValue("id")?.let { ids += it }
                if (local == "img") a.getValue("src")?.let { images += it }
            }
            override fun endElement(uri: String?, local: String, q: String?) {
                if (local in blocks) sb.append('\n')
                if (local == "script" || local == "style" || local == "head") skip--
            }
            override fun characters(ch: CharArray, start: Int, length: Int) { if (skip == 0) sb.append(ch, start, length) }
            override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
                InputSource(StringReader(if (publicId?.startsWith("-//W3C//DTD XHTML") == true) dtd else ""))
            override fun fatalError(e: org.xml.sax.SAXParseException) = throw e
        })
        return PageText(sb.toString(), ids, images)
    }

    private fun decoded(s: String) = runCatching { java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)

    class Result(val ok: Boolean, val state: String, val issues: List<String>, val ms: LinkedHashMap<String, Long>, val chars: Int, val parts: Int, val heap: Long)

    private suspend fun check(s: Sample, repo: LibraryRepository): Result {
        val issues = ArrayList<String>()
        val ms = LinkedHashMap<String, Long>()
        var t = System.nanoTime()
        fun lap(k: String) { val n = System.nanoTime(); ms[k] = (n - t) / 1_000_000; t = n }
        val got = repo.import(Uri.fromFile(s.file))
        lap("import")
        val book = got.getOrElse { e ->
            val m = e.message.orEmpty()
            if (s.expect != Expect.Graceful) issues += "import failed: ${e::class.simpleName} $m"
            else if (m.none { it in 'а'..'я' }) issues += "raw error: ${e::class.simpleName} $m"
            return Result(issues.isEmpty(), "refused: $m", issues, ms, 0, 0, 0)
        }
        val plan = s.plan
        val full = s.expect == Expect.Opens
        if (full && plan != null) {
            val namedTitle = s.fmt !in setOf(Fmt.Txt) && !(s.fmt == Fmt.Md && !s.file.readText().startsWith("---")) && !((s.fmt == Fmt.Cbz || s.fmt == Fmt.Cbr) && !ComicWriter.hasInfo(plan))
            if (namedTitle && Compare.norm(book.title) != Compare.norm(plan.title) && !(s.fmt == Fmt.Html || s.fmt == Fmt.Mht)) issues += "title: '${book.title}' vs '${plan.title}'"
            if (namedTitle && plan.authors.isNotEmpty() && Compare.norm(book.author) != Compare.norm(plan.authors.joinToString(", "))) issues += "author: '${book.author}' vs '${plan.authors.joinToString(", ")}'"
            val cover = plan.cover != null && s.fmt in setOf(Fmt.Epub, Fmt.Fb2, Fmt.Fb2Zip, Fmt.Mobi, Fmt.Azw3) || s.fmt == Fmt.Cbz || s.fmt == Fmt.Cbr
            if (cover && repo.coverFile(book)?.let { it.length() > 100 } != true) issues += "cover lost"
        }
        val file = repo.bookFile(book)
        val pub = readium.open(file, split = true).getOrElse {
            repo.delete(book)
            return Result(false, "open failed", listOf("open failed: ${it.message}"), ms, 0, 0, 0)
        }
        lap("open")
        var chars = 0
        val all = StringBuilder()
        val pages = LinkedHashMap<String, PageText>()
        try {
            if (pub.readingOrder.isEmpty()) issues += "empty reading order"
            var pics = 0
            pub.readingOrder.forEach { link ->
                val href = decoded(link.url().toString())
                val res = pub.get(link)
                val bytes = res?.read()?.getOrElse { null }
                res?.close()
                if (bytes == null) { if (s.expect != Expect.Graceful) issues += "unreadable: $href"; return@forEach }
                if (link.mediaType?.type == "image") { pics++; return@forEach }
                val html = link.mediaType?.isHtml == true && link.mediaType?.subtype == "html"
                val page = if (html) org.jsoup.Jsoup.parse(String(bytes)).let { d -> PageText(d.body().wholeText(), d.select("[id]").map { it.id() }.toSet(), d.select("img").map { it.attr("src") }) } else try { strict(bytes) } catch (e: Exception) {
                    issues += "not well-formed $href: ${e.message?.take(150)}"
                    return@forEach
                }
                chars += page.text.length
                pages[href] = page
                all.append(page.text).append('\n')
                TextCount.of(String(bytes))
                page.images.forEach { src ->
                    pics++
                    val target = link.url().resolve(Url(src) ?: return@forEach)
                    val img = pub.get(target)
                    val n = img?.length()?.getOrElse { 0L } ?: 0L
                    img?.close()
                    if (n <= 0 && full) issues += "image missing: $src in $href"
                }
            }
            lap("read")
            if (plan != null) {
                val d = Compare.run(plan.probes(), all.toString())
                if (d.missing > 0) issues += "text missing ${d.missing}/${d.total}: ${d.first}"
                if (full && d.moved > 0) issues += "text moved ${d.moved}/${d.total}: ${d.first}"
                if (d.doubled > 0) issues += "text doubled ${d.doubled}: ${d.first}"
                if (full && s.fmt !in setOf(Fmt.Txt, Fmt.Md)) {
                    val nd = Compare.run(plan.notes, all.toString())
                    if (nd.missing + nd.moved > 0) issues += "notes missing ${nd.missing}+${nd.moved}/${nd.total}: ${nd.first}"
                }
                val want = if (s.fmt == Fmt.Txt) 0 else if (s.fmt == Fmt.Rtf) plan.pics.count { it.mime == "image/png" } else plan.pics.size
                if (full && pics < want) issues += "images $pics of $want"
                if (full && s.fmt !in setOf(Fmt.Txt, Fmt.Cbz, Fmt.Cbr)) toc(plan, pub, pages, issues)
                if (full) {
                    search(plan, pub, issues)
                    lap("search")
                }
            }
            if (full) jumps(pub, issues)
            lap("jumps")
        } finally {
            pub.close()
            ChapterSplit.clear()
        }
        if (full && s.id.hashCode() % 5 == 0) {
            val again = repo.import(Uri.fromFile(s.file)).getOrNull()
            if (again?.id != book.id) issues += "second import makes a copy"
        }
        repo.delete(book)
        val rt = Runtime.getRuntime()
        return Result(issues.isEmpty(), "opened", issues, ms, chars, pages.size, (rt.totalMemory() - rt.freeMemory()) shr 20)
    }

    private fun flat(l: List<Link>): List<Link> = l.flatMap { listOf(it) + flat(it.children) }

    private fun toc(plan: Plan, pub: Publication, pages: Map<String, PageText>, issues: MutableList<String>) {
        val list = flat(pub.tableOfContents)
        var at = 0
        val titles = list.map { Compare.norm(it.title.orEmpty()) }
        val want = plan.chapters.map { Compare.norm(it.title) }.filter { it.isNotEmpty() }
        var lost = 0
        var sample = ""
        want.forEach { w ->
            val k = (at until titles.size).firstOrNull { titles[it] == w || (w.length > 110 && titles[it].isNotEmpty() && w.startsWith(titles[it].take(100))) }
            if (k == null) { lost++; if (sample.isEmpty()) sample = w } else at = k + 1
        }
        if (lost > 0) issues += "toc lost $lost/${want.size}: $sample"
        var dead = 0
        var deadSample = ""
        list.forEach { l ->
            val u = l.url().toString()
            val path = decoded(u.substringBefore('#'))
            val page = pages[path]
            val frag = decoded(u.substringAfter('#', ""))
            if (page == null || (frag.isNotEmpty() && frag !in page.ids)) { dead++; if (deadSample.isEmpty()) deadSample = u }
        }
        if (dead > 0) issues += "toc dead links $dead/${list.size}: $deadSample"
    }

    private suspend fun search(plan: Plan, pub: Publication, issues: MutableList<String>) {
        val all = plan.chapters.flatMap { it.pieces }.filterIsInstance<Piece.Para>()
        if (all.isEmpty()) return
        val mark = all[all.size * 2 / 3].text.substringBefore(' ')
        var hits = 0
        BookSearch.find(pub, mark, { _, _ -> null to null }) { h -> hits += h.count { it.after.startsWith(" ") }; true }
        if (hits < 1) issues += "search: '$mark' not found"
        var none = 0
        BookSearch.find(pub, "qqzzyyxx77", { _, _ -> null to null }) { h -> none += h.size; true }
        if (none > 0) issues += "search: absent text found"
    }

    private suspend fun jumps(pub: Publication, issues: MutableList<String>) {
        val hrefs = pub.readingOrder.map { it.url().toString() }.toSet()
        if (pub.positions().isEmpty()) issues += "no positions"
        var last = -1
        val order = pub.readingOrder.map { it.url().toString() }
        for (p in listOf(0.0, 0.1, 0.25, 0.5, 0.75, 0.9, 1.0)) {
            val loc = pub.locateProgression(p)
            if (loc == null) { issues += "jump $p fails"; continue }
            if (loc.href.toString() !in hrefs) issues += "jump $p leads outside"
            val k = order.indexOf(loc.href.toString())
            if (k < last) issues += "jump $p goes back"
            last = k
            val back = Locator.fromJSON(JSONObject(loc.toJSON().toString()))
            if (back?.href != loc.href || back.locations.progression != loc.locations.progression) issues += "locator not restored at $p"
        }
    }

    @Test
    fun corpus() {
        val fmt = System.getProperty("corpus.fmt")?.let { n -> Fmt.entries.first { it.name.equals(n, true) } }
        assumeTrue(fmt != null && fmt != Fmt.Pdf)
        val kind = System.getProperty("corpus.kind") ?: "valid"
        val from = System.getProperty("corpus.from")?.toInt() ?: 0
        val to = System.getProperty("corpus.to")?.toInt() ?: if (kind == "valid") Lab.VALID else Lab.BROKEN
        val dir = kotlin.io.path.createTempDirectory("corpus").toFile()
        val out = File(System.getProperty("corpus.out") ?: dir.path).apply { mkdirs() }
        val log = File(out, "${fmt!!.name.lowercase()}-$kind-$from.tsv").printWriter()
        log.println("id\tsha256\tbytes\tformat\ttraits\texpect\tstate\tok\timport\topen\tread\tsearch\tjumps\tchars\tpages\theapMB\tissues")
        val only = System.getProperty("corpus.only")?.split(',')?.map { it.toInt() }
        var bad = 0
        var n = 0
        val repo = LibraryRepository(context, readium)
        for (i in from until to) {
            if (only != null && i !in only) continue
            val s = if (kind == "valid") Lab.valid(fmt, i, dir, null) else Lab.broken(fmt, i, dir, null)
            val r = try {
                runBlocking { withTimeout(120_000) { check(s, repo) } }
            } catch (e: Throwable) {
                Result(false, "crash", listOf("crash ${e::class.qualifiedName}: ${e.message?.take(200)} @ ${e.stackTrace.firstOrNull { it.className.contains("flerty") }}"), LinkedHashMap(), 0, 0, 0)
            }
            n++
            if (!r.ok) { bad++; println("BAD ${s.id} [${s.traits}] ${r.issues.take(3).joinToString(" || ").take(500)}") }
            log.println(listOf(s.id, Lab.sha(s.file), s.file.length(), fmt.name, s.traits, s.expect, r.state.replace(Regex("\\s"), " "), r.ok, r.ms["import"] ?: "", r.ms["open"] ?: "", r.ms["read"] ?: "", r.ms["search"] ?: "", r.ms["jumps"] ?: "", r.chars, r.parts, r.heap, r.issues.joinToString(" || ").replace(Regex("\\s"), " ").take(600)).joinToString("\t"))
            log.flush()
            if (r.ok || System.getProperty("corpus.keep") == null) s.file.delete()
        }
        log.close()
        val left = File(context.filesDir, "books").listFiles().orEmpty().map { it.name } + File(context.filesDir, "covers").listFiles().orEmpty().map { it.name }
        if (left.isNotEmpty()) println("LEFT ${left.size} files: ${left.take(4)}")
        println("CORPUS $fmt $kind checked=$n bad=$bad")
        dir.deleteRecursively()
        assertEquals("$fmt $kind", 0, bad + left.size)
    }
}
