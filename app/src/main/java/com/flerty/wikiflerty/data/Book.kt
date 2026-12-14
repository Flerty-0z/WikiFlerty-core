package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import org.json.JSONArray
import org.json.JSONObject

enum class ReadStatus(val id: String, val title: String) {
    New("new", tr("Не начата")),
    Reading("reading", tr("Читаю")),
    Planned("planned", tr("В планах")),
    Finished("finished", tr("Прочитано")),
    Abandoned("abandoned", tr("Брошено"));

    companion object {
        fun of(id: String?): ReadStatus? = entries.firstOrNull { it.id == id }
    }
}

data class ReadRound(
    val startedAt: Long?,
    val finishedAt: Long?,
    val ms: Long,
    val pages: Int,
    val days: Int,
    val rating: Float? = null,
) {
    fun toJson(): JSONObject = JSONObject().put("s", startedAt ?: 0L).put("f", finishedAt ?: 0L).put("ms", ms).put("p", pages).put("d", days).put("r", rating?.toDouble() ?: -1.0)

    companion object {
        fun fromJson(j: JSONObject) = ReadRound(
            j.optLong("s").takeIf { it > 0 },
            j.optLong("f").takeIf { it > 0 },
            j.optLong("ms"),
            j.optInt("p"),
            j.optInt("d"),
            j.optDouble("r", -1.0).takeIf { it >= 0 }?.toFloat(),
        )
    }
}

data class BookSeries(val name: String, val number: Double? = null) {
    val numberLabel: String? get() = number?.let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() }
    val label: String get() = numberLabel?.let { "$name · $it" } ?: name
}

object BookFacts {
    const val Publisher = "publisher"
    const val Year = "year"
    const val Language = "language"
    const val Translator = "translator"
    const val Isbn = "isbn"
    const val Genres = "genres"
    const val Original = "original"
    const val Pages = "pages"
    val Shown = listOf(Publisher, Year, Language, Translator, Original, Isbn)

    fun title(key: String): String = when (key) {
        Publisher -> tr("Издательство")
        Year -> tr("Год")
        Language -> tr("Язык")
        Translator -> tr("Переводчик")
        Isbn -> "ISBN"
        Original -> tr("Оригинал")
        else -> key
    }

    fun genres(facts: Map<String, String>): List<String> = facts[Genres].orEmpty().split('|').map { it.trim() }.filter { it.isNotEmpty() }
}

