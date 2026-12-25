package com.flerty.wikiflerty.sync

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ForeignBook(
    val fingerprint: String,
    val title: String,
    val author: String,
    val progress: Double,
    val locatorJson: String?,
    val lastReadAt: Long,
    val meta: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("fingerprint", fingerprint)
        put("title", title)
        put("author", author)
        put("progress", progress)
        put("locator", locatorJson)
        put("lastReadAt", lastReadAt)
        meta?.let { put("meta", JSONObject(it)) }
    }

    companion object {
        fun fromJson(j: JSONObject) = ForeignBook(
            fingerprint = j.getString("fingerprint"),
            title = j.optString("title"),
            author = j.optString("author"),
            progress = j.optDouble("progress", 0.0).takeUnless { it.isNaN() } ?: 0.0,
            locatorJson = if (j.isNull("locator")) null else j.optString("locator").takeIf { it.isNotEmpty() },
            lastReadAt = j.optLong("lastReadAt"),
            meta = j.optJSONObject("meta")?.toString(),
        )
    }
}

data class SyncState(
    val syncSettings: Boolean = true,
    val settingsChangedAt: Long = 0,
    val libraryChangedAt: Long = 0,
    val flashcardsChangedAt: Long = 0,
    val deletedNotes: Map<String, Long> = emptyMap(),
    val deletedWords: Map<String, Long> = emptyMap(),
    val deletedBookmarks: Map<String, Long> = emptyMap(),
    val deletedCharacters: Map<String, Long> = emptyMap(),
    val foreignBooks: List<ForeignBook> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("version", 1)
        put("syncSettings", syncSettings)
        put("settingsChangedAt", settingsChangedAt)
        put("libraryChangedAt", libraryChangedAt)
        put("flashcardsChangedAt", flashcardsChangedAt)
        put("deletedNotes", JSONObject(deletedNotes))
        put("deletedWords", JSONObject(deletedWords))
        put("deletedBookmarks", JSONObject(deletedBookmarks))
        put("deletedCharacters", JSONObject(deletedCharacters))
        put("foreignBooks", JSONArray().apply { foreignBooks.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(j: JSONObject) = SyncState(
            syncSettings = j.optBoolean("syncSettings", true),
            settingsChangedAt = j.optLong("settingsChangedAt"),
            libraryChangedAt = j.optLong("libraryChangedAt"),
            flashcardsChangedAt = j.optLong("flashcardsChangedAt"),
            deletedNotes = j.optJSONObject("deletedNotes").toLongMap(),
            deletedWords = j.optJSONObject("deletedWords").toLongMap(),
            deletedBookmarks = j.optJSONObject("deletedBookmarks").toLongMap(),
            deletedCharacters = j.optJSONObject("deletedCharacters").toLongMap(),
            foreignBooks = j.optJSONArray("foreignBooks")?.let { a ->
                (0 until a.length()).mapNotNull { runCatching { ForeignBook.fromJson(a.getJSONObject(it)) }.getOrNull() }
            }.orEmpty(),
        )
    }
}

fun JSONObject?.toLongMap(): Map<String, Long> =
    this?.keys()?.asSequence()?.associateWith { optLong(it) }.orEmpty()

class SyncStateStore(context: Context) {
    private val file = File(context.filesDir, "sync_state.json")
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    @Synchronized
    fun update(transform: (SyncState) -> SyncState) {
        val updated = transform(_state.value)
        if (updated == _state.value) return
        _state.value = updated
        saver.execute { if (_state.value === updated) runCatching { com.flerty.wikiflerty.data.Safe.put(file, updated.toJson().toString()) } }
    }

    private fun load(): SyncState = runCatching {
        if (com.flerty.wikiflerty.data.Safe.has(file)) SyncState.fromJson(JSONObject(com.flerty.wikiflerty.data.Safe.text(file))) else SyncState()
    }.getOrElse { SyncState() }
}
