package com.flerty.wikiflerty.sync

import com.flerty.wikiflerty.tr
import android.content.Context
import android.net.Uri
import android.os.Build
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.ai.AiSettings
import com.flerty.wikiflerty.data.Book
import com.flerty.wikiflerty.data.BookCharacter
import com.flerty.wikiflerty.data.Bookmark
import com.flerty.wikiflerty.data.DictionaryEntry
import com.flerty.wikiflerty.data.Note
import com.flerty.wikiflerty.reader.ReaderSettings
import com.flerty.wikiflerty.ui.UiStyle
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class MergeReport(
    val notes: Int = 0,
    val words: Int = 0,
    val progress: Int = 0,
    val settings: Boolean = false,
    val bookmarks: Int = 0,
    val chats: Int = 0,
) {
    operator fun plus(o: MergeReport) =
        MergeReport(notes + o.notes, words + o.words, progress + o.progress, settings || o.settings, bookmarks + o.bookmarks, chats + o.chats)

    fun describe(): String {
        val parts = buildList {
            if (progress > 0) add(tr("прогресс книг: {0}", progress))
            if (notes > 0) add(tr("заметок: {0}", notes))
            if (bookmarks > 0) add(tr("закладок: {0}", bookmarks))
            if (words > 0) add(tr("слов: {0}", words))
            if (chats > 0) add(tr("чатов ИИ: {0}", chats))
            if (settings) add(tr("настройки"))
        }
        return if (parts.isEmpty()) tr("Всё уже совпадало") else tr("Обновлено — ") + parts.joinToString(", ")
    }
}

object Backup {
    private const val FOREIGN = "fp:"

    fun snapshot(app: App): JSONObject {
        val books = app.library.books.value
        val fpById = books.associate { it.id to it.fingerprint }
        val state = app.sync.store.state.value
        fun ref(bookId: String?): String? = when {
            bookId == null -> null
            bookId.startsWith(FOREIGN) -> bookId.removePrefix(FOREIGN)
            else -> fpById[bookId]
        }
        return JSONObject().apply {
            put("format", "wikiflerty")
            put("version", 1)
            put("savedAt", System.currentTimeMillis())
            put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("books", JSONArray().apply {
                books.filter { it.fingerprint != null }.forEach { b ->
                    put(
                        ForeignBook(b.fingerprint!!, b.title, b.author, b.progress, b.locatorJson, b.lastReadAt ?: 0, b.metaJson().toString()).toJson(),
                    )
                }
                state.foreignBooks.forEach { put(it.toJson()) }
            })
            put("notes", JSONArray().apply {
                app.notes.notes.value.forEach { n ->
                    val book = ref(n.bookId) ?: return@forEach
                    put(n.toJson().put("bookId", JSONObject.NULL).put("book", book))
                }
            })
            put("bookmarks", JSONArray().apply {
                app.bookmarks.bookmarks.value.forEach { b ->
                    val book = ref(b.bookId) ?: return@forEach
                    put(b.toJson().put("bookId", JSONObject.NULL).put("book", book))
                }
            })
            put("characters", JSONArray().apply {
                app.characters.characters.value.forEach { c ->
                    val book = ref(c.bookId) ?: return@forEach
                    put(c.toJson().put("bookId", JSONObject.NULL).put("book", book))
                }
            })
            put("illustrations", JSONArray().apply {
                app.illustrations.items.value.forEach { i ->
                    val book = ref(i.bookId) ?: return@forEach
                    put(i.toJson().put("bookId", JSONObject.NULL).put("book", book))
                }
            })
            put("customToc", JSONArray().apply {
                app.customToc.items.value.values.forEach { t ->
                    val book = ref(t.bookId) ?: return@forEach
                    put(t.toJson().put("bookId", JSONObject.NULL).put("book", book))
                }
            })
            put("dictionary", JSONArray().apply {
                app.dictionary.entries.value.forEach { e ->
                    put(e.toJson().put("bookId", JSONObject.NULL).put("book", ref(e.bookId) ?: JSONObject.NULL))
                }
            })
            put("stats", app.stats.toJson())
            put("achievements", app.achievements.toJson())
            put("freezes", app.streakFreeze.toJson())
            put("paperSessions", app.paper.toJson())
            put("aiHistory", JSONArray().apply {
                app.aiHistory.books().forEach { b ->
                    val fp = ref(b) ?: return@forEach
                    val records = app.aiHistory.load(b)
                    if (records.isNotEmpty()) put(JSONObject().put("book", fp).put("records", JSONArray().apply { records.forEach { put(it.toJson()) } }))
                }
            })
            put("heroes", JSONArray().apply {
                app.heroes.books().forEach { b ->
                    val fp = ref(b) ?: return@forEach
                    app.heroes.snapshot(b)?.let { put(it.put("book", fp)) }
                }
            })
            put("deletedNotes", JSONObject(state.deletedNotes))
            put("deletedWords", JSONObject(state.deletedWords))
            put("deletedBookmarks", JSONObject(state.deletedBookmarks))
            put("deletedCharacters", JSONObject(state.deletedCharacters))
            put("settings", JSONObject().apply {
                put("changedAt", state.settingsChangedAt)
                put("reader", app.readerSettings.saved.toJson())
                put("style", app.style.style.value.toJson())
                put("ai", app.ai.settings.value.toJson())
                put("extra", Extras.snapshot(app))
            })
            put("library", JSONObject().apply {
                val prefs = app.libraryPrefs.prefs.value
                put("changedAt", state.libraryChangedAt)
                put("prefs", prefs.toJson().put("bookOrder", JSONArray(prefs.bookOrder.mapNotNull { ref(it) }.distinct())))
            })
            put("flashcards", JSONObject().put("changedAt", state.flashcardsChangedAt).put("prefs", app.flashcards.prefs.value.toJson()))
        }
    }

