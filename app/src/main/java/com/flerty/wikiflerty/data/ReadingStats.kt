package com.flerty.wikiflerty.data

import android.content.Context
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class DayEntry(val ms: Long = 0, val pages: Int = 0) {
    operator fun plus(o: DayEntry) = DayEntry(ms + o.ms, pages + o.pages)
}

class ReadingStatsStore(context: Context) {
    private val file = File(context.filesDir, "stats.json")
    private val editsFile = File(context.filesDir, "stats_edits.json")
    private val _days = MutableStateFlow(load())
    val days: StateFlow<Map<String, Map<String, DayEntry>>> = _days.asStateFlow()
    private var dirty = false
    private var caps: MutableMap<String, MutableMap<String, DayEntry>> = mutableMapOf()
    private val _manual = MutableStateFlow<Map<String, Map<String, DayEntry>>>(emptyMap())
    val manual: StateFlow<Map<String, Map<String, DayEntry>>> = _manual.asStateFlow()

    init {
        runCatching {
            if (editsFile.exists()) {
                val j = JSONObject(editsFile.readText())
                j.optJSONObject("caps")?.let { c -> caps = parse(c).mapValues { it.value.toMutableMap() }.toMutableMap() }
                j.optJSONObject("manual")?.let { _manual.value = parse(it) }
            }
        }
    }

    private fun saveEdits() {
        runCatching {
            val j = JSONObject().put("caps", toJson(caps)).put("manual", toJson(_manual.value))
            editsFile.writeText(j.toString())
        }
    }

    private fun raiseCap(day: String, key: String, ms: Long, pages: Int) {
        val c = caps[day]?.get(key) ?: return
        caps.getOrPut(day) { mutableMapOf() }[key] = DayEntry(c.ms + ms.coerceAtLeast(0), c.pages + pages.coerceAtLeast(0))
        saveEdits()
    }

    @Synchronized
    fun setDay(day: LocalDate, bookKey: String, ms: Long, pages: Int) {
        val key = day.toString()
        val map = _days.value[key].orEmpty()
        val next = DayEntry(ms.coerceAtLeast(0), pages.coerceAtLeast(0))
        val updated = if (next.ms == 0L && next.pages == 0) map - bookKey else map + (bookKey to next)
        _days.value = if (updated.isEmpty()) _days.value - key else _days.value + (key to updated)
        caps.getOrPut(key) { mutableMapOf() }[bookKey] = next
        _manual.value[key]?.get(bookKey)?.let { m ->
            val left = DayEntry(minOf(m.ms, next.ms), minOf(m.pages, next.pages))
            val mm = _manual.value[key].orEmpty().let { if (left.ms == 0L && left.pages == 0) it - bookKey else it + (bookKey to left) }
            _manual.value = if (mm.isEmpty()) _manual.value - key else _manual.value + (key to mm)
        }
        saveEdits()
        dirty = true
        save()
    }

    @Synchronized
    fun addManual(day: LocalDate, bookKey: String, ms: Long, pages: Int) {
        if (ms <= 0 && pages <= 0) return
        val key = day.toString()
        val mm = _manual.value[key].orEmpty()
        _manual.value = _manual.value + (key to (mm + (bookKey to ((mm[bookKey] ?: DayEntry()) + DayEntry(ms.coerceAtLeast(0), pages.coerceAtLeast(0))))))
        raiseCap(key, bookKey, ms, pages)
        saveEdits()
        adjust(day, bookKey, ms.coerceAtLeast(0), pages.coerceAtLeast(0))
    }

    @Synchronized
    fun add(bookKey: String, ms: Long, pages: Int) {
        if (ms <= 0 && pages <= 0) return
        val today = LocalDate.now().toString()
        val day = _days.value[today].orEmpty()
        val entry = (day[bookKey] ?: DayEntry()) + DayEntry(ms.coerceAtLeast(0), pages.coerceAtLeast(0))
        _days.value = _days.value + (today to (day + (bookKey to entry)))
        raiseCap(today, bookKey, ms, pages)
        dirty = true
    }

    @Synchronized
    fun adjust(day: LocalDate, bookKey: String, ms: Long, pages: Int) {
        if (ms == 0L && pages == 0) return
        val key = day.toString()
        val map = _days.value[key].orEmpty()
        val old = map[bookKey] ?: DayEntry()
        val next = DayEntry((old.ms + ms).coerceAtLeast(0), (old.pages + pages).coerceAtLeast(0))
        if (caps[key]?.containsKey(bookKey) == true) {
            caps.getOrPut(key) { mutableMapOf() }[bookKey] = next
            saveEdits()
        }
        val updated = if (next.ms == 0L && next.pages == 0) map - bookKey else map + (bookKey to next)
        _days.value = if (updated.isEmpty()) _days.value - key else _days.value + (key to updated)
        dirty = true
        save()
    }

    @Synchronized
    fun save() {
        if (!dirty) return
        dirty = false
        runCatching {
            val tmp = File(file.parentFile, "stats.json.tmp")
            tmp.writeText(toJson().toString())
            if (!tmp.renameTo(file)) file.writeText(tmp.readText()).also { tmp.delete() }
        }
    }

    fun toJson(): JSONObject = toJson(_days.value)

    private fun toJson(src: Map<String, Map<String, DayEntry>>): JSONObject = JSONObject().apply {
        src.forEach { (day, books) ->
            put(day, JSONObject().apply {
                books.forEach { (key, e) -> put(key, JSONObject().put("ms", e.ms).put("pages", e.pages)) }
            })
        }
    }

    @Synchronized
    fun merge(j: JSONObject?): Boolean {
        if (j == null) return false
        val result = _days.value.mapValues { it.value.toMutableMap() }.toMutableMap()
        var changed = false
        parse(j).forEach { (day, books) ->
            val mine = result.getOrPut(day) { mutableMapOf() }
            books.forEach { (key, e) ->
                val old = mine[key]
                if (old == null || e.ms > old.ms) {
                    val cap = caps[day]?.get(key)
                    val v = DayEntry(maxOf(e.ms, old?.ms ?: 0), maxOf(e.pages, old?.pages ?: 0))
                    val c = if (cap == null) v else DayEntry(minOf(v.ms, cap.ms), minOf(v.pages, cap.pages))
                    if (c != old) {
                        if (c.ms == 0L && c.pages == 0) mine.remove(key) else mine[key] = c
                        changed = true
                    }
                }
            }
        }
        if (changed) {
            _days.value = result
            dirty = true
            save()
        }
        return changed
    }

    private fun load(): Map<String, Map<String, DayEntry>> = runCatching {
        if (file.exists()) parse(JSONObject(file.readText())) else emptyMap()
    }.getOrElse { emptyMap() }

    private fun parse(j: JSONObject): Map<String, Map<String, DayEntry>> =
        j.keys().asSequence().associateWith { day ->
            val books = j.optJSONObject(day) ?: return@associateWith emptyMap()
            books.keys().asSequence().associateWith { key ->
                val e = books.optJSONObject(key)
                DayEntry(e?.optLong("ms") ?: 0, e?.optInt("pages") ?: 0)
            }
        }
}
