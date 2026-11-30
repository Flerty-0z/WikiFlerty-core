package com.flerty.wikiflerty.sync

import com.flerty.wikiflerty.tr
import android.content.Context
import android.util.Base64
import com.flerty.wikiflerty.App
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

class CloudSync(private val app: App) {
    data class Status(
        val code: String? = null,
        val running: Boolean = false,
        val lastSync: Long = 0,
        val error: String? = null,
        val lastReport: String? = null,
    ) {
        val enabled: Boolean get() = code != null
    }

    data class Device(val id: String, val name: String, val seen: Long, val self: Boolean)

    class WrongCode : Exception(tr("Код не подходит"))
    class UnknownCode : Exception(tr("Такого кода нет. Проверь, что он введён без ошибок"))
    private class Conflict : Exception()
    class Removed : Exception(tr("Этот телефон удалили из синхронизации на другом устройстве"))

    private val prefs = app.getSharedPreferences("cloud_sync", Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(
        Status(
            code = prefs.getString("code", null),
            lastSync = prefs.getLong("lastSync", 0),
            error = prefs.getString("error", null),
        ),
    )
    val status: StateFlow<Status> = _status.asStateFlow()

    private val deviceId: String = run {
        val hw = runCatching { android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID) }.getOrNull()
            ?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
        val old = prefs.getString("deviceId", null)
        val id = hw?.let { "a" + hex(sha("device", it)).take(24) } ?: old ?: java.util.UUID.randomUUID().toString()
        if (old != id) {
            val edit = prefs.edit().putString("deviceId", id)
            if (old != null) {
                val state = runCatching { JSONObject(prefs.getString("devices", null) ?: "{}") }.getOrElse { JSONObject() }
                val removed = state.optJSONObject("removed") ?: JSONObject()
                removed.put(old, System.currentTimeMillis())
                state.optJSONObject("list")?.remove(old)
                edit.putString("devices", state.put("removed", removed).toString())
            }
            edit.apply()
        }
        id
    }
    private val deviceName: String = run {
        val maker = android.os.Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
        val model = android.os.Build.MODEL.orEmpty()
        if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
    }
    private val _devices = MutableStateFlow(deviceList())
    val devices: StateFlow<List<Device>> = _devices.asStateFlow()

    private fun deviceState(): JSONObject = runCatching { JSONObject(prefs.getString("devices", null) ?: "{}") }.getOrElse { JSONObject() }

    private fun saveDevices(state: JSONObject) {
        prefs.edit().putString("devices", state.toString()).apply()
        _devices.value = deviceList()
    }

    private fun deviceList(): List<Device> {
        val state = deviceState()
        val list = state.optJSONObject("list") ?: JSONObject()
        val removed = state.optJSONObject("removed") ?: JSONObject()
        val out = list.keys().asSequence().mapNotNull { id ->
            val d = list.optJSONObject(id) ?: return@mapNotNull null
            val seen = d.optLong("seen")
            if (id != deviceId && removed.optLong(id, -1) >= seen) return@mapNotNull null
            Device(id, d.optString("name").ifBlank { tr("Устройство") }, seen, id == deviceId)
        }.toMutableList()
        if (_status.value.enabled && out.none { it.self }) out += Device(deviceId, deviceName, prefs.getLong("lastSync", 0), true)
        return out.sortedWith(compareByDescending<Device> { it.self }.thenByDescending { it.seen })
    }

    private fun mergeDevices(remote: JSONObject) {
        val state = deviceState()
        val list = state.optJSONObject("list") ?: JSONObject()
        val removed = state.optJSONObject("removed") ?: JSONObject()
        remote.optJSONObject("list")?.let { r ->
            r.keys().forEach { id ->
                val d = r.optJSONObject(id) ?: return@forEach
                val mine = list.optJSONObject(id)
                if (mine == null || d.optLong("seen") > mine.optLong("seen")) list.put(id, d)
            }
        }
        remote.optJSONObject("removed")?.let { r ->
            r.keys().forEach { id -> if (r.optLong(id) > removed.optLong(id)) removed.put(id, r.optLong(id)) }
        }
        saveDevices(JSONObject().put("list", list).put("removed", removed))
    }