    fun twins(books: List<com.flerty.wikiflerty.data.Book>, away: List<ForeignBook>): Map<String, String> {
        fun key(title: String, author: String): String? = if (title.isBlank() || author.isBlank()) null else title.trim().lowercase() + "\n" + author.trim().lowercase()
        val here = books.mapNotNull { it.fingerprint }.toSet()
        val there = away.map { it.fingerprint }.toSet()
        val mine = books.filter { !it.paper && it.fingerprint != null && it.fingerprint !in there }.groupBy { key(it.title, it.author) }
        return away.filter { it.fingerprint !in here && !it.fingerprint.startsWith("paper:") }.groupBy { key(it.title, it.author) }
            .mapNotNull { (k, list) -> if (k == null || list.size != 1) null else mine[k]?.singleOrNull()?.let { list[0].fingerprint to it.id } }.toMap()
    }

    private fun loose(locatorJson: String?): String? = locatorJson?.let { raw ->
        runCatching { JSONObject(raw).let { j -> j.put("href", "moved/" + j.optString("href").substringBefore('#')) }.toString() }.getOrNull()
    }

    suspend fun merge(app: App, remote: JSONObject, applySettings: Boolean): MergeReport {
        if (remote.optString("format") != "wikiflerty") throw IllegalArgumentException(tr("Это не файл WikiFlerty"))
        val books = app.library.books.value
        val twins = twins(books, remote.optJSONArray("books").objects().mapNotNull { runCatching { ForeignBook.fromJson(it) }.getOrNull() })
        val idByFp = twins + books.filter { it.fingerprint != null }.associate { it.fingerprint!! to it.id }
        fun localBookId(fp: String?): String? = fp?.let { idByFp[it] ?: (FOREIGN + it) }

        val state = app.sync.store.state.value
        val deletedNotes = maxMerge(state.deletedNotes, remote.optJSONObject("deletedNotes").toLongMap())
        val deletedWords = maxMerge(state.deletedWords, remote.optJSONObject("deletedWords").toLongMap())
        val deletedBookmarks = maxMerge(state.deletedBookmarks, remote.optJSONObject("deletedBookmarks").toLongMap())
        val deletedCharacters = maxMerge(state.deletedCharacters, remote.optJSONObject("deletedCharacters").toLongMap())

        val localNotes = app.notes.notes.value.associateBy { it.id }.toMutableMap()
        var notesChanged = 0
        remote.optJSONArray("notes").objects().forEach { j ->
            val bookId = localBookId(j.optString("book").takeIf { it.isNotEmpty() }) ?: return@forEach
            val note = runCatching { Note.fromJson(j.put("bookId", bookId)) }.getOrNull() ?: return@forEach
            val deletedAt = deletedNotes[note.id]
            if (deletedAt != null && deletedAt >= note.updatedAt) return@forEach
            val mine = localNotes[note.id]
            if (mine == null || note.updatedAt > mine.updatedAt) {
                localNotes[note.id] = note
                notesChanged++
            }
        }
        val notesAfter = localNotes.values.filter { n -> deletedNotes[n.id]?.let { it < n.updatedAt } ?: true }
        if (notesChanged > 0 || notesAfter.size != app.notes.notes.value.size) app.notes.replaceAll(notesAfter)

        val localMarks = app.bookmarks.bookmarks.value.associateBy { it.id }.toMutableMap()
        var marksChanged = 0
        remote.optJSONArray("bookmarks").objects().forEach { j ->
            val bookId = localBookId(j.optString("book").takeIf { it.isNotEmpty() }) ?: return@forEach
            val mark = runCatching { Bookmark.fromJson(j.put("bookId", bookId)) }.getOrNull() ?: return@forEach
            if (deletedBookmarks.containsKey(mark.id)) return@forEach
            val mine = localMarks[mark.id]
            if (mine == null || mark.updatedAt > mine.updatedAt) {
                localMarks[mark.id] = mark
                marksChanged++
            }
        }
        val marksAfter = localMarks.values.filterNot { deletedBookmarks.containsKey(it.id) }
        if (marksChanged > 0 || marksAfter.size != app.bookmarks.bookmarks.value.size) app.bookmarks.replaceAll(marksAfter)

        val localPeople = app.characters.characters.value.associateBy { it.id }.toMutableMap()
        var peopleChanged = 0
        remote.optJSONArray("characters").objects().forEach { j ->
            val bookId = localBookId(j.optString("book").takeIf { it.isNotEmpty() }) ?: return@forEach
            val person = runCatching { BookCharacter.fromJson(j.put("bookId", bookId)) }.getOrNull() ?: return@forEach
            val deletedAt = deletedCharacters[person.id]
            if (deletedAt != null && deletedAt >= person.updatedAt) return@forEach
            val mine = localPeople[person.id]
            if (mine == null || person.updatedAt > mine.updatedAt) {
                localPeople[person.id] = person
                peopleChanged++
            }
        }
        val peopleAfter = localPeople.values.filter { c -> deletedCharacters[c.id]?.let { it < c.updatedAt } ?: true }
        if (peopleChanged > 0 || peopleAfter.size != app.characters.characters.value.size) app.characters.replaceAll(peopleAfter)

        val localArt = app.illustrations.items.value.associateBy { it.key }.toMutableMap()
        var artChanged = 0
        remote.optJSONArray("illustrations").objects().forEach { j ->
            val bookId = localBookId(j.optString("book").takeIf { it.isNotEmpty() }) ?: return@forEach
            val art = runCatching { com.flerty.wikiflerty.data.Illustration.fromJson(j.put("bookId", bookId)) }.getOrNull() ?: return@forEach
            val mine = localArt[art.key]
            if (mine == null || art.updatedAt > mine.updatedAt) {
                localArt[art.key] = art
                artChanged++
            }
        }
        if (artChanged > 0) app.illustrations.replaceAll(localArt.values.toList())

        val localToc = app.customToc.items.value.toMutableMap()
        var tocChanged = 0
        remote.optJSONArray("customToc").objects().forEach { j ->
            val bookId = localBookId(j.optString("book").takeIf { it.isNotEmpty() }) ?: return@forEach
            val toc = runCatching { com.flerty.wikiflerty.data.BookToc.fromJson(j.put("bookId", bookId)) }.getOrNull() ?: return@forEach
            val mine = localToc[bookId]
            if (mine == null || toc.updatedAt > mine.updatedAt) {
                localToc[bookId] = toc
                tocChanged++
            }
        }
        if (tocChanged > 0) app.customToc.replaceAll(localToc.values.toList())

        val localWords = app.dictionary.entries.value.associateBy { it.id }.toMutableMap()
        var wordsChanged = 0
        remote.optJSONArray("dictionary").objects().forEach { j ->
            val fp = if (j.isNull("book")) null else j.optString("book").takeIf { it.isNotEmpty() }
            val entry = runCatching {
                DictionaryEntry.fromJson(j.put("bookId", localBookId(fp) ?: JSONObject.NULL))
            }.getOrNull() ?: return@forEach
            if (deletedWords.containsKey(entry.id)) return@forEach
            val mine = localWords[entry.id]
            if (mine != null) {
                if (entry.srs.last > mine.srs.last) {
                    localWords[entry.id] = mine.copy(srs = entry.srs)
                    wordsChanged++
                }
                return@forEach
            }
            localWords[entry.id] = entry
            wordsChanged++
        }
        val wordsAfter = localWords.values.filterNot { deletedWords.containsKey(it.id) }.sortedByDescending { it.createdAt }
        if (wordsChanged > 0 || wordsAfter.size != app.dictionary.entries.value.size) app.dictionary.replaceAll(wordsAfter)

        var progressChanged = 0
        val foreign = state.foreignBooks.associateBy { it.fingerprint }.toMutableMap()
        remote.optJSONArray("books").objects().forEach { j ->
            val fb = runCatching { ForeignBook.fromJson(j) }.getOrNull() ?: return@forEach
            val twin = twins[fb.fingerprint]
            val local = books.firstOrNull { it.fingerprint == fb.fingerprint } ?: books.firstOrNull { it.id == twin }
            if (local == null && fb.fingerprint.startsWith("paper:")) {
                app.library.restorePaper(fb.fingerprint, fb.title, fb.author, fb.progress, fb.lastReadAt, fb.meta?.let { JSONObject(it) })
                return@forEach
            }
            if (local != null) {
                if (fb.lastReadAt > (local.lastReadAt ?: 0L)) {
                    app.library.applyProgress(local.id, if (twin != null) loose(fb.locatorJson) else fb.locatorJson, fb.progress, fb.lastReadAt)
                    progressChanged++
                }
                fb.meta?.let { app.library.applyMeta(local.id, JSONObject(it)) }
            } else {
                val known = foreign[fb.fingerprint]
                val metaTime = { f: ForeignBook? -> f?.meta?.let { JSONObject(it).optLong("metaChangedAt") } ?: 0L }
                if (known == null || fb.lastReadAt > known.lastReadAt || metaTime(fb) > metaTime(known)) {
                    foreign[fb.fingerprint] = if (known != null && fb.lastReadAt < known.lastReadAt) known.copy(meta = fb.meta) else fb
                }
            }
        }

        app.stats.merge(remote.optJSONObject("stats"))
        app.achievements.merge(remote.optJSONObject("achievements"))
        app.streakFreeze.merge(remote.optJSONArray("freezes"))
        app.paper.merge(remote.optJSONArray("paperSessions"))
        var chatsChanged = 0
        remote.optJSONArray("aiHistory").objects().forEach { j ->
            val id = localBookId(j.optString("book").ifBlank { null }) ?: return@forEach
            val records = j.optJSONArray("records").objects().mapNotNull { runCatching { com.flerty.wikiflerty.data.AiRecord.fromJson(it) }.getOrNull() }
            chatsChanged += app.aiHistory.merge(id, records)
        }
        remote.optJSONArray("heroes").objects().forEach { j ->
            val id = localBookId(j.optString("book").ifBlank { null }) ?: return@forEach
            chatsChanged += app.heroes.merge(id, j)
        }

        var settingsApplied = false
        val remoteSettings = remote.optJSONObject("settings")
        val remoteChangedAt = remoteSettings?.optLong("changedAt") ?: 0L
        if (applySettings && remoteSettings != null && remoteChangedAt > state.settingsChangedAt) {
            remoteSettings.optJSONObject("reader")?.let { app.readerSettings.replace(ReaderSettings.fromJson(it)) }
            remoteSettings.optJSONObject("style")?.let { app.style.replace(UiStyle.fromJson(it)) }
            remoteSettings.optJSONObject("ai")?.let { app.ai.store.replace(AiSettings.fromJson(it)) }
            remoteSettings.optJSONObject("extra")?.let { Extras.apply(app, it) }
            settingsApplied = true
        }

        val remoteLibrary = remote.optJSONObject("library")
        val libraryAt = remoteLibrary?.optLong("changedAt") ?: 0L
        val libraryApplied = remoteLibrary != null && libraryAt > state.libraryChangedAt
        if (libraryApplied) {
            remoteLibrary?.optJSONObject("prefs")?.let { j ->
                val incoming = com.flerty.wikiflerty.data.LibraryPrefs.fromJson(j)
                val order = incoming.bookOrder.map { fp -> idByFp[fp] ?: (FOREIGN + fp) }
                app.libraryPrefs.replace { incoming.copy(bookOrder = order) }
            }
        }

        val remoteCards = remote.optJSONObject("flashcards")
        val cardsAt = remoteCards?.optLong("changedAt") ?: 0L
        remoteCards?.optJSONObject("prefs")?.let { j ->
            val other = com.flerty.wikiflerty.data.FlashcardPrefs.fromJson(j)
            val newer = cardsAt > state.flashcardsChangedAt
            app.flashcards.replace { mine ->
                val days = mine.history.keys + other.history.keys
                val history = days.associateWith { d ->
                    val a = mine.history[d]
                    val b = other.history[d]
                    when {
                        a == null -> b!!
                        b == null -> a
                        else -> if (b.first > a.first) b else a
                    }
                }.entries.sortedByDescending { it.key }.take(400).associate { it.key to it.value }
                val base = if (newer) mine.copy(newPerDay = other.newPerDay, direction = other.direction, autoSpeak = other.autoSpeak) else mine
                val day = maxOf(mine.newDay, other.newDay)
                val count = maxOf(if (mine.newDay == day) mine.newCount else 0, if (other.newDay == day) other.newCount else 0)
                base.copy(history = history, newDay = day, newCount = count)
            }
        }

        app.sync.store.update {
            it.copy(
                deletedNotes = deletedNotes,
                deletedWords = deletedWords,
                deletedBookmarks = deletedBookmarks,
                deletedCharacters = deletedCharacters,
                foreignBooks = foreign.values.toList(),
                settingsChangedAt = if (settingsApplied) remoteChangedAt else it.settingsChangedAt,
                libraryChangedAt = if (libraryApplied) libraryAt else it.libraryChangedAt,
                flashcardsChangedAt = maxOf(it.flashcardsChangedAt, cardsAt),
            )
        }
        return MergeReport(notesChanged, wordsChanged, progressChanged, settingsApplied, marksChanged, chatsChanged)
    }

