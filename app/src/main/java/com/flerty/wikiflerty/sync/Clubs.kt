package com.flerty.wikiflerty.sync

import android.content.Context
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.data.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Clubs(private val app: App) {
    data class Member(val login: String, val p: Double, val ch: Int, val chTitle: String, val at: Long)
    data class Club(val id: String, val owner: String, val book: String, val title: String, val author: String, val members: List<Member>, val invites: List<String>, val ver: Long)
    data class Invite(val id: String, val from: String, val book: String, val title: String, val author: String, val members: Int)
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
    data class BookState(val club: Club, val notes: List<Note>, val locked: List<Locked>)

    private val prefs = app.getSharedPreferences("clubs", Context.MODE_PRIVATE)
    private val _clubs = MutableStateFlow<List<Club>>(emptyList())
    val clubs: StateFlow<List<Club>> = _clubs.asStateFlow()
    private val _invites = MutableStateFlow<List<Invite>>(emptyList())
    val invites: StateFlow<List<Invite>> = _invites.asStateFlow()
    private val _open = MutableStateFlow<BookState?>(null)
    val open: StateFlow<BookState?> = _open.asStateFlow()
    private val _hidden = MutableStateFlow(prefs.getStringSet("hidden", emptySet()).orEmpty().toSet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    val me: String? get() = app.account.state.value.login

    fun key(title: String, author: String): String = app.community.bookRoom(title, author)

    fun key(book: Book): String = key(book.title, book.author)

    fun clubFor(book: Book): Club? = key(book).let { k -> _clubs.value.firstOrNull { it.book == k } }

    fun clubFor(title: String, author: String): Club? = key(title, author).let { k -> _clubs.value.firstOrNull { it.book == k } }

    fun inviteFor(book: Book): Invite? = key(book).let { k -> _invites.value.firstOrNull { it.book == k } }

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
            Invite(it.optString("id"), it.optString("from"), it.optString("book"), it.optString("title"), it.optString("author"), it.optInt("members"))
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
            val c = parseClub(call("create") { put("key", key(book)); put("title", book.title); put("author", book.author) }.getJSONObject("club"))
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

    suspend fun answer(invite: Invite, accept: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { applyList(call("answer") { put("club", invite.id); put("on", accept) }) }
    }

    suspend fun leave(club: Club): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            applyList(call("leave") { put("club", club.id) })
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
            )
            upsert(st.club)
            _open.value = st
            st
        }
    }

    fun closeBook() {
        _open.value = null
    }

    private fun replaceNote(n: Note) {
        val st = _open.value ?: return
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

    suspend fun react(club: Club, note: Note, kind: String): Result<Note> = withContext(Dispatchers.IO) {
        runCatching { parseNote(call("react") { put("club", club.id); put("id", note.id); put("kind", kind) }.getJSONObject("note")).also(::replaceNote) }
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
