package com.flerty.wikiflerty.data

import com.flerty.wikiflerty.tr
import android.content.Context
import android.util.Base64
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class OpdsCatalog(val id: String, val title: String, val url: String, val user: String = "", val pass: String = "")

data class OpdsLink(val href: String, val type: String, val rel: String, val title: String = "")

data class OpdsEntry(
    val id: String,
    val title: String,
    val author: String,
    val summary: String,
    val cover: String?,
    val nav: String?,
    val files: List<OpdsLink>,
    val language: String = "",
    val year: String = "",
) {
    val isBook: Boolean get() = files.isNotEmpty()
}

data class OpdsFeed(
    val url: String,
    val title: String,
    val entries: List<OpdsEntry>,
    val next: String?,
    val search: String?,
)

open class OpdsException(message: String) : Exception(message)

class OpdsTimeout(message: String) : OpdsException(message)

object OpdsFormats {
    private val order = listOf("epub", "fb2.zip", "fb2", "azw3", "mobi", "pdf", "docx", "rtf", "txt", "cbz", "cbr")
    val known: Set<String> get() = order.toSet()

    fun label(link: OpdsLink): String? {
        val t = link.type.lowercase()
        val h = link.href.lowercase().substringBefore('?')
        return when {
            "epub" in t || h.endsWith(".epub") || h.endsWith("/epub") -> "epub"
            ("fb2" in t && "zip" in t) || h.endsWith(".fb2.zip") || h.endsWith("/fb2") -> "fb2.zip"
            "fb2" in t || h.endsWith(".fb2") -> "fb2"
            "azw3" in t || h.endsWith(".azw3") -> "azw3"
            "mobipocket" in t || "mobi" in t || h.endsWith(".mobi") || h.endsWith("/mobi") -> "mobi"
            "pdf" in t || h.endsWith(".pdf") -> "pdf"
            "wordprocessingml" in t || h.endsWith(".docx") -> "docx"
            "rtf" in t || h.endsWith(".rtf") -> "rtf"
            "text/plain" in t || h.endsWith(".txt") -> "txt"
            "cbz" in t || h.endsWith(".cbz") -> "cbz"
            "cbr" in t || h.endsWith(".cbr") -> "cbr"
            else -> null
        }
    }

    fun sorted(files: List<OpdsLink>): List<Pair<String, OpdsLink>> =
        files.mapNotNull { l -> label(l)?.let { it to l } }
            .distinctBy { it.first }
            .sortedBy { order.indexOf(it.first).let { i -> if (i < 0) 99 else i } }
}

class OpdsStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("opds", Context.MODE_PRIVATE)
    private val _catalogs = MutableStateFlow(load())
    val catalogs: StateFlow<List<OpdsCatalog>> = _catalogs.asStateFlow()

    private fun load(): List<OpdsCatalog> = runCatching {
        val arr = JSONArray(prefs.getString("catalogs", "[]"))
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            OpdsCatalog(o.getString("id"), o.getString("title"), o.getString("url"), o.optString("user"), o.optString("pass"))
        }
        if (!prefs.getBoolean("dropped_default", false)) {
            prefs.edit().putBoolean("dropped_default", true).apply()
            val kept = list.filterNot { it.id == "gutenberg" }
            if (kept.size != list.size) {
                val out = JSONArray()
                kept.forEach { out.put(JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("user", it.user).put("pass", it.pass)) }
                prefs.edit().putString("catalogs", out.toString()).apply()
            }
            kept
        } else {
            list
        }
    }.getOrElse { emptyList() }

    private fun save(list: List<OpdsCatalog>) {
        _catalogs.value = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("title", it.title).put("url", it.url).put("user", it.user).put("pass", it.pass)) }
        prefs.edit().putString("catalogs", arr.toString()).apply()
    }

    fun add(catalog: OpdsCatalog) = save(_catalogs.value.filterNot { it.id == catalog.id } + catalog)

    fun remove(id: String) = save(_catalogs.value.filterNot { it.id == id })

    fun move(id: String, by: Int) {
        val list = _catalogs.value.toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in list.indices) return
        val item = list.removeAt(i)
        list.add(j, item)
        save(list)
    }

    fun downloaded(entryId: String): String? = prefs.getString("got:$entryId", null)

    fun markDownloaded(entryId: String, bookId: String) = prefs.edit().putString("got:$entryId", bookId).apply()

    fun markSource(bookId: String, catalog: OpdsCatalog, entry: OpdsEntry, format: String) {
        val files = OpdsFormats.sorted(entry.files)
        val main = files.firstOrNull { it.first == format } ?: return
        val alt = files.firstOrNull { it.first != format && it.first.startsWith("fb2") } ?: files.firstOrNull { it.first != format }
        val j = JSONObject().put("url", main.second.href).put("format", format).put("catalog", catalog.title.take(60))
        alt?.let { j.put("alt", JSONObject().put("url", it.second.href).put("format", it.first)) }
        prefs.edit().putString("src:$bookId", j.toString()).apply()
    }

    fun source(bookId: String): String? = prefs.getString("src:$bookId", null)

    suspend fun fetchSource(src: String, name: String, progress: (Long) -> Unit): File {
        val j = JSONObject(src)
        fun link(o: JSONObject): Pair<String, OpdsLink>? {
            val url = o.optString("url")
            val format = o.optString("format")
            if (!(url.startsWith("https://") || url.startsWith("http://")) || format.isBlank() || format !in OpdsFormats.known) return null
            return format to OpdsLink(url, "", "acquisition")
        }
        val main = link(j) ?: throw OpdsException(tr("Ссылка на книгу повреждена"))
        val host = runCatching { URL(main.second.href).host }.getOrNull()
        val catalog = _catalogs.value.firstOrNull { runCatching { URL(it.url).host }.getOrNull() == host }
            ?: OpdsCatalog("club", j.optString("catalog").ifBlank { host.orEmpty() }, main.second.href)
        return try {
            download(catalog, main.second, name, main.first, progress)
        } catch (e: OpdsException) {
            val alt = j.optJSONObject("alt")?.let(::link) ?: throw e
            download(catalog, alt.second, name, alt.first, progress)
        }
    }

    private val templates = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val feedDir by lazy { File(context.cacheDir, "opds-feeds").apply { mkdirs() } }
    private val coverDir by lazy { File(context.cacheDir, "opds-covers").apply { mkdirs() } }
    private val gates = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Semaphore>()

    private fun hash(s: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    suspend fun fetch(catalog: OpdsCatalog, url: String): OpdsFeed = withContext(Dispatchers.IO) {
        val (body, finalUrl) = get(catalog, url, "application/atom+xml, application/xml;q=0.9, */*;q=0.5")
        val text = body.toString(Charsets.UTF_8)
        if (text.trimStart().startsWith("<!DOCTYPE html", true) || text.trimStart().startsWith("<html", true)) {
            throw OpdsException(tr("По этому адресу сайт, а не каталог OPDS"))
        }
        val feed = parse(text, finalUrl)
        val template = feed.search?.let { href -> templates[href] ?: resolveSearch(catalog, href)?.also { templates[href] = it } }
        runCatching {
            File(feedDir, hash(catalog.id + url)).writeText(JSONObject().put("final", finalUrl).put("search", template ?: "").put("xml", text).toString())
        }
        feed.copy(search = template)
    }

    suspend fun cached(catalog: OpdsCatalog, url: String): OpdsFeed? = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(feedDir, hash(catalog.id + url))
            if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 14L * 86_400_000) return@runCatching null
            val j = JSONObject(f.readText())
            parse(j.getString("xml"), j.getString("final")).copy(search = j.optString("search").ifBlank { null })
        }.getOrNull()
    }

    suspend fun cover(url: String): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(coverDir, hash(url))
            val bytes = if (f.exists() && f.length() > 0) f.readBytes() else {
                val host = URL(url).host
                val gate = gates.getOrPut(host) { kotlinx.coroutines.sync.Semaphore(2) }
                gate.acquire()
                try {
                    coroutineContext.ensureActive()
                    val conn = (URL(secure(url)).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 20_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) WikiFlerty/1.0")
                    }
                    if (conn.responseCode !in 200..299) {
                        conn.disconnect()
                        return@runCatching null
                    }
                    conn.inputStream.use { it.readBytes() }.also { if (it.size > 200) f.writeBytes(it) }
                } finally {
                    gate.release()
                }
            }
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })
                ?.takeIf { it.width > 20 && it.height > 20 }
        }.getOrNull()
    }

    private val secureHosts: MutableSet<String> = java.util.Collections.synchronizedSet(prefs.getStringSet("https", emptySet()).orEmpty().toMutableSet())

    private fun secure(url: String): String {
        if (!url.startsWith("http://")) return url
        val host = runCatching { URL(url).host }.getOrNull() ?: return url
        return if (host in secureHosts) "https://" + url.removePrefix("http://") else url
    }

    suspend fun check(catalog: OpdsCatalog): OpdsFeed = fetch(catalog, catalog.url)

    fun searchUrl(template: String, query: String): String =
        template.replace("{searchTerms}", URLEncoder.encode(query, "UTF-8"))
            .replace(Regex("\\{[a-zA-Z:]+\\?\\}"), "")

    private fun resolveSearch(catalog: OpdsCatalog, href: String): String? {
        if ("{searchTerms}" in href) return href
        return runCatching {
            val (body, finalUrl) = get(catalog, href, "application/opensearchdescription+xml, */*;q=0.5")
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            parser.setInput(body.inputStream(), null)
            var found: String? = null
            var fallback: String? = null
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == XmlPullParser.START_TAG && parser.name == "Url") {
                    val t = parser.getAttributeValue(null, "template")
                    val type = parser.getAttributeValue(null, "type").orEmpty()
                    if (t != null) {
                        val abs = URL(URL(finalUrl), t).toString().replace("%7B", "{").replace("%7D", "}")
                        if ("atom" in type) found = found ?: abs else fallback = fallback ?: abs
                    }
                }
                parser.next()
            }
            found ?: fallback
        }.getOrNull()
    }

    suspend fun download(catalog: OpdsCatalog, link: OpdsLink, name: String, format: String, progress: (Long) -> Unit = {}): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "opds").apply { mkdirs() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), " ").trim().take(80).ifBlank { "book" }
        val file = File(dir, "$safe.$format")
        val part = File(dir, "$safe.$format.part")
        part.delete()
        var tries = 0
        while (true) {
            try {
                open(catalog, link.href, "*/*", readTimeout = 120_000) { conn ->
                    var total = 0L
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var last = 0L
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > 200L * 1024 * 1024) throw OpdsException(tr("Файл слишком большой"))
                                out.write(buf, 0, n)
                                if (total - last > 128 * 1024) {
                                    last = total
                                    progress(total)
                                }
                            }
                        }
                    }
                }
                break
            } catch (e: OpdsException) {
                part.delete()
                if (tries++ >= 1 || e !is OpdsTimeout) throw e
            }
        }
        if (part.length() < 64) {
            part.delete()
            throw OpdsException(tr("Каталог отдал пустой файл"))
        }
        val head = part.inputStream().use { input -> ByteArray(200).let { b -> val n = input.read(b); String(b, 0, maxOf(n, 0), Charsets.ISO_8859_1).trimStart() } }
        if (head.startsWith("<!DOCTYPE html", true) || head.startsWith("<html", true)) {
            part.delete()
            throw OpdsException(tr("Каталог не отдал файл — возможно, нужен вход"))
        }
        dir.listFiles()?.forEach { if (it != part) it.delete() }
        part.renameTo(file)
        file
    }

    private fun get(catalog: OpdsCatalog, url: String, accept: String, limit: Long = 8L * 1024 * 1024): Pair<ByteArray, String> {
        var final = url
        val body = open(catalog, url, accept) { conn ->
            final = conn.url.toString()
            val out = java.io.ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buf = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > limit) throw OpdsException(tr("Файл слишком большой"))
                    out.write(buf, 0, n)
                }
            }
            out.toByteArray()
        }
        return body to final
    }

    private fun <T> open(catalog: OpdsCatalog, url: String, accept: String, readTimeout: Int = 40_000, read: (HttpURLConnection) -> T): T {
        var current = secure(url)
        var retried = false
        repeat(7) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                this.readTimeout = readTimeout
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) WikiFlerty/1.0")
                setRequestProperty("Accept", accept)
                if (catalog.user.isNotBlank() && URL(current).host == URL(catalog.url).host) {
                    val token = Base64.encodeToString("${catalog.user}:${catalog.pass}".toByteArray(), Base64.NO_WRAP)
                    setRequestProperty("Authorization", "Basic $token")
                }
            }
            var ok = false
            try {
                val code = try {
                    conn.responseCode
                } catch (e: java.net.UnknownHostException) {
                    throw OpdsException(tr("Нет связи с каталогом"))
                } catch (e: java.net.SocketTimeoutException) {
                    throw OpdsTimeout(tr("Каталог долго не отвечает"))
                } catch (e: javax.net.ssl.SSLException) {
                    throw OpdsException(tr("Не удалось установить защищённое соединение"))
                } catch (e: java.io.IOException) {
                    throw OpdsException(tr("Нет связи с каталогом"))
                }
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw OpdsException(tr("Каталог перенаправил в никуда"))
                    val next = URL(URL(current), loc)
                    val was = URL(current)
                    if (was.protocol == "http" && next.protocol == "https" && was.host == next.host) {
                        secureHosts.add(was.host)
                        prefs.edit().putStringSet("https", secureHosts.toSet()).apply()
                    }
                    runCatching { conn.errorStream?.use { it.readBytes() } ?: conn.inputStream.use { it.readBytes() } }
                    ok = true
                    current = next.toString()
                    return@repeat
                }
                if (code == 401 || code == 403) throw OpdsException(if (catalog.user.isBlank()) tr("Каталог просит логин и пароль") else tr("Логин или пароль не подошли"))
                if (code == 404) throw OpdsException(tr("Страница каталога не найдена"))
                if ((code == 503 || code == 429 || code == 502) && !retried) {
                    retried = true
                    Thread.sleep(1500)
                    return@repeat
                }
                if (code == 503 || code == 502) throw OpdsException(tr("Каталог сейчас недоступен — попробуй позже"))
                if (code == 429) throw OpdsException(tr("Каталог просит подождать — слишком много запросов"))
                if (code !in 200..299) throw OpdsException(tr("Каталог ответил ошибкой {0}", code))
                val result = try {
                    read(conn)
                } catch (e: java.net.SocketTimeoutException) {
                    throw OpdsTimeout(tr("Каталог долго не отвечает"))
                } catch (e: OpdsException) {
                    throw e
                } catch (e: java.io.IOException) {
                    throw OpdsException(tr("Связь с каталогом прервалась"))
                }
                ok = true
                return result
            } finally {
                if (!ok) conn.disconnect()
            }
        }
        throw OpdsException(tr("Слишком много перенаправлений"))
    }

    companion object {
        val suggested = emptyList<OpdsCatalog>()

        fun parse(xml: String, base: String): OpdsFeed {
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
            parser.setInput(xml.reader())
            var title = ""
            var next: String? = null
            var search: String? = null
            val entries = ArrayList<OpdsEntry>()
            var inEntry = false
            var inAuthor = false
            var eId = ""
            var eTitle = ""
            val eAuthors = ArrayList<String>()
            var eSummary = ""
            var eContent = ""
            var eCover: String? = null
            var eThumb: String? = null
            var eNav: String? = null
            var eLang = ""
            var eYear = ""
            val eFiles = ArrayList<OpdsLink>()
            fun abs(href: String) = runCatching { URL(URL(base), href.trim()).toString() }.getOrDefault(href)
            fun text(): String = runCatching { parser.nextText() }.getOrDefault("").trim()
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "entry" -> {
                            inEntry = true
                            eId = ""; eTitle = ""; eAuthors.clear(); eSummary = ""; eContent = ""
                            eCover = null; eThumb = null; eNav = null; eLang = ""; eYear = ""; eFiles.clear()
                        }
                        "author" -> if (inEntry) inAuthor = true
                        "name" -> if (inEntry && inAuthor) text().takeIf { it.isNotBlank() }?.let { eAuthors += it }
                        "title" -> if (inEntry) eTitle = text() else if (title.isEmpty()) title = text()
                        "id" -> if (inEntry) eId = text()
                        "summary" -> if (inEntry) eSummary = text()
                        "content" -> if (inEntry) eContent = text()
                        "language" -> if (inEntry) eLang = text()
                        "issued", "published" -> if (inEntry && eYear.isEmpty()) eYear = text().take(4).takeIf { y -> y.all { it.isDigit() } }.orEmpty()
                        "link" -> {
                            val href = parser.getAttributeValue(null, "href")
                            val rel = parser.getAttributeValue(null, "rel").orEmpty()
                            val type = parser.getAttributeValue(null, "type").orEmpty()
                            val lt = parser.getAttributeValue(null, "title").orEmpty()
                            if (href != null) {
                                if (inEntry) {
                                    when {
                                        "acquisition" in rel || (rel.isEmpty() && OpdsFormats.label(OpdsLink(href, type, rel)) != null && "atom" !in type) ->
                                            eFiles += OpdsLink(abs(href), type, rel, lt)
                                        rel.endsWith("image/thumbnail") || rel.endsWith("thumbnail") -> eThumb = abs(href)
                                        rel.endsWith("/image") || rel == "http://opds-spec.org/cover" -> eCover = abs(href)
                                        "atom" in type || "opds" in type -> if (eNav == null) eNav = abs(href)
                                    }
                                } else {
                                    when (rel) {
                                        "next" -> next = abs(href)
                                        "search" -> if (search == null || "atom" in type) search = abs(href)
                                    }
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "author" -> inAuthor = false
                        "entry" -> {
                            inEntry = false
                            val files = eFiles.filter { OpdsFormats.label(it) != null }
                            val summary = stripHtml(eSummary.ifBlank { eContent })
                            entries += OpdsEntry(
                                id = eId.ifBlank { eTitle + "|" + (files.firstOrNull()?.href ?: eNav.orEmpty()) },
                                title = eTitle.ifBlank { tr("Без названия") },
                                author = eAuthors.distinct().joinToString(", "),
                                summary = summary,
                                cover = eThumb ?: eCover,
                                nav = if (files.isEmpty()) eNav else null,
                                files = files,
                                language = eLang,
                                year = eYear,
                            )
                        }
                    }
                }
                parser.next()
            }
            return OpdsFeed(base, title, entries.filter { it.isBook || it.nav != null }, next, search)
        }

        private fun stripHtml(s: String): String =
            android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
                .replace('￼', ' ')
                .replace(Regex("[ \\t]+"), " ")
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()
    }
}
