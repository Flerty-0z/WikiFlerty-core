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

class OpdsException(message: String) : Exception(message)

object OpdsFormats {
    private val order = listOf("epub", "fb2.zip", "fb2", "azw3", "mobi", "pdf", "docx", "rtf", "txt", "cbz", "cbr")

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
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val url = o.getString("url").replace("://m.gutenberg.org/", "://www.gutenberg.org/")
            OpdsCatalog(o.getString("id"), o.getString("title"), url, o.optString("user"), o.optString("pass"))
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

    suspend fun fetch(catalog: OpdsCatalog, url: String): OpdsFeed = withContext(Dispatchers.IO) {
        val (body, finalUrl) = get(catalog, url, "application/atom+xml, application/xml;q=0.9, */*;q=0.5")
        val text = body.toString(Charsets.UTF_8)
        if (text.trimStart().startsWith("<!DOCTYPE html", true) || text.trimStart().startsWith("<html", true)) {
            throw OpdsException(tr("По этому адресу сайт, а не каталог OPDS"))
        }
        val feed = parse(text, finalUrl)
        val template = feed.search?.let { resolveSearch(catalog, it) }
        feed.copy(search = template)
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

    suspend fun download(catalog: OpdsCatalog, link: OpdsLink, name: String, format: String): File = withContext(Dispatchers.IO) {
        val (body, _) = get(catalog, link.href, "*/*", limit = 200L * 1024 * 1024)
        if (body.size < 64) throw OpdsException(tr("Каталог отдал пустой файл"))
        val head = String(body, 0, minOf(body.size, 200), Charsets.ISO_8859_1).trimStart()
        if (head.startsWith("<!DOCTYPE html", true) || head.startsWith("<html", true)) {
            throw OpdsException(tr("Каталог не отдал файл — возможно, нужен вход"))
        }
        val dir = File(context.cacheDir, "opds").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val safe = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), " ").trim().take(80).ifBlank { "book" }
        val file = File(dir, "$safe.$format")
        file.writeBytes(body)
        file
    }

    private fun get(catalog: OpdsCatalog, url: String, accept: String, limit: Long = 8L * 1024 * 1024): Pair<ByteArray, String> {
        var current = url
        var retried = false
        repeat(7) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 40_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) WikiFlerty/1.0")
                setRequestProperty("Accept", accept)
                if (catalog.user.isNotBlank() && URL(current).host == URL(catalog.url).host) {
                    val token = Base64.encodeToString("${catalog.user}:${catalog.pass}".toByteArray(), Base64.NO_WRAP)
                    setRequestProperty("Authorization", "Basic $token")
                }
            }
            try {
                val code = try {
                    conn.responseCode
                } catch (e: java.net.UnknownHostException) {
                    throw OpdsException(tr("Нет связи с каталогом"))
                } catch (e: java.net.SocketTimeoutException) {
                    throw OpdsException(tr("Каталог долго не отвечает"))
                } catch (e: javax.net.ssl.SSLException) {
                    throw OpdsException(tr("Не удалось установить защищённое соединение"))
                } catch (e: java.io.IOException) {
                    throw OpdsException(tr("Нет связи с каталогом"))
                }
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw OpdsException(tr("Каталог перенаправил в никуда"))
                    current = URL(URL(current), loc).toString()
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
                return out.toByteArray() to current
            } finally {
                conn.disconnect()
            }
        }
        throw OpdsException(tr("Слишком много перенаправлений"))
    }

    companion object {
        val suggested = listOf(
            OpdsCatalog("gutenberg", "Project Gutenberg", "https://www.gutenberg.org/ebooks.opds/"),
        )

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
