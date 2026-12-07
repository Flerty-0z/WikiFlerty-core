package com.flerty.wikiflerty.sync

import com.flerty.wikiflerty.tr
import android.content.Context
import android.net.Uri
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.ReadStatus
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.mediatype.MediaType

object OtherReaders {
    enum class Source(val title: String) { MoonReader("Moon+ Reader"), ReadEra("ReadEra") }

    data class Mark(
        val text: String,
        val comment: String,
        val color: Long?,
        val chapter: Int?,
        val offset: Int?,
        val ratio: Double?,
        val bookmark: Boolean,
        val time: Long,
    )

    data class Item(
        val title: String,
        val author: String,
        val file: String,
        val ratio: Double?,
        val chapter: Int?,
        val offset: Int?,
        val lastRead: Long,
        val finished: Boolean,
        val planned: Boolean,
        val favorite: Boolean,
        val rating: Float?,
        val marks: List<Mark>,
        val shelves: List<String> = emptyList(),
    )

    data class Backup(val source: Source, val items: List<Item>)

    data class Match(val item: Item, val book: Book?)

    data class Report(val books: Int, val progress: Int, val notes: Int, val bookmarks: Int, val skipped: Int, val missing: List<String>)

    suspend fun read(context: Context, uri: Uri): Result<Backup> = withContext(Dispatchers.IO) {
        runCatching {
            val small = scan(context, uri) { name -> name.endsWith(".json") || name.endsWith("_names.list") }
            val namesKey = small.keys.firstOrNull { it.endsWith("_names.list") }
            val entries: Map<String, ByteArray> = if (namesKey != null) {
                val folder = namesKey.substringBeforeLast('/', "")
                val names = String(small.getValue(namesKey), Charsets.UTF_8).lines().map { it.trim() }.filter { it.isNotEmpty() }
                val wanted = HashSet<String>()
                names.forEachIndexed { i, n ->
                    if (n.endsWith("databases/mrbooks.db") || (n.contains("shared_prefs/positions") && n.endsWith(".xml"))) {
                        wanted += (if (folder.isEmpty()) "" else "$folder/") + "${i + 1}.tag"
                    }
                }
                small + scan(context, uri) { it in wanted }
            } else {
                small
            }
            when {
                namesKey != null -> moon(context, entries)
                entries.keys.any { it.substringAfterLast('/') == "library.json" } -> readEraLibrary(entries)
                entries.containsKey("docs_1.json") || entries.keys.any { it.startsWith("docs_") && it.endsWith(".json") } -> readEra(entries)
                else -> throw IllegalStateException(tr("Это не резервная копия Moon+ Reader или ReadEra"))
            }
        }
    }

