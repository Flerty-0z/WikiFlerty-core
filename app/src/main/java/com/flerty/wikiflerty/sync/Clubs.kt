package com.flerty.wikiflerty.sync

import android.content.Context
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Clubs(private val app: App) {
    data class Member(val login: String, val p: Double, val ch: Int, val chTitle: String, val at: Long)
    data class Club(val id: String, val owner: String, val book: String, val title: String, val author: String, val members: List<Member>, val invites: List<String>, val ver: Long, val src: String = "")
    data class Invite(val id: String, val from: String, val book: String, val title: String, val author: String, val members: Int, val src: String = "")
    data class Event(val kind: String, val from: String, val ch: Int, val title: String, val at: Long)
    data class Reply(val id: Long, val from: String, val text: String, val at: Long)
    data class Note(
        val id: Long,
        val ref: String,
        val from: String,
        val ch: Int,
        val p: Double,
        val loc: String,
        val excerpt: String,
        val text: String,
        val color: String,
        val at: Long,
        val reacts: Map<String, List<String>>,
        val replies: List<Reply>,
    )
    data class Locked(val ch: Int, val count: Int)
    data class BookState(val club: Club, val notes: List<Note>, val locked: List<Locked>, val events: List<Event> = emptyList(), val hiddenEvents: Int = 0)

    private val prefs = app.getSharedPreferences("clubs", Context.MODE_PRIVATE)
    private val _clubs = MutableStateFlow<List<Club>>(emptyList())
    val clubs: StateFlow<List<Club>> = _clubs.asStateFlow()
    private val _invites = MutableStateFlow<List<Invite>>(emptyList())
    val invites: StateFlow<List<Invite>> = _invites.asStateFlow()
    private val _open = MutableStateFlow<BookState?>(null)
    val open: StateFlow<BookState?> = _open.asStateFlow()
    private val _hidden = MutableStateFlow(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _links = MutableStateFlow(
        prefs.all.mapNotNull { (k, v) -> if (k.startsWith("book:") && v is String) k.removePrefix("book:") to v else null }.toMap(),
    )
    val links: StateFlow<Map<String, String>> = _links.asStateFlow()

    val me: String? get() = app.account.state.value.login

    fun key(title: String, author: String): String = app.community.bookRoom(title, author)

    fun key(book: Book): String = key(book.title, book.author)

    fun owns(club: Club, bookId: String?, title: String, author: String): Boolean =
        club.book == key(title, author) || (bookId != null && _links.value[club.id] == bookId)

    fun clubFor(book: Book): Club? = clubFor(book.id, book.title, book.author)

    fun clubFor(bookId: String?, title: String, author: String): Club? = _clubs.value.firstOrNull { owns(it, bookId, title, author) }

    fun inviteFor(book: Book): Invite? = key(book).let { k -> _invites.value.firstOrNull { it.book == k || same(book, it.title, it.author) } }

    fun link(clubId: String, bookId: String) {
        _links.value = _links.value + (clubId to bookId)
        prefs.edit().putString("book:$clubId", bookId).apply()
    }

    private fun unlink(clubId: String) {
        if (clubId !in _links.value) return
        _links.value = _links.value - clubId
        prefs.edit().remove("book:$clubId").apply()
    }

    fun bookFor(clubId: String?, book: String, title: String, author: String): Book? {
        val books = app.library.books.value
        clubId?.let { id -> _links.value[id]?.let { bid -> books.firstOrNull { it.id == bid }?.let { return it } } }
        books.firstOrNull { key(it) == book }?.let { return it }
        val hit = books.firstOrNull { same(it, title, author) } ?: return null
        clubId?.let { link(it, hit.id) }
        return hit
    }

    fun bookFor(club: Club): Book? = bookFor(club.id, club.book, club.title, club.author)

    fun waiting(): List<Club> = _clubs.value.filter { bookFor(it) == null }

    fun same(b: Book, title: String, author: String): Boolean = same(b.title, b.author, title, author)

    fun same(title1: String, author1: String, title: String, author: String): Boolean {
        val t1 = norm(title1)
        val t2 = norm(title)
        if (t1.isEmpty() || t2.isEmpty()) return false
        val titleOk = t1 == t2 || (minOf(t1.length, t2.length) >= 6 && (t1.startsWith(t2) || t2.startsWith(t1)))
        if (!titleOk) return false
        val a1 = words(author1)
        val a2 = words(author)
        return a1.isEmpty() || a2.isEmpty() || a1.any { it in a2 }
    }

    fun score(title1: String, author1: String, title: String, author: String): Int {
        val t1 = norm(title1)
        val t2 = norm(title)
        if (t1.isEmpty() || t2.isEmpty()) return 0
        val a1 = words(author1)
        val a2 = words(author)
        val authorOk = a1.isNotEmpty() && a2.isNotEmpty() && a1.any { it in a2 }
        val t = when {
            t1 == t2 -> 4
            t1.startsWith(t2) || t2.startsWith(t1) -> 3
            t1.contains(t2) || t2.contains(t1) -> 2
            words(title1).intersect(words(title)).isNotEmpty() -> 1
            else -> 0
        }
        return if (t == 0) 0 else t * 2 + if (authorOk) 3 else 0
    }

    private fun norm(s: String): String = s.lowercase().replace('ё', 'е').replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun words(s: String): Set<String> = norm(s).split(' ').filter { it.length >= 3 }.toSet()

    fun joinedAt(id: String): Long {
        val saved = prefs.getLong("joined:$id", 0L)
        if (saved > 0) return saved
        val now = System.currentTimeMillis()
        prefs.edit().putLong("joined:$id", now).apply()
        return now
    }

    fun isHidden(noteId: String): Boolean = noteId in _hidden.value

    fun setHidden(noteId: String, value: Boolean) {
        val next = if (value) _hidden.value + noteId else _hidden.value - noteId
        _hidden.value = next
        prefs.edit().putStringSet("hidden", next).apply()
    }

    private fun call(op: String, fill: JSONObject.() -> Unit = {}): JSONObject =
        app.account.chat("club/$op", JSONObject().apply(fill))

    private fun applyList(j: JSONObject) {
        if (j.has("clubs")) _clubs.value = j.optJSONArray("clubs").objects().map(::parseClub)
        if (j.has("invites")) _invites.value = j.optJSONArray("invites").objects().map {
            Invite(it.optString("id"), it.optString("from"), it.optString("book"), it.optString("title"), it.optString("author"), it.optInt("members"), it.optString("src"))
        }
    }

    private fun upsert(club: Club) {
        val list = _clubs.value
        _clubs.value = if (list.any { it.id == club.id }) list.map { if (it.id == club.id) club else it } else list + club
        _open.value?.let { st -> if (st.club.id == club.id) _open.value = st.copy(club = club) }
    }

    suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (me == null) {
                _clubs.value = emptyList()
                _invites.value = emptyList()
                return@runCatching
            }
            applyList(call("list"))
        }
    }

    suspend fun create(book: Book): Result<Club> = withContext(Dispatchers.IO) {
        runCatching {
            val c = parseClub(call("create") {
                put("key", key(book)); put("title", book.title); put("author", book.author)
                app.opds.source(book.id)?.let { put("src", it) }
            }.getJSONObject("club"))
            upsert(c)
            c
        }
    }

    suspend fun invite(club: Club, login: String): Result<Club> = withContext(Dispatchers.IO) {
        runCatching {
            val c = parseClub(call("invite") { put("club", club.id); put("login", login.trim().lowercase()) }.getJSONObject("club"))
            upsert(c)
            c
        }
    }

    suspend fun cancel(club: Club, login: String): Result<Club> = withContext(Dispatchers.IO) {
        runCatching {
            val c = parseClub(call("cancel") { put("club", club.id); put("login", login) }.getJSONObject("club"))
            upsert(c)
            c
        }
    }

    suspend fun kick(club: Club, login: String): Result<Club> = withContext(Dispatchers.IO) {
        runCatching {
            val c = parseClub(call("kick") { put("club", club.id); put("login", login) }.getJSONObject("club"))
            upsert(c)
            c
        }
    }

    suspend fun offerSource(club: Club, book: Book) = withContext(Dispatchers.IO) {
        if (club.src.isNotBlank()) return@withContext
        val src = app.opds.source(book.id) ?: return@withContext
        runCatching { upsert(parseClub(call("source") { put("club", club.id); put("src", src) }.getJSONObject("club"))) }
    }

    suspend fun fetchBook(clubId: String, src: String, title: String, author: String, progress: (Long) -> Unit): Result<Book> = withContext(Dispatchers.IO) {
        runCatching {
            val file = app.opds.fetchSource(src, listOf(title, author).filter { it.isNotBlank() }.joinToString(" - "), progress)
            val book = app.library.import(android.net.Uri.fromFile(file)).getOrThrow()
            file.delete()
            link(clubId, book.id)
            book
        }
    }

    suspend fun answer(invite: Invite, accept: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { applyList(call("answer") { put("club", invite.id); put("on", accept) }) }
    }

    suspend fun leave(club: Club): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            applyList(call("leave") { put("club", club.id) })
            unlink(club.id)
            if (_open.value?.club?.id == club.id) _open.value = null
        }
    }

    suspend fun progress(club: Club, p: Double, ch: Int, chTitle: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call("progress") { put("club", club.id); put("p", p); put("ch", ch); put("chTitle", chTitle) }
            Unit
        }
    }

    suspend fun load(club: Club, p: Double): Result<BookState> = withContext(Dispatchers.IO) {
        runCatching {
            val j = call("state") { put("club", club.id); put("p", p) }
            val st = BookState(
                club = parseClub(j),
                notes = j.optJSONArray("notes").objects().map(::parseNote),
                locked = j.optJSONArray("locked").objects().map { Locked(it.optInt("ch"), it.optInt("count")) },
                events = j.optJSONArray("events").objects().map { Event(it.optString("kind"), it.optString("from"), it.optInt("ch"), it.optString("title"), it.optLong("at")) },
                hiddenEvents = j.optInt("hiddenEvents"),
            )
            upsert(st.club)
            val shown = if (wanted.isEmpty()) st else st.copy(notes = st.notes.map(::applyWanted))
            _open.value = shown
            shown
        }
    }

    fun closeBook() {
        _open.value = null
    }

    private fun replaceNote(raw: Note) {
        val st = _open.value ?: return
        val n = applyWanted(raw)
        _open.value = st.copy(notes = if (st.notes.any { it.id == n.id }) st.notes.map { if (it.id == n.id) n else it } else st.notes + n)
    }

    suspend fun share(club: Club, ref: String, ch: Int, p: Double, loc: String, excerpt: String, text: String, color: String): Result<Note> = withContext(Dispatchers.IO) {
        runCatching {
            val n = parseNote(call("note") {
                put("club", club.id); put("ref", ref); put("ch", ch); put("p", p); put("loc", loc)
                put("excerpt", excerpt.take(600)); put("text", text.take(2000)); put("color", color)
            }.getJSONObject("note"))
            replaceNote(n)
            n
        }
    }

    suspend fun unshare(club: Club, ref: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call("unnote") { put("club", club.id); put("ref", ref) }
            val mine = me
            _open.value?.let { st -> _open.value = st.copy(notes = st.notes.filterNot { it.ref == ref && it.from == mine }) }
            Unit
        }
    }

    private val reactLock = kotlinx.coroutines.sync.Mutex()

    private fun toggled(n: Note, kind: String): Note {
        val login = me ?: return n
        val list = n.reacts[kind].orEmpty()
        val next = if (login in list) list - login else list + login
        return n.copy(reacts = (n.reacts + (kind to next)).filterValues { it.isNotEmpty() })
    }

    private val wanted = java.util.concurrent.ConcurrentHashMap<Pair<Long, String>, Boolean>()
    private val served = java.util.concurrent.ConcurrentHashMap<Pair<Long, String>, Boolean>()
    private val reactJobs = java.util.concurrent.ConcurrentHashMap<Pair<Long, String>, kotlinx.coroutines.Job>()

    private fun mineIn(n: Note, kind: String): Boolean = me != null && me in n.reacts[kind].orEmpty()

    private fun withMine(n: Note, kind: String, on: Boolean): Note {
        val login = me ?: return n
        val list = n.reacts[kind].orEmpty()
        if ((login in list) == on) return n
        val next = if (on) list + login else list - login
        return n.copy(reacts = (n.reacts + (kind to next)).filterValues { it.isNotEmpty() })
    }

    private fun applyWanted(n: Note): Note {
        var out = n
        wanted.forEach { (key, on) -> if (key.first == n.id) out = withMine(out, key.second, on) }
        return out
    }

    fun react(club: Club, note: Note, kind: String) {
        val current = _open.value?.notes?.firstOrNull { it.id == note.id } ?: note
        val key = note.id to kind
        served.putIfAbsent(key, mineIn(current, kind))
        val want = !mineIn(current, kind)
        wanted[key] = want
        replaceNote(withMine(current, kind, want))
        reactJobs[key]?.cancel()
        reactJobs[key] = app.appScope.launch {
            kotlinx.coroutines.delay(420)
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                reactLock.withLock {
                    val goal = wanted[key] ?: return@withLock
                    if (served[key] == goal) {
                        wanted.remove(key)
                        served.remove(key)
                        return@withLock
                    }
                    runCatching { parseNote(call("react") { put("club", club.id); put("id", note.id); put("kind", kind) }.getJSONObject("note")) }
                        .onSuccess { fresh ->
                            served[key] = mineIn(fresh, kind)
                            if (wanted[key] == served[key] && reactJobs[key]?.isActive != true) {
                                wanted.remove(key)
                                served.remove(key)
                            }
                            replaceNote(fresh)
                        }
                        .onFailure {
                            val back = served.remove(key)
                            wanted.remove(key)
                            if (back != null) _open.value?.notes?.firstOrNull { it.id == note.id }?.let { replaceNote(withMine(it, kind, back)) }
                        }
                }
            }
        }
    }

    suspend fun reply(club: Club, note: Note, text: String): Result<Note> = withContext(Dispatchers.IO) {
        runCatching { parseNote(call("reply") { put("club", club.id); put("id", note.id); put("text", text) }.getJSONObject("note")).also(::replaceNote) }
    }

    private fun parseClub(j: JSONObject): Club = Club(
        id = j.optString("id"),
        owner = j.optString("owner"),
        book = j.optString("book"),
        title = j.optString("title"),
        author = j.optString("author"),
        members = j.optJSONArray("members").objects().map { Member(it.optString("login"), it.optDouble("p", 0.0), it.optInt("ch"), it.optString("chTitle"), it.optLong("at")) },
        invites = j.optJSONArray("invites").strings(),
        ver = j.optLong("ver"),
        src = j.optString("src"),
    )

    private fun parseNote(j: JSONObject): Note {
        val reacts = mutableMapOf<String, List<String>>()
        j.optJSONObject("reacts")?.let { r -> r.keys().forEach { k -> reacts[k] = r.optJSONArray(k).strings() } }
        return Note(
            id = j.optLong("id"),
            ref = j.optString("ref"),
            from = j.optString("from"),
            ch = j.optInt("ch"),
            p = j.optDouble("p", 0.0),
            loc = j.optString("loc"),
            excerpt = j.optString("excerpt"),
            text = j.optString("text"),
            color = j.optString("color"),
            at = j.optLong("at"),
            reacts = reacts,
            replies = j.optJSONArray("replies").objects().map { Reply(it.optLong("id"), it.optString("from"), it.optString("text"), it.optLong("at")) },
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
    private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
}