    private fun devicesPart(): JSONObject {
        val state = deviceState()
        val list = state.optJSONObject("list") ?: JSONObject()
        val removed = state.optJSONObject("removed") ?: JSONObject()
        val now = System.currentTimeMillis()
        var seen = prefs.getLong("selfSeen", 0)
        if (now - seen > 30 * 60_000L) {
            seen = now
            prefs.edit().putLong("selfSeen", seen).apply()
        }
        list.put(deviceId, JSONObject().put("name", deviceName).put("seen", seen))
        removed.remove(deviceId)
        val pruned = JSONObject()
        list.keys().forEach { id ->
            val d = list.optJSONObject(id) ?: return@forEach
            if (now - d.optLong("seen") < 365L * 24 * 60 * 60_000L) pruned.put(id, d)
        }
        saveDevices(JSONObject().put("list", pruned).put("removed", removed))
        return JSONObject().put("devices", JSONObject().put("list", pruned).put("removed", removed))
    }

    fun removeDevice(id: String) {
        if (id == deviceId) {
            stop()
            return
        }
        val state = deviceState()
        val removed = state.optJSONObject("removed") ?: JSONObject()
        removed.put(id, System.currentTimeMillis())
        saveDevices(state.put("removed", removed))
        request(0)
    }
    private val mutex = Mutex()
    private var pending: Job? = null