    private fun scan(context: Context, uri: Uri, keep: (String) -> Boolean): Map<String, ByteArray> {
        val entries = HashMap<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                var total = 0L
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (e.isDirectory || !keep(e.name)) continue
                    val bytes = zip.readBytes()
                    total += bytes.size
                    if (total > 120L * 1024 * 1024) throw IllegalStateException(tr("Файл копии слишком большой"))
                    entries[e.name] = bytes
                }
            }
        } ?: throw IllegalStateException(tr("Не удалось открыть файл"))
        return entries
    }

    private fun moon(context: Context, entries: Map<String, ByteArray>): Backup {
        val namesKey = entries.keys.first { it.endsWith("_names.list") }
        val folder = namesKey.substringBeforeLast('/', "")
        val names = String(entries.getValue(namesKey), Charsets.UTF_8).lines().map { it.trim() }.filter { it.isNotEmpty() }
        fun tag(suffix: String): ByteArray? {
            val i = names.indexOfFirst { it.endsWith(suffix) }
            if (i < 0) return null
            val key = (if (folder.isEmpty()) "" else "$folder/") + "${i + 1}.tag"
            return entries[key]
        }
        val dbBytes = tag("databases/mrbooks.db") ?: throw IllegalStateException(tr("В копии Moon+ нет базы книг"))
        val tmp = File(context.cacheDir, "moon-import.db")
        tmp.writeBytes(dbBytes)
        File(tmp.path + "-journal").delete()
        val positions = HashMap<String, String>()
        names.forEachIndexed { i, n ->
            if (n.contains("shared_prefs/positions") && n.endsWith(".xml")) {
                val key = (if (folder.isEmpty()) "" else "$folder/") + "${i + 1}.tag"
                val xml = entries[key]?.toString(Charsets.UTF_8).orEmpty()
                Regex("<string name=\"([^\"]+)\">([^<]*)</string>").findAll(xml).forEach { m ->
                    positions[unescape(m.groupValues[1]).lowercase()] = unescape(m.groupValues[2])
                }
            }
        }
        val items = ArrayList<Item>()
        val db = android.database.sqlite.SQLiteDatabase.openDatabase(tmp.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)
        try {
            val notes = HashMap<String, MutableList<Mark>>()
            db.rawQuery("select lowerFilename, lastChapter, lastPosition, highlightColor, time, bookmark, note, original from notes", null).use { c ->
                while (c.moveToNext()) {
                    val file = c.getString(0).orEmpty().lowercase()
                    val original = c.getString(7).orEmpty().trim()
                    val bookmark = c.getString(5).orEmpty()
                    val isMark = original.isEmpty() && bookmark.isNotEmpty()
                    val text = if (isMark) bookmark.trim() else original
                    if (text.isEmpty()) continue
                    notes.getOrPut(file) { ArrayList() } += Mark(
                        text = text,
                        comment = c.getString(6).orEmpty().trim(),
                        color = c.getLong(3).takeIf { it != 0L }?.let { it and 0xFFFFFFFFL or 0xFF000000L },
                        chapter = c.getInt(1),
                        offset = c.getInt(2),
                        ratio = null,
                        bookmark = isMark,
                        time = c.getLong(4),
                    )
                }
            }
            db.rawQuery("select book, filename, lowerFilename, author, favorite, rate, addTime from books", null).use { c ->
                while (c.moveToNext()) {
                    val lower = c.getString(2).orEmpty().lowercase()
                    val pos = positions[lower]
                    val chapter = pos?.substringBefore('@')?.toIntOrNull()
                    val offset = pos?.substringAfter('#', "")?.substringBefore(':')?.toIntOrNull()
                    val percent = pos?.substringAfter(':', "")?.removeSuffix("%")?.toDoubleOrNull()?.div(100.0)
                    val rate = c.getString(5)?.toFloatOrNull()?.takeIf { it > 0f }
                    items += Item(
                        title = c.getString(0).orEmpty().trim(),
                        author = c.getString(3).orEmpty().trim(),
                        file = c.getString(1).orEmpty().substringAfterLast('/'),
                        ratio = percent,
                        chapter = chapter,
                        offset = offset,
                        lastRead = c.getString(6)?.toLongOrNull() ?: 0L,
                        finished = percent != null && percent >= 0.995,
                        planned = false,
                        favorite = c.getString(4).orEmpty().isNotBlank() && c.getString(4) != "0",
                        rating = rate?.coerceIn(0f, 5f),
                        marks = notes[lower].orEmpty(),
                    )
                }
            }
        } finally {
            db.close()
            tmp.delete()
        }
        return Backup(Source.MoonReader, items.filter { it.title.isNotBlank() || it.file.isNotBlank() })
    }

    private fun readEraLibrary(entries: Map<String, ByteArray>): Backup {
        val key = entries.keys.first { it.substringAfterLast('/') == "library.json" }
        val root = JSONObject(String(entries.getValue(key), Charsets.UTF_8))
        val docs = root.optJSONArray("docs") ?: throw IllegalStateException(tr("Это не резервная копия Moon+ Reader или ReadEra"))
        val shelves = HashMap<String, MutableList<String>>()
        val colls = root.optJSONArray("colls")
        if (colls != null) for (i in 0 until colls.length()) {
            val c = colls.optJSONObject(i) ?: continue
            val title = c.optJSONObject("data")?.optString("coll_title").orEmpty().trim()
            val list = c.optJSONArray("docs") ?: continue
            if (title.isEmpty()) continue
            for (j in 0 until list.length()) shelves.getOrPut(list.optString(j)) { ArrayList() } += title.take(40)
        }
        return Backup(Source.ReadEra, readEraDocs(listOf(docs), shelves).filter { it.title.isNotBlank() })
    }

    private fun readEra(entries: Map<String, ByteArray>): Backup {
        val arrays = entries.keys.filter { it.startsWith("docs_") && it.endsWith(".json") }.sorted().map { JSONArray(String(entries.getValue(it), Charsets.UTF_8)) }
        return Backup(Source.ReadEra, readEraDocs(arrays, emptyMap()).filter { it.title.isNotBlank() })
    }

    private fun readEraDocs(arrays: List<JSONArray>, shelves: Map<String, List<String>>): List<Item> {
        val items = ArrayList<Item>()
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) {
                val doc = arr.optJSONObject(i) ?: continue
                val data = doc.optJSONObject("data") ?: continue
                if (data.optLong("doc_delete_time", 0L) > 0L) continue
                val position = runCatching { JSONObject(data.optString("doc_position", "{}")) }.getOrNull()
                val ratio = position?.optDouble("ratio", -1.0)?.takeIf { it >= 0.0 }
                val marks = ArrayList<Mark>()
                fun collect(list: JSONArray?, bookmark: Boolean) {
                    if (list == null) return
                    for (j in 0 until list.length()) {
                        val n = list.optJSONObject(j) ?: continue
                        val body = n.optString("note_body").trim().removeSuffix("...").removeSuffix("…").trim()
                        if (body.isEmpty()) continue
                        val nd = runCatching { JSONObject(n.optString("note_data", "{}")) }.getOrNull()
                        marks += Mark(
                            text = body,
                            comment = n.optString("note_extra").trim(),
                            color = readEraColor(n.optInt("note_mark", 0)),
                            chapter = nd?.optString("xPath")?.let(::fragment),
                            offset = null,
                            ratio = nd?.optDouble("ratio", -1.0)?.takeIf { it >= 0.0 },
                            bookmark = bookmark,
                            time = n.optLong("note_insert_time", 0L),
                        )
                    }
                }
                collect(doc.optJSONArray("citations"), false)
                collect(doc.optJSONArray("bookmarks"), true)
                val rating = data.optString("doc_rating").toFloatOrNull()?.takeIf { it > 0f }
                items += Item(
                    title = data.optString("doc_title").ifBlank { data.optString("doc_file_name_title").replace('_', ' ') }.trim(),
                    author = data.optString("doc_authors").trim(),
                    file = data.optString("doc_file_name_title"),
                    ratio = ratio,
                    chapter = position?.optString("xPath")?.let(::fragment),
                    offset = null,
                    lastRead = data.optLong("doc_last_read_time", 0L),
                    finished = data.optLong("doc_have_read_time", 0L) > 0L,
                    planned = data.optLong("doc_to_read_time", 0L) > 0L,
                    favorite = data.optLong("doc_favorites_time", 0L) > 0L,
                    rating = rating?.coerceIn(0f, 5f),
                    marks = marks,
                    shelves = shelves[doc.optString("uri")].orEmpty().distinct(),
                )
            }
        }
        return items
    }

    private fun fragment(xPath: String): Int? = Regex("DocFragment\\[(\\d+)]").find(xPath)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)

    private fun readEraColor(mark: Int): Long? = when (mark) {
        1 -> 0xFFF28B82
        2 -> 0xFF81C995
        3 -> 0xFF8AB4F8
        4 -> 0xFFF6AEA9
        else -> null
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")

    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    private fun key(s: String) = s.lowercase().replace('ё', 'е').replace(nonWord, " ").trim()

    suspend fun match(app: App, backup: Backup): List<Match> = withContext(Dispatchers.Default) {
        val books = app.library.books.value.filter { !it.paper }
        val titles = books.map { key(it.title) }
        val authors = books.map { key(it.author) }
        val byTitle = HashMap<String, MutableList<Int>>()
        titles.forEachIndexed { i, t -> byTitle.getOrPut(t) { ArrayList() } += i }
        backup.items.map { item ->
            val t = key(item.title)
            val a = key(item.author)
            val f = key(item.file.substringBeforeLast('.'))
            val same = byTitle[t].orEmpty()
            val found = same.firstOrNull { i -> a.isEmpty() || authors[i].let { ba -> ba.isEmpty() || ba == a || ba.contains(a) || a.contains(ba) } }
                ?: same.firstOrNull()
                ?: if (f.isNotEmpty() && t.isNotEmpty()) titles.indices.firstOrNull { i -> titles[i].length > 3 && f.contains(titles[i]) } else null
            Match(item, found?.let { books[it] })
        }
    }

    private class Text(val order: List<org.readium.r2.shared.publication.Link>, val texts: List<String>) {
        val starts: IntArray = IntArray(texts.size).also { arr ->
            var acc = 0
            texts.forEachIndexed { i, t -> arr[i] = acc; acc += t.length }
        }
        val total: Int = texts.sumOf { it.length }.coerceAtLeast(1)
    }

    private suspend fun load(pub: Publication): Text = withContext(Dispatchers.IO) {
        val order = pub.readingOrder
        val texts = order.map { link ->
            val res = pub.get(link)
            val bytes = res?.let { r -> runCatching { r.read().getOrNull() }.getOrNull().also { runCatching { r.close() } } }
            bytes?.let { plain(String(it, Charsets.UTF_8)) }.orEmpty()
        }
        Text(order, texts)
    }

    private fun plain(html: String): String {
        val start = html.indexOf("<body", ignoreCase = true)
        val body = if (start >= 0) html.substring(html.indexOf('>', start) + 1) else html
        val cleaned = body.replace(Regex("(?is)<(script|style)[^>]*>.*?</(script|style)>"), " ")
        return android.text.Html.fromHtml(cleaned, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
            .replace('￼', ' ')
            .replace(' ', ' ')
            .replace(Regex("[ \\t]+"), " ")
    }

    private fun norm(s: String) = s.replace(' ', ' ').replace(Regex("\\s+"), " ").trim()

    private fun locate(text: Text, needle: String, hint: Int?, ratio: Double?): Pair<Int, Int>? {
        val probe = norm(needle).take(70)
        if (probe.length < 3) return null
        val order = ArrayList<Int>()
        if (hint != null) {
            for (d in 0..3) {
                listOf(hint + d, hint - d).forEach { if (it in text.texts.indices && it !in order) order += it }
            }
        }
        if (ratio != null) {
            val at = (ratio * text.total).toInt()
            val near = text.starts.indexOfLast { it <= at }.coerceAtLeast(0)
            for (d in 0..3) listOf(near + d, near - d).forEach { if (it in text.texts.indices && it !in order) order += it }
        }
        text.texts.indices.forEach { if (it !in order) order += it }
        for (i in order) {
            val hay = norm(text.texts[i])
            val idx = hay.indexOf(probe)
            if (idx >= 0) return i to idx
        }
        return null
    }

    private fun locator(text: Text, chapter: Int, offset: Int, highlight: String?): Locator {
        val link = text.order[chapter]
        val hay = norm(text.texts[chapter])
        val len = hay.length.coerceAtLeast(1)
        val o = offset.coerceIn(0, len)
        val progression = o.toDouble() / len
        val total = ((text.starts[chapter] + text.texts[chapter].length * progression) / text.total).coerceIn(0.0, 1.0)
        val quote = highlight?.let { h -> norm(h.substringBefore('\n')).take(400) }
        val before = if (quote != null) hay.substring((o - 32).coerceAtLeast(0), o).substringAfterLast('\n') else null
        val after = if (quote != null) hay.substring((o + quote.length).coerceAtMost(len), (o + quote.length + 32).coerceAtMost(len)) else null
        return Locator(
            href = link.url(),
            mediaType = link.mediaType ?: MediaType.XHTML,
            title = link.title,
            locations = Locator.Locations(progression = progression, totalProgression = total),
            text = Locator.Text(before = before, highlight = quote, after = after),
        )
    }

    private fun at(text: Text, ratio: Double): Locator {
        val target = (ratio.coerceIn(0.0, 1.0) * text.total).toInt()
        val chapter = text.starts.indexOfLast { it <= target }.coerceAtLeast(0)
        val within = target - text.starts[chapter]
        val raw = text.texts[chapter].length.coerceAtLeast(1)
        val offset = (norm(text.texts[chapter]).length * (within.toDouble() / raw)).toInt()
        return locator(text, chapter, offset, null).let { it.copy(locations = it.locations.copy(totalProgression = ratio)) }
    }

    suspend fun apply(app: App, matches: List<Match>, onStep: (Int, Int) -> Unit = { _, _ -> }): Report = withContext(Dispatchers.Default) {
        var books = 0
        var progress = 0
        var notes = 0
        var marks = 0
        var skipped = 0
        val missing = ArrayList<String>()
        val wanted = matches.filter { it.book != null }
        matches.filter { it.book == null }.forEach { missing += it.item.title }
        wanted.forEachIndexed { index, m ->
            onStep(index, wanted.size)
            val book = m.book ?: return@forEachIndexed
            val item = m.item
            books++
            if (item.rating != null && book.rating == null) app.library.setRating(book.id, item.rating, book.review)
            if (item.favorite && !book.favorite) app.library.setFavorite(book.id, true)
            val shelves = (book.shelves + item.shelves).distinct()
            if (shelves.size != book.shelves.size) app.library.setShelves(book.id, shelves)
            if (item.finished && book.status != ReadStatus.Finished) app.library.setStatus(book.id, ReadStatus.Finished)
            else if (item.planned && book.status == ReadStatus.New) app.library.setStatus(book.id, ReadStatus.Planned)
            if (book.isPdf) return@forEachIndexed
            val needText = item.marks.isNotEmpty() || (item.ratio != null && item.ratio > book.progress + 0.005)
            if (!needText) return@forEachIndexed
            val pub = app.readium.open(app.library.bookFile(book)).getOrNull() ?: return@forEachIndexed
            try {
                val text = load(pub)
                if (text.texts.isEmpty()) return@forEachIndexed
                val ratio = item.ratio
                if (ratio != null && ratio > book.progress + 0.005 && !item.finished) {
                    val loc = if (item.chapter != null && item.offset != null && item.chapter in text.texts.indices && item.offset <= norm(text.texts[item.chapter]).length) {
                        locator(text, item.chapter, item.offset, null).let { it.copy(locations = it.locations.copy(totalProgression = ratio)) }
                    } else {
                        at(text, ratio)
                    }
                    app.library.saveProgress(book.id, loc, ratio)
                    progress++
                }
                val existingNotes = app.notes.notes.value.filter { it.bookId == book.id }.map { norm(it.text) }.toHashSet()
                val existingMarks = app.bookmarks.bookmarks.value.filter { it.bookId == book.id }.map { norm(it.snippet) }.toHashSet()
                item.marks.sortedBy { it.time }.forEach { mark ->
                    val found = locate(text, mark.text, mark.chapter, mark.ratio)
                    if (found == null) {
                        skipped++
                        return@forEach
                    }
                    val (chapter, offset) = found
                    val loc = locator(text, chapter, offset, mark.text)
                    val title = loc.title
                    if (mark.bookmark) {
                        val snippet = norm(mark.text).take(160)
                        if (snippet in existingMarks) return@forEach
                        app.bookmarks.create(book.id, loc.copy(text = Locator.Text(highlight = snippet)), title, snippet)
                        existingMarks += snippet
                        marks++
                    } else {
                        val body = norm(mark.text)
                        if (body in existingNotes) return@forEach
                        app.notes.create(book.id, loc, mark.text.trim(), mark.comment, mark.color ?: 0xFFE9C84A, title)
                        existingNotes += body
                        notes++
                    }
                }
            } finally {
                runCatching { pub.close() }
            }
        }
        Report(books, progress, notes, marks, skipped, missing)
    }
}
