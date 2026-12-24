package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import android.content.Context
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator

data class Note(
    val id: String,
    val bookId: String,
    val locatorJson: String,
    val text: String,
    val note: String,
    val color: Long,
    val chapter: String?,
    val progression: Double,
    val createdAt: Long,
    val updatedAt: Long,
) {
    val locator: Locator? by lazy(LazyThreadSafetyMode.PUBLICATION) { runCatching { Locator.fromJSON(JSONObject(locatorJson)) }.getOrNull() }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("bookId", bookId)
        put("locator", locatorJson)
        put("text", text)
        put("note", note)
        put("color", String.format("#%08X", color))
        put("chapter", chapter)
        put("progression", progression)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
    }

    companion object {
        fun fromJson(json: JSONObject): Note = Note(
            id = json.getString("id"),
            bookId = json.getString("bookId"),
            locatorJson = json.getString("locator"),
            text = json.optString("text"),
            note = json.optString("note"),
            color = parseColor(json.optString("color")),
            chapter = if (json.isNull("chapter")) null else json.optString("chapter").takeIf { it.isNotEmpty() },
            progression = json.optDouble("progression", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            createdAt = json.optLong("createdAt"),
            updatedAt = json.optLong("updatedAt"),
        )

        private fun parseColor(value: String): Long =
            runCatching { value.removePrefix("#").toLong(16).let { if (value.length <= 7) it or 0xFF000000 else it } }
                .getOrDefault(0xFFE9C84A)
    }
}

object NoteColors {
    val presets: List<Pair<String, Long>> = listOf(
        tr("Жёлтый") to 0xFFE9C84A,
        tr("Зелёный") to 0xFF6FCF97,
        tr("Голубой") to 0xFF6FA8F5,
        tr("Розовый") to 0xFFF08FA8,
        tr("Фиолетовый") to 0xFFB79CFF,
        tr("Оранжевый") to 0xFFF2A65A,
        tr("Красный") to 0xFFEF6B6B,
        tr("Бирюзовый") to 0xFF4FD1C5,
    )
    val default: Long = presets.first().second
}

class NotesRepository(context: Context) {
    private val file = File(context.filesDir, "notes.json")
    private val mutex = Mutex()

    private val _notes = MutableStateFlow(load())
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()

    suspend fun create(
        bookId: String,
        locator: Locator,
        text: String,
        note: String,
        color: Long,
        chapter: String?,
    ): Note {
        val now = System.currentTimeMillis()
        val created = Note(
            id = UUID.randomUUID().toString(),
            bookId = bookId,
            locatorJson = locator.toJSON().toString(),
            text = text.trim(),
            note = note.trim(),
            color = color,
            chapter = chapter,
            progression = locator.locations.totalProgression ?: 0.0,
            createdAt = now,
            updatedAt = now,
        )
        update { it + created }
        return created
    }

    suspend fun edit(id: String, note: String, color: Long) {
        val now = System.currentTimeMillis()
        update { list -> list.map { if (it.id == id) it.copy(note = note.trim(), color = color, updatedAt = now) else it } }
    }

    suspend fun rewrite(id: String, locator: Locator, text: String, note: String, chapter: String?) {
        val now = System.currentTimeMillis()
        update { list ->
            list.map {
                if (it.id == id) it.copy(locatorJson = locator.toJSON().toString(), text = text.trim(), note = note.trim(), chapter = chapter, progression = locator.locations.totalProgression ?: 0.0, updatedAt = now) else it
            }
        }
    }

    var onDeleted: ((List<String>) -> Unit)? = null

    suspend fun delete(id: String) {
        update { list -> list.filterNot { it.id == id } }
        onDeleted?.invoke(listOf(id))
    }

    suspend fun deleteForBook(bookId: String) {
        val ids = _notes.value.filter { it.bookId == bookId }.map { it.id }
        update { list -> list.filterNot { it.bookId == bookId } }
        if (ids.isNotEmpty()) onDeleted?.invoke(ids)
    }

    suspend fun replaceAll(notes: List<Note>) = update { notes }

    suspend fun remapBook(from: String, to: String) {
        if (_notes.value.none { it.bookId == from }) return
        update { list -> list.map { if (it.bookId == from) it.copy(bookId = to) else it } }
    }

    private suspend fun update(transform: (List<Note>) -> List<Note>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val updated = transform(_notes.value)
            _notes.value = updated
            save(updated)
        }
    }

    private fun load(): List<Note> = try {
        if (!file.exists()) {
            emptyList()
        } else {
            val array = JSONObject(file.readText()).optJSONArray("notes") ?: JSONArray()
            (0 until array.length()).mapNotNull { i -> runCatching { Note.fromJson(array.getJSONObject(i)) }.getOrNull() }
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(notes: List<Note>) {
        val json = JSONObject().apply {
            put("version", 1)
            put("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } })
        }
        val tmp = File(file.parentFile, "notes.json.tmp")
        tmp.writeText(json.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(json.toString())
            tmp.delete()
        }
    }
}
