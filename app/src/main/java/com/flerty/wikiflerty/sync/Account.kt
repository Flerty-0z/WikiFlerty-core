package com.flerty.wikiflerty.sync

import com.flerty.wikiflerty.tr
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import com.flerty.wikiflerty.App
import com.flerty.wikiflerty.BuildConfig
import com.flerty.wikiflerty.R
import com.flerty.wikiflerty.data.Book
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class Account(private val app: App) {
    companion object {
        const val DOMAIN = "sync.wikiflerty.ru"
    }

    data class CloudBook(val fp: String, val size: Long, val name: String, val ext: String, val at: Long, val inbox: Boolean = false, val audio: Boolean = false)

    data class Gift(val from: String, val plan: String, val year: Boolean, val at: Long, val days: Int = 0)

    data class Family(val owner: String, val members: List<String>, val seats: Int, val active: Boolean, val until: Long, val pool: Long, val used: Long, val usage: Map<String, Long> = emptyMap())

    data class State(
        val login: String? = null,
        val used: Long = 0,
        val limit: Long = 0,
        val plan: String = "free",
        val until: Long = 0,
        val base: Long = 0,
        val payOn: Boolean = false,
        val shopOn: Boolean = false,
        val books: List<CloudBook> = emptyList(),
        val uploadBooks: Boolean = true,
        val autoDownload: Boolean = true,
        val working: String? = null,
        val notice: String? = null,
        val loaded: Boolean = false,
        val gifts: List<Gift> = emptyList(),
        val family: Family? = null,
        val email: String = "",
        val mailOn: Boolean = false,
        val trial: Boolean = false,
        val backupKeep: Int = 3,
        val audioFiles: List<CloudBook> = emptyList(),
        val audioCloud: Boolean = false,
    ) {
        val signedIn: Boolean get() = login != null
    }

    data class CloudBackup(val day: String, val size: Long, val at: Long)

    data class Activation(val plan: String, val limit: Long, val before: Long, val until: Long)

    val activated = MutableStateFlow<Activation?>(null)

    class ServerError(val code: String, message: String) : Exception(message)

    private val prefs = app.getSharedPreferences("account", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<State> = _state.asStateFlow()
    private var demo = false

    fun demo(state: State) {
        demo = true
        _state.value = state
    }
    private val bookLock = Mutex()
    private var bookJob: Job? = null
    private val downloading = MutableStateFlow<Set<String>>(emptySet())
    val busyBooks: StateFlow<Set<String>> = downloading.asStateFlow()

    val available: Boolean get() = BuildConfig.SYNC_HOST.isNotBlank()

    private val token: String? get() = prefs.getString("token", null)

    private fun restore(): State {
        val cached = prefs.getString("cache", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        val base = State(
            login = prefs.getString("login", null),
            uploadBooks = prefs.getBoolean("uploadBooks", true),
            autoDownload = prefs.getBoolean("autoDownload", true),
        )
        return if (cached != null && base.login != null) parse(cached, base) else base
    }

    private fun parse(j: JSONObject, base: State = _state.value): State {
        val list = j.optJSONArray("books") ?: JSONArray()
        val books = (0 until list.length()).mapNotNull { i ->
            val b = list.optJSONObject(i) ?: return@mapNotNull null
            CloudBook(b.optString("fp"), b.optLong("size"), b.optString("name"), b.optString("ext"), b.optLong("at"), b.optBoolean("inbox"), b.optBoolean("audio"))
        }.sortedByDescending { it.at }
        val audioFiles = books.filter { it.audio }
        return base.copy(
            login = j.optString("login").ifBlank { base.login },
            used = j.optLong("used"),
            limit = j.optLong("limit"),
            plan = j.optString("plan", "free"),
            until = j.optLong("until"),
            base = j.optLong("base"),
            payOn = j.optBoolean("pay"),
            shopOn = j.optBoolean("shop"),
            books = books.filterNot { it.audio },
            audioFiles = audioFiles,
            audioCloud = j.optBoolean("audioCloud"),
            loaded = true,
            gifts = j.optJSONArray("gifts")?.let { arr ->
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { g -> Gift(g.optString("from"), g.optString("plan"), g.optBoolean("year"), g.optLong("at"), g.optInt("days")) } }
            }.orEmpty(),
            email = j.optString("email"),
            trial = j.optBoolean("trial"),
            backupKeep = j.optInt("backupKeep", 3),
            mailOn = j.optBoolean("mail"),
            family = j.optJSONObject("family")?.let { f ->
                val list = f.optJSONArray("members")
                Family(
                    owner = f.optString("owner"),
                    members = (0 until (list?.length() ?: 0)).map { list!!.optString(it) },
                    seats = f.optInt("seats", 4),
                    active = f.optBoolean("active"),
                    until = f.optLong("until"),
                    pool = f.optLong("pool"),
                    used = f.optLong("used"),
                    usage = f.optJSONObject("usage")?.let { u -> u.keys().asSequence().associateWith { k -> u.optLong(k) } }.orEmpty(),
                )
            },
        )
    }

    private fun applyAccount(j: JSONObject) {
        prefs.edit().putString("cache", j.toString()).apply()
        _state.value = parse(j)
    }

    @OptIn(FlowPreview::class)
    fun start() {
        if (!available) return
        watchNetwork()
        app.appScope.launch {
            app.sync.store.state.map { s -> s.foreignBooks.map { it.fingerprint }.toSet() }
                .distinctUntilChanged()
                .debounce(4_000)
                .collect { poke(0) }
        }
        app.appScope.launch {
            delay(8_000)
            while (true) {
                if (_state.value.signedIn) {
                    runCatching { refresh() }
                    poke(0)
                }
                delay(30 * 60_000L)
            }
        }
    }

    fun setUploadBooks(on: Boolean) {
        prefs.edit().putBoolean("uploadBooks", on).apply()
        _state.value = _state.value.copy(uploadBooks = on)
        if (on) poke(0)
    }

    fun setAutoDownload(on: Boolean) {
        prefs.edit().putBoolean("autoDownload", on).apply()
        _state.value = _state.value.copy(autoDownload = on)
        if (on) poke(0)
    }

    private val socketFactory by lazy {
        val cert = app.resources.openRawResource(R.raw.sync_cert).use {
            CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
        }
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("sync", cert)
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        cert to SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }.socketFactory
    }

    @Volatile private var domainDownAt = 0L
    @Volatile private var downUntil = 0L
    @Volatile private var downCount = 0
    private val _reachable = MutableStateFlow(true)
    val reachable: StateFlow<Boolean> = _reachable.asStateFlow()

    fun online(): Boolean = runCatching {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)

    fun unreachable(): String = if (online()) tr("Сервер сейчас не отвечает. Попробуй чуть позже — данные не потеряются") else tr("Нет интернета. Данные сохранятся и отправятся, когда связь появится")

    suspend fun ping(): Boolean = withContext(Dispatchers.IO) {
        if (!available) return@withContext false
        val ok = runCatching {
            val c = reach("ping", false, "GET", null, null)
            val code = c.responseCode
            c.disconnect()
            code in 200..499
        }.onFailure { android.util.Log.i("WFLinks", "ping failed: $it") }.getOrDefault(false)
        if (ok) markUp() else markDown()
        ok
    }

    private fun markDown() {
        android.util.Log.i("WFLinks", "markDown", Throwable())
        downCount = (downCount + 1).coerceAtMost(6)
        downUntil = System.currentTimeMillis() + minOf(60_000L, 10_000L shl (downCount - 1))
        _reachable.value = false
    }

    private fun markUp() {
        if (downCount != 0 || downUntil != 0L) {
            downCount = 0
            downUntil = 0L
        }
        if (!_reachable.value) _reachable.value = true
    }

    private fun watchNetwork() {
        runCatching {
            val cm = app.getSystemService(ConnectivityManager::class.java) ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    downUntil = 0L
                    downCount = 0
                    poke(1_500)
                }
            })
        }
    }

    private fun open(path: String, viaDomain: Boolean, auth: Boolean, method: String = "POST", prepare: ((HttpsURLConnection) -> Unit)? = null, bearer: String? = null): HttpsURLConnection {
        val c = if (viaDomain) {
            URL("https://$DOMAIN/v1/$path").openConnection() as HttpsURLConnection
        } else {
            val (pinned, factory) = socketFactory
            (URL("https://${BuildConfig.SYNC_HOST}/v1/$path").openConnection() as HttpsURLConnection).apply {
                sslSocketFactory = factory
                hostnameVerifier = javax.net.ssl.HostnameVerifier { _, session ->
                    runCatching { session.peerCertificates.firstOrNull() == pinned }.getOrDefault(false)
                }
            }
        }
        c.requestMethod = method
        c.connectTimeout = if (viaDomain) 8_000 else 15_000
        c.readTimeout = 30_000
        c.doOutput = method != "GET"
        if (prepare == null) c.setRequestProperty("Content-Type", "application/json") else prepare(c)
        if (auth) (bearer ?: token)?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        return c
    }

    private fun connect(path: String, auth: Boolean, method: String = "POST", bearer: String? = null, prepare: ((HttpsURLConnection) -> Unit)? = null): HttpsURLConnection {
        if (System.currentTimeMillis() < downUntil) throw IOException("server down")
        val c = try {
            reach(path, auth, method, bearer, prepare)
        } catch (e: IOException) {
            markDown()
            throw e
        }
        markUp()
        return c
    }

    private fun reach(path: String, auth: Boolean, method: String, bearer: String?, prepare: ((HttpsURLConnection) -> Unit)?): HttpsURLConnection {
        val tryDomain = System.currentTimeMillis() - domainDownAt > 10 * 60_000L
        if (tryDomain) {
            val c = open(path, viaDomain = true, auth = auth, method = method, prepare = prepare, bearer = bearer)
            try {
                c.connect()
                return c
            } catch (e: IOException) {
                c.disconnect()
                domainDownAt = System.currentTimeMillis()
            }
        }
        val c = open(path, viaDomain = false, auth = auth, method = method, prepare = prepare, bearer = bearer)
        c.connect()
        return c
    }

    private val relayFirst: Boolean get() = prefs.getLong("relayUntil", 0L) > System.currentTimeMillis()

    private fun preferRelay() {
        prefs.edit().putLong("relayUntil", System.currentTimeMillis() + 24 * 3_600_000L).apply()
    }

    private fun relayError(c: HttpsURLConnection, fallback: String): ServerError {
        val text = runCatching { c.errorStream?.use { it.readBytes().decodeToString() } }.getOrNull().orEmpty()
        val json = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
        return ServerError(json.optString("error", "network"), json.optString("message").takeIf { it.isNotBlank() }?.let { tr(it) } ?: fallback)
    }

    private fun putRelay(fp: String, file: File, mime: String) {
        val c = try {
            connect("books/put?fp=$fp", auth = true, method = "PUT") {
                it.setFixedLengthStreamingMode(file.length())
                it.setRequestProperty("Content-Type", mime)
                it.readTimeout = 300_000
            }
        } catch (e: IOException) {
            throw ServerError("network", tr("Связь прервалась, загрузка продолжится позже"))
        }
        try {
            c.outputStream.use { out -> file.inputStream().use { it.copyTo(out, 64 * 1024) } }
            if (c.responseCode !in 200..299) throw relayError(c, tr("Не получилось загрузить книгу, попробую позже"))
        } catch (e: IOException) {
            throw ServerError("network", tr("Связь прервалась, загрузка продолжится позже"))
        } finally {
            c.disconnect()
        }
    }

    private fun getRelay(fp: String, target: File) {
        val c = try {
            connect("books/get?fp=$fp", auth = true, method = "GET") { it.readTimeout = 300_000 }
        } catch (e: IOException) {
            throw ServerError("network", tr("Связь прервалась, скачивание продолжится позже"))
        }
        try {
            if (c.responseCode !in 200..299) throw relayError(c, tr("Не получилось скачать книгу, попробую позже"))
            c.inputStream.use { input -> target.outputStream().use { input.copyTo(it, 64 * 1024) } }
        } catch (e: IOException) {
            throw ServerError("network", tr("Связь прервалась, скачивание продолжится позже"))
        } finally {
            c.disconnect()
        }
    }

    fun chat(path: String, body: JSONObject = JSONObject(), timeout: Int = 30_000): JSONObject = call("chat/$path", body, true, timeout)

    fun studioCall(path: String, body: JSONObject, bearer: String?): JSONObject = call(path, body, bearer != null, bearer = bearer)

    private fun call(path: String, body: JSONObject = JSONObject(), auth: Boolean = true, timeout: Int = 30_000, bearer: String? = null): JSONObject {
        val c = try {
            connect(path, auth, bearer = bearer) {
                it.setRequestProperty("Content-Type", "application/json")
                it.readTimeout = timeout
            }
        } catch (e: IOException) {
            throw ServerError("network", unreachable())
        }
        try {
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (code !in 200..299) {
                val err = json.optString("error", "server")
                if (err == "auth" && bearer == null) forgetLocal()
                throw ServerError(err, json.optString("message").takeIf { it.isNotBlank() }?.let { tr(it) } ?: tr("Сервер не ответил, попробуй позже"))
            }
            return json
        } catch (e: ServerError) {
            throw e
        } catch (e: IOException) {
            if (e is java.net.SocketTimeoutException) markDown()
            throw ServerError("network", unreachable())
        } finally {
            c.disconnect()
        }
    }

    private val readers = MutableStateFlow<Int?>(prefs.getInt("readers", -1).takeIf { it >= 0 })
    val readingNow: StateFlow<Int?> = readers.asStateFlow()

    private val presenceId: String by lazy {
        prefs.getString("presence", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("presence", it).apply() }
    }

    private var presenceJob: Job? = null
    private var visible = 0

    val foreground: Boolean get() = visible > 0

    fun screenShown() {
        visible++
        if (visible == 1) {
            poke(1_500)
            app.community.startPulse()
            presenceJob?.cancel()
            presenceJob = app.appScope.launch {
                while (true) {
                    ping(true)
                    delay(30_000)
                }
            }
        }
    }

    fun screenHidden() {
        visible = (visible - 1).coerceAtLeast(0)
        if (visible == 0) {
            presenceJob?.cancel()
            presenceJob = app.appScope.launch {
                delay(3_000)
                if (visible == 0) {
                    ping(false)
                    app.community.stopPulse()
                }
            }
        }
    }

    suspend fun peek() = ping(false, peek = true)

    private fun dayStamp(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    suspend fun backupNow(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (token == null) throw ServerError("auth", tr("Нужно войти в аккаунт"))
            val raw = Backup.snapshot(app).toString().toByteArray()
            val packed = java.io.ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(raw) } }.toByteArray()
            if (packed.size > 8 * 1024 * 1024) throw ServerError("too_big", tr("Копия получилась слишком большой"))
            val c = try {
                connect("backup/put", auth = true) {
                    it.setRequestProperty("Content-Type", "application/gzip")
                    it.setFixedLengthStreamingMode(packed.size)
                    it.readTimeout = 120_000
                }
            } catch (e: IOException) {
                throw ServerError("network", unreachable())
            }
            try {
                c.outputStream.use { it.write(packed) }
                if (c.responseCode !in 200..299) throw relayError(c, tr("Не получилось сохранить копию"))
            } catch (e: IOException) {
                throw ServerError("network", tr("Связь прервалась, копия сохранится позже"))
            } finally {
                c.disconnect()
            }
            prefs.edit().putString("backupDay", dayStamp()).apply()
        }
    }

    suspend fun backups(): Result<List<CloudBackup>> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = call("backup/list").optJSONArray("backups") ?: JSONArray()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { CloudBackup(it.optString("day"), it.optLong("size"), it.optLong("at")) } }
        }
    }

    suspend fun restore(day: String): Result<MergeReport> = withContext(Dispatchers.IO) {
        runCatching {
            val c = try {
                connect("backup/get?day=$day", auth = true, method = "GET") { it.readTimeout = 120_000 }
            } catch (e: IOException) {
                throw ServerError("network", unreachable())
            }
            val bytes = try {
                if (c.responseCode !in 200..299) throw relayError(c, tr("Не получилось скачать копию"))
                c.inputStream.use { it.readBytes() }
            } catch (e: IOException) {
                throw ServerError("network", tr("Связь прервалась, попробуй ещё раз"))
            } finally {
                c.disconnect()
            }
            val json = JSONObject(java.util.zip.GZIPInputStream(bytes.inputStream()).use { it.readBytes() }.decodeToString())
            val state = app.sync.store.state.value
            val now = System.currentTimeMillis()
            fun revive(key: String, dead: Map<String, Long>) {
                val arr = json.optJSONArray(key) ?: return
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("id") in dead && o.has("updatedAt")) o.put("updatedAt", now)
                }
            }
            revive("notes", state.deletedNotes)
            revive("bookmarks", state.deletedBookmarks)
            revive("characters", state.deletedCharacters)
            revive("dictionary", state.deletedWords)
            listOf("deletedNotes", "deletedWords", "deletedBookmarks", "deletedCharacters").forEach { json.remove(it) }
            Backup.merge(app, json, applySettings = false)
        }
    }

    private suspend fun autoBackup() {
        if (prefs.getString("backupDay", null) == dayStamp()) return
        backupNow()
    }

    suspend fun sendCrash(device: String, version: String, text: String): Boolean = withContext(Dispatchers.IO) {
        if (!available) return@withContext false
        runCatching { call("crash", JSONObject().put("device", device).put("version", version).put("text", text.take(24_000)), auth = false) }.isSuccess
    }

    suspend fun ping(reading: Boolean, peek: Boolean = false) = withContext(Dispatchers.IO) {
        if (!available) return@withContext
        runCatching { call("ping", JSONObject().put("id", presenceId).put("reading", reading).put("peek", peek), auth = false) }
            .onSuccess { r -> val n = r.optInt("reading"); readers.value = n; prefs.edit().putInt("readers", n).apply() }
    }

    private fun saveSession(login: String, json: JSONObject) {
        prefs.edit().putString("token", json.getString("token")).putString("login", login).putString("sync", json.optString("sync")).apply()
        _state.value = _state.value.copy(login = login)
        json.optJSONObject("account")?.let { applyAccount(it) }
    }

    private suspend fun joinSync(code: String, created: Boolean) {
        val current = app.cloud.status.value.code
        if (current == code) {
            app.cloud.request(500)
            return
        }
        app.cloud.start(code, existing = !created)
    }

    private fun device(): String {
        val id = runCatching { android.provider.Settings.Secure.getString(app.contentResolver, android.provider.Settings.Secure.ANDROID_ID) }.getOrNull().orEmpty()
        if (id.isBlank()) return ""
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest("wikiflerty-trial:$id".toByteArray()).joinToString("") { "%02x".format(it) }
    }

    suspend fun register(login: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val existing = app.cloud.status.value.code
            val code = existing ?: app.cloud.newCode()
            val json = call("register", JSONObject().put("login", login).put("password", password).put("sync", code).put("dev", device()), auth = false)
            saveSession(json.optJSONObject("account")?.optString("login") ?: login.lowercase(), json)
            if (existing == null) joinSync(code, created = true) else app.cloud.request(500)
            poke(1_000)
            json.getString("recovery")
        }
    }

    suspend fun login(login: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = call("login", JSONObject().put("login", login).put("password", password), auth = false)
            saveSession(json.optJSONObject("account")?.optString("login") ?: login.lowercase(), json)
            joinSync(json.getString("sync"), created = false)
            poke(1_000)
        }
    }

    suspend fun recover(login: String, recovery: String, password: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = call("recover", JSONObject().put("login", login).put("recovery", recovery).put("password", password), auth = false)
            saveSession(json.optJSONObject("account")?.optString("login") ?: login.lowercase(), json)
            joinSync(json.getString("sync"), created = false)
            poke(1_000)
            json.getString("recovery")
        }
    }

    suspend fun emailSet(email: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching { call("email", JSONObject().put("op", "set").put("email", email)).optString("sent") }
    }

    suspend fun emailConfirm(code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { applyAccount(call("email", JSONObject().put("op", "confirm").put("code", code))) }
    }

    suspend fun resetStart(login: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching { call("reset", JSONObject().put("op", "start").put("login", login), auth = false).optString("sent") }
    }

    suspend fun resetFinish(login: String, code: String, password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = call("reset", JSONObject().put("op", "finish").put("login", login).put("code", code).put("password", password), auth = false)
            saveSession(json.optJSONObject("account")?.optString("login") ?: login.lowercase(), json)
            joinSync(json.getString("sync"), created = false)
            poke(1_000)
        }
    }

    suspend fun changePassword(old: String, new: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { call("password", JSONObject().put("old", old).put("password", new)); Unit }
    }

    private var payWatch: Job? = null

    suspend fun familyOp(op: String, login: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call("family", JSONObject().put("op", op).put("login", login))
            applyAccount(call("me"))
        }
    }

    suspend fun giftsSeen(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call("gifts/seen")
            _state.value = _state.value.copy(gifts = emptyList())
        }
    }

    suspend fun pay(plan: String, year: Boolean = false, to: String = ""): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = call("pay/create", JSONObject().put("plan", plan).put("year", year).put("to", to)).getString("url")
            if (to.isNotBlank()) return@runCatching url
            val before = _state.value.until
            val limitBefore = _state.value.limit
            payWatch?.cancel()
            payWatch = app.appScope.launch {
                repeat(120) {
                    delay(5_000)
                    refresh()
                    val now = _state.value
                    if (now.until != before && now.until > 0) {
                        activated.value = Activation(now.plan, now.limit, limitBefore, now.until)
                        return@launch
                    }
                }
            }
            url
        }
    }

    suspend fun refresh(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (token == null || demo) return@runCatching
            applyAccount(call("me"))
            val code = app.cloud.status.value.code
            if (code == null) {
                val sync = prefs.getString("sync", null)
                if (sync != null) joinSync(sync, created = false)
            }
        }
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { Push.drop(app) }
        runCatching { call("logout") }
        forgetLocal()
        app.cloud.stop()
    }

    suspend fun deleteAccount(password: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            call("delete", JSONObject().put("password", password))
            forgetLocal()
            app.cloud.forget()
            Unit
        }
    }

    private fun forgetLocal() {
        if (demo) return
        bookJob?.cancel()
        prefs.edit().remove("token").remove("login").remove("cache").remove("skip").remove("sync").apply()
        _state.value = State(uploadBooks = _state.value.uploadBooks, autoDownload = _state.value.autoDownload)
    }

    suspend fun deleteFromCloud(fp: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            applyAccount(call("books/delete", JSONObject().put("fp", fp)))
            prefs.edit().putStringSet("skip", (prefs.getStringSet("skip", emptySet()).orEmpty() + fp)).apply()
        }
    }

    fun uploadAgain(fp: String) {
        prefs.edit().putStringSet("skip", (prefs.getStringSet("skip", emptySet()).orEmpty() - fp)).apply()
        poke(0)
    }

    fun skipped(): Set<String> = prefs.getStringSet("skip", emptySet()).orEmpty()

    fun poke(delayMs: Long = 2_000) {
        if (!available || !_state.value.signedIn || demo) return
        if (bookJob?.isActive == true) return
        bookJob = app.appScope.launch(Dispatchers.IO) {
            delay(delayMs)
            bookLock.withLock { runCatching { syncBooks() }.onFailure { e -> note((e as? ServerError)?.message) } }
        }
    }

    private fun note(text: String?) {
        _state.value = _state.value.copy(working = null, notice = text)
    }

    private fun unmetered(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java) ?: return false
        return !cm.isActiveNetworkMetered
    }

    fun sourceFile(book: Book): File? {
        if (book.paper || book.fingerprint == null || book.fingerprint.startsWith("paper:")) return null
        val dir = app.library.bookFile(book).parentFile ?: return null
        val file = if (book.pdf) File(dir, "${book.id}.pdf") else app.library.bookFile(book)
        return file.takeIf { it.exists() && it.length() > 0 }
    }

    private suspend fun syncBooks() {
        if (token == null) return
        applyAccount(call("me"))
        var notice: String? = null
        if (_state.value.uploadBooks) {
            val inCloud = _state.value.books.map { it.fp }.toSet()
            val skip = skipped()
            val local = app.library.books.value.filter { b -> b.fingerprint != null && b.fingerprint !in inCloud && b.fingerprint !in skip }
            for (book in local) {
                val file = sourceFile(book) ?: continue
                if (file.length() > 200L * 1024 * 1024) continue
                if (_state.value.used + file.length() > _state.value.limit) {
                    notice = tr("Место в облаке закончилось. Часть книг осталась только на телефоне")
                    break
                }
                _state.value = _state.value.copy(working = tr("Загружаю «{0}»", book.title))
                try {
                    upload(book, file)
                } catch (e: ServerError) {
                    if (e.code in setOf("too_big", "format")) {
                        prefs.edit().putStringSet("skip", skipped() + book.fingerprint!!).apply()
                        continue
                    }
                    notice = e.message
                    break
                }
            }
        }
        if (notice == null) {
            for (cb in _state.value.books.filter { it.inbox }) {
                try {
                    download(cb)
                    applyAccount(call("books/delete", JSONObject().put("fp", cb.fp)))
                } catch (e: ServerError) {
                    if (e.code == "import") runCatching { applyAccount(call("books/delete", JSONObject().put("fp", cb.fp))) }
                    notice = e.message
                    break
                }
            }
        }
        if (notice == null && _state.value.autoDownload && unmetered()) {
            val localFps = app.library.books.value.mapNotNull { it.fingerprint }.toSet()
            val wanted = app.sync.store.state.value.foreignBooks.map { it.fingerprint }.toSet()
            for (cb in _state.value.books.filter { it.fp in wanted && it.fp !in localFps }) {
                try {
                    download(cb)
                } catch (e: ServerError) {
                    notice = e.message
                    break
                }
            }
        }
        _state.value = _state.value.copy(working = null, notice = notice)
        runCatching { autoBackup() }
    }

    private fun upload(book: Book, file: File) {
        val fp = book.fingerprint ?: return
        val ext = if (book.pdf) "pdf" else "epub"
        putFile(fp, file, book.title, ext, if (ext == "pdf") "application/pdf" else "application/epub+zip", audio = false)
    }

    internal fun api(path: String, body: JSONObject = JSONObject()): JSONObject = call(path, body)

    internal fun fetchFile(fp: String, size: Long, target: File, progress: (Long) -> Unit = {}) {
        val res = call("books/url", JSONObject().put("fp", fp))
        var got = false
        if (!relayFirst) {
            val c = URL(res.getString("url")).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 120_000
                if (c.responseCode in 200..299) {
                    c.inputStream.use { input ->
                        target.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                total += n
                                progress(total)
                            }
                        }
                    }
                    got = target.length() == size
                }
            } catch (e: IOException) {
                got = false
            } finally {
                c.disconnect()
            }
            if (!got) preferRelay()
        }
        if (!got) getRelay(fp, target)
        if (target.length() != size) throw ServerError("download", tr("Файл скачался не полностью, попробую позже"))
    }

    internal fun putFile(fp: String, file: File, name: String, ext: String, mime: String, audio: Boolean) {
        val res = call("books/upload", JSONObject().put("fp", fp).put("size", file.length()).put("name", name).put("ext", ext).put("audio", audio))
        if (res.optBoolean("exists")) return
        var sent = false
        if (!relayFirst) {
            val c = URL(res.getString("url")).openConnection() as HttpURLConnection
            try {
                c.requestMethod = "PUT"
                c.doOutput = true
                c.connectTimeout = 15_000
                c.readTimeout = 120_000
                c.setFixedLengthStreamingMode(file.length())
                c.setRequestProperty("Content-Type", mime)
                c.outputStream.use { out -> file.inputStream().use { it.copyTo(out, 64 * 1024) } }
                sent = c.responseCode in 200..299
            } catch (e: IOException) {
                sent = false
            } finally {
                c.disconnect()
            }
            if (!sent) preferRelay()
        }
        if (!sent) putRelay(fp, file, mime)
        applyAccount(call("books/commit", JSONObject().put("fp", fp)))
    }

    suspend fun downloadNow(fp: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cb = _state.value.books.firstOrNull { it.fp == fp } ?: throw ServerError("missing", tr("Этой книги нет в облаке"))
            bookLock.withLock { download(cb) }
        }
    }

    private suspend fun download(cb: CloudBook) {
        downloading.value = downloading.value + cb.fp
        _state.value = _state.value.copy(working = tr("Скачиваю «{0}»", cb.name))
        val dir = File(app.cacheDir, "cloud").apply { mkdirs() }
        val safe = cb.name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(80).ifBlank { cb.fp.take(16) }
        val file = File(dir, "$safe.${cb.ext}")
        try {
            val res = call("books/url", JSONObject().put("fp", cb.fp))
            var got = false
            if (!relayFirst) {
                val c = URL(res.getString("url")).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 15_000
                    c.readTimeout = 120_000
                    if (c.responseCode in 200..299) {
                        c.inputStream.use { input -> file.outputStream().use { input.copyTo(it, 64 * 1024) } }
                        got = file.length() == cb.size
                    }
                } catch (e: IOException) {
                    got = false
                } finally {
                    c.disconnect()
                }
                if (!got) preferRelay()
            }
            if (!got) getRelay(cb.fp, file)
            if (file.length() != cb.size) throw ServerError("download", tr("Книга скачалась не полностью, попробую позже"))
            app.library.import(Uri.fromFile(file)).getOrElse { throw ServerError("import", it.message ?: tr("Не получилось открыть скачанную книгу")) }
        } finally {
            file.delete()
            downloading.value = downloading.value - cb.fp
        }
    }
}