    fun newCode(): String {
        val random = SecureRandom()
        return format(String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }))
    }

    fun normalize(input: String): String? {
        val clean = input.uppercase()
            .replace('O', '0').replace('I', '1').replace('L', '1').replace('U', 'V')
            .filter { it in ALPHABET }
        return if (clean.length == LENGTH) format(clean) else null
    }

    private fun format(raw: String) = raw.chunked(5).joinToString("-")

    suspend fun start(code: String, existing: Boolean): Result<MergeReport> {
        val previous = _status.value.code
        setCode(code)
        val result = runSync(requireExisting = existing)
        if (result.isFailure && previous == null) {
            val error = result.exceptionOrNull()
            if (error is WrongCode || error is UnknownCode) setCode(null)
        }
        return result
    }

    fun stop() {
        pending?.cancel()
        setCode(null)
        prefs.edit().remove("seenGens").remove("pushedParts").remove("uploaded").remove("imageChunks").remove("imageLast").remove("remoteImages").remove("error").remove("devices").apply()
        _status.value = _status.value.copy(error = null, lastReport = null)
        _devices.value = deviceList()
    }

    suspend fun forget(): Result<Unit> = withContext(Dispatchers.IO) {
        val code = _status.value.code ?: return@withContext Result.success(Unit)
        runCatching {
            mutex.withLock {
                val space = space(code)
                get(space, HEAD)?.let { head ->
                    parseHead(head.blob).values.forEach { ref -> for (i in 0 until ref.n) delete(space, chunk(ref.gen, i)) }
                    delete(space, HEAD)
                }
                Unit
            }
        }.also { if (it.isSuccess) stop() }
    }

    @Volatile
    private var wantPush = false

    fun request(delayMs: Long = 1500, periodic: Boolean = false) {
        if (!_status.value.enabled) return
        if (!periodic) wantPush = true
        if (pending?.isActive == true) return
        pending = app.appScope.launch {
            delay(delayMs)
            runSync(requireExisting = false)
        }
    }

    suspend fun syncNow(): Result<MergeReport> {
        wantPush = true
        return runSync(requireExisting = false)
    }

    private fun setCode(code: String?) {
        if (code != null && code != _status.value.code) prefs.edit().putLong("joinedAt", System.currentTimeMillis()).remove("devices").remove("selfSeen").apply()
        prefs.edit().apply { if (code == null) remove("code") else putString("code", code) }.apply()
        if (code != _status.value.code) prefs.edit().remove("seenGens").remove("pushedParts").remove("uploaded").remove("imageChunks").remove("imageLast").remove("remoteImages").apply()
        _status.value = _status.value.copy(code = code)
        _devices.value = deviceList()
    }

    private suspend fun runSync(requireExisting: Boolean): Result<MergeReport> = withContext(Dispatchers.IO) {
        val code = _status.value.code ?: return@withContext Result.failure(IllegalStateException(tr("Синхронизация выключена")))
        _status.value = _status.value.copy(running = true)
        val push = wantPush || requireExisting || System.currentTimeMillis() - prefs.getLong("lastPush", 0) >= PUSH_EVERY
        wantPush = false
        val result = runCatching { mutex.withLock { exchange(code, requireExisting, push) } }
        val now = System.currentTimeMillis()
        val error = result.exceptionOrNull()?.let { describe(it) }
        if (error == null) prefs.edit().putLong("lastSync", now).remove("error").apply() else prefs.edit().putString("error", error).apply()
        _status.value = _status.value.copy(
            running = false,
            lastSync = if (error == null) now else _status.value.lastSync,
            error = error,
            lastReport = result.getOrNull()?.describe() ?: _status.value.lastReport,
        )
        result
    }

    private fun describe(e: Throwable): String = when (e) {
        is WrongCode, is UnknownCode, is Removed -> e.message.orEmpty()
        is IOException -> tr("Нет связи с сервером. Попробую позже")
        else -> tr("Не получилось синхронизировать")
    }

    private class PartRef(val gen: String, val n: Int)

    private fun parseHead(blob: String): Map<String, PartRef> {
        val meta = JSONObject(blob)
        val parts = meta.optJSONObject("parts")
        if (parts == null) {
            val gen = meta.optString("gen")
            return if (gen.isBlank()) emptyMap() else mapOf(LEGACY to PartRef(gen, meta.optInt("n")))
        }
        return parts.keys().asSequence().toList().mapNotNull { k ->
            val j = parts.optJSONObject(k) ?: return@mapNotNull null
            k to PartRef(j.optString("gen"), j.optInt("n"))
        }.toMap()
    }

    private fun headJson(parts: Map<String, PartRef>): String {
        val j = JSONObject()
        parts.forEach { (k, r) -> j.put(k, JSONObject().put("gen", r.gen).put("n", r.n)) }
        return JSONObject().put("v", 2).put("parts", j).toString()
    }

    private fun readMap(name: String): MutableMap<String, String> {
        val j = runCatching { JSONObject(prefs.getString(name, null) ?: "{}") }.getOrElse { JSONObject() }
        return j.keys().asSequence().associateWith { j.optString(it) }.toMutableMap()
    }

    private fun writeMap(name: String, map: Map<String, String>) {
        prefs.edit().putString(name, JSONObject(map).toString()).apply()
    }

    private fun bucket(fingerprint: String): String = "b" + hex(sha("bucket", fingerprint)).first()

    private fun split(snapshot: JSONObject, images: JSONObject): Map<String, JSONObject> {
        val out = linkedMapOf<String, JSONObject>()
        val books = snapshot.optJSONArray("books") ?: org.json.JSONArray()
        for (i in 0 until books.length()) {
            val b = books.optJSONObject(i) ?: continue
            val fp = b.optString("fingerprint").ifBlank { continue }
            val part = out.getOrPut(bucket(fp)) { JSONObject().put("books", org.json.JSONArray()) }
            part.getJSONArray("books").put(b)
        }
        fun group(name: String, vararg keys: String) {
            val j = JSONObject()
            keys.forEach { k -> if (snapshot.has(k)) j.put(k, snapshot.get(k)) }
            out[name] = j
        }
        group("notes", "notes", "deletedNotes")
        group("marks", "bookmarks", "deletedBookmarks", "illustrations", "customToc")
        group("people", "characters", "deletedCharacters")
        group("words", "dictionary", "deletedWords")
        group("stats", "stats", "achievements", "freezes", "paperSessions")
        group("ai", "aiHistory", "heroes")
        group("settings", "settings")
        group("library", "library", "flashcards")
        out["images"] = JSONObject().put("images", images)
        out["devices"] = devicesPart()
        return out
    }

    private fun combinedImages(code: String, space: String, key: SecretKeySpec, upload: Boolean): JSONObject {
        val remoteImages = runCatching { JSONObject(prefs.getString("remoteImages", null) ?: "{}") }.getOrElse { JSONObject() }
        val local = localImages()
        if (upload) uploadImages(space, key, code, local)
        val images = JSONObject(remoteImages.toString())
        val chunks = readMap("imageChunks")
        local.forEach { (k, entry) ->
            chunks[imageName(code, k, entry.json.optLong("at"))]?.toIntOrNull()?.takeIf { it > 1 }?.let { entry.json.put("n", it) }
        }
        local.forEach { (k, entry) ->
            val known = images.optJSONObject(k)
            if (known == null || entry.json.optLong("at") >= known.optLong("at")) images.put(k, entry.json)
        }
        return images
    }

    private fun localParts(code: String, space: String, key: SecretKeySpec, upload: Boolean): Map<String, JSONObject> =
        split(Backup.snapshot(app), combinedImages(code, space, key, upload))

    private fun hashes(parts: Map<String, JSONObject>) = parts.mapValues { hex(sha("part", it.value.toString())) }

    private suspend fun exchange(code: String, requireExisting: Boolean, push: Boolean): MergeReport {
        val space = space(code)
        val key = key(code)
        var report = MergeReport()
        repeat(4) {
            val head = get(space, HEAD)
            if (head == null && requireExisting) throw UnknownCode()
            val remote = head?.let { parseHead(it.blob) }.orEmpty()
            val seen = readMap("seenGens")
            val pushed = readMap("pushedParts")
            val fetch = remote.filter { (name, ref) -> seen[name] != ref.gen }

            if (fetch.isNotEmpty()) {
                val before = hashes(localParts(code, space, key, upload = false))
                val merged = JSONObject().put("format", "wikiflerty").put("version", 1)
                for ((name, ref) in fetch) {
                    val text = StringBuilder()
                    for (i in 0 until ref.n) {
                        val part = get(space, chunk(ref.gen, i)) ?: return@repeat
                        text.append(part.blob)
                    }
                    val json = JSONObject(unpack(text.toString(), key))
                    json.keys().asSequence().toList().forEach { k ->
                        if (k == "books") {
                            val all = merged.optJSONArray("books") ?: org.json.JSONArray().also { merged.put("books", it) }
                            val arr = json.getJSONArray("books")
                            for (i in 0 until arr.length()) all.put(arr.get(i))
                        } else {
                            merged.put(k, json.get(k))
                        }
                    }
                }
                merged.optJSONObject("devices")?.let { remoteDevices ->
                    val removedAt = remoteDevices.optJSONObject("removed")?.optLong(deviceId, -1) ?: -1
                    if (removedAt > prefs.getLong("joinedAt", 0)) {
                        app.appScope.launch { stop() }
                        throw Removed()
                    }
                    mergeDevices(remoteDevices)
                }
                report += Backup.merge(app, merged, applySettings = app.sync.store.state.value.syncSettings)
                merged.optJSONObject("images")?.let { prefs.edit().putString("remoteImages", it.toString()).apply() }
                applyImages(space, key, code, runCatching { JSONObject(prefs.getString("remoteImages", null) ?: "{}") }.getOrElse { JSONObject() })
                val after = hashes(localParts(code, space, key, upload = false))
                fetch.keys.forEach { name ->
                    if (name != LEGACY && before[name] == pushed[name] && after[name] != null) pushed[name] = after[name]!!
                    seen[name] = fetch.getValue(name).gen
                }
                writeMap("pushedParts", pushed)
                writeMap("seenGens", seen)
            } else {
                applyImages(space, key, code, runCatching { JSONObject(prefs.getString("remoteImages", null) ?: "{}") }.getOrElse { JSONObject() })
            }

            if (!push && head != null && LEGACY !in remote) return report
            val parts = localParts(code, space, key, upload = true)
            val now = hashes(parts)
            val changed = parts.keys.filter { name -> now[name] != pushed[name] || remote[name] == null }
            if (changed.isEmpty() && LEGACY !in remote) {
                parts["images"]?.optJSONObject("images")?.let { prefs.edit().putString("remoteImages", it.toString()).apply() }
                prefs.edit().putLong("lastPush", System.currentTimeMillis()).apply()
                return report
            }

            val next = remote.filterKeys { it != LEGACY }.toMutableMap()
            val written = mutableListOf<Pair<String, PartRef>>()
            val pieces = mutableListOf<Pair<String, String>>()
            changed.forEach { name ->
                val blob = pack(parts.getValue(name).toString(), key)
                val gen = java.lang.Long.toString(System.currentTimeMillis(), 36) + (1000 + SecureRandom().nextInt(9000))
                val chunks = blob.chunked(CHUNK)
                chunks.forEachIndexed { i, c -> pieces += chunk(gen, i) to c }
                val ref = PartRef(gen, chunks.size)
                next[name] = ref
                written += name to ref
            }
            next.keys.retainAll(parts.keys)
            val stale = remote.flatMap { (name, old) ->
                if (next[name]?.gen != old.gen) (0 until old.n).map { chunk(old.gen, it) } else emptyList()
            }
            val headCondition = if (head == null) Precondition.Missing else Precondition.At(head.time)
            if (pieces.sumOf { it.second.length } < BATCH) {
                val writes = pieces.map { (part, blob) -> writeOf(space, part, blob, Precondition.None) } +
                    writeOf(space, HEAD, headJson(next), headCondition) +
                    stale.map { deleteOf(space, it) }
                try {
                    commit(writes, conditional = true)
                } catch (e: Conflict) {
                    return@repeat
                }
            } else {
                pieces.forEach { (part, blob) -> put(space, part, blob, Precondition.None) }
                try {
                    put(space, HEAD, headJson(next), headCondition)
                } catch (e: Conflict) {
                    written.forEach { (_, ref) -> for (i in 0 until ref.n) runCatching { delete(space, chunk(ref.gen, i)) } }
                    return@repeat
                }
                stale.forEach { runCatching { delete(space, it) } }
            }
            prefs.edit().putLong("lastPush", System.currentTimeMillis()).apply()
            written.forEach { (name, ref) ->
                pushed[name] = now.getValue(name)
                seen[name] = ref.gen
            }
            seen.keys.retainAll(next.keys)
            writeMap("pushedParts", pushed)
            writeMap("seenGens", seen)
            parts["images"]?.optJSONObject("images")?.let { prefs.edit().putString("remoteImages", it.toString()).apply() }
            return report
        }
        throw IOException("busy")
    }

    private class LocalImage(val json: JSONObject, val file: java.io.File)

    private fun seconds(ms: Long) = ms / 1000 * 1000

    private fun localImages(): Map<String, LocalImage> {
        val out = mutableMapOf<String, LocalImage>()
        val books = app.library.books.value
        books.forEach { b ->
            val fp = b.fingerprint ?: return@forEach
            val file = app.library.customCover(b) ?: return@forEach
            out["c|$fp"] = LocalImage(JSONObject().put("kind", "c").put("fp", fp).put("at", seconds(file.lastModified())), file)
        }
        val fpById = books.filter { it.fingerprint != null }.associate { it.id to it.fingerprint!! }
        app.heroes.books().forEach { bookId ->
            val fp = fpById[bookId] ?: bookId.takeIf { it.startsWith("fp:") }?.removePrefix("fp:") ?: return@forEach
            app.heroes.load(bookId).forEach { h ->
                val file = app.heroes.avatar(bookId, h.id)
                if (!file.exists()) return@forEach
                val name = h.name.trim().lowercase()
                out["a|$fp|$name"] = LocalImage(
                    JSONObject().put("kind", "a").put("fp", fp).put("hero", name).put("at", seconds(file.lastModified())),
                    file,
                )
            }
        }
        val bg = app.style.backgroundImage
        if (bg.exists()) out["g|bg"] = LocalImage(JSONObject().put("kind", "g").put("fp", "g").put("at", seconds(bg.lastModified())), bg)
        val video = app.style.backgroundVideo
        if (video.exists() && video.length() in 1..MAX_VIDEO) out["v|bg"] = LocalImage(JSONObject().put("kind", "v").put("fp", "v").put("at", seconds(video.lastModified())), video)
        val known = app.characters.characters.value.map { it.id }.toSet()
        app.characters.avatars().forEach { (id, file) ->
            if (id !in known) return@forEach
            out["p|$id"] = LocalImage(JSONObject().put("kind", "p").put("fp", "p").put("person", id).put("at", seconds(file.lastModified())), file)
        }
        return out
    }

    private fun imageName(code: String, entry: String, at: Long) = "i" + hex(sha("wikiflerty-img|$code", "$entry|$at")).take(24)

    private fun uploadImages(space: String, key: SecretKeySpec, code: String, local: Map<String, LocalImage>) {
        val done = prefs.getStringSet("uploaded", emptySet()).orEmpty().toMutableSet()
        val chunks = readMap("imageChunks")
        val last = readMap("imageLast")
        var changed = false
        local.forEach { (k, img) ->
            val name = imageName(code, k, img.json.optLong("at"))
            if (name in done) return@forEach
            val kind = img.json.optString("kind")
            val bytes = when (kind) {
                "c" -> shrink(img.file, 600)
                "g" -> shrink(img.file, 1920)
                else -> img.file.readBytes()
            } ?: return@forEach
            val blob = encrypt(bytes, key)
            val big = kind == "g" || kind == "v"
            if (blob.length >= CHUNK && !big) return@forEach
            val pieces = blob.chunked(CHUNK)
            if (pieces.size == 1) put(space, name, blob, Precondition.None) else pieces.forEachIndexed { i, piece -> put(space, "$name-$i", piece, Precondition.None) }
            if (big) {
                last[k]?.let { old ->
                    val oldName = old.substringBefore('|')
                    val oldN = old.substringAfter('|').toIntOrNull() ?: 1
                    if (oldName != name) {
                        if (oldN <= 1) runCatching { delete(space, oldName) } else for (i in 0 until oldN) runCatching { delete(space, "$oldName-$i") }
                    }
                }
                last[k] = "$name|${pieces.size}"
            }
            chunks[name] = pieces.size.toString()
            done += name
            changed = true
        }
        if (changed) {
            prefs.edit().putStringSet("uploaded", done).apply()
            writeMap("imageChunks", chunks)
            writeMap("imageLast", last)
        }
    }

    private fun markKnown(name: String, n: Int) {
        val done = prefs.getStringSet("uploaded", emptySet()).orEmpty().toMutableSet()
        done += name
        prefs.edit().putStringSet("uploaded", done).apply()
        if (n > 1) writeMap("imageChunks", readMap("imageChunks").also { it[name] = n.toString() })
    }

    private suspend fun applyImages(space: String, key: SecretKeySpec, code: String, remote: JSONObject) {
        val books = app.library.books.value
        val idByFp = books.filter { it.fingerprint != null }.associate { it.fingerprint!! to it.id }
        remote.keys().asSequence().toList().forEach { k ->
            val entry = remote.optJSONObject(k) ?: return@forEach
            val fp = entry.optString("fp").ifBlank { return@forEach }
            val at = entry.optLong("at")
            val n = entry.optInt("n", 1)
            fun fetch(): ByteArray? = download(space, key, imageName(code, k, at), n)?.also { markKnown(imageName(code, k, at), n) }
            when (entry.optString("kind")) {
                "g", "v" -> {
                    if (!app.sync.store.state.value.syncSettings) return@forEach
                    val file = if (entry.optString("kind") == "g") app.style.backgroundImage else app.style.backgroundVideo
                    val current = if (file.exists()) seconds(file.lastModified()) else -1L
                    if (at <= current) return@forEach
                    val bytes = fetch() ?: return@forEach
                    val tmp = java.io.File(file.parentFile, file.name + ".part")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(file)) {
                        file.writeBytes(bytes)
                        tmp.delete()
                    }
                    file.setLastModified(at)
                    app.style.backgroundTick.value++
                }
                "c" -> {
                    val book = books.firstOrNull { it.fingerprint == fp } ?: return@forEach
                    if (book.coverRemoved) return@forEach
                    val current = app.library.customCover(book)?.let { seconds(it.lastModified()) } ?: -1L
                    if (at <= current) return@forEach
                    val bytes = fetch() ?: return@forEach
                    app.library.applyCover(book.id, bytes, at)
                }
                "p" -> {
                    val id = entry.optString("person").ifBlank { return@forEach }
                    val file = app.characters.avatar(id)
                    val current = if (file.exists()) seconds(file.lastModified()) else -1L
                    if (at <= current) return@forEach
                    val bytes = fetch() ?: return@forEach
                    app.characters.applyAvatar(id, bytes, at)
                }
                "a" -> {
                    val bookId = idByFp[fp] ?: "fp:$fp"
                    val name = entry.optString("hero")
                    val hero = app.heroes.load(bookId).firstOrNull { it.name.trim().lowercase() == name } ?: return@forEach
                    val file = app.heroes.avatar(bookId, hero.id)
                    val current = if (file.exists()) seconds(file.lastModified()) else -1L
                    if (at <= current) return@forEach
                    val bytes = fetch() ?: return@forEach
                    file.writeBytes(bytes)
                    file.setLastModified(at)
                }
            }
        }
    }

    private fun download(space: String, key: SecretKeySpec, name: String, n: Int = 1): ByteArray? {
        val blob = if (n <= 1) {
            get(space, name)?.blob ?: return null
        } else {
            val text = StringBuilder()
            for (i in 0 until n) text.append(get(space, "$name-$i")?.blob ?: return null)
            text.toString()
        }
        return runCatching { decrypt(blob, key) }.getOrNull()
    }

    private fun shrink(file: java.io.File, limit: Int): ByteArray? = runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (bounds.outHeight / (sample * 2) >= limit) sample *= 2
        val bitmap = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@runCatching null
        val scaled = if (bitmap.height > limit) {
            android.graphics.Bitmap.createScaledBitmap(bitmap, (bitmap.width * limit.toFloat() / bitmap.height).toInt().coerceAtLeast(1), limit, true)
        } else {
            bitmap
        }
        ByteArrayOutputStream().also { scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, it) }.toByteArray()
    }.getOrNull()

    private fun encrypt(bytes: ByteArray, key: SecretKeySpec): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return Base64.encodeToString(iv + cipher.doFinal(bytes), Base64.NO_WRAP)
    }

    private fun decrypt(blob: String, key: SecretKeySpec): ByteArray {
        val bytes = Base64.decode(blob, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12)) }
        return try {
            cipher.doFinal(bytes, 12, bytes.size - 12)
        } catch (e: AEADBadTagException) {
            throw WrongCode()
        }
    }


    private fun space(code: String) = hex(sha("wikiflerty-space", code))

    private fun key(code: String) = SecretKeySpec(sha("wikiflerty-key", code), "AES")

    private fun sha(salt: String, value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest("$salt:$value".toByteArray(Charsets.UTF_8))

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

    private fun pack(text: String, key: SecretKeySpec): String {
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray(Charsets.UTF_8)) } }.toByteArray()
        return encrypt(zipped, key)
    }

    private fun unpack(blob: String, key: SecretKeySpec): String {
        val zipped = decrypt(blob, key)
        return GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readBytes() }.toString(Charsets.UTF_8)
    }

    private class Doc(val blob: String, val time: String)

    private sealed class Precondition {
        data object None : Precondition()
        data object Missing : Precondition()
        data class At(val time: String) : Precondition()
    }

    private fun url(space: String, part: String, extra: String = "") = "$BASE$space/parts/$part?key=$KEY$extra"

    private fun get(space: String, part: String): Doc? {
        val r = call("GET", url(space, part))
        if (r.code == 404) return null
        if (r.code !in 200..299) throw IOException("HTTP ${r.code}")
        val json = JSONObject(r.body)
        val blob = json.optJSONObject("fields")?.optJSONObject("blob")?.optString("stringValue") ?: return null
        return Doc(blob, json.optString("updateTime"))
    }

    private fun writeOf(space: String, part: String, blob: String, condition: Precondition): JSONObject {
        val write = JSONObject()
            .put(
                "update",
                JSONObject()
                    .put("name", "$NAME$space/parts/$part")
                    .put(
                        "fields",
                        JSONObject()
                            .put("blob", JSONObject().put("stringValue", blob))
                            .put("updated", JSONObject().put("integerValue", System.currentTimeMillis().toString())),
                    ),
            )
        when (condition) {
            Precondition.None -> Unit
            Precondition.Missing -> write.put("currentDocument", JSONObject().put("exists", false))
            is Precondition.At -> write.put("currentDocument", JSONObject().put("updateTime", condition.time))
        }
        return write
    }

    private fun deleteOf(space: String, part: String): JSONObject = JSONObject().put("delete", "$NAME$space/parts/$part")

    private fun commit(writes: List<JSONObject>, conditional: Boolean) {
        val body = JSONObject().put("writes", org.json.JSONArray().apply { writes.forEach { put(it) } }).toString()
        val r = call("POST", "$COMMIT?key=$KEY", body)
        if (r.code in 200..299) return
        if (conditional && (r.code == 409 || r.code == 412 || r.code == 404 || (r.code == 400 && r.body.contains("FAILED_PRECONDITION")))) throw Conflict()
        throw IOException("HTTP ${r.code}")
    }

    private fun put(space: String, part: String, blob: String, condition: Precondition) {
        commit(listOf(writeOf(space, part, blob, condition)), conditional = condition != Precondition.None)
    }

    private fun delete(space: String, part: String) {
        val r = call("DELETE", url(space, part))
        if (r.code !in 200..299 && r.code != 404) throw IOException("HTTP ${r.code}")
    }

    private class Reply(val code: Int, val body: String)

    private fun call(method: String, address: String, body: String? = null): Reply {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.requestMethod = method
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Reply(code, text)
        } finally {
            c.disconnect()
        }
    }

    private companion object {
        const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
        const val LENGTH = 25
        const val CHUNK = 700_000
        const val MAX_VIDEO = 8L * 1024 * 1024
        const val BATCH = 6_000_000
        const val PUSH_EVERY = 15 * 60_000L
        const val HEAD = "head"
        const val LEGACY = "all"
        const val KEY = "AIzaSyCu6eR2CIY4EKqllpI8AJ6NfX1urr_klYM"
        const val BASE = "https://firestore.googleapis.com/v1/projects/wikiflerty-main/databases/(default)/documents/spaces/"
        const val NAME = "projects/wikiflerty-main/databases/(default)/documents/spaces/"
        const val COMMIT = "https://firestore.googleapis.com/v1/projects/wikiflerty-main/databases/(default)/documents:commit"

        fun chunk(gen: String, i: Int) = "d$gen-$i"
    }
}
