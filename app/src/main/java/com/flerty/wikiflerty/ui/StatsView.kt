package com.flerty.wikiflerty.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.AchievementProgress
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.BookSeries
import com.flerty.wikiflerty.data.DayEntry
import com.flerty.wikiflerty.data.Freeze
import com.flerty.wikiflerty.data.ReadStatus
import com.flerty.wikiflerty.tr
import org.json.JSONArray
import org.json.JSONObject

class StatsView(
    val owner: String,
    val days: Map<String, Map<String, DayEntry>>,
    val books: List<Book>,
    val dailyGoal: Int,
    val dailyPages: Boolean,
    val yearGoal: Int,
    val yearPages: Boolean,
    val freezes: List<Freeze>,
    val unlocked: Map<String, Long>,
    val progress: AchievementProgress,
    val hidden: Set<String>,
) {
    fun shows(key: String) = key !in hidden

    companion object {
        const val YEAR = "year"
        const val GOALS = "goals"
        const val STREAK = "streak"
        const val MINUTES = "minutes"
        const val HEATMAP = "heatmap"
        const val STATUS = "status"
        const val RATINGS = "ratings"
        const val THEMES = "themes"
        const val TILES = "tiles"
        const val ACHV = "achievements"
        const val TOP = "top"
        const val READING = "reading"

        val windows: List<Pair<String, String>> get() = listOf(
            READING to tr("Сейчас читаю"),
            YEAR to tr("Итоги года"),
            GOALS to tr("Цели"),
            STREAK to tr("Серия"),
            MINUTES to tr("Минуты по дням"),
            HEATMAP to tr("Год чтения"),
            STATUS to tr("Полка по статусам"),
            RATINGS to tr("Оценки"),
            THEMES to tr("Серии и темы"),
            TILES to tr("Итоги чтения"),
            ACHV to tr("Достижения"),
            TOP to tr("Больше всего времени"),
        )

        private const val MAX_DAYS = 1100
        private const val MAX_BOOKS = 900

        fun snapshot(app: App): JSONObject {
            val days = app.stats.days.value
            val books = app.library.books.value
            val prefs = app.libraryPrefs.prefs.value
            val keys = days.keys.sortedDescending().take(MAX_DAYS)
            val used = LinkedHashSet<String>()
            keys.forEach { k -> days[k]?.keys?.let { used += it } }
            val chosen = books.filter { it.status != ReadStatus.New || it.statsKey in used || (it.rating ?: 0f) > 0f || it.series.isNotEmpty() || it.tags.isNotEmpty() }
                .sortedByDescending { maxOf(it.lastReadAt ?: 0L, it.finishedAt ?: 0L, it.addedAt) }
                .take(MAX_BOOKS)
            val index = HashMap<String, Int>()
            val list = JSONArray()
            chosen.forEachIndexed { i, b ->
                index[b.statsKey] = i
                list.put(JSONObject().apply {
                    put("t", b.title.take(80))
                    put("a", b.author.take(60))
                    put("s", b.status.id)
                    b.finishedAt?.let { put("f", it) }
                    b.lastReadAt?.let { put("l", it) }
                    put("ad", b.addedAt)
                    if (b.progress > 0) put("p", Math.round(b.progress * 1000) / 1000.0)
                    b.rating?.takeIf { it > 0f }?.let { put("r", it.toDouble()); put("ra", b.ratedAt) }
                    if (b.series.isNotEmpty()) put("se", JSONArray(b.series.take(4).map { s -> JSONArray().put(s.name.take(60)).put(s.number ?: JSONObject.NULL) }))
                    if (b.tags.isNotEmpty()) put("tg", JSONArray(b.tags.take(12).map { it.take(40) }))
                })
            }
            val news = books.count { it.status == ReadStatus.New } - chosen.count { it.status == ReadStatus.New }
            val totals = JSONObject()
            val perBook = JSONObject()
            keys.forEach { k ->
                val day = days[k] ?: return@forEach
                val sum = day.values.fold(DayEntry()) { a, b -> a + b }
                if (sum.ms <= 0 && sum.pages <= 0) return@forEach
                totals.put(k, JSONArray().put(sum.ms).put(sum.pages))
                val rows = JSONArray()
                day.forEach { (key, e) -> index[key]?.let { rows.put(JSONArray().put(it).put(e.ms).put(e.pages)) } }
                if (rows.length() > 0) perBook.put(k, rows)
            }
            val unlocked = JSONObject().apply { app.achievements.unlocked.value.forEach { (k, v) -> put(k, v) } }
            val metrics = JSONObject().apply { app.achievements.progress.value.metrics.forEach { (k, v) -> put(k, v) } }
            return JSONObject()
                .put("v", 1)
                .put("days", totals)
                .put("dayBooks", perBook)
                .put("books", list)
                .put("news", news.coerceAtLeast(0))
                .put("goals", JSONObject().put("dm", prefs.dailyGoalMinutes).put("dp", prefs.dailyGoalPages).put("ym", prefs.yearGoalBooks).put("yp", prefs.yearGoalPages))
                .put("freeze", JSONArray(app.streakFreeze.freezes.value.takeLast(40).map { it.toJson() }))
                .put("achv", JSONObject().put("u", unlocked).put("m", metrics))
        }

        fun parse(owner: String, j: JSONObject?, hidden: Set<String>): StatsView? {
            if (j == null || j.optInt("v") < 1) return null
            val booksJson = j.optJSONArray("books") ?: JSONArray()
            val books = ArrayList<Book>()
            for (i in 0 until booksJson.length()) {
                val b = booksJson.optJSONObject(i) ?: continue
                val series = b.optJSONArray("se")?.let { arr ->
                    (0 until arr.length()).mapNotNull { k -> arr.optJSONArray(k)?.let { s -> BookSeries(s.optString(0), if (s.isNull(1)) null else s.optDouble(1)) } }
                }.orEmpty()
                val tags = b.optJSONArray("tg")?.let { arr -> (0 until arr.length()).map { arr.optString(it) } }.orEmpty()
                books += Book(
                    id = "peer:$owner:$i",
                    title = b.optString("t"),
                    author = b.optString("a"),
                    fileName = "",
                    coverFileName = null,
                    addedAt = b.optLong("ad"),
                    lastReadAt = b.optLong("l").takeIf { it > 0 },
                    progress = b.optDouble("p", 0.0),
                    locatorJson = null,
                    fingerprint = "peer:$i",
                    status = ReadStatus.of(b.optString("s")) ?: ReadStatus.New,
                    finishedAt = b.optLong("f").takeIf { it > 0 },
                    rating = b.optDouble("r", 0.0).toFloat().takeIf { it > 0f },
                    ratedAt = b.optLong("ra"),
                    series = series,
                    tags = tags,
                )
            }
            repeat(j.optInt("news").coerceIn(0, 5000)) { books += Book("peer:$owner:n$it", "", "", "", null, 0, null, 0.0, null, fingerprint = "peer:n$it") }
            val days = HashMap<String, Map<String, DayEntry>>()
            val perBook = j.optJSONObject("dayBooks")
            j.optJSONObject("days")?.let { totals ->
                totals.keys().forEach { day ->
                    val t = totals.optJSONArray(day) ?: return@forEach
                    val total = DayEntry(t.optLong(0), t.optInt(1))
                    val map = HashMap<String, DayEntry>()
                    var ms = 0L
                    var pages = 0
                    perBook?.optJSONArray(day)?.let { rows ->
                        for (r in 0 until rows.length()) {
                            val row = rows.optJSONArray(r) ?: continue
                            val e = DayEntry(row.optLong(1), row.optInt(2))
                            map["peer:${row.optInt(0)}"] = e
                            ms += e.ms
                            pages += e.pages
                        }
                    }
                    val rest = DayEntry((total.ms - ms).coerceAtLeast(0), (total.pages - pages).coerceAtLeast(0))
                    if (rest.ms > 0 || rest.pages > 0) map["peer:rest"] = rest
                    days[day] = map
                }
            }
            val g = j.optJSONObject("goals")
            val freezes = j.optJSONArray("freeze")?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> Freeze.fromJson(o) } } }.orEmpty()
            val achv = j.optJSONObject("achv")
            val unlocked = achv?.optJSONObject("u")?.let { o -> o.keys().asSequence().associateWith { o.optLong(it) } }.orEmpty()
            val metrics = achv?.optJSONObject("m")?.let { o -> o.keys().asSequence().associateWith { o.optLong(it) } }.orEmpty()
            val hide = hidden.toMutableSet()
            if (g == null) hide += GOALS
            if (achv == null) hide += ACHV
            if (!j.has("days")) hide += listOf(GOALS, STREAK, MINUTES, HEATMAP, TILES, YEAR)
            if (!j.has("books")) hide += listOf(STATUS, RATINGS, THEMES, TOP)
            return StatsView(
                owner = owner,
                days = days,
                books = books,
                dailyGoal = g?.optInt("dm") ?: 0,
                dailyPages = g?.optBoolean("dp") ?: false,
                yearGoal = g?.optInt("ym") ?: 0,
                yearPages = g?.optBoolean("yp") ?: false,
                freezes = freezes,
                unlocked = unlocked,
                progress = AchievementProgress(metrics),
                hidden = hide,
            )
        }
    }
}

val LocalStatsView = staticCompositionLocalOf<StatsView?> { null }