data class Book(
    val id: String,
    val title: String,
    val author: String,
    val fileName: String,
    val coverFileName: String?,
    val addedAt: Long,
    val lastReadAt: Long?,
    val progress: Double,
    val locatorJson: String?,
    val fingerprint: String? = null,
    val status: ReadStatus = ReadStatus.New,
    val favorite: Boolean = false,
    val shelves: List<String> = emptyList(),
    val finishedAt: Long? = null,
    val metaChangedAt: Long = 0,
    val positions: Int = 0,
    val rating: Float? = null,
    val review: String = "",
    val ratedAt: Long = 0,
    val paper: Boolean = false,
    val edited: Boolean = false,
    val customDescription: String? = null,
    val pdf: Boolean = false,
    val facts: Map<String, String> = emptyMap(),
    val series: List<BookSeries> = emptyList(),
    val tags: List<String> = emptyList(),
    val scan: Int = 0,
    val coverRemoved: Boolean = false,
    val startedAt: Long? = null,
    val rounds: List<ReadRound> = emptyList(),
    val roundSince: String? = null,
    val pageCount: Int = 0,
) {
    fun fact(key: String): String = facts[key].orEmpty()

    val pagesShown: Int get() = if (pageCount > 0) pageCount else positions

    val finishes: List<Long> get() = rounds.mapNotNull { it.finishedAt } + listOfNotNull(finishedAt?.takeIf { status == ReadStatus.Finished })

    val statsKey: String get() = fingerprint ?: id

    val isPdf: Boolean get() = pdf || fileName.endsWith(".pdf")

    val pdfText: Boolean get() = pdf && fileName.endsWith(".epub")

    fun metaJson(): JSONObject = JSONObject().apply {
        put("status", status.id)
        put("favorite", favorite)
        put("shelves", JSONArray(shelves))
        put("finishedAt", finishedAt)
        put("metaChangedAt", metaChangedAt)
        put("positions", positions)
        put("rating", rating?.toDouble() ?: -1.0)
        put("review", review)
        put("ratedAt", ratedAt)
        put("paper", paper)
        if (edited) {
            put("editTitle", title)
            put("editAuthor", author)
        }
        customDescription?.let { put("description", it) }
        put("facts", JSONObject().apply { facts.forEach { (k, v) -> put(k, v) } })
        if (scan > 0 || series.isNotEmpty()) {
            put("series", JSONArray().apply { series.forEach { s -> put(JSONObject().put("n", s.name).apply { s.number?.let { put("i", it) } }) } })
        }
        put("tags", JSONArray(tags))
        if (coverRemoved) put("noCover", true)
        put("startedAt", startedAt)
        put("roundSince", roundSince)
        put("pageCount", pageCount)
        put("rounds", JSONArray().apply { rounds.forEach { put(it.toJson()) } })
    }

    fun withMeta(j: JSONObject): Book = copy(
        coverRemoved = j.optBoolean("noCover", false),
        coverFileName = if (j.optBoolean("noCover", false)) null else coverFileName,
        status = ReadStatus.of(j.optString("status")) ?: status,
        favorite = j.optBoolean("favorite", favorite),
        shelves = j.optJSONArray("shelves")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } } ?: shelves,
        finishedAt = if (j.isNull("finishedAt")) null else j.optLong("finishedAt"),
        metaChangedAt = j.optLong("metaChangedAt", metaChangedAt),
        positions = j.optInt("positions", 0).takeIf { it > 0 } ?: positions,
        rating = when (val r = j.optDouble("rating", -2.0)) {
            -2.0 -> rating
            -1.0 -> null
            else -> r.toFloat().coerceIn(0f, 5f)
        },
        review = if (j.has("review")) j.optString("review") else review,
        ratedAt = j.optLong("ratedAt", ratedAt),
        paper = j.optBoolean("paper", paper),
        title = if (j.has("editTitle")) j.optString("editTitle").ifBlank { title } else title,
        author = if (j.has("editAuthor")) j.optString("editAuthor") else author,
        edited = edited || j.has("editTitle"),
        customDescription = if (j.has("description")) j.optString("description") else customDescription,
        facts = j.optJSONObject("facts")?.let { o -> facts + o.keys().asSequence().associateWith { k -> o.optString(k) } } ?: facts,
        series = j.optJSONArray("series")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                val name = o.optString("n").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                BookSeries(name, if (o.has("i")) o.optDouble("i").takeUnless { it.isNaN() } else null)
            }
        } ?: series,
        tags = j.optJSONArray("tags")?.let { a -> (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }.distinct() } ?: tags,
        startedAt = if (!j.has("startedAt")) startedAt else if (j.isNull("startedAt")) null else j.optLong("startedAt").takeIf { it > 0 },
        roundSince = if (!j.has("roundSince")) roundSince else if (j.isNull("roundSince")) null else j.optString("roundSince").takeIf { it.isNotBlank() },
        pageCount = j.optInt("pageCount", pageCount).coerceAtLeast(0),
        rounds = j.optJSONArray("rounds")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(ReadRound::fromJson) } } ?: rounds,
    )

    fun toJson(): JSONObject = metaJson().apply {
        put("id", id)
        put("title", title)
        put("author", author)
        put("fileName", fileName)
        put("coverFileName", coverFileName)
        put("addedAt", addedAt)
        put("lastReadAt", lastReadAt)
        put("progress", progress)
        put("locator", locatorJson)
        put("fingerprint", fingerprint)
        if (pdf) put("pdf", true)
        if (scan > 0) put("scan", scan)
    }

    companion object {
        fun fromJson(json: JSONObject): Book {
            val progress = json.optDouble("progress", 0.0).takeUnless { it.isNaN() } ?: 0.0
            val base = Book(
                id = json.getString("id"),
                title = json.optString("title"),
                author = json.optString("author"),
                fileName = json.getString("fileName"),
                coverFileName = json.optStringOrNull("coverFileName"),
                addedAt = json.optLong("addedAt"),
                lastReadAt = if (json.isNull("lastReadAt")) null else json.optLong("lastReadAt"),
                progress = progress,
                locatorJson = json.optStringOrNull("locator"),
                fingerprint = json.optStringOrNull("fingerprint"),
                status = if (progress > 0.0) ReadStatus.Reading else ReadStatus.New,
                pdf = json.optBoolean("pdf", false),
                scan = json.optInt("scan", 0),
            )
            return if (json.has("status")) base.withMeta(json) else base
        }

        private fun JSONObject.optStringOrNull(name: String): String? =
            if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }
    }
}