    suspend fun onBookAdded(app: App, book: Book) {
        val own = book.fingerprint ?: return
        val away = app.sync.store.state.value.foreignBooks
        val fp = if (away.any { it.fingerprint == own }) own else twins(app.library.books.value, away).entries.firstOrNull { it.value == book.id }?.key ?: own
        app.notes.remapBook(FOREIGN + fp, book.id)
        app.bookmarks.remapBook(FOREIGN + fp, book.id)
        app.characters.remapBook(FOREIGN + fp, book.id)
        app.illustrations.remapBook(FOREIGN + fp, book.id)
        app.dictionary.remapBook(FOREIGN + fp, book.id)
        app.aiHistory.rename(FOREIGN + fp, book.id)
        app.heroes.rename(FOREIGN + fp, book.id)
        app.libraryPrefs.replace { p -> if (FOREIGN + fp in p.bookOrder) p.copy(bookOrder = p.bookOrder.map { if (it == FOREIGN + fp) book.id else it }) else p }
        val foreign = app.sync.store.state.value.foreignBooks.firstOrNull { it.fingerprint == fp } ?: return
        app.library.applyProgress(book.id, if (fp != own) loose(foreign.locatorJson) else foreign.locatorJson, foreign.progress, foreign.lastReadAt)
        foreign.meta?.let { app.library.applyMeta(book.id, JSONObject(it)) }
        app.sync.store.update { s -> s.copy(foreignBooks = s.foreignBooks.filterNot { it.fingerprint == fp }) }
    }

