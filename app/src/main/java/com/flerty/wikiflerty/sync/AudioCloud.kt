package com.flerty.wikiflerty.sync

import android.content.Context
import android.net.Uri
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.audio.AudioChapter
import com.flerty.wikiflerty.audio.AudioMark
import com.flerty.wikiflerty.audio.AudioTrack
import com.flerty.wikiflerty.audio.Audiobook
import com.flerty.wikiflerty.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

class AudioCloud(private val app: App) {
    data class Track(val fp: String, val ext: String, val size: Long, val title: String, val ms: Long)
    data class Remote(
        val id: String,
        val title: String,
        val author: String,
        val tracks: List<Track>,
        val chapters: List<AudioChapter>,
        val track: Int,
        val pos: Long,
        val speed: Float,
        val played: Long,
        val marks: List<AudioMark>,
    ) {
        val size: Long get() = tracks.sumOf { it.size }
    }

    private val prefs = app.getSharedPreferences("audiocloud", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val _remote = MutableStateFlow<List<Remote>>(emptyList())
    val remote: StateFlow<List<Remote>> = _remote.asStateFlow()
    private val _busy = MutableStateFlow<Map<String, Float>>(emptyMap())
    val busy: StateFlow<Map<String, Float>> = _busy.asStateFlow()

    fun inCloud(id: String): Boolean = _remote.value.any { it.id == id }

    fun missing(): List<Remote> {
        val local = app.audiobooks.books.value.map { it.id }.toSet()
        return _remote.value.filter { it.id !in local }
    }

    @OptIn(FlowPreview::class)
    fun start() {
        app.appScope.launch {
            app.audiobooks.books.debounce(20_000).collect { list ->
                if (app.account.state.value.login == null) return@collect
                for (b in list) {
                    val played = b.lastPlayedAt ?: continue
                    if (!inCloud(b.id) || played <= prefs.getLong("pushed:${b.id}", 0L)) continue
                    val tracks = remoteTracks(b.id) ?: continue
                    runCatching { put(b, tracks) }
                }
            }
        }
    }

    suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (app.account.state.value.login == null) {
                _remote.value = emptyList()
                return@runCatching
            }
            val arr = app.account.api("audio/list").optJSONArray("books") ?: JSONArray()
            _remote.value = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::parse) }
            for (r in _remote.value) {
                val local = app.audiobooks.find(r.id) ?: continue
                if (r.played > (local.lastPlayedAt ?: 0L) + 1000) {
                    app.audiobooks.update(r.id) { it.copy(track = r.track.coerceIn(0, it.tracks.lastIndex), positionMs = r.pos, speed = r.speed, lastPlayedAt = r.played, marks = r.marks) }
                    prefs.edit().putLong("pushed:${r.id}", r.played).apply()
                }
            }
        }
    }

    private fun remoteTracks(id: String): List<Track>? = _remote.value.firstOrNull { it.id == id }?.tracks

    private fun put(b: Audiobook, tracks: List<Track>) {
        val json = JSONObject()
            .put("id", b.id).put("title", b.title).put("author", b.author)
            .put("tracks", JSONArray().apply { tracks.forEach { put(JSONObject().put("fp", it.fp).put("ext", it.ext).put("size", it.size).put("title", it.title).put("ms", it.ms)) } })
            .put("chapters", JSONArray().apply { b.chapters.forEach { put(JSONObject().put("title", it.title).put("track", it.track).put("ms", it.startMs)) } })
            .put("track", b.track).put("pos", b.positionMs).put("speed", b.speed.toDouble())
            .put("played", b.lastPlayedAt ?: 0L)
            .put("marks", JSONArray().apply { b.marks.forEach { put(JSONObject().put("track", it.track).put("ms", it.ms).put("at", it.at)) } })
        val at = b.lastPlayedAt ?: System.currentTimeMillis()
        app.account.api("audio/put", JSONObject().put("id", b.id).put("at", at).put("book", json))
        prefs.edit().putLong("pushed:${b.id}", at).apply()
        val r = parse(json) ?: return
        _remote.value = listOf(r) + _remote.value.filterNot { it.id == b.id }
    }

    private fun parse(o: JSONObject): Remote? {
        val ts = o.optJSONArray("tracks") ?: return null
        val tracks = (0 until ts.length()).mapNotNull { i -> ts.optJSONObject(i)?.let { Track(it.optString("fp"), it.optString("ext"), it.optLong("size"), it.optString("title"), it.optLong("ms")) } }
        if (tracks.isEmpty()) return null
        val ch = o.optJSONArray("chapters") ?: JSONArray()
        val mk = o.optJSONArray("marks") ?: JSONArray()
        return Remote(
            id = o.optString("id").ifBlank { return null },
            title = o.optString("title"),
            author = o.optString("author"),
            tracks = tracks,
            chapters = (0 until ch.length()).mapNotNull { i -> ch.optJSONObject(i)?.let { AudioChapter(it.optString("title"), it.optInt("track"), it.optLong("ms")) } },
            track = o.optInt("track"),
            pos = o.optLong("pos"),
            speed = o.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 3f),
            played = o.optLong("played"),
            marks = (0 until mk.length()).mapNotNull { i -> mk.optJSONObject(i)?.let { AudioMark(it.optInt("track"), it.optLong("ms"), it.optLong("at")) } },
        )
    }

    private fun extOf(uri: String, fallback: String = "mp3"): String {
        val name = Uri.parse(uri).lastPathSegment.orEmpty().substringAfterLast('/')
        val e = name.substringAfterLast('.', "").lowercase()
        return e.takeIf { it in setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "mka") } ?: fallback
    }

    private fun mime(ext: String): String = when (ext) {
        "m4a", "m4b" -> "audio/mp4"
        "ogg", "oga", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "aac" -> "audio/aac"
        else -> "audio/mpeg"
    }

    suspend fun upload(book: Audiobook): Result<Unit> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                if (!app.account.state.value.audioCloud) throw Account.ServerError("plan", tr("Аудиокниги в облаке — с тарифом «Облако+» и выше"))
                val dir = File(app.cacheDir, "audioup").apply { mkdirs() }
                val total = book.tracks.size.coerceAtLeast(1)
                val done = mutableListOf<Track>()
                _busy.value = _busy.value + (book.id to 0f)
                try {
                    book.tracks.forEachIndexed { i, t ->
                        val ext = extOf(t.uri)
                        val tmp = File(dir, "t.$ext")
                        val digest = MessageDigest.getInstance("SHA-256")
                        val input = app.contentResolver.openInputStream(Uri.parse(t.uri)) ?: throw Account.ServerError("missing", tr("Не нашёл файл «{0}» на телефоне", t.title))
                        input.use { inp ->
                            tmp.outputStream().use { out ->
                                val buf = ByteArray(256 * 1024)
                                while (true) {
                                    val n = inp.read(buf)
                                    if (n < 0) break
                                    digest.update(buf, 0, n)
                                    out.write(buf, 0, n)
                                }
                            }
                        }
                        val fp = digest.digest().joinToString("") { "%02x".format(it) }
                        try {
                            app.account.putFile(fp, tmp, "${book.title} · ${t.title}".take(190), ext, mime(ext), audio = true)
                        } finally {
                            val size = tmp.length()
                            done += Track(fp, ext, size, t.title, t.durationMs)
                            tmp.delete()
                        }
                        _busy.value = _busy.value + (book.id to (i + 1f) / total)
                    }
                    put(book, done)
                    app.account.refresh()
                    Unit
                } finally {
                    _busy.value = _busy.value - book.id
                }
            }
        }
    }

    suspend fun download(r: Remote): Result<Audiobook> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                app.audiobooks.find(r.id)?.let { return@runCatching it }
                val dir = File(app.filesDir, "audiocloud/${r.id}").apply { mkdirs() }
                val all = r.size.coerceAtLeast(1)
                var before = 0L
                _busy.value = _busy.value + (r.id to 0f)
                try {
                    val tracks = r.tracks.mapIndexed { i, t ->
                        val file = File(dir, "%03d.%s".format(i + 1, t.ext))
                        if (!(file.exists() && file.length() == t.size)) {
                            app.account.fetchFile(t.fp, t.size, file) { got -> _busy.value = _busy.value + (r.id to ((before + got).toFloat() / all).coerceIn(0f, 1f)) }
                        }
                        before += t.size
                        AudioTrack(Uri.fromFile(file).toString(), t.title, t.ms)
                    }
                    val book = Audiobook(
                        id = r.id, title = r.title, author = r.author, tracks = tracks,
                        chapters = r.chapters.ifEmpty { tracks.mapIndexed { i, t -> AudioChapter(t.title, i, 0) } },
                        track = r.track.coerceIn(0, tracks.lastIndex), positionMs = r.pos, speed = r.speed,
                        lastPlayedAt = r.played.takeIf { it > 0 }, marks = r.marks,
                    )
                    app.audiobooks.restore(book)
                    prefs.edit().putLong("pushed:${r.id}", r.played).apply()
                    book
                } finally {
                    _busy.value = _busy.value - r.id
                }
            }
        }
    }

    suspend fun drop(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching {
                val r = _remote.value.firstOrNull { it.id == id } ?: return@runCatching
                val others = _remote.value.filter { it.id != id }.flatMap { o -> o.tracks.map { it.fp } }.toSet()
                for (t in r.tracks) if (t.fp !in others) runCatching { app.account.api("books/delete", JSONObject().put("fp", t.fp)) }
                app.account.api("audio/delete", JSONObject().put("id", id))
                _remote.value = _remote.value.filterNot { it.id == id }
                app.account.refresh()
                Unit
            }
        }
    }
}
