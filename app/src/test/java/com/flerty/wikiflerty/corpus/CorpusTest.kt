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

    class Result(val ok: Boolean, val state: String, val issues: List<String>, val ms: LinkedHashMap<String, Long>, val chars: Int, val parts: Int, val heap: Long, val print: String = "")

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
            val cover = s.traits != "big" && plan.cover != null && s.fmt in setOf(Fmt.Epub, Fmt.Fb2, Fmt.Fb2Zip, Fmt.Mobi, Fmt.Azw3) || s.fmt == Fmt.Cbz || s.fmt == Fmt.Cbr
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
                val d = Compare.run(plan.probes(), all)
                if (d.missing > 0) issues += "text missing ${d.missing}/${d.total}: ${d.first}"
                if (full && d.moved > 0) issues += "text moved ${d.moved}/${d.total}: ${d.first}"
                if (d.doubled > 0) issues += "text doubled ${d.doubled}: ${d.first}"
                if (full && s.fmt !in setOf(Fmt.Txt, Fmt.Md)) {
                    val nd = Compare.run(plan.notes, all)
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
        return Result(issues.isEmpty(), "opened", issues, ms, chars, pages.size, (rt.totalMemory() - rt.freeMemory()) shr 20, book.fingerprint.orEmpty().take(16))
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
        val to = System.getProperty("corpus.to")?.toInt() ?: if (kind == "valid") Lab.VALID else if (kind == "big") Lab.ladder.size else Lab.BROKEN
        val dir = kotlin.io.path.createTempDirectory("corpus").toFile()
        val out = File(System.getProperty("corpus.out") ?: dir.path).apply { mkdirs() }
        val log = File(out, "${fmt!!.name.lowercase()}-$kind-$from.tsv").printWriter()
        log.println("id\tsha256\tbytes\tformat\ttraits\texpect\tstate\tok\timport\topen\tread\tsearch\tjumps\tchars\tpages\theapMB\tprint\tissues")
        val only = System.getProperty("corpus.only")?.split(',')?.map { it.toInt() }
        var bad = 0
        var n = 0
        val repo = LibraryRepository(context, readium)
        for (i in from until to) {
            if (only != null && i !in only) continue
            val s = when (kind) { "valid" -> Lab.valid(fmt, i, dir, null); "big" -> Lab.big(fmt, i, dir, null) ?: continue; else -> Lab.broken(fmt, i, dir, null) }
            val r = try {
                runBlocking { withTimeout(if (kind == "big") 600_000 else 120_000) { check(s, repo) } }
            } catch (e: Throwable) {
                Result(false, "crash", listOf("crash ${e::class.qualifiedName}: ${e.message?.take(200)} @ ${e.stackTrace.firstOrNull { it.className.contains("flerty") }}"), LinkedHashMap(), 0, 0, 0)
            }
            n++
            if (!r.ok) { bad++; println("BAD ${s.id} [${s.traits}] ${r.issues.take(3).joinToString(" || ").take(500)}") }
            log.println(listOf(s.id, Lab.sha(s.file), s.file.length(), fmt.name, s.traits, s.expect, r.state.replace(Regex("\\s"), " "), r.ok, r.ms["import"] ?: "", r.ms["open"] ?: "", r.ms["read"] ?: "", r.ms["search"] ?: "", r.ms["jumps"] ?: "", r.chars, r.parts, r.heap, r.print, r.issues.joinToString(" || ").replace(Regex("\\s"), " ").take(600)).joinToString("\t"))
            log.flush()
            if (kind == "big") println("CORPUS BIG ${s.id} ${s.file.length() shr 20}MB ${r.state} ${r.ms} heap=${r.heap}")
            s.file.delete()
        }
        log.close()
        val left = File(context.filesDir, "books").listFiles().orEmpty().map { it.name } + File(context.filesDir, "covers").listFiles().orEmpty().map { it.name }
        if (left.isNotEmpty()) println("LEFT ${left.size} files: ${left.take(4)}")
        println("CORPUS $fmt $kind checked=$n bad=$bad")
        dir.deleteRecursively()
        assertEquals("$fmt $kind", 0, bad + left.size)
    }

    private fun words(s: String) = Regex("[\\p{L}\\p{N}]+").findAll(s.lowercase()).map { it.value }.toList()

    @Test
    fun pdf() {
        assumeTrue(System.getProperty("corpus.fmt").equals("Pdf", true))
        val font = Ttf(context.assets.open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf").use { it.readBytes() })
        val kind = System.getProperty("corpus.kind") ?: "valid"
        val from = System.getProperty("corpus.from")?.toInt() ?: 0
        val to = System.getProperty("corpus.to")?.toInt() ?: when (kind) { "valid" -> Lab.VALID; "big" -> Lab.ladder.size; else -> Lab.BROKEN }
        val dir = kotlin.io.path.createTempDirectory("pdf").toFile()
        val out = File(System.getProperty("corpus.out") ?: dir.path).apply { mkdirs() }
        val only = System.getProperty("corpus.only")?.split(',')?.map { it.toInt() }
        val log = File(out, "pdf-$kind-$from.tsv").printWriter()
        log.println("id\tsha256\tbytes\tformat\ttraits\texpect\tstate\tok\timport\topen\tread\tsearch\tjumps\tchars\tpages\theapMB\tprint\tissues")
        var bad = 0
        var n = 0
        for (i in from until to) {
            if (only != null && i !in only) continue
            val s = when (kind) { "valid" -> Lab.valid(Fmt.Pdf, i, dir, font); "big" -> Lab.big(Fmt.Pdf, i, dir, font) ?: continue; else -> Lab.broken(Fmt.Pdf, i, dir, font) }
            val target = File(dir, "o.epub")
            val issues = ArrayList<String>()
            val t = System.nanoTime()
            var state = "opened"
            var chars = 0
            var parts = 0
            try {
                val r = com.flerty.wikiflerty.data.convert.PdfTextConverter.convert(context, s.file, target, "Книга", "id$i")
                if (r == null) {
                    state = "no text"
                    if (kind == "valid" && s.plan!!.probes().sumOf { it.length } > 700) issues += "no text"
                } else runBlocking {
                    val pub = readium.open(target, split = true).getOrThrow()
                    val sb = StringBuilder()
                    pub.readingOrder.forEach { l -> pub.get(l)?.read()?.getOrElse { null }?.let { b -> try { sb.append(strict(b).text).append('\n') } catch (e: Exception) { issues += "not well-formed ${l.url()}: ${e.message}" } } }
                    chars = sb.length
                    parts = pub.readingOrder.size
                    s.plan?.let { p ->
                        val d = Compare.run(p.probes().map { font.keep(it).replace(Regex("\\s*z$"), "") }, sb.toString(), loose = true)
                        if (d.missing > 0) issues += "text missing ${d.missing}/${d.total}: ${d.first}"
                        if (d.moved > 0) issues += "text moved ${d.moved}/${d.total}: ${d.first}"
                        if (d.doubled > 0) issues += "text doubled ${d.doubled}: ${d.first}"
                    }
                    pub.close()
                    ChapterSplit.clear()
                }
            } catch (e: Throwable) {
                state = "error ${e::class.simpleName}"
                if (kind == "valid" || e is Error) issues += "crash ${e::class.simpleName}: ${e.message?.take(160)} @ ${e.stackTrace.firstOrNull { it.className.contains("flerty") }}"
            }
            val ms = (System.nanoTime() - t) / 1_000_000
            n++
            if (kind == "big") println("CORPUS BIG ${s.id} ${s.file.length() shr 20}MB $state {import=$ms} pages=$parts")
            if (issues.isNotEmpty()) { bad++; println("BAD ${s.id} [${s.traits}] ${ms}ms ${issues.take(3).joinToString(" || ").take(500)}") }
            log.println(listOf(s.id, Lab.sha(s.file), s.file.length(), "Pdf", s.traits, s.expect, state, issues.isEmpty(), ms, "", "", "", "", chars, parts, "", "", issues.joinToString(" || ").replace(Regex("\\s"), " ").take(600)).joinToString("\t"))
            log.flush()
            s.file.delete()
            target.delete()
        }
        log.close()
        println("CORPUS Pdf $kind checked=$n bad=$bad")
        assertEquals(0, bad)
    }

    @Test
    fun guard() {
        assumeTrue(System.getProperty("corpus.fmt") == null && System.getProperty("corpus.dir") == null)
        val repo = LibraryRepository(context, readium)
        val dir = kotlin.io.path.createTempDirectory("guard").toFile()
        val picks = listOf(0, 1, 2, 4, 5, 6, 7, 8, 9, 12, 17, 18, 19, 24, 49, 78, 88)
        val wrong = ArrayList<String>()
        fun run(s: Sample) {
            val r = try {
                runBlocking { withTimeout(60_000) { check(s, repo) } }
            } catch (e: Throwable) {
                Result(false, "crash", listOf(e.toString()), LinkedHashMap(), 0, 0, 0)
            }
            if (!r.ok) wrong += s.id + " " + s.traits + " " + r.issues.take(2)
            s.file.delete()
        }
        Fmt.entries.filter { it != Fmt.Pdf }.forEach { f ->
            picks.forEach { run(Lab.valid(f, it, dir, null)) }
            for (i in 0 until 40) run(Lab.broken(f, i, dir, null))
        }
        assertEquals(emptyList<String>(), wrong)
        assertEquals(0, File(context.filesDir, "books").listFiles().orEmpty().size)
    }

    private fun imported(name: String, bytes: ByteArray, look: suspend (com.flerty.wikiflerty.data.Book, Publication, String) -> Unit) = runBlocking {
        val repo = LibraryRepository(context, readium)
        val f = File(kotlin.io.path.createTempDirectory("one").toFile(), name).apply { writeBytes(bytes) }
        val book = repo.import(Uri.fromFile(f)).getOrThrow()
        val pub = readium.open(repo.bookFile(book), split = true).getOrThrow()
        look(book, pub, pub.readingOrder.map { strict(pub.get(it)!!.read().getOrElse { null }!!).text }.joinToString("\n"))
        pub.close()
        repo.delete(book)
    }

    @Test
    fun libraryOutlivesBrokenFile() = runBlocking {
        val dir = kotlin.io.path.createTempDirectory("safe").toFile()
        val s = Lab.valid(Fmt.Fb2, 1, dir, null)
        val repo = LibraryRepository(context, readium)
        val book = repo.import(Uri.fromFile(s.file)).getOrThrow()
        repo.flush()
        repo.setStatus(book.id, com.flerty.wikiflerty.data.ReadStatus.Planned)
        repo.flush()
        val file = File(context.filesDir, "library.json")
        for (damage in listOf("", "\u0000\u0000\u0000\u0000", "{\"version\":1,\"books\":[{\"id\":\"")) {
            file.writeText(damage)
            org.junit.Assert.assertTrue(LibraryRepository(context, readium).books.value.any { it.id == book.id })
        }
        file.delete()
        org.junit.Assert.assertTrue(LibraryRepository(context, readium).books.value.any { it.id == book.id })
        repo.delete(book)
        repo.flush()
    }

    @Test
    fun chapterBlocksAreNotHeadings() {
        val body = (1..6).joinToString("") { c -> "<div class=\"chapter\"><h2>Глава $c</h2>" + (1..30).joinToString("") { "<p>Абзац $it главы $c, обычный текст книги.</p>" } + "</div>" }
        imported("book.html", "<html><head><title>Книга</title></head><body>$body</body></html>".toByteArray()) { _, pub, text ->
            assertEquals(6, flat(pub.tableOfContents).size)
            assertEquals(1, Regex("Абзац 17 главы 4,").findAll(text).count())
        }
    }

    @Test
    fun oneBadByteKeepsRussianText() {
        val t = (1..200).joinToString("\n\n") { "Абзац $it: ёлка, снег и долгая дорога домой." }.toByteArray()
        t[5000] = 0xFF.toByte()
        imported("book.txt", t) { _, _, text -> org.junit.Assert.assertTrue(text.contains("Абзац 150: ёлка, снег")) }
    }

    @Test
    fun deepNestingIsFlattened() {
        val page = "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>x</title></head><body>" + "<div>".repeat(3000) + "<p>Текст <b>главы</b></p>" + "</div>".repeat(3000) + "<p>Конец</p></body></html>"
        val out = String(com.flerty.wikiflerty.reader.CleanPage.fix(page.toByteArray()))
        org.junit.Assert.assertTrue(out.contains("<b>главы</b>") && out.contains("<p>Конец</p>") && Regex("<div>").findAll(out).count() < 300)
    }

    @Test
    fun chineseEuroSign() {
        val gb = java.nio.charset.Charset.forName("GB18030")
        val b = "价格".toByteArray(gb) + byteArrayOf(0x80.toByte()) + "100 元，書€".toByteArray(gb)
        assertEquals("价格€100 元，書€", com.flerty.wikiflerty.data.convert.Encodings.read(b, gb))
    }

    @Test
    fun cutEpubStillOpens() {
        val dir = kotlin.io.path.createTempDirectory("cut").toFile()
        val s = Lab.valid(Fmt.Epub, 3, dir, null)
        val all = s.file.readBytes()
        imported("cut.epub", all.copyOf(all.size * 7 / 10)) { _, pub, text ->
            org.junit.Assert.assertTrue(pub.readingOrder.size > 2)
            org.junit.Assert.assertTrue(text.length > 5000)
        }
    }

    @Test
    fun coverFromFirstPageAndHugeCover() {
        val r = kotlin.random.Random(5)
        fun epub(meta: Boolean, w: Int, h: Int): ByteArray {
            val f = File(kotlin.io.path.createTempDirectory("cov").toFile(), "a.epub")
            ZipBox(f).use { z ->
                z.store("mimetype", "application/epub+zip".toByteArray())
                z.put("META-INF/container.xml", "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"c.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>")
                z.put("c.opf", "<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"2.0\" unique-identifier=\"u\"><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"u\">$w$meta</dc:identifier><dc:title>Книга $w $meta</dc:title>${if (meta) "<meta name=\"cover\" content=\"i\"/>" else ""}</metadata><manifest><item id=\"i\" href=\"img/front one.png\" media-type=\"image/png\"/><item id=\"a\" href=\"a.xhtml\" media-type=\"application/xhtml+xml\"/><item id=\"b\" href=\"b.xhtml\" media-type=\"application/xhtml+xml\"/></manifest><spine><itemref idref=\"a\"/><itemref idref=\"b\"/></spine></package>")
                z.put("img/front one.png", Images.png(r, w, h, false))
                z.put("a.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>a</title></head><body><div><img src=\"img/front%20one.png\" alt=\"\"/></div></body></html>")
                z.put("b.xhtml", "<html xmlns=\"http://www.w3.org/1999/xhtml\"><head><title>b</title></head><body><p>Текст книги, вполне обычный.</p></body></html>")
            }
            return f.readBytes()
        }
        for ((meta, w, h) in listOf(Triple(false, 300, 450), Triple(true, 300, 450), Triple(true, 6000, 9000))) {
            imported("cover.epub", epub(meta, w, h)) { book, _, _ -> org.junit.Assert.assertNotNull("cover $meta $w", book.coverFileName) }
        }
    }

    @Test
    fun setupRunsOnce() {
        val dir = kotlin.io.path.createTempDirectory("boot").toFile()
        val s = Lab.valid(Fmt.Epub, 2, dir, null)
        runBlocking {
            val pub = readium.open(s.file, split = true).getOrThrow()
            val html = String(pub.get(pub.readingOrder[0])!!.read().getOrElse { null }!!)
            assertEquals(1, Regex("wf-boot'\\;|id='wf-boot'|st\\.id='wf-boot'").findAll(html).count())
            pub.close()
        }
    }

    @Test
    fun placesSurviveLayoutChange() {
        val dir = kotlin.io.path.createTempDirectory("place").toFile()
        val s = Lab.valid(Fmt.Epub, 3, dir, null)
        runBlocking {
            val pub = readium.open(s.file, split = true).getOrThrow()
            val order = pub.readingOrder.map { it.url().toString() }
            fun at(href: String, total: Double?) = org.readium.r2.shared.publication.Locator(
                href = org.readium.r2.shared.util.Url(href)!!,
                mediaType = org.readium.r2.shared.util.mediatype.MediaType.XHTML,
                locations = org.readium.r2.shared.publication.Locator.Locations(progression = 0.3, totalProgression = total),
            )
            val gone = ChapterSplit.settle(pub, at("moved/away.xhtml", 0.5), 0.1)
            assertEquals(0.5, gone.locations.totalProgression ?: -1.0, 0.05)
            val byBook = ChapterSplit.settle(pub, at("moved/away.xhtml", null), 0.8)
            assertEquals(0.8, byBook.locations.totalProgression ?: -1.0, 0.05)
            val kept = at(order[2], 0.9)
            assertEquals(kept, ChapterSplit.settle(pub, kept, 0.1))
            val dot = order[2].lastIndexOf('.')
            assertEquals(order[2], ChapterSplit.fix(at(order[2].substring(0, dot) + ".wfp7" + order[2].substring(dot), 0.4))!!.href.toString())
            pub.close()
        }
    }

    @Test
    fun sameBookFindsItsNotes() {
        fun book(id: String, title: String, author: String, fp: String) = com.flerty.wikiflerty.data.Book(id, title, author, "$id.epub", null, 0, null, 0.0, null, fingerprint = fp)
        fun away(fp: String, title: String, author: String) = com.flerty.wikiflerty.sync.ForeignBook(fp, title, author, 0.5, null, 1)
        val here = listOf(book("a", "Дом", "Автор", "n1"), book("b", "Лес", "", "n2"), book("c", "Река", "Автор", "same"), book("d", "Том", "Автор", "n4"))
        val there = listOf(away("o1", "Дом", "автор"), away("o2", "Лес", ""), away("same", "Река", "Автор"), away("o4", "Том", "Автор"), away("o5", "Том", "Автор"))
        assertEquals(mapOf("o1" to "a"), com.flerty.wikiflerty.sync.Backup.twins(here, there))
    }

    @Test
    fun dump() {
        val to = System.getProperty("corpus.dump")
        assumeTrue(to != null)
        val dir = File(to!!).apply { mkdirs() }
        for (f in System.getProperty("corpus.fmt").split(',')) {
            val fmt = Fmt.entries.first { it.name.equals(f, true) }
            System.getProperty("corpus.only").split(',').forEach { Lab.valid(fmt, it.toInt(), dir, null) }
        }
    }

    @Test
    fun outside() {
        val root = System.getProperty("corpus.dir")?.takeIf { it.isNotEmpty() }?.let { File(it) }
        assumeTrue(root != null && root.isDirectory)
        val repo = LibraryRepository(context, readium)
        var bad = 0
        var n = 0
        root!!.walkTopDown().filter { it.isFile && it.extension in setOf("epub", "fb2", "txt", "html", "md", "docx", "odt", "rtf", "mobi", "azw3", "cbz", "cbr", "mht") }.sortedBy { it.path }.forEach { f ->
            n++
            val issues = ArrayList<String>()
            val t = System.nanoTime()
            var info = ""
            try {
                runBlocking {
                    withTimeout(240_000) {
                        val book = repo.import(Uri.fromFile(f)).getOrThrow()
                        val took = (System.nanoTime() - t) / 1_000_000
                        val pub = readium.open(repo.bookFile(book), split = true).getOrThrow()
                        val all = StringBuilder()
                        val pages = LinkedHashMap<String, PageText>()
                        pub.readingOrder.forEach { link ->
                            val bytes = pub.get(link)?.read()?.getOrElse { null }
                            if (bytes == null) issues += "unreadable ${link.url()}" else if (link.mediaType?.type != "image") {
                                val page = try { strict(bytes) } catch (e: Exception) { issues += "not well-formed ${link.url()}: ${e.message?.take(120)}"; null }
                                if (page != null) {
                                    pages[decoded(link.url().toString())] = page
                                    all.append(page.text).append('\n')
                                    var lost = 0
                                    page.images.forEach { src -> Url(src)?.let { u -> if ((pub.get(link.url().resolve(u))?.length()?.getOrElse { 0L } ?: 0L) <= 0) lost++ } }
                                    if (lost > 0) issues += "images lost $lost in ${link.url()}"
                                }
                            }
                        }
                        var dead = 0
                        flat(pub.tableOfContents).forEach { l ->
                            val u = l.url().toString()
                            val p = pages[decoded(u.substringBefore('#'))]
                            val frag = decoded(u.substringAfter('#', ""))
                            if (p == null || (frag.isNotEmpty() && frag !in p.ids)) dead++
                        }
                        if (dead > 0) issues += "toc dead $dead/${flat(pub.tableOfContents).size}"
                        val m = Regex("^([a-z0-9]+)-v(\\d{3})").find(f.name)
                        if (m != null) {
                            val fmt = Fmt.entries.first { it.name.equals(m.groupValues[1], true) }
                            val plan = Lab.plan(fmt, m.groupValues[2].toInt())
                            val d = Compare.run(plan.probes(), all.toString(), loose = true)
                            if (d.missing > 0) issues += "text missing ${d.missing}/${d.total}: ${d.first}"
                            if (d.moved > 0) issues += "text moved ${d.moved}/${d.total}: ${d.first}"
                            if (d.doubled > 0) issues += "text doubled ${d.doubled}: ${d.first}"
                        } else File(f.parentFile, f.parentFile.name.let { "pg$it.txt" }).takeIf { it.exists() && it != f }?.let { ref ->
                            val want = words(ref.readText().substringAfter("*** START").substringBefore("*** END"))
                            val have = words(all.toString())
                            val set = HashSet<Int>()
                            for (i in 0..have.size - 5) set += have.subList(i, i + 5).hashCode()
                            var hit = 0
                            var total = 0
                            for (i in 0..want.size - 5 step 5) { total++; if (want.subList(i, i + 5).hashCode() in set) hit++ }
                            val share = if (total == 0) 100.0 else hit * 100.0 / total
                            info += " match=%.1f%%".format(share)
                            if (share < 95) issues += "text match %.1f%%".format(share)
                        }
                        info = "import=${took}ms title='${book.title.take(40)}' author='${book.author.take(30)}' cover=${book.coverFileName != null} parts=${pub.readingOrder.size} toc=${flat(pub.tableOfContents).size}$info"
                        pub.close()
                        ChapterSplit.clear()
                        repo.delete(book)
                    }
                }
            } catch (e: Throwable) {
                issues += "${e::class.simpleName}: ${e.message?.take(200)}"
            }
            if (issues.isNotEmpty()) bad++
            println("${if (issues.isEmpty()) "FINE" else "BAD"} ${f.name} ${f.length() / 1024}KB $info ${issues.take(4).joinToString(" || ").take(500)}")
        }
        println("CORPUS outside checked=$n bad=$bad")
        assertEquals(0, bad)
    }
}