    suspend fun export(app: App, context: Context, target: Uri, includeBooks: Boolean) = withContext(Dispatchers.IO) {
        val json = snapshot(app).toString()
        val out = context.contentResolver.openOutputStream(target) ?: throw IllegalStateException(tr("Не удалось создать файл"))
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(json.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            app.heroes.books().forEach { b ->
                val fp = app.library.books.value.firstOrNull { it.id == b }?.fingerprint ?: b.removePrefix(FOREIGN).takeIf { b.startsWith(FOREIGN) } ?: return@forEach
                app.heroes.load(b).forEach { h ->
                    val avatar = app.heroes.avatar(b, h.id)
                    if (avatar.exists()) {
                        zip.putNextEntry(ZipEntry("heroes/$fp/${h.id}.jpg"))
                        avatar.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }
            app.characters.avatars().forEach { (id, file) ->
                if (app.characters.characters.value.any { it.id == id }) {
                    zip.putNextEntry(ZipEntry("people/$id.jpg"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            app.library.books.value.forEach { book ->
                val fp = book.fingerprint ?: return@forEach
                val cover = app.library.customCover(book) ?: return@forEach
                zip.putNextEntry(ZipEntry("covers/$fp.jpg"))
                cover.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            listOf(app.style.backgroundImage, app.style.backgroundVideo).forEach { file ->
                if (!file.exists()) return@forEach
                zip.putNextEntry(ZipEntry("background/${file.name}"))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            if (includeBooks) {
                app.library.books.value.forEach { book ->
                    val file = if (book.isPdf) app.library.pdfFile(book) else app.library.bookFile(book)
                    if (!file.exists()) return@forEach
                    zip.putNextEntry(ZipEntry("books/${book.fingerprint ?: book.id}.${if (book.isPdf) "pdf" else "epub"}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    suspend fun import(app: App, context: Context, source: Uri): MergeReport = withContext(Dispatchers.IO) {
        val tempDir = File(context.cacheDir, "import").apply { deleteRecursively(); mkdirs() }
        var backup: JSONObject? = null
        var booksAdded = 0
        val avatars = mutableMapOf<Pair<String, String>, ByteArray>()
        val faces = mutableMapOf<String, ByteArray>()
        val covers = mutableMapOf<String, ByteArray>()
        val backgrounds = mutableMapOf<String, ByteArray>()
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IllegalStateException(tr("Не удалось открыть файл"))
            val bytes = input.use { it.readBytes() }
            if (bytes.isNotEmpty() && bytes[0] == '{'.code.toByte()) {
                backup = JSONObject(String(bytes, Charsets.UTF_8))
            } else {
                ZipInputStream(bytes.inputStream()).use { zip ->
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        when {
                            entry.name == "backup.json" -> backup = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                            entry.name.startsWith("covers/") && entry.name.endsWith(".jpg") -> {
                                covers[entry.name.removePrefix("covers/").removeSuffix(".jpg")] = zip.readBytes()
                            }
                            entry.name.startsWith("background/") -> {
                                backgrounds[entry.name.removePrefix("background/")] = zip.readBytes()
                            }
                            entry.name.startsWith("people/") && entry.name.endsWith(".jpg") -> {
                                faces[entry.name.removePrefix("people/").removeSuffix(".jpg")] = zip.readBytes()
                            }
                            entry.name.startsWith("heroes/") && entry.name.endsWith(".jpg") -> {
                                val parts = entry.name.removePrefix("heroes/").removeSuffix(".jpg").split('/')
                                if (parts.size == 2) avatars[parts[0] to parts[1]] = zip.readBytes()
                            }
                            entry.name.startsWith("books/") && (entry.name.endsWith(".epub") || entry.name.endsWith(".pdf")) -> {
                                val file = File(tempDir, File(entry.name).name)
                                file.outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                }
            }
            tempDir.listFiles()?.forEach { file ->
                if (app.library.import(Uri.fromFile(file)).isSuccess) booksAdded++
            }
            val data = backup ?: throw IllegalArgumentException(tr("В файле нет данных WikiFlerty"))
            merge(app, data, applySettings = app.sync.store.state.value.syncSettings).also {
                lastImportedBooks = booksAdded
                val idByFp = app.library.books.value.filter { it.fingerprint != null }.associate { it.fingerprint!! to it.id }
                avatars.forEach { (key, bytes) ->
                    val bookId = idByFp[key.first] ?: (FOREIGN + key.first)
                    val file = app.heroes.avatar(bookId, key.second)
                    if (!file.exists()) runCatching { file.writeBytes(bytes) }
                }
                faces.forEach { (id, bytes) ->
                    if (!app.characters.avatar(id).exists()) app.characters.applyAvatar(id, bytes, System.currentTimeMillis())
                }
                covers.forEach { (fp, bytes) ->
                    val book = app.library.books.value.firstOrNull { it.fingerprint == fp } ?: return@forEach
                    if (book.coverRemoved || app.library.customCover(book) != null) return@forEach
                    app.library.applyCover(book.id, bytes, System.currentTimeMillis())
                }
                if (backgrounds.isNotEmpty() && app.sync.store.state.value.syncSettings) {
                    backgrounds.forEach { (name, bytes) ->
                        val file = when (name) {
                            app.style.backgroundImage.name -> app.style.backgroundImage
                            app.style.backgroundVideo.name -> app.style.backgroundVideo
                            else -> return@forEach
                        }
                        runCatching { file.writeBytes(bytes) }
                    }
                    app.style.backgroundTick.value++
                }
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    var lastImportedBooks = 0
        private set

    private fun maxMerge(a: Map<String, Long>, b: Map<String, Long>): Map<String, Long> =
        (a.keys + b.keys).associateWith { maxOf(a[it] ?: 0L, b[it] ?: 0L) }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
