package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class LibrarySort(val id: String, val title: String) {
    Manual("manual", tr("Без сортировки")),
    Recent("recent", tr("Недавно читал")),
    Added("added", tr("Дата добавления")),
    Title("title", tr("Название")),
    Author("author", tr("Автор")),
    Series("series", tr("Серия")),
    Progress("progress", tr("Прогресс")),
    Size("size", tr("Объём"));

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Manual
    }
}

enum class LibraryView(val id: String) {
    Shelves("shelves"), Grid("grid"), List("list");

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: Shelves
    }
}

data class LibraryPrefs(
    val filter: String = "all",
    val sort: LibrarySort = LibrarySort.Manual,
    val descending: Boolean = true,
    val view: LibraryView = LibraryView.Shelves,
    val coverSize: Int = 1,
    val shelves: List<String> = emptyList(),
    val dailyGoalMinutes: Int = 0,
    val yearGoalBooks: Int = 0,
    val dailyGoalPages: Boolean = false,
    val yearGoalPages: Boolean = false,
    val progressInPages: Boolean = false,
    val liveShelf: Boolean = true,
    val shelfBehavior: Boolean = true,
    val autoInfo: Boolean = true,
    val aura: Boolean = true,
    val tagShelves: List<String> = emptyList(),
    val seriesShelves: List<String> = emptyList(),
    val plankOrder: List<String> = emptyList(),
    val bookOrder: List<String> = emptyList(),
    val restShelves: List<Int> = emptyList(),
    val timerOnly: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("filter", filter)
        put("sort", sort.id)
        put("descending", descending)
        put("view", view.id)
        put("shelvesDefault", true)
        put("coverSize", coverSize)
        put("shelves", JSONArray(shelves))
        put("dailyGoalMinutes", dailyGoalMinutes)
        put("yearGoalBooks", yearGoalBooks)
        put("dailyGoalPages", dailyGoalPages)
        put("yearGoalPages", yearGoalPages)
        put("progressInPages", progressInPages)
        put("liveShelf", liveShelf)
        put("shelfBehavior", shelfBehavior)
        put("autoInfo", autoInfo)
        put("aura", aura)
        put("tagShelves", JSONArray(tagShelves))
        put("seriesShelves", JSONArray(seriesShelves))
        put("plankOrder", JSONArray(plankOrder))
        put("bookOrder", JSONArray(bookOrder))
        put("restShelves", JSONArray(restShelves))
        put("timerOnly", timerOnly)
    }

    companion object {
        fun fromJson(j: JSONObject) = LibraryPrefs(
            filter = j.optString("filter", "all"),
            sort = LibrarySort.of(j.optString("sort")),
            descending = j.optBoolean("descending", true),
            view = if (j.has("shelvesDefault")) LibraryView.of(j.optString("view")) else LibraryView.Shelves,
            coverSize = j.optInt("coverSize", 1).coerceIn(1, 2),
            dailyGoalMinutes = j.optInt("dailyGoalMinutes", 0).coerceAtLeast(0),
            yearGoalBooks = j.optInt("yearGoalBooks", 0).coerceAtLeast(0),
            dailyGoalPages = j.optBoolean("dailyGoalPages", false),
            yearGoalPages = j.optBoolean("yearGoalPages", false),
            progressInPages = j.optBoolean("progressInPages", false),
            liveShelf = j.optBoolean("liveShelf", true),
            shelfBehavior = j.optBoolean("shelfBehavior", true),
            autoInfo = j.optBoolean("autoInfo", true),
            aura = j.optBoolean("aura", true),
            timerOnly = j.optBoolean("timerOnly", false),
            tagShelves = j.optJSONArray("tagShelves")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
            plankOrder = j.optJSONArray("plankOrder")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
            bookOrder = j.optJSONArray("bookOrder")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
            restShelves = j.optJSONArray("restShelves")?.let { a -> (0 until a.length()).map { a.optInt(it) }.filter { it > 0 } }.orEmpty(),
            seriesShelves = j.optJSONArray("seriesShelves")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
            shelves = j.optJSONArray("shelves")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
        )
    }
}

class LibraryPrefsStore(context: Context) {
    private val file = File(context.filesDir, "library_prefs.json")
    private val _prefs = MutableStateFlow(load())
    val prefs: StateFlow<LibraryPrefs> = _prefs.asStateFlow()

    var onChanged: (() -> Unit)? = null

    @Synchronized
    fun update(transform: (LibraryPrefs) -> LibraryPrefs) {
        if (write(transform(_prefs.value))) onChanged?.invoke()
    }

    @Synchronized
    fun replace(transform: (LibraryPrefs) -> LibraryPrefs) {
        write(transform(_prefs.value))
    }

    private fun write(updated: LibraryPrefs): Boolean {
        if (updated == _prefs.value) return false
        _prefs.value = updated
        runCatching { Safe.put(file, updated.toJson().toString()) }
        return true
    }

    private fun load(): LibraryPrefs = runCatching {
        if (Safe.has(file)) LibraryPrefs.fromJson(JSONObject(Safe.text(file))) else LibraryPrefs()
    }.getOrElse { LibraryPrefs() }
}
